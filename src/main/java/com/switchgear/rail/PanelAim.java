package com.switchgear.rail;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.switchgear.ThreePoleAttachment;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Finds the device a player aims at. The panel notices a click only where the line of sight ends, on the plate behind the devices.
 * Seen from the side that is another place than the button in front of it: next to the slot, or even on the next panel.
 */
public class PanelAim {
    /** Half of a panel around its middle, without the frame. */
    private static final double MARGIN = 2 / 16d;

    private static Vec3 toModel(Vec3 global, BlockPos pos, Direction facing) {
        return VecHelper.rotateCentered(global.subtract(Vec3.atLowerCornerOf(pos)), facing.toYRot() + 180, Direction.Axis.Y);
    }

    private static PanelAttachment at(Level level, BlockPos pos, double x, double y, double margin) {
        if (x < margin || x > 1 - margin || y < margin || y > 1 - margin || !(level.getBlockEntity(pos) instanceof ElectricalPanelBlockEntity panel))
            return null;
        for (PanelAttachment attachment : panel.getAttachments())
            if (attachment != null && attachment.slot.shape.minX <= x && attachment.slot.shape.maxX >= x
                    && attachment.slot.shape.minY <= y && attachment.slot.shape.maxY >= y)
                return attachment;
        return null;
    }

    /** Runs before the panel itself sees the click. */
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ElectricalPanelBlock) || event.getHitVec().getDirection() != state.getValue(ElectricalPanelBlock.FACING)
                || ThreePoleAttachment.isPanelTool(stack) || stack.getItem() instanceof DyeItem || stack.is(Items.NAME_TAG)
                || player.isSecondaryUseActive() && !stack.isEmpty())
            return;
        Direction facing = state.getValue(ElectricalPanelBlock.FACING);
        Vec3 hit = toModel(event.getHitVec().getLocation(), pos, facing);
        Vec3 eye = toModel(player.getEyePosition(), pos, facing);
        if (eye.z >= ThreePoleAttachment.BUTTONS || hit.z <= ThreePoleAttachment.BUTTONS)
            return;
        Vec3 front = eye.lerp(hit, (ThreePoleAttachment.BUTTONS - eye.z) / (hit.z - eye.z));

        // Seen from the front, x grows to the left, which is clockwise from where the panel looks.
        int left = (int) Math.floor(front.x), up = (int) Math.floor(front.y);
        if (Math.abs(left) > 1 || Math.abs(up) > 1)
            return;
        BlockPos aimed = pos.relative(facing.getClockWise(), left).above(up);
        BlockState aimedState = level.getBlockState(aimed);
        if (!(aimedState.getBlock() instanceof ElectricalPanelBlock) || aimedState.getValue(ElectricalPanelBlock.FACING) != facing)
            return;
        PanelAttachment device = at(level, aimed, front.x - left, front.y - up, MARGIN);
        if (!(device instanceof ThreePoleAttachment) || device == at(level, pos, hit.x, hit.y, MARGIN + 0.01))
            return;
        ItemInteractionResult result = device.onInteract(stack, player, event.getHand(), event.getHitVec());
        if (result == null || !result.consumesAction())
            return;
        if (!level.isClientSide() && level.getBlockEntity(aimed) instanceof ElectricalPanelBlockEntity panel)
            panel.sendData();
        event.setCancellationResult(result.result());
        event.setCanceled(true);
    }
}
