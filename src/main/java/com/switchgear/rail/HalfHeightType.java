package com.switchgear.rail;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.compat.Cee;
import dev.engine_room.flywheel.lib.transform.TransformStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;

/** Two of these fit above each other, each on a rail of its own. */
public class HalfHeightType extends PanelAttachmentType {
    /** [blocks] of a rail from the middle of the panel */
    public static final double OFFSET = 3.5 / 16;

    private final int[] top;
    private final int[] bottom;

    /** @param top and bottom the terminals from right to left, in pixels */
    public HalfHeightType(PanelAttachmentFactory factory, ItemLike item, int[] top, int[] bottom) {
        super(factory, item, Cee.half(true));
        this.top = top;
        this.bottom = bottom;
    }

    /** The panel has a grid of possible terminals, 1.5 pixels above every whole one. */
    private static int node(int x, int row) {
        return 30 + row * 20 + x - 3;
    }

    private InWorldNode[] nodes(BlockPos pos, ElectricalPanelSlot slot) {
        boolean upper = slot == ElectricalPanelSlot.HALF_UPPER;
        InWorldNode[] nodes = new InWorldNode[top.length + bottom.length];
        for (int i = 0; i < nodes.length; i++)
            nodes[i] = new InWorldNode(i < top.length ? node(top[i], upper ? 12 : 5) : node(bottom[i - top.length], upper ? 8 : 1), pos);
        return nodes;
    }

    @Override
    public PanelAttachment createNew(BlockPos pos, InWorldNode[] nodes, Level level, ElectricalPanelSlot slot, Direction panelFacing,
                                     HolderLookup.Provider registries) {
        return super.createNew(pos, nodes(pos, slot), level, slot, panelFacing, registries);
    }

    /** Electro Energetics turns what is in such a slot, these are made for it. */
    public static void place(PanelAttachment device, PoseStack ms, ElectricalPanelBlockEntity be) {
        TransformStack.of(ms).rotateYCenteredDegrees(180 - be.getBlockState().getValue(ElectricalPanelBlock.FACING).toYRot())
                .translateY((float) (device.slot == ElectricalPanelSlot.HALF_UPPER ? OFFSET : -OFFSET));
    }

    /** @return whether a panel needs two rails */
    public static boolean isIn(ElectricalPanelBlockEntity panel) {
        for (PanelAttachment attachment : panel.getAttachments())
            if (attachment instanceof com.switchgear.ThreePoleAttachment && attachment.slot.isHorizontal)
                return true;
        return false;
    }
}