package com.switchgear.client;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.foundation.QuadraticWireHelper;
import com.george_vi.electroenergetics.client.WireRenderer;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.WireType;
import com.george_vi.electroenergetics.simulation.infrastructure.WireData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.Switchgear;
import com.switchgear.cable.CableDraft;
import com.switchgear.cable.PanoWires;
import com.switchgear.motor.MotorBlock;
import net.createmod.catnip.data.Pair;
import net.createmod.catnip.outliner.Outliner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The cores of a cable between its end and the terminals, and the terminals that were chosen for one. */
public class CableEnds {
    private static final int INTERVAL = 5;
    /** [blocks] of the cable without its sheath */
    private static final double BARE = 0.45;
    /** [blocks] An end of a core belongs to a cable that ends this close. */
    private static final double REACH = 2.5;
    private static final DyeColor[] COLORS = {DyeColor.BROWN, DyeColor.BLACK, DyeColor.LIGHT_GRAY, DyeColor.BLUE, DyeColor.LIME};

    private record Tail(Vec3 from, Vec3 to, int core) {
    }

    private record Sheath(List<Vec3> points, Vec3 end, WireType type) {
    }

    private static final List<Tail> tails = new ArrayList<>();
    private static final List<Sheath> sheaths = new ArrayList<>();

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            tails.clear();
            sheaths.clear();
            return;
        }
        markChosen(mc.level, mc.player.getMainHandItem());
        if (mc.level.getGameTime() % INTERVAL == 0)
            findTails(mc.level);
    }

    /** @return the core that is also the visible cable, or -1 if that goes to the cable terminal of an entry */
    private static int shownCore(WireType type) {
        return core(type, PanoWires.SHOWN_CORES.get(PanoWires.shown(type)));
    }

    private static int core(WireType type, List<DeferredHolder<WireType, WireType>> types) {
        for (int i = 0; i < types.size(); i++)
            if (types.get(i).get() == type)
                return i;
        return -1;
    }

    private static void findTails(ClientLevel level) {
        tails.clear();
        sheaths.clear();
        List<Pair<InWorldNodeConnection, WireData>> cores = new ArrayList<>(), shown = new ArrayList<>();
        Set<InWorldNode> terminals = new HashSet<>();
        for (var wire : WireRenderer.getAllConnections()) {
            WireType type = wire.getSecond().wireType();
            if (core(type, PanoWires.CORES) >= 0) {
                cores.add(wire);
                terminals.add(wire.getFirst().node1());
                terminals.add(wire.getFirst().node2());
            } else if (PanoWires.shown(type) != null) {
                shown.add(wire);
            }
        }
        for (var cable : shown) {
            Vec3 p = cable.getFirst().node1().getPosition(level), q = cable.getFirst().node2().getPosition(level);
            if (p == null || q == null)
                continue;
            int own = shownCore(cable.getSecond().wireType());
            double length = p.distanceTo(q);
            float sag = cable.getSecond().getSag(length), bare = bare(length);
            // At an entry the whole cable goes in.
            boolean openP = own >= 0 || terminals.contains(cable.getFirst().node1()), openQ = own >= 0 || terminals.contains(cable.getFirst().node2());
            float from = openP ? bare : 0, to = openQ ? 1 - bare : 1;
            int parts = Math.max(1, (int) Math.round(length * 2 * (to - from)));
            List<Vec3> points = new ArrayList<>();
            for (int i = 0; i < parts; i++)
                points.add(QuadraticWireHelper.posAt(p, q, from + (to - from) * i / parts, sag));
            Vec3 end = QuadraticWireHelper.posAt(p, q, to, sag);
            sheaths.add(new Sheath(points, end, PanoWires.WHOLE.get(PanoWires.shown(cable.getSecond().wireType())).get()));
            if (own >= 0) {
                tail(p, points.getFirst(), own);
                tail(q, end, own);
            }
        }
        for (var wire : cores) {
            Vec3 a = wire.getFirst().node1().getPosition(level), b = wire.getFirst().node2().getPosition(level);
            if (a == null || b == null)
                continue;
            double closest = 2 * REACH;
            Pair<InWorldNodeConnection, WireData> cable = null;
            boolean turned = false;
            for (var candidate : shown) {
                Vec3 p = candidate.getFirst().node1().getPosition(level), q = candidate.getFirst().node2().getPosition(level);
                if (p == null || q == null)
                    continue;
                double same = a.distanceTo(p) + b.distanceTo(q), other = a.distanceTo(q) + b.distanceTo(p);
                if (Math.min(same, other) < closest) {
                    closest = Math.min(same, other);
                    cable = candidate;
                    turned = other < same;
                }
            }
            if (cable == null)
                continue;
            boolean single = shownCore(cable.getSecond().wireType()) >= 0;
            Vec3 p = cable.getFirst().node1().getPosition(level), q = cable.getFirst().node2().getPosition(level);
            double length = p.distanceTo(q);
            float bare = bare(length), sag = cable.getSecond().getSag(length);
            // An entry draws its own cores.
            if (single || terminals.contains(cable.getFirst().node1()))
                tail(turned ? b : a, QuadraticWireHelper.posAt(p, q, bare, sag), core(wire.getSecond().wireType(), PanoWires.CORES));
            if (single || terminals.contains(cable.getFirst().node2()))
                tail(turned ? a : b, QuadraticWireHelper.posAt(p, q, 1 - bare, sag), core(wire.getSecond().wireType(), PanoWires.CORES));
        }
    }

    /** @return the part of the cable without a sheath at each end */
    private static float bare(double length) {
        return (float) (Math.min(BARE, length * 0.3) / Math.max(length, 0.01));
    }

    private static void tail(Vec3 terminal, Vec3 cable, int core) {
        if (terminal.distanceTo(cable) > 0.02)
            tails.add(new Tail(terminal, cable, core));
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || sheaths.isEmpty())
            return;
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (Sheath sheath : sheaths)
            WireRenderer.renderWire(sheath.points, sheath.points.getFirst(), sheath.end, pose, buffer, event.getLevelRenderer(), sheath.type, mc.level);
        for (Tail tail : tails) {
            // They leave the terminal upright and bend towards the cable.
            Vec3 bend = tail.from.lerp(tail.to, 0.45).add(0, 0.03, 0);
            WireRenderer.renderWire(List.of(tail.from, bend), tail.from, tail.to, pose, buffer, event.getLevelRenderer(), CEEWireTypes.COLORED_WIRES[COLORS[tail.core].ordinal()].get(), mc.level);
        }
        pose.popPose();
        buffer.endBatch(net.minecraft.client.renderer.RenderType.solid());
    }

    /** In the colors of their cores, so that one can see what comes next. */
    private static void markChosen(ClientLevel level, ItemStack stack) {
        CableDraft draft = stack.get(Switchgear.CABLE_DRAFT.get());
        if (draft != null) {
            if (draft.gland().isEmpty())
                for (int i = 0; i < draft.first().size(); i++)
                    mark(level, draft.first().get(i), draft.firstCores().get(i), "a" + i);
            for (int i = 0; i < draft.second().size(); i++)
                mark(level, draft.second().get(i), draft.secondCores().get(i), "b" + i);
        }
        List<Integer> nodes = stack.get(Switchgear.PLUG_NODES.get());
        BlockPos machine = stack.get(Switchgear.PLUG_MACHINE.get());
        if (nodes != null && machine != null)
            for (int i = 0; i < nodes.size(); i++)
                mark(level, new InWorldNode(nodes.get(i), machine), nodes.size() < 3 && i == 1 && ((com.switchgear.socket.PlugItem) stack.getItem()).kind.machineNodes == 2 ? CableDraft.NEUTRAL : i, "p" + i);
    }

    private static void mark(ClientLevel level, InWorldNode node, int core, String key) {
        MotorBlock.markingTerminals = true;
        Vec3 at = node.getPosition(level);
        MotorBlock.markingTerminals = false;
        if (at != null)
            Outliner.getInstance().showAABB("switchgear_core_" + key, AABB.ofSize(at, 0.14, 0.14, 0.14), 3).colored(COLORS[core].getTextureDiffuseColor() & 0xffffff).lineWidth(1 / 40f);
    }
}