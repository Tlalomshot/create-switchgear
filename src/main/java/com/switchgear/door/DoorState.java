package com.switchgear.door;

import com.switchgear.Switchgear;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;

/** What is mounted on a door. Shared by the simulated device and the block entity. */
public class DoorState {
    /** Part of its voltage an LED needs. More than 230 of 400 V, so that it does not light at the next lower voltage. */
    public static final double LED_MINIMUM = 0.8;
    public static final int[] LED_VOLTAGES = {12, 24, 36, 48, 120, 230, 400};

    public DoorStyle style = DoorStyle.ORIGINAL;
    /** Null for bare metal. */
    public DyeColor color;
    public boolean hasSwitch;
    public boolean switchOn;
    public boolean hasLed;
    public DyeColor ledColor = DyeColor.GREEN;
    public int ledVoltage = 5;
    public boolean ledBurnt;
    /** 0 to 1 */
    public float ledBrightness;
    /** Measured at the LED. */
    public float ledInput;
    /** Null without a fan. It needs the whole door, so there is either a fan or a switch and an LED. */
    public FanKind fan;
    public boolean fanBurnt;
    public float fanSpeed;
    /** Measured at the fan. */
    public float fanInput;
    /** Inside of the cabinet. */
    public float temperature = 25;

    /** Instead of the switch. */
    public DoorButton lower;
    public boolean lowerPressed;
    /** Of a selector or potentiometer. */
    public int lowerPosition;
    /** Instead of the LED. */
    public DoorButton upper;
    public boolean upperPressed;
    public int upperPosition;
    /** An energy meter needs the whole door too. Its readings are three voltages, three currents, W, var, Hz, kWh and the distortion in percent. */
    public boolean hasMeter;
    public final double[] meter = new double[11];
    public int meterPage;
    /** So does an operator panel. What it shows comes from its PLC, see PlcDevice.panel. */
    public boolean hasHmi;
    public CompoundTag hmi = new CompoundTag();
    public int hmiPage;
    /** Which one, if there are several PLCs in the cabinet. */
    public int hmiChoice;
    /** Null without a label. */
    public String label;
    /** Lights the cabinet while the door is open. */
    public boolean hasLamp;
    public boolean lampOn;
    /** Number of the key that locked the door, or 0. */
    public int lock;

    public boolean lowerFree() {
        return !hasSwitch && lower == null;
    }

    public boolean upperFree() {
        return !hasLed && upper == null;
    }

    /** Whether there is room for something that needs the whole door. */
    public boolean empty() {
        return lowerFree() && upperFree() && fan == null && !hasMeter && !hasHmi;
    }

    /** Whether something takes up the whole door. */
    public boolean covered() {
        return fan != null || hasMeter || hasHmi;
    }

    private static DoorButton button(CompoundTag tag, String key) {
        return tag.contains(key) ? DoorButton.values()[Mth.clamp(tag.getInt(key), 0, DoorButton.values().length - 1)] : null;
    }

    private static int position(DoorButton button, int saved) {
        return button == null || !button.turns() ? 0 : Mth.clamp(saved, 0, button.positions - 1);
    }

    public int ledVolts() {
        return LED_VOLTAGES[ledVoltage];
    }

