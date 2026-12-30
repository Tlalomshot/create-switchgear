package com.switchgear.plc;

import com.switchgear.Switchgear;
import com.switchgear.client.PlcScreen;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.PanelVisuals;
import com.switchgear.device.Pole;
import com.switchgear.device.RmsMeter;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;

/** Programmable controller for 24 to 240 V. The outputs switch L+ through. */
public class PlcDevice extends PanelDevice {
    public static final int L = 3;
    public static final int M = 7;
    public static final int[] INPUTS = {2, 1, 0};
    public static final int[] OUTPUTS = {6, 5, 4};
    public static final String EXAMPLE = "# I1: START, I2: STOP\nQ1 = (I1 OR Q1) AND I2\n";

    private static final int MAX_MODULES = (PlcProgram.INPUTS - PlcProgram.OWN) / 3;

    /** What an operator panel is told about it. 0 means that there is no PLC. */
    public static final int PANEL_NO_POWER = 1;
    public static final int PANEL_ERROR = 2;
    public static final int PANEL_RUN = 3;
    private static final int PANEL_LINES = 4;
    /** [ticks] that a key of an operator panel stays pressed */
    private static final int KEY_TICKS = 10;

    private final int[] keys = new int[PlcProgram.KEYS];
    private final RmsMeter supply = new RmsMeter();
    private final RmsMeter[] inputs = {new RmsMeter(), new RmsMeter(), new RmsMeter()};
    private final Pole[] outputs = {new Pole(L, 6), new Pole(L, 5), new Pole(L, 4)};
    private final PlcProgram.State state = new PlcProgram.State();
    public String source = EXAMPLE;
    /** Null if it does not compile. */
    private PlcProgram program;
    private PlcException error;
    public boolean powered;
    /** How many expansion modules it has. */
    public int modules;

    public PlcDevice(PanelAttachmentType type) {
        super(type, "plc", new String[]{"i3", "i2", "i1", "l_plus", "q3", "q2", "q1", "m"}, new int[0], new int[0], 1);
        compile();
    }

    public void setSource(String text) {
        source = text;
        compile();
        markChanged();
    }

    private void compile() {
        try {
            program = PlcProgram.compile(source);
            error = null;
        } catch (PlcException e) {
            program = null;
            error = e;
        }
    }

    public boolean input(int index) {
        return state.inputs[index];
    }

    public boolean output(int index) {
        return state.outputs[index];
    }

    /** For a player who has the window of the program open. */
    List<Integer> live() {
        return state.live();
    }

    /** A key of an operator panel. @return whether the program uses it */
    public boolean press(int key) {
        if (!powered || program == null || (program.usedKeys >> key & 1) == 0)
            return false;
        keys[key] = KEY_TICKS;
        return true;
    }

    private static int bits(boolean[] values) {
        int bits = 0;
        for (int i = 0; i < values.length; i++)
            bits |= values[i] ? 1 << i : 0;
        return bits;
    }

    /** Everything that an operator panel shows. */
    public CompoundTag panel() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Status", program == null ? PANEL_ERROR : powered ? PANEL_RUN : PANEL_NO_POWER);
        if (program == null || !powered)
            return tag;
        tag.putInt("Inputs", bits(state.inputs));
        tag.putInt("Outputs", bits(state.outputs));
        tag.putInt("Modules", modules);
        tag.putInt("Keys", program.usedKeys);
        tag.putInt("Pressed", bits(state.keys));
        for (int i = 0; i < PlcProgram.KEYS; i++)
            tag.putString("Key" + i, program.keyNames[i] != null ? program.keyNames[i] : "H" + (i + 1));
        int lines = 0;
        for (int i = 0; i < PlcProgram.MARKERS && lines < PANEL_LINES; i++)
            if (program.counterLimits[i] > 0) {
                tag.putString("Line" + lines, (program.counterNames[i] != null ? program.counterNames[i] : "C" + (i + 1)) + " " + state.counts[i] + "/" + program.counterLimits[i]);
                tag.putBoolean("Done" + lines++, state.counters[i]);
            }
        for (int i = 0; i < PlcProgram.MARKERS && lines < PANEL_LINES; i++)
            if (program.timerLimits[i] > 0) {
                tag.putString("Line" + lines, "T" + (i + 1) + " " + state.ticks[i] / 20 + "/" + Math.round(program.timerLimits[i] / 2f) / 10f + " s");
                tag.putBoolean("Done" + lines++, state.timers[i]);
            }
        tag.putInt("Lines", lines);
        return tag;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        bridges.bridge(nodes[L], nodes[M], ElectricalProperties.resistor(10_000));
        for (int input : INPUTS)
            bridges.bridge(nodes[input], nodes[M], ElectricalProperties.resistor(20_000));
        for (Pole output : outputs)
            output.connect(this, bridges, 0.01);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        supply.add(results.getVoltageAt(nodes[L], nodes[M]));
        boolean on = com.switchgear.device.ControlVoltage.isOn(supply.get());
        if (on != powered) {
            powered = on;
            markChanged();
        }
        for (int i = 0; i < 3; i++) {
            inputs[i].add(results.getVoltageAt(nodes[INPUTS[i]], nodes[M]));
            boolean value = powered && com.switchgear.device.ControlVoltage.isOn(inputs[i].get(), Math.max(10, supply.get() * 0.5));
            if (value != state.inputs[i]) {
                state.inputs[i] = value;
                markChanged();
            }
        }

