package com.switchgear.cable;

import com.switchgear.device.PanelDevice;
import com.switchgear.device.PanelVisuals;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.List;

/** Terminals where a five core cable enters a panel. */
public class CableEntryDevice extends PanelDevice implements CableEnd {
    public static final int[] CORE_NODES = {2, 1, 0, 5, 3};
    public static final int CABLE = 4;
    public static final int[] COLORS = {0xff7a4a22, 0xff1c1c1e, 0xff8d9298, 0xff2f6fd0, 0xff6fae2a};

    private final CableCores cables = new CableCores();
    private final RMSHolder[] volts = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};

    public CableEntryDevice(PanelAttachmentType type) {
        super(type, "cable_entry", new String[]{"l3", "l2", "l1", "pe", "cable", "n"}, new int[0], new int[0], 4);
    }

    @Override
    public InWorldNode cableNode() {
        return nodes[CABLE];
    }

    @Override
    public InWorldNode[] cores() {
        InWorldNode[] cores = new InWorldNode[CORES];
        for (int i = 0; i < CORES; i++)
            cores[i] = nodes[CORE_NODES[i]];
        return cores;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        cables.connect(this, (ServerLevel) level, bridges);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        cables.measure(this, (ServerLevel) level, results);
        for (int i = 0; i < 3; i++)
            volts[i].add(volts(results, CORE_NODES[i], CORE_NODES[3]));
        sync(volts[0].get(), volts[1].get(), volts[2].get(), cables.count());
    }

    @Override
    protected void save(CompoundTag tag) {
        for (int i = 0; i < 3; i++)
            volts[i].write(tag, "Volts" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        for (int i = 0; i < 3; i++)
            volts[i].read(tag, "Volts" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        for (int i = 0; i < CORES; i++)            v.part("core_" + i, 11.8 - i * 1.9, 8.3);
        v.part("gland", 8, 5.7);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addValue(tooltip, "cables", Long.toString(Math.round(shown[3])));
        for (int i = 0; i < 3; i++)
            addValue(tooltip, "voltage_" + (i + 1), Math.round(shown[i]) + "V");
        addHint(tooltip, "cable_hint");
    }
}