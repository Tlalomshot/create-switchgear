package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.Turned;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.switchgear.motor.MotorStyle;
import com.switchgear.motor.NamePlate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The plate on the side of a motor. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class NamePlateTests {
    /** Looked at from the side, in every direction and also on the second block of a long motor. */
    @GameTest(template = "empty")
    public static void everyPlateCanBeClicked(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = new BlockPos(4, 1, 4), abs = helper.absolutePos(pos);
        for (MotorKind kind : MotorKind.values())
            for (MotorStyle style : MotorStyle.values()) {
                double[] place = NamePlate.place(kind, style);
                helper.assertTrue(place[1] > 1.4 && place[0] - place[1] / 2 > kind.front && place[0] + place[1] / 2 < kind.rear, kind + " " + style + " has no room: " + place[0] + ", " + place[1]);
                Direction facing = Direction.Plane.HORIZONTAL.stream().toList().get((kind.ordinal() + style.ordinal()) % 4);
                helper.setBlock(pos, Switchgear.MOTORS.get(kind).get().defaultBlockState().setValue(MotorBlock.FACING, facing).setValue(MotorStyle.PROPERTY, style));
                for (int side = -1; side <= 1; side += 2) {
                    for (double y : new double[]{8, 13}) {
                        Vec3 from = Turned.point(new Vec3(8 + side * 30, y, place[0]).scale(1 / 16d), facing).add(Vec3.atLowerCornerOf(abs));
                        Vec3 to = Turned.point(new Vec3(8, y, place[0]).scale(1 / 16d), facing).add(Vec3.atLowerCornerOf(abs));
                        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, CollisionContext.empty()));
                        BlockPos found = hit.getType() == HitResult.Type.MISS ? null : NamePlate.hit(level, hit);
                        boolean plate = y == 8 && NamePlate.isOn(kind, side > 0);
                        helper.assertTrue(plate ? abs.equals(found) : found == null, kind + " " + style + " " + facing + ", side " + side + ", height " + y + ": " + found);
                    }
                }
                helper.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR);
            }
        helper.succeed();
    }

    /** What it says is what the motor does, see the tests of star and delta. */
    @GameTest(template = "empty")
    public static void platesTellTheTruth(GameTestHelper helper) {
        check(helper, MotorKind.KW_3, "3", "230/400", "8.9/5.1", "230 V", "400 V");
        check(helper, MotorKind.KW_10, "10", "400/690", "17.1/9.8", "400 V", "690 V");
        check(helper, MotorKind.HV_75, "75", "690", "73.8", "690 V", "690 V");
        check(helper, MotorKind.SINGLE_0_37, "0.37", "230", "1.9", "230 V");
        check(helper, MotorKind.DAHLANDER_10, "10", "400", "8.5/17.1", "128 RPM", "256 RPM");
        check(helper, MotorKind.SLIP_RING_20, "20", "400", "34.1", "400 V", "ROTOR");
        for (MotorKind kind : MotorKind.values())
            for (NamePlate.Scheme scheme : NamePlate.schemes(kind))
                helper.assertTrue(scheme.lower().length == scheme.leads().length && (scheme.upper() == null || scheme.upper().length == scheme.lower().length), kind + " has an incomplete picture");
        helper.succeed();
    }

    private static void check(GameTestHelper helper, MotorKind kind, String kilowatts, String volts, String amps, String... schemes) {
        String is = NamePlate.kilowatts(kind) + " " + NamePlate.volts(kind) + " " + NamePlate.amps(kind) + " " + java.util.Arrays.stream(NamePlate.schemes(kind)).map(NamePlate.Scheme::title).toList();
        helper.assertTrue(is.equals(kilowatts + " " + volts + " " + amps + " " + java.util.List.of(schemes)), kind + " says " + is);
    }
}