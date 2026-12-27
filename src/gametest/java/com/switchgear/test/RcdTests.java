package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.rcd.RcdAttachment;
import com.switchgear.rcd.RcdType;
import com.switchgear.thermal.ThermalRelayAttachment;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class RcdTests {

    /** Big, uneven loads return through the neutral, so nothing is missing. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void unevenLoadsDoNotTrip(GameTestHelper helper) {
        RcdRig rig = new RcdRig(helper, RcdType.LIFE);
        helper.startSequence()
                .thenExecuteAfter(8, () -> { rig.wireAll(230 / 90d, 23, 1_000_000); rig.lever(); })
                .thenExecuteAfter(100, () -> {
                    LogUtils.getLogger().info("[pano] residual with 90 A and 10 A loads: {} mA", rig.rcd.shownResidual * 1000);
                    helper.assertTrue(rig.rcd.closed, "tripped without a leak");
                    rig.near(90, rig.rcd.shownCurrents[0], 1.5, "current");
                    rig.near(0, rig.rcd.shownResidual, 0.0005, "residual");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void life20mA(GameTestHelper helper) {
        leak(helper, RcdType.LIFE, 20, 40);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void fire200mA(GameTestHelper helper) {
        leak(helper, RcdType.FIRE, 200, 400);
    }

    private static void leak(GameTestHelper helper, RcdType type, double harmless, double dangerous) {
        RcdRig rig = new RcdRig(helper, type);
        helper.startSequence()
                .thenExecuteAfter(8, () -> { rig.wireAll(23, 23, 23); rig.connectLeak(harmless); rig.lever(); })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(rig.rcd.closed, "tripped at " + harmless + " mA");
                    rig.near(harmless / 1000, rig.rcd.shownResidual, harmless / 1000 * 0.05, "residual");
                    rig.leak(dangerous);
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertFalse(rig.rcd.closed, "did not trip at " + dangerous + " mA");
                    helper.assertTrue(rig.rcd.tripped, "no trip mark");
                    rig.near(dangerous / 1000, rig.rcd.shownResidual, dangerous / 1000 * 0.05, "tripping current");
                    rig.lever();
                })
                // The fault is still there.
                .thenExecuteAfter(8, () -> { helper.assertTrue(rig.rcd.tripped && !rig.rcd.closed, "stayed on with the fault"); rig.leak(1); rig.lever(); })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(rig.rcd.closed && !rig.rcd.tripped, "did not stay on after the repair");
                    rig.near(10, rig.rcd.shownCurrents[2], 0.3, "current after the repair");
                    rig.lever();
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(!rig.rcd.closed && !rig.rcd.tripped, "switching off by hand looks like a trip");
                    rig.near(0, rig.rcd.shownCurrents[2], 0.01, "current while off");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void testButtonNeedsPower(GameTestHelper helper) {
        RcdRig rig = new RcdRig(helper, RcdType.LIFE);
        helper.startSequence()
                .thenExecuteAfter(8, () -> { rig.wireAll(23, 23, 23); rig.supply(0); rig.lever(); })
                .thenExecuteAfter(10, () -> rig.test())
                .thenExecuteAfter(15, () -> { helper.assertTrue(rig.rcd.closed, "TEST tripped without power"); rig.supply(230); })
                .thenExecuteAfter(15, () -> { helper.assertTrue(rig.rcd.closed, "tripped when power came back"); rig.test(); })
                .thenExecuteAfter(8, () -> helper.assertTrue(rig.rcd.tripped, "TEST did not trip"))
                .thenSucceed();
    }

    /** A pig walks into a bare 230 V wire. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void animalOnBareWireTrips(GameTestHelper helper) {
        RcdRig rig = new RcdRig(helper, RcdType.LIFE);
        BlockPos end = new BlockPos(4, 1, 0);
        for (int x = 2; x <= 6; x++)
            for (int z = 1; z <= 3; z++)
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        helper.setBlock(end, com.george_vi.electroenergetics.CEEBlocks.CREATIVE_RESISTOR.getDefaultState());
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    rig.wireAll(23, 23, 23);
                    InfrastructureSavedData.load(helper.getLevel()).connect(rig.rcd.node(RcdAttachment.LOAD[0]), rig.node(end, 0), CEEWireTypes.COPPER.get());
                    rig.lever();
                })
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(rig.rcd.closed, "tripped before anything touched the wire");
                    helper.spawn(EntityType.PIG, new BlockPos(4, 1, 2));
                })
                .thenWaitUntil(() -> helper.assertTrue(rig.rcd.tripped, "the pig is still being shocked"))
                .thenExecute(() -> {
                    LogUtils.getLogger().info("[pano] pig tripped the RCD with {} mA", rig.rcd.shownResidual * 1000);
                    rig.near(0.058, rig.rcd.shownResidual, 0.01, "current through the pig");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void rcdStateDropsAndRecipes(GameTestHelper helper) {
        RcdRig rig = new RcdRig(helper, RcdType.FIRE);
        helper.startSequence()
                .thenExecuteAfter(8, () -> { rig.wireAll(23, 23, 23); rig.connectLeak(400); rig.lever(); })
                .thenExecuteAfter(12, () -> {
                    CompoundTag saved = new CompoundTag();
                    rig.rcd.write(saved, false, helper.getLevel().registryAccess());
                    RcdAttachment copy = new RcdAttachment(rig.rcd.type, RcdType.FIRE);
                    copy.read(saved, false, helper.getLevel().registryAccess());
                    CompoundTag again = new CompoundTag();
                    copy.write(again, false, helper.getLevel().registryAccess());
                    helper.assertTrue(copy.tripped && saved.equals(again), "saved data differs");
                    helper.assertTrue(rig.rcd.getDrops().getFirst().is(Switchgear.RCDS.get(RcdType.FIRE).get()), "wrong drop");
                    for (RcdType type : RcdType.values())
                        helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Switchgear.rl(type.id)).isPresent(), "recipe " + type.id);
                })
                .thenSucceed();
    }

    // Several samples per tick, the precise AC mode of Electro Energetics.

    @BeforeBatch(batch = "microticks")
    public static void preciseMode(ServerLevel level) {
        CEEConfigs.server().simulationConfig.microTicks.set(8);
    }

    @AfterBatch(batch = "microticks")
    public static void normalMode(ServerLevel level) {
        CEEConfigs.server().simulationConfig.microTicks.set(1);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 200)
    public static void preciseAcRcd(GameTestHelper helper) {
        RcdRig rig = new RcdRig(helper, RcdType.LIFE);
        helper.startSequence()
                .thenExecuteAfter(8, () -> { rig.wireAll(5, 23, 1_000_000); rig.ac(); rig.connectLeak(20); rig.lever(); })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(rig.rcd.closed, "tripped at 20 mA");
                    rig.near(46, rig.rcd.shownCurrents[0], 1, "RMS current");
                    rig.near(0.02, rig.rcd.shownResidual, 0.001, "residual");
                    rig.leak(40);
                })
                .thenExecuteAfter(5, () -> helper.assertTrue(rig.rcd.tripped, "did not trip at 40 mA"))
                .thenSucceed();
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 200)
    public static void preciseAcContactorAndRelay(GameTestHelper helper) {
        Rig rig = new Rig(helper, ContactorSize.A40).withRelay(25);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    rig.wireAll(11.5);
                    rig.supply(325, 325, 325);
                    rig.coil(325);
                    for (int i = 0; i < 4; i++) {
                        CreativeBatteryDevice battery = rig.device(i < 3 ? Rig.source(i) : Rig.COIL, CreativeBatteryDevice.class);
                        battery.acFrequency = 1;
                        battery.phaseOffset = i * 120;
                    }
                })
                .thenExecuteAfter(150, () -> {
                    helper.assertTrue(rig.contactor.closed, "contactor is open");
                    helper.assertTrue(rig.relay.trip == ThermalRelayAttachment.Trip.NONE, "relay tripped by " + rig.relay.trip);
                    rig.near(20, rig.contactor.shownCurrents[1], 0.6, "contactor RMS current");
                    rig.near(20, rig.relay.shownCurrents[1], 0.6, "relay RMS current");
                    rig.near(230, rig.contactor.shownVoltage, 3, "coil RMS voltage");
                })
                .thenSucceed();
    }
}