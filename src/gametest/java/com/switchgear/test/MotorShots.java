package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.InverterDevice;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.simibubi.create.AllItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** All motors in a row, the biggest one runs. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class MotorShots {
    private static final BlockPos PANEL = new BlockPos(-12, -59, 4);
    private static final BlockPos BATTERY = new BlockPos(-14, -60, 4);
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"motors".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 40 -> Shots.server(MotorShots::build);
            case 60 -> Shots.server(MotorShots::wire);
            case 66 -> Shots.server(MotorShots::wireSinglePhase);
            case 70 -> { mc.options.hideGui = true; Shots.look(-4.5, -58.6, -2.6, 12, 32); }
            case 100 -> Shots.shot("m1_trifaze_kucuk");
            case 101 -> Shots.look(-9.5, -58.0, -2.9, 12, 32);
            case 112 -> Shots.shot("m2_trifaze_buyuk");
            case 113 -> Shots.look(-16.5, -58.6, -2.2, 12, 32);
            case 124 -> Shots.shot("m3_monofaze");
            case 125 -> Shots.look(-2.4, -59.75, 1.9, 180, 50);
            case 136 -> Shots.shot("m4_kutu");
            case 137 -> Shots.look(-8.5, -59.75, 2.2, 180, 48);
            case 148 -> Shots.shot("m5_kutu_buyuk");
            case 149 -> Shots.look(-13.5, -59.75, 1.9, 180, 50);
            case 160 -> Shots.shot("m6_kutu_mono");
            case 161 -> { mc.options.hideGui = false; mc.player.getInventory().selected = 8; Shots.look(-1.5, -60.0, -0.45, 0, 57); }
            case 172 -> Shots.shot("m7_makara");
            case 173 -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            case 182 -> Shots.shot("m8_esya");
            case 183 -> { mc.setScreen(null); mc.options.hideGui = true; Shots.look(-23.0, -57.9, -3.0, 0, 32); }
            case 200 -> Shots.shot("m9_buyuk");
            case 201 -> Shots.look(-28.0, -58.4, -2.6, 0, 38);
            case 212 -> Shots.shot("m10_dahlander");
            case 213 -> Shots.look(-20.2, -57.6, 5.2, 145, 32);
            case 224 -> Shots.shot("m11_uzun");
            case 225 -> { mc.options.hideGui = false; mc.setScreen(null); Shots.server(level -> level.players().getFirst().getInventory().setItem(8, Switchgear.MOTORS.get(MotorKind.HV_132).toStack())); }
            case 232 -> com.switchgear.client.SliderClient.chooseVariant(mc, () -> true);
            case 238 -> Shots.shot("m12_secim");
            case 239 -> { mc.setScreen(null); mc.options.hideGui = true; Shots.server(level -> {
                for (int i = 0; i < 4; i++) {
                    BlockPos at = new BlockPos(20 - i, -59, 0);
                    level.setBlockAndUpdate(at.south(), Blocks.SMOOTH_STONE.defaultBlockState());
                    level.setBlockAndUpdate(at, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                    Shots.insert(level, level.players().getFirst(), at, Switchgear.CONTACTORS.get(com.switchgear.contactor.ContactorSize.values()[2 + i]).toStack(), 8);
                }
            }); Shots.look(19, -60.1, -1.5, 0, 0); }
            case 256 -> Shots.shot("m13_kontaktor");
            case 257 -> Shots.look(17.6, -59.6, -1.3, -40, 15);
            case 268 -> Shots.shot("m14_kontaktor");
            case 269 -> { mc.options.hideGui = false; Shots.server(level -> level.players().getFirst().getInventory().setItem(8, Switchgear.CONTACTORS.get(com.switchgear.contactor.ContactorSize.A185).toStack())); }
            case 276 -> com.switchgear.client.SliderClient.chooseVariant(mc, () -> true);
            case 282 -> Shots.shot("m15_secim");
            case 289 -> { mc.setScreen(null); mc.options.hideGui = true; Shots.look(-33.6, -58.0, -2.8, 0, 32); }
            case 302 -> Shots.shot("m16_ozel");
            case 303 -> Shots.look(-32.0, -57.8, 4.6, 145, 30);
            case 314 -> Shots.shot("m17_ozel");
            case 315 -> { Shots.server(level -> {
                BlockPos at = new BlockPos(24, -59, 0);
                level.setBlockAndUpdate(at.south(), Blocks.SMOOTH_STONE.defaultBlockState());
                level.setBlockAndUpdate(at, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                Shots.insert(level, level.players().getFirst(), at, Switchgear.DEVICES.get("rotor_resistor").toStack(), 8);
                ((com.switchgear.device.RotorResistorDevice) DevicesSavedData.load(level).getDevice(at, ElectricalPanelDevice.class).attachments[ElectricalPanelSlot.FULL_SLOT.ordinal()]).heat = 480;
            }); Shots.look(24.5, -60.1, -0.75, 0, 0); }
            case 330 -> Shots.shot("m18_direnc");
            case 336 -> mc.stop();
            default -> { }
        }
    }

    private static BlockPos pos(MotorKind kind) {
        return new BlockPos(-kind.ordinal(), -60, 0);
    }

    private static void build(ServerLevel level) {
        ServerPlayer player = level.players().getFirst();
        level.setDayTime(6000);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getAbilities().mayfly = player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.getInventory().setItem(8, com.george_vi.electroenergetics.CEEItems.COPPER_WIRE_SPOOL.asStack());
        player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
        for (int x = -41; x <= 3; x++)
            for (int z = -4; z <= 7; z++)
                level.setBlockAndUpdate(new BlockPos(x, -61, z), Blocks.SMOOTH_STONE.defaultBlockState());
        for (MotorKind kind : MotorKind.values()) {
            level.setBlockAndUpdate(pos(kind), Switchgear.MOTORS.get(kind).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
            if (kind.ordinal() < 27)
                player.getInventory().setItem(9 + kind.ordinal(), Switchgear.MOTORS.get(kind).toStack());
        }
        level.setBlockAndUpdate(PANEL.south(), Blocks.SMOOTH_STONE.defaultBlockState());
        level.setBlockAndUpdate(PANEL, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
        Shots.insert(level, player, PANEL, Switchgear.DEVICES.get("inverter").toStack(), 8);
        level.setBlockAndUpdate(BATTERY, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
    }

    private static void wire(ServerLevel level) {
        DevicesSavedData.load(level).getDevice(BATTERY, CreativeBatteryDevice.class).voltage = 400;
        InverterDevice inverter = (InverterDevice) DevicesSavedData.load(level).getDevice(PANEL, ElectricalPanelDevice.class)
                .attachments[ElectricalPanelSlot.FULL_SLOT.ordinal()];
        Shots.connect(level, new InWorldNode(1, BATTERY), inverter.node(3));
        Shots.connect(level, new InWorldNode(0, BATTERY), inverter.node(2));
        for (int i = 0; i < 3; i++)
            Shots.connect(level, inverter.node(InverterDevice.LOAD[i]), new InWorldNode(i, pos(MotorKind.KW_40)));
        inverter.started = true;
        BlockPos second = BATTERY.offset(-4, 0, -2);
        level.setBlockAndUpdate(second, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
    }

    private static void wireSinglePhase(ServerLevel level) {
        for (MotorKind kind : new MotorKind[]{MotorKind.KW_3, MotorKind.KW_5, MotorKind.KW_30, MotorKind.KW_40, MotorKind.SINGLE_1_1, MotorKind.SINGLE_1_5}) {
            var be = (com.switchgear.motor.MotorBlockEntity) level.getBlockEntity(pos(kind));
            be.boxOpen = true;
            be.sendData();
        }
        BlockPos rod = new BlockPos(1, -60, 3);
        level.setBlockAndUpdate(rod, CEEBlocks.GROUND_ROD.getDefaultState());
        ((com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock<?>) level.getBlockState(rod).getBlock()).ensureNodesExist(level, rod, level.getBlockState(rod));
        for (MotorKind kind : new MotorKind[]{MotorKind.KW_3, MotorKind.THREE_PHASE, MotorKind.KW_40, MotorKind.SINGLE_1_5})
            Shots.connect(level, new InWorldNode(0, rod), new InWorldNode(kind.earthNode(), pos(kind)));
        BlockPos second = BATTERY.offset(-4, 0, -2);
        DevicesSavedData.load(level).getDevice(second, CreativeBatteryDevice.class).voltage = 230;
        for (MotorKind kind : MotorKind.values())
            if (!kind.threePhase()) {
                Shots.connect(level, new InWorldNode(1, second), new InWorldNode(0, pos(kind)));
                Shots.connect(level, new InWorldNode(0, second), new InWorldNode(1, pos(kind)));
            }
    }
}