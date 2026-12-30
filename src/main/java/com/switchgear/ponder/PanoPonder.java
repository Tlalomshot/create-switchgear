package com.switchgear.ponder;

import com.switchgear.Switchgear;
import com.switchgear.field.FieldKind;
import com.switchgear.motor.MotorKind;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.createmod.ponder.api.scene.PonderStoryBoard;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Explains every item of the mod. */
public class PanoPonder implements PonderPlugin {
    private static final ResourceLocation TAG = Switchgear.rl("panel_equipment");
    /** An empty plate. The scenes put everything else on it. */
    private static final String PLATE = "plate";

    @Override
    public String getModId() {
        return Switchgear.ID;
    }

    private static List<ResourceLocation> ids(Collection<? extends ItemLike> items) {
        return items.stream().map(i -> BuiltInRegistries.ITEM.getKey(i.asItem())).toList();
    }

    private static List<ResourceLocation> devices(String pattern) {
        return Switchgear.DEVICES.keySet().stream().filter(id -> id.matches(pattern)).sorted(java.util.Comparator.comparing(Switchgear.RETIRED::contains)).map(Switchgear::rl).toList();
    }

    private static List<ResourceLocation> join(List<ResourceLocation> a, List<ResourceLocation> b) {
        List<ResourceLocation> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }

    private static List<ResourceLocation> field(FieldKind... kinds) {
        return ids(java.util.Arrays.stream(kinds).map(Switchgear.FIELD::get).toList());
    }