    public CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        if (color != null)
            tag.putInt("Color", color.getId());
        if (style != DoorStyle.ORIGINAL)
            tag.putInt("Style", style.ordinal());
        tag.putBoolean("HasSwitch", hasSwitch);
        tag.putBoolean("SwitchOn", switchOn);
        tag.putBoolean("HasLed", hasLed);
        tag.putInt("LedColor", ledColor.getId());
        tag.putInt("LedVoltage", ledVoltage);
        tag.putBoolean("LedBurnt", ledBurnt);
        tag.putFloat("LedBrightness", ledBrightness);
        tag.putFloat("LedInput", ledInput);
        if (fan != null)
            tag.putInt("Fan", fan.ordinal());
        tag.putBoolean("FanBurnt", fanBurnt);
        tag.putFloat("FanSpeed", fanSpeed);
        tag.putFloat("FanInput", fanInput);
        tag.putFloat("Temperature", temperature);
        if (lower != null)
            tag.putInt("Lower", lower.ordinal());
        if (upper != null)
            tag.putInt("Upper", upper.ordinal());
        tag.putBoolean("LowerPressed", lowerPressed);
        tag.putBoolean("UpperPressed", upperPressed);
        tag.putInt("LowerPosition", lowerPosition);
        tag.putInt("UpperPosition", upperPosition);
        tag.putBoolean("HasMeter", hasMeter);
        if (hasMeter)
            for (int i = 0; i < meter.length; i++)
                tag.putDouble("Meter" + i, meter[i]);
        tag.putInt("MeterPage", meterPage);
        tag.putBoolean("HasHmi", hasHmi);
        if (hasHmi) {
            tag.put("Hmi", hmi.copy());
            tag.putInt("HmiPage", hmiPage);
            tag.putInt("HmiChoice", hmiChoice);
        }
        if (label != null)
            tag.putString("Label", label);
        tag.putBoolean("HasLamp", hasLamp);
        tag.putBoolean("LampOn", lampOn);
        tag.putInt("Lock", lock);
        return tag;
    }

    /** What a schematic takes along: everything that is mounted and set, but no damage, no readings and no lock whose key nobody has. */
    public DoorState asNew() {
        DoorState copy = new DoorState();
        copy.read(write());
        copy.ledBurnt = copy.fanBurnt = copy.lampOn = false;
        copy.ledBrightness = copy.ledInput = copy.fanSpeed = copy.fanInput = 0;
        copy.temperature = 25;
        copy.lowerPressed &= lower != null && lower.latching;
        copy.upperPressed &= upper != null && upper.latching;
        java.util.Arrays.fill(copy.meter, 0);
        copy.hmi = new CompoundTag();
        copy.lock = 0;
        return copy;
    }

    /** @return an item for everything that is mounted and not burnt */
    public java.util.List<net.minecraft.world.item.ItemStack> fixtures() {
        java.util.List<net.minecraft.world.item.ItemStack> items = new java.util.ArrayList<>();
        for (DoorButton button : new DoorButton[]{lower, upper})
            if (button != null)
                items.add(Switchgear.DOOR_BUTTONS.get(button).toStack());
        if (hasMeter)
            items.add(Switchgear.DOOR_METER.toStack());
        if (hasHmi)
            items.add(Switchgear.DOOR_HMI.toStack());
        if (hasLamp)
            items.add(Switchgear.CABINET_LAMP.toStack());
        if (hasSwitch)
            items.add(Switchgear.DOOR_SWITCH.toStack());
        if (hasLed && !ledBurnt)
            items.add(Switchgear.DOOR_LED.toStack());
        if (fan != null && !fanBurnt)
            items.add(Switchgear.FANS.get(fan).toStack());
        return items;
    }

    public void read(CompoundTag tag) {
        if (tag.isEmpty())
            return;
        color = tag.contains("Color") ? DyeColor.byId(tag.getInt("Color")) : null;
        style = DoorStyle.byNumber(tag.getInt("Style"));
        hasSwitch = tag.getBoolean("HasSwitch");
        switchOn = tag.getBoolean("SwitchOn");
        hasLed = tag.getBoolean("HasLed");
        ledColor = DyeColor.byId(tag.getInt("LedColor"));
        ledVoltage = Mth.clamp(tag.getInt("LedVoltage"), 0, LED_VOLTAGES.length - 1);
        ledBurnt = tag.getBoolean("LedBurnt");
        ledBrightness = tag.getFloat("LedBrightness");
        ledInput = tag.getFloat("LedInput");
        fan = tag.contains("Fan") ? FanKind.values()[Mth.clamp(tag.getInt("Fan"), 0, FanKind.values().length - 1)] : null;
        fanBurnt = tag.getBoolean("FanBurnt");
        fanSpeed = tag.getFloat("FanSpeed");
        fanInput = tag.getFloat("FanInput");
        temperature = tag.contains("Temperature") ? tag.getFloat("Temperature") : 25;
        lower = button(tag, "Lower");
        upper = button(tag, "Upper");
        lowerPressed = tag.getBoolean("LowerPressed");
        upperPressed = tag.getBoolean("UpperPressed");
        lowerPosition = position(lower, tag.getInt("LowerPosition"));
        upperPosition = position(upper, tag.getInt("UpperPosition"));
        hasMeter = tag.getBoolean("HasMeter");
        for (int i = 0; i < meter.length; i++)
            meter[i] = tag.getDouble("Meter" + i);
        meterPage = Mth.clamp(tag.getInt("MeterPage"), 0, 4);
        hasHmi = tag.getBoolean("HasHmi");
        hmi = tag.getCompound("Hmi").copy();
        hmiPage = Mth.clamp(tag.getInt("HmiPage"), 0, OperatorPanel.PAGES - 1);
        hmiChoice = tag.getInt("HmiChoice");
        label = tag.contains("Label") ? tag.getString("Label") : null;
        hasLamp = tag.getBoolean("HasLamp");
        lampOn = tag.getBoolean("LampOn");
        lock = tag.getInt("Lock");
    }
}