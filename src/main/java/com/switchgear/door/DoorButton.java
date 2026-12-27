package com.switchgear.door;

import net.minecraft.util.Mth;

/** Controls for the front of a door, or for the rail of a panel. Saved by their number, so new ones belong at the end. */
public enum DoorButton {
    /** Closes while it is pressed. */
    START("door_button_start", false, false, 0, 0),
    /** Opens while it is pressed. */
    STOP("door_button_stop", true, false, 0, 0),
    /** Opens and stays open until it is turned. */
    EMERGENCY("door_emergency_stop", true, true, 0, 0),
    /** Like START, with a head that is easy to hit. */
    MUSHROOM("door_button_mushroom", false, false, 0, 0),
    /** 1 - 0 - 2: joins its first terminal with one of the other two, or with none. */
    SELECTOR("door_selector", false, false, 3, 1),
    /** Between its ends lies a resistor, on which the third terminal is moved in steps of one percent. */
    POTENTIOMETER("door_potentiometer", false, false, 101, 0);

    /** [Ohm] from end to end. Small, so that the input of a drive does not pull the voltage down. */
    private static final double TRACK = 1_000;

    public final String id;
    private final boolean normallyClosed;
    public final boolean latching;
    /** Number of positions, or 0 if it is not turned. */
    public final int positions;
    public final int firstPosition;

    DoorButton(String id, boolean normallyClosed, boolean latching, int positions, int firstPosition) {
        this.id = id;
        this.normallyClosed = normallyClosed;
        this.latching = latching;
        this.positions = positions;
        this.firstPosition = firstPosition;
    }

    /** Those that are turned have a third terminal. */
    public boolean turns() {
        return positions > 0;
    }

    /** The contact between the first and the second terminal. */
    public boolean closed(boolean pressed, int position) {
        return this == SELECTOR ? position == 0 : normallyClosed != pressed;
    }

    /** The contact between the first and the third terminal. */
    public boolean secondClosed(int position) {
        return this == SELECTOR && position == 2;
    }

    /** @param right whether the right half was clicked, @param fine for single steps */
    public int turned(int position, boolean right, boolean fine) {
        int step = this == POTENTIOMETER && !fine ? 5 : 1;
        return Mth.clamp(position + (right ? step : -step), 0, positions - 1);
    }

    /** Clockwise. */
    public float degrees(int position) {
        return this == SELECTOR ? (position - 1) * 45 : this == POTENTIOMETER ? position * 2.7f - 135 : 0;
    }

    /** [Ohm] between the slider and the end with the high or the low voltage */
    public static double track(int position, boolean high) {
        return Math.max(0.5, TRACK * (high ? 100 - position : position) / 100);
    }

    /** What the position is called. */
    public String describe(int position) {
        return this == SELECTOR ? new String[]{"1", "0", "2"}[position] : "%" + position;
    }
}
