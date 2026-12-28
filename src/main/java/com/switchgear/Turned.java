package com.switchgear;

import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * Shapes and terminals of blocks whose models face north, turned to all six sides as the block states turn the models. The
 * helpers of Create turn them the other way round on floors and ceilings.
 */
public class Turned {
    private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);

    public Turned(VoxelShape north) {
        for (Direction facing : Direction.values()) {
            VoxelShape turned = Shapes.empty();
            for (AABB box : north.toAabbs())
                turned = Shapes.or(turned, Shapes.create(new AABB(point(box.getMinPosition(), facing), point(box.getMaxPosition(), facing))));
            shapes.put(facing, turned);
        }
    }

    public VoxelShape get(Direction facing) {
        return shapes.get(facing);
    }

    /** @param v from the middle of the block */
    public static Vec3 direction(Vec3 v, Direction facing) {
        return switch (facing) {
            case NORTH -> v;
            case EAST -> new Vec3(-v.z, v.y, v.x);
            case SOUTH -> new Vec3(-v.x, v.y, -v.z);
            case WEST -> new Vec3(v.z, v.y, -v.x);
            case UP -> new Vec3(v.x, -v.z, v.y);
            case DOWN -> new Vec3(v.x, v.z, -v.y);
        };
    }

    /** @param v from the corner of the block */
    public static Vec3 point(Vec3 v, Direction facing) {
        return direction(v.subtract(0.5, 0.5, 0.5), facing).add(0.5, 0.5, 0.5);
    }

    /** @return null if there is no such terminal */
    public static Vec3 node(NodeConfigurator nodes, Direction facing, int id) {
        Vec3 north = nodes.getNodePos(Direction.NORTH, id);
        return north == null ? null : point(north, facing);
    }

    public static Map<Integer, Vec3> nodes(NodeConfigurator nodes, Direction facing) {
        Map<Integer, Vec3> turned = new HashMap<>();
        nodes.getNodes(Direction.NORTH).forEach((id, at) -> turned.put(id, point(at, facing)));
        return turned;
    }
}
