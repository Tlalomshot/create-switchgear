package com.switchgear.variant;

import com.switchgear.Switchgear;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.device.CapacitorDevice;
import com.switchgear.device.LineReactorDevice;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.ShuntReactorDevice;
import com.switchgear.device.SpringBreakerDevice;
import com.switchgear.device.ThreePhaseTransformerDevice;
import com.switchgear.device.TransformerPanelDevice;
import com.switchgear.door.FanKind;
import com.switchgear.motor.MotorKind;
import com.switchgear.rcd.RcdType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Items that only differ in their rating. They cost the same, because only one of them can be crafted. That one is also
 * the only one in the creative tab. Alt and a right click turn the item in the hand into another one of its family,
 * with the settings and the name that it has.
 */
public enum Variants {
    CONTACTOR("contactor_25a") {
        @Override
        void fill() {
            contactors(false);
        }
    },
    BIG_CONTACTOR("contactor_185a") {
        @Override
        void fill() {
            contactors(true);
        }
    },
    TRANSFORMER("transformer_380_24") {
        @Override
        void fill() {
            Stream.of(TransformerPanelDevice.Kind.values()).filter(kind -> !Switchgear.RETIRED.contains(kind.id))
                    .sorted(Comparator.<TransformerPanelDevice.Kind>comparingInt(kind -> kind.primary).thenComparingInt(kind -> kind.secondary))
                    .forEach(kind -> add(Switchgear.DEVICES.get(kind.id).get(), kind.primary + "/" + kind.secondary));
        }
    },
    SPRING_BREAKER("spring_breaker") {
        @Override
        void fill() {
            for (SpringBreakerDevice.Kind kind : SpringBreakerDevice.Kind.values())
                add(Switchgear.DEVICES.get(kind.id).get(), Component.translatable("switchgear.variant." + kind.id));
        }
    },
    GRAY_MOTOR("three_phase_motor_5kw") {
        @Override
        void fill() {
            motors(MotorKind.Paint.GRAY);
        }
    },
    BLUE_MOTOR("three_phase_motor") {
        @Override
        void fill() {
            motors(MotorKind.Paint.BLUE);
        }
    },
    GREEN_MOTOR("three_phase_motor_20kw") {
        @Override
        void fill() {
            motors(MotorKind.Paint.GREEN);
        }
    },
    RED_MOTOR("three_phase_motor_690v_55kw") {
        @Override
        void fill() {
            motors(MotorKind.Paint.RED);
        }
    },
    ORANGE_MOTOR("single_phase_motor") {
        @Override
        void fill() {
            motors(MotorKind.Paint.ORANGE);
        }
    },
    YELLOW_MOTOR("three_phase_slip_ring_motor_50kw") {
        @Override
        void fill() {
            motors(MotorKind.Paint.YELLOW);
        }
    },
    TEAL_MOTOR("three_phase_synchronous_motor_50kw") {
        @Override
        void fill() {
            motors(MotorKind.Paint.TEAL);
        }
    },
    CIRCUIT_BREAKER("breaker_3p") {
        @Override
        void fill() {
            String[] ids = {"mcb_1p", "mcb_2p", "breaker_3p", "mcb_4p"};
            for (int i = 0; i < ids.length; i++)
                add(Switchgear.DEVICES.get(ids[i]).get(), i + 1 + "P");
        }
    },
    RESIDUAL_CURRENT("rcd_30ma") {
        @Override
        void fill() {
            for (RcdType type : RcdType.values())
                add(Switchgear.RCDS.get(type).get(), type.milliamps + " mA");
        }
    },
    FUSE_LINK("fuse_link_63a") {
        @Override
        void fill() {
            Switchgear.FUSE_LINKS.forEach((amps, item) -> add(item.get(), amps + " A"));
        }
    },
    THREE_PHASE_TRANSFORMER("transformer_3p_400_690_dry") {
        @Override
        void fill() {
            for (ThreePhaseTransformerDevice.Kind kind : ThreePhaseTransformerDevice.Kind.values())
                add(Switchgear.DEVICES.get(kind.id).get(), kind.watts / 1000 + " kVA");
        }
    },
    CAPACITOR("capacitor_5kvar") {
        @Override
        void fill() {
            for (CapacitorDevice.Kind kind : CapacitorDevice.Kind.values())
            {
                add(Switchgear.DEVICES.get(kind.id).get(), kilo(kind.vars) + " kVAr");
                if (kind.detuned())
                    note("detuned");
            }
        }
    },
    SHUNT_REACTOR("shunt_reactor_5kvar") {
        @Override
        void fill() {
            for (ShuntReactorDevice.Kind kind : ShuntReactorDevice.Kind.values())
                add(Switchgear.DEVICES.get(kind.id).get(), kilo(kind.vars) + " kVAr");
        }
    },
    LINE_REACTOR("line_reactor_120a") {
        @Override
        void fill() {
            for (LineReactorDevice.Kind kind : LineReactorDevice.Kind.values())
                add(Switchgear.DEVICES.get(kind.id).get(), kind.amps + " A");
        }
    },
    INDUCTION_HEATER("induction_heater") {
        @Override
        void fill() {
            for (com.switchgear.heater.HeaterKind kind : com.switchgear.heater.HeaterKind.values()) {
                add(Switchgear.HEATERS.get(kind).get().asItem(), kind.threePhase() ? "400 V" : "230 V");
                note(kind.threePhase() ? "superheated" : "heated");
            }
        }
    },
    FAN("fan_dc_24v") {
        @Override
        void fill() {
            fans(false);
        }
    },
    STRONG_FAN("strong_fan_dc_24v") {
        @Override
        void fill() {
            fans(true);
        }
    };

