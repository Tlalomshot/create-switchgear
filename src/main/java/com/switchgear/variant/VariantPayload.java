package com.switchgear.variant;

import com.simibubi.create.AllSoundEvents;
import com.switchgear.Switchgear;
import com.switchgear.motor.MotorItem;
import com.switchgear.motor.MotorStyle;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Sent when a player chose another variant of the item in the main hand.
 *
 * @param item  what was in the hand then
 * @param style of a motor, see {@link MotorStyle}, or {@link #KEEP}
 */
public record VariantPayload(Item item, int choice, int style) implements CustomPacketPayload {
    public static final int KEEP = -1;
    public static final Type<VariantPayload> TYPE = new Type<>(Switchgear.rl("variant"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VariantPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.registry(Registries.ITEM), VariantPayload::item,
            ByteBufCodecs.VAR_INT, VariantPayload::choice,
            ByteBufCodecs.VAR_INT, VariantPayload::style,
            VariantPayload::new);

    public VariantPayload(Item item, int choice) {
        this(item, choice, KEEP);
    }

    @Override
    public Type<VariantPayload> type() {
        return TYPE;
    }

    public static void handle(VariantPayload payload, IPayloadContext context) {
        payload.apply(context.player());
    }

    /** Checks everything, because the packet comes from outside. */
    public boolean apply(Player player) {
        ItemStack stack = player.getMainHandItem();
        Variants family = Variants.of(stack.getItem());
        if (player.isSpectator() || family == null || !stack.is(item))
            return false;
        if (style != KEEP && (style < 0 || style >= MotorStyle.values().length || !(stack.getItem() instanceof MotorItem)))
            return false;
        ItemStack changed = family.change(stack, choice);
        if (changed == null)
            return false;
        if (style != KEEP)
            MotorStyle.values()[style].set(changed);
        player.setItemInHand(InteractionHand.MAIN_HAND, changed);
        AllSoundEvents.SCROLL_VALUE.playOnServer(player.level(), player.blockPosition(), 0.6f, 1.2f);
        return true;
    }
}
