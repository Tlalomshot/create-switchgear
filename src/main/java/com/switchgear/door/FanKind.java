package com.switchgear.door;

import com.switchgear.Switchgear;

/** Doors save the number of their fan, so new ones belong at the end. */
public enum FanKind {
    /** Nobody makes 12, 36 and 48 V any more. These only turn in old doors. */
    DC_12("fan_dc_12v", true, 12, 5, "fan_small"),
    DC_24("fan_dc_24v", true, 24, 12, "fan_small"),
    DC_36("fan_dc_36v", true, 36, 25, "fan_medium"),
    DC_48("fan_dc_48v", true, 48, 50, "fan_large"),
    AC_120("fan_ac_120v", false, 120, 30, "fan_medium"),
    AC_230("fan_ac_220v", false, 230, 60, "fan_large"),
    AC_400("fan_ac_380v", false, 400, 120, "fan_large"),

    /** Five times as strong, for converters and big transformers. */
    STRONG_DC_24("strong_fan_dc_24v", true, 24, 60, 0x4f86dd),
    STRONG_AC_120("strong_fan_ac_120v", false, 120, 150, 0xe9e9e9),
    STRONG_AC_230("strong_fan_ac_230v", false, 230, 300, 0xeccb78),
    STRONG_AC_400("strong_fan_ac_400v", false, 400, 600, 0xd8404a);

    public final String id;
    public final boolean dc;
    public final int volts;
    public final int watts;
    /** Model of the blades. */
    public final String part;
    public final boolean strong;
    /** Of the corners, only for the strong ones. */
    public final int color;

    FanKind(String id, boolean dc, int volts, int watts, String part) {
        this(id, dc, volts, watts, part, false, 0xffffff);
    }

    FanKind(String id, boolean dc, int volts, int watts, int color) {
        this(id, dc, volts, watts, "fan_strong", true, color);
    }

    FanKind(String id, boolean dc, int volts, int watts, String part, boolean strong, int color) {
        this.id = id;
        this.dc = dc;
        this.volts = volts;
        this.watts = watts;
        this.part = part;
        this.strong = strong;
        this.color = color;
    }

    public boolean retired() {
        return Switchgear.RETIRED.contains(id);
    }

    /** [W/K] at full speed */
    public double cooling() {
        return 2.5 * watts;
    }
}