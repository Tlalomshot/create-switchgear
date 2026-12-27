package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.servo.ServoBlock;
import com.switchgear.servo.ServoBlockEntity;
import com.switchgear.servo.ServoKind;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBehaviour.ValueSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class ServoTests {
    private static final BlockPos SUPPLY = new BlockPos(1, 1, 1);
    private static final BlockPos SIGNAL = new BlockPos(7, 1, 1);
    private static final BlockPos SERVO = new BlockPos(4, 1, 6);
    private static final BlockPos SHAFT = SERVO.north();

    private static ServoBlockEntity servo(GameTestHelper helper) {
        return (ServoBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(SERVO));
    }

    private static float speed(GameTestHelper helper) {
        return ((KineticBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(SHAFT))).getSpeed();
    }

    private static Kit build(GameTestHelper helper, ServoKind kind) {
        Kit kit = new Kit(helper);
        kit.battery(SUPPLY);
        kit.battery(SIGNAL);
        helper.setBlock(SERVO, Switchgear.SERVOS.get(kind).get().defaultBlockState().setValue(ServoBlock.FACING, Direction.NORTH));
        helper.setBlock(SHAFT, AllBlocks.SHAFT.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
        helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Switchgear.rl(kind.id)).isPresent(), "no recipe");
        return kit;
    }

    private static void wire(Kit kit) {
        kit.volts(SUPPLY, 230);
        kit.volts(SIGNAL, 0);
        kit.wire(kit.plus(SUPPLY), kit.node(SERVO, 0));
        kit.wire(kit.minus(SUPPLY), kit.node(SERVO, 1));
        kit.wire(kit.plus(SIGNAL), kit.node(SERVO, 3));
        kit.wire(kit.minus(SIGNAL), kit.node(SERVO, 4));
    }

    /** Adds up what the shaft really turned. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void servoStopsAtTheAngle(GameTestHelper helper) {
        Kit kit = build(helper, ServoKind.POSITION);
        double[] turned = {0};
        double[] fastest = {0};
        helper.onEachTick(() -> { if (helper.getTick() > 2) { turned[0] += speed(helper) * 0.3; fastest[0] = Math.max(fastest[0], Math.abs(speed(helper))); } });
        double[] first = {0};
        helper.startSequence()
                .thenExecuteAfter(8, () -> wire(kit))
                .thenExecuteAfter(20, () -> {
                    kit.near(0, turned[0], 0.001, "turned without a reason");
                    helper.assertTrue(servo(helper).isDone(), "does not report that it is at 0 degrees");
                    kit.volts(SIGNAL, 24);
                })
                .thenExecuteAfter(4, () -> helper.assertTrue(speed(helper) != 0 && !servo(helper).isDone(), "does not start"))
                .thenExecuteAfter(40, () -> {
                    first[0] = turned[0];
                    kit.near(90, Math.abs(turned[0]), 0.01, "angle with a signal");
                    kit.near(0, speed(helper), 0, "still turning");
                    helper.assertTrue(servo(helper).isDone() && fastest[0] <= 32.001, "done " + servo(helper).isDone() + ", " + fastest[0] + " RPM");
                    kit.volts(SIGNAL, 0);
                })
                .thenExecuteAfter(40, () -> {
                    kit.near(0, turned[0], 0.01, "angle after the way back");
                    // 47 degrees the other way, which takes no whole number of ticks at full speed.
                    servo(helper).value(1).setValueSettings(kit.player, new ValueSettings(1, 47), false);
                    kit.volts(SIGNAL, 24);
                })
                .thenExecuteAfter(40, () -> {
                    kit.near(-47 * Math.signum(first[0]), turned[0], 0.01, "angle to the other side");
                    // Without voltage it stays where it is, and goes on afterwards.
                    kit.volts(SIGNAL, 0);
                })
                .thenExecuteAfter(12, () -> kit.volts(SUPPLY, 0))
                .thenExecuteAfter(25, () -> { kit.near(0, speed(helper), 0, "turns without voltage"); kit.volts(SUPPLY, 230); })
                .thenExecuteAfter(50, () -> kit.near(0, turned[0], 0.01, "angle after a power failure"))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void continuousServoKeepsTurning(GameTestHelper helper) {
        Kit kit = build(helper, ServoKind.CONTINUOUS);
        float[] forward = {0};
        helper.startSequence()
                .thenExecuteAfter(8, () -> wire(kit))
                .thenExecuteAfter(20, () -> { kit.near(0, speed(helper), 0, "speed without a signal"); kit.volts(SIGNAL, 24); })
                .thenExecuteAfter(60, () -> {
                    forward[0] = speed(helper);
                    kit.near(32, Math.abs(forward[0]), 0, "speed with a signal");
                    helper.assertTrue(servo(helper).isDone(), "does not report its speed");
                    // 256 RPM the other way.
                    servo(helper).value(1).setValueSettings(kit.player, new ValueSettings(1, 128), false);
                })
                .thenExecuteAfter(10, () -> { kit.near(-256 * Math.signum(forward[0]), speed(helper), 0, "other direction"); kit.volts(SUPPLY, 120); })
                .thenExecuteAfter(25, () -> kit.near(0, speed(helper), 0, "speed with too little voltage"))
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void servoKeepsItsValues(GameTestHelper helper) {
        Kit kit = build(helper, ServoKind.POSITION);
        servo(helper).value(0).setValueSettings(kit.player, new ValueSettings(1, 30), false);
        servo(helper).value(1).setValueSettings(kit.player, new ValueSettings(0, 135), false);
        var registries = helper.getLevel().registryAccess();
        var saved = servo(helper).saveWithoutMetadata(registries);
        servo(helper).value(0).setValueSettings(kit.player, new ValueSettings(0, 1), false);
        servo(helper).value(1).setValueSettings(kit.player, new ValueSettings(0, 2), false);
        servo(helper).loadWithComponents(saved, registries);
        helper.assertTrue(servo(helper).value(0).getValue() == -30 && servo(helper).value(1).getValue() == 135,
                "loaded " + servo(helper).value(0).getValue() + " and " + servo(helper).value(1).getValue());
        helper.succeed();
    }
}