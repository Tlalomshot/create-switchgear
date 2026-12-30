package com.switchgear.test;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllItems;
import com.switchgear.Switchgear;
import com.switchgear.device.ThermistorRelayDevice;
import com.switchgear.motor.MotorAddon;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorDevice;
import com.switchgear.motor.MotorKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The fan behind a motor, the sensor in its winding, and the relay for that. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class CoolingTests {
    private static final BlockPos MAINS = new BlockPos(1, 1, 1), BATTERY = new BlockPos(3, 1, 1), MOTOR = new BlockPos(6, 1, 5), OTHER = new BlockPos(3, 1, 5), PANEL = new BlockPos(1, 2, 5);

    private static boolean closed(ThermistorRelayDevice relay, int contact) {
        CompoundTag tag = new CompoundTag();
        relay.contacts[contact].write(tag, "C");
        return tag.getCompound("C").getBoolean("IsClosed");
    }

    private static void heat(MotorDevice motor, double share) {
        CompoundTag tag = new CompoundTag();
        motor.write(tag);
        tag.putDouble("Heat", 3 * share);
        motor.read(tag);
    }

    @GameTest(template = "empty", timeoutTicks = 900)
    public static void relayWatchesTheWinding(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        kit.motor(MOTOR, MotorKind.KW_15);
        ThermistorRelayDevice relay = kit.panel(PANEL, "thermistor_relay");
        int t1 = MotorAddon.SENSOR.node;
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(BATTERY, 24);
                    kit.use(MOTOR, Switchgear.MOTOR_SENSOR.toStack());
                    kit.wire(kit.plus(BATTERY), relay.node(ThermistorRelayDevice.A1));
                    kit.wire(kit.minus(BATTERY), relay.node(ThermistorRelayDevice.A2));
                })
                .thenExecuteAfter(25, () -> {
                    helper.assertTrue(relay.powered && !relay.output() && relay.state() == ThermistorRelayDevice.State.BROKEN, "without a sensor it is " + relay.state());
                    kit.wire(kit.node(MOTOR, t1), relay.node(ThermistorRelayDevice.T1));
                    kit.wire(kit.node(MOTOR, t1 + 1), relay.node(ThermistorRelayDevice.T2));
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(relay.output(), "a cold motor is " + relay.state() + " at " + relay.heat);
                    kit.near(0, relay.heat, 1.5, "heat of a cold motor");
                    heat(kit.motor(MOTOR), 0.5);
                })
                .thenExecuteAfter(5, () -> {
                    kit.near(50, relay.heat, 2, "heat that the relay reads");
                    helper.assertTrue(relay.output() && closed(relay, 0) && !closed(relay, 2), "wrong contacts at 50 %");
                    heat(kit.motor(MOTOR), 0.85);
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(relay.hot && !relay.output() && !closed(relay, 0) && closed(relay, 2), "still on at " + relay.heat);
                    heat(kit.motor(MOTOR), 0.75);
                })
                .thenExecuteAfter(5, () -> {
                    kit.click(PANEL, 5.5, 7);
                    helper.assertTrue(relay.hot, "can be reset at " + relay.heat);
                    heat(kit.motor(MOTOR), 0.4);
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(relay.hot, "resets itself");
                    kit.click(PANEL, 5.5, 7);
                    helper.assertTrue(relay.output(), "the button does not reset it at " + relay.heat);
                    var wires = InfrastructureSavedData.load(helper.getLevel());
                    var node = kit.node(MOTOR, t1);
                    java.util.List.copyOf(wires.getConnections(node)).forEach(wires::removeConnection);
                })
                .thenExecuteAfter(12, () -> {
                    helper.assertTrue(!relay.output() && relay.state() == ThermistorRelayDevice.State.BROKEN, "a broken wire is " + relay.state());
                    kit.wire(kit.node(MOTOR, t1), relay.node(ThermistorRelayDevice.T1));
                })
                .thenExecuteAfter(12, () -> {
                    helper.assertTrue(relay.output(), "does not come back with the wire: " + relay.state());
                    kit.volts(BATTERY, 0);
                })
                .thenExecuteAfter(20, () -> helper.assertTrue(!relay.output() && closed(relay, 2), "on without a voltage"))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 900)
    public static void fanCoolsTheMotor(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(MAINS);
        kit.motor(MOTOR, MotorKind.KW_15);
        kit.motor(OTHER, MotorKind.KW_15);
        int l = MotorAddon.FAN.node;
        double[] before = {0};
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.ac(MAINS, 230, 0);
                    kit.use(MOTOR, Switchgear.MOTOR_FAN.toStack());
                    kit.wire(kit.plus(MAINS), kit.node(MOTOR, l));
                    kit.wire(kit.minus(MAINS), kit.node(MOTOR, l + 1));
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(kit.motor(MOTOR).fanSpeed() > 0.9 && kit.motor(OTHER).fanSpeed() == 0, "the fan turns with " + kit.motor(MOTOR).fanSpeed());
                    heat(kit.motor(MOTOR), 0.8);
                    heat(kit.motor(OTHER), 0.8);
                })
                .thenExecuteAfter(200, () -> {
                    double with = 0.8 - kit.motor(MOTOR).heat(), without = 0.8 - kit.motor(OTHER).heat();
                    LogUtils.getLogger().info("[fan] lost {} with a fan, {} without", with, without);
                    kit.near(1.7, with / without, 0.15, "cooling with a fan against none");
                    kit.ac(MAINS, 400, 0);
                })
                .thenExecuteAfter(60, () -> helper.assertTrue(kit.motor(MOTOR).fanSpeed() == 0, "turns at 400 V"))
                .thenSucceed();
    }

    /** On the longest motor, from behind, together with an encoder. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void addonsComeOffAgain(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos motor = new BlockPos(6, 1, 3), pos = helper.absolutePos(motor);
        kit.motor(motor, MotorKind.HV_132);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (ItemStack stack : new ItemStack[]{Switchgear.MOTOR_FAN.toStack(), Switchgear.MOTOR_SENSOR.toStack(), Switchgear.ENCODER.toStack()})
                        kit.use(motor.south(2), stack);
                })
                .thenExecuteAfter(5, () -> {
                    var level = helper.getLevel();
                    var wires = InfrastructureSavedData.load(level);
                    for (int id = 8; id <= 13; id++)
                        helper.assertTrue(wires.hasNode(new InWorldNode(id, pos)), "no terminal " + id);
                    var drops = Block.getDrops(level.getBlockState(pos), level, pos, level.getBlockEntity(pos));
                    for (var item : new net.minecraft.world.level.ItemLike[]{Switchgear.MOTOR_FAN, Switchgear.MOTOR_SENSOR, Switchgear.ENCODER})
                        helper.assertTrue(drops.stream().filter(s -> s.is(item.asItem())).count() == 1, "does not drop its " + item.asItem());
                    var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
                    player.setItemInHand(InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack());
                    for (int i = 0; i < 3; i++)
                        ((MotorBlock) level.getBlockState(pos).getBlock()).onWrenched(level.getBlockState(pos), new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
                    for (var item : new net.minecraft.world.level.ItemLike[]{Switchgear.MOTOR_FAN, Switchgear.MOTOR_SENSOR, Switchgear.ENCODER})
                        helper.assertTrue(player.getInventory().countItem(item.asItem()) == 1, "lost: " + item.asItem());
                    for (int id = 8; id <= 13; id++)
                        helper.assertFalse(wires.hasNode(new InWorldNode(id, pos)), "terminal " + id + " is still there");
                    for (String id : new String[]{"motor_fan", "motor_sensor", "thermistor_relay"})
                        helper.assertTrue(Kit.craftable(helper, id), "no recipe for " + id);
                })
                .thenSucceed();
    }
}