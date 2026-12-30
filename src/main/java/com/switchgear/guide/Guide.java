package com.switchgear.guide;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Compares a circuit with the wires that are there. Works on both sides. */
public class Guide {
    /** What to do next. */
    public enum Kind {
        /** Choose the next part. */
        PICK,
        /** Connect two terminals. */
        WIRE,
        /** Two terminals are connected that must not be. */
        WRONG,
        /** A part is gone, or has no such terminal. */
        MISSING,
        DONE
    }

    /**
     * @param part the one to choose, or the one with a problem
     * @param from and to the terminals, null without any
     * @param done of all the wires
     */
    public record Next(Kind kind, int part, InWorldNode from, InWorldNode to, Component fromName, Component toName, boolean power, int done, int all) {
        static Next at(Kind kind, int part, int done, int all) {
            return new Next(kind, part, null, null, null, null, false, done, all);
        }
    }

    /** Devices that only pass the current on. Wires may go through them. */
    private static final String PASSING = "terminal_block(_slim)?|phase_lamps|rcd_.*|line_reactor_.*|cable_duct";

    private Guide() {
    }

    private static PanelAttachment attachment(Level level, GuideState.Target target) {
        if (target.slot() < 0 || !(level.getBlockEntity(target.pos()) instanceof ElectricalPanelBlockEntity panel))
            return null;
        PanelAttachment[] all = panel.getAttachments();
        return all == null || target.slot() >= all.length ? null : all[target.slot()];
    }

    /** @return id of the item, or null if there is nothing any more */
    public static String idOf(Level level, GuideState.Target target) {
        if (target.slot() >= 0) {
            PanelAttachment attachment = attachment(level, target);
            return attachment == null ? null : BuiltInRegistries.ITEM.getKey(attachment.type.item.asItem()).getPath();
        }
        BlockState state = level.getBlockState(target.pos());
        return state.getBlock() instanceof ElectricalDeviceBlock<?> ? BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath() : null;
    }

    /** Devices in a panel count their own terminals from 0. */
    private static Component label(Level level, PanelAttachment attachment, ElectricalDeviceBlock<?> block, BlockState state, InWorldNode node) {
        return attachment != null ? attachment.getNodeLabel(level, node.sourcePos(), state, List.of(attachment.nodes).indexOf(node)) : block.getNodeLabel(level, node.sourcePos(), state, node.id());
    }

    /** Its terminals by the end of their language keys. */
    static Map<String, InWorldNode> terminals(Level level, GuideState.Target target) {
        Map<String, InWorldNode> terminals = new HashMap<>();
        BlockState state = level.getBlockState(target.pos());
        if (!(state.getBlock() instanceof ElectricalDeviceBlock<?> block))
            return terminals;
        List<InWorldNode> nodes = new ArrayList<>();
        PanelAttachment attachment = attachment(level, target);
        if (attachment != null && attachment.nodes != null)
            nodes.addAll(List.of(attachment.nodes));
        else if (target.slot() < 0)
            block.getNodePositions(level, target.pos(), state).keySet().stream().sorted().forEach(id -> nodes.add(new InWorldNode(id, target.pos())));
        for (InWorldNode node : nodes) {
            Component label = label(level, attachment, block, state, node);
            if (label != null && label.getContents() instanceof TranslatableContents text && text.getKey().startsWith("switchgear.node."))
                terminals.putIfAbsent(text.getKey().substring("switchgear.node.".length()), node);
        }
        return terminals;
    }

    /** Supplies have different names for the same thing. */
    private static InWorldNode find(Map<String, InWorldNode> terminals, String name) {
        String[] names = switch (name) {
            case "L1", "L2", "L3" -> {
                String number = name.substring(1);
                yield new String[]{"l" + number + "_out", "t" + number, "l" + number};
            }
            case "N" -> new String[]{"n_out", "n"};
            case "PE" -> new String[]{"pe"};
            default -> new String[]{name};
        };
        for (String one : names)
            if (terminals.containsKey(one))
                return terminals.get(one);
        return null;
    }

    private static class Nets {
        private final Map<InWorldNode, InWorldNode> parents = new HashMap<>();

        InWorldNode root(InWorldNode node) {
            InWorldNode parent = parents.getOrDefault(node, node);
            if (parent.equals(node))
                return node;
            InWorldNode root = root(parent);
            parents.put(node, root);
            return root;
        }

        void join(InWorldNode a, InWorldNode b) {
            InWorldNode x = root(a), y = root(b);
            if (!x.equals(y))
                parents.put(x, y);
        }

        boolean joined(InWorldNode a, InWorldNode b) {
            return root(a).equals(root(b));
        }
    }

    private record Ends(InWorldNode from, InWorldNode to, GuideScheme.Wire wire) {
    }

    private static Component name(Level level, GuideState state, String part, InWorldNode node) {
        GuideState.Target target = state.targets().get(state.circuit().indexOf(part));
        BlockState block = level.getBlockState(target.pos());
        PanelAttachment attachment = attachment(level, target);
        Component terminal = label(level, attachment, (ElectricalDeviceBlock<?>) block.getBlock(), block, node);
        return Component.empty().append(state.circuit().parts.get(state.circuit().indexOf(part)).label()).append(" ").append(terminal);
    }

