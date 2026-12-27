package com.switchgear.cable;

import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.WireType;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.george_vi.electroenergetics.simulation.infrastructure.WireData;
import com.simibubi.create.AllSoundEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Paints the insulated wires at a component by the names of its terminals. */
public class PhaseMarkerItem extends Item {
    public PhaseMarkerItem(Properties properties) {
        super(properties);
    }

    /** @param name of a terminal, as in its language key. @return null if it has no color of its own */
    public static DyeColor color(String name) {
        return switch (name.replaceFirst("^(mains|gen)_", "").replaceFirst("_(in|out)$", "")) {
            case "l", "l1", "t1", "u", "p1" -> DyeColor.BROWN;
            case "l2", "t2", "v" -> DyeColor.BLACK;
            case "l3", "t3", "w" -> DyeColor.GRAY;
            case "n", "n_opt", "ups_n", "p2" -> DyeColor.BLUE;
            case "pe" -> DyeColor.LIME;
            case "plus", "v_plus" -> DyeColor.RED;
            case "minus", "v_minus" -> DyeColor.LIGHT_BLUE;
            default -> null;
        };
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        BlockPos pos = context.getClickedPos();
        BlockState state = context.getLevel().getBlockState(pos);
        if (!(state.getBlock() instanceof ElectricalDeviceBlock<?> block))
            return InteractionResult.PASS;
        if (!(context.getLevel() instanceof ServerLevel level))
            return InteractionResult.SUCCESS;
        InfrastructureSavedData wires = InfrastructureSavedData.load(level);
        int painted = 0;
        int bare = 0;
        for (int id : block.getNodePositions(level, pos, state).keySet()) {
            InWorldNode node = new InWorldNode(id, pos);
            DyeColor color = !wires.hasNode(node) || !(block.getNodeLabel(level, pos, state, id) instanceof Component label)
                    || !(label.getContents() instanceof TranslatableContents text) || !text.getKey().startsWith("switchgear.node.")
                    ? null : color(text.getKey().substring("switchgear.node.".length()));
            if (color == null)
                continue;
            for (InWorldNodeConnection connection : List.copyOf(wires.getConnections(node))) {
                WireData data = wires.getConnectionData(connection);
                if (data == null || data.wireType().isDecorative())
                    continue;
                if (!(data.wireType() instanceof WireType.Dyeable wire)) {
                    bare++;
                } else if (wire.getColor() != color) {
                    wires.setConnectionData(connection, new WireData(wire.getDyed(color), data.temperature(), data.attachments(), data.length));
                    painted++;
                }
            }
        }
        Player player = context.getPlayer();
        if (player != null)
            player.displayClientMessage(painted > 0 ? Component.translatable("switchgear.phase_marker.painted", painted).withStyle(ChatFormatting.GREEN)
                    : Component.translatable("switchgear.phase_marker." + (bare > 0 ? "bare" : "nothing")).withStyle(ChatFormatting.GOLD), true);
        if (painted > 0)
            AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 0.6f, 1.6f);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("switchgear.phase_marker.tooltip").withStyle(ChatFormatting.GRAY));
    }
}