package com.switchgear.test;

import com.switchgear.CreativeSection;
import com.switchgear.Switchgear;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class CreativeTabTests {
    /** A forgotten item could not be found in creative mode, and one in two sections crashes the tab. */
    @GameTest(template = "empty")
    public static void everyItemIsInOneSection(GameTestHelper helper) {
        Map<Item, CreativeSection> places = new HashMap<>();
        for (CreativeSection section : CreativeSection.values()) {
            helper.assertTrue(!section.items().isEmpty(), section + " is empty");
            for (Item item : section.items()) {
                CreativeSection other = places.put(item, section);
                helper.assertTrue(other == null, item + " is in " + other + " and " + section);
            }
        }
        TreeSet<String> missing = new TreeSet<>();
        for (var entry : Switchgear.ITEMS.getEntries())
            // The control in the hand only exists together with its hook.
            if (entry != Switchgear.PENDANT_REMOTE && !places.containsKey(entry.get()) && !Switchgear.OLD_UPS.containsValue(entry) && !com.switchgear.variant.Variants.isHidden(entry.get()))
                missing.add(entry.getId().getPath());
        helper.assertTrue(missing.isEmpty(), "in no section: " + missing);
        helper.succeed();
    }
}