    /** @param connections all wires of the level */
    public static Next next(Level level, GuideState state, Collection<InWorldNodeConnection> connections) {
        GuideScheme scheme = state.circuit();
        if (!state.complete())
            return Next.at(Kind.PICK, state.targets().size(), state.targets().size(), scheme.parts.size());

        List<Map<String, InWorldNode>> terminals = new ArrayList<>();
        for (int i = 0; i < scheme.parts.size(); i++) {
            String id = idOf(level, state.targets().get(i));
            if (id == null || !id.matches(scheme.parts.get(i).ids()))
                return Next.at(Kind.MISSING, i, 0, scheme.wires.size());
            terminals.add(terminals(level, state.targets().get(i)));
        }
        List<Ends> ends = new ArrayList<>();
        Nets wanted = new Nets();
        Map<InWorldNode, String> parts = new HashMap<>();
        for (GuideScheme.Wire wire : scheme.wires) {
            int a = scheme.indexOf(wire.fromPart()), b = scheme.indexOf(wire.toPart());
            InWorldNode from = find(terminals.get(a), wire.fromTerminal()), to = find(terminals.get(b), wire.toTerminal());
            if (from == null || to == null) {
                // Not every supply has an earth.
                if (wire.fromTerminal().equals("PE"))
                    continue;
                return Next.at(Kind.MISSING, from == null ? a : b, 0, scheme.wires.size());
            }
            ends.add(new Ends(from, to, wire));
            wanted.join(from, to);
            parts.putIfAbsent(from, wire.fromPart());
            parts.putIfAbsent(to, wire.toPart());
        }

        Nets real = new Nets();
        Set<BlockPos> touched = new HashSet<>();
        for (InWorldNodeConnection connection : connections) {
            real.join(connection.node1(), connection.node2());
            touched.add(connection.node1().sourcePos());
            touched.add(connection.node2().sourcePos());
        }
        for (BlockPos pos : touched)
            if (level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof ElectricalPanelBlock && level.getBlockEntity(pos) instanceof ElectricalPanelBlockEntity panel && panel.getAttachments() != null)
                for (PanelAttachment part : panel.getAttachments())
                    if (part != null && part.nodes != null)
                        pass(part, real);

        // The neutral and the earth may be joined, everything else that belongs apart may not.
        Set<InWorldNode> earthed = new HashSet<>();
        for (String name : new String[]{"N", "PE"}) {
            InWorldNode node = find(terminals.getFirst(), name);
            if (node != null)
                earthed.add(wanted.root(node));
        }
        InWorldNodeConnection culprit = null;
        for (InWorldNodeConnection c : connections)
            if (parts.containsKey(c.node1()) && parts.containsKey(c.node2()) && isWrong(wanted, earthed, c.node1(), c.node2()))
                culprit = c;
        if (culprit != null)
            return wrong(level, state, parts, culprit.node1(), culprit.node2(), scheme.wires.size());
        List<InWorldNode> all = new ArrayList<>(parts.keySet());
        for (int i = 0; i < all.size(); i++)
            for (int k = i + 1; k < all.size(); k++)
                if (real.joined(all.get(i), all.get(k)) && isWrong(wanted, earthed, all.get(i), all.get(k)))
                    return wrong(level, state, parts, all.get(i), all.get(k), scheme.wires.size());

        int done = 0;
        Ends first = null;
        for (Ends e : ends)
            if (real.joined(e.from, e.to))
                done++;
            else if (first == null)
                first = e;
        if (first == null)
            return Next.at(Kind.DONE, 0, done, ends.size());
        return new Next(Kind.WIRE, 0, first.from, first.to, name(level, state, first.wire.fromPart(), first.from), name(level, state, first.wire.toPart(), first.to), first.wire.power(), done, ends.size());
    }

    private static boolean isWrong(Nets wanted, Set<InWorldNode> earthed, InWorldNode a, InWorldNode b) {
        return !wanted.joined(a, b) && !(earthed.contains(wanted.root(a)) && earthed.contains(wanted.root(b)));
    }

    private static Next wrong(Level level, GuideState state, Map<InWorldNode, String> parts, InWorldNode a, InWorldNode b, int all) {
        return new Next(Kind.WRONG, 0, a, b, name(level, state, parts.get(a), a), name(level, state, parts.get(b), b), false, 0, all);
    }

    private static void pass(PanelAttachment part, Nets nets) {
        String id = BuiltInRegistries.ITEM.getKey(part.type.item.asItem()).getPath();
        if (id.matches("busbar(_slim)?"))
            for (int i = 1; i < part.nodes.length; i++)
                nets.join(part.nodes[0], part.nodes[i]);
        else if (id.matches(PASSING))
            for (int i = 0; i < part.nodes.length / 2; i++)
                nets.join(part.nodes[i], part.nodes[i + part.nodes.length / 2]);
    }
}