        List<PlcExpansionDevice> chain = new ArrayList<>();
        for (PlcExpansionDevice module = PlcExpansionDevice.next(this); module != null && chain.size() < MAX_MODULES && !chain.contains(module)
                && module.claim(pos, chain.size() + 1); module = PlcExpansionDevice.next(module))
            chain.add(module);
        if (chain.size() != modules) {
            modules = chain.size();
            markChanged();
        }
        for (int i = PlcProgram.OWN; i < PlcProgram.INPUTS; i++)
            state.inputs[i] = i / 3 <= modules && chain.get(i / 3 - 1).inputs[i % 3];

        for (int i = 0; i < keys.length; i++)
            state.keys[i] = keys[i] > 0 && keys[i]-- > 0;
        boolean[] before = state.outputs.clone();
        if (powered && program != null)
            program.run(state);
        else
            state.unpack(new PlcProgram.State().pack()); // a cold start, like the real thing
        for (int i = 0; i < 3 * modules; i++)
            chain.get(i / 3).command(i % 3, state.outputs[PlcProgram.OWN + i]);
        for (int i = 0; i < 3; i++) {
            if (before[i] != state.outputs[i]) {
                markChanged();
                play((state.outputs[i] ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.25f, 1.8f);
            }
            outputs[i].measure(this, results);
            outputs[i].set(this, state.outputs[i]);
        }
        sync(supply.get());
    }

    @Override
    protected boolean onClientClick(ItemStack stack, double x, double y) {
        PlcScreen.open(this);
        return true;
    }

    @Override
    public void onInserted(ItemStack stack, Player player, InteractionHand hand, BlockHitResult hitResult) {
        super.onInserted(stack, player, hand, hitResult);
        String saved = stack.get(Switchgear.PLC_PROGRAM.get());
        if (saved != null)
            setSource(saved);
    }

    @Override
    public List<ItemStack> getDrops() {
        List<ItemStack> drops = new ArrayList<>(super.getDrops());
        if (!source.equals(EXAMPLE))
            drops.getFirst().set(Switchgear.PLC_PROGRAM.get(), source);
        return drops;
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putString("Program", source);
        tag.putBoolean("Powered", powered);
        tag.putInt("Modules", modules);
        tag.putIntArray("State", state.pack());
        tag.put("Supply", supply.write());
        for (int i = 0; i < 3; i++) {
            tag.putBoolean("Input" + i, state.inputs[i]);
            tag.put("Meter" + i, inputs[i].write());
            outputs[i].write(tag, "Output" + i);
        }
    }

    @Override
    protected void load(CompoundTag tag) {
        String text = tag.contains("Program") ? tag.getString("Program") : EXAMPLE;
        if (!text.equals(source)) {
            source = text;
            compile();
        }
        powered = tag.getBoolean("Powered");
        modules = tag.getInt("Modules");
        state.unpack(tag.getIntArray("State"));
        supply.read(tag.getCompound("Supply"));
        for (int i = 0; i < 3; i++) {
            state.inputs[i] = tag.getBoolean("Input" + i);
            inputs[i].read(tag.getCompound("Meter" + i));
            outputs[i].read(tag, "Output" + i);
        }
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("screen", 8, 9.7);
        v.text(error != null ? "HATA " + error.line : powered ? "RUN" : "PLC", 8, 10.4, 1.4,
                error != null ? 0xffff7060 : powered ? 0xff9cf5a4 : 0xff5f8a86, 0.05);
        for (int i = 0; i < 3; i++) {
            v.part(input(i) ? "lamp_green" : "lamp_off", 11.9 - i * 1.5, 6.9);
            v.part(output(i) ? "lamp_red" : "lamp_off", 7.1 - i * 1.5, 6.9);
        }
    }

    @Override
    protected void describe(List<Component> tooltip) {
        if (error != null)
            addLine(tooltip, "state", error.describe().copy().withStyle(ChatFormatting.RED));
        else
            addState(tooltip, powered ? "running" : "no_power", powered ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        if (com.switchgear.device.ControlVoltage.isTooHigh(shown[0]))
            addLine(tooltip, "supply", com.switchgear.device.ControlVoltage.warning());
        addBits(tooltip, "plc_inputs", java.util.Arrays.copyOf(state.inputs, PlcProgram.OWN), 0);
        addBits(tooltip, "plc_outputs", java.util.Arrays.copyOf(state.outputs, PlcProgram.OWN), 0);
        addValue(tooltip, "supply", Math.round(shown[0]) + "V");
        if (modules > 0)
            addValue(tooltip, "plc_modules", Integer.toString(modules));
        addHint(tooltip, "plc_hint");
    }

    /** @param first number of the one before the first bit */
    static void addBits(List<Component> tooltip, String key, boolean[] bits, int first) {
        Component text = Component.empty();
        for (int i = 0; i < bits.length; i++)
            text = text.copy().append(Component.literal((first + i + 1) + " ").withStyle(bits[i] ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
        addLine(tooltip, key, text);
    }
}