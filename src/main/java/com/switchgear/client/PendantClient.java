package com.switchgear.client;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.client.WireRenderer;
import com.george_vi.electroenergetics.foundation.QuadraticWireHelper;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.Switchgear;
import com.switchgear.pendant.PendantBlockEntity;
import com.switchgear.pendant.PendantCardDevice;
import com.switchgear.pendant.PendantPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** The pendant in the hand: its keys, its picture at the edge of the screen, and the cable to its hook. */
public class PendantClient {
    static final KeyMapping UP = key("up", GLFW.GLFW_KEY_UP), DOWN = key("down", GLFW.GLFW_KEY_DOWN), LEFT = key("left", GLFW.GLFW_KEY_LEFT), RIGHT = key("right", GLFW.GLFW_KEY_RIGHT),
            STOP = key("stop", GLFW.GLFW_KEY_BACKSPACE);
    /** In the order of the bits */
    private static final KeyMapping[] BUTTONS = {UP, DOWN, LEFT, RIGHT};
    static final List<KeyMapping> KEYS = List.of(UP, DOWN, LEFT, RIGHT, STOP);
    /** [ticks] The pendant lets go when it does not hear anything for longer than ten. */
    private static final int REPEAT = 4;

    /** Held with the mouse */
    static int mouse;
    private static int sent;
    private static int ticks;
    private static boolean stopDown;

    private static KeyMapping key(String name, int key) {
        return new KeyMapping("key.switchgear.pendant_" + name, key, "key.categories.switchgear");
    }

