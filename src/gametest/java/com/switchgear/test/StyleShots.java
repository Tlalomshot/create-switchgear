package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.FuseBaseDevice;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorBlockEntity;
import com.switchgear.door.DoorDevice;
import com.switchgear.door.DoorState;
import com.switchgear.door.FanKind;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;

/** Everything next to the parts of Electro Energetics, to compare the looks. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class StyleShots {
    private static final int COLUMNS = 8;
    private static final int TOP = -55;
    private static final String[] THEIRS = {"miniature_circuit_breaker", "ammeter", "cut_off_switch", "tri_polar_energy_meter",
            "voltmeter", "indicator_bulb", "energy_meter", "momentary_switch"};
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"style".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (ticks == 40)
            Shots.server(StyleShots::build);
        if (ticks == 50)
            Shots.server(StyleShots::finish);
        if (ticks == 60)
            mc.options.hideGui = true;
        // Two columns of three views of the wall, then the rest.
        for (int i = 0; i < 6; i++) {
            int start = 60 + i * 12;
            if (ticks == start)
                Shots.look(-1 - i % 2 * 4, TOP - 0.05 - i / 2 * 2 - 1.62, -1.75, 0, 0);
            if (ticks == start + 11)
                Shots.shot("s" + (i + 1) + "_pano");
        }
        switch (ticks) {
            case 135 -> Shots.look(5.6, -59.6, -2.3, -45, 32);
            case 147 -> Shots.shot("s7_motor");
            case 148 -> Shots.look(13.2, -59.3, -2.6, -35, 32);
            case 160 -> Shots.shot("s8_motor");
            case 161 -> Shots.look(-12.5, -59.6, -3.0, 0, 5);
            case 175 -> Shots.shot("s9_kapak");
            case 176 -> Shots.look(-17.5, -60.1, -2.0, 0, 0);
            case 190 -> Shots.shot("s10_priz");
            case 191 -> { mc.options.hideGui = false; mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)); }
            case 200 -> Shots.shot("s11_esya");
            case 206 -> mc.stop();
            default -> { }
        }
    }

    private static BlockPos place(int i) {
        return new BlockPos(-(i % COLUMNS), TOP - i / COLUMNS, 0);
    }

    private static ItemStack theirs(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("electroenergetics", id)));
    }

    private static List<ItemStack> panels() {
        List<ItemStack> items = new ArrayList<>();
        for (String id : THEIRS)
            items.add(theirs(id));
        Switchgear.CONTACTORS.values().forEach(i -> items.add(i.toStack()));
        items.add(Switchgear.THERMAL_RELAY.toStack());
        Switchgear.RCDS.values().forEach(i -> items.add(i.toStack()));
        Switchgear.DEVICES.values().forEach(i -> items.add(i.toStack()));
        return items;
    }

    private static void build(ServerLevel level) {
        ServerPlayer player = level.players().getFirst();
        level.setDayTime(6000);
        for (int x = -20; x <= 3; x++)
            for (int y = -60; y <= TOP + 1; y++)
                level.setBlockAndUpdate(new BlockPos(x, y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        List<ItemStack> panels = panels();
        for (int i = 0; i < panels.size(); i++) {
            level.setBlockAndUpdate(place(i), CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            Shots.insert(level, player, place(i), panels.get(i), i < 8 && i != 3 ? 5 : 8);
        }
        int x = 5;
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getAbilities().mayfly = player.getAbilities().flying = true;
        player.onUpdateAbilities();
        for (MotorKind kind : MotorKind.values())
            level.setBlockAndUpdate(new BlockPos(x++, -60, 0), Switchgear.MOTORS.get(kind).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
        for (String color : new String[]{"blue", "green", "orange"})
            level.setBlockAndUpdate(new BlockPos(x -= 4, -60, 3),
                    BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("electroenergetics", color + "_electric_motor")).defaultBlockState());
        for (int i = 0; i < 6; i++) {
            BlockPos pos = new BlockPos(-11 - i % 3, -58 - i / 3, 0);
            level.setBlockAndUpdate(pos, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            // The columns get separate doors, because their neighbours do not know them.
            level.setBlock(pos.north(), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH), 2);
        }
        int s = 0;
        for (SocketKind kind : SocketKind.values())
            for (boolean plugged : new boolean[]{false, true})
                level.setBlock(new BlockPos(-16 - s++, -59, 0), Switchgear.SOCKETS.get(kind).get().defaultBlockState()
                        .setValue(SocketBlock.FACING, Direction.NORTH).setValue(SocketBlock.PLUGGED, plugged), 2);
        List<ItemStack> items = panels();
        Switchgear.MOTORS.values().forEach(m -> items.add(m.toStack()));
        Switchgear.FUSE_LINKS.values().forEach(m -> items.add(m.toStack()));
        Switchgear.FANS.values().forEach(m -> items.add(m.toStack()));
        Switchgear.PLUGS.values().forEach(m -> items.add(m.toStack()));
        Switchgear.SOCKETS.values().forEach(m -> items.add(m.toStack()));
        items.add(Switchgear.CABLE_SPOOL.toStack());
        items.add(Switchgear.DOOR.toStack());
        items.add(theirs("blue_electric_motor"));
        // More than 36 do not fit, one transformer looks like the other.
        items.removeIf(i -> i.getItem().toString().matches(".*(_220_(12|36|48|120)|380_(12|36|48|120|500)|3p_x|kw_x|smps_(12|36|48)v|_(1_1|3|5|15|20|40)kw|ammeter|voltmeter|indicator_bulb|cut_off_switch|momentary_switch|contactor_(40|95)a|fan_dc_(12|36)v|fan_ac_120v|rcd_300ma)"));
        for (int i = 0; i < Math.min(36, items.size()); i++)
            player.getInventory().setItem(i, items.get(i));
    }

    private static void finish(ServerLevel level) {
        DevicesSavedData devices = DevicesSavedData.load(level);
        for (int i = 0; i < panels().size(); i++)
            if (devices.getDevice(place(i), ElectricalPanelDevice.class).attachments[ElectricalPanelSlot.FULL_SLOT.ordinal()] instanceof FuseBaseDevice fuses) {
                System.arraycopy(new int[]{63, 100, 160}, 0, fuses.links, 0, 3);
                fuses.blown[1] = true;
                fuses.sendData();
            }
        DyeColor[] paint = {null, DyeColor.GREEN, DyeColor.WHITE, null, DyeColor.GRAY, DyeColor.RED};
        DyeColor[] leds = {DyeColor.LIME, DyeColor.RED, DyeColor.YELLOW};
        for (int i = 0; i < 6; i++) {
            BlockPos pos = new BlockPos(-11 - i % 3, -58 - i / 3, -1);
            DoorState door = devices.getDevice(pos, DoorDevice.class).state;
            door.color = paint[i];
            if (i < 3) {
                door.hasLed = door.hasSwitch = true;
                door.switchOn = i != 1;
                door.ledColor = leds[i];
                door.ledBrightness = i == 1 ? 0 : 1;
            } else
                door.fan = new FanKind[]{FanKind.DC_24, FanKind.STRONG_AC_400, FanKind.AC_230}[i - 3];
            ((DoorBlockEntity) level.getBlockEntity(pos)).sendData();
        }
    }
}