    /** The items of every scene. */
    public static Map<PonderStoryBoard, List<ResourceLocation>> scenes() {
        Map<PonderStoryBoard, List<ResourceLocation>> scenes = new LinkedHashMap<>();
        scenes.put(MachineScenes::source, ids(List.of(Switchgear.SOURCE)));
        scenes.put(PanelScenes::rail, ids(List.of(Switchgear.DIN_RAIL_ITEM)));
        scenes.put(PanelScenes::comb, ids(List.of(Switchgear.COMB_BUSBAR)));
        scenes.put(PanelScenes::contactor, ids(Switchgear.CONTACTORS.values()));
        scenes.put(PanelScenes::thermalRelay, ids(List.of(Switchgear.THERMAL_RELAY, Switchgear.THERMAL_RELAY_BIG)));
        scenes.put(PanelScenes::rcd, ids(Switchgear.RCDS.values()));
        scenes.put(PanelScenes::breaker, devices("breaker_3p|mccb"));
        scenes.put(PanelScenes::mcb, devices("mcb_.*"));
        scenes.put(PanelScenes::springBreaker, join(devices("spring_breaker.*"), ids(List.of(Switchgear.COPPER_BUS_SPOOL))));
        scenes.put(PanelScenes::plcExpansion, devices("plc_expansion"));
        scenes.put(PanelScenes::fuses, join(devices("fuse_base"), ids(Switchgear.FUSE_LINKS.values())));
        scenes.put(PanelScenes::panelTransformer, devices("transformer_\\d+_\\d+"));
        scenes.put(PanelScenes::powerSupply, devices("smps_.*"));
        scenes.put(PanelScenes::bigTransformer, devices("transformer_3p_.*"));
        scenes.put(MachineScenes::cable, join(devices("cable_entry"), join(ids(Switchgear.CABLE_SPOOLS.values()), ids(Switchgear.CABLE_PIECES.values()))));
        scenes.put(HomeScenes::panel, ids(Switchgear.HOME_PANELS.values()));
        scenes.put(HomeScenes::outlet, ids(List.of(Switchgear.SOCKETS.get(com.switchgear.socket.SocketKind.GFCI))));
        scenes.put(HomeScenes::lamps, ids(Switchgear.LAMPS.values()));
        scenes.put(HomeScenes::switches, ids(Switchgear.LIGHT_SWITCHES.values()));
        scenes.put(MachineScenes::socket, join(ids(Switchgear.SOCKETS.entrySet().stream().filter(e -> e.getKey().plug() == e.getKey()).map(Map.Entry::getValue).toList()), ids(Switchgear.PLUGS.values())));
        scenes.put(PanelScenes::auxRelay, devices("aux_relay_.*"));
        scenes.put(PanelScenes::timeRelay, devices("time_relay"));
        scenes.put(PanelScenes::phaseRelay, devices("phase_relay"));
        scenes.put(PanelScenes::surgeArrester, devices("surge_arrester"));
        scenes.put(PanelScenes::connectors, devices("busbar|terminal_block"));
        scenes.put(PanelScenes::phaseLamps, devices("phase_lamps"));
        scenes.put(PanelScenes::softStarter, devices("soft_starter.*"));
        scenes.put(PanelScenes::inverter, devices("inverter.*"));
        scenes.put(PanelScenes::plc, devices("plc"));
        scenes.put(MachineScenes::door, ids(List.of(Switchgear.DOOR, Switchgear.DOOR_SWITCH, Switchgear.DOOR_LED)));
        scenes.put(MachineScenes::fan, ids(Switchgear.FANS.values()));
        scenes.put(MachineScenes::threePhaseMotor, ids(Switchgear.MOTORS.entrySet().stream().filter(e -> e.getKey().threePhase() && !e.getKey().hasBrake() && !e.getKey().isTwoSpeed() && !e.getKey().isSlipRing() && !e.getKey().isSynchronous() && !e.getKey().isBig() && !e.getKey().isHighVoltage()).map(Map.Entry::getValue).toList()));
        scenes.put(MachineScenes::singlePhaseMotor, ids(Switchgear.MOTORS.entrySet().stream().filter(e -> !e.getKey().threePhase()).map(Map.Entry::getValue).toList()));
        scenes.put(FieldScenes::buttons, ids(Switchgear.DOOR_BUTTONS.entrySet().stream().filter(e -> !e.getKey().turns()).map(java.util.Map.Entry::getValue).toList()));
        scenes.put(FieldScenes::knobs, ids(Switchgear.DOOR_BUTTONS.entrySet().stream().filter(e -> e.getKey().turns()).map(java.util.Map.Entry::getValue).toList()));
        scenes.put(FieldScenes::meter, ids(List.of(Switchgear.DOOR_METER)));
        scenes.put(FieldScenes::cabinet, ids(List.of(Switchgear.CABINET_LAMP, Switchgear.CABINET_KEY)));
        scenes.put(FieldScenes::thermostat, devices("thermostat"));
        scenes.put(FieldScenes::rectifier, devices("bridge_rectifier"));
        scenes.put(FieldScenes::sensors, field(FieldKind.FLOAT_SWITCH, FieldKind.LIMIT_SWITCH, FieldKind.LIGHT_SENSOR));
        scenes.put(FieldScenes::objectSensors, field(FieldKind.PHOTO_SENSOR, FieldKind.INDUCTIVE_SENSOR, FieldKind.TEMPERATURE_SENSOR));
        scenes.put(FieldScenes::operatorPanel, ids(List.of(Switchgear.DOOR_HMI)));
        scenes.put(FieldScenes::signals, field(FieldKind.SIGNAL_TOWER, FieldKind.SIREN));
        scenes.put(FieldScenes::guide, ids(List.of(Switchgear.WIRING_GUIDE)));
        scenes.put(FieldScenes::motorCooling, join(ids(List.of(Switchgear.MOTOR_FAN, Switchgear.MOTOR_SENSOR)), devices("thermistor_relay")));
        scenes.put(FieldScenes::encoder, join(ids(List.of(Switchgear.ENCODER)), devices("speed_relay")));
        scenes.put(FieldScenes::heater, ids(Switchgear.HEATERS.values()));
        scenes.put(FieldScenes::groundBag, field(FieldKind.GROUND_BAG));
        scenes.put(FieldScenes::transferSwitch, field(FieldKind.TRANSFER_SWITCH));
        scenes.put(FieldScenes::elevator, join(devices("elevator_controller"), field(FieldKind.ELEVATOR_STATION)));
        scenes.put(FieldScenes::compensation, devices("power_factor_relay|capacitor_(?!.*detuned).*|shunt_reactor_.*"));
        scenes.put(FieldScenes::harmonics, devices("harmonic_filter|line_reactor_.*|capacitor_.*_detuned"));
        scenes.put(FieldScenes::brakeMotor, ids(Switchgear.MOTORS.entrySet().stream().filter(e -> e.getKey().hasBrake()).map(Map.Entry::getValue).toList()));
        scenes.put(FieldScenes::ups, join(devices("ups"), ids(Switchgear.OLD_UPS.values())));
        scenes.put(FieldScenes::duct, devices("cable_duct"));
        scenes.put(FieldScenes::pendant, join(ids(List.of(Switchgear.PENDANT_ITEM, Switchgear.PENDANT_REMOTE)), devices("pendant_card")));
        scenes.put(FieldScenes::wireTags, ids(List.of(Switchgear.WIRE_TAG_WHITE, Switchgear.WIRE_TAG_YELLOW)));
        scenes.put(FieldScenes::wireDuct, ids(List.of(Switchgear.WIRE_DUCT)));
        scenes.put(FieldScenes::slim, devices("terminal_block_slim|busbar_slim|cable_entry_slim"));
        scenes.put(FieldScenes::tray, ids(List.of(Switchgear.TRAY)));
        scenes.put(DriveScenes::servoDrive, devices("servo_drive"));
        scenes.put(DriveScenes::servo, ids(List.of(Switchgear.SERVOS.get(com.switchgear.servo.ServoKind.POSITION))));
        scenes.put(DriveScenes::continuousServo, ids(List.of(Switchgear.SERVOS.get(com.switchgear.servo.ServoKind.CONTINUOUS))));
        scenes.put(DriveScenes::pump, ids(Switchgear.PUMPS.values()));
        scenes.put(DriveScenes::valve, ids(List.of(Switchgear.VALVE)));
        scenes.put(DriveScenes::reducer, ids(List.of(Switchgear.REDUCER)));
        scenes.put(DriveScenes::pulley, ids(List.of(Switchgear.PULLEY)));
        scenes.put(DriveScenes::highVoltage, ids(List.of(Switchgear.MOTORS.get(MotorKind.HV_55), Switchgear.MOTORS.get(MotorKind.HV_75), Switchgear.MOTORS.get(MotorKind.HV_90),
                Switchgear.MOTORS.get(MotorKind.HV_132), Switchgear.MOTORS.get(MotorKind.HV_200), Switchgear.MOTORS.get(MotorKind.HV_315))));
        scenes.put(DriveScenes::clutch, ids(List.of(Switchgear.CLUTCH)));
        scenes.put(DriveScenes::cabinet, ids(List.of(Switchgear.CABINET_MODULE)));
        scenes.put(DriveScenes::phaseMarker, ids(List.of(Switchgear.PHASE_MARKER)));
        // A second scene of the big motors.
        scenes.put(DriveScenes::bigMotors, ids(List.of(Switchgear.MOTORS.get(MotorKind.BIG_75), Switchgear.MOTORS.get(MotorKind.BIG_110), Switchgear.MOTORS.get(MotorKind.BIG_160))));
        scenes.put(FieldScenes::slipRing, join(ids(Switchgear.MOTORS.entrySet().stream().filter(e -> e.getKey().isSlipRing()).map(Map.Entry::getValue).toList()), devices("rotor_resistor")));
        scenes.put(FieldScenes::synchronous, ids(Switchgear.MOTORS.entrySet().stream().filter(e -> e.getKey().isSynchronous()).map(Map.Entry::getValue).toList()));
        scenes.put(FieldScenes::dahlander, ids(List.of(Switchgear.MOTORS.get(MotorKind.DAHLANDER_5), Switchgear.MOTORS.get(MotorKind.DAHLANDER_10), Switchgear.MOTORS.get(MotorKind.DAHLANDER_20))));
        scenes.put(FieldScenes::starDelta, ids(List.of(Switchgear.MOTORS.get(MotorKind.KW_15), Switchgear.MOTORS.get(MotorKind.KW_20),
                Switchgear.MOTORS.get(MotorKind.KW_30), Switchgear.MOTORS.get(MotorKind.KW_40), Switchgear.MOTORS.get(MotorKind.KW_50))));
        // Another scene of all motors.
        scenes.put(FieldScenes::namePlate, ids(Switchgear.MOTORS.values()));
        return scenes;
    }

    /** English and Turkish texts of the scenes that were opened so far, by language key. */
    public static Map<String, String[]> texts() {
        return Stage.TEXTS;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        scenes().forEach((scene, items) -> helper.forComponents(items).addStoryBoard(PLATE, scene, TAG));
    }

    @Override
    public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        helper.registerTag(TAG).addToIndex().item(Switchgear.DEVICES.get("breaker_3p"), true, false)
                .title("Panel Equipment").description("Devices for electrical cabinets, and the motors they control").register();
        var tag = helper.addToTag(TAG);
        scenes().values().forEach(items -> tag.add(items.getFirst()));
    }
}
