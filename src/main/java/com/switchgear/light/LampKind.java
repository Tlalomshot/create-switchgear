package com.switchgear.light;

import com.switchgear.field.FieldKind;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/** Those that turn have models that are mounted on their south side. The others only stand or hang in one way. */
public enum LampKind {
    CEILING("ceiling_lamp", 24, new double[][]{{1.6, 8, 15.2}, {14.4, 8, 15.2}},
            Block.box(2, 2, 14, 14, 14, 16), Shapes.or(Block.box(3, 3, 14, 13, 13, 16), Block.box(4.6, 4.6, 8, 11.4, 11.4, 14)), Block.box(2, 2, 12.8, 14, 14, 16)),
    HANGING("hanging_lamp", 15, new double[][]{{4.6, 15.2, 8}, {11.4, 15.2, 8}},
            hanging(3, 3.9, 7.6), hanging(5.7, 1.3, 9.4), hanging(2.3, 2.4, 8.6)),
    WALL("wall_lamp", 10, new double[][]{{4.6, 8, 15.2}, {11.4, 8, 15.2}},
            Block.box(6, 4.2, 11, 10, 11.8, 16), Shapes.or(Block.box(6.4, 3.4, 15, 9.6, 9, 16), Block.box(5.2, 5.4, 8.2, 10.8, 13.7, 14)),
            Shapes.or(Block.box(5.6, 3, 15, 10.4, 12, 16), Block.box(4.2, 4.6, 8.2, 11.8, 11.8, 15))),
    /** Two blocks high. The light is in the upper one. */
    FLOOR("floor_lamp", 15, new double[][]{{7, 1.2, 12.4}, {9, 1.2, 12.4}},
            standing(4.6), standing(4.4), Block.box(2.5, 0, 2.5, 13.5, 16, 13.5));

    public final String id;
    /** [W] at {@link LampDevice#VOLTS} */
    public final int watts;
    private final Vec3[] nodes;
    private final Map<HomeStyle, Map<Direction, VoxelShape>> shapes = new EnumMap<>(HomeStyle.class);

    LampKind(String id, int watts, double[][] nodes, VoxelShape... looks) {
        this.id = id;
        this.watts = watts;
        this.nodes = new Vec3[nodes.length];
        for (int i = 0; i < nodes.length; i++)
            this.nodes[i] = new Vec3(nodes[i][0], nodes[i][1], nodes[i][2]).scale(1 / 16d);
        for (HomeStyle style : HomeStyle.values()) {
            VoxelShape shape = looks[style.ordinal()];
            for (Vec3 node : this.nodes)
                shape = Shapes.or(shape, Shapes.create(AABB.ofSize(node, 1.4 / 16, 1.4 / 16, 1.4 / 16)));
            Map<Direction, VoxelShape> turned = new EnumMap<>(Direction.class);
            for (Direction facing : Direction.values())
                turned.put(facing, turns() ? turn(shape, facing) : shape);
            shapes.put(style, turned);
        }
    }

    private static VoxelShape hanging(double from, double bottom, double top) {
        return Shapes.or(Block.box(6, 15, 6, 10, 16, 10), Block.box(7.5, top, 7.5, 8.5, 15, 8.5), Block.box(from, bottom, from, 16 - from, top, 16 - from));
    }

    private static VoxelShape standing(double from) {
        return Shapes.or(Block.box(from, 0, from, 16 - from, 1.8, 16 - from), Block.box(7.4, 1.8, 7.4, 8.6, 16, 8.6));
    }

    static VoxelShape turn(VoxelShape shape, Direction facing) {
        VoxelShape turned = Shapes.empty();
        for (AABB box : shape.toAabbs())
            turned = Shapes.or(turned, Shapes.create(new AABB(turn(box.getMinPosition(), facing), turn(box.getMaxPosition(), facing))));
        return turned;
    }

    static Vec3 turn(Vec3 point, Direction facing) {
        return FieldKind.turn(point.subtract(0.5, 0.5, 0.5), facing).add(0.5, 0.5, 0.5);
    }

    /** Also asked while the constants are still being made, so it cannot compare with them. */
    public boolean turns() {
        return ordinal() == 0 || ordinal() == 2;
    }

    /** @param face that was clicked on */
    Direction facing(Direction face, Direction player) {
        return switch (this) {
            case CEILING -> face;
            case WALL -> face.getAxis().isHorizontal() ? face : player.getOpposite();
            case HANGING -> Direction.DOWN;
            case FLOOR -> Direction.UP;
        };
    }

    VoxelShape shape(HomeStyle style, Direction facing) {
        return shapes.get(style).get(facing);
    }

    int nodeCount() {
        return nodes.length;
    }

    /** @return null if there is no such terminal */
    Vec3 node(int id, Direction facing) {
        return id < 0 || id >= nodes.length ? null : turns() ? turn(nodes[id], facing) : nodes[id];
    }
}
