package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.switchgear.Switchgear;
import com.switchgear.device.BreakerDevice;
import com.switchgear.device.Cabinets;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.SurgeArresterDevice;
import com.switchgear.door.DoorBlock;
import com.switchgear.motor.MotorKind;
import com.switchgear.source.ThreePhaseSourceDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What happens above 690 V, with one and with many samples per tick. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class OvervoltageTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos PANEL = new BlockPos(4, 2, 4);
    private static final BlockPos ARRESTER = new BlockPos(6, 2, 4);

    private static void volts(Kit kit, double volts) {
        kit.device(SOURCE, ThreePhaseSourceDevice.class).voltage = volts;
    }

    /** Nothing at 690 V, not even between the two sides of a transformer without a neutral. At 1000 V it explodes. */
    @GameTest(template = "empty", batch = "explosion", timeoutTicks = 1200)
    public static void cabinetBurnsAbove690Volts(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        PanelDevice breaker = kit.panel(PANEL, "mccb");
        PanelDevice transformer = kit.panel(ARRESTER, "transformer_3p_400_690_dry");
        helper.setBlock(PANEL.north(), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        Cabinets cabinets = Cabinets.of(helper.getLevel());
        BlockPos abs = helper.absolutePos(PANEL), other = helper.absolutePos(ARRESTER);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    volts(kit, 690);
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(SOURCE, i), breaker.node(2 - i));
                        kit.wire(kit.node(SOURCE, i), transformer.node(7 - i));
                    }
                })
                .thenExecuteAfter(200, () -> {
                    helper.assertTrue(cabinets.temperature(abs) < 26, "690 V heat the cabinet to " + cabinets.temperature(abs));
                    helper.assertTrue(cabinets.temperature(other) < 45, "690 V heat the transformer to " + cabinets.temperature(other));
                    volts(kit, 1000);
                })
                .thenExecuteAfter(60, () -> helper.assertTrue(cabinets.temperature(abs) > 35, "1000 V do nothing: " + cabinets.temperature(abs)))
                .thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(PANEL).isAir(), "waiting for the explosion at " + cabinets.temperature(abs)))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 500)
    public static void arresterClampsThreePhases(GameTestHelper helper) {
        clamp(helper);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 500)
    public static void arresterClampsRealAc(GameTestHelper helper) {
        clamp(helper);
    }

    /** A supply with some impedance. The devices next to the arrester must not notice the surge. */
    private static void clamp(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        SurgeArresterDevice arrester = kit.panel(ARRESTER, "surge_arrester");
        PanelDevice breaker = kit.panel(PANEL, "mccb");
        Cabinets cabinets = Cabinets.of(helper.getLevel());
        BlockPos abs = helper.absolutePos(PANEL);
        for (int i = 0; i < 3; i++)
            kit.resistor(Rig.load(i));
        float[] before = {0};
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    volts(kit, 690);
                    for (int i = 0; i < 3; i++) {
                        kit.ohms(Rig.load(i), 2);
                        kit.wire(kit.node(SOURCE, i), kit.node(Rig.load(i), 0));
                        kit.wire(kit.node(Rig.load(i), 1), arrester.node(3 - i));
                        kit.wire(kit.node(Rig.load(i), 1), breaker.node(2 - i));
                    }
                })
                .thenExecuteAfter(60, () -> {
                    kit.near(0, arrester.wear, 1e-9, "wear at 690 V");
                    helper.assertTrue(arrester.shown[3] == 0, "it does not notice that its earth is missing");
                    kit.wire(kit.node(SOURCE, ThreePhaseSourceDevice.PE), arrester.node(4));
                })
                .thenExecuteAfter(60, () -> {
                    kit.near(0, arrester.wear, 1e-9, "wear at 690 V with earth");
                    kit.near(690 / Math.sqrt(3), arrester.shown[1], 12, "voltage against earth");
                    helper.assertTrue(arrester.shown[3] == 1, "it does not notice its earth");
                    volts(kit, 1000);
                })
                .thenExecuteAfter(60, () -> {
                    kit.near(SurgeArresterDevice.LIMITS[1], arrester.shown[1], 15, "clamped voltage");
                    helper.assertTrue(arrester.wear > 0 && !arrester.dead(), "wear " + arrester.wear);
                    helper.assertTrue(cabinets.temperature(abs) < 32, "the devices got the surge: " + cabinets.temperature(abs));
                    volts(kit, 690);
                })
                .thenExecuteAfter(60, () -> { before[0] = arrester.wear; kit.near(0, arrester.shown[2], 0.1, "still conducting"); })
                .thenExecuteAfter(40, () -> {
                    kit.near(before[0], arrester.wear, 1e-9, "wear after the surge");
                    // For 400 V it has to act much earlier.
                    volts(kit, 400);
                })
                .thenExecuteAfter(10, () -> arrester.settings[0] = 0)
                .thenExecuteAfter(40, () -> { kit.near(before[0], arrester.wear, 1e-9, "wear at 400 V"); volts(kit, 600); })
                .thenExecuteAfter(60, () -> kit.near(SurgeArresterDevice.LIMITS[0], arrester.shown[1], 12, "clamped voltage in a net for 400 V"))
                .thenSucceed();
    }

    /** Nothing can hold down a supply without impedance, but the breaker in front of the arrester gives way. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void arresterTripsTheBreaker(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        BreakerDevice breaker = kit.panel(PANEL, "breaker_3p");
        SurgeArresterDevice arrester = kit.panel(ARRESTER, "surge_arrester");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    volts(kit, 690);
                    breaker.settings[0] = 7;
                    breaker.closed = true;
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(SOURCE, i), breaker.node(2 - i));
                        kit.wire(breaker.node(5 - i), arrester.node(3 - i));
                    }
                    kit.wire(kit.node(SOURCE, ThreePhaseSourceDevice.PE), arrester.node(4));
                })
                .thenExecuteAfter(40, () -> { helper.assertTrue(breaker.closed, "trips at 690 V"); volts(kit, 1000); })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(breaker.tripped && !breaker.closed, "the breaker holds, wear " + arrester.wear);
                    helper.assertTrue(!arrester.dead() && CEEBlocks.ELECTRICAL_PANEL.has(helper.getBlockState(ARRESTER)), "the arrester is used up");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 900)
    public static void motorsBurnAboveTheirLimit(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        BlockPos star = new BlockPos(2, 1, 6), high = new BlockPos(4, 1, 5), single = new BlockPos(6, 1, 6), healthy = new BlockPos(8, 1, 6);
        kit.motor(star, MotorKind.KW_10);
        kit.motor(high, MotorKind.HV_55);
        kit.motor(single, MotorKind.SINGLE_1_5);
        kit.motor(healthy, MotorKind.SINGLE_1_5);
        BlockPos home = new BlockPos(8, 1, 1);
        helper.setBlock(home, Switchgear.SOURCE.get());
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    volts(kit, 690);
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(SOURCE, i), kit.node(star, i));
                        kit.wire(kit.node(SOURCE, i), kit.node(high, i));
                    }
                    kit.wire(kit.node(star, 4), kit.node(star, 5));
                    kit.wire(kit.node(star, 5), kit.node(star, 6));
                    kit.wire(kit.node(home, 0), kit.node(healthy, 0));
                    kit.wire(kit.node(home, 3), kit.node(healthy, 1));
                    kit.wire(kit.node(SOURCE, 0), kit.node(single, 0));
                    kit.wire(kit.node(SOURCE, 3), kit.node(single, 1));
                })
                .thenExecuteAfter(200, () -> {
                    for (BlockPos motor : new BlockPos[]{star, high, healthy})
                        helper.assertTrue(!kit.motor(motor).overvoltage && !kit.motor(motor).burnt && kit.motor(motor).heat() < 0.6, "heat " + kit.motor(motor).heat());
                    helper.assertTrue(kit.motor(single).overvoltage, "398 V are fine for a motor for 230 V");
                    volts(kit, 1000);
                })
                .thenExecuteAfter(500, () -> {
                    helper.assertTrue(kit.motor(star).burnt, "star at 1000 V: heat " + kit.motor(star).heat());
                    helper.assertTrue(kit.motor(high).burnt, "690 V motor at 1000 V: heat " + kit.motor(high).heat());
                    helper.assertTrue(kit.motor(single).burnt, "single phase motor at 577 V: heat " + kit.motor(single).heat());
                    helper.assertFalse(kit.motor(healthy).burnt, "burns at 230 V");
                })
                .thenSucceed();
    }
}
