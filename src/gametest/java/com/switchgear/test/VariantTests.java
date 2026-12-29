package com.switchgear.test;

import com.switchgear.CreativeSection;
import com.switchgear.Switchgear;
import com.switchgear.variant.VariantPayload;
import com.switchgear.variant.Variants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class VariantTests {
    private static final Map<Variants, Integer> SIZES = new java.util.EnumMap<>(Map.of(Variants.CONTACTOR, 3, Variants.TRANSFORMER, 3, Variants.SPRING_BREAKER, 2,
            Variants.GRAY_MOTOR, 6, Variants.BLUE_MOTOR, 5, Variants.GREEN_MOTOR, 9, Variants.RED_MOTOR, 6, Variants.CIRCUIT_BREAKER, 4));
    static {
        SIZES.putAll(Map.of(Variants.RESIDUAL_CURRENT, 2, Variants.FUSE_LINK, 3, Variants.THREE_PHASE_TRANSFORMER, 3, Variants.CAPACITOR, 6, Variants.FAN, 4, Variants.ORANGE_MOTOR, 6, Variants.BIG_CONTACTOR, 3, Variants.SHUNT_REACTOR, 3, Variants.LINE_REACTOR, 2));
        SIZES.putAll(Map.of(Variants.YELLOW_MOTOR, 3, Variants.TEAL_MOTOR, 3, Variants.INDUCTION_HEATER, 2, Variants.STRONG_FAN, 4));
    }

    @GameTest(template = "empty")
    public static void itemInTheHandChanges(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        for (Variants family : Variants.values()) {
            List<Item> items = family.items();
            helper.assertTrue(items.size() == SIZES.get(family), family + " has " + items.size());
            for (Item from : items)
                for (int choice = 0; choice < items.size(); choice++) {
                    ItemStack stack = new ItemStack(from, 7);
                    stack.set(DataComponents.CUSTOM_NAME, Component.literal("mine"));
                    kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    helper.assertTrue(family.indexOf(stack) == items.indexOf(from), "the screen starts somewhere else");
                    helper.assertTrue(new VariantPayload(from, choice).apply(kit.player), family + " refuses " + choice);
                    ItemStack now = kit.player.getMainHandItem();
                    helper.assertTrue(now.is(items.get(choice)) && now.getCount() == 7 && now.getHoverName().getString().equals("mine"), from + " became " + now);
                }
            Item first = items.getFirst();
            for (int wrong : new int[]{-1, items.size(), Integer.MAX_VALUE}) {
                kit.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(first));
                helper.assertFalse(new VariantPayload(first, wrong).apply(kit.player), family + " accepts " + wrong);
            }
            // The hand holds something else by now.
            helper.assertFalse(new VariantPayload(items.getLast(), 0).apply(kit.player), "changes an item that was not meant");
        }
        for (ItemStack other : List.of(new ItemStack(Items.DIAMOND), Switchgear.DEVICES.get("mccb").toStack(), Switchgear.DEVICES.get("ups").toStack(), ItemStack.EMPTY)) {
            kit.player.setItemInHand(InteractionHand.MAIN_HAND, other);
            helper.assertTrue(Variants.of(other.getItem()) == null && !new VariantPayload(other.getItem(), 0).apply(kit.player), other + " has variants");
        }
        helper.succeed();
    }

    /** The settings of three poles mean something else for one pole, all others keep theirs. */
    @GameTest(template = "empty")
    public static void settingsFitTheNewItem(GameTestHelper helper) {
        ItemStack breaker = Switchgear.DEVICES.get("breaker_3p").toStack(), main = Switchgear.DEVICES.get("spring_breaker").toStack();
        for (ItemStack stack : List.of(breaker, main))
            stack.set(Switchgear.SETTINGS.get(), List.of(1, 1, 1));
        helper.assertFalse(Variants.CIRCUIT_BREAKER.change(breaker, 0).has(Switchgear.SETTINGS.get()), "one pole has the settings of three");
        helper.assertTrue(Variants.SPRING_BREAKER.change(main, 1).get(Switchgear.SETTINGS.get()).equals(List.of(1, 1, 1)), "the main breaker forgets its settings");
        helper.succeed();
    }

    /** Every motor is in the family of its color, and nowhere else. */
    @GameTest(template = "empty")
    public static void motorsAreSortedByColor(GameTestHelper helper) {
        for (var kind : com.switchgear.motor.MotorKind.values()) {
            Variants family = Variants.of(Switchgear.MOTORS.get(kind).get().asItem());
            helper.assertTrue(family != null && family.name().equals(kind.paint() + "_MOTOR"), kind + " is in " + family);
            boolean special = kind.hasBrake() || kind.isTwoSpeed();
            helper.assertTrue(special == (family.note(family.items().indexOf(Switchgear.MOTORS.get(kind).get().asItem())) != null), kind + " has a wrong note");
        }
        List<Item> shown = CreativeSection.MOTORS.items();
        helper.assertTrue(shown.size() == 7, "creative tab shows " + shown);
        helper.succeed();
    }

    /** Otherwise the cheap ones could be turned into expensive ones. */
    @GameTest(template = "empty")
    public static void onlyOneOfAFamilyIsCrafted(GameTestHelper helper) {
        var level = helper.getLevel();
        for (Variants family : Variants.values()) {
            int recipes = 0;
            for (RecipeHolder<?> recipe : level.getRecipeManager().getRecipes()) {
                Item result = recipe.value().getResultItem(level.registryAccess()).getItem();
                if (!family.items().contains(result))
                    continue;
                recipes++;
                helper.assertFalse(Variants.isHidden(result), result + " can be crafted");
            }
            helper.assertTrue(recipes == 1, family + " has " + recipes + " recipes");
            TagKey<Item> tag = TagKey.create(Registries.ITEM, Switchgear.rl("variants/" + family.name().toLowerCase(java.util.Locale.ROOT)));
            for (Item item : family.items())
                helper.assertTrue(new ItemStack(item).is(tag), item + " is not in " + tag.location());
            long shown = CreativeSection.all().stream().flatMap(section -> section.items().stream()).filter(family.items()::contains).count();
            helper.assertTrue(shown == 1, family + " is " + shown + " times in the creative tab");
        }
        helper.succeed();
    }
}
