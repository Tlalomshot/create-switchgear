package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.switchgear.PanoConfig;
import com.switchgear.Switchgear;
import com.switchgear.device.CapacitorDevice;
import com.switchgear.device.HarmonicFilterDevice;
import com.switchgear.device.Harmonics;
import com.switchgear.device.InverterDevice;
import com.switchgear.device.LineReactorDevice;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.PowerFactorRelayDevice;
import com.switchgear.device.ShuntReactorDevice;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.switchgear.source.ThreePhaseSourceDevice;
import com.simibubi.create.AllItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.MICRO)
@PrefixGameTestTemplate(false)
public class HarmonicsTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos MOTOR = new BlockPos(6, 1, 6);
    private static final BlockPos DRIVE = new BlockPos(6, 3, 3);
    private static final BlockPos FIRST = new BlockPos(2, 3, 3);
    private static final BlockPos SECOND = new BlockPos(4, 3, 3);
    private static final BlockPos THIRD = new BlockPos(2, 5, 3);

    /** 160 kW at full load, which is about 113 A of harmonics. @param before what the converter is fed from, or null */
    private static InverterDevice drive(GameTestHelper helper, Kit kit) {
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.motor(MOTOR, MotorKind.BIG_160);
        InverterDevice inverter = kit.panel(DRIVE, "inverter_big");
        inverter.settings[0] = InverterDevice.SPEEDS.length - 1;
        helper.onEachTick(() -> {
            if (helper.getBlockEntity(MOTOR) instanceof MotorBlockEntity motor && Math.abs(kit.motor(MOTOR).rpm) > 250)
                motor.updateFromNetwork(100, 100, 2);
        });
        helper.runAfterDelay(8, () -> {
            for (int i = 0; i < 3; i++)
                kit.wire(inverter.node(PanelDevice.LOAD[i]), kit.node(MOTOR, i));
            inverter.started = true;
        });
        return inverter;
    }

    private static void feed(Kit kit, PanelDevice device) {
        for (int i = 0; i < 3; i++)
            kit.wire(kit.node(SOURCE, i), device.node(PanelDevice.LINE[i]));
    }

    private static void capacitor(Kit kit, CapacitorDevice capacitor) {
        for (int i = 0; i < 3; i++)
            kit.wire(kit.node(SOURCE, i), capacitor.node(CapacitorDevice.PHASES[i]));
    }

    /** The plain capacitor bursts next to the converter, the one with a reactor does not. Copper repairs it. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 2600)
    public static void capacitorBurstsNextToAConverter(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        InverterDevice inverter = drive(helper, kit);
        CapacitorDevice plain = kit.panel(FIRST, "capacitor_5kvar"), detuned = kit.panel(SECOND, "capacitor_5kvar_detuned");
        helper.startSequence()
                .thenExecuteAfter(8, () -> { feed(kit, inverter); capacitor(kit, plain); capacitor(kit, detuned); })
                .thenExecuteAfter(250, () -> {
                    LogUtils.getLogger().info("[thd] converter alone: {} %, motor {} A, calculated in {} us", plain.shown[2], kit.motor(MOTOR).current, Harmonics.of(helper.getLevel()).duration / 1000);
                    kit.near(14, plain.shown[2], 2.5, "distortion with a plain capacitor");
                    helper.assertFalse(plain.burst, "burst at once");
                })
                .thenWaitUntil(() -> helper.assertTrue(plain.burst, "waiting for the capacitor, heat " + plain.heat()))
                .thenExecuteAfter(60, () -> {
                    helper.assertFalse(detuned.burst || detuned.heat() > 1.3, "the detuned one suffers too: " + detuned.heat());
                    helper.assertTrue(plain.shown[1] < 0.1 && detuned.shown[1] > 5, "currents " + plain.shown[1] + ", " + detuned.shown[1]);
                    // It does not resonate any more.
                    kit.near(11.3, detuned.shown[2], 2, "distortion without it");
                    kit.use(FIRST, AllItems.COPPER_SHEET.asStack());
                    helper.assertFalse(plain.burst, "copper does not repair it");
                })
                .thenSucceed();
    }

    /** With the filter the same capacitor lives. Switched off, the distortion comes back. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 1600)
    public static void filterCleansTheLine(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        InverterDevice inverter = drive(helper, kit);
        CapacitorDevice plain = kit.panel(FIRST, "capacitor_5kvar");
        HarmonicFilterDevice filter = kit.panel(SECOND, "harmonic_filter");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    // The line goes on from its lower terminals.
                    feed(kit, filter);
                    for (int i = 0; i < 3; i++)
                        kit.wire(filter.node(PanelDevice.LOAD[i]), inverter.node(PanelDevice.LINE[i]));
                    capacitor(kit, plain);
                })
                .thenExecuteAfter(300, () -> {
                    LogUtils.getLogger().info("[thd] filter: {} % instead of {} %, load {} %", filter.shown[0], filter.shown[1], filter.shown[2]);
                    helper.assertTrue(filter.running() && filter.shown[0] < 1.5 && filter.shown[1] > 11, "filter: " + filter.shown[0] + " of " + filter.shown[1]);
                    kit.near(75, filter.shown[2], 12, "load of the filter");
                })
                .thenExecuteAfter(900, () -> {
                    helper.assertTrue(!plain.burst && plain.heat() < 1.2, "capacitor in spite of the filter: " + plain.heat());
                    kit.click(SECOND, 3.5, 6.8);
                    helper.assertFalse(filter.on, "STOP does nothing");
                })
                .thenExecuteAfter(60, () -> helper.assertTrue(plain.shown[2] > 10, "still clean without the filter: " + plain.shown[2]))
                .thenSucceed();
    }

    /** Half of it comes through a line reactor, and nothing gets to a line with its own supply. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void lineReactorHalvesIt(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        InverterDevice inverter = drive(helper, kit);
        LineReactorDevice reactor = kit.panel(SECOND, "line_reactor_500a");
        CapacitorDevice near = kit.panel(FIRST, "capacitor_2_5kvar_detuned"), other = kit.panel(THIRD, "capacitor_2_5kvar_detuned");
        BlockPos second = new BlockPos(1, 1, 6);
        helper.setBlock(second, Switchgear.SOURCE.get());
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    feed(kit, reactor);
                    for (int i = 0; i < 3; i++) {
                        kit.wire(reactor.node(PanelDevice.LOAD[i]), inverter.node(PanelDevice.LINE[i]));
                        kit.wire(kit.node(second, i), other.node(CapacitorDevice.PHASES[i]));
                    }
                    capacitor(kit, near);
                })
                .thenExecuteAfter(350, () -> {
                    LogUtils.getLogger().info("[thd] line reactor: {} %, other line {} %, {} rpm", near.shown[2], other.shown[2], kit.motor(MOTOR).rpm);
                    kit.near(5.7, near.shown[2], 1, "distortion in front of the reactor");
                    kit.near(0, other.shown[2], 0.01, "distortion of another line");
                    kit.near(256, kit.motor(MOTOR).rpm, 4, "speed behind the reactor");
                    helper.assertFalse(reactor.overheated, "too hot");
                })
                .thenSucceed();
    }

    /** In a batch of its own, because the config is the same for all tests. */
    @GameTest(template = "empty", batch = "harmonics_config", timeoutTicks = 500)
    public static void configSwitchesThemOff(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(SOURCE);
        kit.motor(MOTOR, MotorKind.BIG_160);
        InverterDevice inverter = kit.panel(DRIVE, "inverter_big");
        HarmonicFilterDevice filter = kit.panel(SECOND, "harmonic_filter");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(SOURCE, 600);
                    kit.wire(kit.plus(SOURCE), filter.node(PanelDevice.LINE[0]));
                    kit.wire(kit.minus(SOURCE), filter.node(PanelDevice.LINE[1]));
                    for (int i = 0; i < 2; i++)
                        kit.wire(filter.node(PanelDevice.LOAD[i]), inverter.node(PanelDevice.LINE[i]));
                    for (int i = 0; i < 3; i++)
                        kit.wire(inverter.node(PanelDevice.LOAD[i]), kit.node(MOTOR, i));
                    inverter.started = true;
                })
                .thenExecuteAfter(200, () -> {
                    helper.assertTrue(filter.shown[1] > 0.3, "no distortion: " + filter.shown[1]);
                    PanoConfig.HARMONICS.set(false);
                })
                .thenExecuteAfter(45, () -> {
                    double thd = filter.shown[1];
                    PanoConfig.HARMONICS.set(true);
                    kit.near(0, thd, 0.06, "distortion although it is switched off");
                })
                .thenSucceed();
    }

    /** What the capacitor gives, the reactor takes. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 500)
    public static void shuntReactorBalancesACapacitor(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        PowerFactorRelayDevice relay = kit.panel(FIRST, "power_factor_relay");
        CapacitorDevice capacitor = kit.panel(SECOND, "capacitor_10kvar");
        ShuntReactorDevice reactor = kit.panel(THIRD, "shunt_reactor_10kvar");
        com.george_vi.electroenergetics.foundation.nodes.InWorldNode[] line = new com.george_vi.electroenergetics.foundation.nodes.InWorldNode[3];
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.node(SOURCE, 0), relay.node(PowerFactorRelayDevice.L1));
                    kit.wire(kit.node(SOURCE, 1), relay.node(2));
                    kit.wire(kit.node(SOURCE, 2), relay.node(1));
                    line[0] = relay.node(PowerFactorRelayDevice.T1);
                    line[1] = kit.node(SOURCE, 1);
                    line[2] = kit.node(SOURCE, 2);
                    for (int i = 0; i < 3; i++)
                        kit.wire(line[i], capacitor.node(CapacitorDevice.PHASES[i]));
                })
                .thenExecuteAfter(120, () -> {
                    kit.near(-10_000, relay.shown[1], 900, "reactive power of the capacitor");
                    for (int i = 0; i < 3; i++)
                        kit.wire(line[i], reactor.node(PanelDevice.LINE[i]));
                })
                .thenExecuteAfter(150, () -> {
                    LogUtils.getLogger().info("[thd] capacitor and shunt reactor: {} W, {} var, reactor {} A", relay.shown[0], relay.shown[1], reactor.shown[1]);
                    kit.near(0, relay.shown[1], 900, "reactive power of both");
                    kit.near(14.5, reactor.shown[1], 1, "current of the reactor");
                })
                .thenSucceed();
    }

    /** A small power supply and a direct start disturb nobody. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 300)
    public static void smallThingsAreHarmless(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        PanelDevice supply = kit.panel(FIRST, "smps_24v");
        CapacitorDevice capacitor = kit.panel(SECOND, "capacitor_10kvar");
        for (String id : new String[]{"harmonic_filter", "line_reactor_120a", "line_reactor_500a", "shunt_reactor_2_5kvar", "shunt_reactor_5kvar", "shunt_reactor_10kvar", "capacitor_10kvar_detuned"})
            helper.assertTrue(Kit.craftable(helper, id), id + " has no recipe");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.node(SOURCE, 0), supply.node(1));
                    kit.wire(kit.node(SOURCE, 3), supply.node(0));
                    capacitor(kit, capacitor);
                })
                .thenExecuteAfter(200, () -> helper.assertTrue(capacitor.shown[2] < 0.5 && capacitor.heat() < 1.1, "distortion " + capacitor.shown[2] + ", heat " + capacitor.heat()))
                .thenSucceed();
    }
}
