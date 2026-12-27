package com.switchgear.device;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.simibubi.create.AllSoundEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Slotted duct with four wires in it. Ducts in panels next to each other are joined, so nothing has to hang between them. */
public class CableDuctDevice extends PanelDevice {
    public static final int WIRES = 4;
    private static final double RESISTANCE = 0.0005;

    public boolean open;

    public CableDuctDevice(PanelAttachmentType type) {
        super(type, "cable_duct", new String[]{"duct_4", "duct_3", "duct_2", "duct_1", "duct_4", "duct_3", "duct_2", "duct_1"}, new int[0], new int[0], 3);
    }

    /** @return the terminal of a wire, 0 to 3 from left to right */
    public static int terminal(int wire, boolean top) {
        return 3 - wire + (top ? 0 : WIRES);
    }

    private CableDuctDevice next() {
        if (!(level instanceof ServerLevel server))
            return null;
        ElectricalPanelDevice panel = DevicesSavedData.load(server).getDevice(pos.relative(panelFacing.getCounterClockWise()), ElectricalPanelDevice.class);
        if (panel != null)
            for (PanelAttachment attachment : panel.attachments)
                if (attachment instanceof CableDuctDevice duct && duct.panelFacing == panelFacing)
                    return duct;
        return null;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        CableDuctDevice next = next();
        ElectricalProperties copper = ElectricalProperties.resistor(RESISTANCE);
        for (int i = 0; i < WIRES; i++) {
            bridges.bridge(nodes[i], nodes[i + WIRES], copper);
            if (next != null)
                bridges.bridge(nodes[i], next.nodes[i], copper);
        }
    }

    @Override
    public void postTick(SimulationResults results) {
        int last = terminal(3, true);
        sync(volts(results, terminal(0, true), last), volts(results, terminal(1, true), last), volts(results, terminal(2, true), last));
    }

    /** Takes the cover off or puts it back. */
    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        open = !open;
        markChanged();
        AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 0.4f, open ? 1.6f : 1.2f);
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Open", open);
    }

    @Override
    protected void load(CompoundTag tag) {
        open = tag.getBoolean("Open");
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part(open ? "duct_wires" : "duct_cover", 8, 8);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        for (int i = 0; i < 3; i++)
            addValue(tooltip, "duct_" + (i + 1), Math.round(shown[i]) + "V");
        addHint(tooltip, "duct_hint");
    }
}