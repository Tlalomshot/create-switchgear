package com.switchgear.slider;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.function.IntFunction;

/**
 * One setting of a device, as the slider shows it.
 *
 * @param id    which setting of the device
 * @param count number of choices, from 0
 * @param big   distance between the marks, which are the steps while shift is held
 * @param text  what a choice is called. The cursor of the slider has room for {@link #MAX_WIDTH} pixels.
 * @param detail what else there is to say about a choice, or null
 */
public record Slider(int id, Component title, int value, int count, int big, IntFunction<MutableComponent> text, IntFunction<Component> detail) {
    public static final int MAX_WIDTH = 54;

    public Slider(int id, Component title, int value, int count, IntFunction<MutableComponent> text) {
        this(id, title, value, count, count > 20 ? 10 : 1, text, choice -> null);
    }

    public Slider withDetail(IntFunction<Component> detail) {
        return new Slider(id, title, value, count, big, text, detail);
    }

    public static Component title(String key) {
        return Component.translatable("switchgear.slider." + key);
    }
}
