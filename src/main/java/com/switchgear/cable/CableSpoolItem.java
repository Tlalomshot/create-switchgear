package com.switchgear.cable;

import com.george_vi.electroenergetics.CEEDataComponents;
import com.george_vi.electroenergetics.CEEItems;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.content.wire_spool.WireSpoolItem;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.simibubi.create.AllSoundEvents;
import com.switchgear.Switchgear;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Either goes from one cable terminal to another at once, or core by core to any terminals: first all of one end,
 * L1, L2, L3, N and PE for one with five cores, and then the same at the other.
 */
public class CableSpoolItem extends WireSpoolItem {
    /** [blocks] between the terminals of one end */
    private static final double SPREAD = 2;

    public final CableKind kind;

    public CableSpoolItem(Properties properties, CableKind kind) {
        super(properties, PanoWires.WHOLE.get(kind));
        this.kind = kind;
    }

    private static CableDraft draft(ItemStack stack) {
        return stack.get(Switchgear.CABLE_DRAFT.get());
    }

    private static void forget(ItemStack stack, Level level, Player player) {
        if (draft(stack) == null)
            return;
        stack.remove(Switchgear.CABLE_DRAFT.get());
        // Otherwise the spool says so itself.
        if (!stack.has(CEEDataComponents.SELECTED_NODE) && !level.isClientSide())
            player.displayClientMessage(Component.translatable("switchgear.cable.cancelled"), true);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player.isShiftKeyDown())
            forget(player.getItemInHand(hand), level, player);
        return super.use(level, player, hand);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return super.isFoil(stack) || draft(stack) != null;
    }

    private static InteractionResult deny(UseOnContext context, String key, Object... values) {
        AllSoundEvents.DENY.playOnServer(context.getLevel(), context.getClickedPos());
        context.getPlayer().displayClientMessage(Component.translatable("switchgear.cable." + key, values).withStyle(ChatFormatting.RED), true);
        return InteractionResult.FAIL;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        BlockState state = level.getBlockState(context.getClickedPos());
        if (player == null || !(state.getBlock() instanceof ElectricalDeviceBlock<?>))
            return super.useOn(context);
        if (player.isShiftKeyDown()) {
            forget(stack, level, player);
            return super.useOn(context);
        }
        if (!(level instanceof ServerLevel server))
            return InteractionResult.SUCCESS;
        InWorldNode node = InWorldNode.closestNode(level, context.getClickedPos(), state, 1.5f, context.getClickLocation());
        if (node == null)
            return deny(context, "no_terminal");
        CableEnd end = CableEnd.find(server, node);
        CableDraft draft = draft(stack);

        // From one cable terminal to another it is a single cable, as ever.
        if (end != null && (draft == null && stack.has(CEEDataComponents.SELECTED_NODE) || draft != null && draft.gland().isPresent() && draft.second().isEmpty())) {
            InteractionResult result = super.useOn(context);
            if (!stack.has(CEEDataComponents.SELECTED_NODE))
                stack.remove(Switchgear.CABLE_DRAFT.get());
            return result;
        }
        if (draft == null) {
            if (end == null)
                return add(context, server, CableDraft.start(kind), node);
            draft = CableDraft.from(kind, node, end.cores());
            keep(stack, server, draft);
            say(context, draft, null);
            return InteractionResult.SUCCESS;
        }
        List<InWorldNode> chosen = draft.current();
        boolean again = !chosen.isEmpty() && chosen.getLast().equals(node);
        if (!draft.ready()) {
            if (!again && end == null && !isFar(level, chosen, node))
                return add(context, server, draft, node);
            // The same terminal again, or one that is somewhere else: this end is complete.
            if (chosen.size() < CableDraft.FEWEST)
                return deny(context, "too_few", CableDraft.NAMES[draft.next()]);
            draft = draft.finished();
            keep(stack, server, draft);
            if (again) {
                say(context, draft, null);
                return InteractionResult.SUCCESS;
            }
        }
        if (end != null) {
            if (!draft.second().isEmpty())
                return deny(context, "too_far_apart");
            InWorldNode[] there = end.cores();
            List<InWorldNode> second = new ArrayList<>();
            List<Integer> cores = new ArrayList<>();
            for (int core : draft.firstCores())
                if (there[core] != null) {
                    second.add(there[core]);
                    cores.add(core);
                }
            return finish(context, server, draft, second, cores, Optional.of(node));
        }
        // An entry has more cores than most machines, so its cable may end early.
        if (again && draft.gland().isPresent() && draft.second().size() >= CableDraft.FEWEST)
            return finish(context, server, draft, draft.second(), draft.secondCores(), Optional.empty());
        if (isFar(level, draft.second(), node))
            return deny(context, "too_far_apart");
        return add(context, server, draft, node);
    }

    private InteractionResult add(UseOnContext context, ServerLevel level, CableDraft draft, InWorldNode node) {
        if (draft.first().contains(node) || draft.second().contains(node))
            return deny(context, "same_terminal");
        CableDraft longer = draft.with(node, CableDraft.named(level, node));
        if (longer.isEndFull()) {
            if (longer.ready())
                return finish(context, level, longer, longer.second(), longer.secondCores(), Optional.empty());
            longer = longer.finished();
        }
        keep(context.getItemInHand(), level, longer);
        say(context, longer, draft.ready() ? longer.secondCores() : longer.firstCores());
        return InteractionResult.SUCCESS;
    }

    private static boolean isFar(Level level, List<InWorldNode> chosen, InWorldNode node) {
        if (chosen.isEmpty())
            return false;
        Vec3 a = chosen.getFirst().getPosition(level), b = node.getPosition(level);
        return a == null || b == null || a.distanceTo(b) > SPREAD;
    }

    /** The other end shows where the cable would go. */
    private static void keep(ItemStack stack, ServerLevel level, CableDraft draft) {
        stack.set(Switchgear.CABLE_DRAFT.get(), draft);
        if (draft.ready())
            stack.set(CEEDataComponents.SELECTED_NODE, draft.gland().orElse(draft.first().get(draft.first().size() / 2)));
    }

    private static void say(UseOnContext context, CableDraft draft, List<Integer> done) {
        AllSoundEvents.WRENCH_ROTATE.playOnServer(context.getLevel(), context.getClickedPos());
        String next = CableDraft.NAMES[draft.next()];
        boolean endDone = draft.ready() && draft.second().isEmpty();
        Component text = endDone ? Component.translatable("switchgear.cable.other_end", next)
                : Component.translatable("switchgear.cable." + (done.size() >= CableDraft.FEWEST && (!draft.ready() || draft.gland().isPresent()) ? "next_or_end" : "next"), CableDraft.NAMES[done.getLast()], next);
        context.getPlayer().displayClientMessage(text.copy().withStyle(endDone ? ChatFormatting.GREEN : ChatFormatting.GOLD), true);
    }

    private InteractionResult finish(UseOnContext context, ServerLevel level, CableDraft draft, List<InWorldNode> second, List<Integer> cores, Optional<InWorldNode> gland) {
        List<InWorldNode> first = cores.stream().map(core -> draft.first().get(draft.firstCores().indexOf(core))).toList();
        if (first.size() < CableDraft.FEWEST)
            return deny(context, "nothing_fits");
        Vec3 a = draft.gland().orElse(first.getFirst()).getPosition(level), b = gland.orElse(second.getFirst()).getPosition(level);
        if (a == null || b == null || a.distanceTo(b) > PanoWires.WHOLE.get(kind).get().getMaxLength())
            return deny(context, "too_long", Math.round(PanoWires.WHOLE.get(kind).get().getMaxLength()));
        if (!SplitCables.connect(level, kind, cores, first, second, draft.gland(), gland))
            return deny(context, "already");
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        stack.remove(Switchgear.CABLE_DRAFT.get());
        stack.remove(CEEDataComponents.SELECTED_NODE);
        AllSoundEvents.WRENCH_REMOVE.playOnServer(level, context.getClickedPos());
        if (!player.isCreative()) {
            stack.shrink(1);
            if (!CEEConfigs.server().alternateWirePlacement.get())
                player.getInventory().placeItemBackInInventory(CEEItems.EMPTY_SPOOL.asStack());
        }
        player.displayClientMessage(Component.translatable("switchgear.cable.connected", String.join(", ", cores.stream().map(core -> CableDraft.NAMES[core]).toList())).withStyle(ChatFormatting.GREEN), true);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void interactDetachedNode(InWorldNode node, Player player, Level level, ItemStack stack) {
        // Cables do not end in the air.
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("switchgear.tooltip.cable" + (kind == CableKind.FIVE ? "" : "." + kind.id), Math.round(CableCores.RATED_CURRENT)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.cable.ends", kind.names()).withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.cable.cancel").withStyle(ChatFormatting.DARK_GRAY));
    }
}