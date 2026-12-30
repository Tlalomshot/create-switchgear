package com.switchgear.duct;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/** All ducts that are known, and the way of a wire through them. The wire itself stays what it is, only its picture changes. */
public class DuctNetwork {
    /** [blocks] from a terminal to the duct above, below or next to it */
    private static final double REACH = 1.25;
    /** Shorter ones, like those between two terminals next to each other, stay outside. */
    private static final double SHORTEST = 0.3;
    /** [blocks] at most between the lower terminals of a device and the upper ones of the next device below it */
    private static final double GAP = 0.6;
    /** Terminals that are closer than this in height are in the same row. */
    private static final double ROW = 1.5 / 16;

    /** Where two ducts meet or where a wire gets in, on the front of the panels */
    private record Point(double x, double y) {
        double to(Point other) {
            return Math.abs(x - other.x) + Math.abs(y - other.y);
        }
    }

    private record Step(Duct duct, Point at, double cost, Step before) {
    }

    /** What a wire sees: the points of its way and the ducts it goes through */
    public record Route(List<Vec3> points, List<Duct> ducts) {
    }

    private final Map<Duct.Corner, List<Duct>> ducts = new HashMap<>();

    public DuctNetwork(Collection<Duct> all) {
        for (Duct duct : new HashSet<>(all))
            for (boolean high : new boolean[]{false, true})
                ducts.computeIfAbsent(duct.corner(high), corner -> new ArrayList<>()).add(duct);
    }

    /** All that end there */
    public List<Duct> at(Duct.Corner corner) {
        return ducts.getOrDefault(corner, List.of());
    }

    private static Point joint(Duct a, Duct b, Duct.Corner corner) {
        if (a.edge().stands() == b.edge().stands())
            return a.edge().stands() ? new Point(a.middle(), corner.up()) : new Point(corner.across(), a.middle());
        return a.edge().stands() ? new Point(a.middle(), b.middle()) : new Point(b.middle(), a.middle());
    }

    /** This one and all that hang together with it */
    public Set<Duct> connected(Duct first) {
        Set<Duct> found = new HashSet<>(Set.of(first));
        List<Duct> todo = new ArrayList<>(found);
        while (!todo.isEmpty()) {
            Duct duct = todo.removeLast();
            for (boolean high : new boolean[]{false, true})
                for (Duct next : at(duct.corner(high)))
                    if (found.add(next))
                        todo.add(next);
        }
        return found;
    }

