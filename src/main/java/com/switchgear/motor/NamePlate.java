package com.switchgear.motor;

import com.switchgear.Turned;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** What the plate on the side of a motor says, and where it is. */
public class NamePlate {
    private static final double SQRT3 = Math.sqrt(3);
    /** [pixels] The plate is as high as that. */
    public static final double BOTTOM = 6.5, TOP = 9.5;

    /** How a motor is joined. A star at the terminals, or a link from each of them to the one above. */
    public enum Joint {
        DELTA, STAR, OPEN
    }

    /**
     * A picture of the terminals.
     *
     * @param title what is written next to it
     * @param upper and lower the names of the terminals, the upper ones may be missing
     * @param leads what comes to the lower ones
     * @param note key of a text below it, or null
     */
    public record Scheme(String title, String[] upper, String[] lower, String[] leads, Joint joint, String note) {
    }

    private static final String[] LINES = {"L1", "L2", "L3"}, FIRST = {"U1", "V1", "W1"}, SECOND = {"W2", "U2", "V2"};

    private NamePlate() {
    }

    // ---- values

    public static String number(double value) {
        return value >= 99.5 || Math.abs(value - Math.rint(value)) < 0.05 ? Long.toString(Math.round(value)) : String.format(Locale.ROOT, "%.1f", value);
    }

    public static String kilowatts(MotorKind kind) {
        return kind.watts < 1000 ? String.format(Locale.ROOT, "%.2f", kind.watts / 1000d) : number(kind.watts / 1000d);
    }

    public static String horsepower(MotorKind kind) {
        return number(kind.watts / 745.7);
    }

    public static String volts(MotorKind kind) {
        return !kind.threePhase() ? "230" : kind.isHighVoltage() ? "690" : !kind.hasSixEnds() ? "400" : kind.isSmall() ? "230/400" : "400/690";
    }

    /** [A] in a line, in the order of the voltages */
    public static String amps(MotorKind kind) {
        if (!kind.threePhase())
            return number(kind.amps);
        if (kind.isHighVoltage())
            return number(kind.amps / SQRT3);
        if (kind.isTwoSpeed())
            return number(kind.amps / 2) + "/" + number(kind.amps);
        if (!kind.hasSixEnds())
            return number(kind.amps);
        return kind.isSmall() ? number(kind.amps * SQRT3) + "/" + number(kind.amps) : number(kind.amps) + "/" + number(kind.amps / SQRT3);
    }

    public static String rpm(MotorKind kind) {
        if (kind.isTwoSpeed())
            return "128/256";
        return Long.toString(Math.round(kind.ratedRpm() - (kind.isSynchronous() || kind.isSlipRing() ? 0 : kind.slip())));
    }

    /** Key of what kind of motor it is */
    public static String type(MotorKind kind) {
        return kind.isSlipRing() ? "slip_ring" : kind.isSynchronous() ? "synchronous" : kind.isTwoSpeed() ? "two_speed" : !kind.threePhase() ? "single" : kind.hasBrake() ? "brake" : "cage";
    }

    /** Every motor has its own number, which does not change. */
    public static String serial(BlockPos pos) {
        return String.format(Locale.ROOT, "%06d", Math.floorMod(pos.asLong() * 31 + 7919, 1_000_000L));
    }

