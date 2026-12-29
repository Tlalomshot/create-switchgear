package com.switchgear.guide;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Circuits that the guide knows. A wire is written as "Q.t1-K1.l1", from a terminal of one part to one of another. A star
 * stands for all three phases, see {@link #phase}.
 */
public enum GuideScheme {
    DIRECT(List.of(Part.SUPPLY, Part.BREAKER, new Part("K1", "contactor", Part.CONTACTOR), Part.THERMAL, Part.CAGE),
            List.of("S.L*-Q.l*", "Q.t*-K1.l*", "K1.t*-F.l*", "F.t*-M.u*", "S.PE-M.pe"),
            List.of("Q.t1-F.95", "F.96-K1.a1", "K1.a2-S.N")),
    REVERSING(List.of(Part.SUPPLY, Part.BREAKER, new Part("K1", "contactor_forward", Part.CONTACTOR), new Part("K2", "contactor_backward", Part.CONTACTOR), Part.THERMAL,
            new Part("W", "selector", "door_selector"), Part.CAGE),
            List.of("S.L*-Q.l*", "Q.t*-K1.l*", "K1.l*-K2.r*", "K1.t*-K2.t*", "K1.t*-F.l*", "F.t*-M.u*", "S.PE-M.pe"),
            List.of("Q.t1-F.95", "F.96-W.selector_common", "W.selector_1-K1.a1", "W.selector_2-K2.a1", "K1.a2-K2.a2", "K1.a2-S.N")),
    STAR_DELTA(List.of(Part.SUPPLY, Part.BREAKER, new Part("K1", "contactor_main", Part.CONTACTOR), new Part("K2", "contactor_delta", Part.CONTACTOR), new Part("K3", "contactor_star", Part.CONTACTOR),
            Part.THERMAL, Part.SMPS, Part.TIMER, new Part("H", "interlock", "aux_relay_24v"), Part.CAGE),
            List.of("S.L*-Q.l*", "Q.t*-K1.l*", "K1.t*-F.l*", "F.t*-M.u*", "K1.l*-K2.l*", "K2.t*-M.x*", "K2.t*-K3.l*", "K3.t1-K3.t2", "K3.t2-K3.t3", "S.PE-M.pe"),
            List.of("Q.t1-F.95", "F.96-K1.a1", "K1.a2-S.N", "K1.a1-P.l", "P.n-K1.a2", "P.v_plus-T.a1", "P.v_minus-T.a2", "T.a1-T.15", "T.18-H.a1", "H.a2-T.a2",
                    "P.l-T.25", "T.26-K3.a1", "T.25-H.13", "H.14-K2.a1", "K1.a2-K2.a2", "K2.a2-K3.a2")),
    SLIP_RING(List.of(Part.SUPPLY, Part.BREAKER, new Part("K1", "contactor_main", Part.CONTACTOR), Part.RESISTOR, new Part("K2", "contactor_rings", Part.CONTACTOR), Part.SMPS, Part.TIMER, Part.RINGS),
            List.of("S.L*-Q.l*", "Q.t*-K1.l*", "K1.t*-M.u*", "M.ring*-R.ring*", "R.out1-R.out2", "R.out2-R.out3", "R.ring*-K2.l*", "K2.t1-K2.t2", "K2.t2-K2.t3", "S.PE-M.pe"),
            List.of("Q.t1-K1.a1", "K1.a2-S.N", "K1.t1-P.l", "P.n-K1.a2", "P.v_plus-T.a1", "P.v_minus-T.a2", "P.l-T.15", "T.18-K2.a1", "K1.a2-K2.a2")),
    SLIP_RING_SPEED(List.of(Part.SUPPLY, Part.BREAKER, new Part("K1", "contactor_main", Part.CONTACTOR), Part.RESISTOR, new Part("K2", "contactor_rings", Part.CONTACTOR), Part.SMPS, new Part("D", "speed_relay", "speed_relay"), Part.RINGS),
            List.of("S.L*-Q.l*", "Q.t*-K1.l*", "K1.t*-M.u*", "M.ring*-R.ring*", "R.out1-R.out2", "R.out2-R.out3", "R.ring*-K2.l*", "K2.t1-K2.t2", "K2.t2-K2.t3", "S.PE-M.pe"),
            List.of("Q.t1-K1.a1", "K1.a2-S.N", "K1.t1-P.l", "P.n-K1.a2", "P.v_plus-D.a1", "P.v_minus-D.a2", "P.l-D.15", "D.18-K2.a1", "K1.a2-K2.a2", "M.encoder_1-D.s1", "M.encoder_2-D.s2")),
    SOFT_STARTER(List.of(Part.SUPPLY, Part.BREAKER, new Part("Y", "soft_starter", "soft_starter(_big)?"), Part.CAGE),
            List.of("S.L*-Q.l*", "Q.t*-Y.l*", "Y.t*-M.u*", "S.PE-M.pe"),
            List.of("Q.t1-Y.s1", "Y.s2-S.N")),
    INVERTER(List.of(Part.SUPPLY, Part.BREAKER, new Part("V", "inverter", "inverter(_big)?"), Part.CAGE),
            List.of("S.L*-Q.l*", "Q.t*-V.in*", "V.u*-M.u*", "S.PE-M.pe"), List.of()),
    SYNCHRONOUS(List.of(Part.SUPPLY, Part.BREAKER, new Part("K1", "contactor_main", Part.CONTACTOR), Part.SMPS, Part.TIMER, new Part("M", "motor_synchronous", "three_phase_synchronous_motor_.*")),
            List.of("S.L*-Q.l*", "Q.t*-K1.l*", "K1.t*-M.u*", "S.PE-M.pe"),
            List.of("Q.t1-K1.a1", "K1.a2-S.N", "K1.t1-P.l", "P.n-K1.a2", "P.v_plus-T.a1", "P.v_minus-T.a2", "T.a1-T.15", "T.18-M.field_plus", "T.a2-M.field_minus")),
    SINGLE_PHASE(List.of(Part.SUPPLY, new Part("B", "mcb", "mcb_2p"), new Part("M", "motor_single", "single_phase_motor.*")),
            List.of("S.L1-B.l", "S.N-B.n", "B.l_out-M.l", "B.n_out-M.n", "S.PE-M.pe"), List.of());

    /** @param name in the wires, @param title language key, @param ids regular expression for the items that fit */
    public record Part(String name, String title, String ids) {
        static final String CONTACTOR = "contactor_\\d+a";
        static final Part SUPPLY = new Part("S", "supply", "creative_three_phase_source|transformer_3p_.*|transfer_switch|cable_entry");
        static final Part BREAKER = new Part("Q", "breaker", "breaker_3p|mccb|spring_breaker.*");
        static final Part THERMAL = new Part("F", "thermal", "thermal_relay(_big)?");
        static final Part SMPS = new Part("P", "smps", "smps_24v");
        static final Part TIMER = new Part("T", "timer", "time_relay");
        static final Part RESISTOR = new Part("R", "resistor", "rotor_resistor");
        static final Part CAGE = new Part("M", "motor", "three_phase_(brake_)?motor(?!_690v).*");
        static final Part RINGS = new Part("M", "motor_rings", "three_phase_slip_ring_motor_.*");

        public Component label() {
            return Component.translatable("switchgear.guide.part." + title);
        }
    }

    /** @param power whether the current of the machine flows through it */
    public record Wire(String fromPart, String fromTerminal, String toPart, String toTerminal, boolean power) {
    }

    public final List<Part> parts;
    public final List<Wire> wires = new ArrayList<>();

    GuideScheme(List<Part> parts, List<String> power, List<String> control) {
        this.parts = parts;
        for (String wire : power)
            add(wire, true);
        for (String wire : control)
            add(wire, false);
    }

    private void add(String wire, boolean power) {
        String[] ends = wire.split("-");
        String[] from = ends[0].split("\\."), to = ends[1].split("\\.");
        for (int i = 0; i < (wire.contains("*") ? 3 : 1); i++)
            wires.add(new Wire(from[0], phase(from[1], i), to[0], phase(to[1], i), power));
    }

    /** One of three terminals, or the one that is named. */
    private static String phase(String terminal, int i) {
        return switch (terminal) {
            case "l*", "t*", "L*" -> terminal.substring(0, 1) + (i + 1);
            // Two phases swapped
            case "r*" -> "l" + (3 - i);
            case "in*" -> "l" + (i + 1) + "_in";
            case "u*" -> new String[]{"u", "v", "w"}[i];
            // The other ends of the windings, as delta needs them
            case "x*" -> new String[]{"w2", "u2", "v2"}[i];
            case "ring*" -> new String[]{"ring_k", "ring_l", "ring_m"}[i];
            case "out1" -> "rk_out";
            case "out2" -> "rl_out";
            case "out3" -> "rm_out";
            default -> terminal;
        };
    }

    public int indexOf(String part) {
        for (int i = 0; i < parts.size(); i++)
            if (parts.get(i).name.equals(part))
                return i;
        throw new IllegalArgumentException(this + " has no " + part);
    }

    private String key() {
        return "switchgear.guide." + name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable(key());
    }

    /** What is left to do when everything is wired. */
    public Component note() {
        return Component.translatable(key() + ".note");
    }
}
