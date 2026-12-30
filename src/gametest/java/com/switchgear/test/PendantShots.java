package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.client.PendantScreen;
import com.switchgear.client.WireTagClient;
import com.switchgear.device.PanelDevice;
import com.switchgear.duct.Edge;
import com.switchgear.duct.PanelDucts;
import com.switchgear.pendant.PendantBlockEntity;
import com.switchgear.pendant.PendantCardDevice;
import com.switchgear.wiretag.WireTags;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Arrays;

/** A pendant from the ceiling to the hand, its card, and numbers on wires with and without a duct. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class PendantShots {
    private static final BlockPos BATTERY = new BlockPos(6, -60, 0), CEILING = new BlockPos(0, -56, 0);
    private static final BlockPos[][] PANELS = {{new BlockPos(4, -58, 0), new BlockPos(3, -58, 0)}, {new BlockPos(4, -59, 0), new BlockPos(3, -59, 0)}};
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"pendant".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(PendantShots::build);
            case 30 -> Shots.server(PendantShots::wire);
            case 31 -> { mc.options.hideGui = true; Shots.look(0.5, -60.3, -2.4, 0, -8); }
            case 50 -> Shots.shot("kumanda_1");
            case 51 -> { mc.options.hideGui = false; Shots.look(0.5, -60, -1.6, 0, 3); }
            case 64 -> {
                if (mc.hitResult instanceof BlockHitResult hit)
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
            }
            case 72 -> { LogUtils.getLogger().info("[kumanda] in the hand: {}", mc.player.getMainHandItem()); Shots.look(1.2, -60, -4, -20, 0); }
            case 84 -> Shots.shot("kumanda_2");
            case 85 -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            case 88 -> {
                if (mc.screen instanceof PendantScreen screen)
                    screen.mouseClicked(screen.place(0)[0], screen.place(0)[1], 0);
            }
            case 98 -> { Shots.shot("kumanda_3"); report("up is held"); }
            case 99 -> {
                if (mc.screen instanceof PendantScreen screen) {
                    screen.mouseReleased(0, 0, 0);
                    screen.mouseClicked(screen.place(4)[0], screen.place(4)[1], 0);
                }
            }
            case 108 -> { Shots.shot("kumanda_4"); report("stop"); mc.setScreen(null); }
            case 109 -> { mc.options.hideGui = true; mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); Shots.look(0.5, -60, -3, 180, 0); }
            case 122 -> { Shots.shot("kumanda_5"); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); }
            case 123 -> Shots.look(4, -59.8, -1.5, 0, 4);
            case 124 -> LogUtils.getLogger().info("[kumanda] numbers here: {}", WireTagClient.count());
            case 138 -> Shots.shot("kumanda_6");
            case 139 -> Shots.server(level -> Arrays.stream(PANELS[0]).forEach(pos -> PanelDucts.put(PanelDucts.panel(level, pos), Edge.BOTTOM)));
            case 156 -> Shots.shot("kumanda_7");
            case 157 -> {
                mc.options.hideGui = false;
                Shots.server(level -> {
                    var inventory = level.players().getFirst().getInventory();
                    inventory.clearContent();
                    ItemStack[] items = {new ItemStack(Switchgear.PENDANT_ITEM.get()), Switchgear.DEVICES.get("pendant_card").toStack(), new ItemStack(Switchgear.WIRE_TAG_WHITE.get(), 16), new ItemStack(Switchgear.WIRE_TAG_YELLOW.get(), 16)};
                    for (int i = 0; i < items.length; i++)
                        inventory.setItem(i, items[i]);
                    inventory.selected = 2;
                });
                mc.player.getInventory().selected = 2;
            }
            case 166 -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            case 174 -> Shots.shot("kumanda_8");
            case 178 -> mc.stop();
            default -> { }
        }
    }

    private static void report(String what) {
        Shots.server(level -> {
            PendantCardDevice card = (PendantCardDevice) device(level, PANELS[0][1]);
            LogUtils.getLogger().info("[kumanda] {}: relays {}, powered {}, stopped {}", what, card.closed, card.powered, card.stopped);
        });
    }

    private static PanelDevice device(ServerLevel level, BlockPos pos) {
        return (PanelDevice) Arrays.stream(((ElectricalPanelBlockEntity) level.getBlockEntity(pos)).getAttachments()).filter(java.util.Objects::nonNull).findFirst().orElseThrow();
    }

    private static void build(ServerLevel level) {
        level.setDayTime(6000);
        var player = level.players().getFirst();
        String[][] devices = {{"mcb_4p", "pendant_card"}, {"terminal_block_slim", "aux_relay_24v"}};
        for (int row = 0; row < 2; row++)
            for (int i = 0; i < 2; i++) {
                BlockPos pos = PANELS[row][i];
                level.setBlockAndUpdate(pos.south(), Blocks.SMOOTH_STONE.defaultBlockState());
                level.setBlockAndUpdate(pos, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                var stack = Switchgear.DEVICES.get(devices[row][i]).toStack();
                level.getBlockState(pos).useItemOn(stack, level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atLowerCornerOf(pos).add(0.45, 11.5 / 16, 11 / 16d), Direction.NORTH, pos, false));
            }
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++)
                level.setBlockAndUpdate(CEILING.offset(x, 0, z), Blocks.SMOOTH_STONE.defaultBlockState());
        level.setBlockAndUpdate(BATTERY, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
        player.setYRot(0);
        ItemStack pendant = new ItemStack(Switchgear.PENDANT_ITEM.get());
        pendant.set(Switchgear.PENDANT_CARD.get(), PANELS[0][1]);
        player.setItemInHand(InteractionHand.MAIN_HAND, pendant);
        pendant.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(CEILING).add(0, -0.5, 0), Direction.DOWN, CEILING, false)));
        player.getInventory().clearContent();
    }

    private static void wire(ServerLevel level) {
        DevicesSavedData.load(level).getDevice(BATTERY, CreativeBatteryDevice.class).voltage = 24;
        PanelDevice breaker = device(level, PANELS[0][0]), card = device(level, PANELS[0][1]), terminals = device(level, PANELS[1][0]), relay = device(level, PANELS[1][1]);
        Shots.connect(level, new InWorldNode(1, BATTERY), card.node(PendantCardDevice.L));
        Shots.connect(level, new InWorldNode(0, BATTERY), card.node(PendantCardDevice.M));
        DyeColor[] colors = {DyeColor.BLUE, DyeColor.LIGHT_GRAY, DyeColor.BLACK, DyeColor.BROWN};
        String[] texts = {"N", "L3", "L2", "L1"};
        for (int i = 0; i < 4; i++) {
            connect(level, breaker.node(4 + i), terminals.node(1 + i), colors[i]);
            WireTags.get(level).put(level, terminals.node(1 + i), texts[i], false);
            connect(level, card.node(4 + i), relay.node(i), DyeColor.RED);
            WireTags.get(level).put(level, relay.node(i), Integer.toString(14 - i), true);
        }
    }

    private static void connect(ServerLevel level, InWorldNode a, InWorldNode b, DyeColor color) {
        InfrastructureSavedData.load(level).connect(a, b, CEEWireTypes.COLORED_WIRES[color.ordinal()].get());
    }
}