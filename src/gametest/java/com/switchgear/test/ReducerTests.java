package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import com.switchgear.Switchgear;
import com.switchgear.drive.ReducerBlock;
import com.switchgear.drive.ReducerBlockEntity;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.switchgear.source.ThreePhaseSourceDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The reducer, and the motors for 690 V. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class ReducerTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);

    private static float speed(GameTestHelper helper, BlockPos pos) {
        return Math.abs(((KineticBlockEntity) helper.getBlockEntity(pos)).getSpeed());
    }

    /** No speed may come back faster than it went in, or both sides drive each other. */
    @GameTest(template = "empty")
    public static void roundingNeverSpeedsUp(GameTestHelper helper) {
        java.util.Random random = new java.util.Random(7);
        for (int ratio = ReducerBlockEntity.LOWEST; ratio <= ReducerBlockEntity.HIGHEST; ratio++)
            for (boolean faster : new boolean[]{false, true}) {
                float factor = ReducerBlockEntity.factor(ratio, faster);
                helper.assertTrue(Math.abs(factor * (faster ? 1f / ratio : ratio) - 1) < 2e-5, "1:" + ratio + " is " + factor);
                for (int i = 0; i < 20_000; i++) {
                    float in = i < 512 ? (i + 1) / 2f : random.nextFloat() * 256;
                    float back = in * factor * (1f / factor);
                    helper.assertTrue(back <= in, "1:" + ratio + (faster ? " up" : " down") + " makes " + back + " of " + in);
                }
            }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void reducerChangesTheSpeed(GameTestHelper helper) {
        BlockPos motor = new BlockPos(3, 1, 7), reducer = motor.north(), shaft = reducer.north(), second = shaft.north(), last = second.north();
        helper.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(CreativeMotorBlock.FACING, Direction.NORTH));
        CreativeMotorBlockEntity drive = (CreativeMotorBlockEntity) helper.getBlockEntity(motor);
        drive.generatedSpeed.setValue(256);
        for (BlockPos pos : new BlockPos[]{shaft, last})
            helper.setBlock(pos, AllBlocks.SHAFT.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
        for (BlockPos pos : new BlockPos[]{reducer, second})
            helper.setBlock(pos, Switchgear.REDUCER.get().defaultBlockState().setValue(ReducerBlock.FACING, Direction.NORTH));
        ReducerBlockEntity first = (ReducerBlockEntity) helper.getBlockEntity(reducer), other = (ReducerBlockEntity) helper.getBlockEntity(second);
        Kit kit = new Kit(helper);
        helper.startSequence()
                .thenExecuteAfter(10, () -> {
                    kit.near(256, speed(helper, reducer), 0.01, "at its input");
                    kit.near(64, speed(helper, shaft), 0.01, "1:4");
                    kit.near(16, speed(helper, last), 0.01, "two of them");
                    first.ratio.setValue(3);
                    other.ratio.setValue(7);
                })
                .thenExecuteAfter(10, () -> {
                    kit.near(256 / 3d, speed(helper, shaft), 0.01, "1:3");
                    kit.near(256 / 21d, speed(helper, last), 0.01, "1:3 and 1:7");
                    first.ratio.setValue(32);
                })
                .thenExecuteAfter(10, () -> { kit.near(8, speed(helper, shaft), 0.01, "1:32"); drive.generatedSpeed.setValue(-100); })
                .thenExecuteAfter(10, () -> {
                    kit.near(100 / 32d, speed(helper, shaft), 0.01, "at 100 RPM");
                    // The other way round it is faster, but never too fast.
                    helper.setBlock(second, Blocks.AIR);
                    helper.setBlock(reducer, Blocks.AIR);
                    helper.setBlock(reducer, Switchgear.REDUCER.get().defaultBlockState().setValue(ReducerBlock.FACING, Direction.SOUTH));
                    drive.generatedSpeed.setValue(30);
                })
                .thenExecuteAfter(10, () -> { kit.near(120, speed(helper, shaft), 0.01, "turned from its slow side"); drive.generatedSpeed.setValue(200); })
                .thenExecuteAfter(10, () -> {
                    helper.assertBlockPresent(Switchgear.REDUCER.get(), reducer);
                    helper.assertBlockPresent(AllBlocks.SHAFT.get(), shaft);
                    kit.near(0, speed(helper, shaft), 0.01, "faster than allowed");
                })
                .thenSucceed();
    }

    /** Placed at a motor, its fast side is at the motor, wherever the player looks. */
    @GameTest(template = "empty")
    public static void reducerFindsTheMotor(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos motor = new BlockPos(4, 1, 5), floor = motor.west().below();
        helper.setBlock(floor, Blocks.STONE);
        helper.setBlock(motor, Switchgear.MOTORS.get(MotorKind.KW_5).get().defaultBlockState().setValue(com.switchgear.motor.MotorBlock.FACING, Direction.WEST));
        ItemStack stack = Switchgear.REDUCER.toStack();
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        kit.player.setYRot(0);
        BlockPos abs = helper.absolutePos(floor);
        stack.useOn(new UseOnContext(kit.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs).add(0, 0.5, 0), Direction.UP, abs, false)));
        helper.assertTrue(helper.getBlockState(motor.west()).getValue(ReducerBlock.FACING) == Direction.WEST, "it looks to the " + helper.getBlockState(motor.west()));
        helper.assertTrue(helper.getBlockState(motor.west()).is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE), "cannot be mined");
        helper.assertTrue(Kit.craftable(helper, "gear_reducer"), "no recipe");
        helper.succeed();
    }

    /** They run in delta at 690 V, also with three wires, and star makes their start easier. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 900)
    public static void motorsFor690Volts(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        // Three wires, star, delta
        BlockPos[] motors = {new BlockPos(2, 1, 5), new BlockPos(4, 1, 5), new BlockPos(6, 1, 5)};
        for (BlockPos motor : motors)
            kit.motor(motor, MotorKind.HV_75);
        ThreePhaseSourceDevice[] source = {null};
        double[] peak = new double[3];
        helper.onEachTick(() -> {
            if (helper.getTick() > 5 && helper.getTick() < 300)
                for (int i = 0; i < 3; i++)
                    peak[i] = Math.max(peak[i], kit.motor(motors[i]).current);
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    source[0] = kit.device(SOURCE, ThreePhaseSourceDevice.class);
                    source[0].voltage = 690;
                    for (BlockPos motor : motors)
                        for (int i = 0; i < 3; i++)
                            kit.wire(kit.node(SOURCE, i), kit.node(motor, i));
                    kit.wire(kit.node(motors[1], 4), kit.node(motors[1], 5));
                    kit.wire(kit.node(motors[1], 5), kit.node(motors[1], 6));
                    for (int i = 0; i < 3; i++)
                        kit.wire(kit.node(motors[2], i), kit.node(motors[2], new int[]{6, 4, 5}[i]));
                })
                .thenExecuteAfter(320, () -> {
                    String[] names = {"three wires", "star", "delta"};
                    for (int m = 0; m < 3; m++) {
                        var motor = kit.motor(motors[m]);
                        LogUtils.getLogger().info("[690] {}: {} rpm, {} V, {} A, peak {} A, heat {}", names[m], motor.rpm, motor.volts, motor.current, peak[m], motor.heat());
                        kit.near(256, motor.rpm, 3, names[m] + " at 690 V");
                        helper.assertTrue(!motor.overvoltage && !motor.burnt && motor.heat() < 0.6, names[m] + " overheats: " + motor.heat());
                    }
                    kit.near(690, kit.motor(motors[2]).volts, 12, "winding in delta");
                    kit.near(398, kit.motor(motors[1]).volts, 8, "winding in star");
                    kit.near(1, peak[2] / peak[0], 0.12, "start in delta against three wires");
                    kit.near(1 / 3d, peak[1] / peak[2], 0.06, "start in star against delta");
                    kit.near(kit.motor(motors[0]).current, kit.motor(motors[2]).current, kit.motor(motors[0]).current * 0.12, "running current");
                    source[0].voltage = 1000;
                })
                .thenExecuteAfter(400, () -> {
                    helper.assertTrue(kit.motor(motors[0]).burnt && kit.motor(motors[2]).burnt, "1000 V do not burn them");
                    helper.assertFalse(kit.motor(motors[1]).burnt, "burns in star");
                })
                .thenSucceed();
    }
}