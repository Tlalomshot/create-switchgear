package com.switchgear.rail;

import com.switchgear.Switchgear;
import com.switchgear.device.ThreePhaseTransformerDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.CEETags;
import com.simibubi.create.AllItems;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** The rail in a panel. It belongs to the block entity, because the slots of the panel are for what is clipped onto it. */
public class DinRail {
    /** Our devices need a rail, except the dry type transformers, which are bolted to the back of the panel. */
    public static boolean needsRail(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return stack.is(CEETags.ELECTRICAL_PANEL_ATTACHMENT) && id.getNamespace().equals(Switchgear.ID) && !id.getPath().startsWith("transformer_3p_");
    }

    /** Panels from before there were rails have one as long as there is something on it. */
    public static boolean isIn(ElectricalPanelBlockEntity panel) {
        if (panel.getBlockState().getBlock() instanceof com.switchgear.home.HomePanelBlock)
            return true;
        // The terrain asks from its own threads, where a missing value must not be created.
        if (panel.hasData(Switchgear.DIN_RAIL) && panel.getData(Switchgear.DIN_RAIL))
            return true;
        for (PanelAttachment attachment : panel.getAttachments())
            if (attachment instanceof com.switchgear.ThreePoleAttachment && !(attachment instanceof ThreePhaseTransformerDevice))
                return true;
        return false;
    }

    static boolean isEmpty(ElectricalPanelBlockEntity panel) {
        for (PanelAttachment attachment : panel.getAttachments())
            if (attachment != null)
                return false;
        return true;
    }

    public static void set(ElectricalPanelBlockEntity panel, boolean rail) {
        panel.setData(Switchgear.DIN_RAIL, rail);
        panel.setChanged();
        panel.sendData();
    }

    /** Runs before the panel itself sees the click. */
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ElectricalPanelBlock) || !(level.getBlockEntity(pos) instanceof ElectricalPanelBlockEntity panel))
            return;

        if (stack.getItem() instanceof DyeItem) {
            if (level instanceof ServerLevel server)
                keepWhilePainting(server, pos, state);
            return;
        }
        if (event.getHitVec().getDirection() != state.getValue(ElectricalPanelBlock.FACING))
            return;
        if (needsRail(stack) && !isIn(panel)) {
            if (!level.isClientSide()) {
                AllSoundEvents.DENY.playOnServer(level, pos);
                player.displayClientMessage(Component.translatable("switchgear.rail.missing").withStyle(ChatFormatting.RED), true);
            }
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        } else if (AllItems.WRENCH.isIn(stack) && player.isShiftKeyDown() && panel.getData(Switchgear.DIN_RAIL) && isEmpty(panel)) {
            if (!level.isClientSide()) {
                set(panel, false);
                if (!player.isCreative())
                    player.getInventory().placeItemBackInInventory(Switchgear.DIN_RAIL_ITEM.toStack());
                IWrenchable.playRemoveSound(level, pos);
            }
            event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
            event.setCanceled(true);
        }
    }

    /** Painted panels are new blocks, whose block entities know nothing. */
    private static void keepWhilePainting(ServerLevel level, BlockPos pos, BlockState state) {
        java.util.Map<BlockPos, Integer> ducts = new java.util.HashMap<>();
        List<BlockPos> rails = new ArrayList<>();
        for (int y = -16; y <= 16; y++)
            if (level.getBlockEntity(pos.above(y)) instanceof ElectricalPanelBlockEntity panel && com.switchgear.duct.PanelDucts.get(panel) != 0)
                ducts.put(pos.above(y), com.switchgear.duct.PanelDucts.get(panel));
        for (int y = -16; y <= 16; y++)
            if (level.getBlockEntity(pos.above(y)) instanceof ElectricalPanelBlockEntity panel && panel.getData(Switchgear.DIN_RAIL))
                rails.add(pos.above(y));
        if (!rails.isEmpty() || !ducts.isEmpty())
            level.getServer().tell(new net.minecraft.server.TickTask(level.getServer().getTickCount(), () -> {
                ducts.forEach((at, bits) -> {
                    if (level.getBlockEntity(at) instanceof ElectricalPanelBlockEntity panel && com.switchgear.duct.PanelDucts.get(panel) == 0)
                        com.switchgear.duct.PanelDucts.set(panel, bits);
                });
                for (BlockPos rail : rails)
                    if (level.getBlockEntity(rail) instanceof ElectricalPanelBlockEntity panel && !panel.getData(Switchgear.DIN_RAIL))
                        set(panel, true);
            }));
    }

    public static void onDrops(BlockDropsEvent event) {
        if (event.getBlockEntity() instanceof ElectricalPanelBlockEntity panel && panel.getData(Switchgear.DIN_RAIL)
                && !(event.getBreaker() instanceof Player player && player.isCreative())) {
            BlockPos pos = event.getPos();
            event.getDrops().add(new ItemEntity(Objects.requireNonNull(event.getLevel()), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    Switchgear.DIN_RAIL_ITEM.toStack()));
        }
    }
}