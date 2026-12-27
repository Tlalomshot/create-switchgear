package com.switchgear.device;

import net.minecraft.network.chat.MutableComponent;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.switchgear.door.DoorButton;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** The controls of the doors on a rail, for panels without a door. Those with three terminals are half a panel wide, the others a third. */
public class ControlDevice extends PanelDevice {
    /** [ticks] like on a door */
    private static final int PRESS_TICKS = 20;
    private static final double JUMPER = 0.001;

    public final DoorButton button;
    private final Pole[] poles;
    public boolean pressed;
    private int ticks;

    public ControlDevice(PanelAttachmentType type, DoorButton button) {
        super(type, button.turns() ? "rail_control_wide" : "rail_control", names(button),
                button.turns() ? new int[]{button.positions} : new int[0], button.turns() ? new int[]{button.firstPosition} : new int[0], 0);
        this.button = button;
        poles = button == DoorButton.SELECTOR ? new Pole[]{new Pole(1, 3), new Pole(0, 2)} : button.turns() ? new Pole[0] : new Pole[]{new Pole(0, 1)};
    }

    private static String[] names(DoorButton button) {
        return switch (button) {
            case SELECTOR -> new String[]{"selector_common", "selector_common", "selector_2", "selector_1"};
            case POTENTIOMETER -> new String[]{"pot_low", "pot_high", "pot_slider", "pot_slider"};
            default -> new String[]{"button_1", "button_2"};
        };
    }

    private int position() {
        return button.turns() ? settings[0] : 0;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        for (Pole pole : poles)
            pole.connect(this, bridges, JUMPER);
        if (button == DoorButton.SELECTOR)
            bridges.bridge(nodes[0], nodes[1], ElectricalProperties.resistor(JUMPER));
        if (button == DoorButton.POTENTIOMETER) {
            bridges.bridge(nodes[2], nodes[3], ElectricalProperties.resistor(JUMPER));
            bridges.bridge(nodes[1], nodes[3], ElectricalProperties.resistor(DoorButton.track(position(), true)));
            bridges.bridge(nodes[0], nodes[2], ElectricalProperties.resistor(DoorButton.track(position(), false)));
        }
    }

    @Override
    public void postTick(SimulationResults results) {
        if (pressed && !button.latching && --ticks <= 0) {
            pressed = false;
            markChanged();
            play(CEESoundEvents.CONTACT_OPEN.get(), 0.3f, 1.8f);
        }
        for (int i = 0; i < poles.length; i++) {
            poles[i].measure(this, results);
            poles[i].set(this, i == 0 ? button.closed(pressed, position()) : button.secondClosed(position()));
        }
        sync();
    }

    @Override
    protected int settingAt(double x, double y) {
        return button.turns() ? 0 : -1;
    }

    @Override
    protected String settingName(int setting) {
        return button.turns() ? "position" : null;
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal(button.describe(choice));
    }

    @Override
    protected Component sliderTitle(int setting) {
        return Component.translatable("item.switchgear." + button.id);
    }

    /** A selector is a switch, so a short click turns it to the side that was clicked. */
    @Override
    protected int clickedChoice(Player player, int setting, double x) {
        // Seen from the front, x grows to the left.
        return button != DoorButton.SELECTOR ? position() : button.turned(position(), x < slot.center.x * 16, player.isShiftKeyDown());
    }

    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        pressed = !button.latching || !pressed;
        ticks = PRESS_TICKS;
        markChanged();
        play(CEESoundEvents.CONTACT_CLOSE.get(), 0.5f, 1.5f);
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("item.switchgear." + button.id).append(": " + button.describe(position()));
    }

    /** Without the position, so that they stack and also fit a door. */
    @Override
    public List<ItemStack> getDrops() {
        return List.of(defaultDroppedStack());
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Pressed", pressed);
        for (int i = 0; i < poles.length; i++)
            poles[i].write(tag, "Pole" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        pressed = tag.getBoolean("Pressed");
        ticks = PRESS_TICKS;
        for (int i = 0; i < poles.length; i++)
            poles[i].read(tag, "Pole" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        double x = button.turns() ? 5 : 4;
        v.part("base_" + button.id, x, 8);
        v.part("head_" + button.id, x, 8, pressed ? 0.3 : 0, button.degrees(position()));
    }

    @Override
    protected void describe(List<Component> tooltip) {
        if (button.turns()) {
            addValue(tooltip, "position", button.describe(position()));
            addHint(tooltip, button == DoorButton.SELECTOR ? "selector_hint" : "potentiometer_hint");
        } else {
            boolean closed = button.closed(pressed, 0);
            addLine(tooltip, "state", Component.translatable("switchgear.goggles.state." + (closed ? "closed" : "open"))
                    .withStyle(closed ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        }
    }
}
