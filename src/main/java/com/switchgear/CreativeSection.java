package com.switchgear;

import com.switchgear.motor.MotorKind;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** The order of the creative tab: what belongs together stays together. */
public enum CreativeSection {
    CABINET(add -> {
        Switchgear.HOME_PANELS.values().forEach(add);
        add.accept(Switchgear.CABINET_MODULE);
        add.accept(Switchgear.DOOR);
        add.accept(Switchgear.CABINET_KEY);
        add.accept(Switchgear.CABINET_LAMP);
        Switchgear.FANS.values().forEach(add);
    }),
    CONTROLS(add -> {
        Switchgear.DOOR_BUTTONS.values().forEach(add);
        add.accept(Switchgear.DOOR_SWITCH);
        add.accept(Switchgear.DOOR_LED);
        add.accept(Switchgear.DOOR_METER);
    }),
    MOUNTING(add -> {
        add.accept(Switchgear.DIN_RAIL_ITEM);
        add.accept(Switchgear.COMB_BUSBAR);
        devices(add, "terminal_block|busbar|cable_entry|cable_duct");
        devices(add, "terminal_block_slim|busbar_slim|cable_entry_slim");
        add.accept(Switchgear.WIRE_DUCT);
    }),
    PROTECTION(add -> {
        devices(add, "mcb_1p|mcb_2p");
        devices(add, "breaker_3p");
        devices(add, "mcb_4p");
        devices(add, "mccb");
        devices(add, "spring_breaker.*");
        Switchgear.RCDS.values().forEach(add);
        add.accept(Switchgear.THERMAL_RELAY);
        add.accept(Switchgear.THERMAL_RELAY_BIG);
        devices(add, "fuse_base");
        Switchgear.FUSE_LINKS.values().forEach(add);
        devices(add, "phase_relay|phase_lamps|surge_arrester");
    }),
    SWITCHING(add -> {
        Switchgear.CONTACTORS.values().forEach(add);
        devices(add, "aux_relay_.*|time_relay");
        devices(add, "speed_relay");
        add.accept(Switchgear.ENCODER);
        devices(add, "thermistor_relay");
        add.accept(Switchgear.MOTOR_SENSOR);
        add.accept(Switchgear.MOTOR_FAN);
    }),
    AUTOMATION(add -> {
        devices(add, "plc|plc_expansion");
        add.accept(Switchgear.DOOR_HMI);
        devices(add, "soft_starter.*|inverter.*|rotor_resistor|servo_drive");
        devices(add, "elevator_controller");
        add.accept(Switchgear.PENDANT_ITEM);
        devices(add, "pendant_card");
        devices(add, "thermostat|power_factor_relay|capacitor.*");
        devices(add, "shunt_reactor.*|line_reactor.*|harmonic_filter");
    }),
    POWER(add -> {
        add.accept(Switchgear.SOURCE);
        devices(add, "smps_.*|bridge_rectifier");
        devices(add, "ups");
        devices(add, "transformer_(?!3p_).*");
        devices(add, "transformer_3p_.*");
    }),
    CABLES(add -> {
        add.accept(Switchgear.COPPER_BUS_SPOOL);
        Switchgear.CABLE_SPOOLS.values().forEach(add);
        Switchgear.CABLE_PIECES.values().forEach(add);
        add.accept(Switchgear.PHASE_MARKER);
        add.accept(Switchgear.WIRE_TAG_WHITE);
        add.accept(Switchgear.WIRE_TAG_YELLOW);
        add.accept(Switchgear.WIRING_GUIDE);
        add.accept(Switchgear.TRAY);
        Switchgear.SOCKETS.values().forEach(add);
        Switchgear.PLUGS.values().forEach(add);
    }),
    LIGHTING(add -> {
        Switchgear.LAMPS.values().forEach(add);
        Switchgear.LIGHT_SWITCHES.values().forEach(add);
    }),
    FIELD(add -> Switchgear.FIELD.values().forEach(add)),
    MOTORS(add -> {
        for (MotorKind.Paint paint : MotorKind.Paint.values())
            motors(add, kind -> kind.paint() == paint);
    }),
    MACHINES(add -> {
        add.accept(Switchgear.REDUCER);
        add.accept(Switchgear.PULLEY);
        Switchgear.HEATERS.values().forEach(add);
        Switchgear.SERVOS.values().forEach(add);
        Switchgear.PUMPS.values().forEach(add);
        add.accept(Switchgear.VALVE);
        add.accept(Switchgear.CLUTCH);
    });

    private final Consumer<Consumer<ItemLike>> content;

    CreativeSection(Consumer<Consumer<ItemLike>> content) {
        this.content = content;
    }

    public List<Item> items() {
        List<Item> items = new ArrayList<>();
        content.accept(item -> {
            if (!com.switchgear.variant.Variants.isHidden(item.asItem()))
                items.add(item.asItem());
        });
        return items;
    }

    private static void devices(Consumer<ItemLike> add, String pattern) {
        Switchgear.DEVICES.forEach((id, item) -> {
            if (id.matches(pattern))
                add.accept(item);
        });
    }

    private static void motors(Consumer<ItemLike> add, Predicate<MotorKind> wanted) {
        Switchgear.MOTORS.forEach((kind, motor) -> {
            if (wanted.test(kind))
                add.accept(motor);
        });
    }

    public static Collection<CreativeSection> all() {
        return List.of(values());
    }
}
