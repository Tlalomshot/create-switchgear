package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.switchgear.Switchgear;
import com.switchgear.device.ThermistorRelayDevice;
import com.switchgear.motor.MotorAddon;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorDevice;
import com.switchgear.motor.MotorKind;
import com.switchgear.motor.MotorStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** The cooling fan on motors of every look and of several sizes, and the thermistor relay. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class CoolingShots {
    private static final MotorKind[] KINDS = {MotorKind.KW_15, MotorKind.KW_15, MotorKind.KW_50, MotorKind.HV_55, MotorKind.SYNCHRONOUS_20, MotorKind.SINGLE_1_5, MotorKind.SLIP_RING_50};
    private static final BlockPos PANEL = new BlockPos(4, -59, 0), BATTERY = new BlockPos(6, -60, 0), MAINS = new BlockPos(6, -60, 2);
    private static int ticks = -1;

    private static BlockPos pos(int i) {
        return new BlockPos(-2 * i, -60, 0);
    }

    private static void use(ServerLevel level, BlockPos pos, ItemStack stack) {
        level.getBlockState(pos).useItemOn(stack, level, level.players().getFirst(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.WEST, pos, false));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"cooling".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(level -> {
                level.setDayTime(6000);
                for (int x = -15; x <= 8; x++)
                    for (int z = -4; z <= 6; z++)
                        level.setBlockAndUpdate(new BlockPos(x, -61, z), Blocks.SMOOTH_STONE.defaultBlockState());
                for (int i = 0; i < KINDS.length; i++)
                    level.setBlockAndUpdate(pos(i), Switchgear.MOTORS.get(KINDS[i]).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH).setValue(MotorStyle.PROPERTY, MotorStyle.values()[i % 5]));
                level.setBlockAndUpdate(PANEL, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                Shots.insert(level, level.players().getFirst(), PANEL, Switchgear.DEVICES.get("thermistor_relay").toStack(), 8);
                for (BlockPos pos : new BlockPos[]{BATTERY, MAINS})
                    level.setBlockAndUpdate(pos, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
                var inventory = level.players().getFirst().getInventory();
                inventory.setItem(6, Switchgear.MOTOR_FAN.toStack());
                inventory.setItem(7, Switchgear.MOTOR_SENSOR.toStack());
                inventory.setItem(8, Switchgear.DEVICES.get("thermistor_relay").toStack());
            });
            case 30 -> Shots.server(level -> {
                for (int i = 0; i < KINDS.length; i++) {
                    use(level, pos(i), Switchgear.MOTOR_FAN.toStack());
                    use(level, pos(i), Switchgear.MOTOR_SENSOR.toStack());
                }
                use(level, pos(1), Switchgear.ENCODER.toStack());
            });
            case 45 -> Shots.server(level -> {
                for (BlockPos pos : new BlockPos[]{PANEL, BATTERY, MAINS})
                    ((ElectricalDeviceBlock<?>) level.getBlockState(pos).getBlock()).ensureNodesExist(level, pos, level.getBlockState(pos));
                DevicesSavedData.load(level).getDevice(BATTERY, CreativeBatteryDevice.class).voltage = 24;
                CreativeBatteryDevice mains = DevicesSavedData.load(level).getDevice(MAINS, CreativeBatteryDevice.class);
                mains.voltage = 230 * Math.sqrt(2);
                mains.acFrequency = 1;
                ThermistorRelayDevice relay = (ThermistorRelayDevice) DevicesSavedData.load(level).getDevice(PANEL, com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice.class)
                        .attachments[com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.FULL_SLOT.ordinal()];
                Shots.connect(level, new InWorldNode(1, BATTERY), relay.node(ThermistorRelayDevice.A1));
                Shots.connect(level, new InWorldNode(0, BATTERY), relay.node(ThermistorRelayDevice.A2));
                Shots.connect(level, new InWorldNode(MotorAddon.SENSOR.node, pos(0)), relay.node(ThermistorRelayDevice.T1));
                Shots.connect(level, new InWorldNode(MotorAddon.SENSOR.node + 1, pos(0)), relay.node(ThermistorRelayDevice.T2));
                Shots.connect(level, new InWorldNode(1, MAINS), new InWorldNode(MotorAddon.FAN.node, pos(0)));
                Shots.connect(level, new InWorldNode(0, MAINS), new InWorldNode(MotorAddon.FAN.node + 1, pos(0)));
                MotorDevice motor = DevicesSavedData.load(level).getDevice(pos(0), MotorDevice.class);
                CompoundTag tag = new CompoundTag();
                motor.write(tag);
                tag.putDouble("Heat", 3 * 0.76);
                motor.read(tag);
            });
            case 50 -> { mc.options.hideGui = true; Shots.look(-2.0, -59.3, 4.2, 180, 28); }
            case 75 -> Shots.shot("c1_arka");
            case 76 -> Shots.look(-9.2, -58.6, 5.6, 180, 32);
            case 90 -> Shots.shot("c2_buyuk");
            case 91 -> Shots.look(2.3, -59.7, 2.6, 140, 30);
            case 105 -> Shots.shot("c3_yakin");
            case 106 -> Shots.look(1.9, -59.4, -1.6, 45, 38);
            case 120 -> Shots.shot("c4_on");
            case 121 -> Shots.look(4.5, -60.1, -0.65, 0, 0);
            case 140 -> { Shots.shot("c5_role"); mc.options.hideGui = false; mc.player.getInventory().selected = 8; }
            case 145 -> Shots.shot("c6_esya");
            case 150 -> mc.stop();
            default -> { }
        }
    }
}