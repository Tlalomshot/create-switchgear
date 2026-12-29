package com.switchgear.device;

import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.switchgear.thermal.ThermalModel;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** A small bridge rectifier. Its direct voltage still has the waves of the input, there is nothing that smooths it. */
public class RectifierDevice extends PanelDevice {
    public static final int AC_2 = 0;
    public static final int AC_1 = 1;
    public static final int MINUS = 2;
    public static final int PLUS = 3;
    /** [A] */
    public static final double RATED_CURRENT = 25;
    private static final double TOO_HOT = 1.3 * 1.3;
    private static final double COOL = 0.6;
    /** [V] of the two diodes on the way */
    private static final double LOSS = 1.4;

    private DiodeBridge bridge = new DiodeBridge();
    private final ThermalModel heat = new ThermalModel();
    private final RmsMeter input = new RmsMeter();
    private double volts;
    private double amps;
    private boolean connected;
    public boolean overheated;

    public RectifierDevice(PanelAttachmentType type) {
        super(type, "bridge_rectifier", new String[]{"ac_2", "ac_1", "v_minus", "v_plus"}, new int[0], new int[0], 3);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        connected = !overheated;
        if (connected)
            bridge.connect(bridges, nodes[AC_1], nodes[AC_2], nodes[PLUS], nodes[MINUS]);
        else
            bridge = new DiodeBridge();
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        input.add(results.getVoltageAt(nodes[AC_1], nodes[AC_2]));
        // The effective value, because that is what the devices behind it go by.
        volts += (volts(results, PLUS, MINUS) - volts) * 0.3;
        amps += ((connected ? bridge.current() : 0) - amps) * 0.3;
        heat.tick(amps, RATED_CURRENT);
        if (overheated ? heat.heat() < COOL : heat.heat() > TOO_HOT) {
            overheated = !overheated;
            markChanged();
        }
        sync(input.get(), volts, amps);
    }

    @Override
    protected double heatLoss() {
        return LOSS * amps;
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.put("Input", input.write());
        tag.putDouble("Volts", volts);
        tag.putDouble("Amps", amps);
        tag.putBoolean("Overheated", overheated);
        heat.write(tag, "Heat");
    }

    @Override
    protected void load(CompoundTag tag) {
        input.read(tag.getCompound("Input"));
        volts = tag.getDouble("Volts");
        amps = tag.getDouble("Amps");
        overheated = tag.getBoolean("Overheated");
        heat.read(tag, "Heat");
    }

    @Override
    public void draw(PanelVisuals v) {
        // Nothing moves and nothing lights up on it.
    }

    @Override
    protected void describe(List<Component> tooltip) {
        if (overheated)
            addState(tooltip, "overheated", ChatFormatting.RED);
        addValue(tooltip, "input", Math.round(shown[0]) + "V AC");
        addValue(tooltip, "output", number(Math.round(shown[1] * 10) / 10d) + "V DC, " + number(Math.round(shown[2] * 10) / 10d) + " / " + Math.round(RATED_CURRENT) + "A");
    }
}