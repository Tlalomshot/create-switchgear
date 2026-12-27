package com.switchgear.plc;

import java.util.function.UnaryOperator;

/** Programs to start from. Stop buttons are closed until somebody presses them, so their inputs are on while all is well. */
public enum PlcTemplate {
    START_STOP("Q1 = (I1 OR Q1) AND I2"),
    /** The second output follows later. */
    DELAYED("Q1 = (I1 OR Q1) AND I2\nT1 = TON(Q1, 5)\nQ2 = T1"),
    /** The second output runs on. */
    RUN_ON("Q1 = (I1 OR Q1) AND I2\nT1 = TOF(Q1, 10)\nQ2 = T1"),
    REVERSING("Q1 = (I1 OR Q1) AND I3 AND NOT Q2\nQ2 = (I2 OR Q2) AND I3 AND NOT Q1"),
    /** With a pause between star and delta, so that both contactors are never closed together. */
    STAR_DELTA("Q1 = (I1 OR Q1) AND I2\nT1 = TON(Q1, 4)\nT2 = TON(Q1, 4.3)\nQ2 = Q1 AND NOT T1\nQ3 = T2"),
    ONE_BUTTON("M1 = RISE(I1)\nQ1 = Q1 XOR M1"),
    MANUAL_AUTO("Q1 = I1 OR (I2 AND I3)"),
    TANK("Q1 = (NOT I1 OR Q1) AND NOT I2"),
    COUNTER("C1 = CTU(I1, I2, 5)\nQ1 = C1"),
    BLINKER("T1 = TON(NOT T1, 0.5)\nM1 = M1 XOR T1\nQ1 = I1 AND M1"),
    TRAFFIC_LIGHT("T1 = TON(NOT T3, 5)\nT2 = TON(T1, 1)\nT3 = TON(T2, 5)\nQ1 = NOT T1\nQ2 = T1 AND NOT T2\nQ3 = T2"),
    /** Both with an operator panel instead of buttons. */
    OPERATOR("Q1 = (H1 OR Q1) AND NOT H2"),
    BATCH("Q1 = (H1 OR Q1) AND NOT H2 AND NOT C1\nC1 = CTU(I1, H1, 10)");

    private final String program;

    PlcTemplate(String program) {
        this.program = program;
    }

    private String key() {
        return "switchgear.plc.template." + name().toLowerCase(java.util.Locale.ROOT);
    }

    public String nameKey() {
        return key();
    }

    public String descriptionKey() {
        return key() + ".description";
    }

    /** One line for every terminal. */
    public String wiringKey() {
        return key() + ".wiring";
    }

    /** The program with its wiring as comments, in the language of the player. */
    public String text(UnaryOperator<String> translate) {
        StringBuilder text = new StringBuilder("# " + translate.apply(nameKey()) + "\n");
        for (String line : translate.apply(wiringKey()).split("\n"))
            text.append("# ").append(line).append("\n");
        String code = program;
        for (String word : new String[]{"AND", "OR", "NOT"})
            code = code.replaceAll("\\b" + word + "\\b", translate.apply("switchgear.plc.word." + word.toLowerCase(java.util.Locale.ROOT)));
        return text.append(code).append("\n").toString();
    }
}
