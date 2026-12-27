package com.switchgear.rcd;

public enum RcdType {
    LIFE(30), FIRE(300);

    /** Residual current that trips it. */
    public final int milliamps;
    public final String id;

    RcdType(int milliamps) {
        this.milliamps = milliamps;
        this.id = "rcd_" + milliamps + "ma";
    }

    public double amps() {
        return milliamps / 1000d;
    }
}