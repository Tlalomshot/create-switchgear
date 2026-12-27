package com.switchgear.rail;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.content.electrical_panel.PanelAttachmentMode;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;

/** Three of these fit next to each other on a rail, each with one terminal above and one below. */
public class ThirdWidthType extends PanelAttachmentType {
    public ThirdWidthType(PanelAttachmentFactory factory, ItemLike item) {
        super(factory, item, PanelAttachmentMode.THIRD);
    }

    /** At the same height as those of the other devices on the rail. */
    private static InWorldNode[] nodes(BlockPos pos, ElectricalPanelSlot slot) {
        int column = slot == ElectricalPanelSlot.THIRD_LEFT ? 5 : slot == ElectricalPanelSlot.THIRD_CENTERED ? 3 : 1;
        return new InWorldNode[]{new InWorldNode(column, pos), new InWorldNode(column + 13, pos)};
    }

    @Override
    public PanelAttachment createNew(BlockPos pos, InWorldNode[] nodes, Level level, ElectricalPanelSlot slot, Direction panelFacing,
                                     HolderLookup.Provider registries) {
        return super.createNew(pos, nodes(pos, slot), level, slot, panelFacing, registries);
    }
}
