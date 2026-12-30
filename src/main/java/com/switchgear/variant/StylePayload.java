package com.switchgear.variant;

import com.simibubi.create.AllSoundEvents;
import com.switchgear.Switchgear;
import com.switchgear.door.DoorStyle;
import com.switchgear.light.HomeStyle;
import com.switchgear.socket.SocketStyle;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Sent when a player chose another look for the doors, sockets, plugs or lamps in the main hand. */
public record StylePayload(int style) implements CustomPacketPayload {
    public static final Type<StylePayload> TYPE = new Type<>(Switchgear.rl("style"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StylePayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, StylePayload::style, StylePayload::new);

    @Override
    public Type<StylePayload> type() {
        return TYPE;
    }

    public static void handle(StylePayload payload, IPayloadContext context) {
        payload.apply(context.player());
    }

    /** Checks everything, because the packet comes from outside. */
    public boolean apply(Player player) {
        ItemStack stack = player.getMainHandItem();
        boolean door = DoorStyle.fits(stack);
        if (!player.isSpectator() && HomeStyle.fits(stack) && style >= 0 && style < HomeStyle.values().length) {
            HomeStyle.values()[style].set(stack);
            AllSoundEvents.SCROLL_VALUE.playOnServer(player.level(), player.blockPosition(), 0.6f, 1.2f);
            return true;
        }
        if (player.isSpectator() || !door && !SocketStyle.fits(stack) || style < 0 || style >= (door ? DoorStyle.values().length : SocketStyle.values().length))
            return false;
        if (door)
            DoorStyle.values()[style].set(stack);
        else
            SocketStyle.values()[style].set(stack);
        AllSoundEvents.SCROLL_VALUE.playOnServer(player.level(), player.blockPosition(), 0.6f, 1.2f);
        return true;
    }
}