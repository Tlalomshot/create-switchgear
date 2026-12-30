package com.switchgear.elevator;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.elevator.ElevatorColumn;
import com.simibubi.create.content.contraptions.elevator.ElevatorContactBlockEntity;
import com.simibubi.create.content.contraptions.elevator.ElevatorContraption;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** The elevators of Create, and which controller belongs to them. */
public class Elevators {
    /** [blocks] Of a call station to the contact of its floor. */
    private static final int STATION_REACH = 8;
    private static final int STATION_HEIGHT = 2;
    /** [blocks] Of a controller to the shaft, sideways. */
    private static final int CONTROLLER_REACH = 32;
    /** [ticks] after which a controller that does not answer is gone */
    private static final int SILENCE = 5;

    private static final Map<Level, Map<ElevatorColumn.ColumnCoords, ElevatorControllerDevice>> CONTROLLERS = new WeakHashMap<>();

    private static boolean answers(Level level, ElevatorControllerDevice controller) {
        return controller != null && level.getGameTime() - controller.seen <= SILENCE && level.getGameTime() >= controller.seen;
    }

    /** @return whether it is the only one for this elevator */
    static boolean claim(Level level, ElevatorColumn.ColumnCoords column, ElevatorControllerDevice controller) {
        Map<ElevatorColumn.ColumnCoords, ElevatorControllerDevice> known = CONTROLLERS.computeIfAbsent(level, l -> new HashMap<>());
        ElevatorControllerDevice other = known.get(column);
        if (other != controller && answers(level, other))
            return false;
        known.put(column, controller);
        return true;
    }

    /** @return the controller of an elevator, if it runs */
    public static ElevatorControllerDevice controller(Level level, ElevatorColumn.ColumnCoords column) {
        ElevatorControllerDevice controller = CONTROLLERS.getOrDefault(level, Map.of()).get(column);
        return answers(level, controller) ? controller : null;
    }

    /** Where a floor of an elevator is. */
    public record Floor(ElevatorColumn.ColumnCoords column, BlockPos contact) {
    }

    private static Floor nearest(Level level, BlockPos pos, int reach, int height, java.util.function.Predicate<ElevatorColumn.ColumnCoords> wanted) {
        Floor best = null;
        double closest = Double.MAX_VALUE;
        for (var entry : ElevatorColumn.LOADED_COLUMNS.get(level).entrySet())
            for (BlockPos contact : wanted.test(entry.getKey()) ? entry.getValue().getContacts() : List.<BlockPos>of()) {
                int x = contact.getX() - pos.getX(), y = contact.getY() - pos.getY(), z = contact.getZ() - pos.getZ();
                if (Math.abs(x) > reach || Math.abs(z) > reach || Math.abs(y) > height)
                    continue;
                // Another height counts more, so that a station does not belong to the floor above it.
                double distance = x * x + z * z + 9d * y * y;
                if (distance < closest) {
                    closest = distance;
                    best = new Floor(entry.getKey(), contact);
                }
            }
        return best;
    }

    /** @return the floor that a call station belongs to, or null */
    public static Floor floorAt(Level level, BlockPos station) {
        return nearest(level, station, STATION_REACH, STATION_HEIGHT, column -> true);
    }

    /** @return whether no other controller runs this elevator */
    static boolean isFree(Level level, ElevatorColumn.ColumnCoords column, ElevatorControllerDevice controller) {
        ElevatorControllerDevice other = controller(level, column);
        return other == null || other == controller;
    }

    /** @return the closest elevator that no other controller runs, or null */
    static ElevatorColumn.ColumnCoords shaftAt(Level level, BlockPos panel, ElevatorControllerDevice controller) {
        Floor floor = nearest(level, panel, CONTROLLER_REACH, level.getHeight(), column -> isFree(level, column, controller));
        return floor == null ? null : floor.column;
    }

    /** @return the car in this shaft, or null if it was not assembled */
    static AbstractContraptionEntity car(Level level, ElevatorColumn.ColumnCoords column) {
        // The contact of the car is right in front of those of the floors.
        BlockPos inside = new BlockPos(column.x(), 0, column.z()).relative(column.side());
        AABB shaft = new AABB(inside.getX(), level.getMinBuildHeight(), inside.getZ(), inside.getX() + 1, level.getMaxBuildHeight(), inside.getZ() + 1);
        List<AbstractContraptionEntity> cars = level.getEntitiesOfClass(AbstractContraptionEntity.class, shaft.inflate(0.5, 0, 0.5),
                car -> car.getContraption() instanceof ElevatorContraption elevator && column.equals(elevator.getGlobalColumn()));
        return cars.isEmpty() ? null : cars.getFirst();
    }

    /** What the floor of a contact is called in the elevator of Create. */
    static String name(Level level, BlockPos contact) {
        return level.isLoaded(contact) && level.getBlockEntity(contact) instanceof ElevatorContactBlockEntity be ? be.shortName : "";
    }
}
