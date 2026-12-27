package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.PowerSupplyDevice;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorDevice;
import com.switchgear.door.DoorState;
import com.switchgear.door.FanKind;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** A cabinet of three by two panels with a door, closed and open. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class DoorShots {
    private static final String[] DEVICES = {"smps_24v", "contactor", "transformer_3p_400_690_dry", "smps_48v", "cable_entry", "transformer_3p_400_690_oil"};
    private static final BlockPos BATTERY = new BlockPos(3, -60, 0);
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"doors".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 40 -> Shots.server(DoorShots::build);
            case 60 -> Shots.server(DoorShots::wire);
            case 70 -> { mc.options.hideGui = true; Shots.look(1.9, -59.9, -3.4, 25, 5); }
            case 140 -> Shots.shot("1_kapali");
            case 141 -> { mc.options.hideGui = false; Shots.look(panel(0).getX() + 0.4, -58.9, -2.0, 0, 0); }
            case 170 -> Shots.shot("2_led");
            case 171 -> Shots.server(level -> DoorBlock.toggle(level, panel(0).north(), level.getBlockState(panel(0).north())));
            case 172 -> { mc.options.hideGui = true; Shots.look(0.5, -59.2, -4.5, 0, 5); }
            case 176 -> Shots.shot("3_yarim");
            case 220 -> Shots.shot("3_acik");
            case 221 -> { mc.options.hideGui = false; Shots.look(panel(2).getX() + 0.5, -59.6, -1.8, 0, 0); }
            case 250 -> Shots.shot("4_trafo");
            case 251 -> Shots.server(level -> {
                for (int i = 0; i < 8; i++)
                    level.setBlockAndUpdate(new BlockPos(-6 - i % 4, -60 + i / 4, -1), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
                for (int i = 0; i < 2; i++)
                    level.setBlockAndUpdate(new BlockPos(-12, -60 + i, -1), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
            });
            case 252 -> { mc.options.hideGui = true; Shots.look(-8.5, -59.2, -6.0, 0, 5); }
            case 275 -> Shots.shot("5_dortlu");
            case 276 -> Shots.server(level -> { for (int x : new int[]{-6, -12}) DoorBlock.toggle(level, new BlockPos(x, -60, -1), level.getBlockState(new BlockPos(x, -60, -1))); });
            case 300 -> Shots.shot("6_dortlu_acik");
            case 306 -> mc.stop();
            default -> { }
        }
    }

    private static BlockPos panel(int i) {
        return new BlockPos(1 - i % 3, -58 - i / 3, 0);
    }

    private static PanelDevice device(ServerLevel level, int i) {
        return (PanelDevice) java.util.Arrays.stream(DevicesSavedData.load(level).getDevice(panel(i), ElectricalPanelDevice.class).attachments).filter(java.util.Objects::nonNull).findFirst().orElseThrow();
    }

    private static void build(ServerLevel level) {
        ServerPlayer player = level.players().getFirst();
        level.setDayTime(6000);
        player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
        for (int x = -2; x <= 2; x++)
            for (int y = -60; y <= -57; y++)
                level.setBlockAndUpdate(new BlockPos(x, y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        for (int i = 0; i < DEVICES.length; i++) {
            level.setBlockAndUpdate(panel(i), CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            Shots.insert(level, player, panel(i), DEVICES[i].equals("contactor") ? Switchgear.THERMAL_RELAY.toStack() : Switchgear.DEVICES.get(DEVICES[i]).toStack(), 7);
            level.setBlockAndUpdate(panel(i).north(), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        }
        for (int i = 0; i < 6; i++)
            level.setBlockAndUpdate(panel(i).north(), level.getBlockState(panel(i).north()).updateShape(Direction.UP, Blocks.AIR.defaultBlockState(), level, panel(i).north(), panel(i).north().above()));
        for (String id : new String[]{"transformer_3p_400_690_dry", "cable_entry"})
            player.getInventory().add(Switchgear.DEVICES.get(id).toStack());
        player.getInventory().add(Switchgear.FANS.get(FanKind.DC_24).toStack());
        player.getInventory().add(Switchgear.FANS.get(FanKind.AC_230).toStack());
        player.getInventory().add(Switchgear.CABLE_SPOOL.toStack());
        for (var kind : com.switchgear.socket.SocketKind.values()) {
            player.getInventory().add(Switchgear.PLUGS.get(kind).toStack());
            player.getInventory().add(new net.minecraft.world.item.ItemStack(Switchgear.SOCKETS.get(kind).get()));
        }
        level.setBlockAndUpdate(BATTERY, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
    }

    private static void wire(ServerLevel level) {
        DevicesSavedData.load(level).getDevice(BATTERY, CreativeBatteryDevice.class).voltage = 230;
        DyeColor[] colors = {DyeColor.GREEN, DyeColor.RED, DyeColor.YELLOW};
        for (int i = 0; i < 3; i++) {
            BlockPos pos = panel(i).north();
            DoorState door = DevicesSavedData.load(level).getDevice(pos, DoorDevice.class).state;
            door.hasLed = door.hasSwitch = true;
            door.switchOn = i != 1;
            door.ledColor = colors[i];
            door.ledVoltage = 1;
            ((ElectricalDeviceBlock<?>) level.getBlockState(pos).getBlock()).ensureNodesExist(level, pos, level.getBlockState(pos));
            ((com.switchgear.door.DoorBlockEntity) level.getBlockEntity(pos)).sendData();
        }
        InWorldNode plus = new InWorldNode(1, BATTERY);
        InWorldNode minus = new InWorldNode(0, BATTERY);
        PanelDevice supply = device(level, 0);
        PanelDevice big = device(level, 3);
        for (PanelDevice d : new PanelDevice[]{supply, big}) {
            Shots.connect(level, plus, d.node(1));
            Shots.connect(level, minus, d.node(0));
        }
        FanKind[] fans = {FanKind.DC_24, FanKind.DC_48, FanKind.AC_230};
        for (int i = 0; i < 3; i++) {
            BlockPos pos = panel(3 + i).north();
            DevicesSavedData.load(level).getDevice(pos, DoorDevice.class).state.fan = fans[i];
            ((ElectricalDeviceBlock<?>) level.getBlockState(pos).getBlock()).ensureNodesExist(level, pos, level.getBlockState(pos));
            ((com.switchgear.door.DoorBlockEntity) level.getBlockEntity(pos)).sendData();
            Shots.connect(level, i == 0 ? supply.node(PowerSupplyDevice.PLUS) : i == 1 ? big.node(PowerSupplyDevice.PLUS) : plus, new InWorldNode(4, pos));
            Shots.connect(level, i == 0 ? supply.node(PowerSupplyDevice.MINUS) : i == 1 ? big.node(PowerSupplyDevice.MINUS) : minus, new InWorldNode(5, pos));
        }
        for (int i = 0; i < 3; i++) {
            BlockPos pos = panel(i).north();
            Shots.connect(level, supply.node(PowerSupplyDevice.PLUS), new InWorldNode(0, pos));
            Shots.connect(level, new InWorldNode(1, pos), new InWorldNode(2, pos));
            Shots.connect(level, new InWorldNode(3, pos), supply.node(PowerSupplyDevice.MINUS));
        }
    }
}