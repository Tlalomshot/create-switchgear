package com.switchgear.elevator;

import net.minecraft.nbt.CompoundTag;

import java.util.List;
import java.util.TreeSet;
import java.util.function.IntPredicate;

/**
 * The calls for one elevator, by the height of their floor. It goes on in one direction while there is something to do there,
 * and picks up whoever wants to go the same way.
 */
public class ElevatorQueue {
    private final TreeSet<Integer> cabin = new TreeSet<>();
    private final TreeSet<Integer> up = new TreeSet<>();
    private final TreeSet<Integer> down = new TreeSet<>();
    /** 1 = up, -1 = down, 0 = nothing to do */
    private int direction;

    public void addCabin(int floor) {
        cabin.add(floor);
    }

    public void addHall(int floor, boolean upwards) {
        (upwards ? up : down).add(floor);
    }

    public boolean isCalled(int floor, boolean upwards) {
        return (upwards ? up : down).contains(floor);
    }

    private TreeSet<Integer> all() {
        TreeSet<Integer> all = new TreeSet<>(cabin);
        all.addAll(up);
        all.addAll(down);
        return all;
    }

    /** Number of floors that it still has to visit. */
    public int size() {
        return all().size();
    }

    public int direction() {
        return direction;
    }

    public void clear() {
        cabin.clear();
        up.clear();
        down.clear();
        direction = 0;
    }

    /** Forgets the floors that are gone or out of reach. */
    public void keep(IntPredicate exists) {
        for (TreeSet<Integer> calls : List.of(cabin, up, down))
            calls.removeIf(floor -> !exists.test(floor));
    }

    /** @return the closest floor in this direction that somebody waits for who wants to go there too, or null */
    private Integer closest(int from, int towards, int margin) {
        Integer best = null;
        for (TreeSet<Integer> calls : List.of(cabin, towards > 0 ? up : down))
            for (int floor : calls)
                if ((floor - from) * towards >= margin && (best == null || (best - floor) * towards > 0))
                    best = floor;
        return best;
    }

    /** For a standing car. @return the next floor, or null */
    public Integer next(int from) {
        TreeSet<Integer> all = all();
        all.remove(from);
        if (all.isEmpty()) {
            direction = 0;
            return null;
        }
        if (direction == 0) {
            int nearest = all.first();
            for (int floor : all)
                if (Math.abs(floor - from) < Math.abs(nearest - from))
                    nearest = floor;
            direction = nearest > from ? 1 : -1;
        }
        if (direction > 0 ? all.last() < from : all.first() > from)
            direction = -direction;
        Integer same = closest(from, direction, 1);
        // Otherwise the last one who wants to go back.
        return same != null ? same : direction > 0 ? all.last() : all.first();
    }

    /** For a moving car. @return a floor before the target where it can still stop, or the target */
    public int onTheWay(double from, int target, int margin) {
        int towards = target > from ? 1 : -1;
        Integer stop = closest((int) (towards > 0 ? Math.floor(from) : Math.ceil(from)), towards, margin);
        return stop != null && (target - stop) * towards > 0 ? stop : target;
    }

    /** The doors open here. */
    public void arrived(int floor) {
        cabin.remove(floor);
        TreeSet<Integer> all = all();
        all.remove(floor);
        boolean goesOn = !all.isEmpty() && (direction > 0 ? all.last() > floor : direction < 0 && all.first() < floor);
        if (!goesOn || direction > 0)
            up.remove(floor);
        if (!goesOn || direction < 0)
            down.remove(floor);
        if (all.isEmpty())
            direction = 0;
    }

    private static int[] array(TreeSet<Integer> calls) {
        return calls.stream().mapToInt(Integer::intValue).toArray();
    }

    public CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("Cabin", array(cabin));
        tag.putIntArray("Up", array(up));
        tag.putIntArray("Down", array(down));
        tag.putInt("Direction", direction);
        return tag;
    }

    public void read(CompoundTag tag) {
        clear();
        for (int floor : tag.getIntArray("Cabin"))
            cabin.add(floor);
        for (int floor : tag.getIntArray("Up"))
            up.add(floor);
        for (int floor : tag.getIntArray("Down"))
            down.add(floor);
        direction = Integer.signum(tag.getInt("Direction"));
    }
}
