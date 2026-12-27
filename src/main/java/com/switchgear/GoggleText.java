package com.switchgear;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.List;

/** Keeps the text that the goggles show short, so that one can see past it. Sneaking shows everything. */
public final class GoggleText {
    /** Lines below the name */
    public static final int LINES = 3;
    private static final TextColor HINT = TextColor.fromLegacyFormat(ChatFormatting.DARK_GRAY);
    private static final TextColor WARNING = TextColor.fromLegacyFormat(ChatFormatting.RED);

    private GoggleText() {
    }

    private static boolean has(Component line, TextColor color) {
        return line.toFlatList().stream().anyMatch(part -> !part.getString().isBlank() && color.equals(part.getStyle().getColor()));
    }

    /** @param start index of the name, which is followed by the lines, the most important ones first. @return always true, for the caller */
    public static boolean shorten(List<Component> tooltip, int start, boolean everything) {
        if (everything || tooltip.size() <= start + 1)
            return true;
        List<Component> lines = new ArrayList<>(tooltip.subList(start + 1, tooltip.size()));
        long readings = lines.stream().filter(line -> !has(line, HINT)).count();
        List<Component> kept = new ArrayList<>();
        int plain = 0;
        for (Component line : lines)
            // A warning is always worth its place, and so is a hint if there is nothing else.
            if (has(line, WARNING) || (readings == 0 || !has(line, HINT)) && plain++ < LINES)
                kept.add(line);
        if (kept.size() == lines.size())
            return true;
        tooltip.subList(start + 1, tooltip.size()).clear();
        tooltip.set(start, tooltip.get(start).copy().append(Component.literal(" ...").withStyle(ChatFormatting.DARK_GRAY)));
        tooltip.addAll(kept);
        return true;
    }
}