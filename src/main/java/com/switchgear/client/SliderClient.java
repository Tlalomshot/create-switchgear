package com.switchgear.client;

import com.simibubi.create.CreateClient;
import com.simibubi.create.foundation.utility.CreateLang;
import com.switchgear.slider.SliderTarget;
import com.switchgear.variant.VariantPayload;
import com.switchgear.variant.Variants;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.blaze3d.platform.InputConstants;
import net.createmod.catnip.client.ConflictSafeKeyMapping;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;

import java.util.List;
import java.util.function.BooleanSupplier;

/** Tells a short click on a button from a long one, which opens the slider. The server only hears of the click when it was short. */
public class SliderClient {
    /** [ticks] as in Create */
    private static final int HOLD = 5;

    /** Shows the variants of the item in the hand. The same key as the toolboxes of Create, which open first when there is one. */
    static final KeyMapping PICKER = new ConflictSafeKeyMapping("key.switchgear.variants", GLFW.GLFW_KEY_LEFT_ALT, "key.categories.switchgear");
    /** [ticks] so that a short press for something else does not open it */
    private static final int PICKER_HOLD = 3;
    private static int pickerTicks;

    private static SliderTarget held;
    private static int ticks;

    private static SliderTarget aimedAt(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || player.isSpectator() || !player.mayBuild()
                || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK)
            return null;
        return SliderTarget.find(mc.level, player, player.getMainHandItem(), hit);
    }

    static void onKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem())
            return;
        if (held == null && isPickerDown() && event.getHand() == InteractionHand.MAIN_HAND && chooseVariant(Minecraft.getInstance())) {
            event.setSwingHand(false);
            event.setCanceled(true);
            return;
        }
        // The key repeats while it is held.
        if (held == null) {
            held = aimedAt(Minecraft.getInstance());
            ticks = 0;
        }
        if (held != null) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    /** Also while a screen is open, when the key mappings of the game stand still. */
    private static boolean isPickerDown() {
        InputConstants.Key key = PICKER.getKey();
        long window = Minecraft.getInstance().getWindow().getWindow();
        return !PICKER.isUnbound() && (key.getType() == InputConstants.Type.MOUSE ? GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS
                : InputConstants.isKeyDown(window, key.getValue()));
    }

    private static boolean chooseVariant(Minecraft mc) {
        return chooseVariant(mc, SliderClient::isPickerDown);
    }

    /** Shows the family of the item in the hand as long as something is held. @return whether it has one */
    public static boolean chooseVariant(Minecraft mc, BooleanSupplier held) {
        if (mc.player == null || mc.screen != null || mc.player.isSpectator())
            return false;
        ItemStack stack = mc.player.getMainHandItem();
        if (StyleScreen.fits(stack)) {
            pickerTicks = PICKER_HOLD;
            mc.setScreen(new StyleScreen(stack, held));
            return true;
        }
        Variants family = Variants.of(stack.getItem());
        if (family == null)
            return false;
        Item item = stack.getItem();
        pickerTicks = PICKER_HOLD;
        mc.setScreen(new VariantScreen(family, stack, held, (choice, style) -> PacketDistributor.sendToServer(new VariantPayload(item, choice, style))));
        return true;
    }

    static void tooltip(ItemTooltipEvent event) {
        if (Variants.of(event.getItemStack().getItem()) != null || StyleScreen.fits(event.getItemStack()))
            event.getToolTip().add(Component.translatable("switchgear.variant.tooltip", PICKER.getTranslatedKeyMessage()).withStyle(ChatFormatting.GOLD));
    }

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        // Opens once, and not again before the key was let go.
        if (!isPickerDown())
            pickerTicks = 0;
        else if (mc.screen == null && pickerTicks < PICKER_HOLD && ++pickerTicks == PICKER_HOLD && held == null)
            chooseVariant(mc);
        if (mc.screen != null || mc.player == null) {
            held = null;
            return;
        }
        SliderTarget target = aimedAt(mc);
        if (held == null) {
            if (target != null)
                CreateClient.VALUE_SETTINGS_HANDLER.showHoverTip(List.of(target.slider().title().copy(),
                        CreateLang.translateDirect("gui.value_settings.hold_to_edit")));
            return;
        }
        if (!held.sameButton(target)) {
            held = null;
        } else if (!mc.options.keyUse.isDown()) {
            held = null;
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult) mc.hitResult);
            mc.player.swing(InteractionHand.MAIN_HAND);
        } else if (++ticks >= HOLD) {
            held = null;
            mc.setScreen(new SliderScreen(target));
        }
    }
}
