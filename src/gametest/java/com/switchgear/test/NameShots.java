package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEItems;
import com.george_vi.electroenergetics.client.ElectricPropertiesOverlay;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.wire_spool.WireSpoolItem;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.home.HomePanelBlock;
import com.switchgear.home.HomePanelKind;
import com.switchgear.rcd.RcdType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;

/** Looks with wire in the hand at a terminal of devices that never had a wire. Its name has to appear. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class NameShots {
    /** Upper terminal of what fills a panel, and of a narrow one in the middle */
    private static final double WIDE = 6.5, NARROW = 8;
    private static final int STEP = 25;
    private static int ticks = -1;
    private static int missing;

    private static List<ItemStack> devices() {
        return List.of(new ItemStack(CEEItems.MINIATURE_CIRCUIT_BREAKER.get()), Switchgear.DEVICES.get("mcb_1p").toStack(), Switchgear.CONTACTORS.get(ContactorSize.A95).toStack(),
                Switchgear.RCDS.get(RcdType.values()[0]).toStack(), Switchgear.DEVICES.get("time_relay").toStack(), new ItemStack(CEEBlocks.AMMETER.get()), Switchgear.DEVICES.get("mcb_1p").toStack());
    }

    private static BlockPos place(int i) {
        return new BlockPos(3 * i, -59, 0);
    }

    private static InWorldNode shown() {
        try {
            var field = ElectricPropertiesOverlay.class.getDeclaredField("node");
            var mode = ElectricPropertiesOverlay.class.getDeclaredField("mode");
            field.setAccessible(true);
            mode.setAccessible(true);
            return "HOVER_NODE".equals(String.valueOf(mode.get(ElectricPropertiesOverlay.INSTANCE))) ? (InWorldNode) field.get(ElectricPropertiesOverlay.INSTANCE) : null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"names".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        int count = devices().size();
        ticks++;
        if (ticks == 20)
            Shots.server(level -> {
                level.setDayTime(6000);
                for (int i = 0; i < count; i++) {
                    BlockPos pos = place(i);
                    level.setBlockAndUpdate(pos.south(), Blocks.SMOOTH_STONE.defaultBlockState());
                    level.setBlockAndUpdate(pos, i == count - 1 ? Switchgear.HOME_PANELS.get(HomePanelKind.CONSUMER_UNIT).get().defaultBlockState().setValue(HomePanelBlock.FACING, Direction.NORTH)
                            : CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                }
                level.players().getFirst().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.stream().filter(WireSpoolItem.class::isInstance).findFirst().orElseThrow()));
            });
        // Later, as a player does it: a panel registers its terminals only once, right after it was placed.
        if (ticks == 40)
            Shots.server(level -> {
                for (int i = 0; i < count; i++)
                    Shots.insert(level, level.players().getFirst(), place(i), devices().get(i).copy(), 8);
            });
        int step = ticks - 60;
        if (step < 0)
            return;
        int i = step / STEP;
        if (i == count) {
            LogUtils.getLogger().info("[ad] {} of {} without a name", missing, count);
            mc.stop();
            ticks = Integer.MIN_VALUE;
            return;
        }
        ItemStack device = devices().get(i);
        boolean narrow = device.is(CEEItems.MINIATURE_CIRCUIT_BREAKER.get()) || device.is(Switchgear.DEVICES.get("mcb_1p").get());
        BlockPos pos = place(i);
        if (step % STEP == 0) {
            if (device.is(CEEBlocks.AMMETER.get().asItem()))
                // Whatever the first of its terminals is
                Shots.server(level -> LogUtils.getLogger().info("[ad] ammeter: {}", ((ElectricalPanelBlock) level.getBlockState(pos).getBlock()).getNodePositions(level, pos, level.getBlockState(pos))));
            var nodes = ((ElectricalPanelBlock) mc.level.getBlockState(pos).getBlock()).getNodePositions(mc.level, pos, mc.level.getBlockState(pos));
            var at = nodes.values().stream().max(java.util.Comparator.comparingDouble(v -> v.y * 100 - Math.abs(v.x - (narrow ? NARROW : WIDE) / 16))).orElseThrow();
            Shots.look(pos.getX() + at.x, pos.getY() + at.y - 1.62, -1.2, 0, 0);
        }
        if (step % STEP == STEP - 2) {
            InWorldNode node = shown();
            boolean good = node != null && node.sourcePos().equals(pos);
            if (!good)
                missing++;
            Shots.server(level -> LogUtils.getLogger().info("[ad] {} {}: {}, registered {}", good ? "iyi" : "YOK", device, node,
                    ((ElectricalPanelBlock) level.getBlockState(pos).getBlock()).getNodePositions(level, pos, level.getBlockState(pos)).keySet().stream().filter(id -> InfrastructureSavedData.load(level).hasNode(new InWorldNode(id, pos))).toList()));
            Shots.shot("n" + i);
        }
    }
}
