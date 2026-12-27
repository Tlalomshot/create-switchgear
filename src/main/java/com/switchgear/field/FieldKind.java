package com.switchgear.field;

import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Devices outside of the cabinet. The models stand on their south side. */
public enum FieldKind {
    /** Closes when the tank behind it is full enough. */
    FLOAT_SWITCH("float_switch", Block.box(5, 0.5, 9, 11, 11, 16), nodes(10, 11.3f, 13.5f, 8, 11.3f, 13.5f, 6, 11.3f, 13.5f), "com", "no", "nc"),
    /** Closes when something is in front of it. */
    LIMIT_SWITCH("limit_switch", Block.box(5, 4, 9, 11, 12, 16), nodes(10, 12.3f, 13.5f, 8, 12.3f, 13.5f, 6, 12.3f, 13.5f), "com", "no", "nc"),
    /** Closes when it is dark. */
    LIGHT_SENSOR("light_sensor", Block.box(5, 5, 10, 11, 11, 16), nodes(10, 11.3f, 14.5f, 8, 11.3f, 14.5f, 6, 11.3f, 14.5f), "com", "no", "nc"),
    /** Closes when metal is right in front of it. */
    INDUCTIVE_SENSOR("inductive_sensor", Block.box(5, 5, 7, 11, 11, 16), nodes(10, 11.3f, 14.5f, 8, 11.3f, 14.5f, 6, 11.3f, 14.5f), "com", "no", "nc"),
    /** Closes when something is in its beam. */
    PHOTO_SENSOR("photo_sensor", Block.box(5, 4, 9.6, 11, 11, 16), nodes(10, 11.9f, 14.5f, 8, 11.9f, 14.5f, 6, 11.9f, 14.5f), "com", "no", "nc"),
    /** Closes when the block behind it is hot enough. */
    TEMPERATURE_SENSOR("temperature_sensor", Block.box(4, 4, 11.4, 12, 12, 16), nodes(10, 12.9f, 14.5f, 8, 12.9f, 14.5f, 6, 12.9f, 14.5f), "com", "no", "nc"),
    SIREN("siren", Block.box(4, 4, 6, 12, 12, 16), nodes(9.5f, 12.3f, 14.5f, 6.5f, 12.3f, 14.5f), "a1", "a2"),
    SIGNAL_TOWER("signal_tower", Shapes.or(Block.box(5, 5, 2, 11, 11, 16)), nodes(11, 11.3f, 15, 9, 11.3f, 15, 7, 11.3f, 15, 5, 11.3f, 15), "red", "yellow", "green", "com"),
    /** Two supplies, one load, and a contact that starts the generator. */
    TRANSFER_SWITCH("transfer_switch", Block.box(1, 1, 9.4, 15, 15, 16), nodes(
            14.2f, 14.2f, 9.6f, 12.6f, 14.2f, 9.6f, 11, 14.2f, 9.6f, 9.4f, 14.2f, 9.6f,
            6.6f, 14.2f, 9.6f, 5, 14.2f, 9.6f, 3.4f, 14.2f, 9.6f, 1.8f, 14.2f, 9.6f,
            14.2f, 1.8f, 9.6f, 12.6f, 1.8f, 9.6f, 11, 1.8f, 9.6f, 9.4f, 1.8f, 9.6f,
            4.6f, 1.8f, 9.6f, 2.6f, 1.8f, 9.6f),
            "mains_l1", "mains_l2", "mains_l3", "mains_n", "gen_l1", "gen_l2", "gen_l3", "gen_n", "t1", "t2", "t3", "n_out", "start_1", "start_2");

    public final String id;
    final VoxelShape shape;
    final NodeConfigurator nodes;
    final String[] nodeNames;

    FieldKind(String id, VoxelShape shape, NodeConfigurator nodes, String... nodeNames) {
        this.id = id;
        this.shape = shape;
        this.nodes = nodes;
        this.nodeNames = nodeNames;
    }

    private static NodeConfigurator nodes(float... c) {
        NodeConfigurator.Builder builder = new NodeConfigurator.Builder();
        for (int i = 0; i < c.length; i += 3)
            builder.add(c[i], c[i + 1], c[i + 2]);
        return builder.simple(Direction.NORTH);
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

    /** What moves past quickly has to be looked for in every tick. */
    boolean isQuick() {
        return this == INDUCTIVE_SENSOR || this == PHOTO_SENSOR;
    }
}