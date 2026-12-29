package com.switchgear.guide;

import com.switchgear.Switchgear;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/** Sent when a player chose a circuit. The guide may be in any hand. */
public record GuidePayload(int scheme) implements CustomPacketPayload {
    public static final Type<GuidePayload> TYPE = new Type<>(Switchgear.rl("guide"));
    public static final StreamCodec<ByteBuf, GuidePayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, GuidePayload::scheme, GuidePayload::new);

    @Override
    public Type<GuidePayload> type() {
        return TYPE;
    }

    public static void handle(GuidePayload payload, IPayloadContext context) {
        payload.apply(context.player());
    }

    public boolean apply(Player player) {
        ItemStack stack = player.getMainHandItem().getItem() instanceof GuideItem ? player.getMainHandItem() : player.getOffhandItem();
        if (player.isSpectator() || !(stack.getItem() instanceof GuideItem) || scheme < 0 || scheme >= GuideScheme.values().length)
            return false;
        stack.set(Switchgear.GUIDE_STATE.get(), new GuideState(scheme, List.of()));
        return true;
    }
}
