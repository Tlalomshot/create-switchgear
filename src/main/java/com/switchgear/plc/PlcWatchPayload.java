package com.switchgear.plc;

import com.switchgear.Switchgear;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Sent again and again while the window of a program is open. The answer is a {@link PlcLivePayload}. */
public record PlcWatchPayload(BlockPos pos) implements CustomPacketPayload {
    public static final Type<PlcWatchPayload> TYPE = new Type<>(Switchgear.rl("plc_watch"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlcWatchPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PlcWatchPayload::pos,
            PlcWatchPayload::new);

    @Override
    public Type<PlcWatchPayload> type() {
        return TYPE;
    }

    public static void handle(PlcWatchPayload payload, IPayloadContext context) {
        PlcLivePayload answer = payload.answer(context.player());
        if (answer != null)
            context.reply(answer);
    }

    /** Null for a PLC that is out of reach. */
    public PlcLivePayload answer(Player player) {
        PlcDevice plc = PlcProgramPayload.find(player, pos);
        return plc == null ? null : new PlcLivePayload(pos, plc.powered, plc.live());
    }
}