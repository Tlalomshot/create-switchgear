package com.switchgear.field;

import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/** Devices outside of the cabinet. The models stand on their south side. */
public enum FieldKind {
    /** Closes when the tank behind it is full enough. */
    FLOAT_SWITCH("float_switch", Block.box(5, 0.5, 9, 11, 11, 16), nodes(10, 10.85f, 13.5f, 8, 10.85f, 13.5f, 6, 10.85f, 13.5f), "com", "no", "nc"),
    /** Closes when something is in front of it. */
    LIMIT_SWITCH("limit_switch", Block.box(5, 4, 9, 11, 12, 16), nodes(10, 11.85f, 13.5f, 8, 11.85f, 13.5f, 6, 11.85f, 13.5f), "com", "no", "nc"),
    /** Closes when it is dark. */
    LIGHT_SENSOR("light_sensor", Block.box(5, 5, 10, 11, 11, 16), nodes(10, 10.85f, 14.5f, 8, 10.85f, 14.5f, 6, 10.85f, 14.5f), "com", "no", "nc"),
    /** Closes when metal is right in front of it. */
    INDUCTIVE_SENSOR("inductive_sensor", Block.box(5, 5, 7, 11, 11, 16), nodes(10, 10.85f, 14.5f, 8, 10.85f, 14.5f, 6, 10.85f, 14.5f), "com", "no", "nc"),
    /** Closes when something is in its beam. */
    PHOTO_SENSOR("photo_sensor", Block.box(5, 4, 9.6, 11, 11, 16), nodes(10, 11.45f, 14.5f, 8, 11.45f, 14.5f, 6, 11.45f, 14.5f), "com", "no", "nc"),
    /** Closes when the block behind it is hot enough. */
    TEMPERATURE_SENSOR("temperature_sensor", Block.box(4, 4, 11.4, 12, 12, 16), nodes(10, 12.45f, 14.5f, 8, 12.45f, 14.5f, 6, 12.45f, 14.5f), "com", "no", "nc"),
    SIREN("siren", Shapes.or(Block.box(4, 4, 13, 12, 11.4, 16), Block.box(5, 5, 9, 11, 11, 13), Block.box(4.4, 4.4, 6, 11.6, 11.6, 9)),
            nodes(9.5f, 11.9f, 14.5f, 6.5f, 11.9f, 14.5f), "a1", "a2"),
    SIGNAL_TOWER("signal_tower", Shapes.or(Block.box(5, 5, 2, 11, 11, 16)), nodes(11, 10.85f, 15, 9, 10.85f, 15, 7, 10.85f, 15, 5, 10.85f, 15), "red", "yellow", "green", "com"),
    /** Two supplies, one load, and a contact that starts the generator. */
    TRANSFER_SWITCH("transfer_switch", Block.box(1, 1, 9.4, 15, 15, 16), nodes(
            14.2f, 14.2f, 9.6f, 12.6f, 14.2f, 9.6f, 11, 14.2f, 9.6f, 9.4f, 14.2f, 9.6f,
            6.6f, 14.2f, 9.6f, 5, 14.2f, 9.6f, 3.4f, 14.2f, 9.6f, 1.8f, 14.2f, 9.6f,
            14.2f, 1.8f, 9.6f, 12.6f, 1.8f, 9.6f, 11, 1.8f, 9.6f, 9.4f, 1.8f, 9.6f,
            4.6f, 1.8f, 9.6f, 2.6f, 1.8f, 9.6f),
            "mains_l1", "mains_l2", "mains_l3", "mains_n", "gen_l1", "gen_l2", "gen_l3", "gen_n", "t1", "t2", "t3", "n_out", "start_1", "start_2"),
    /** Calls an elevator of Create, and shows where it is. */
    ELEVATOR_STATION("elevator_station", Block.box(4.6, 2, 13.8, 11.4, 14, 16), nodes(9.6f, 14.45f, 15.2f, 6.4f, 14.45f, 15.2f), "plus", "minus"),
    /** A bag of soil that calls itself an earth. */
    GROUND_BAG("ground_bag", Shapes.or(Block.box(5.6, 8.6, 13.4, 10.4, 14.4, 16), Block.box(4, 1, 13.8, 12, 9.6, 16)), nodes(8, 14.9f, 14.6f), "pe");

