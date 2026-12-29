package com.switchgear.socket;

import com.switchgear.Switchgear;
import com.switchgear.door.DoorBlock;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorRearBlock;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.simibubi.create.AllSoundEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** First used on the terminals of a machine, L1, L2 and L3 or L and N, and then on a socket. */
public class PlugItem extends Item {
    public static final int MAX_DISTANCE = 12;

    public final SocketKind kind;

    public PlugItem(Properties properties, SocketKind kind) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(Switchgear.PLUG_MACHINE.get());
    }

    /** @return the terminals of the machine without its earth, or null if this plug does not fit */
    private static int[] terminals(Level level, BlockPos pos, SocketKind kind) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ElectricalDeviceBlock<?> block)
                || block instanceof ElectricalPanelBlock || block instanceof DoorBlock || block instanceof SocketBlock)
            return null;
        int[] nodes = block.getNodePositions(level, pos, state).keySet().stream().mapToInt(Integer::intValue)
                .filter(id -> !(block instanceof MotorBlock motor) || id < motor.kind.earthNode()).sorted().toArray();
        return nodes.length == kind.machineNodes ? nodes : null;
    }

    /** @return null if the machine is not there anymore, or another one */
    private static int[] chosen(Level level, BlockPos pos, List<Integer> chosen) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof ElectricalDeviceBlock<?> block && block.getNodePositions(level, pos, state).keySet().containsAll(chosen)
                ? chosen.stream().mapToInt(Integer::intValue).toArray() : null;
    }

    private static void deny(Level level, BlockPos pos, Player player, String key) {
        AllSoundEvents.DENY.playOnServer(level, pos);
        player.displayClientMessage(Component.translatable("switchgear.plug." + key, MAX_DISTANCE).withStyle(ChatFormatting.RED), true);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown() || !stack.has(Switchgear.PLUG_MACHINE.get()))
            return super.use(level, player, hand);
        forget(stack);
        if (!level.isClientSide())
            player.displayClientMessage(Component.translatable("switchgear.cable.cancelled"), true);
        return InteractionResultHolder.success(stack);
    }

    private static void forget(ItemStack stack) {
        stack.remove(Switchgear.PLUG_MACHINE.get());
        stack.remove(Switchgear.PLUG_NODES.get());
    }

    /** What the terminals are called, in the order in which they are clicked. */
    public static String[] cores(SocketKind kind) {
        return kind.machineNodes == 3 ? new String[]{"L1", "L2", "L3"} : new String[]{"L", "N"};
    }

    /** Remembers one terminal of the machine after the other. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof MotorRearBlock)
            pos = MotorRearBlock.motorPos(pos, state);
        if (player == null || !(level.getBlockState(pos).getBlock() instanceof ElectricalDeviceBlock<?>))
            return InteractionResult.PASS;
        if (level.isClientSide())
            return InteractionResult.SUCCESS;
        ItemStack stack = context.getItemInHand();
        InWorldNode node = InWorldNode.closestNode(level, pos, level.getBlockState(pos), 1.5f, context.getClickLocation());
        if (node == null) {
            deny(level, pos, player, "no_terminal");
            return InteractionResult.FAIL;
        }
        if (level.getBlockState(pos).getBlock() instanceof MotorBlock motor && node.id() == motor.kind.earthNode()) {
            deny(level, pos, player, "earth");
            return InteractionResult.FAIL;
        }
        List<Integer> before = pos.equals(stack.get(Switchgear.PLUG_MACHINE.get())) ? stack.getOrDefault(Switchgear.PLUG_NODES.get(), List.of()) : List.of();
        String[] cores = cores(kind);
        // After the last one it starts again.
        List<Integer> chosen = new java.util.ArrayList<>(before.size() < cores.length ? before : List.of());
        if (chosen.contains(node.id())) {
            deny(level, pos, player, "same_terminal");
            return InteractionResult.FAIL;
        }
        chosen.add(node.id());
        stack.set(Switchgear.PLUG_MACHINE.get(), pos.immutable());
        stack.set(Switchgear.PLUG_NODES.get(), List.copyOf(chosen));
        AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 0.6f, 1.2f);
        player.displayClientMessage(chosen.size() == cores.length ? Component.translatable("switchgear.plug.now_socket").withStyle(ChatFormatting.GREEN)
                : Component.translatable("switchgear.cable.next", cores[chosen.size() - 1], cores[chosen.size()]).withStyle(ChatFormatting.GOLD), true);
        return InteractionResult.SUCCESS;
    }

    /** Called when the plug is used on a socket. */
    static void plugIn(ItemStack stack, ServerLevel level, BlockPos socket, SocketDevice device, Player player) {
        PlugItem plug = (PlugItem) stack.getItem();
        BlockPos machine = stack.get(Switchgear.PLUG_MACHINE.get());
        if (plug.kind != device.kind.plug()) {
            deny(level, socket, player, "wrong_socket");
            return;
        }
        if (device.machine() != null) {
            deny(level, socket, player, "occupied");
            return;
        }
        if (machine == null) {
            deny(level, socket, player, "machine_first");
            return;
        }
        if (machine.distSqr(socket) > MAX_DISTANCE * MAX_DISTANCE) {
            deny(level, socket, player, "too_far");
            return;
        }
        List<Integer> chosen = stack.get(Switchgear.PLUG_NODES.get());
        if (chosen != null && chosen.size() < plug.kind.machineNodes) {
            AllSoundEvents.DENY.playOnServer(level, socket);
            player.displayClientMessage(Component.translatable("switchgear.plug.missing", cores(plug.kind)[chosen.size()]).withStyle(ChatFormatting.RED), true);
            return;
        }
        int[] nodes = chosen == null ? terminals(level, machine, plug.kind) : chosen(level, machine, chosen);
        if (nodes == null) {
            forget(stack);
            deny(level, socket, player, "wrong_machine");
            return;
        }
        BlockState socketState = level.getBlockState(socket);
        BlockState machineState = level.getBlockState(machine);
        ((ElectricalDeviceBlock<?>) socketState.getBlock()).ensureNodesExist(level, socket, socketState);
        ((ElectricalDeviceBlock<?>) machineState.getBlock()).ensureNodesExist(level, machine, machineState);
        device.plugIn(machine, nodes);
        forget(stack);
        if (!player.isCreative())
            stack.shrink(1);
        CEESoundEvents.playOnServer(level, socket, CEESoundEvents.CONTACT_CLOSE.get(), 0.8f, 0.8f);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("switchgear.tooltip.plug", kind.amps).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.plug.use", String.join(", ", cores(kind))).withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.cable.cancel").withStyle(ChatFormatting.DARK_GRAY));
    }
}