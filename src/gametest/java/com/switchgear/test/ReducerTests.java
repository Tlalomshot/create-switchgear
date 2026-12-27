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
        helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Switchgear.rl("gear_reducer")).isPresent(), "no recipe");
        helper.succeed();
    }

    /** They run in star at 690 V and in delta at 400 V. Delta at 690 V is too much for them. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 900)
    public static void motorsFor690Volts(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        // Three wires, star, delta
        BlockPos[] motors = {new BlockPos(2, 1, 5), new BlockPos(4, 1, 5), new BlockPos(6, 1, 5)};
        MotorKind[] kinds = {MotorKind.HV_55, MotorKind.HV_75, MotorKind.HV_90};
        for (int i = 0; i < 3; i++)
            kit.motor(motors[i], kinds[i]);
        ThreePhaseSourceDevice[] source = {null};
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    source[0] = kit.device(SOURCE, ThreePhaseSourceDevice.class);
                    source[0].voltage = 690;
                    for (int m = 0; m < 2; m++)
                        for (int i = 0; i < 3; i++)
                            kit.wire(kit.node(SOURCE, i), kit.node(motors[m], i));
                    kit.wire(kit.node(motors[1], 4), kit.node(motors[1], 5));
                    kit.wire(kit.node(motors[1], 5), kit.node(motors[1], 6));
                })
                .thenExecuteAfter(320, () -> {
                    for (int m = 0; m < 2; m++) {
                        var motor = kit.motor(motors[m]);
                        LogUtils.getLogger().info("[690] {}: {} rpm, {} V, {} A, heat {}", kinds[m], motor.rpm, motor.volts, motor.current, motor.heat());
                        kit.near(256, motor.rpm, 3, kinds[m] + " in star at 690 V");
                        kit.near(400, motor.volts, 8, "winding of " + kinds[m]);
                        helper.assertTrue(!motor.overvoltage && !motor.burnt && motor.heat() < 0.6, kinds[m] + " overheats: " + motor.heat());
                    }
                    for (int m = 0; m < 2; m++)
                        helper.setBlock(motors[m], Blocks.AIR);
                    source[0].voltage = 400;
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(SOURCE, i), kit.node(motors[2], i));
                        kit.wire(kit.node(motors[2], i), kit.node(motors[2], new int[]{6, 4, 5}[i]));
                    }
                })
                .thenExecuteAfter(320, () -> {
                    var motor = kit.motor(motors[2]);
                    LogUtils.getLogger().info("[690] {} in delta: {} rpm, {} V, {} A, heat {}", kinds[2], motor.rpm, motor.volts, motor.current, motor.heat());
                    kit.near(256, motor.rpm, 3, "delta at 400 V");
                    helper.assertFalse(motor.overvoltage, "400 V are too much in delta");
                    source[0].voltage = 690;
                })
                .thenExecuteAfter(200, () -> helper.assertTrue(kit.motor(motors[2]).overvoltage && kit.motor(motors[2]).heat() > 0.5, "delta at 690 V: heat " + kit.motor(motors[2]).heat()))
                .thenSucceed();
    }
}
