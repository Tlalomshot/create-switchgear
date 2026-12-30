package com.switchgear.duct;

import net.minecraft.core.Direction;

/** The sides of a panel, seen from its front, against the clock. Between the devices of two panels there is room for a duct. */
public enum Edge {
    TOP, LEFT, BOTTOM, RIGHT;

    public int bit() {
        return 1 << ordinal();
    }

    /** Set while the cover is off */
    public int openBit() {
        return 16 << ordinal();
    }

    public Edge next() {
        return values()[(ordinal() + 1) % 4];
    }

    public Edge before() {
        return values()[(ordinal() + 3) % 4];
    }

    public Edge opposite() {
        return values()[(ordinal() + 2) % 4];
    }

    public boolean stands() {
        return this == LEFT || this == RIGHT;
    }

    /** At the end of the axis, which goes up or, seen from the front, to the left */
    public boolean isHigh() {
        return this == TOP || this == LEFT;
    }

    public Direction direction(Direction facing) {
        return switch (this) {
            case TOP -> Direction.UP;
            case BOTTOM -> Direction.DOWN;
            case LEFT -> facing.getClockWise();
            case RIGHT -> facing.getCounterClockWise();
        };
    }
}