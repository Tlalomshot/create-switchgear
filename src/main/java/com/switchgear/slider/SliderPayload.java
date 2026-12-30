package com.switchgear.slider;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.switchgear.Switchgear;
import com.switchgear.door.DoorBlock;
import com.switchgear.field.FieldBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Sent when a player lets go of a slider. */
public record SliderPayload(BlockPos pos, int part, int id, int value) implements CustomPacketPayload {
    public static final Type<SliderPayload> TYPE = new Type<>(Switchgear.rl("slider"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SliderPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SliderPayload::pos,
            ByteBufCodecs.VAR_INT, SliderPayload::part,
            ByteBufCodecs.VAR_INT, SliderPayload::id,
            ByteBufCodecs.VAR_INT, SliderPayload::value,
            SliderPayload::new);

    @Override
    public Type<SliderPayload> type() {
        return TYPE;
    }

    public static void handle(SliderPayload payload, IPayloadContext context) {
        payload.apply(context.player());
    }

    /** Checks everything, because the packet comes from outside. */
    public boolean apply(Player player) {
        if (!(player.level() instanceof ServerLevel level) || !level.isLoaded(pos) || !player.mayBuild() || player.isSpectator()
                || !player.canInteractWithBlock(pos, 4))
            return false;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock door)
            return door.slide(level, pos, state, player, id, value);
        if (state.getBlock() instanceof FieldBlock field)
            return id == 0 && field.slide(level, pos, state, player, value);
        if (state.getBlock() instanceof com.switchgear.light.LightSwitchBlock dimmer)
            return id == 0 && dimmer.slide(level, pos, state, value);
        if (!(level.getBlockEntity(pos) instanceof ElectricalPanelBlockEntity panel))
            return false;
        PanelAttachment[] devices = panel.getAttachments();
        if (part < 0 || part >= devices.length || !(devices[part] instanceof Adjustable device) || !device.slide(player, id, value))
            return false;
        panel.sendData();
        return true;
    }
}
