package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.RectifierDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The small bridge rectifier. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class RectifierTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1), LOAD = new BlockPos(1, 1, 4);

    private static RectifierDevice build(Kit kit, double ohms, boolean turned) {
        kit.battery(SOURCE);
        kit.resistor(LOAD);
        RectifierDevice bridge = kit.panel(Kit.A, "bridge_rectifier");
        kit.helper.runAfterDelay(6, () -> {
            kit.wire(kit.plus(SOURCE), bridge.node(turned ? RectifierDevice.AC_2 : RectifierDevice.AC_1));
            kit.wire(kit.minus(SOURCE), bridge.node(turned ? RectifierDevice.AC_1 : RectifierDevice.AC_2));
            kit.wire(bridge.node(RectifierDevice.PLUS), kit.node(LOAD, 0));
            kit.wire(bridge.node(RectifierDevice.MINUS), kit.node(LOAD, 1));
            kit.ohms(LOAD, ohms);
        });
        return bridge;
    }

    /** Every half wave comes out the same way round. */
    private static void alternating(GameTestHelper helper, double volts, double ohms) {
        Kit kit = new Kit(helper);
        RectifierDevice bridge = build(kit, ohms, false);
        helper.startSequence()
                .thenExecuteAfter(8, () -> kit.ac(SOURCE, volts, 0))
                .thenExecuteAfter(60, () -> {
                    var results = com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData.load(helper.getLevel()).ticker.lastResults;
                    // What an ideal bridge makes of the few samples that a wave has, less two diodes.
                    int samples = results.getVoltages(kit.node(LOAD, 0)).length;
                    double ideal = 0;
                    for (int i = 0; i < samples; i++)
                        ideal += Math.pow(Math.max(0, Math.abs(volts * Math.sqrt(2) * Math.cos(2 * Math.PI * i / samples)) - 1.4), 2) / samples;
                    ideal = Math.sqrt(ideal);
                    kit.near(ideal, bridge.shown[1], ideal * 0.04, "effective voltage");
                    kit.near(volts, bridge.shown[0], volts * 0.02 + 0.2, "input");
                    kit.near((volts - 1.4) / ohms, bridge.shown[2], volts / ohms * 0.08, "current");
                    double[] plus = results.getVoltages(kit.node(LOAD, 0)), minus = results.getVoltages(kit.node(LOAD, 1));
                    double lowest = Double.MAX_VALUE;
                    for (int i = 0; i < plus.length; i++)
                        lowest = Math.min(lowest, plus[i] - minus[i]);
                    com.mojang.logging.LogUtils.getLogger().info("[diyot] {} V, {} Ohm: {} V DC, {} A, {} samples, lowest {}", volts, ohms, bridge.shown[1], bridge.shown[2], plus.length, lowest);
                    // Where the wave crosses zero, the voltage of the two diodes may be left.
                    helper.assertTrue(lowest > -1.5, "a part of the wave is upside down: " + lowest);
                    helper.assertFalse(bridge.overheated, "too hot");
                })
                .thenSucceed();
    }

    /** What a cabinet does with it: a relay, an elevator controller and a lamp in a door that need 24 V. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 300)
    public static void runsDevicesFor24Volts(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        RectifierDevice bridge = build(kit, 24, false);
        var relay = (com.switchgear.device.AuxRelayDevice) kit.panel(Kit.B, "aux_relay_24v");
        com.switchgear.elevator.ElevatorControllerDevice lift = kit.panel(new BlockPos(2, 2, 6), "elevator_controller");
        int[] drops = new int[1];
        boolean[] watch = new boolean[1];
        helper.onEachTick(() -> {
            if (watch[0] && (!relay.pulled || lift.state == com.switchgear.elevator.ElevatorControllerDevice.State.NO_POWER))
                drops[0]++;
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.ac(SOURCE, 24, 0);
                    kit.wire(bridge.node(RectifierDevice.PLUS), relay.node(0));
                    kit.wire(bridge.node(RectifierDevice.MINUS), relay.node(4));
                    kit.wire(bridge.node(RectifierDevice.PLUS), lift.node(com.switchgear.elevator.ElevatorControllerDevice.L));
                    kit.wire(bridge.node(RectifierDevice.MINUS), lift.node(com.switchgear.elevator.ElevatorControllerDevice.M));
                })
                .thenExecuteAfter(60, () -> {
                    com.mojang.logging.LogUtils.getLogger().info("[diyot] effective {} V, relay {}, controller {}", bridge.shown[1], relay.pulled, lift.state);
                    helper.assertTrue(relay.pulled, "the relay does not pull at " + bridge.shown[1] + " V");
                    helper.assertTrue(lift.state != com.switchgear.elevator.ElevatorControllerDevice.State.NO_POWER, "no power for the controller");
                    watch[0] = true;
                })
                .thenExecuteAfter(100, () -> helper.assertTrue(drops[0] == 0, "they let go " + drops[0] + " times"))
                .thenSucceed();
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 200)
    public static void twentyFourVolts(GameTestHelper helper) {
        alternating(helper, 24, 5);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 200)
    public static void mainsVoltage(GameTestHelper helper) {
        alternating(helper, 230, 50);
    }

    /** Direct voltage passes too, whichever way round it is connected. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void eitherWayRound(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        RectifierDevice bridge = build(kit, 10, true);
        helper.startSequence()
                .thenExecuteAfter(8, () -> kit.volts(SOURCE, 24))
                .thenExecuteAfter(40, () -> { kit.near(22.6, bridge.shown[1], 0.6, "from the wrong side"); kit.volts(SOURCE, -24); })
                .thenExecuteAfter(40, () -> { kit.near(22.6, bridge.shown[1], 0.6, "from the right side"); kit.volts(SOURCE, 0); })
                .thenExecuteAfter(40, () -> kit.near(0, bridge.shown[1], 0.1, "without an input"))
                .thenSucceed();
    }

    /** 50 A is twice as much as it can stand. */
    @GameTest(template = "empty", timeoutTicks = 1500)
    public static void stopsWhenItIsTooHot(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        RectifierDevice bridge = build(kit, 0.44, false);
        helper.startSequence()
                .thenExecuteAfter(8, () -> kit.ac(SOURCE, 24, 0))
                .thenExecuteAfter(40, () -> helper.assertFalse(bridge.overheated, "gives up at once, at " + bridge.shown[2] + " A"))
                .thenWaitUntil(() -> helper.assertTrue(bridge.overheated, "waiting until it is too hot, at " + bridge.shown[2] + " A"))
                .thenExecuteAfter(40, () -> { kit.near(0, bridge.shown[1], 0.3, "voltage while it cools"); kit.ohms(LOAD, 5); })
                .thenWaitUntil(() -> helper.assertTrue(!bridge.overheated && bridge.shown[1] > 20, "waiting until it is cool again, at " + bridge.shown[1] + " V"))
                .thenExecute(() -> helper.assertTrue(Kit.craftable(helper, "bridge_rectifier"), "no recipe"))
                .thenSucceed();
    }
}