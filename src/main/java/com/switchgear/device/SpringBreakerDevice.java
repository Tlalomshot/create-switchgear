package com.switchgear.device;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.switchgear.thermal.ThermalModel;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/**
 * The main breaker of a big cabinet. A spring closes its heavy contacts, and has to be charged before: with the handle,
 * or by a motor. On a short circuit it can wait for a moment, so that the breaker in front of the fault trips first.
 */
public class SpringBreakerDevice extends PanelDevice {
    public enum Kind {
        MANUAL("spring_breaker"), MOTOR("spring_breaker_motor");

        public final String id;

        Kind(String id) {
            this.id = id;
        }
    }

    public enum Trip {
        NONE, OVERLOAD, SHORT
    }

    public static final int[] AMPS = {200, 250, 320, 400, 500, 630, 800, 1000, 1250, 1600};
    /** The short circuit release, in multiples of the rated current. */
    public static final int[] MULTIPLES = {2, 3, 4, 6, 8, 10, 12};
    /** [ticks] that a short circuit has to last */
    public static final int[] DELAYS = {0, 2, 4, 6, 10, 20};
    public static final int CURRENT = 0;
    public static final int INSTANT = 1;
    public static final int DELAY = 2;
    /** Of the motor, only with that. */
    public static final int PLUS = 0;
    public static final int MINUS = 4;

    private static final double TRIP_HEAT = 1.3 * 1.3;
    private static final double CONTACT = 0.0001;
    /** [Ohm] What a resistance would have that heats the cabinet as much. The contacts of a real one are that good. */
    private static final double HEATING = 6e-6;
    private static final double MIN_VOLTS = 18;
    private static final double MAX_VOLTS = 36;
    /** [Ohm] 100 W at 24 V */
    private static final double MOTOR_LOAD = 5.76;
    private static final float STROKE = 0.2f;
    /** [ticks] between two strokes of the handle, and how long it stays down */
    private static final int STROKE_PAUSE = 7;
    private static final int STROKE_DOWN = 4;
    /** [ticks] */
    private static final float MOTOR_TIME = 60;

    public final Kind kind;
    public final Pole[] poles;
    private final ThermalModel[] strips = {new ThermalModel(), new ThermalModel(), new ThermalModel()};
    private final RmsMeter supply = new RmsMeter();
    public boolean closed;
    public Trip trip = Trip.NONE;
    /** 0 = released, 1 = ready to close */
    public float spring;
    private int shortTicks;
    private int strokeTicks;
    private int motorTicks;

    public SpringBreakerDevice(PanelAttachmentType type, Kind kind) {
        super(type, kind.id, kind == Kind.MANUAL ? BreakerDevice.NODES : new String[]{"motor_plus", "l3", "l2", "l1", "motor_minus", "t3", "t2", "t1"},
                new int[]{AMPS.length, MULTIPLES.length, DELAYS.length}, new int[]{5, 4, 2}, 4);
        this.kind = kind;
        poles = kind == Kind.MANUAL ? new Pole[]{new Pole(2, 5), new Pole(1, 4), new Pole(0, 3)} : new Pole[]{new Pole(3, 7), new Pole(2, 6), new Pole(1, 5)};
    }

    public int amps() {
        return AMPS[settings[CURRENT]];
    }

    public int instant() {
        return amps() * MULTIPLES[settings[INSTANT]];
    }

    /** The bars of the comb are too thin for it. */
    @Override
    public int combTerminal(int bar) {
        return -1;
    }

