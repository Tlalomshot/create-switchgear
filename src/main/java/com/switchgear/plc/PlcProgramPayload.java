package com.switchgear.plc;

import com.switchgear.Switchgear;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Sent when a player saves a program. */
public record PlcProgramPayload(BlockPos pos, String program) implements CustomPacketPayload {
    public static final Type<PlcProgramPayload> TYPE = new Type<>(Switchgear.rl("plc_program"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlcProgramPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PlcProgramPayload::pos,
            ByteBufCodecs.stringUtf8(PlcProgram.MAX_LENGTH), PlcProgramPayload::program,
            PlcProgramPayload::new);

    @Override
    public Type<PlcProgramPayload> type() {
        return TYPE;
    }

    public static void handle(PlcProgramPayload payload, IPayloadContext context) {
        payload.apply(context.player());
    }

    /** @return the PLC of a panel in reach, or null */
    public static PlcDevice find(Player player, BlockPos pos) {
        return player.level().isLoaded(pos) && player.canInteractWithBlock(pos, 4)
                && player.level().getBlockEntity(pos) instanceof ElectricalPanelBlockEntity panel
                && panel.getAttachments()[ElectricalPanelSlot.FULL_SLOT.ordinal()] instanceof PlcDevice plc ? plc : null;
    }

    /** Checks everything, because the packet comes from outside. */
    public boolean apply(Player player) {
        PlcDevice plc = player.mayBuild() ? find(player, pos) : null;
        if (plc == null)
            return false;
        plc.setSource(program);
        player.displayClientMessage(Component.translatable("switchgear.plc.saved").withStyle(ChatFormatting.GREEN), true);
        return true;
    }
}