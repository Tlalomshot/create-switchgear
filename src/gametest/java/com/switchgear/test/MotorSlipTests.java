package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Motors with a cage get slower under load, the small ones more than the big ones. */
@GameTestHolder(TestMod.MICRO)
@PrefixGameTestTemplate(false)
public class MotorSlipTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);

    private static void load(GameTestHelper helper, BlockPos motor, float share) {
        ((MotorBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(motor))).updateFromNetwork(100, 100 * share, 2);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 900)
    public static void loadSlowsMotorsDown(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        MotorKind[] kinds = {MotorKind.KW_1_5, MotorKind.KW_10, MotorKind.KW_50, MotorKind.BIG_160, MotorKind.SINGLE_1_5, MotorKind.DAHLANDER_10};
        BlockPos[] motors = {new BlockPos(1, 1, 3), new BlockPos(3, 1, 3), new BlockPos(5, 1, 3), new BlockPos(7, 1, 3), new BlockPos(1, 1, 6), new BlockPos(3, 1, 6)};
        double[] free = {256, 256, 256, 256, 128, 128};
        double[][] speeds = new double[3][kinds.length];
        float[] share = {0};
        for (int m = 0; m < kinds.length; m++)
            kit.motor(motors[m], kinds[m]);
        helper.onEachTick(() -> {
            for (BlockPos motor : motors)
                load(helper, motor, share[0]);
        });
        Runnable[] note = {null};
        int[] round = {0};
        note[0] = () -> {
            for (int m = 0; m < kinds.length; m++)
                speeds[round[0]][m] = kit.motor(motors[m]).rpm;
            LogUtils.getLogger().info("[slip] load {}: {}", share[0], java.util.Arrays.toString(speeds[round[0]]));
            round[0]++;
        };
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (int m = 0; m < kinds.length; m++)
                        if (kinds[m].threePhase())
                            for (int i = 0; i < 3; i++)
                                kit.wire(kit.node(SOURCE, i), kit.node(motors[m], i));
                        else {
                            kit.wire(kit.node(SOURCE, 0), kit.node(motors[m], 0));
                            kit.wire(kit.node(SOURCE, 3), kit.node(motors[m], 1));
                        }
                })
                .thenExecuteAfter(200, () -> { note[0].run(); share[0] = 0.5f; })
                .thenExecuteAfter(100, () -> { note[0].run(); share[0] = 1; })
                .thenExecuteAfter(150, () -> {
                    note[0].run();
                    for (int m = 0; m < kinds.length; m++) {
                        String name = kinds[m] + " ";
                        kit.near(free[m], speeds[0][m], 1.5, name + "without load");
                        double half = speeds[0][m] - speeds[1][m], full = speeds[0][m] - speeds[2][m];
                        kit.near(kinds[m].slip() * (kinds[m].isTwoSpeed() ? 0.5 : 1), full, 1.2, name + "slip at full load");
                        kit.near(full / 2, half, 0.6, name + "slip at half load");
                        helper.assertTrue(!kit.motor(motors[m]).burnt && kit.motor(motors[m]).heat() < 0.6, name + "heat " + kit.motor(motors[m]).heat());
                    }
                    helper.assertTrue(speeds[2][0] < speeds[2][1] && speeds[2][1] < speeds[2][2] && speeds[2][2] < speeds[2][3], "small motors have to slip more");
                    // The current does not rise above the rated one because of it.
                    kit.near(MotorKind.KW_10.amps, kit.motor(motors[1]).current, MotorKind.KW_10.amps * 0.1, "current at full load");
                    share[0] = 0;
                })
                .thenExecuteAfter(100, () -> {
                    for (int m = 0; m < kinds.length; m++)
                        kit.near(free[m], kit.motor(motors[m]).rpm, 1.5, kinds[m] + " unloaded again");
                })
                .thenSucceed();
    }

    /** Two motors that slip differently turn one shaft from both ends. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void differentMotorsShareAShaft(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        BlockPos small = new BlockPos(5, 1, 6), shaft = new BlockPos(5, 1, 5), big = new BlockPos(5, 1, 4);
        kit.motor(small, MotorKind.KW_1_5);
        helper.setBlock(big, Switchgear.MOTORS.get(MotorKind.KW_15).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.SOUTH));
        helper.setBlock(shaft, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        boolean[] watch = {false};
        int[] changes = {0};
        float[] last = {0};
        helper.onEachTick(() -> {
            if (!watch[0])
                return;
            load(helper, small, 0.9f);
            load(helper, big, 0.9f);
            float speed = ((KineticBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(shaft))).getSpeed();
            if (speed != last[0])
                changes[0]++;
            last[0] = speed;
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    // They face each other, so one of them has to turn the other way round.
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(SOURCE, i), kit.node(small, i));
                        kit.wire(kit.node(SOURCE, 2 - i), kit.node(big, i));
                    }
                })
                .thenExecuteAfter(150, () -> watch[0] = true)
                .thenExecuteAfter(100, () -> changes[0] = 0)
                .thenExecuteAfter(200, () -> {
                    LogUtils.getLogger().info("[slip] shared shaft: {} rpm, motors {} and {}, {} changes", last[0], kit.motor(small).rpm, kit.motor(big).rpm, changes[0]);
                    helper.assertTrue(helper.getBlockState(shaft).is(AllBlocks.SHAFT.get()), "the shaft broke");
                    helper.assertTrue(Math.abs(last[0]) > 238 && Math.abs(last[0]) < 256, "speed of the shaft " + last[0]);
                    helper.assertTrue(changes[0] <= 2, "speed of the shaft changes all the time: " + changes[0]);
                })
                .thenSucceed();
    }
}
