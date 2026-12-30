package com.switchgear.client;

import com.switchgear.Switchgear;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.motor.MotorKind;
import com.switchgear.rcd.RcdType;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

public class PanoPartialModels {
    public static final Map<ContactorSize, PartialModel> CONTACTOR = new EnumMap<>(ContactorSize.class);
    public static final Map<ContactorSize, PartialModel> CONTACTOR_ARMATURE = new EnumMap<>(ContactorSize.class);

    public static final PartialModel THERMAL_RELAY = block("thermal_relay");
    public static final PartialModel THERMAL_RELAY_BIG = block("thermal_relay_big");
    public static final PartialModel THERMAL_RELAY_DIAL = block("thermal_relay_dial");
    public static final PartialModel THERMAL_RELAY_BUTTON = block("thermal_relay_button");
    public static final PartialModel THERMAL_RELAY_FLAG = block("thermal_relay_flag");

    public static final Map<RcdType, PartialModel> RCD = new EnumMap<>(RcdType.class);
    public static final PartialModel RCD_LEVER = block("rcd_lever");
    public static final PartialModel RCD_BUTTON = block("rcd_button");
    public static final PartialModel RCD_FLAG = block("rcd_flag");

    public static final PartialModel DOOR_PLATE = block("door_plate");
    /** Nearly white, for the paint of a dye. */
    public static final PartialModel DOOR_PLATE_DYED = block("door_plate_dyed");
    public static final PartialModel DOOR_BUTTON_BASE = block("door_button_base");
    public static final PartialModel DOOR_EMERGENCY_BASE = block("door_emergency_base");
    public static final Map<com.switchgear.door.DoorButton, PartialModel> DOOR_BUTTONS = new EnumMap<>(com.switchgear.door.DoorButton.class);
    public static final PartialModel DOOR_KNOB_BASE = block("door_knob_base");
    public static final PartialModel DOOR_DIAL_BASE = block("door_dial_base");
    /** Third terminal on the sill, for the lower one. */
    public static final PartialModel DOOR_THIRD_TERMINAL = block("door_third_terminal");
    public static final PartialModel DOOR_METER = block("door_meter");
    public static final PartialModel DOOR_METER_TERMINALS = block("door_meter_terminals");
    public static final PartialModel DOOR_HMI = block("door_hmi");
    public static final PartialModel DOOR_HMI_TERMINALS = block("door_hmi_terminals");
    /** Nearly white, in the middle of the block. */
    public static final PartialModel HMI_KEY = block("part/hmi_key");
    public static final PartialModel HMI_LAMP = block("part/hmi_lamp");
    public static final PartialModel DOOR_LABEL = block("door_label");
    public static final PartialModel DOOR_LOCK = block("door_lock");
    public static final PartialModel CABINET_LAMP = block("cabinet_lamp");
    public static final PartialModel CABINET_LAMP_ON = block("cabinet_lamp_on");
    public static final PartialModel DOOR_EDGE = block("door_edge");
    public static final PartialModel DOOR_HANDLE = block("door_handle");
    public static final PartialModel DOOR_SWITCH = block("door_switch");
    public static final PartialModel DOOR_SWITCH_KNOB = block("door_switch_knob");
    public static final PartialModel DOOR_LED = block("door_led");
    public static final PartialModel DOOR_LED_LENS = block("door_led_lens");

    public static final PartialModel DOOR_FAN = block("door_fan");
    public static final PartialModel DOOR_FAN_GUARD = block("door_fan_guard");
    public static final PartialModel DOOR_STRONG_FAN = block("door_strong_fan");
    /** White, to be painted by the voltage. */
    public static final PartialModel DOOR_STRONG_FAN_CORNERS = block("door_strong_fan_corners");

    /** One for every {@link com.switchgear.motor.MotorStyle}. */
    public static final Map<MotorKind, PartialModel[]> MOTOR_LID = new EnumMap<>(MotorKind.class);
    /** One pixel long, starts in the corner of the block. */
    public static final PartialModel MOTOR_CORE = block("part/motor_core");
    /** Fills the block, to be made as large as the plate. */
    public static final PartialModel NAME_PLATE = block("part/name_plate");
    public static final PartialModel WIRE_TAG_WHITE = block("part/wire_tag_white");
    public static final PartialModel WIRE_TAG_YELLOW = block("part/wire_tag_yellow");
    public static final PartialModel ENCODER = block("part/encoder");
    public static final PartialModel ENCODER_PLUG = block("part/encoder_plug");
    /** The cooling fan, by the look of its motor. Its band gets the paint of the motor. */
    public static final PartialModel[] MOTOR_FAN = java.util.Arrays.stream(com.switchgear.motor.MotorStyle.values()).map(style -> block("part/motor_fan" + style.suffix())).toArray(PartialModel[]::new);
    public static final PartialModel MOTOR_FAN_BAND = block("part/motor_fan_band");
    public static final PartialModel MOTOR_FAN_BLADES = block("part/motor_fan_blades");
    public static final PartialModel MOTOR_SENSOR = block("part/motor_sensor");

    public static final PartialModel SERVO_POINTER = block("servo_pointer");
    public static final PartialModel DIN_RAIL = block("din_rail");
    /** The parts of it that reach into the next panel. */
    public static final PartialModel DIN_RAIL_LEFT = block("din_rail_left");
    public static final PartialModel DIN_RAIL_RIGHT = block("din_rail_right");
    /** One pixel wide. */
    public static final PartialModel COMB_BAR = block("comb_bar");
    public static final PartialModel COMB_PIN = block("comb_pin");

