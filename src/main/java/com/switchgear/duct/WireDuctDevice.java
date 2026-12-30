package com.switchgear.duct;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.PanelVisuals;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

/** The first ducts took the place of a device. Those that are still in a world move to the edge of their panel. */
public class WireDuctDevice extends PanelDevice {
    private boolean moving;

    public WireDuctDevice(PanelAttachmentType type) {
        super(type, "wire_duct", new String[0], new int[0], new int[0], 0);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
    }

    @Override
    public void postTick(SimulationResults results) {
        if (moving || !level.isLoaded(pos) || !(level instanceof ServerLevel server))
            return;
        moving = true;
        server.getServer().tell(new TickTask(server.getServer().getTickCount(), this::move));
    }

    private void move() {
        ElectricalPanelBlockEntity panel = PanelDucts.panel(level, pos);
        if (panel == null || panel.getAttachments()[slot.ordinal()] != this)
            return;
        panel.getAttachments()[slot.ordinal()] = null;
        panel.attachmentUpdate();
        Edge edge = switch (slot) {
            case HALF_LOWER -> Edge.BOTTOM;
            case HALF_LEFT -> Edge.LEFT;
            case HALF_RIGHT -> Edge.RIGHT;
            default -> Edge.TOP;
        };
        if (!PanelDucts.put(panel, edge))
            Block.popResource(level, pos.relative(panelFacing), defaultDroppedStack());
    }

    @Override
    protected void save(CompoundTag tag) {
    }

    @Override
    protected void load(CompoundTag tag) {
    }

    @Override
    public void draw(PanelVisuals visuals) {
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void render(ElectricalPanelBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
    }

    @Override
    protected void describe(List<Component> tooltip) {
    }
}