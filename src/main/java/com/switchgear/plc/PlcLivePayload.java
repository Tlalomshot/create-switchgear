package com.switchgear.plc;

import com.switchgear.Switchgear;
import com.switchgear.client.PlcScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/** The values of a running program, for the player who is looking at it. */
public record PlcLivePayload(BlockPos pos, boolean powered, List<Integer> values) implements CustomPacketPayload {
    public static final Type<PlcLivePayload> TYPE = new Type<>(Switchgear.rl("plc_live"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlcLivePayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PlcLivePayload::pos,
            ByteBufCodecs.BOOL, PlcLivePayload::powered,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(128)), PlcLivePayload::values,
            PlcLivePayload::new);

    @Override
    public Type<PlcLivePayload> type() {
        return TYPE;
    }

    public static void handle(PlcLivePayload payload, IPayloadContext context) {
        PlcScreen.show(payload);
    }
}