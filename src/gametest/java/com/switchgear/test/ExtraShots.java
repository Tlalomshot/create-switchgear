package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorBlockEntity;
import com.switchgear.door.DoorButton;
import com.switchgear.door.DoorDevice;
import com.switchgear.door.DoorState;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldKind;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Buttons, energy meter, sensors, signals and the devices for reactive power. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class ExtraShots {
    private static final String[] PANELS = {"ups", "inverter", "servo_drive"};
    private static final BlockPos BATTERY = new BlockPos(-12, -60, 2);
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"extra".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 40 -> Shots.server(ExtraShots::build);
            case 50 -> Shots.server(ExtraShots::finish);
            case 60 -> { mc.options.hideGui = true; Shots.look(0.5, -60.1, -1.55, 0, 0); }
            case 66 -> Shots.server(level -> ((com.switchgear.plc.PlcDevice) DevicesSavedData.load(level).getDevice(new BlockPos(-4, -60, 0), com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice.class)
                    .attachments[com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.FULL_SLOT.ordinal()]).press(0));
            case 72 -> Shots.shot("x1_kapak");
            case 73 -> page(1);
            case 78 -> Shots.shot("x9_giris");
            case 79 -> page(2);
            case 85 -> { Shots.shot("x9_deger"); Shots.look(-1.0, -59.9, -3.4, 0, 0); }
            case 86 -> Shots.server(level -> DoorBlock.toggle(level, door(0), level.getBlockState(door(0))));
            case 110 -> Shots.shot("x2_acik");
            case 111 -> Shots.look(-5.5, -59.9, -2.4, 0, 5);
            case 125 -> Shots.shot("x3_pano");
            case 126 -> Shots.look(-3.5, -60.1, -0.75, 0, 0);
            case 134 -> Shots.shot("x10_ups");
            case 135 -> Shots.look(-10.5, -59.4, -2.8, 0, 12);
            case 145 -> Shots.shot("x4_saha");
            case 146 -> Shots.look(-15, -59.9, -1.7, 0, 0);
            case 160 -> Shots.shot("x5_ats");
            case 161 -> Shots.look(3.5, -58.2, -1.0, 0, 65);
            case 180 -> Shots.shot("x6_motor");
            case 182 -> { mc.setScreen(null); mc.options.hideGui = true; Shots.look(7.5, -59.0, -3.5, 0, 25); }
            case 192 -> Shots.shot("x8_fren");
            case 193 -> { mc.options.hideGui = false; mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)); }
            case 181 -> { mc.options.hideGui = false; mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)); }
            case 200 -> Shots.shot("x7_esya");
            case 206 -> mc.stop();
            default -> { }
        }
    }

    private static void page(int page) {
        Shots.server(level -> {
            DevicesSavedData.load(level).getDevice(door(0), DoorDevice.class).state.hmiPage = page;
            ((DoorBlockEntity) level.getBlockEntity(door(0))).sendData();
        });
    }

    private static BlockPos door(int i) {
        return new BlockPos(-i, -59, -1);
    }

    private static void build(ServerLevel level) {
        ServerPlayer player = level.players().getFirst();
        level.setDayTime(6000);
        for (int x = -17; x <= 2; x++)
            for (int y = -60; y <= -57; y++)
                level.setBlockAndUpdate(new BlockPos(x, y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        for (int i = 0; i < 3; i++) {
            BlockPos pos = door(i).south();
            level.setBlockAndUpdate(pos, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            level.setBlockAndUpdate(pos.north(), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
            BlockPos other = new BlockPos(-4 - i, -59, 0);
            level.setBlockAndUpdate(other, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            if (i == 1) {
                DoorButton[] row = {DoorButton.EMERGENCY, DoorButton.MUSHROOM, DoorButton.START};
                for (int k = 0; k < 3; k++)
                    Shots.insert(level, player, other, Switchgear.DOOR_BUTTONS.get(row[k]).toStack(), 4 + 4 * k);
            } else if (i == 2) {
                Shots.insert(level, player, other, Switchgear.DOOR_BUTTONS.get(DoorButton.SELECTOR).toStack(), 5);
                Shots.insert(level, player, other, Switchgear.DOOR_BUTTONS.get(DoorButton.POTENTIOMETER).toStack(), 11);
            } else {
                Shots.insert(level, player, other, Switchgear.DEVICES.get(PANELS[i]).toStack(), 5);
            }
            BlockPos lower = other.below();
            level.setBlockAndUpdate(lower, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            Shots.insert(level, player, lower, Switchgear.DEVICES.get(new String[]{"plc", "plc_expansion", "plc_expansion"}[i]).toStack(), 7);
        }
        FieldKind[] kinds = {FieldKind.INDUCTIVE_SENSOR, FieldKind.PHOTO_SENSOR, FieldKind.LIGHT_SENSOR, FieldKind.TEMPERATURE_SENSOR};
        for (int i = 0; i < 4; i++)
            level.setBlockAndUpdate(new BlockPos(-9 - i, -59, 0), Switchgear.FIELD.get(kinds[i]).get().defaultBlockState().setValue(FieldBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(new BlockPos(-10, -60, -1), Switchgear.FIELD.get(FieldKind.SIGNAL_TOWER).get().defaultBlockState().setValue(FieldBlock.FACING, Direction.UP));
        level.setBlockAndUpdate(new BlockPos(-15, -59, 0), Switchgear.FIELD.get(FieldKind.TRANSFER_SWITCH).get().defaultBlockState().setValue(FieldBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(BATTERY, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
        level.setBlockAndUpdate(new BlockPos(3, -60, 0), Switchgear.MOTORS.get(MotorKind.KW_15).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
        for (int i = 0; i < 3; i++) {
            BlockPos duct = new BlockPos(-4 - i, -58, 0);
            level.setBlockAndUpdate(duct, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            Shots.insert(level, player, duct, Switchgear.DEVICES.get("cable_duct").toStack(), 7);
        }
        for (int i = 0; i < 6; i++) {
            BlockPos tray = i < 4 ? new BlockPos(-9 - i, -57, 0) : new BlockPos(-12, -57 - (i - 3), 0);
            if (level.getBlockState(tray).isAir())
                level.setBlockAndUpdate(tray, Switchgear.TRAY.get().defaultBlockState().setValue(com.switchgear.tray.CableTrayBlock.FACING, Direction.NORTH));
        }
        for (int i = 0; i < 4; i++)
            level.getBlockState(new BlockPos(-9 - i, -57, 0)).updateNeighbourShapes(level, new BlockPos(-9 - i, -57, 0), 3);
        int x = 6;
        for (MotorKind kind : new MotorKind[]{MotorKind.BRAKE_1_5, MotorKind.BRAKE_5, MotorKind.BRAKE_10, MotorKind.BRAKE_20})
            level.setBlockAndUpdate(new BlockPos(x++, -60, 0), Switchgear.MOTORS.get(kind).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getAbilities().mayfly = player.getAbilities().flying = true;
        player.onUpdateAbilities();
        int slot = 9;
        for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM)
            if (item.toString().matches("switchgear:(ups|.*brake_motor.*|cable_duct|cable_tray|door_button.*|door_sel.*|door_pot.*|door_emergency.*|door_meter|door_hmi|inductive.*|photo.*|temperature.*|cabinet_.*|float.*|limit.*|light_s.*|siren|signal_t.*|transfer_s.*|thermostat|power_f.*|capacitor.*)"))
                player.getInventory().setItem(slot++, item.getDefaultInstance());
    }

    private static void finish(ServerLevel level) {
        DevicesSavedData devices = DevicesSavedData.load(level);
        for (int i = 0; i < 3; i++) {
            DoorState door = devices.getDevice(door(i), DoorDevice.class).state;
            if (i == 0) {
                door.hasHmi = true;
                door.label = "MOTOR 1";
            } else if (i == 1) {
                door.hasMeter = true;
                door.label = "MAIN SUPPLY";
                door.hasLamp = true;
            } else {
                door.upper = DoorButton.MUSHROOM;
                door.lower = DoorButton.EMERGENCY;
                door.lock = 5;
            }
            ((ElectricalDeviceBlock<?>) level.getBlockState(door(i)).getBlock()).ensureNodesExist(level, door(i), level.getBlockState(door(i)));
            ((DoorBlockEntity) level.getBlockEntity(door(i))).sendData();
        }
        devices.getDevice(BATTERY, CreativeBatteryDevice.class).voltage = 24;
        InWorldNode plus = new InWorldNode(1, BATTERY);
        InWorldNode minus = new InWorldNode(0, BATTERY);
        com.switchgear.plc.PlcDevice plc = (com.switchgear.plc.PlcDevice) devices.getDevice(new BlockPos(-4, -60, 0), com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice.class)
                .attachments[com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.FULL_SLOT.ordinal()];
        plc.setSource("# H1: START, H2: STOP, H3: RESET, C1: ITEMS\nQ1 = (H1 OR Q1) AND NOT H2\nQ2 = I1\nC1 = CTU(H1, H3, 10)\nT1 = TON(Q1, 8)");
        Shots.connect(level, plus, plc.node(com.switchgear.plc.PlcDevice.L));
        Shots.connect(level, minus, plc.node(com.switchgear.plc.PlcDevice.M));
        Shots.connect(level, plus, plc.node(com.switchgear.plc.PlcDevice.INPUTS[0]));
        // The cabinet of the doors goes on to the panel of the PLC.
        level.setBlockAndUpdate(new BlockPos(-3, -59, 0), CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
        Shots.connect(level, plus, new InWorldNode(4, door(0)));
        Shots.connect(level, minus, new InWorldNode(5, door(0)));
        BlockPos tower = new BlockPos(-10, -60, -1);
        Shots.connect(level, plus, new InWorldNode(0, tower));
        Shots.connect(level, plus, new InWorldNode(2, tower));
        Shots.connect(level, minus, new InWorldNode(3, tower));
        Shots.connect(level, plus, new InWorldNode(13, door(1)));
        Shots.connect(level, minus, new InWorldNode(14, door(1)));
        MotorBlockEntity motor = (MotorBlockEntity) level.getBlockEntity(new BlockPos(3, -60, 0));
        motor.boxOpen = true;
        motor.sendData();
    }
}