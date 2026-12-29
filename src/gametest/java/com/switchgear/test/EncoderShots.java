package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.SpeedRelayDevice;
import com.switchgear.motor.Encoder;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.simibubi.create.AllItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Encoders on motors of several sizes, and the relay while a motor runs. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class EncoderShots {
    private static final MotorKind[] KINDS = {MotorKind.KW_1_5, MotorKind.KW_10, MotorKind.SLIP_RING_50, MotorKind.SYNCHRONOUS_50, MotorKind.SLIP_RING_110, MotorKind.SYNCHRONOUS_20};
    private static final BlockPos PANEL = new BlockPos(4, -59, 0);
    private static final BlockPos BATTERY = new BlockPos(6, -60, 0);
    private static final BlockPos SOURCE = new BlockPos(2, -60, -2);
    private static int ticks = -1;

    private static BlockPos pos(int i) {
        return new BlockPos(-2 * i, -60, 0);
    }

    private static SpeedRelayDevice relay(ServerLevel level) {
        return (SpeedRelayDevice) DevicesSavedData.load(level).getDevice(PANEL, ElectricalPanelDevice.class).attachments[ElectricalPanelSlot.FULL_SLOT.ordinal()];
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"encoder".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(level -> {
                level.setDayTime(6000);
                var player = level.players().getFirst();
                player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
                player.getInventory().setItem(8, Switchgear.ENCODER.toStack());
                for (int x = -13; x <= 7; x++)
                    for (int z = -4; z <= 5; z++)
                        level.setBlockAndUpdate(new BlockPos(x, -61, z), Blocks.SMOOTH_STONE.defaultBlockState());
                for (int i = 0; i < KINDS.length; i++)
                    level.setBlockAndUpdate(pos(i), Switchgear.MOTORS.get(KINDS[i]).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH).setValue(MotorBlock.ENCODER, true));
                level.setBlockAndUpdate(PANEL, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                Shots.insert(level, player, PANEL, Switchgear.DEVICES.get("speed_relay").toStack(), 8);
                level.setBlockAndUpdate(BATTERY, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
                level.setBlockAndUpdate(SOURCE, Switchgear.SOURCE.get().defaultBlockState());
            });
            case 45 -> Shots.server(level -> {
                for (BlockPos pos : new BlockPos[]{PANEL, pos(0), BATTERY, SOURCE})
                    ((ElectricalDeviceBlock<?>) level.getBlockState(pos).getBlock()).ensureNodesExist(level, pos, level.getBlockState(pos));
                DevicesSavedData.load(level).getDevice(BATTERY, CreativeBatteryDevice.class).voltage = 24;
                SpeedRelayDevice relay = relay(level);
                Shots.connect(level, new InWorldNode(1, BATTERY), relay.node(SpeedRelayDevice.A1));
                Shots.connect(level, new InWorldNode(0, BATTERY), relay.node(SpeedRelayDevice.A2));
                Shots.connect(level, new InWorldNode(Encoder.S1, pos(0)), relay.node(SpeedRelayDevice.S1));
                Shots.connect(level, new InWorldNode(Encoder.S2, pos(0)), relay.node(SpeedRelayDevice.S2));
                for (int i = 0; i < 3; i++)
                    Shots.connect(level, new InWorldNode(i, SOURCE), new InWorldNode(i, pos(0)));
            });
            case 50 -> { mc.options.hideGui = true; Shots.look(-3.2, -58.5, 4.4, 180, 30); }
            case 75 -> Shots.shot("e1_arka");
            case 76 -> Shots.look(1.9, -59.9, 2.0, 130, 32);
            case 90 -> Shots.shot("e2_yakin");
            case 91 -> Shots.look(-4.4, -59.0, -2.6, 0, 34);
            case 105 -> Shots.shot("e3_on");
            case 106 -> { mc.options.hideGui = false; mc.options.hideGui = true; Shots.look(4.5, -60.1, -0.65, 0, 0); }
            case 170 -> { Shots.shot("e4_role"); mc.options.hideGui = false; mc.player.getInventory().selected = 8; }
            case 173 -> Shots.shot("e5_esya");
            case 178 -> mc.stop();
            default -> { }
        }
    }
}