    public final String id;
    private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
    /** From the center of the block */
    private final Vec3[] nodes;
    final String[] nodeNames;

    FieldKind(String id, VoxelShape shape, Vec3[] nodes, String... nodeNames) {
        this.id = id;
        // What is clicked on decides which terminal is meant, so they are a part of the shape.
        if (!id.equals("transfer_switch"))
            for (Vec3 node : nodes)
                shape = Shapes.or(shape, Shapes.create(AABB.ofSize(node.add(0.5, 0.5, 0.5), 1.2 / 16, 1.2 / 16, 1.2 / 16)));
        for (Direction facing : Direction.values()) {
            VoxelShape turned = Shapes.empty();
            for (AABB box : shape.toAabbs())
                turned = Shapes.or(turned, Shapes.create(new AABB(turn(box.getMinPosition().subtract(0.5, 0.5, 0.5), facing), turn(box.getMaxPosition().subtract(0.5, 0.5, 0.5), facing)).move(0.5, 0.5, 0.5)));
            shapes.put(facing, turned);
        }
        this.nodes = nodes;
        this.nodeNames = nodeNames;
    }

    private static Vec3[] nodes(float... c) {
        Vec3[] nodes = new Vec3[c.length / 3];
        for (int i = 0; i < nodes.length; i++)
            nodes[i] = new Vec3(c[3 * i] - 8, c[3 * i + 1] - 8, c[3 * i + 2] - 8).scale(1 / 16d);
        return nodes;
    }

    /** Turns it as the blockstate turns the model. The helpers of Create turn it differently on floors and ceilings. */
    private static Vec3 turn(Vec3 v, Direction facing) {
        return switch (facing) {
            case NORTH -> v;
            case EAST -> new Vec3(-v.z, v.y, v.x);
            case SOUTH -> new Vec3(-v.x, v.y, -v.z);
            case WEST -> new Vec3(v.z, v.y, -v.x);
            case UP -> new Vec3(v.x, -v.z, v.y);
            case DOWN -> new Vec3(v.x, v.z, -v.y);
        };
    }

    VoxelShape shape(Direction facing) {
        return shapes.get(facing);
    }

    int nodeCount() {
        return nodes.length;
    }

    /** @return null if there is no such terminal */
    Vec3 node(int id, Direction facing) {
        return id < 0 || id >= nodes.length ? null : turn(nodes[id], facing).add(0.5, 0.5, 0.5);
    }

    public boolean isSensor() {
        return ordinal() <= TEMPERATURE_SENSOR.ordinal();
    }

    /** What a click chooses from, null for nothing. */
    public int[] settings() {
        return switch (this) {
            case FLOAT_SWITCH -> new int[]{25, 50, 75, 90, 100};
            case LIGHT_SENSOR -> new int[]{3, 5, 7, 9, 11};
            // [blocks]
            case PHOTO_SENSOR -> new int[]{1, 2, 4, 8, 16};
            // [degrees C]
            case TEMPERATURE_SENSOR -> new int[]{10, 30, 50, 70, 90, 120, 200, 400, 600};
            default -> null;
        };
    }

    /** One of the {@link #settings}. */
    public MutableComponent describe(int setting) {
        return switch (this) {
            case FLOAT_SWITCH -> Component.literal("%" + setting);
            case PHOTO_SENSOR -> Component.translatable("switchgear.goggles.blocks", setting);
            case TEMPERATURE_SENSOR -> Component.literal(setting + " \u00b0C");
            default -> Component.literal(Integer.toString(setting));
        };
    }

    /** What moves past quickly has to be looked for in every tick. */
    boolean isQuick() {
        return this == INDUCTIVE_SENSOR || this == PHOTO_SENSOR;
    }
}