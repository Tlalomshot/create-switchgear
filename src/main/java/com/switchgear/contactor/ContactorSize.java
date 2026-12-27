package com.switchgear.contactor;

public enum ContactorSize {
    A25(25), A40(40), A95(95),
    /** For the big motors, over the thick bus. */
    A185(185), A300(300), A500(500);

    public final int amps;
    public final String id;

    ContactorSize(int amps) {
        this.amps = amps;
        this.id = "contactor_" + amps + "a";
    }

    /** Whether it carries more than the wires and the comb. */
    public boolean isBig() {
        return amps > 100;
    }

    /** [Ohm] What heats the cabinet. The contacts of the big ones are as warm at their rated current as those of 95 A. */
    double heating() {
        double share = Math.min(1, 95d / amps);
        return 0.001 * share * share;
    }
}