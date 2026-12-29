package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.steamEngine.SteamEngineBlock;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import com.switchgear.Switchgear;
import com.switchgear.heater.HeaterBlock;
import com.switchgear.heater.HeaterDevice;
import com.switchgear.heater.HeaterKind;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.MICRO)
@PrefixGameTestTemplate(false)
public class HeaterTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos SINGLE = new BlockPos(3, 1, 5);
    private static final BlockPos THREE = new BlockPos(6, 1, 5);

    private static void heater(GameTestHelper helper, BlockPos pos, HeaterKind kind) {
        helper.setBlock(pos, Switchgear.HEATERS.get(kind).get().defaultBlockState().setValue(HeaterBlock.FACING, Direction.NORTH));
    }

    private static HeaterDevice device(GameTestHelper helper, BlockPos pos) {
        return DevicesSavedData.load(helper.getLevel()).getDevice(helper.absolutePos(pos), HeaterDevice.class);
    }

    /** What a basin above it sees. */
    private static HeatLevel level(GameTestHelper helper, BlockPos pos) {
        return BasinBlockEntity.getHeatLevelOf(helper.getBlockState(pos));
    }

    private static int boiler(GameTestHelper helper, BlockPos heater) {
        return ((FluidTankBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(heater.above()))).boiler.activeHeat;
    }

    /** One phase heats, three superheat, and both a basin and a boiler notice it. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 1600)
    public static void heatersHeat(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        heater(helper, SINGLE, HeaterKind.SINGLE);
        heater(helper, THREE, HeaterKind.THREE);
        for (BlockPos pos : new BlockPos[]{SINGLE, THREE}) {
            helper.setBlock(pos.above(), AllBlocks.FLUID_TANK.getDefaultState());
            helper.setBlock(pos.above().south(), AllBlocks.STEAM_ENGINE.getDefaultState().setValue(SteamEngineBlock.FACE, AttachFace.WALL).setValue(SteamEngineBlock.FACING, Direction.SOUTH));
        }
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(level(helper, SINGLE) == HeatLevel.NONE && level(helper, THREE) == HeatLevel.NONE, "hot without power");
                    kit.wire(kit.node(SOURCE, 0), kit.node(SINGLE, 0));
                    kit.wire(kit.node(SOURCE, 3), kit.node(SINGLE, 1));
                    for (int i = 0; i < 3; i++)
                        kit.wire(kit.node(SOURCE, i), kit.node(THREE, i));
                })
                .thenExecuteAfter(50, () -> helper.assertTrue(level(helper, SINGLE) == HeatLevel.SMOULDERING && level(helper, THREE) == HeatLevel.SMOULDERING, "do not get warm slowly: " + level(helper, SINGLE) + " " + level(helper, THREE)))
                .thenExecuteAfter(350, () -> {
                    HeaterDevice single = device(helper, SINGLE), three = device(helper, THREE);
                    LogUtils.getLogger().info("[heater] {} W, {} and {} W, {}; boilers {} and {}", single.watts, level(helper, SINGLE), three.watts, level(helper, THREE), boiler(helper, SINGLE), boiler(helper, THREE));
                    kit.near(3_000, single.watts, 200, "power of one phase");
                    kit.near(12_000, three.watts, 800, "power of three phases");
                    helper.assertTrue(level(helper, SINGLE) == HeatLevel.KINDLED, "one phase: " + level(helper, SINGLE));
                    helper.assertTrue(level(helper, THREE) == HeatLevel.SEETHING, "three phases: " + level(helper, THREE));
                    helper.assertTrue(boiler(helper, SINGLE) == 1 && boiler(helper, THREE) == 2, "boilers get " + boiler(helper, SINGLE) + " and " + boiler(helper, THREE));
                })
                .thenSucceed();
    }

    /** With two phases left it is a normal heater, and without power it cools down. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 1600)
    public static void missingPhaseIsNotEnough(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        heater(helper, THREE, HeaterKind.THREE);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (int i = 0; i < 2; i++)
                        kit.wire(kit.node(SOURCE, i), kit.node(THREE, i));
                })
                .thenExecuteAfter(600, () -> {
                    LogUtils.getLogger().info("[heater] two phases: {} W, {}", device(helper, THREE).watts, level(helper, THREE));
                    helper.assertTrue(level(helper, THREE) == HeatLevel.KINDLED, "with two phases " + level(helper, THREE));
                    helper.setBlock(SOURCE, net.minecraft.world.level.block.Blocks.AIR);
                })
                .thenExecuteAfter(450, () -> helper.assertTrue(level(helper, THREE) == HeatLevel.NONE, "stays hot: " + level(helper, THREE)))
                .thenSucceed();
    }
}
