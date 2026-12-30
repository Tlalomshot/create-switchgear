package com.switchgear.client;

import com.george_vi.electroenergetics.client.WireRenderer;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.foundation.QuadraticWireHelper;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.infrastructure.WireData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.switchgear.wiretag.WireTag;
import com.switchgear.wiretag.WireTagItem;
import net.createmod.catnip.outliner.Outliner;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Draws the numbers on the wires. */
public class WireTagClient {
    /** [blocks] */
    private static final double VISIBLE = 24, READABLE = 10;
    private static final double PIXEL = 1 / 16d;
    /** [pixels] of a tag, and how far from its terminal it is */
    private static final double HEIGHT = 1.7, WIDTH = 2.6, SLIM = 1.9, AWAY = 3;

    private static List<WireTag> tags = List.of();
    /** Of the scene that is open, see com.switchgear.ponder.Stage */
    public static final Map<InWorldNodeConnection, WireTag> SCENE = new HashMap<>();

    public static void receive(List<WireTag> all) {
        tags = all;
    }

    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        tags = List.of();
    }

    public static int count() {
        return tags.size();
    }

    public static void edit(ItemStack stack) {
        Minecraft.getInstance().setScreen(new WireTagScreen(WireTagItem.text(stack), ((WireTagItem) stack.getItem()).yellow));
    }

    /** Marks the terminal whose wire would get the number. */
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !(mc.player.getMainHandItem().getItem() instanceof WireTagItem tag) || !(mc.hitResult instanceof BlockHitResult hit))
            return;
        InWorldNode node = WireTagItem.aimed(mc.level, mc.player, hit.getBlockPos());
        Vec3 at = node == null ? null : node.getPosition(mc.level);
        if (at != null)
            Outliner.getInstance().showAABB("switchgear_wire_tag", AABB.ofSize(at, 0.14, 0.14, 0.14), 2).colored(tag.yellow ? 0xf2c62e : 0xf4f4ee).lineWidth(1 / 40f);
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || tags.isEmpty())
            return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null)
            return;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack ms = event.getPoseStack();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        ms.pushPose();
        ms.translate(-camera.x, -camera.y, -camera.z);
        for (WireTag tag : tags) {
            if (Vec3.atCenterOf(tag.wire().node1().sourcePos()).distanceTo(camera) > VISIBLE && Vec3.atCenterOf(tag.wire().node2().sourcePos()).distanceTo(camera) > VISIBLE)
                continue;
            WireData data = WireRenderer.getConnectionData(tag.wire());
            Vec3 a = tag.wire().node1().getPosition(mc.level), b = tag.wire().node2().getPosition(mc.level);
            if (data != null && a != null && b != null)
                both(tag, mc.level, a, b, data.getSag(a.distanceTo(b)), WireDucts.route(tag.wire()), camera, ms, buffer);
        }
        ms.popPose();
        buffer.endBatch();
    }

    /** In a scene, where the camera does not matter */
    public static void scene(Level level, InWorldNode from, InWorldNode to, Vec3 a, Vec3 b, List<Vec3> route, PoseStack ms, MultiBufferSource buffer) {
        WireTag tag = SCENE.get(new InWorldNodeConnection(from, to));
        if (tag != null)
            both(new WireTag(tag.wire(), tag.text(), tag.yellow()), level, tag.wire().node1().equals(from) ? a : b, tag.wire().node1().equals(from) ? b : a, 1, route, null, ms, buffer);
    }

    private static void both(WireTag tag, Level level, Vec3 a, Vec3 b, float sag, List<Vec3> route, Vec3 camera, PoseStack ms, MultiBufferSource buffer) {
        double length = a.distanceTo(b);
        if (route == null && length < 0.5) {
            one(tag, level, tag.wire().node1(), a, QuadraticWireHelper.posAt(a, b, 0.5f, sag), null, camera, ms, buffer);
            return;
        }
        float share = (float) Math.min(0.5, AWAY * PIXEL / length);
        one(tag, level, tag.wire().node1(), a, QuadraticWireHelper.posAt(a, b, share, sag), route == null ? null : route.get(1), camera, ms, buffer);
        one(tag, level, tag.wire().node2(), b, QuadraticWireHelper.posAt(a, b, 1 - share, sag), route == null ? null : route.get(route.size() - 2), camera, ms, buffer);
    }

    /** @param on the wire, @param gate where it goes into a duct, or null */
    private static void one(WireTag tag, Level level, InWorldNode node, Vec3 terminal, Vec3 on, Vec3 gate, Vec3 camera, PoseStack ms, MultiBufferSource buffer) {
        BlockPos pos = node.sourcePos();
        BlockState state = level.getBlockState(pos);
        double width = WIDTH;
        float turn;
        Vec3 at;
        if (state.getBlock() instanceof ElectricalPanelBlock panel) {
            Direction facing = state.getValue(ElectricalPanelBlock.FACING);
            Vec3 front = Vec3.atLowerCornerOf(facing.getNormal());
            if (((ElectricalDeviceBlock<?>) panel).getNodeSize(level, pos, state, node.id()) < 2.2 * PIXEL)
                width = SLIM;
            turn = 180 - facing.toYRot();
            if (gate != null) {
                // The wire is hidden, so the tag is on the edge of the cover in front of it.
                Vec3 way = gate.subtract(terminal);
                way = way.subtract(front.scale(way.dot(front)));
                Vec3 side = Math.abs(way.y) >= Math.hypot(way.x, way.z) ? new Vec3(0, Math.signum(way.y), 0) : new Vec3(way.x, 0, way.z).normalize();
                at = terminal.add(side.scale(1.75 * PIXEL)).add(front.scale(5.6 * PIXEL));
            } else {
                at = on.add(front.scale(0.75 * PIXEL));
            }
        } else {
            at = on;
            turn = camera == null ? 0 : (float) Math.toDegrees(Math.atan2(at.x - camera.x, at.z - camera.z));
        }
        if (camera != null && at.distanceTo(camera) > VISIBLE)
            return;
        int light = LevelRenderer.getLightColor(level, BlockPos.containing(at));
        ms.pushPose();
        ms.translate(at.x, at.y, at.z);
        ms.mulPose(Axis.YP.rotationDegrees(turn));
        float w = (float) (width * PIXEL), h = (float) (HEIGHT * PIXEL), d = (float) (0.8 * PIXEL);
        CachedBuffers.partial(tag.yellow() ? PanoPartialModels.WIRE_TAG_YELLOW : PanoPartialModels.WIRE_TAG_WHITE, Blocks.AIR.defaultBlockState())
                .translate(-w / 2, -h / 2, -d / 2).scale(w, h, d).light(light).renderInto(ms, buffer.getBuffer(RenderType.solid()));
        if (camera == null || at.distanceTo(camera) < READABLE) {
            Font font = Minecraft.getInstance().font;
            // One pixel of every letter is the gap to the next one.
            float space = font.width(tag.text()) - 1, scale = Math.min(h * 0.72f / 7, w * 0.82f / space);
            ms.translate(0, 0, -d / 2 - 0.0015f);
            ms.scale(-scale, -scale, -scale);
            font.drawInBatch(tag.text(), -space / 2, -3.5f, 0xff141416, false, ms.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, light);
        }
        ms.popPose();
    }
}