package com.switchgear.wiretag;

import com.switchgear.Switchgear;
import com.switchgear.client.WireTagClient;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/** All numbers of the dimension that the player is in. */
public record WireTagsPayload(List<WireTag> tags) implements CustomPacketPayload {
    public static final Type<WireTagsPayload> TYPE = new Type<>(Switchgear.rl("wire_tags"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WireTagsPayload> CODEC = StreamCodec.composite(WireTag.STREAM_CODEC.apply(ByteBufCodecs.list()).cast(), WireTagsPayload::tags, WireTagsPayload::new);

    @Override
    public Type<WireTagsPayload> type() {
        return TYPE;
    }

    public static void handle(WireTagsPayload payload, IPayloadContext context) {
        WireTagClient.receive(payload.tags);
    }
}