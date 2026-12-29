package com.switchgear.device;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.CircuitBuilder;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.WrappedIndexedNode;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.switchgear.PanoConfig;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * How distorted the voltage of a line is. The simulation has far too few samples in a period to show harmonics, so they
 * are added up once a second: everything on the same piece of line, which is what closed contacts and wires join, gets
 * the harmonic currents of all converters there. Reactors and transformers let a part of them through.
 */
public class Harmonics {
    /** Harmonic part of the current that a rectifier with three phases, thyristors in a ramp, and a small power supply draw */
    public static final double CONVERTER = 0.4;
    public static final double THYRISTORS = 0.25;
    public static final double POWER_SUPPLY = 0.6;
    /** What a line reactor and a transformer let through. */
    public static final double REACTOR = 0.5;
    public static final double TRANSFORMER = 0.7;
    /** [%/A] of all supplies. A converter for 160 kW gives about 11 % at full load. */
    private static final double PERCENT = 0.1;
    /** The rest stays in spite of a filter. */
    private static final double FILTERED = 0.95;
    /** Capacitors and the coils of the transformer resonate, by half for 10 kVAr and twice as high at most. */
    private static final double RESONANCE = 0.05 / 1000;
    private static final int INTERVAL = 20;
    /** [Ohm] of a contact, and of a wire */
    private static final double CONTACT = 0.05;
    private static final double WIRE = 2;

    /** @param thd [%] @param unfiltered without the filters on this line @param absorbed [A] by all filters on it, compared with what they can take */
    public record Reading(double thd, double unfiltered, double absorbed) {
        static final Reading CLEAN = new Reading(0, 0, 0);
    }

    private record Link(InWorldNode a, InWorldNode b, double share) {
    }

    private static final Map<Level, Harmonics> LEVELS = new WeakHashMap<>();

    /** Reports since the last calculation. */
    private final Map<InWorldNode, Double> emitters = new HashMap<>();
    private final Map<InWorldNode, Double> filters = new HashMap<>();
    private final Map<InWorldNode, Double> capacitors = new HashMap<>();
    private final Set<InWorldNode> watched = new HashSet<>();
    private final List<Link> links = new ArrayList<>();

    private final Map<InWorldNode, Reading> readings = new HashMap<>();
    private final Level level;
    private long last;
    /** [ns] of the last calculation */
    public long duration;

    private Harmonics(Level level) {
        this.level = level;
    }

    public static Harmonics of(Level level) {
        return LEVELS.computeIfAbsent(level, Harmonics::new);
    }

    // ---- reports, in every tick, from postTick

    /** @param amps [A] of harmonics in every phase */
    public void emit(SimulationResults results, PanelDevice device, int[] phases, double amps) {
        check(results);
        if (amps > 0.01)
            for (int phase : phases)
                emitters.put(device.nodes[phase], amps);
    }

    public void absorb(SimulationResults results, PanelDevice device, int[] phases, double amps) {
        check(results);
        for (int phase : phases)
            filters.put(device.nodes[phase], amps);
    }

    public void resonate(SimulationResults results, PanelDevice device, int[] phases, double vars) {
        check(results);
        for (int phase : phases)
            capacitors.put(device.nodes[phase], vars);
    }

    /** Between the two sides of a reactor or a transformer. */
    public void link(SimulationResults results, InWorldNode a, InWorldNode b, double share) {
        check(results);
        if (links.size() < 10_000)
            links.add(new Link(a, b, share));
    }

    /** @return the worst of some nodes, as of the last second */
    public Reading watch(SimulationResults results, InWorldNode... nodes) {
        check(results);
        Reading worst = Reading.CLEAN;
        for (InWorldNode node : nodes) {
            watched.add(node);
            Reading own = readings.get(node);
            if (own != null && own.unfiltered >= worst.unfiltered)
                worst = own;
        }
        return worst;
    }

    public Reading watch(SimulationResults results, PanelDevice device, int[] phases) {
        InWorldNode[] nodes = new InWorldNode[phases.length];
        for (int i = 0; i < nodes.length; i++)
            nodes[i] = device.nodes[phases[i]];
        return watch(results, nodes);
    }

    // ---- calculation

    private void check(SimulationResults results) {
        long now = level.getGameTime();
        if (now - last < INTERVAL && now >= last)
            return;
        last = now;
        readings.clear();
        if (!emitters.isEmpty() && PanoConfig.HARMONICS.get()) {
            long start = System.nanoTime();
            new Lines(results.circuitBuilder).solve();
            duration = System.nanoTime() - start;
        }
        emitters.clear();
        filters.clear();
        capacitors.clear();
        watched.clear();
        links.clear();
    }