    /** @return the pendant whose control is in the main hand, or null */
    static PendantBlockEntity held() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null || !mc.player.getMainHandItem().is(Switchgear.PENDANT_REMOTE.get()) ? null : PendantBlockEntity.of(mc.level, mc.player.getMainHandItem());
    }

    /** Also while the large picture is open, where the game itself does not look at them. */
    private static boolean isDown(KeyMapping key) {
        InputConstants.Key bound = key.getKey();
        return bound.getType() == InputConstants.Type.KEYSYM && bound.getValue() != GLFW.GLFW_KEY_UNKNOWN
                && InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), bound.getValue());
    }

    static int pressed() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null && !(mc.screen instanceof PendantScreen))
            return 0;
        int pressed = mouse;
        for (int i = 0; i < BUTTONS.length; i++)
            if (isDown(BUTTONS[i]))
                pressed |= 1 << i;
        return pressed;
    }

    public static void open() {
        if (held() != null)
            Minecraft.getInstance().setScreen(new PendantScreen());
    }

    static void pushStop() {
        PacketDistributor.sendToServer(new PendantPayload(pressed() | PendantPayload.STOP));
    }

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof PendantScreen))
            mouse = 0;
        if (held() == null) {
            sent = 0;
            return;
        }
        boolean stop = (mc.screen == null || mc.screen instanceof PendantScreen) && isDown(STOP);
        if (stop && !stopDown)
            pushStop();
        stopDown = stop;
        int pressed = pressed();
        if (pressed != sent || pressed != 0 && ++ticks >= REPEAT) {
            sent = pressed;
            ticks = 0;
            PacketDistributor.sendToServer(new PendantPayload(pressed));
        }
    }

    // ---- picture

    private static final int BLACK = 0xff202124, EDGE = 0xff3f4146, YELLOW = 0xfff0bd2e, DARK_YELLOW = 0xffb5831a, WHITE = 0xffebebe6, INK = 0xff1c1c1e;
    /** The buttons, from the middle of the upper edge. In the order of the bits, then the mushroom button */
    static final int[][] PLACES = {{0, 52}, {0, 96}, {-17, 74}, {17, 74}, {0, 24}};
    static final int WIDTH = 72, HEIGHT = 122;

    private static void square(GuiGraphics g, int x, int y, int half, int color) {
        g.fill(x - half, y - half + 1, x + half + 1, y + half, color);
        g.fill(x - half + 1, y - half, x + half, y + half + 1, color);
    }

    /** @param x middle, @param y upper edge. @param hovered the button under the mouse, or -1 */
    static void picture(GuiGraphics g, int x, int y, int pressed, PendantBlockEntity pendant, int hovered) {
        g.fill(x - 3, y - 14, x + 4, y - 6, INK);
        g.fill(x - 9, y - 7, x + 10, y, EDGE);
        g.fill(x - 36, y, x + 37, y + 114, DARK_YELLOW);
        g.fill(x - 35, y + 1, x + 36, y + 112, YELLOW);
        g.fill(x - 30, y, x + 31, y + 114, BLACK);
        g.fill(x - 30, y, x + 31, y + 1, EDGE);
        g.fill(x - 24, y + 114, x + 25, y + 122, BLACK);
        // Its lamp
        int lamp = pendant.isStopped() ? 0xffe03038 : pendant.state() == PendantBlockEntity.State.READY ? 0xff50e060 : pendant.state() == PendantBlockEntity.State.NO_POWER ? 0xffe0a020 : 0xff5a5c60;
        g.fill(x + 21, y + 6, x + 26, y + 11, lamp);
        for (int i = 0; i < 4; i++) {
            int bx = x + PLACES[i][0], by = y + PLACES[i][1];
            boolean down = (pressed >> i & 1) != 0;
            square(g, bx, by, 9, hovered == i ? 0xffffe08a : YELLOW);
            square(g, bx, by + (down ? 1 : 0), 7, down ? 0xff7dff8a : WHITE);
            arrow(g, i, bx, by + (down ? 1 : 0));
        }
        int sx = x + PLACES[4][0], sy = y + PLACES[4][1];
        square(g, sx, sy, 14, hovered == 4 ? 0xffffe08a : YELLOW);
        int half = pendant.isStopped() ? 9 : 11;
        square(g, sx, sy, half, 0xff851a22);
        square(g, sx, sy - 1, half - 1, pendant.isStopped() ? 0xffa02028 : 0xffcf3440);
        square(g, sx - 2, sy - 3, 3, pendant.isStopped() ? 0xffb83a42 : 0xffe65a62);
    }

    private static void arrow(GuiGraphics g, int way, int x, int y) {
        for (int i = 0; i < 4; i++) {
            if (way == 0)
                g.fill(x - i, y - 3 + i, x + i + 1, y - 2 + i, INK);
            else if (way == 1)
                g.fill(x - i, y + 3 - i, x + i + 1, y + 4 - i, INK);
            else if (way == 2)
                g.fill(x - 3 + i, y - i, x - 2 + i, y + i + 1, INK);
            else
                g.fill(x + 3 - i, y - i, x + 4 - i, y + i + 1, INK);
        }
        if (way < 2)
            g.fill(x - 1, way == 0 ? y + 1 : y - 3, x + 2, way == 0 ? y + 5 : y, INK);
        else
            g.fill(way == 2 ? x + 1 : x - 3, y - 1, way == 2 ? x + 5 : x, y + 2, INK);
    }

    /** Beside the hotbar, while no screen is open */
    static void hud(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        PendantBlockEntity pendant = held();
        if (pendant == null || mc.screen != null || mc.options.hideGui)
            return;
        PoseStack pose = g.pose();
        pose.pushPose();
        float scale = 0.62f;
        pose.translate(g.guiWidth() - 34, g.guiHeight() - HEIGHT * scale - 4, 0);
        pose.scale(scale, scale, 1);
        picture(g, 0, 0, pressed(), pendant, -1);
        pose.popPose();
        if (pendant.state() != PendantBlockEntity.State.READY || pendant.isStopped()) {
            var text = net.minecraft.network.chat.Component.translatable("switchgear.pendant.state." + (pendant.isStopped() ? "stopped" : pendant.state().name().toLowerCase(java.util.Locale.ROOT)));
            g.drawString(mc.font, text, g.guiWidth() - 6 - mc.font.width(text), (int) (g.guiHeight() - HEIGHT * scale - 26), pendant.isStopped() ? 0xff7070 : 0xffc040);
        }
    }

    // ---- cable

    /** From the hook to the hand of the one who has it */
    public static class Renderer implements BlockEntityRenderer<PendantBlockEntity> {
        public Renderer(BlockEntityRendererProvider.Context context) {
        }

        @Override
        public void render(PendantBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
            Minecraft mc = Minecraft.getInstance();
            if (be.holder() == null || be.getLevel() != mc.level || !(mc.level.getPlayerByUUID(be.holder()) instanceof Player player))
                return;
            BlockPos pos = be.getBlockPos();
            Vec3 hook = Vec3.atLowerCornerOf(pos).add(0.5, 0.72, 0.5);
            Vec3 hand;
            if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
                // Where the item is seen: at the lower right of the view
                var camera = mc.gameRenderer.getMainCamera();
                Vec3 look = new Vec3(camera.getLookVector()), up = new Vec3(camera.getUpVector()), left = new Vec3(camera.getLeftVector());
                hand = camera.getPosition().add(look.scale(0.55)).add(up.scale(-0.5)).add(left.scale(-0.45));
            } else {
                double turn = Math.toRadians(player.yBodyRotO + (player.yBodyRot - player.yBodyRotO) * partialTicks);
                hand = player.getPosition(partialTicks).add(-Math.cos(turn) * 0.38 - Math.sin(turn) * 0.35, 0.85, -Math.sin(turn) * 0.38 + Math.cos(turn) * 0.35);
            }
            double length = hook.distanceTo(hand);
            List<Vec3> points = QuadraticWireHelper.cablePoints(hook, hand, (float) Math.max(0.3, 5 - length * 0.4));
            ms.pushPose();
            ms.translate(-pos.getX(), -pos.getY(), -pos.getZ());
            WireRenderer.forceRenderWire(points, hook, hand, ms, buffer, CEEWireTypes.COLORED_WIRES[net.minecraft.world.item.DyeColor.BLACK.ordinal()].get(), mc.level);
            ms.popPose();
        }

        @Override
        public boolean shouldRenderOffScreen(PendantBlockEntity be) {
            return be.holder() != null;
        }

        @Override
        public AABB getRenderBoundingBox(PendantBlockEntity be) {
            return be.holder() == null ? new AABB(be.getBlockPos()) : AABB.INFINITE;
        }
    }
}