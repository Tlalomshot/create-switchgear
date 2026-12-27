package com.switchgear.test;

import com.switchgear.GoggleText;
import net.minecraft.ChatFormatting;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class GoggleTests {
    private static Component line(String text, ChatFormatting color) {
        // As the goggles get it: indented, and the value behind a gray name.
        return color == ChatFormatting.DARK_GRAY ? Component.literal("  ").append(Component.literal(text).withStyle(color))
                : Component.literal("    ").append(Component.literal(text + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal("1").withStyle(color)));
    }

    @GameTest(template = "empty")
    public static void textIsShortUntilOneSneaks(GameTestHelper helper) {
        List<Component> all = List.of(Component.literal("other"), Component.literal("name"), line("a", ChatFormatting.AQUA), line("b", ChatFormatting.GREEN), line("c", ChatFormatting.AQUA),
                line("d", ChatFormatting.AQUA), line("bad", ChatFormatting.RED), line("hint", ChatFormatting.DARK_GRAY));
        List<Component> text = new ArrayList<>(all);
        GoggleText.shorten(text, 1, true);
        helper.assertTrue(text.equals(all), "sneaking changes it");
        GoggleText.shorten(text, 1, false);
        helper.assertTrue(text.size() == 6 && text.get(0) == all.get(0) && text.get(1).getString().equals("name ...") && text.get(4) == all.get(4) && text.get(5) == all.get(6), "short: " + text.stream().map(Component::getString).toList());
        text = new ArrayList<>(List.of(Component.literal("name"), line("hint", ChatFormatting.DARK_GRAY)));
        GoggleText.shorten(text, 0, false);
        helper.assertTrue(text.size() == 2 && text.getFirst().getString().equals("name"), "a hint alone is gone");
        helper.succeed();
    }
}