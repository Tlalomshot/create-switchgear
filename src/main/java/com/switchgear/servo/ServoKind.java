package com.switchgear.servo;

public enum ServoKind {
    /** Turns to an angle and stays there. */
    POSITION("servo_motor", 180, 1, "deg", 0, 90),
    /** Turns on and on with a steady speed. */
    CONTINUOUS("continuous_servo_motor", 128, 2, "rpm", 0, 32);

    /** [RPM] of the one that goes to an angle. */
    static final double MAX_RPM = 32;
    /** [SU] at any speed */
    static final int POWER = 16_384;

    public final String id;
    /** Steps in the menu, and what one of them means. */
    final int steps;
    final int step;
    final String unit;
    final int[] defaults;

    ServoKind(String id, int steps, int step, String unit, int without, int with) {
        this.id = id;
        this.steps = steps;
        this.step = step;
        this.unit = unit;
        this.defaults = new int[]{without, with};
    }

    /** Clockwise is positive, seen from the front. */
    String format(int value) {
        String arrow = value > 0 ? "\u21bb " : value < 0 ? "\u21ba " : "";
        return arrow + Math.abs(value) + (this == POSITION ? "\u00b0" : " RPM");
    }
}