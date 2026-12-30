package com.switchgear.light;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/** All have one terminal above and two below. Seen from the front, x grows to the left. */
public enum SwitchKind {
    /** Always connects one of the two, so that two of them can switch the same lamp. */
    SINGLE("light_switch", 10, "com", "switch_on", "switch_off"),
    /** Two switches with a common supply */
    DOUBLE("double_light_switch", 10, "l", "switch_left", "switch_right"),
    DIMMER("light_dimmer", 2, "l", "dimmer_out", "n");

    private static final Vec3[] NODES = {new Vec3(8, 11.6, 15.2).scale(1 / 16d), new Vec3(9.8, 4.4, 15.2).scale(1 / 16d), new Vec3(6.2, 4.4, 15.2).scale(1 / 16d)};
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);

    static {
        VoxelShape shape = Block.box(5, 5, 14, 11, 11, 16);
        for (Vec3 node : NODES)
            shape = Shapes.or(shape, Shapes.create(AABB.ofSize(node, 1.4 / 16, 1.4 / 16, 1.4 / 16)));
        for (Direction facing : Direction.Plane.HORIZONTAL)
            SHAPES.put(facing, LampKind.turn(shape, facing));
    }

    public final String id;
    /** What its contacts carry for as long as one likes */
    public final int amps;
    final String[] nodeNames;

    SwitchKind(String id, int amps, String... nodeNames) {
        this.id = id;
        this.amps = amps;
        this.nodeNames = nodeNames;
    }

    static VoxelShape shape(Direction facing) {
        return SHAPES.get(facing);
    }

    static int nodeCount() {
        return NODES.length;
    }

    /** @return null if there is no such terminal */
    static Vec3 node(int id, Direction facing) {
        return id < 0 || id >= NODES.length ? null : LampKind.turn(NODES[id], facing);
    }
}
