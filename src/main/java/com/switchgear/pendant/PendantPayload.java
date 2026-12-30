package com.switchgear.pendant;

import com.switchgear.Switchgear;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The buttons that a player holds on the pendant in the main hand, and 16 when the mushroom button was pushed. */
public record PendantPayload(int buttons) implements CustomPacketPayload {
    public static final int STOP = 16;
    public static final Type<PendantPayload> TYPE = new Type<>(Switchgear.rl("pendant"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PendantPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, PendantPayload::buttons, PendantPayload::new);

    @Override
    public Type<PendantPayload> type() {
        return TYPE;
    }

    public static void handle(PendantPayload payload, IPayloadContext context) {
        payload.apply(context.player());
    }

    /** Only for the one who has it in the hand. */
    public boolean apply(Player player) {
        if (player.isSpectator() || !player.getMainHandItem().is(Switchgear.PENDANT_REMOTE.get())
                || !(PendantBlockEntity.of(player.level(), player.getMainHandItem()) instanceof PendantBlockEntity pendant) || !player.getUUID().equals(pendant.holder()))
            return false;
        pendant.press(buttons & 15, (buttons & STOP) != 0);
        return true;
    }
}