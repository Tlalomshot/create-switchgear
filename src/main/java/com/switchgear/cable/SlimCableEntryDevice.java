package com.switchgear.cable;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.device.PanelVisuals;
import com.switchgear.rail.HalfHeightType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** The same in half the height: all five cores above, the cable below. */
public class SlimCableEntryDevice extends CableEntryDevice {
    public static final String ID = "cable_entry_slim";
    /** From right to left, in pixels */
    public static final int[] TOP = {4, 6, 8, 10, 12}, BOTTOM = {8};

    public SlimCableEntryDevice(PanelAttachmentType type) {
        super(type, ID, new String[]{"pe", "n", "l3", "l2", "l1", "cable"}, new int[]{4, 3, 2, 1, 0}, 5);
    }

    @Override
    public int combTerminal(int bar) {
        return -1;
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return id == cableNode().id() ? 2.5f / 16 : 2 / 16f;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void transformPose(PoseStack ms, ElectricalPanelBlockEntity be) {
        HalfHeightType.place(this, ms, be);
    }

    /** Everything is in its model. */
    @Override
    public void draw(PanelVisuals v) {
    }
}