package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.device.Cabinets;
import com.switchgear.device.InverterDevice;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.SoftStarterDevice;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorDevice;
import com.switchgear.motor.MotorKind;
import com.switchgear.source.ThreePhaseSourceDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Soft starters and frequency converters with the motors from 75 kW. */
@GameTestHolder(TestMod.MICRO)
@PrefixGameTestTemplate(false)
public class BigDriveTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos PANEL = new BlockPos(4, 2, 3);
    private static final BlockPos MOTOR = new BlockPos(4, 1, 5);
    private static final BlockPos CONTROL = new BlockPos(1, 1, 3);

    private static void wire(Kit kit, PanelDevice device, int volts) {
        kit.device(SOURCE, ThreePhaseSourceDevice.class).voltage = volts;
        for (int i = 0; i < 3; i++) {
            kit.wire(kit.node(SOURCE, i), device.node(PanelDevice.LINE[i]));
            kit.wire(device.node(PanelDevice.LOAD[i]), kit.node(MOTOR, i));
        }
    }

    /** As if machines used everything that the motor gives. */
    private static void load(GameTestHelper helper, boolean[] loaded) {
        helper.onEachTick(() -> {
            if (loaded[0])
                ((MotorBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(MOTOR))).updateFromNetwork(100, 100, 2);
        });
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void bigSoftStarter160kW(GameTestHelper helper) {
        softStart(helper, MotorKind.BIG_160, 400);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void bigSoftStarter315kW(GameTestHelper helper) {
        softStart(helper, MotorKind.HV_315, 690);
    }

    /** With eight seconds it needs much less than the six and a half times of a direct start. */
    private static void softStart(GameTestHelper helper, MotorKind kind, int volts) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.battery(CONTROL);
        kit.motor(MOTOR, kind);
        SoftStarterDevice starter = kit.panel(PANEL, "soft_starter_big");
        double[] peak = {0};
        boolean[] loaded = {false};
        load(helper, loaded);
        helper.onEachTick(() -> peak[0] = Math.max(peak[0], starter.poles[0].rms()));
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    starter.settings[0] = 4;
                    kit.volts(CONTROL, 0);
                    kit.wire(kit.plus(CONTROL), starter.node(SoftStarterDevice.S1));
                    kit.wire(kit.minus(CONTROL), starter.node(SoftStarterDevice.S2));
                    wire(kit, starter, volts);
                })
                .thenExecuteAfter(20, () -> { kit.near(0, kit.motor(MOTOR).rpm, 1, "without S1"); peak[0] = 0; kit.volts(CONTROL, 24); })
                .thenExecuteAfter(200, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    LogUtils.getLogger().info("[drive] soft start of {}: peak {} A of {} A, {} rpm, heat {}", kind, peak[0], kind.lineAmps(), motor.rpm, starter.heat());
                    kit.near(256, motor.rpm, 3, "speed");
                    helper.assertTrue(peak[0] < 4 * kind.lineAmps(), "starting current " + peak[0]);
                    helper.assertTrue(starter.progress == 1 && !starter.overload, "progress " + starter.progress);
                    loaded[0] = true;
                })
                .thenExecuteAfter(200, () -> {
                    helper.assertTrue(!starter.overload && starter.heat() < 1, "overload at full load, heat " + starter.heat());
                    kit.near(kind.lineAmps(), starter.shown[0], kind.lineAmps() * 0.1, "current at full load");
                    kit.volts(CONTROL, 0);
                    loaded[0] = false;
                })
                .thenExecuteAfter(180, () -> kit.near(0, kit.motor(MOTOR).rpm, 1, "speed after the stop"))
                .thenSucceed();
    }

    /** The small one is made for 100 A, which is enough for 50 kW, but not for 160. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 1600)
    public static void smallSoftStarterTripsWithABigMotor(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.battery(CONTROL);
        kit.motor(MOTOR, MotorKind.BIG_160);
        SoftStarterDevice starter = kit.panel(PANEL, "soft_starter");
        boolean[] loaded = {true};
        load(helper, loaded);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(CONTROL), starter.node(SoftStarterDevice.S1));
                    kit.wire(kit.minus(CONTROL), starter.node(SoftStarterDevice.S2));
                    wire(kit, starter, 400);
                    kit.volts(CONTROL, 24);
                })
                .thenWaitUntil(() -> helper.assertTrue(starter.overload, "waiting for the overload, heat " + starter.heat()))
                .thenExecuteAfter(100, () -> {
                    helper.assertTrue(starter.progress == 0, "runs on after the overload");
                    // Switching it off resets it when it has cooled down.
                    starter.coolDown();
                    kit.volts(CONTROL, 0);
                })
                .thenExecuteAfter(20, () -> helper.assertFalse(starter.overload, "is not reset"))
                .thenSucceed();
    }

    /** The biggest motor for it, with full load. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void smallSoftStarterCarries50kW(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.battery(CONTROL);
        kit.motor(MOTOR, MotorKind.KW_50);
        SoftStarterDevice starter = kit.panel(PANEL, "soft_starter");
        boolean[] loaded = {true};
        load(helper, loaded);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    starter.settings[0] = 5;
                    kit.wire(kit.plus(CONTROL), starter.node(SoftStarterDevice.S1));
                    kit.wire(kit.minus(CONTROL), starter.node(SoftStarterDevice.S2));
                    wire(kit, starter, 400);
                    kit.volts(CONTROL, 24);
                })
                .thenExecuteAfter(600, () -> helper.assertTrue(!starter.overload && starter.progress == 1 && starter.heat() < 1.3, "overload with 50 kW, heat " + starter.heat()))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 900)
    public static void bigInverter160kW(GameTestHelper helper) {
        inverter(helper, MotorKind.BIG_160, 400);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 900)
    public static void bigInverter315kW(GameTestHelper helper) {
        inverter(helper, MotorKind.HV_315, 690);
    }

    private static void inverter(GameTestHelper helper, MotorKind kind, int volts) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.motor(MOTOR, kind);
        InverterDevice inverter = kit.panel(PANEL, "inverter_big");
        boolean[] loaded = {false};
        load(helper, loaded);
        double[] peak = {0};
        helper.onEachTick(() -> peak[0] = Math.max(peak[0], kit.motor(MOTOR).current));
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    inverter.settings[InverterDevice.OUTPUT] = volts == 690 ? 1 : 0;
                    wire(kit, inverter, volts);
                })
                .thenExecuteAfter(60, () -> { kit.click(PANEL, 6.5, 6.8); helper.assertTrue(inverter.started, "START does nothing"); })
                .thenExecuteAfter(140, () -> {
                    helper.assertTrue(inverter.fault == InverterDevice.Fault.NONE, "fault " + inverter.fault);
                    kit.near(128, kit.motor(MOTOR).rpm, 3, "speed at 20 Hz");
                    inverter.settings[0] = InverterDevice.SPEEDS.length - 1;
                })
                .thenExecuteAfter(140, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    LogUtils.getLogger().info("[drive] {} on the converter: {} rpm, {} V, peak {} A of {} A, fault {}", kind, motor.rpm, motor.volts, peak[0], kind.lineAmps(), inverter.fault);
                    kit.near(256, motor.rpm, 4, "speed at 40 Hz");
                    kit.near(volts / Math.sqrt(3), motor.volts, 10, "voltage of a winding");
                    helper.assertTrue(peak[0] < 2 * kind.lineAmps(), "starting current " + peak[0]);
                    loaded[0] = true;
                })
                .thenExecuteAfter(250, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    float heat = Cabinets.of(helper.getLevel()).temperature(helper.absolutePos(PANEL));
                    LogUtils.getLogger().info("[drive] {} at full load: {} rpm, {} A, cabinet {}, input {} V, fault {}", kind, motor.rpm, motor.current, heat, inverter.shown[4], inverter.fault);
                    kit.near(1, inverter.shown[5], 0, "shows no power");
                    helper.assertTrue(inverter.fault == InverterDevice.Fault.NONE, "fault at full load " + inverter.fault);
                    kit.near(256, motor.rpm, 6, "speed at full load");
                    kit.near(kind.lineAmps(), motor.current, kind.lineAmps() * 0.12, "current at full load");
                    helper.assertTrue(!motor.overvoltage && heat < 75, "cabinet at " + heat);
                    kit.click(PANEL, 4.1, 6.8);
                })
                .thenExecuteAfter(160, () -> kit.near(0, kit.motor(MOTOR).rpm, 1, "speed after STOP"))
                .thenSucceed();
    }

    /** It wants three phases, and its settings are clicked where they are drawn. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 300)
    public static void bigInverterNeedsThreePhases(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(CONTROL);
        InverterDevice inverter = kit.panel(PANEL, "inverter_big");
        helper.assertTrue(inverter.combTerminal(0) < 0, "takes the comb");
        helper.assertTrue(inverter.sliderAt(12.4, 6.8).count() == 2 && inverter.sliderAt(10.2, 6.8).count() == InverterDevice.SPEEDS.length, "sliders");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(CONTROL), inverter.node(InverterDevice.LINE[0]));
                    kit.wire(kit.minus(CONTROL), inverter.node(InverterDevice.LINE[1]));
                    kit.volts(CONTROL, 230);
                    inverter.started = true;
                })
                .thenExecuteAfter(150, () -> helper.assertTrue(Math.abs(inverter.rpm) < 1, "runs on 230 V"))
                .thenSucceed();
    }
}
