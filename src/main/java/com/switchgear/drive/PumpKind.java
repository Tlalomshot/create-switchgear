package com.switchgear.drive;

import com.switchgear.motor.MotorKind;

/** The faster ones need more than their share of force, and motors that have it. */
public enum PumpKind {
    /** As fast as the pump of Create. Even the smallest single phase motor turns it. */
    MOTOR("motor_pump", 1, 24),
    /** For the blue motors, from 7.5 kW. The green ones are strong enough too. */
    POOL("pool_pump", 1.5f, 192),
    /** Only for the green motors, from 20 kW, and the red ones for 690 V. */
    INDUSTRIAL("industrial_pump", 3, 640);

    public final String id;
    /** Compared with the pump of Create at the same speed. */
    public final float flow;
    /** [SU] per RPM */
    public final float load;

    PumpKind(String id, float flow, float load) {
        this.id = id;
        this.flow = flow;
        this.load = load;
    }

    public boolean fits(MotorKind motor) {
        return switch (this) {
            case MOTOR -> true;
            case POOL -> motor.isBlue() || motor.isGreen() || motor.isHighVoltage();
            case INDUSTRIAL -> motor.isGreen() || motor.isHighVoltage();
        };
    }

    /** [mB] per second */
    public int millibuckets(float rpm) {
        return Math.round(Math.abs(rpm) * flow / 2) * 20;
    }
}