    /**
     * @param from and to the terminals, in panels that look to the same side
     * @param lane any number, wires with other ones lie next to each other
     * @return the way from one terminal to the other, both included, or null if there is none through the ducts
     */
    public Route route(Vec3 from, BlockPos fromPanel, Vec3 to, BlockPos toPanel, Direction facing, int lane) {
        Direction left = facing.getClockWise(), back = facing.getOpposite();
        int inside = Duct.along(fromPanel, back);
        double direct = from.distanceTo(to);
        if (ducts.isEmpty() || direct < SHORTEST || inside != Duct.along(toPanel, back))
            return null;
        // Right below each other: nothing is in between, so the wire goes straight across.
        double height = Math.abs(from.y - to.y);
        if (height > ROW && height <= GAP && Duct.along(fromPanel, left) == Duct.along(toPanel, left))
            return null;
        Point start = new Point(flat(from, left), from.y), end = new Point(flat(to, left), to.y);
        Map<Duct, Point> exits = entries(end, facing, inside);
        if (exits.isEmpty())
            return null;
        PriorityQueue<Step> todo = new PriorityQueue<>((a, b) -> Double.compare(a.cost, b.cost));
        entries(start, facing, inside).forEach((duct, at) -> todo.add(new Step(duct, at, start.to(at), null)));
        Set<Duct> done = new HashSet<>();
        Step best = null;
        while (!todo.isEmpty()) {
            Step step = todo.poll();
            if (best != null && step.cost >= best.cost)
                break;
            if (!done.add(step.duct))
                continue;
            Point exit = exits.get(step.duct);
            if (exit != null) {
                double cost = step.cost + step.at.to(exit) + exit.to(end);
                if (best == null || cost < best.cost)
                    best = new Step(step.duct, exit, cost, step);
            }
            for (boolean high : new boolean[]{false, true}) {
                Duct.Corner corner = step.duct.corner(high);
                for (Duct next : at(corner))
                    if (!done.contains(next)) {
                        Point joint = joint(step.duct, next, corner);
                        todo.add(new Step(next, joint, step.cost + step.at.to(joint), step));
                    }
            }
        }
        if (best == null || best.cost > direct * 3 + 2)
            return null;

        List<Point> way = new ArrayList<>();
        List<Duct> through = new ArrayList<>();
        boolean narrow = false, flat = false;
        for (Step step = best; step != null; step = step.before) {
            if (way.isEmpty() || way.getLast().to(step.at) > 1e-4)
                way.add(step.at);
            if (!through.contains(step.duct))
                through.add(step.duct);
            narrow |= !step.duct.wide();
            flat |= step.duct.flat();
        }
        for (int i = 1; i < through.size(); i++)
            flat |= through.get(i - 1).crossesWallTo(through.get(i)) || through.get(i).crossesWallTo(through.get(i - 1));
        java.util.Collections.reverse(way);
        // Without the points in the middle of a straight line
        for (int i = way.size() - 2; i > 0; i--)
            if (lies(way.get(i - 1), way.get(i)) == lies(way.get(i), way.get(i + 1)))
                way.remove(i);

        lane = Math.floorMod(lane, 12);
        // Every lane has its own depth, so that no two wires share a surface. In a narrow duct there is no room beside each other.
        double aside = narrow ? 0 : (lane % 3 - 1) * 0.9 / 16, depth = (flat ? 10.3 + lane * 0.05 : 10.4 + lane * 0.2) / 16;
        List<Vec3> points = new ArrayList<>();
        points.add(from);
        // Upright into a duct that lies, sideways into one that stands
        Duct first = through.getLast(), last = through.getFirst();
        gate(points, start, way.getFirst(), first, inside, left, back);
        for (int i = 0; i < way.size(); i++) {
            Point p = way.get(i);
            boolean lies = i > 0 ? lies(way.get(i - 1), p) : way.size() > 1 ? lies(p, way.get(1)) : !first.edge().stands();
            boolean liesNext = i < way.size() - 1 ? lies(p, way.get(i + 1)) : lies;
            points.add(world(p.x + (!lies || !liesNext ? aside : 0), p.y + (lies || liesNext ? aside : 0), inside + depth, left, back));
        }
        gate(points, end, way.getLast(), last, inside, left, back);
        points.add(to);
        return new Route(points, through);
    }

    private static boolean lies(Point a, Point b) {
        return Math.abs(a.y - b.y) < Math.abs(a.x - b.x);
    }

    /** The slot in the side of the duct where the wire goes through */
    private static void gate(List<Vec3> points, Point terminal, Point entry, Duct duct, int inside, Direction left, Direction back) {
        boolean stands = duct.edge().stands();
        double way = stands ? terminal.x - entry.x : terminal.y - entry.y;
        if (Math.abs(way) <= duct.half())
            return;
        double side = Math.signum(way) * duct.half();
        points.add(world(entry.x + (stands ? side : 0), entry.y + (stands ? 0 : side), inside + (duct.flat() ? 10.3 : 12) / 16, left, back));
    }

    private Map<Duct, Point> entries(Point terminal, Direction facing, int depth) {
        Map<Duct, Point> found = new HashMap<>();
        int column = Mth.floor(terminal.x), row = Mth.floor(terminal.y);
        for (int i = -1; i <= 2; i++) {
            for (Duct duct : at(new Duct.Corner(column, row + i, facing, depth)))
                if (!duct.edge().stands() && duct.cell() == column && Math.abs(terminal.y - duct.middle()) <= REACH)
                    found.put(duct, new Point(terminal.x, duct.middle()));
            for (Duct duct : at(new Duct.Corner(column + i, row, facing, depth)))
                if (duct.edge().stands() && duct.cell() == row && Math.abs(terminal.x - duct.middle()) <= REACH)
                    found.put(duct, new Point(duct.middle(), terminal.y));
        }
        return found;
    }

    /** Along an axis, counted so that a block begins at a whole number */
    private static double flat(Vec3 at, Direction axis) {
        int step = axis.getStepX() + axis.getStepZ();
        return at.x * axis.getStepX() + at.z * axis.getStepZ() + (1 - step) / 2d;
    }

    private static Vec3 world(double x, double y, double depth, Direction left, Direction back) {
        double a = x - (1 - left.getStepX() - left.getStepZ()) / 2d, b = depth - (1 - back.getStepX() - back.getStepZ()) / 2d;
        return new Vec3(a * left.getStepX() + b * back.getStepX(), y, a * left.getStepZ() + b * back.getStepZ());
    }
}