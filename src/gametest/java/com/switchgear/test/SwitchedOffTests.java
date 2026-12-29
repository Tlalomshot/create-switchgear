package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.device.SpringBreakerDevice;
import com.switchgear.motor.MotorDevice;
import com.switchgear.motor.MotorKind;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A motor behind an open breaker must not feed itself: its voltage has to fade away. */
@GameTestHolder(TestMod.MICRO)
@PrefixGameTestTemplate(false)
public class SwitchedOffTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos MOTOR = new BlockPos(6, 1, 5);
    private static final BlockPos SWITCH = new BlockPos(3, 2, 4);
    private static final BlockPos SUPPLY = new BlockPos(1, 1, 6);

    private static final BlockPos NEIGHBOR = new BlockPos(6, 1, 2);

    /** @param joined whether the rings are joined, @param excitation [V], @param neighbor whether another motor is on the same line */
    private static void switchOff(GameTestHelper helper, MotorKind kind, boolean joined, double excitation, boolean neighbor) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.motor(MOTOR, kind);
        kit.battery(SUPPLY);
        SpringBreakerDevice breaker = kit.panel(SWITCH, "spring_breaker");
        if (neighbor)
            kit.motor(NEIGHBOR, MotorKind.SLIP_RING_20);
        double[] peak = {0};
        boolean[] off = {false};
        helper.onEachTick(() -> {
            if (off[0])
                peak[0] = Math.max(peak[0], kit.motor(MOTOR).volts);
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(SUPPLY, 0);
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(SOURCE, i), breaker.node(2 - i));
                        kit.wire(breaker.node(5 - i), kit.node(MOTOR, i));
                        if (neighbor)
                            kit.wire(kit.node(MOTOR, i), kit.node(NEIGHBOR, i));
                    }
                    if (joined)
                        for (int i = 0; i < 2; i++)
                            kit.wire(kit.node(MOTOR, 4 + i), kit.node(MOTOR, 5 + i));
                    if (kind.isSynchronous()) {
                        kit.wire(kit.plus(SUPPLY), kit.node(MOTOR, 4));
                        kit.wire(kit.minus(SUPPLY), kit.node(MOTOR, 5));
                    }
                    breaker.closed = true;
                    breaker.trip = SpringBreakerDevice.Trip.NONE;
                })
                .thenExecuteAfter(250, () -> kit.volts(SUPPLY, excitation))
                .thenExecuteAfter(80, () -> {
                    kit.near(231, kit.motor(MOTOR).volts, 15, kind + " volts before");
                    helper.assertTrue(kind.isSynchronous() ? kit.motor(MOTOR).inStep() == excitation > 0 : true, "not in step");
                    breaker.closed = false;
                })
                .thenExecuteAfter(12, () -> off[0] = true)
                .thenExecuteAfter(120, () -> {
                    MotorDevice motor = kit.motor(MOTOR);
                    LogUtils.getLogger().info("[off] {} joined {} excitation {}: highest {} V, now {} V, {} A, {} rpm", kind, joined, excitation, peak[0], motor.volts, motor.current, motor.rpm);
                    helper.assertTrue(peak[0] < 240, kind + " feeds itself: " + peak[0] + " V");
                    helper.assertTrue(motor.volts < 10 && motor.current < 0.05 * kind.amps, kind + " still has " + motor.volts + " V and " + motor.current + " A");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void slipRingMotorWithOpenRings(GameTestHelper helper) {
        switchOff(helper, MotorKind.SLIP_RING_50, false, 0, false);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void slipRingMotorWithJoinedRings(GameTestHelper helper) {
        switchOff(helper, MotorKind.SLIP_RING_20, true, 0, false);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void synchronousMotorWithoutExcitation(GameTestHelper helper) {
        switchOff(helper, MotorKind.SYNCHRONOUS_20, false, 0, false);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void synchronousMotorWithALotOfExcitation(GameTestHelper helper) {
        switchOff(helper, MotorKind.SYNCHRONOUS_50, false, 48, false);
    }

    /** One of them gives the reactive power that the other one needs. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void twoMotorsOnOneLine(GameTestHelper helper) {
        switchOff(helper, MotorKind.SYNCHRONOUS_20, false, 48, true);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void twoSlipRingMotors(GameTestHelper helper) {
        switchOff(helper, MotorKind.SLIP_RING_110, false, 0, true);
    }

    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 700)
    public static void motorWithACage(GameTestHelper helper) {
        switchOff(helper, MotorKind.KW_10, false, 0, false);
    }
}
