package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.InverterDevice;
import com.switchgear.device.PhaseRelayDevice;
import com.switchgear.device.SoftStarterDevice;
import com.switchgear.motor.MotorDevice;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.CEEItems;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The batch "microticks" is set up in RcdTests. Its batteries make 20 Hz, which is 128 RPM. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class MotorTests {
    private static final BlockPos MOTOR = new BlockPos(4, 1, 7);
    private static final BlockPos SHAFT = new BlockPos(4, 1, 6);
    private static final BlockPos S1 = Rig.source(0);

    private static void shaft(GameTestHelper helper) {
        helper.setBlock(SHAFT, AllBlocks.SHAFT.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
    }

    private static float shaftSpeed(GameTestHelper helper) {
        return ((KineticBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(SHAFT))).getSpeed();
    }

    private static Kit directMotor(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.supply();
        kit.motor(MOTOR, MotorKind.THREE_PHASE);
        shaft(helper);
        return kit;
    }

    private static void wireDirect(Kit kit) {
        kit.wireSupply();
        for (int i = 0; i < 3; i++)
            kit.wire(kit.plus(Rig.source(i)), kit.node(MOTOR, i));
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 300)
    public static void motorFollowsThePhases(GameTestHelper helper) {
        Kit kit = directMotor(helper);
        double[] peak = {0};
        float[] forward = {0};
        helper.onEachTick(() -> { if (helper.getTick() > 3) peak[0] = Math.max(peak[0], kit.motor(MOTOR).current); });
        helper.startSequence()
                .thenExecuteAfter(8, () -> { wireDirect(kit); kit.supplyAc(230, 1); })
                .thenExecuteAfter(60, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    LogUtils.getLogger().info("[pano] motor: {} RPM, {} A, starting current {} A", motor.rpm, motor.current, peak[0]);
                    kit.near(128, motor.rpm, 2, "speed");
                    helper.assertTrue(peak[0] > 60, "starting current " + peak[0]);
                    helper.assertTrue(motor.current < 6, "no load current " + motor.current);
                    forward[0] = shaftSpeed(helper);
                    kit.near(128, Math.abs(forward[0]), 2, "shaft speed");
                    kit.supplyAc(230, -1);
                })
                .thenExecuteAfter(80, () -> {
                    kit.near(-128, kit.motor(MOTOR).rpm, 2, "speed with two phases swapped");
                    kit.near(-forward[0], shaftSpeed(helper), 2, "shaft with two phases swapped");
                })
                .thenSucceed();
    }

    /** With a missing phase it hums, heats up and burns. A copper spool repairs it. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 500)
    public static void missingPhaseBurnsTheMotor(GameTestHelper helper) {
        Kit kit = directMotor(helper);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wireSupply();
                    kit.wire(kit.plus(Rig.source(0)), kit.node(MOTOR, 0));
                    kit.wire(kit.plus(Rig.source(1)), kit.node(MOTOR, 1));
                    kit.supplyAc(230, 1);
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(Math.abs(kit.motor(MOTOR).rpm) < 1, "started with two phases");
                    helper.assertFalse(kit.motor(MOTOR).burnt, "burnt after two seconds");
                })
                .thenWaitUntil(() -> helper.assertTrue(kit.motor(MOTOR).burnt, "waiting for it to burn, heat " + kit.motor(MOTOR).heat()))
                .thenExecuteAfter(10, () -> {
                    BlockPos abs = helper.absolutePos(MOTOR);
                    helper.getLevel().getBlockState(abs).useItemOn(CEEItems.COPPER_WIRE_SPOOL.asStack(), helper.getLevel(), kit.player,
                            InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
                    helper.assertFalse(kit.motor(MOTOR).burnt, "was not rewound");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 400)
    public static void softStarterLimitsTheCurrent(GameTestHelper helper) {
        Kit kit = directMotor(helper);
        BlockPos control = new BlockPos(7, 2, 4);
        kit.battery(control);
        SoftStarterDevice starter = kit.panel(Kit.A, "soft_starter");
        double[] peak = {0};
        helper.onEachTick(() -> { if (helper.getTick() > 3) peak[0] = Math.max(peak[0], kit.motor(MOTOR).current); });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wireSupply();
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.plus(Rig.source(i)), starter.node(SoftStarterDevice.LINE[i]));
                        kit.wire(starter.node(SoftStarterDevice.LOAD[i]), kit.node(MOTOR, i));
                    }
                    kit.wire(kit.plus(control), starter.node(SoftStarterDevice.S1));
                    kit.wire(kit.minus(control), starter.node(SoftStarterDevice.S2));
                    kit.volts(control, 0);
                    kit.supplyAc(110, 1); // the rated voltage at 20 Hz
                })
                .thenExecuteAfter(20, () -> { kit.near(0, kit.motor(MOTOR).rpm, 0.1, "speed before the start"); kit.volts(control, 24); })
                .thenExecuteAfter(120, () -> {
                    LogUtils.getLogger().info("[pano] soft starter: {} RPM, peak {} A, progress {}", kit.motor(MOTOR).rpm, peak[0], starter.progress);
                    kit.near(128, kit.motor(MOTOR).rpm, 2, "speed");
                    helper.assertTrue(starter.progress == 1, "ramp is not finished");
                    helper.assertTrue(peak[0] < 50, "peak current " + peak[0]);
                    kit.near(110, kit.motor(MOTOR).volts, 2, "voltage after the ramp");
                    kit.volts(control, 0);
                })
                .thenExecuteAfter(120, () -> kit.near(0, kit.motor(MOTOR).rpm, 0.1, "speed after the stop"))
                .thenSucceed();
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 400)
    public static void phaseRelayFindsFaults(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.supply();
        PhaseRelayDevice relay = kit.panel(Kit.A, "phase_relay");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wireSupply();
                    for (int i = 0; i < 3; i++)
                        kit.wire(kit.plus(Rig.source(i)), relay.node(3 - i));
                    kit.supplyAc(230, 1);
                })
                .thenExecuteAfter(70, () -> { expect(helper, relay, PhaseRelayDevice.Fault.OK); kit.supplyAc(230, -1); })
                .thenExecuteAfter(40, () -> { expect(helper, relay, PhaseRelayDevice.Fault.SEQUENCE); kit.supplyAc(150, 1); })
                .thenExecuteAfter(40, () -> { expect(helper, relay, PhaseRelayDevice.Fault.UNDERVOLTAGE); kit.supplyAc(300, 1); })
                .thenExecuteAfter(40, () -> { expect(helper, relay, PhaseRelayDevice.Fault.OVERVOLTAGE); kit.supplyAc(230, 1); kit.volts(Rig.source(1), 0); })
                .thenExecuteAfter(40, () -> { expect(helper, relay, PhaseRelayDevice.Fault.PHASE_LOSS); kit.supplyAc(230, 1); })
                .thenExecuteAfter(80, () -> expect(helper, relay, PhaseRelayDevice.Fault.OK))
                .thenSucceed();
    }

    private static void expect(GameTestHelper helper, PhaseRelayDevice relay, PhaseRelayDevice.Fault fault) {
        helper.assertTrue(relay.fault == fault, "expected " + fault + ", got " + relay.fault + " " + java.util.Arrays.toString(relay.shown));
    }

    /** The normal game: a DC battery, the converter and a motor, without any special settings. */
    @GameTest(template = "empty", timeoutTicks = 700)
    public static void inverterOnDc(GameTestHelper helper) {
        inverter(helper, false);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 700)
    public static void inverterOnThreePhases(GameTestHelper helper) {
        inverter(helper, true);
    }

    private static void inverter(GameTestHelper helper, boolean ac) {
        Kit kit = directMotor(helper);
        InverterDevice inverter = kit.panel(Kit.A, "inverter");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    if (ac) {
                        kit.wireSupply();
                        for (int i = 0; i < 3; i++)
                            kit.wire(kit.plus(Rig.source(i)), inverter.node(InverterDevice.LINE[i]));
                        kit.supplyAc(230, 1);
                    } else {
                        kit.wire(kit.plus(S1), inverter.node(InverterDevice.LINE[0]));
                        kit.wire(kit.minus(S1), inverter.node(InverterDevice.LINE[1]));
                        kit.volts(S1, 230);
                    }
                    for (int i = 0; i < 3; i++)
                        kit.wire(inverter.node(InverterDevice.LOAD[i]), kit.node(MOTOR, i));
                })
                .thenExecuteAfter(60, () -> {
                    kit.near(0, kit.motor(MOTOR).rpm, 0.1, "speed before START");
                    kit.click(Kit.A, 6.5, 6.8);
                    helper.assertTrue(inverter.started, "START does nothing");
                })
                .thenExecuteAfter(90, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    LogUtils.getLogger().info("[pano] inverter (ac {}): {} RPM, {} V, {} A, input {} V", ac, motor.rpm, motor.volts, motor.current, inverter.shown[4]);
                    kit.near(128, motor.rpm, 3, "speed at 20 Hz");
                    kit.near(128, Math.abs(shaftSpeed(helper)), 3, "shaft speed");
                    kit.near(motor.current, inverter.shown[1], 0.5, "current reading");
                    kit.near(ac ? 400 : 230, inverter.shown[4], 10, "input voltage that is shown");
                    kit.near(1, inverter.shown[5], 0, "shows no power");
                    kit.step(Kit.A, 10.2, 6.8, 4);
                })
                .thenExecuteAfter(90, () -> {
                    kit.near(256, kit.motor(MOTOR).rpm, 5, "speed at 40 Hz");
                    kit.near(230, kit.motor(MOTOR).volts, 6, "voltage at 40 Hz");
                    kit.step(Kit.A, 8, 9.8);
                })
                .thenExecuteAfter(170, () -> { kit.near(-256, kit.motor(MOTOR).rpm, 5, "reversed speed"); kit.click(Kit.A, 4.1, 6.8); })
                .thenExecuteAfter(110, () -> {
                    kit.near(0, kit.motor(MOTOR).rpm, 1, "speed after STOP");
                    helper.assertTrue(inverter.fault == InverterDevice.Fault.NONE, "fault " + inverter.fault);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void inverterStopsOnAShortCircuit(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.supply();
        kit.resistor(Rig.load(0));
        InverterDevice inverter = kit.panel(Kit.A, "inverter");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), inverter.node(InverterDevice.LINE[0]));
                    kit.wire(kit.minus(S1), inverter.node(InverterDevice.LINE[1]));
                    kit.volts(S1, 230);
                    kit.wire(inverter.node(InverterDevice.LOAD[0]), kit.node(Rig.load(0), 0));
                    kit.wire(inverter.node(InverterDevice.LOAD[1]), kit.node(Rig.load(0), 1));
                    kit.ohms(Rig.load(0), 0.05);
                })
                .thenExecuteAfter(60, () -> kit.click(Kit.A, 6.5, 6.8))
                .thenExecuteAfter(120, () -> {
                    helper.assertTrue(inverter.fault == InverterDevice.Fault.OVERCURRENT, "fault " + inverter.fault + " at " + inverter.shown[1] + " A");
                    kit.click(Kit.A, 4.1, 6.8);
                })
                .thenExecuteAfter(5, () -> helper.assertTrue(inverter.fault == InverterDevice.Fault.NONE, "STOP does not reset"))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void singlePhaseMotorRuns(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.motor(MOTOR, MotorKind.SINGLE_PHASE);
        shaft(helper);
        float[] forward = {0};
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), kit.node(MOTOR, 0));
                    kit.wire(kit.minus(S1), kit.node(MOTOR, 1));
                    kit.volts(S1, 230);
                })
                .thenExecuteAfter(50, () -> {
                    kit.near(128, kit.motor(MOTOR).rpm, 1, "speed");
                    forward[0] = shaftSpeed(helper);
                    kit.near(128, Math.abs(forward[0]), 1, "shaft speed");
                    kit.near(11.25 * 0.25, kit.motor(MOTOR).current, 0.3, "no load current");
                    BlockPos abs = helper.absolutePos(MOTOR);
                    helper.getLevel().getBlockState(abs).useItemOn(net.minecraft.world.item.ItemStack.EMPTY, helper.getLevel(), kit.player,
                            InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
                })
                .thenExecuteAfter(60, () -> { kit.near(-forward[0], shaftSpeed(helper), 1, "reversed shaft"); kit.volts(S1, 0); })
                .thenExecuteAfter(60, () -> kit.near(0, shaftSpeed(helper), 0.1, "shaft without power"))
                .thenSucceed();
    }
}