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

/** Two of these fit next to each other on a rail, each with two terminals above and below. */
public class HalfWidthType extends PanelAttachmentType {
    public HalfWidthType(PanelAttachmentFactory factory, ItemLike item) {
        super(factory, item, PanelAttachmentMode.HALF_ONLY_VERTICAL);
    }

    /** Electro Energetics itself knows only two terminals in half a panel. */
    public static InWorldNode[] nodes(BlockPos pos, ElectricalPanelSlot slot) {
        int[] ids = switch (slot) {
            case HALF_LEFT -> new int[]{4, 6, 17, 19};
            // Only for what was saved when these devices still filled a panel. See PanelDevice#initialize.
            case FULL_SLOT -> new int[]{1, 5, 14, 18};
            default -> new int[]{0, 2, 13, 15};
        };
        InWorldNode[] nodes = new InWorldNode[ids.length];
        for (int i = 0; i < ids.length; i++)
            nodes[i] = new InWorldNode(ids[i], pos);
        return nodes;
    }

    @Override
    public PanelAttachment createNew(BlockPos pos, InWorldNode[] nodes, Level level, ElectricalPanelSlot slot, Direction panelFacing,
                                     HolderLookup.Provider registries) {
        return super.createNew(pos, nodes(pos, slot), level, slot, panelFacing, registries);
    }
}