    /** The door of every kind, by the end of the name of its parts. */
    public static final Map<com.switchgear.home.HomePanelKind, Map<String, PartialModel>> HOME_DOORS = new EnumMap<>(com.switchgear.home.HomePanelKind.class);

    /** By the look of a door, then by the sides where its leaf ends: 1 left, 2 right, 4 top, 8 bottom. 16 more for the leaf with the sign. Null for the original. */
    public static final PartialModel[][] DOOR_STYLES = new PartialModel[com.switchgear.door.DoorStyle.values().length][];
    public static final PartialModel[] DOOR_GLASS = new PartialModel[16];
    public static final PartialModel[] DOOR_STYLE_HANDLES = new PartialModel[DOOR_STYLES.length];
    /** Where the two leaves meet */
    public static final PartialModel DOOR_BLACK_LINE = block("part/door_black_line");

    /** By device id. */
    public static final Map<String, PartialModel> HOUSINGS = new HashMap<>();
    public static final Map<String, PartialModel> PARTS = new HashMap<>();

    static {
        for (int i = 0; i < 16; i++)
            DOOR_GLASS[i] = block("part/door_glass_pane_" + i);
        for (com.switchgear.door.DoorStyle style : com.switchgear.door.DoorStyle.values()) {
            if (style == com.switchgear.door.DoorStyle.ORIGINAL)
                continue;
            DOOR_STYLES[style.ordinal()] = new PartialModel[32];
            boolean signed = style == com.switchgear.door.DoorStyle.LOUVRED || style == com.switchgear.door.DoorStyle.BLUE;
            for (int i = 0; i < 16; i++) {
                PartialModel plate = DOOR_STYLES[style.ordinal()][i] = block("part/door_" + style.id() + "_" + i);
                DOOR_STYLES[style.ordinal()][16 + i] = signed && (i & 5) == 5 ? block("part/door_" + style.id() + "_sign_" + i) : plate;
            }
            DOOR_STYLE_HANDLES[style.ordinal()] = block("part/door_" + style.id() + "_handle");
        }
        for (com.switchgear.door.DoorButton button : com.switchgear.door.DoorButton.values())
        {
            DOOR_BUTTONS.put(button, block(button.id));
            for (String part : new String[]{"base_", "head_"})
                PARTS.put(part + button.id, block("part/" + part + button.id));
        }
        for (String id : new String[]{"rail_control", "rail_control_wide"})
            HOUSINGS.put(id, block(id));
        for (MotorKind kind : MotorKind.values())
            MOTOR_LID.put(kind, java.util.Arrays.stream(com.switchgear.motor.MotorStyle.values()).map(style -> block(kind.id + style.suffix() + "_lid")).toArray(PartialModel[]::new));
        for (String id : Switchgear.DEVICES.keySet())
            HOUSINGS.put(id, block(id));
        for (String part : new String[]{"lever", "dial", "button_red", "button_green", "button_blue", "button_yellow", "button_gray",
                "lamp_red", "lamp_yellow", "lamp_blue", "lamp_green", "lamp_off", "flag", "window_green", "window_red", "window_yellow", "window_dark", "spring_handle", "pixel_green", "pixel_yellow", "pixel_red", "grid_warm", "grid_hot", "screen",
                "slot", "fuse", "fuse_blown", "coil_half", "bar", "grille_half", "fan_small", "fan_medium", "fan_large", "fan_strong",
                "coil_3p", "gland", "core_0", "core_1", "core_2", "core_3", "core_4", "duct_cover", "duct_wires", "busbar_slim_n", "busbar_slim_pe",
                "wire_duct_side_main", "wire_duct_side_low", "wire_duct_side_high", "wire_duct_side_front_main", "wire_duct_side_front_low", "wire_duct_side_front_high",
                "wire_duct_rim_main", "wire_duct_rim_low", "wire_duct_rim_high", "wire_duct_rim_front_main", "wire_duct_rim_front_low", "wire_duct_rim_front_high",
                "wire_duct_cap_low", "wire_duct_cap_high", "wire_duct_cap_front_low", "wire_duct_cap_front_high", "wire_duct_plate_low", "wire_duct_plate_high",
                "wire_duct_cover_main", "wire_duct_cover_low", "wire_duct_cover_high", "wire_duct_cover_cross_low", "wire_duct_cover_cross_high"})
            PARTS.put(part, block("part/" + part));
        for (com.switchgear.home.HomePanelKind kind : com.switchgear.home.HomePanelKind.values()) {
            Map<String, PartialModel> parts = new HashMap<>();
            for (String part : new String[]{"", "_left", "_right", "_top", "_bottom", "_latch", kind.paper ? "_paper" : "_sign"})
                parts.put(part, block("part/" + kind.id + "_door" + part));
            HOME_DOORS.put(kind, parts);
        }
        for (RcdType type : RcdType.values())
            RCD.put(type, block(type.id));
        for (ContactorSize size : ContactorSize.values()) {
            CONTACTOR.put(size, block(size.id));
            CONTACTOR_ARMATURE.put(size, block(size.id + "_armature"));
        }
    }

    private static PartialModel block(String name) {
        return PartialModel.of(Switchgear.rl("block/" + name));
    }

    public static void init() {
        // The wires need their models on both sides, so they have their own class.
        com.switchgear.cable.PanoWires.init();
    }
}