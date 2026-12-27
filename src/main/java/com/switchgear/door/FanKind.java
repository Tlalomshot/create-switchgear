package com.switchgear.door;

/** The voltage grows with the power, to match the power supplies or the mains. */
public enum FanKind {
    DC_12("fan_dc_12v", true, 12, 5, "fan_small"),
    DC_24("fan_dc_24v", true, 24, 12, "fan_small"),
    DC_36("fan_dc_36v", true, 36, 25, "fan_medium"),
    DC_48("fan_dc_48v", true, 48, 50, "fan_large"),
    AC_120("fan_ac_120v", false, 120, 30, "fan_medium"),
    AC_230("fan_ac_220v", false, 230, 60, "fan_large"),
    AC_400("fan_ac_380v", false, 400, 120, "fan_large");

    public final String id;
    public final boolean dc;
    public final int volts;
    public final int watts;
    /** Model of the blades. */
    public final String part;

    FanKind(String id, boolean dc, int volts, int watts, String part) {
        this.id = id;
        this.dc = dc;
        this.volts = volts;
        this.watts = watts;
        this.part = part;
    }

    /** [W/K] at full speed */
    public double cooling() {
        return 2.5 * watts;
    }
}