    public static Scheme[] schemes(MotorKind kind) {
        if (!kind.threePhase())
            return new Scheme[]{new Scheme("230 V", null, new String[]{"L", "N"}, new String[]{"L", "N"}, Joint.OPEN, "reverse")};
        if (kind.isTwoSpeed())
            return new Scheme[]{new Scheme("128 RPM", new String[]{"2U", "2V", "2W"}, new String[]{"1U", "1V", "1W"}, LINES, Joint.OPEN, "half"),
                    new Scheme("256 RPM", new String[]{"1U", "1V", "1W"}, new String[]{"2U", "2V", "2W"}, LINES, Joint.STAR, null)};
        if (kind.isSlipRing())
            return new Scheme[]{new Scheme("400 V", null, new String[]{"U", "V", "W"}, LINES, Joint.OPEN, null),
                    new Scheme("ROTOR", null, new String[]{"K", "L", "M"}, new String[]{"R", "R", "R"}, Joint.OPEN, "rings")};
        if (kind.isSynchronous())
            return new Scheme[]{new Scheme("400 V", null, new String[]{"U", "V", "W"}, LINES, Joint.OPEN, null),
                    new Scheme("24 V DC", null, new String[]{"F+", "F-"}, new String[]{"+", "-"}, Joint.OPEN, "excitation")};
        String low = kind.isHighVoltage() ? "690 V" : kind.isSmall() ? "230 V" : "400 V", high = kind.isHighVoltage() ? "690 V" : kind.isSmall() ? "400 V" : "690 V";
        return new Scheme[]{new Scheme(low, SECOND, FIRST, LINES, Joint.DELTA, null), new Scheme(high, SECOND, FIRST, LINES, Joint.STAR, kind.isHighVoltage() ? "only_start" : null)};
    }

    // ---- place, as in tools/Gorunum.java

    /** [pixels] along the motor: the middle of the plate and its length */
    public static double[] place(MotorKind kind, MotorStyle style) {
        double front = kind.front + (kind.isSlipRing() || kind.isSynchronous() ? 5 : 0);
        if (style.ordinal() == 0) {
            double from = front + 1.5, to = kind.rear - 2.5;
            return new double[]{(from + to) / 2, Math.min(5, to - from - 0.6)};
        }
        double rear = kind.rear - 0.2, to = rear - (rear > 16 ? 4 : 2.6);
        return new double[]{(front + 1.5 + to) / 2, Math.min(4.4, to - front - 3)};
    }

    /** [pixels] from the middle of the motor to the front of its plate. One of the looks has ducts beside the housing. */
    public static double side(MotorKind kind, MotorStyle style) {
        return kind.width / 2 + (style.ordinal() == 4 ? 0.5 : 0.25);
    }

    /** The capacitor of the small ones is on the other side. */
    public static boolean isOn(MotorKind kind, boolean high) {
        return !high || kind.threePhase();
    }

    /** @return the motor whose plate was hit, or null */
    public static BlockPos hit(BlockGetter level, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof MotorRearBlock) {
            Direction facing = state.getValue(MotorRearBlock.FACING);
            for (int i = 1; i <= 2; i++)
                if (level.getBlockState(pos.relative(facing, i)).getBlock() instanceof MotorBlock) {
                    pos = pos.relative(facing, i);
                    break;
                }
            state = level.getBlockState(pos);
        }
        if (!(state.getBlock() instanceof MotorBlock motor))
            return null;
        MotorStyle style = state.getValue(MotorStyle.PROPERTY);
        double[] place = place(motor.kind, style);
        for (boolean high : new boolean[]{false, true}) {
            if (!isOn(motor.kind, high))
                continue;
            double side = side(motor.kind, style), x = high ? 8 + side : 8 - side;
            Vec3 a = new Vec3(x - 1.6, BOTTOM - 0.2, place[0] - place[1] / 2 - 0.2).scale(1 / 16d), b = new Vec3(x + 1.6, TOP + 0.2, place[0] + place[1] / 2 + 0.2).scale(1 / 16d);
            Direction facing = state.getValue(MotorBlock.FACING);
            Vec3 outside = Turned.direction(new Vec3(high ? 1 : -1, 0, 0), facing);
            if (new AABB(Turned.point(a, facing), Turned.point(b, facing)).move(pos).contains(hit.getLocation())
                    && outside.dot(Vec3.atLowerCornerOf(hit.getDirection().getNormal())) > 0.5)
                return pos;
        }
        return null;
    }
}