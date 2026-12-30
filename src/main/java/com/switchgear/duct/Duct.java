package com.switchgear.duct;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * A piece of a wire duct at the edge of a panel.
 *
 * @param wide whether it takes the room of two panels. Then it belongs to the lower or right one of them.
 * @param flat whether it stands on a wall of the cabinet, where there is less room behind its cover
 * @param wallLow and wallHigh whether one that lies has to cross a wall to go on at that end
 */
public record Duct(BlockPos pos, Direction facing, Edge edge, boolean wide, boolean flat, boolean wallLow, boolean wallHigh) {
    public Duct(BlockPos pos, Direction facing, Edge edge, boolean wide, boolean flat) {
        this(pos, facing, edge, wide, flat, false, false);
    }

    /** @return whether the way from here to the next one leads over a wall */
    boolean crossesWallTo(Duct next) {
        for (boolean high : new boolean[]{false, true})
            if ((high ? wallHigh : wallLow) && (corner(high).equals(next.corner(false)) || corner(high).equals(next.corner(true))))
                return true;
        return false;
    }
    /** [blocks] that every panel has beside its devices */
    public static final double ROOM = 2 / 16d;
    /** [blocks] from the edge of the cabinet to the wires in one that is not wide. They are two pixels thick and must stay inside. */
    private static final double LYING = 1.5 / 16, STANDING = 1.08 / 16;
    /** [blocks] that one at the upper or lower edge of a cabinet is larger, up to the devices */
    private static final double MORE = 0.9 / 16;

    /** Where two of them can meet, on the front of the panels. Across it grows to the left. */
    public record Corner(int across, int up, Direction facing, int depth) {
    }

    /** The whole number at which the panel ends there */
    private int line() {
        return (edge.stands() ? along(pos, facing.getClockWise()) : pos.getY()) + (edge.isHigh() ? 1 : 0);
    }

    /** The column of one that lies, or the row of one that stands */
    int cell() {
        return edge.stands() ? pos.getY() : along(pos, facing.getClockWise());
    }

    /** Height of one that lies, or how far across one that stands is */
    double middle() {
        double inset = edge.stands() ? STANDING : LYING;
        return wide ? line() : line() + (edge.isHigh() ? -inset : inset);
    }

    double half() {
        return wide ? ROOM : edge.stands() ? ROOM - STANDING : ROOM + MORE - LYING;
    }

    /** @param high the upper or, seen from the front, the left end */
    public Corner corner(boolean high) {
        int along = cell() + (high ? 1 : 0), depth = along(pos, facing.getOpposite());
        return edge.stands() ? new Corner(line(), along, facing, depth) : new Corner(along, line(), facing, depth);
    }

    static int along(BlockPos pos, Direction axis) {
        return pos.getX() * axis.getStepX() + pos.getZ() * axis.getStepZ();
    }
}