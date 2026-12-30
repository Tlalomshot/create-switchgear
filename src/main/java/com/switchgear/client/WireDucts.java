package com.switchgear.client;

import com.george_vi.electroenergetics.CEERegistries;
import com.george_vi.electroenergetics.client.WireRenderer;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.WireType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.Switchgear;
import com.switchgear.duct.Duct;
import com.switchgear.duct.DuctNetwork;
import com.switchgear.duct.Edge;
import com.switchgear.duct.PanelDucts;
import net.createmod.catnip.outliner.Outliner;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The ducts between the devices, and the wires in them. The mixins of the wires ask here for their way. */
public class WireDucts {
    private static final int INTERVAL = 4;

    private record Ends(Vec3 from, Vec3 to) {
    }

    /** Panels with ducts, known since they were drawn for the first time */
    private static final Set<BlockPos> panels = new HashSet<>();
    private static DuctNetwork network = new DuctNetwork(List.of());
    private static Map<InWorldNodeConnection, List<Vec3>> routes = new HashMap<>();
    private static Map<Ends, List<Vec3>> byEnds = new HashMap<>();
    private static ClientLevel last;
    /** Grows whenever a way changes, so that the wires know that they have to be drawn again. */
    public static int version;

    /** @return all points from its first to its second node, or null if it does not go through a duct */
    public static List<Vec3> route(InWorldNodeConnection wire) {
        return routes.get(wire);
    }

    public static List<Vec3> route(Vec3 from, Vec3 to) {
        return byEnds.isEmpty() ? null : byEnds.get(new Ends(from, to));
    }

    // ---- wires