    private boolean motorRuns() {
        return kind == Kind.MOTOR && spring < 1 && supply.get() >= MIN_VOLTS && supply.get() <= MAX_VOLTS;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        for (Pole pole : poles)
            pole.connect(this, bridges, CONTACT);
        if (kind == Kind.MOTOR)
            bridges.bridge(nodes[PLUS], nodes[MINUS], ElectricalProperties.resistor(motorRuns() ? MOTOR_LOAD : 10_000));
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double strongest = 0;
        boolean overload = false;
        for (int i = 0; i < 3; i++) {
            poles[i].measure(this, results);
            // A short circuit is left to the other release, or the strips would trip it before its delay is over.
            strips[i].tick(poles[i].current() >= instant() ? amps() : poles[i].current(), amps());
            strongest = Math.max(strongest, poles[i].current());
            overload |= strips[i].heat() >= TRIP_HEAT;
        }
        // A single sample of an alternating current may be small, so it does not start again at once.
        shortTicks = strongest >= instant() ? shortTicks + 1 : Math.max(0, shortTicks - 1);
        if (closed && shortTicks > DELAYS[settings[DELAY]])
            open(Trip.SHORT);
        else if (closed && overload)
            open(Trip.OVERLOAD);
        for (Pole pole : poles)
            pole.set(this, closed);

        if (strokeTicks > 0 && --strokeTicks == STROKE_PAUSE - STROKE_DOWN)
            markChanged();
        if (kind == Kind.MOTOR) {
            supply.add(results.getVoltageAt(nodes[PLUS], nodes[MINUS]));
            if (motorRuns()) {
                if (motorTicks++ % 5 == 0)
                    play(CEESoundEvents.CONTACT_OPEN.get(), 0.25f, 0.6f);
                charge(1 / MOTOR_TIME);
            }
        }
        sync(poles[0].rms(), poles[1].rms(), poles[2].rms(), spring * 100);
    }

    private void charge(float amount) {
        spring = Math.min(1, spring + amount);
        if (spring > 0.999f) {
            spring = 1;
            markChanged();
            play(SoundEvents.CROSSBOW_LOADING_END.value(), 0.9f, 0.7f);
        }
    }

    private void open(Trip reason) {
        closed = false;
        trip = reason;
        shortTicks = 0;
        markChanged();
        play(CEESoundEvents.MCB_TRIP.get(), 1, 0.5f);
        play(SoundEvents.IRON_DOOR_CLOSE, 0.6f, 0.6f);
    }

    /** @return whether the spring was ready */
    public boolean close() {
        if (closed || spring < 1)
            return false;
        closed = true;
        trip = Trip.NONE;
        spring = 0;
        shortTicks = 0;
        markChanged();
        play(CEESoundEvents.MCB_CLOSE.get(), 1, 0.5f);
        play(SoundEvents.ANVIL_LAND, 0.35f, 0.8f);
        return true;
    }

