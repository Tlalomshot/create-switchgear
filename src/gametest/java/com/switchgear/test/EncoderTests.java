package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.device.SpeedRelayDevice;
import com.switchgear.motor.Encoder;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.AllItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.MICRO)
@PrefixGameTestTemplate(false)
public class EncoderTests {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos MOTOR = new BlockPos(6, 1, 5);
    private static final BlockPos PANEL = new BlockPos(3, 2, 4);
    private static final BlockPos BATTERY = new BlockPos(1, 1, 6);

    private static boolean wired(GameTestHelper helper, int id) {
        return InfrastructureSavedData.load(helper.getLevel()).hasNode(new InWorldNode(id, helper.absolutePos(MOTOR)));
    }

    /** Reaches the chosen speed, falls below it, and loses a wire. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 900)
    public static void relaySwitchesAtTheSpeed(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        kit.motor(MOTOR, MotorKind.KW_50);
        kit.battery(BATTERY);
        SpeedRelayDevice relay = kit.panel(PANEL, "speed_relay");
        double[] switched = {0};
        helper.onEachTick(() -> {
            if (relay.output && switched[0] == 0)
                switched[0] = kit.motor(MOTOR).rpm;
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(BATTERY, 24);
                    kit.use(MOTOR, Switchgear.ENCODER.toStack());
                    helper.assertTrue(helper.getBlockState(MOTOR).getValue(MotorBlock.ENCODER), "the encoder is not on the motor");
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(wired(helper, Encoder.S1) && wired(helper, Encoder.S2), "the encoder has no terminals");
                    kit.wire(kit.plus(BATTERY), relay.node(SpeedRelayDevice.A1));
                    kit.wire(kit.minus(BATTERY), relay.node(SpeedRelayDevice.A2));
                    kit.wire(kit.node(MOTOR, Encoder.S1), relay.node(SpeedRelayDevice.S1));
                    kit.wire(kit.node(MOTOR, Encoder.S2), relay.node(SpeedRelayDevice.S2));
                    relay.settings[0] = 11;
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(relay.powered && !relay.output && relay.rpm < 1, "a standing motor turns with " + relay.rpm);
                    // Backwards, which makes no difference
                    for (int i = 0; i < 3; i++)
                        kit.wire(kit.node(SOURCE, i), kit.node(MOTOR, 2 - i));
                })
                .thenExecuteAfter(120, () -> {
                    LogUtils.getLogger().info("[encoder] {} RPM, relay reads {}, switched at {}", kit.motor(MOTOR).rpm, relay.rpm, switched[0]);
                    kit.near(Math.abs(kit.motor(MOTOR).rpm), relay.rpm, 1.5, "speed that the relay reads");
                    helper.assertTrue(relay.output && Math.abs(switched[0]) > 155 && Math.abs(switched[0]) < 190, "switched at " + switched[0]);
                    relay.settings[0] = SpeedRelayDevice.SPEEDS.length - 1;
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(relay.output, "lets go although the motor is fast enough");
                    helper.setBlock(SOURCE, net.minecraft.world.level.block.Blocks.AIR);
                })
                .thenExecuteAfter(100, () -> {
                    helper.assertTrue(!relay.output && relay.powered && relay.rpm < 1, "stays closed at " + relay.rpm);
                })
                .thenSucceed();
    }

    /** Comes off with a wrench together with its wires, and drops with the motor. Works on the longest motors too. */
    @GameTest(template = "empty", batch = "microticks", timeoutTicks = 300)
    public static void encoderComesOffAgain(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos motor = new BlockPos(6, 1, 3);
        kit.motor(motor, MotorKind.HV_132);
        kit.motor(MOTOR.west(3), MotorKind.KW_5);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    // From the last block
                    kit.use(motor.south(2), Switchgear.ENCODER.toStack());
                    helper.assertTrue(helper.getBlockState(motor).getValue(MotorBlock.ENCODER), "cannot be put on from behind");
                    kit.use(MOTOR.west(3), Switchgear.ENCODER.toStack());
                })
                .thenExecuteAfter(5, () -> {
                    BlockPos pos = helper.absolutePos(MOTOR.west(3));
                    kit.wire(kit.node(MOTOR.west(3), Encoder.S1), kit.node(motor, Encoder.S1));
                    var level = helper.getLevel();
                    int encoders = Block.getDrops(level.getBlockState(pos), level, pos, level.getBlockEntity(pos)).stream().filter(s -> s.is(Switchgear.ENCODER.get())).mapToInt(ItemStack::getCount).sum();
                    helper.assertTrue(encoders == 1, "drops " + encoders + " encoders");
                    ItemStack wrench = AllItems.WRENCH.asStack();
                    var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
                    player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
                    ((MotorBlock) level.getBlockState(pos).getBlock()).onWrenched(level.getBlockState(pos), new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
                    helper.assertFalse(level.getBlockState(pos).getValue(MotorBlock.ENCODER), "the wrench does not take it off");
                    helper.assertTrue(player.getInventory().countItem(Switchgear.ENCODER.get()) == 1, "the encoder is lost");
                    helper.assertFalse(InfrastructureSavedData.load(level).hasNode(new InWorldNode(Encoder.S1, pos)), "its terminals are still there");
                    helper.assertTrue(level.getBlockEntity(pos) instanceof MotorBlockEntity, "the motor is gone");
                    helper.assertTrue(Kit.craftable(helper, "encoder") && Kit.craftable(helper, "speed_relay"), "no recipe");
                })
                .thenSucceed();
    }
}