    static void tick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != last) {
            last = level;
            panels.clear();
        }
        if (level == null)
            return;
        preview(level);
        if (level.getGameTime() % INTERVAL != 0 || panels.isEmpty() && routes.isEmpty())
            return;
        Set<Duct> ducts = new HashSet<>();
        panels.removeIf(pos -> (PanelDucts.get(PanelDucts.panel(level, pos)) & 15) == 0);
        for (BlockPos pos : List.copyOf(panels))
            for (ElectricalPanelBlockEntity panel : around(level, pos)) {
                panels.add(panel.getBlockPos());
                for (Edge edge : Edge.values())
                    if ((PanelDucts.get(panel) & edge.bit()) != 0)
                        ducts.add(PanelDucts.duct(panel, edge, WireDucts::isWalled));
            }
        network = new DuctNetwork(ducts);
        Map<InWorldNodeConnection, List<Vec3>> found = new HashMap<>();
        Map<Ends, List<Vec3>> ends = new HashMap<>();
        if (!ducts.isEmpty())
            for (var wire : WireRenderer.getAllConnections())
                if (isThin(wire.getSecond().wireType()))
                    find(level, wire.getFirst(), found, ends);
        if (found.equals(routes))
            return;
        routes = found;
        byEnds = ends;
        version++;
    }

    /** This one and those right next to it, which may never have been on the screen */
    private static List<ElectricalPanelBlockEntity> around(ClientLevel level, BlockPos pos) {
        ElectricalPanelBlockEntity panel = PanelDucts.panel(level, pos);
        List<ElectricalPanelBlockEntity> found = new java.util.ArrayList<>(List.of(panel));
        for (Edge edge : Edge.values()) {
            BlockPos next = pos.relative(edge.direction(panel.getBlockState().getValue(ElectricalPanelBlock.FACING)));
            if (!panels.contains(next) && PanelDucts.panel(level, next) instanceof ElectricalPanelBlockEntity other && (PanelDucts.get(other) & 15) != 0)
                found.add(other);
        }
        return found;
    }

    private static boolean isWalled(ElectricalPanelBlockEntity panel, Edge edge) {
        return (JoinedPanelModel.openSides(panel.getLevel(), panel.getBlockPos(), panel.getBlockState()) & (edge == Edge.LEFT ? JoinedPanelModel.LEFT : JoinedPanelModel.RIGHT)) == 0;
    }

    private static void find(ClientLevel level, InWorldNodeConnection wire, Map<InWorldNodeConnection, List<Vec3>> found, Map<Ends, List<Vec3>> ends) {
        BlockState a = level.getBlockState(wire.node1().sourcePos()), b = level.getBlockState(wire.node2().sourcePos());
        if (!(a.getBlock() instanceof ElectricalPanelBlock) || !(b.getBlock() instanceof ElectricalPanelBlock))
            return;
        Direction facing = a.getValue(ElectricalPanelBlock.FACING);
        if (facing != b.getValue(ElectricalPanelBlock.FACING))
            return;
        Vec3 from = wire.node1().getPosition(level), to = wire.node2().getPosition(level);
        if (from == null || to == null)
            return;
        DuctNetwork.Route route = network.route(from, wire.node1().sourcePos(), to, wire.node2().sourcePos(), facing, wire.hashCode() * 31 >>> 7);
        if (route == null)
            return;
        found.put(wire, route.points());
        ends.put(new Ends(from, to), route.points());
    }

    /** Cables and copper bars of this mod are too stiff for a duct. */
    private static boolean isThin(WireType type) {
        var id = CEERegistries.WIRE_TYPE.getKey(type);
        return id != null && !id.getNamespace().equals(Switchgear.ID);
    }

    /** In a scene, where nothing is known but the blocks in it. @return the way without its last point, or null */
    public static List<Vec3> scene(net.minecraft.world.level.Level level, InWorldNode a, InWorldNode b, Vec3 from, Vec3 to) {
        ElectricalPanelBlockEntity first = PanelDucts.panel(level, a.sourcePos());
        if (first == null || PanelDucts.panel(level, b.sourcePos()) == null)
            return null;
        DuctNetwork.Route route = around(first).route(from, a.sourcePos(), to, b.sourcePos(), first.getBlockState().getValue(ElectricalPanelBlock.FACING), a.id() * 5 + b.id());
        return route == null ? null : route.points().subList(0, route.points().size() - 1);
    }

    private static DuctNetwork around(ElectricalPanelBlockEntity first) {
        Set<Duct> ducts = new HashSet<>();
        for (ElectricalPanelBlockEntity panel : PanelDucts.around(first))
            for (Edge edge : Edge.values())
                if ((PanelDucts.get(panel) & edge.bit()) != 0)
                    ducts.add(PanelDucts.duct(panel, edge, WireDucts::isWalled));
        return new DuctNetwork(ducts);
    }

    // ---- ducts

    /** Shows where a duct would go. */
    private static void preview(ClientLevel level) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.getMainHandItem().is(Switchgear.WIRE_DUCT.get()) || !(mc.hitResult instanceof BlockHitResult hit))
            return;
        PanelDucts.Place place = PanelDucts.closest(level, mc.player, hit);
        if (place == null || (PanelDucts.get(PanelDucts.panel(level, place.pos())) & place.edge().bit()) != 0)
            return;
        Direction facing = level.getBlockState(place.pos()).getValue(ElectricalPanelBlock.FACING);
        Vec3 left = Vec3.atLowerCornerOf(facing.getClockWise().getNormal()), up = new Vec3(0, 1, 0), front = Vec3.atLowerCornerOf(facing.getNormal());
        Vec3 along = place.edge().stands() ? up : left, side = Vec3.atLowerCornerOf(place.edge().direction(facing).getNormal());
        Vec3 middle = Vec3.atCenterOf(place.pos()).add(side.scale(7 / 16d)).add(front.scale(-3.8 / 16));
        Vec3 half = along.scale(0.5).add(side.scale(1 / 16d)).add(front.scale(3 / 16d));
        Outliner.getInstance().showAABB("switchgear_wire_duct", new AABB(middle.subtract(half), middle.add(half)), 2).colored(0x9aa49d).lineWidth(1 / 32f);
    }

    /** The half that belongs to this panel. Every part is made for its upper edge and turned to the others. */
    public static void render(ElectricalPanelBlockEntity panel, PoseStack ms, MultiBufferSource buffer, int light) {
        int ducts = PanelDucts.get(panel);
        if ((ducts & 15) == 0 || panel.getLevel() == null)
            return;
        boolean real = panel.getLevel() == Minecraft.getInstance().level;
        if (real)
            panels.add(panel.getBlockPos());
        DuctNetwork network = real ? WireDucts.network : around(panel);
        for (Edge edge : Edge.values()) {
            if ((ducts & edge.bit()) == 0)
                continue;
            boolean closed = (ducts & edge.openBit()) == 0;
            Duct duct = PanelDucts.duct(panel, edge, WireDucts::isWalled);
            // The wall of the panel is solid, so a duct in front of it has no back.
            String front = edge.stands() && isWalled(panel, edge) ? "front_" : "";
            ms.pushPose();
            if (!duct.wide() && !edge.stands())
                inset(edge, ms);
            part("side_" + front + "main", edge, panel, ms, buffer, light);
            if (closed)
                part("cover_main", edge, panel, ms, buffer, light);
            if (!duct.wide())
                part("rim_" + front + "main", edge, panel, ms, buffer, light);
            for (boolean high : new boolean[]{false, true}) {
                String end = high ? "high" : "low";
                Edge across = high ? edge.next() : edge.before();
                // Along the axis of the panel, not of the part
                if (network.at(duct.corner(across.isHigh())).size() < 2) {
                    part("cap_" + front + end, edge, panel, ms, buffer, light);
                    continue;
                }
                String over = !front.isEmpty() || across.stands() && isWalled(panel, across) ? "front_" : "";
                // Where two cross, the one that lies has the corner.
                boolean cross = (ducts & across.bit()) != 0;
                if (!cross)
                    part("side_" + over + end, edge, panel, ms, buffer, light);
                else if (!edge.stands() && over.isEmpty())
                    part("plate_" + end, edge, panel, ms, buffer, light);
                if (!duct.wide())
                    part("rim_" + over + end, edge, panel, ms, buffer, light);
                if (closed && !(cross && edge.stands()))
                    part((cross ? "cover_cross_" : "cover_") + end, edge, panel, ms, buffer, light);
            }
            ms.popPose();
        }
    }

    /**
     * At the upper or lower edge of the cabinet, a duct ends a bit before its outside, because both would lie in the same plane and flicker.
     * To the other side it is larger, so that it still hides the wires.
     */
    private static void inset(Edge edge, PoseStack ms) {
        double still = edge == Edge.TOP ? 16.368 / 16 : 1 - 16.368 / 16;
        ms.translate(0, still, 0);
        ms.scale(1, 1.38f, 1);
        ms.translate(0, -still, 0);
    }

    private static void part(String name, Edge edge, ElectricalPanelBlockEntity panel, PoseStack ms, MultiBufferSource buffer, int light) {
        CachedBuffers.partial(PanoPartialModels.PARTS.get("wire_duct_" + name), panel.getBlockState())
                .rotateYCenteredDegrees(180 - panel.getBlockState().getValue(ElectricalPanelBlock.FACING).toYRot())
                .rotateZCenteredDegrees(switch (edge) {
                    case TOP -> 0;
                    case LEFT -> -90;
                    case BOTTOM -> 180;
                    case RIGHT -> 90;
                })
                .light(light).renderInto(ms, buffer.getBuffer(RenderType.solid()));
    }
}