    /** Id of the one that is crafted. */
    public final String shown;
    private final List<Item> items = new ArrayList<>();
    private final List<Component> names = new ArrayList<>();
    private final Map<Integer, Component> notes = new HashMap<>();

    Variants(String shown) {
        this.shown = shown;
    }

    abstract void fill();

    void contactors(boolean big) {
        for (ContactorSize size : ContactorSize.values())
            if (size.isBig() == big)
                add(Switchgear.CONTACTORS.get(size).get(), size.amps + " A");
    }

    void fans(boolean strong) {
        for (FanKind kind : FanKind.values())
            if (kind.strong == strong && !kind.retired())
                add(Switchgear.FANS.get(kind).get(), kind.volts + (kind.dc ? " V DC" : " V AC"));
    }

    /** By their color, because that is what one sees. Those with a brake or two speeds come last. */
    void motors(MotorKind.Paint paint) {
        Stream.of(MotorKind.values()).filter(kind -> kind.paint() == paint)
                .sorted(Comparator.<MotorKind>comparingInt(kind -> kind.isTwoSpeed() ? 2 : kind.hasBrake() ? 1 : 0).thenComparingInt(kind -> kind.watts))
                .forEach(kind -> {
                    add(Switchgear.MOTORS.get(kind).get().asItem(), kilo(kind.watts) + " kW");
                    if (kind.isTwoSpeed() || kind.hasBrake())
                        note(kind.isTwoSpeed() ? "two_speeds" : "brake");
                });
    }

    private static String kilo(int value) {
        return PanelDevice.number(value / 1000d);
    }

    void add(Item item, String name) {
        add(item, Component.literal(name));
    }

    void add(Item item, Component name) {
        items.add(item);
        names.add(name);
    }

    /** For the last one that was added. */
    void note(String key) {
        notes.put(items.size() - 1, Component.translatable("switchgear.variant." + key));
    }

    /** From the lowest to the highest rating. */
    public synchronized List<Item> items() {
        if (items.isEmpty())
            fill();
        return items;
    }

    /** @return the family of an item, or null */
    public static Variants of(Item item) {
        for (Variants family : values())
            if (family.items().contains(item))
                return family;
        return null;
    }

    /** @return whether an item is left out of the creative tab, because another one stands for it */
    public static boolean isHidden(Item item) {
        if (Switchgear.isRetired(item))
            return true;
        Variants family = of(item);
        return family != null && !net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath().equals(family.shown);
    }

    public Component title() {
        return Component.translatable("switchgear.variants." + name().toLowerCase(Locale.ROOT));
    }

    /** What sets it apart from the others, short. */
    public Component name(int choice) {
        items();
        return names.get(choice);
    }

    /** What else is special about it, or null. */
    public Component note(int choice) {
        items();
        return notes.get(choice);
    }

    /** @return -1 if it is not in this family */
    public int indexOf(ItemStack stack) {
        return items().indexOf(stack.getItem());
    }

    /** @return the same stack with another item, or null if there is no such choice */
    public ItemStack change(ItemStack stack, int choice) {
        if (choice < 0 || choice >= items().size() || !items().contains(stack.getItem()))
            return null;
        ItemStack changed = stack.transmuteCopy(items().get(choice), stack.getCount());
        // The one with three poles has other settings than the rest.
        if (this == CIRCUIT_BREAKER)
            changed.remove(Switchgear.SETTINGS.get());
        return changed;
    }
}