    /** The pieces of line that the reporting devices are on, with numbers from 1. */
    private class Lines {
        private final CircuitBuilder circuit;
        private final int[] line;
        private final IntArrayList open = new IntArrayList();
        private int count;
        /** Reactors look like contacts, but end a piece of line. */
        private final LongOpenHashSet ends = new LongOpenHashSet();

        Lines(CircuitBuilder circuit) {
            this.circuit = circuit;
            line = new int[circuit.allNodes().size()];
            for (Link link : links) {
                WrappedIndexedNode a = circuit.getNode(link.a), b = circuit.getNode(link.b);
                if (a != null && b != null)
                    ends.add(pair(a.ordinal, b.ordinal));
            }
        }

        private static long pair(int a, int b) {
            return (long) Math.min(a, b) << 32 | Math.max(a, b);
        }

        /** @return 0 for a node that is not wired */
        private int of(InWorldNode node) {
            WrappedIndexedNode start = circuit.getNode(node);
            if (start == null || start.ordinal >= line.length)
                return 0;
            if (line[start.ordinal] == 0)
                fill(start.ordinal, ++count);
            return line[start.ordinal];
        }

        private void fill(int start, int number) {
            line[start] = number;
            open.clear();
            open.add(start);
            while (!open.isEmpty()) {
                WrappedIndexedNode node = circuit.getNode(open.removeInt(open.size() - 1));
                for (var entry : node.adjacency.int2ObjectEntrySet()) {
                    int next = entry.getIntKey();
                    if (next < line.length && line[next] == 0 && joins(node, circuit.getNode(next), entry.getValue())) {
                        line[next] = number;
                        open.add(next);
                    }
                }
            }
        }

        /** Only plain resistances. Sources, windings and loads end a line. */
        private boolean joins(WrappedIndexedNode a, WrappedIndexedNode b, ElectricalProperties between) {
            if (between.getClass() != ElectricalProperties.class || between.voltageSource != 0 || between.currentSource != 0 || ends.contains(pair(a.ordinal, b.ordinal)))
                return false;
            boolean wire = a.node instanceof InWorldNode one && b.node instanceof InWorldNode two && !one.sourcePos().equals(two.sourcePos());
            return between.resistance <= (wire ? WIRE : CONTACT);
        }

        private double[] sum(Map<InWorldNode, Double> reports) {
            // All of them are known before, so the numbers do not grow any more.
            double[] sum = new double[count + 1];
            reports.forEach((node, value) -> sum[of(node)] += value);
            return sum;
        }

        void solve() {
            for (Map<InWorldNode, Double> reports : List.of(emitters, filters, capacitors))
                reports.keySet().forEach(this::of);
            watched.forEach(this::of);
            List<int[]> joints = new ArrayList<>();
            List<Double> shares = new ArrayList<>();
            for (Link link : links) {
                int a = of(link.a), b = of(link.b);
                if (a != 0 && b != 0 && a != b) {
                    joints.add(new int[]{a, b});
                    shares.add(link.share);
                }
            }
            double[] own = sum(emitters), capacity = sum(filters), vars = sum(capacitors);
            double[] amps = new double[count + 1];
            for (int i = 1; i <= count; i++)
                if (own[i] > 0)
                    spread(i, own[i], amps, joints, shares);
            Reading[] result = new Reading[count + 1];
            for (int i = 1; i <= count; i++) {
                double percent = PERCENT * (1 + Math.min(1, vars[i] * RESONANCE));
                double absorbed = Math.min(capacity[i], amps[i] * FILTERED);
                result[i] = new Reading((amps[i] - absorbed) * percent, amps[i] * percent, capacity[i] == 0 ? 0 : absorbed / capacity[i]);
            }
            for (InWorldNode node : watched) {
                int number = of(node);
                if (number != 0)
                    readings.put(node, result[number]);
            }
        }

        private void spread(int from, double value, double[] amps, List<int[]> joints, List<Double> shares) {
            double[] arrived = new double[amps.length];
            arrived[from] = value;
            open.clear();
            open.add(from);
            while (!open.isEmpty()) {
                int at = open.removeInt(0);
                for (int i = 0; i < joints.size(); i++) {
                    int[] end = joints.get(i);
                    int next = end[0] == at ? end[1] : end[1] == at ? end[0] : 0;
                    double part = next == 0 ? 0 : arrived[at] * shares.get(i);
                    // Three phases may join the same two pieces, so only a better way counts.
                    if (part > arrived[next] * 1.001 + 1e-3) {
                        arrived[next] = part;
                        open.add(next);
                    }
                }
            }
            for (int i = 1; i < amps.length; i++)
                amps[i] += arrived[i];
        }
    }
}
