package com.switchgear.contactor;

public enum ContactorSize {
    A25(25), A40(40), A95(95);

    public final int amps;
    public final String id;

    ContactorSize(int amps) {
        this.amps = amps;
        this.id = "contactor_" + amps + "a";
    }
}