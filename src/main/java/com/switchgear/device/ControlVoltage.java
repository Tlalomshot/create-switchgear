package com.switchgear.device;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** Relays, controllers and what they switch in the field work with 24 V, AC or DC. More does not break them, but they stay off. */
public class ControlVoltage {
    public static final double MIN = 18;
    public static final double MAX = 36;

    private ControlVoltage() {
    }

    public static boolean isOn(double volts) {
        return volts >= MIN && volts <= MAX;
    }

    /** @param min of an input that needs less than a supply */
    public static boolean isOn(double volts, double min) {
        return volts >= min && volts <= MAX;
    }

    public static boolean isTooHigh(double volts) {
        return volts > MAX;
    }

    public static Component warning() {
        return Component.translatable("switchgear.control.too_high").withStyle(ChatFormatting.RED);
    }
}