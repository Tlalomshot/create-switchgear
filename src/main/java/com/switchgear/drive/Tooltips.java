package com.switchgear.drive;

import com.george_vi.electroenergetics.foundation.CEELang;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Lines for the goggles. */
final class Tooltips {
    private Tooltips() {
    }

    static void line(List<Component> tooltip, String key, Component value) {
        CEELang.builder().add(Component.translatable("switchgear.goggles." + key).withStyle(ChatFormatting.GRAY)
                .append(" ").append(value)).forGoggles(tooltip, 1);
    }

    static void value(List<Component> tooltip, String key, String value) {
        line(tooltip, key, Component.literal(value).withStyle(ChatFormatting.AQUA));
    }

    static void state(List<Component> tooltip, String state, boolean good) {
        line(tooltip, "state", Component.translatable("switchgear.state." + state).withStyle(good ? ChatFormatting.GREEN : ChatFormatting.GOLD));
    }

    static void hint(List<Component> tooltip, String key) {
        CEELang.builder().add(Component.translatable("switchgear.goggles." + key)).style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
    }
}