package com.switchgear.cable;

import com.switchgear.thermal.ThermalModel;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.foundation.SendSparkPacket;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.george_vi.electroenergetics.simulation.infrastructure.WireData;
import net.createmod.catnip.platform.CatnipServices;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * The cables at one end. For Electro Energetics a cable is only decoration, the current flows through the
 * resistors made here, one for every core. One of the two ends takes care of a cable.
 */
public class CableCores {
    /** [A] per core */
    public static final double RATED_CURRENT = 125;
    /** [Ohm] per block and core */
    static final double RESISTANCE = 0.002;
    private static final double MELTING_HEAT = 1.3 * 1.3;

    private static class Cable {
        final ThermalModel heat = new ThermalModel();
        CableKind kind;
        InWorldNode[] from;
        InWorldNode[] to;
        double resistance;
        double current;
    }

    /** By the far end. */
    private final Map<InWorldNode, Cable> cables = new HashMap<>();
    /** Ticks since the far end is missing. */
    private final Map<InWorldNode, Integer> lost = new HashMap<>();
    private static final int LOST_TICKS = 20;
    private int count;

    public void connect(CableEnd end, ServerLevel level, BridgeCollector bridges) {
        InfrastructureSavedData wires = bridges.getSD();
        InWorldNode here = end.cableNode();
        count = 0;
        if (!wires.hasNode(here)) {
            cables.clear();
            return;
        }
        Map<InWorldNode, Cable> old = new HashMap<>(cables);
        cables.clear();
        for (InWorldNodeConnection connection : wires.getConnections(here)) {
            InWorldNode there = connection.node1().equals(here) ? connection.node2() : connection.node1();
            WireData data = wires.getConnectionData(connection);
            CableKind kind = data == null ? null : PanoWires.whole(data.wireType());
            if (kind == null)
                continue;
            CableEnd other = CableEnd.find(level, there);
            if (other == null) {
                // Whatever took the other end away should have taken the cable too.
                if (level.isLoaded(there.sourcePos()) && lost.merge(there, 1, Integer::sum) > LOST_TICKS) {
                    lost.remove(there);
                    wires.removeAndDropConnection(connection);
                }
                continue;
            }
            lost.remove(there);
            count++;
            if (here.compareTo(there) > 0)
                continue;
            Cable cable = old.getOrDefault(there, new Cable());
            cables.put(there, cable);
            cable.kind = kind;
            cable.from = end.cores();
            cable.to = other.cores();
            cable.resistance = Math.max(1, wires.getNodePositionOrCenter(here).distanceTo(wires.getNodePositionOrCenter(there))) * RESISTANCE;
            for (int core : kind.cores)
                // Both ends may be at the same run of trays.
                if (cable.from[core] != null && cable.to[core] != null && !cable.from[core].equals(cable.to[core]))
                    bridges.bridge(cable.from[core], cable.to[core], ElectricalProperties.resistor(cable.resistance));
        }
    }

    public void measure(CableEnd end, ServerLevel level, SimulationResults results) {
        InWorldNode melted = null;
        for (Map.Entry<InWorldNode, Cable> entry : cables.entrySet()) {
            Cable cable = entry.getValue();
            cable.current = 0;
            for (int core : cable.kind.cores)
                if (cable.from[core] != null && cable.to[core] != null)
                    cable.current = Math.max(cable.current, Math.abs(results.getVoltageAt(cable.from[core], cable.to[core])) / cable.resistance);
            cable.heat.tick(cable.current, RATED_CURRENT);
            if (cable.heat.heat() > MELTING_HEAT)
                melted = entry.getKey();
        }
        if (melted != null && CEEConfigs.server().componentDamage.get())
            melt(end.cableNode(), melted, level, results.getSD());
    }

    private void melt(InWorldNode here, InWorldNode there, ServerLevel level, InfrastructureSavedData wires) {
        Vec3 middle = wires.getNodePositionOrCenter(here).lerp(wires.getNodePositionOrCenter(there), 0.5);
        wires.removeConnection(new InWorldNodeConnection(here, there));
        cables.remove(there);
        if (!level.isLoaded(here.sourcePos()))
            return;
        CEESoundEvents.playOnServer(level, middle, CEESoundEvents.SHORT_ARC.get(), 1, 0.7f);
        CatnipServices.NETWORK.sendToClientsAround(level, middle, 40, new SendSparkPacket(middle, SendSparkPacket.SparkSize.MEDIUM));
    }

    /** Number of cables at this end. */
    public int count() {
        return count;
    }
}