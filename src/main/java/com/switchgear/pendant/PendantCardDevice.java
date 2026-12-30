package com.switchgear.pendant;

import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.simibubi.create.AllSoundEvents;
import com.switchgear.Switchgear;
import com.switchgear.device.ControlVoltage;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.PanelVisuals;
import com.switchgear.device.Pole;
import com.switchgear.device.RmsMeter;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Four relays for the four buttons of a pendant. Each is closed as long as its button is held. The mushroom button opens all of them. */
public class PendantCardDevice extends PanelDevice {
    public static final String ID = "pendant_card";
    public static final int UP = 1, DOWN = 2, LEFT = 4, RIGHT = 8;
    public static final int OK = 0, COM = 1, M = 2, L = 3;
    /** Terminals of the relays, in the order of the bits */
    public static final int[] RELAYS = {7, 6, 5, 4};
    /** [ticks] without a word from a pendant until its buttons count as released */
    private static final int PATIENCE = 5;
    private static final String[] SIGNS = {"\u25b2", "\u25bc", "\u25c0", "\u25b6"};

    private record Report(int buttons, boolean stop, long time) {
    }

    private final RmsMeter supply = new RmsMeter();
    public final Pole[] contacts = {new Pole(COM, RELAYS[0]), new Pole(COM, RELAYS[1]), new Pole(COM, RELAYS[2]), new Pole(COM, RELAYS[3]), new Pole(COM, OK)};
    private final Map<BlockPos, Report> pendants = new HashMap<>();

    public boolean powered;
    public boolean stopped;
    /** Closed relays, as bits */
    public int closed;

    public PendantCardDevice(PanelAttachmentType type) {
        super(type, ID, new String[]{"pendant_ok", "pendant_com", "m", "l_plus", "pendant_right", "pendant_left", "pendant_down", "pendant_up"}, new int[0], new int[0], 1);
    }

    /** From a pendant, every tick. */
    public void report(BlockPos pendant, int buttons, boolean stop) {
        pendants.put(pendant.immutable(), new Report(buttons, stop, level.getGameTime()));
    }

    /** Its pendant is gone or belongs to another card now. */
    public void forget(BlockPos pendant) {
        pendants.remove(pendant);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridges.bridge(nodes[L], nodes[M], ElectricalProperties.resistor(5_000));
        for (Pole contact : contacts)
            contact.connect(this, bridges, 0.005);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        supply.add(results.getVoltageAt(nodes[L], nodes[M]));
        int before = closed;
        boolean wasPowered = powered, wasStopped = stopped;
        powered = ControlVoltage.isOn(supply.get());
        stopped = false;
        int buttons = 0;
        long now = level.getGameTime();
        for (Report report : pendants.values()) {
            // One that is not loaded can still have its mushroom button pushed in.
            stopped |= report.stop;
            if (Math.abs(now - report.time) <= PATIENCE)
                buttons |= report.buttons;
        }
        closed = powered && !stopped ? withoutOpposites(buttons) : 0;
        if (closed != before || powered != wasPowered || stopped != wasStopped)
            markChanged();
        for (int i = 0; i < contacts.length; i++) {
            contacts[i].measure(this, results);
            contacts[i].set(this, i < RELAYS.length ? (closed >> i & 1) != 0 : powered && !stopped);
        }
        sync(supply.get());
    }

    /** A motor must not get both directions at once. */
    public static int withoutOpposites(int buttons) {
        if ((buttons & (UP | DOWN)) == (UP | DOWN))
            buttons &= ~(UP | DOWN);
        if ((buttons & (LEFT | RIGHT)) == (LEFT | RIGHT))
            buttons &= ~(LEFT | RIGHT);
        return buttons;
    }

    @Override
    public ItemInteractionResult onInteract(ItemStack stack, Player player, InteractionHand hand, BlockHitResult hitResult) {
        boolean held = stack.is(Switchgear.PENDANT_REMOTE.get());
        if (!held && !stack.is(Switchgear.PENDANT_ITEM.get()))
            return super.onInteract(stack, player, hand, hitResult);
        if (level.isClientSide())
            return ItemInteractionResult.SUCCESS;
        if (held) {
            if (PendantBlockEntity.of(level, stack) instanceof PendantBlockEntity pendant)
                pendant.link(pos);
        } else {
            stack.set(Switchgear.PENDANT_CARD.get(), pos);
        }
        AllSoundEvents.CONFIRM.playOnServer(level, pos, 0.5f, 1.4f);
        message(player, "pendant.linked", ChatFormatting.GREEN);
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Powered", powered);
        tag.putBoolean("Stopped", stopped);
        tag.putInt("Closed", closed);
        tag.put("Supply", supply.write());
        tag.putLong("At", pos.asLong());
        tag.putLongArray("Stops", pendants.entrySet().stream().filter(e -> e.getValue().stop).mapToLong(e -> e.getKey().asLong()).toArray());
        for (int i = 0; i < contacts.length; i++)
            contacts[i].write(tag, "Contact" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        powered = tag.getBoolean("Powered");
        stopped = tag.getBoolean("Stopped");
        closed = tag.getInt("Closed");
        supply.read(tag.getCompound("Supply"));
        pendants.clear();
        // The pendants of a copy out of a schematic are not those of the original.
        for (long pendant : tag.contains("At") && tag.getLong("At") != pos.asLong() ? new long[0] : tag.getLongArray("Stops"))
            pendants.put(BlockPos.of(pendant), new Report(0, true, 0));
        for (int i = 0; i < contacts.length; i++)
            contacts[i].read(tag, "Contact" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        v.text("24V", 11.9, 10.95, 0.9, 0xff1c1c1e, 0.35);
        v.part(stopped ? "lamp_red" : powered ? "lamp_yellow" : "lamp_off", 3.6, 9.2);
        for (int i = 0; i < RELAYS.length; i++) {
            double x = 12.3 - 2.86 * i;
            boolean on = (closed >> i & 1) != 0;
            v.text(SIGNS[i], x, 7.7, 1.7, on ? 0xff18a030 : 0xff1c1c1e, 0.45);
        }
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, !powered ? "no_power" : stopped ? "pendant.stopped" : closed != 0 ? "pendant.pressed" : "ready", !powered ? ChatFormatting.GOLD : stopped ? ChatFormatting.RED : ChatFormatting.GREEN);
        if (ControlVoltage.isTooHigh(shown[0]))
            addLine(tooltip, "supply", ControlVoltage.warning());
        if (closed != 0) {
            StringBuilder signs = new StringBuilder();
            for (int i = 0; i < SIGNS.length; i++)
                if ((closed >> i & 1) != 0)
                    signs.append(SIGNS[i]);
            addValue(tooltip, "pendant_relays", signs.toString());
        }
        addHint(tooltip, "pendant_card_hint");
    }
}