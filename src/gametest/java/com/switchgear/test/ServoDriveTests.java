package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.ServoDriveDevice;
import com.switchgear.servo.ServoBlock;
import com.switchgear.servo.ServoBlockEntity;
import com.switchgear.servo.ServoKind;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class ServoDriveTests {
    private static final BlockPos SUPPLY = new BlockPos(1, 1, 1);
    private static final BlockPos CONTROL = new BlockPos(4, 1, 1);
    private static final BlockPos DIRECTION = new BlockPos(7, 1, 1);
    private static final BlockPos PANEL = new BlockPos(2, 2, 5);
    private static final BlockPos SERVO = new BlockPos(6, 1, 6);
    private static final BlockPos SHAFT = SERVO.north();

    private static class Bank {
        final Kit kit;
        final ServoDriveDevice drive;
        double turned;

        Bank(GameTestHelper helper, ServoKind kind) {
            kit = new Kit(helper);
            for (BlockPos pos : new BlockPos[]{SUPPLY, CONTROL, DIRECTION})
                kit.battery(pos);
            drive = kit.panel(PANEL, "servo_drive");
            helper.setBlock(SERVO, Switchgear.SERVOS.get(kind).get().defaultBlockState().setValue(ServoBlock.FACING, Direction.NORTH));
            helper.setBlock(SHAFT, AllBlocks.SHAFT.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
            helper.onEachTick(() -> {
                if (helper.getTick() > 2)
                    turned += speed() * 0.3;
            });
        }

        float speed() {
            return ((KineticBlockEntity) kit.helper.getLevel().getBlockEntity(kit.helper.absolutePos(SHAFT))).getSpeed();
        }

        ServoBlockEntity servo() {
            return (ServoBlockEntity) kit.helper.getLevel().getBlockEntity(kit.helper.absolutePos(SERVO));
        }

        void wire() {
            kit.volts(SUPPLY, 230);
            kit.volts(CONTROL, 0);
            kit.volts(DIRECTION, 0);
            kit.wire(kit.plus(SUPPLY), drive.node(ServoDriveDevice.L));
            kit.wire(kit.minus(SUPPLY), drive.node(ServoDriveDevice.N));
            kit.wire(kit.plus(CONTROL), drive.node(ServoDriveDevice.IN));
            kit.wire(kit.minus(CONTROL), drive.node(ServoDriveDevice.COM));
            kit.wire(kit.plus(DIRECTION), drive.node(ServoDriveDevice.DIR));
            kit.wire(kit.minus(DIRECTION), drive.node(ServoDriveDevice.COM));
            for (int i = 0; i < 3; i++)
                kit.wire(drive.node(ServoDriveDevice.OUT[i]), kit.node(SERVO, 7 + i));
        }
    }

    @GameTest(template = "empty", timeoutTicks = 900)
    public static void voltageSetsTheAngle(GameTestHelper helper) {
        angle(helper);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 900)
    public static void voltageSetsTheAngleWithEightSamples(GameTestHelper helper) {
        angle(helper);
    }

    private static void angle(GameTestHelper helper) {
        Bank bank = new Bank(helper, ServoKind.POSITION);
        boolean[] pwm = {false};
        helper.onEachTick(() -> {
            if (pwm[0])
                bank.kit.volts(CONTROL, helper.getTick() % 4 == 0 ? 10 : 0);
        });
        double[] sign = {1};
        helper.startSequence()
                .thenExecuteAfter(8, bank::wire)
                .thenExecuteAfter(40, () -> {
                    bank.kit.near(0, bank.turned, 0.6, "angle at 0 V");
                    bank.kit.volts(CONTROL, 5);
                })
                .thenExecuteAfter(60, () -> {
                    sign[0] = Math.signum(bank.turned);
                    bank.kit.near(90, Math.abs(bank.turned), 0.6, "angle at 5 V, drive wants " + bank.drive.setpoint);
                    helper.assertTrue(bank.servo().isDone(), "the servo is not done");
                    bank.kit.volts(CONTROL, 10);
                })
                .thenExecuteAfter(60, () -> {
                    bank.kit.near(180, bank.turned * sign[0], 0.6, "angle at 10 V");
                    bank.kit.volts(CONTROL, 2.5);
                })
                .thenExecuteAfter(80, () -> {
                    bank.kit.near(45, bank.turned * sign[0], 0.6, "angle at 2.5 V");
                    bank.kit.volts(DIRECTION, 24);
                })
                .thenExecuteAfter(60, () -> {
                    bank.kit.near(-45, bank.turned * sign[0], 0.6, "angle with DIR");
                    bank.kit.volts(DIRECTION, 0);
                    // One tick of four with 10 V is the same as 2.5 V.
                    pwm[0] = true;
                })
                .thenExecuteAfter(120, () -> {
                    bank.kit.near(45, bank.turned * sign[0], 1.1, "angle with PWM, drive wants " + bank.drive.setpoint);
                    pwm[0] = false;
                    bank.kit.volts(CONTROL, 0);
                    bank.kit.volts(SUPPLY, 0);
                })
                .thenExecuteAfter(40, () -> bank.kit.near(0, bank.speed(), 0, "speed without supply"))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 500)
    public static void voltageSetsTheSpeed(GameTestHelper helper) {
        speed(helper);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 500)
    public static void voltageSetsTheSpeedWithEightSamples(GameTestHelper helper) {
        speed(helper);
    }

    private static void speed(GameTestHelper helper) {
        Bank bank = new Bank(helper, ServoKind.CONTINUOUS);
        float[] forward = {0};
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    bank.wire();
                    bank.kit.click(PANEL, 11, 6.8);
                })
                .thenExecuteAfter(30, () -> {
                    bank.kit.near(0, bank.speed(), 0, "speed at 0 V");
                    bank.kit.volts(CONTROL, 5);
                })
                .thenExecuteAfter(60, () -> {
                    forward[0] = bank.speed();
                    bank.kit.near(128, Math.abs(forward[0]), 1, "speed at 5 V");
                    bank.kit.volts(CONTROL, 10);
                })
                .thenExecuteAfter(60, () -> {
                    bank.kit.near(256, Math.abs(bank.speed()), 1, "speed at 10 V");
                    bank.kit.volts(CONTROL, -5);
                })
                .thenExecuteAfter(60, () -> {
                    bank.kit.near(-forward[0], bank.speed(), 1, "speed at -5 V");
                    bank.kit.volts(CONTROL, 0);
                })
                .thenExecuteAfter(40, () -> bank.kit.near(0, bank.speed(), 0, "speed after the stop"))
                .thenSucceed();
    }

    /** Create breaks a shaft whose speed changes in every tick, so a slowly turned knob must not do that. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void slowVoltageKeepsTheShaftOfAContinuousServo(GameTestHelper helper) {
        slowVoltage(helper, ServoKind.CONTINUOUS);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 600)
    public static void slowVoltageKeepsTheShaftWithEightSamples(GameTestHelper helper) {
        slowVoltage(helper, ServoKind.CONTINUOUS);
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void slowVoltageKeepsTheShaftOfAServo(GameTestHelper helper) {
        slowVoltage(helper, ServoKind.POSITION);
    }

    private static void slowVoltage(GameTestHelper helper, ServoKind kind) {
        Bank bank = new Bank(helper, kind);
        double[] ramp = {-1};
        helper.onEachTick(() -> {
            if (ramp[0] >= 0)
                bank.kit.volts(CONTROL, ramp[0] = Math.min(10, ramp[0] + 0.036));
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    bank.wire();
                    if (kind == ServoKind.CONTINUOUS)
                        bank.kit.click(PANEL, 11, 6.8);
                })
                .thenExecuteAfter(30, () -> ramp[0] = 0)
                .thenExecuteAfter(320, () -> {
                    if (kind == ServoKind.CONTINUOUS)
                        bank.kit.near(256, Math.abs(bank.speed()), 1, "speed after the ramp");
                    else
                        bank.kit.near(180, Math.abs(bank.turned), 1, "angle after the ramp");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void driveTripsOnAShortCircuit(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(SUPPLY);
        kit.resistor(SERVO);
        ServoDriveDevice drive = kit.panel(PANEL, "servo_drive");
        helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Switchgear.rl("servo_drive")).isPresent(), "no recipe");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(SUPPLY, 230);
                    kit.ohms(SERVO, 0.05);
                    kit.wire(kit.plus(SUPPLY), drive.node(ServoDriveDevice.L));
                    kit.wire(kit.minus(SUPPLY), drive.node(ServoDriveDevice.N));
                    kit.wire(drive.node(ServoDriveDevice.OUT[0]), kit.node(SERVO, 0));
                    kit.wire(drive.node(ServoDriveDevice.OUT[1]), kit.node(SERVO, 1));
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(drive.fault, "does not trip at " + drive.shown[3] + " A");
                    kit.ohms(SERVO, 100_000);
                    kit.click(PANEL, 8, 9);
                })
                .thenExecuteAfter(20, () -> helper.assertTrue(!drive.fault && drive.shown[4] > 0, "does not come back"))
                .thenSucceed();
    }
}
