package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.PanoConfig;
import com.switchgear.device.Cabinets;
import com.switchgear.device.ThreePhaseTransformerDevice;
import com.switchgear.door.DoorBlock;
import com.george_vi.electroenergetics.CEEBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Only here cabinets may explode, because other tests heat them on purpose. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = TestMod.ID)
public class ExplosionTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos PANEL = new BlockPos(4, 2, 4);

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        if (event.getServer() instanceof net.minecraft.gametest.framework.GameTestServer)
            PanoConfig.CABINET_EXPLOSIONS.set(false);
    }

    @BeforeBatch(batch = "explosion")
    public static void allow(ServerLevel level) {
        PanoConfig.CABINET_EXPLOSIONS.set(true);
    }

    @AfterBatch(batch = "explosion")
    public static void forbid(ServerLevel level) {
        PanoConfig.CABINET_EXPLOSIONS.set(false);
    }

    /** A fully loaded transformer behind a closed door, from 85 degrees on. */
    @GameTest(template = "empty", batch = "explosion", timeoutTicks = 900)
    public static void hotCabinetExplodes(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        ThreePhaseTransformerDevice transformer = kit.panel(PANEL, "transformer_3p_400_690_dry");
        helper.setBlock(PANEL.north(), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        Cabinets cabinets = Cabinets.of(helper.getLevel());
        BlockPos abs = helper.absolutePos(PANEL);
        for (int i = 0; i < 3; i++)
            kit.resistor(Rig.load(i));
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (int i = 0; i < 3; i++) {
                        kit.ohms(Rig.load(i), 690 * 690 / 15_000d);
                        kit.wire(kit.node(SOURCE, i), transformer.node(ThreePhaseTransformerDevice.LINE[i]));
                        kit.wire(transformer.node(ThreePhaseTransformerDevice.LOAD[i]), kit.node(Rig.load(i), 0));
                        kit.wire(kit.node(Rig.load(i), 1), transformer.node(ThreePhaseTransformerDevice.N_OUT));
                    }
                    kit.wire(kit.node(SOURCE, 3), transformer.node(ThreePhaseTransformerDevice.N_IN));
                    cabinets.setTemperature(abs, 85);
                })
                .thenExecuteAfter(180, () -> {
                    helper.assertTrue(CEEBlocks.ELECTRICAL_PANEL.has(helper.getBlockState(PANEL)), "exploded without a warning");
                    helper.assertTrue(cabinets.temperature(abs) > 86, "does not get hotter: " + cabinets.temperature(abs));
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(PANEL).isAir(), "waiting for the explosion at " + cabinets.temperature(abs)
                        + " degrees, " + (transformer.overheated ? "cut out" : "running")))
                .thenExecuteAfter(25, () -> helper.assertTrue(cabinets.temperature(abs) < 30, "the place stays hot"))
                .thenSucceed();
    }

    /** Whoever cools it in time saves it, and the countdown starts again. */
    @GameTest(template = "empty", batch = "explosion", timeoutTicks = 700)
    public static void coolingStopsTheCountdown(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.panel(PANEL, "time_relay");
        Cabinets cabinets = Cabinets.of(helper.getLevel());
        BlockPos abs = helper.absolutePos(PANEL);
        boolean[] hot = {true};
        helper.onEachTick(() -> cabinets.setTemperature(abs, hot[0] ? 95 : 50));
        helper.startSequence()
                .thenExecuteAfter(150, () -> hot[0] = false)
                .thenExecuteAfter(40, () -> hot[0] = true)
                .thenExecuteAfter(150, () -> {
                    helper.assertTrue(CEEBlocks.ELECTRICAL_PANEL.has(helper.getBlockState(PANEL)), "exploded although it was cooled");
                    hot[0] = false;
                })
                .thenSucceed();
    }
}