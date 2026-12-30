package com.switchgear.device;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.rail.HalfHeightType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

/** Six terminals, or a busbar, in half the height of a panel. */
public class SlimConnectorDevice extends PanelDevice {
    public static final String TERMINALS = "terminal_block_slim", BUSBAR = "busbar_slim";
    /** From right to left, in pixels */
    public static final int[] COLUMNS = {3, 5, 7, 9, 11, 13};
    private static final double RESISTANCE = 0.0005;

    private final boolean bar;

    public SlimConnectorDevice(PanelAttachmentType type, boolean bar) {
        super(type, bar ? BUSBAR : TERMINALS, bar ? names("bar", "bar", "bar", "bar", "bar", "bar") : names("k6", "k5", "k4", "k3", "k2", "k1"),
                bar ? new int[]{2} : new int[0], bar ? new int[]{0} : new int[0], 0);
        this.bar = bar;
    }

    private static String[] names(String... row) {
        String[] both = java.util.Arrays.copyOf(row, row.length * 2);
        System.arraycopy(row, 0, both, row.length, row.length);
        return both;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        ElectricalProperties copper = ElectricalProperties.resistor(RESISTANCE);
        for (int i = bar ? 1 : 0; i < (bar ? nodes.length : COLUMNS.length); i++)
            bridges.bridge(nodes[bar ? 0 : i], nodes[bar ? i : i + COLUMNS.length], copper);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        sync();
    }

    @Override
    public int combTerminal(int bar) {
        return -1;
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return 2 / 16f;
    }

    /** Blue for N, green for PE */
    @Override
    protected int settingAt(double x, double y) {
        return bar ? 0 : -1;
    }

    @Override
    protected String settingName(int setting) {
        return "busbar_color";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.translatable("switchgear.busbar." + (choice == 0 ? "n" : "pe"));
    }

    @Override
    protected Component describeSetting(int setting) {
        return choiceText(setting, settings[setting]);
    }

    @Override
    protected void save(CompoundTag tag) {
    }

    @Override
    protected void load(CompoundTag tag) {
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void transformPose(PoseStack ms, ElectricalPanelBlockEntity be) {
        HalfHeightType.place(this, ms, be);
    }

    @Override
    public void draw(PanelVisuals v) {
        if (bar)
            v.part(settings[0] == 0 ? "busbar_slim_n" : "busbar_slim_pe", 8, 8);
        else
            for (int i = 0; i < COLUMNS.length; i++)
                // The plates are further back than the front of the big devices.
                v.text(Integer.toString(i + 1), COLUMNS[COLUMNS.length - 1 - i], 8.55, 1.1, 0xff26282b, -2.05);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        if (bar)
            addLine(tooltip, "busbar_color", choiceText(0, settings[0]).withStyle(settings[0] == 0 ? net.minecraft.ChatFormatting.BLUE : net.minecraft.ChatFormatting.GREEN));
        addHint(tooltip, bar ? "busbar_slim_hint" : "terminal_block_hint");
    }
}