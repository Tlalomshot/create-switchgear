package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.switchgear.Switchgear;
import com.switchgear.drive.MotorPumpBlock;
import com.switchgear.drive.PumpKind;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The three pumps, and what a motor draws in star and in delta while it turns one of them. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class PumpTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);

    private static void pump(GameTestHelper helper, BlockPos motor, PumpKind kind) {
        helper.setBlock(motor.north(), Switchgear.PUMPS.get(kind).get().defaultBlockState().setValue(MotorPumpBlock.HORIZONTAL_FACING, Direction.NORTH));
        // As if it had been placed by a player.
        BlockPos abs = helper.absolutePos(motor.north());
        helper.getLevel().getBlockState(motor.north()).updateNeighbourShapes(helper.getLevel(), abs, 3);
        helper.getLevel().setBlockAndUpdate(abs, net.minecraft.world.level.block.Block.updateFromNeighbourShapes(helper.getLevel().getBlockState(abs), helper.getLevel(), abs));
    }

    private static IFluidHandler tank(GameTestHelper helper, BlockPos pos) {
        return java.util.Objects.requireNonNull(helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(pos), Direction.NORTH), "no tank at " + pos);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 500)
    public static void pumpsMoveWhatTheyPromise(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        MotorKind[] kinds = {MotorKind.KW_1_5, MotorKind.THREE_PHASE, MotorKind.KW_20};
        BlockPos[] motors = new BlockPos[3];
        for (int i = 0; i < 3; i++) {
            motors[i] = new BlockPos(2 + 2 * i, 1, 6);
            kit.motor(motors[i], kinds[i]);
            pump(helper, motors[i], PumpKind.values()[i]);
            helper.setBlock(motors[i].north(2), AllBlocks.FLUID_TANK.getDefaultState());
            helper.setBlock(motors[i].north().above(), AllBlocks.FLUID_TANK.getDefaultState());
        }
        long[] moved = new long[3];
        helper.onEachTick(() -> {
            if (helper.getTick() > 5)
                for (int i = 0; i < 3; i++) {
                    tank(helper, motors[i].north(2)).fill(new FluidStack(Fluids.WATER, 8000), IFluidHandler.FluidAction.EXECUTE);
                    moved[i] += tank(helper, motors[i].north().above()).drain(8000, IFluidHandler.FluidAction.EXECUTE).getAmount();
                }
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (BlockPos motor : motors)
                        for (int i = 0; i < 3; i++)
                            kit.wire(kit.node(SOURCE, i), kit.node(motor, i));
                })
                .thenExecuteAfter(160, () -> {
                    for (int i = 0; i < 3; i++) {
                        helper.assertTrue(Math.abs(kit.motor(motors[i]).rpm) > 250, kinds[i] + " turns with " + kit.motor(motors[i]).rpm);
                        double load = ((MotorBlockEntity) helper.getBlockEntity(motors[i])).load();
                        helper.assertTrue(load > 0.3 && load < 0.9, kinds[i] + " has a load of " + load);
                        moved[i] = 0;
                    }
                })
                .thenExecuteAfter(60, () -> {
                    LogUtils.getLogger().info("[pano] pumps in 3 s: {}", java.util.Arrays.toString(moved));
                    for (int i = 0; i < 3; i++) {
                        double promised = PumpKind.values()[i].millibuckets(256) * 3;
                        kit.near(promised, moved[i], promised * 0.08, PumpKind.values()[i] + " in 3 s");
                    }
                })
                .thenSucceed();
    }

    /** Which motor turns which pump. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void pumpsFitTheirMotors(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos motor = new BlockPos(3, 1, 5);
        Object[][] cases = {{MotorKind.SINGLE_0_37, 1}, {MotorKind.KW_5, 1}, {MotorKind.THREE_PHASE, 2}, {MotorKind.KW_15, 2}, {MotorKind.BRAKE_10, 2},
                {MotorKind.KW_20, 3}, {MotorKind.KW_50, 3}, {MotorKind.BRAKE_20, 3}, {MotorKind.HV_90, 3}};
        for (Object[] c : cases) {
            helper.setBlock(motor, Blocks.AIR);
            kit.motor(motor, (MotorKind) c[0]);
            for (PumpKind pump : PumpKind.values()) {
                pump(helper, motor, pump);
                boolean fits = helper.getBlockState(motor.north()).getValue(MotorPumpBlock.MOTOR) > 0;
                helper.assertTrue(fits == pump.ordinal() < (int) c[1], pump + (fits ? " fits " : " does not fit ") + c[0]);
                helper.setBlock(motor.north(), Blocks.AIR);
            }
        }
        for (PumpKind pump : PumpKind.values())
            helper.assertTrue(Kit.craftable(helper, pump.id), pump + " has no recipe");
        helper.succeed();
    }

    /** Star is for the higher voltage. @param kind one motor in star, one in delta and one with three wires. @param low for delta, and star takes 1.7 times that */
    private static void limits(GameTestHelper helper, MotorKind kind, double low, boolean threeWiresTakeLow) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        BlockPos[] motors = {new BlockPos(2, 1, 6), new BlockPos(4, 1, 6), new BlockPos(6, 1, 6)};
        for (BlockPos motor : motors)
            kit.motor(motor, kind);
        java.util.function.DoubleConsumer volts = v -> kit.device(SOURCE, com.switchgear.source.ThreePhaseSourceDevice.class).voltage = v;
        double high = low == 400 ? 690 : 400;
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    volts.accept(low);
                    for (BlockPos motor : motors)
                        for (int i = 0; i < 3; i++)
                            kit.wire(kit.node(SOURCE, i), kit.node(motor, i));
                    kit.wire(kit.node(motors[0], 4), kit.node(motors[0], 5));
                    kit.wire(kit.node(motors[0], 5), kit.node(motors[0], 6));
                    for (int i = 0; i < 3; i++)
                        kit.wire(kit.node(motors[1], i), kit.node(motors[1], new int[]{5, 6, 4}[i]));
                })
                .thenExecuteAfter(200, () -> {
                    for (BlockPos motor : motors)
                        helper.assertTrue(!kit.motor(motor).overvoltage && kit.motor(motor).heat() < 0.4, "at " + low + " V: heat " + kit.motor(motor).heat());
                    kit.near(256, kit.motor(motors[1]).rpm, 4, "delta at the lower voltage");
                    volts.accept(low * 1.03);
                })
                .thenExecuteAfter(40, () -> { helper.assertFalse(kit.motor(motors[1]).overvoltage, "3 % more are too much"); volts.accept(low * 1.12); })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(kit.motor(motors[1]).overvoltage, "12 % more are fine in delta");
                    helper.assertFalse(kit.motor(motors[0]).overvoltage, "too much for star already");
                    volts.accept(high);
                })
                .thenExecuteAfter(400, () -> {
                    LogUtils.getLogger().info("[akim] {} at {} V: star {}, {} V at a winding, delta {}, three wires {}", kind, high, kit.motor(motors[0]).heat(), kit.motor(motors[0]).volts, kit.motor(motors[1]).burnt, kit.motor(motors[2]).burnt);
                    helper.assertTrue(kit.motor(motors[1]).burnt, "does not burn in delta: " + kit.motor(motors[1]).heat());
                    helper.assertTrue(!kit.motor(motors[0]).burnt && kit.motor(motors[0]).heat() < 0.4, "burns in star: " + kit.motor(motors[0]).heat());
                    kit.near(256, kit.motor(motors[0]).rpm, 4, "star at the higher voltage");
                    kit.near(kit.motor(motors[1]).kind.isSmall() ? 231 : 398, kit.motor(motors[0]).volts, 6, "winding in star");
                    helper.assertTrue(kit.motor(motors[2]).burnt == threeWiresTakeLow, "three wires at " + high + " V");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 900)
    public static void bigMotorsTakeStarFor690Volts(GameTestHelper helper) {
        limits(helper, MotorKind.KW_10, 400, true);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 900)
    public static void smallMotorsTakeStarFor400Volts(GameTestHelper helper) {
        limits(helper, MotorKind.KW_3, 230, false);
    }
    /** The same load in star, in delta, and in delta the other way round. Delta never shows less than star. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 700)
    public static void deltaDrawsNoLessThanStar(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        BlockPos[] motors = {new BlockPos(1, 1, 6), new BlockPos(3, 1, 6), new BlockPos(5, 1, 6), new BlockPos(7, 1, 6)};
        for (BlockPos motor : motors) {
            kit.motor(motor, MotorKind.KW_15);
            pump(helper, motor, PumpKind.POOL);
        }
        double[] peak = new double[4], sum = new double[4], highest = new double[4], lowest = {1e9, 1e9, 1e9, 1e9};
        int[] count = {0};
        helper.onEachTick(() -> {
            if (helper.getTick() < 6)
                return;
            boolean steady = helper.getTick() > 420;
            count[0] += steady ? 1 : 0;
            for (int i = 0; i < 4; i++) {
                double amps = kit.motor(motors[i]).current;
                peak[i] = Math.max(peak[i], amps);
                if (steady) {
                    sum[i] += amps;
                    highest[i] = Math.max(highest[i], amps);
                    lowest[i] = Math.min(lowest[i], amps);
                }
            }
        });
        int[][] ends = {null, {6, 4, 5}, {5, 6, 4}};
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (BlockPos motor : motors)
                        for (int i = 0; i < 3; i++)
                            kit.wire(kit.node(SOURCE, i), kit.node(motor, i));
                    kit.wire(kit.node(motors[0], 4), kit.node(motors[0], 5));
                    kit.wire(kit.node(motors[0], 5), kit.node(motors[0], 6));
                    for (int d = 1; d < 3; d++)
                        for (int i = 0; i < 3; i++)
                            kit.wire(kit.node(motors[d], i), kit.node(motors[d], ends[d][i]));
                    // The last one is wired with three wires only.
                })
                .thenExecuteAfter(520, () -> {
                    String[] names = {"star", "delta", "delta 2", "plain"};
                    double[] mean = new double[4];
                    for (int i = 0; i < 4; i++) {
                        mean[i] = sum[i] / count[0];
                        LogUtils.getLogger().info("[akim] {}: start {} A, running {} A ({} to {}), {} V, {} rpm, load {}", names[i], Math.round(peak[i]), String.format("%.2f", mean[i]),
                                String.format("%.2f", lowest[i]), String.format("%.2f", highest[i]), Math.round(kit.motor(motors[i]).volts), Math.round(kit.motor(motors[i]).rpm),
                                String.format("%.2f", ((MotorBlockEntity) helper.getBlockEntity(motors[i])).load()));
                    }
                    kit.near(mean[1], mean[2], mean[1] * 0.06, "both ways of delta");
                    kit.near(mean[3], mean[1], mean[3] * 0.1, "delta against three wires");
                    helper.assertTrue(mean[1] > mean[0] * 0.98, "delta shows " + mean[1] + " A, star " + mean[0]);
                    kit.near(1 / 3d, peak[0] / peak[1], 0.08, "starting current of star against delta");
                    for (int i = 0; i < 4; i++)
                        helper.assertTrue(highest[i] - lowest[i] < mean[i] * 0.15, names[i] + " jumps between " + lowest[i] + " and " + highest[i]);
                })
                .thenSucceed();
    }
}
