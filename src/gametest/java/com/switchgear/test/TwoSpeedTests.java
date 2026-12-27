package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.cable.PanoWires;
import com.switchgear.contactor.ContactorAttachment;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.device.SpringBreakerDevice;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorDevice;
import com.switchgear.motor.MotorKind;
import com.switchgear.source.ThreePhaseSourceDevice;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Motors with two speeds, and the big ones. The breakers with a spring stand in for contactors. */
@GameTestHolder(TestMod.MICRO)
@PrefixGameTestTemplate(false)
public class TwoSpeedTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos MOTOR = new BlockPos(6, 1, 6);
    private static final int[] IN = {2, 1, 0};
    private static final int[] OUT = {5, 4, 3};

    private static void set(SpringBreakerDevice breaker, boolean closed) {
        breaker.closed = closed;
        breaker.trip = SpringBreakerDevice.Trip.NONE;
    }

    private static double stress(GameTestHelper helper) {
        MotorBlockEntity be = (MotorBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(MOTOR));
        return be.calculateAddedStressCapacity() * Math.abs(be.getGeneratedSpeed());
    }

    /** Slow, fast, slow again, then all the ways to get it wrong. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 1500)
    public static void contactorsChooseTheSpeed(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        MotorKind kind = MotorKind.DAHLANDER_10;
        kit.motor(MOTOR, kind);
        // K1 feeds 1U 1V 1W, K2 feeds 2U 2V 2W, K3 joins 1U 1V 1W.
        SpringBreakerDevice k1 = kit.panel(new BlockPos(2, 2, 4), "spring_breaker"), k2 = kit.panel(new BlockPos(4, 2, 4), "spring_breaker"), k3 = kit.panel(new BlockPos(6, 2, 4), "spring_breaker");
        MotorDevice[] motor = {null};
        double[] start = {0};
        helper.onEachTick(() -> { if (motor[0] != null) start[0] = Math.max(start[0], motor[0].current); });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    motor[0] = kit.motor(MOTOR);
                    for (SpringBreakerDevice k : new SpringBreakerDevice[]{k1, k2, k3})
                        k.settings[SpringBreakerDevice.CURRENT] = 0;
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(SOURCE, i), k1.node(IN[i]));
                        kit.wire(kit.node(SOURCE, i), k2.node(IN[i]));
                        kit.wire(k1.node(OUT[i]), kit.node(MOTOR, i));
                        kit.wire(k2.node(OUT[i]), kit.node(MOTOR, 4 + i));
                        kit.wire(k3.node(IN[i]), kit.node(MOTOR, i));
                    }
                    kit.wire(k3.node(OUT[0]), k3.node(OUT[1]));
                    kit.wire(k3.node(OUT[1]), k3.node(OUT[2]));
                    set(k1, true);
                })
                .thenExecuteAfter(120, () -> {
                    LogUtils.getLogger().info("[2speed] slow: {} rpm, {} V, {} A, start {} A", motor[0].rpm, motor[0].volts, motor[0].current, start[0]);
                    kit.near(128, motor[0].rpm, 2, "slow speed");
                    kit.near(400, motor[0].volts, 10, "voltage of a side");
                    kit.near(kind.amps / 2 * 0.25, motor[0].current, kind.amps * 0.03, "slow current without load");
                    helper.assertTrue(start[0] > 2 * kind.amps && start[0] < 4 * kind.amps, "starting current " + start[0]);
                    kit.near(kind.watts * 5, stress(helper), kind.watts * 0.2, "slow stress");
                    set(k1, false);
                })
                .thenExecuteAfter(6, () -> { set(k3, true); set(k2, true); start[0] = 0; })
                .thenExecuteAfter(120, () -> {
                    LogUtils.getLogger().info("[2speed] fast: {} rpm, {} V, {} A, start {} A", motor[0].rpm, motor[0].volts, motor[0].current, start[0]);
                    helper.assertTrue(start[0] > 1.5 * kind.amps && start[0] < 8 * kind.amps, "current of the change " + start[0]);
                    kit.near(256, motor[0].rpm, 3, "fast speed");
                    kit.near(230, motor[0].volts, 8, "voltage of a half");
                    kit.near(kind.amps * 0.25, motor[0].current, kind.amps * 0.04, "fast current without load");
                    kit.near(kind.watts * 10, stress(helper), kind.watts * 0.3, "fast stress");
                    helper.assertTrue(k2.trip == SpringBreakerDevice.Trip.NONE && !motor[0].overvoltage && motor[0].heat() < 0.6, "heat " + motor[0].heat());
                    set(k2, false);
                    set(k3, false);
                })
                .thenExecuteAfter(6, () -> set(k1, true))
                .thenExecuteAfter(100, () -> { kit.near(128, motor[0].rpm, 2, "slow again"); set(k1, false); })
                // Without K3 the corners hang in the air.
                .thenExecuteAfter(60, () -> { kit.near(0, motor[0].rpm, 1, "stopped"); set(k2, true); })
                .thenExecuteAfter(40, () -> {
                    kit.near(0, motor[0].rpm, 1, "without the star");
                    helper.assertTrue(motor[0].mixedSpeeds, "does not say what is wrong");
                    set(k2, false);
                    motor[0].repair();
                })
                .thenExecuteAfter(40, () -> { set(k1, true); set(k2, true); })
                .thenExecuteAfter(30, () -> {
                    kit.near(0, motor[0].rpm, 1, "both speeds at once");
                    helper.assertTrue(motor[0].heat() > 0.2, "both speeds at once do not heat it: " + motor[0].heat());
                    set(k2, false);
                    set(k1, false);
                    motor[0].repair();
                })
                // K1 and K3 together are a short circuit.
                .thenExecuteAfter(20, () -> { k1.settings[SpringBreakerDevice.DELAY] = 0; set(k3, true); set(k1, true); })
                .thenExecuteAfter(15, () -> helper.assertTrue(k1.trip == SpringBreakerDevice.Trip.SHORT, "K1 with K3 is no short circuit: " + k1.trip))
                .thenSucceed();
    }

    /** All sizes turn the same way at both speeds, and the other way with two phases swapped. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 500)
    public static void directionIsTheSameAtBothSpeeds(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        MotorKind[] kinds = {MotorKind.DAHLANDER_5, MotorKind.DAHLANDER_20, MotorKind.DAHLANDER_5, MotorKind.DAHLANDER_20};
        BlockPos[] motors = {new BlockPos(1, 1, 4), new BlockPos(3, 1, 4), new BlockPos(5, 1, 4), new BlockPos(7, 1, 4)};
        for (int m = 0; m < 4; m++)
            kit.motor(motors[m], kinds[m]);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (int m = 0; m < 4; m++) {
                        boolean fast = m % 2 == 1, swapped = m >= 2;
                        for (int i = 0; i < 3; i++)
                            kit.wire(kit.node(SOURCE, swapped ? 2 - i : i), kit.node(motors[m], fast ? 4 + i : i));
                        if (fast) {
                            kit.wire(kit.node(motors[m], 0), kit.node(motors[m], 1));
                            kit.wire(kit.node(motors[m], 1), kit.node(motors[m], 2));
                        }
                    }
                })
                .thenExecuteAfter(150, () -> {
                    double[] wanted = {128, 256, -128, -256};
                    for (int m = 0; m < 4; m++)
                        kit.near(wanted[m], kit.motor(motors[m]).rpm, 3, "motor " + m);
                })
                .thenSucceed();
    }

    /** Every big size with a motor for it: started, held for a while and stopped with 230 V at the coil. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void contactor185(GameTestHelper helper) {
        bigContactor(helper, ContactorSize.A185, MotorKind.BIG_110, 400);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void contactor300(GameTestHelper helper) {
        bigContactor(helper, ContactorSize.A300, MotorKind.BIG_160, 400);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void contactor500(GameTestHelper helper) {
        bigContactor(helper, ContactorSize.A500, MotorKind.HV_315, 690);
    }

    private static void bigContactor(GameTestHelper helper, ContactorSize size, MotorKind kind, int volts) {
        Kit kit = new Kit(helper);
        BlockPos panel = new BlockPos(4, 2, 4), control = new BlockPos(1, 1, 3);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.battery(control);
        kit.motor(MOTOR, kind);
        kit.placePanel(panel);
        kit.use(panel, Switchgear.CONTACTORS.get(size).toStack());
        ContactorAttachment contactor = (ContactorAttachment) kit.attachment(panel);
        helper.assertTrue(contactor.combTerminal(0) < 0, "takes the comb");
        var wires = InfrastructureSavedData.load(helper.getLevel());
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.device(SOURCE, ThreePhaseSourceDevice.class).voltage = volts;
                    kit.volts(control, 0);
                    kit.wire(kit.plus(control), contactor.node(ContactorAttachment.A1));
                    kit.wire(kit.minus(control), contactor.node(ContactorAttachment.A2));
                    for (int i = 0; i < 3; i++) {
                        wires.connect(kit.node(SOURCE, i), contactor.node(ContactorAttachment.LINE[i]), PanoWires.COPPER_BUS.get());
                        wires.connect(contactor.node(ContactorAttachment.LOAD[i]), kit.node(MOTOR, i), PanoWires.COPPER_BUS.get());
                    }
                })
                .thenExecuteAfter(20, () -> { helper.assertFalse(contactor.closed, "closed without the coil"); kit.near(0, kit.motor(MOTOR).rpm, 1, "without the coil"); kit.volts(control, 230); })
                .thenExecuteAfter(200, () -> {
                    LogUtils.getLogger().info("[contactor] {} with {}: {} rpm, {} A, {} degrees", size, kind, kit.motor(MOTOR).rpm, contactor.shownCurrents[0], com.switchgear.device.Cabinets.of(helper.getLevel()).temperature(helper.absolutePos(panel)));
                    helper.assertTrue(contactor.closed && !contactor.welded, "welded by the start: " + contactor.welded);
                    kit.near(256, kit.motor(MOTOR).rpm, 3, "speed");
                    kit.near(kind.lineAmps() * 0.25, contactor.shownCurrents[0], kind.lineAmps() * 0.05, "current");
                    kit.volts(control, 0);
                })
                .thenExecuteAfter(100, () -> {
                    helper.assertTrue(!contactor.closed && contactor.wear < 0.01, "does not open, wear " + contactor.wear);
                    kit.near(0, kit.motor(MOTOR).rpm, 1, "motor without power");
                })
                .thenSucceed();
    }

    /** 160 kW straight from the main breaker, over the thick bus. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 500)
    public static void biggestMotorStarts(GameTestHelper helper) {
        bigMotor(helper, MotorKind.BIG_160, 400);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 500)
    public static void longestMotorStarts(GameTestHelper helper) {
        bigMotor(helper, MotorKind.HV_315, 690);
    }

    private static void bigMotor(GameTestHelper helper, MotorKind kind, int volts) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.motor(MOTOR, kind);
        SpringBreakerDevice breaker = kit.panel(new BlockPos(4, 2, 4), "spring_breaker");
        MotorDevice[] motor = {null};
        double[] start = {0};
        helper.onEachTick(() -> { if (motor[0] != null) start[0] = Math.max(start[0], motor[0].current); });
        var wires = InfrastructureSavedData.load(helper.getLevel());
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    motor[0] = kit.motor(MOTOR);
                    kit.device(SOURCE, ThreePhaseSourceDevice.class).voltage = volts;
                    breaker.settings[SpringBreakerDevice.CURRENT] = 3;
                    for (int i = 0; i < 3; i++) {
                        wires.connect(kit.node(SOURCE, i), breaker.node(IN[i]), PanoWires.COPPER_BUS.get());
                        wires.connect(breaker.node(OUT[i]), kit.node(MOTOR, i), PanoWires.COPPER_BUS.get());
                    }
                    set(breaker, true);
                })
                .thenExecuteAfter(200, () -> {
                    LogUtils.getLogger().info("[big] {} rpm, {} V, {} A, start {} A, heat {}", motor[0].rpm, motor[0].volts, motor[0].current, start[0], motor[0].heat());
                    helper.assertTrue(breaker.closed, "breaker tripped: " + breaker.trip);
                    kit.near(256, motor[0].rpm, 3, "speed");
                    helper.assertTrue(start[0] > 1000, "starting current " + start[0]);
                    kit.near(kind.lineAmps() * 0.25, motor[0].current, kind.lineAmps() * 0.04, "current without load");
                    kit.near(kind.watts * 10, stress(helper), kind.watts * 0.25, "stress");
                    helper.assertFalse(motor[0].overvoltage, "too much voltage");
                    helper.assertTrue(motor[0].heat() < 0.6, "heat " + motor[0].heat());
                    for (int i = 0; i < 3; i++)
                        helper.assertFalse(wires.getConnections(kit.node(MOTOR, i)).isEmpty(), "the bus melted");
                })
                .thenSucceed();
    }
}
