package com.switchgear.wiretag;

import com.switchgear.Switchgear;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** What the next tag from the main hand will say. */
public record WireTagTextPayload(String text) implements CustomPacketPayload {
    public static final Type<WireTagTextPayload> TYPE = new Type<>(Switchgear.rl("wire_tag_text"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WireTagTextPayload> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(16), WireTagTextPayload::text, WireTagTextPayload::new);

    @Override
    public Type<WireTagTextPayload> type() {
        return TYPE;
    }

    public static void handle(WireTagTextPayload payload, IPayloadContext context) {
        payload.apply(context.player());
    }

    public boolean apply(Player player) {
        if (player.isSpectator() || !(player.getMainHandItem().getItem() instanceof WireTagItem))
            return false;
        player.getMainHandItem().set(Switchgear.TAG_TEXT.get(), WireTag.clean(text));
        return true;
    }
}