    /** One movement of the handle. */
    public void stroke() {
        if (strokeTicks > 0 || spring >= 1)
            return;
        strokeTicks = STROKE_PAUSE;
        markChanged();
        play(SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), 0.7f, 0.5f + spring * 0.4f);
        charge(STROKE);
    }

    // ---- interaction

    @Override
    protected int settingAt(double x, double y) {
        return x > 6 || y > 9.7 ? -1 : y > 7.7 ? CURRENT : y > 5.8 ? INSTANT : DELAY;
    }

    @Override
    protected String settingName(int setting) {
        return setting == CURRENT ? "current" : setting == INSTANT ? "instant" : "trip_delay";
    }

    private static String seconds(int choice) {
        return number(DELAYS[choice] / 20d) + " s";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal(setting == CURRENT ? AMPS[choice] + " A" : setting == INSTANT ? MULTIPLES[choice] + "x" : seconds(choice));
    }

    @Override
    protected Component choiceDetail(int setting, int choice) {
        return setting == INSTANT ? Component.literal(amps() * MULTIPLES[choice] + " A") : null;
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.spring_breaker.setting", amps(), instant(), seconds(settings[DELAY]));
    }

    /** Held on the handle, the use key repeats. That moves it up and down until the spring is charged. */
    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        if (x > 11) {
            if (y > 9) {
                if (closed)
                    open(Trip.NONE);
            } else if (y > 6.6 && !closed && !close()) {
                play(CEESoundEvents.CONTACT_OPEN.get(), 0.4f, 1.6f);
                message(player, "spring_breaker.not_charged", ChatFormatting.GOLD);
            }
        } else if (x > 5.5) {
            boolean ready = spring >= 1;
            stroke();
            message(player, spring >= 1 ? "spring_breaker.charged" : "spring_breaker.charging", ready || spring >= 1 ? ChatFormatting.GREEN : ChatFormatting.YELLOW, Math.round(spring * 100));
        }
    }

    @Override
    protected double heatLoss() {
        double loss = 0;
        for (Pole pole : poles)
            loss += pole.rms() * pole.rms() * HEATING;
        return loss;
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Closed", closed);
        tag.putInt("Trip", trip.ordinal());
        tag.putFloat("Spring", spring);
        tag.putInt("Stroke", strokeTicks);
        tag.put("Supply", supply.write());
        for (int i = 0; i < 3; i++) {
            poles[i].write(tag, "Pole" + i);
            strips[i].write(tag, "Heat" + i);
        }
    }

    @Override
    protected void load(CompoundTag tag) {
        closed = tag.getBoolean("Closed");
        trip = Trip.values()[Mth.clamp(tag.getInt("Trip"), 0, Trip.values().length - 1)];
        spring = Mth.clamp(tag.getFloat("Spring"), 0, 1);
        strokeTicks = tag.getInt("Stroke");
        supply.read(tag.getCompound("Supply"));
        for (int i = 0; i < 3; i++) {
            poles[i].read(tag, "Pole" + i);
            strips[i].read(tag, "Heat" + i);
        }
    }

    // ---- looks

    /** 1 = the handle is pulled down */
    @Override
    public double animationTarget() {
        return strokeTicks > STROKE_PAUSE - STROKE_DOWN ? 1 : 0;
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("button_red", 12.5, 10.2);
        v.part("button_green", 12.5, 7.7);
        v.part(closed ? "window_green" : "window_red", 10.1, 8.4, -0.35, 0);
        v.text(closed ? "I" : "O", 10.1, 8.85, 0.9, 0xffffffff, 0.45);
        v.part(spring >= 1 ? "window_yellow" : "window_dark", 10.1, 7, -0.35, 0);
        v.text(spring >= 1 ? "OK" : Math.round(shown[3]) + "%", 10.1, 7.35, 0.7, spring >= 1 ? 0xff26282b : 0xffe9e9e9, 0.45);
        v.part("spring_handle", 8, 10.15 - 4.2 * v.animation());

        double strongest = Math.max(shown[0], Math.max(shown[1], shown[2]));
        v.text(trip == Trip.SHORT ? "S/C" : trip == Trip.OVERLOAD ? "O/L" : closed ? Math.round(strongest) + "A" : "OFF", 3.75, 11.3, 1.2,
                trip != Trip.NONE ? 0xffff7060 : closed ? 0xffffc040 : 0xff8a8a83, 0.4);
        v.part("button_gray", 3.75, 8.7);
        v.text(Integer.toString(amps()), 3.75, 9.05, 0.7, 0xffffffff, 0.6);
        v.part("button_yellow", 3.75, 6.8);
        v.text(MULTIPLES[settings[INSTANT]] + "x", 3.75, 7.2, 0.8, 0xff26282b, 0.6);
        v.part("button_blue", 3.75, 4.9);
        v.text(seconds(settings[DELAY]).replace(" ", ""), 3.75, 5.3, 0.8, 0xffffffff, 0.6);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        String state = trip != Trip.NONE ? "spring_breaker." + trip.name().toLowerCase(Locale.ROOT) : closed ? "on" : spring >= 1 ? "spring_breaker.ready" : "spring_breaker.released";
        addState(tooltip, state, trip != Trip.NONE ? ChatFormatting.RED : closed ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        System.arraycopy(shown, 0, shownCurrents, 0, 3);
        addCurrents(tooltip, amps());
        addValue(tooltip, "setting", amps() + "A, " + instant() + "A, " + seconds(settings[DELAY]));
        addValue(tooltip, "spring", "%" + Math.round(shown[3]));
        if (kind == Kind.MOTOR)
            addValue(tooltip, "spring_motor", Math.round(supply.get()) + "V");
    }
}
