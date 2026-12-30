package com.switchgear.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.Switchgear;
import com.switchgear.door.DoorStyle;
import com.switchgear.light.HomeStyle;
import com.switchgear.socket.SocketStyle;
import com.switchgear.variant.StylePayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec2;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Shows the looks of doors, sockets or plugs while a key is held. The one under the mouse is taken when the key is let go. */
public class StyleScreen extends Screen {
    private static final int CELL_WIDTH = 72, CELL_HEIGHT = 64, GAP = 3, EDGE = 8, HEADER = 20, FOOTER = 16;
    private static final int BRASS = 0xffd9a441, DARK_BRASS = 0xff6b4a24;
    /** [pixels] that the mouse has to move first. The game puts it into the middle when a screen opens. */
    private static final double STILL = 4;

    /** One in every look */
    private final List<ItemStack> looks;
    private final List<Component> titles;
    private final Item item;
    private final int columns;
    private final int before;
    private final BooleanSupplier held;
    private int selected;
    private double startX = Double.NaN;
    private double startY;
    private boolean moved;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;

    public static boolean fits(ItemStack stack) {
        return DoorStyle.fits(stack) || SocketStyle.fits(stack) || HomeStyle.fits(stack);
    }

    public StyleScreen(ItemStack stack, BooleanSupplier held) {
        super(Component.translatable(DoorStyle.fits(stack) ? "switchgear.door_style" : HomeStyle.fits(stack) ? "switchgear.home_style" : "switchgear.socket_style"));
        this.held = held;
        item = stack.getItem();
        if (DoorStyle.fits(stack)) {
            // A module shows its doors.
            looks = Arrays.stream(DoorStyle.values()).map(style -> style.set(new ItemStack(Switchgear.DOOR.get()))).toList();
            titles = Arrays.stream(DoorStyle.values()).map(DoorStyle::title).toList();
            before = DoorStyle.of(stack).ordinal();
        } else if (HomeStyle.fits(stack)) {
            looks = Arrays.stream(HomeStyle.values()).map(style -> style.set(new ItemStack(item))).toList();
            titles = Arrays.stream(HomeStyle.values()).map(HomeStyle::title).toList();
            before = HomeStyle.of(stack).ordinal();
        } else {
            looks = Arrays.stream(SocketStyle.values()).map(style -> style.set(new ItemStack(item))).toList();
            titles = Arrays.stream(SocketStyle.values()).map(SocketStyle::title).toList();
            before = SocketStyle.of(stack).ordinal();
        }
        columns = Math.min(4, looks.size());
        selected = before;
    }

    @Override
    protected void init() {
        int rows = (looks.size() + columns - 1) / columns;
        panelWidth = Math.max(columns * (CELL_WIDTH + GAP) - GAP, font.width(hint())) + 2 * EDGE;
        panelHeight = HEADER + rows * (CELL_HEIGHT + GAP) - GAP + FOOTER + EDGE;
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
    }

    private static Component hint() {
        return Component.translatable("switchgear.variant.release", SliderClient.PICKER.getTranslatedKeyMessage());
    }

    public int selected() {
        return selected;
    }

    /** The middle of a choice. */
    public Vec2 positionOf(int choice) {
        return new Vec2(left + panelWidth / 2f + (choice % columns - (columns - 1) / 2f) * (CELL_WIDTH + GAP), top + HEADER + choice / columns * (CELL_HEIGHT + GAP) + CELL_HEIGHT / 2f);
    }

    /** Outside of the panel nothing changes. */
    private void point(double x, double y) {
        if (x < left - 20 || x > left + panelWidth + 20 || y < top - 20 || y > top + panelHeight + 20)
            return;
        double closest = Double.MAX_VALUE;
        for (int i = 0; i < looks.size(); i++) {
            Vec2 at = positionOf(i);
            double distance = Math.hypot(at.x - x, at.y - y);
            if (distance < closest) {
                closest = distance;
                selected = i;
            }
        }
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (Double.isNaN(startX)) {
            startX = x;
            startY = y;
        }
        moved |= Math.hypot(x - startX, y - startY) > STILL;
        if (moved)
            point(x, y);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        point(x, y);
        finish();
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        selected = Math.floorMod(selected - (int) Math.signum(scrollY), looks.size());
        startX = Double.NaN;
        moved = false;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        int step = key == GLFW.GLFW_KEY_RIGHT ? 1 : key == GLFW.GLFW_KEY_LEFT ? -1 : key == GLFW.GLFW_KEY_DOWN ? columns : key == GLFW.GLFW_KEY_UP ? -columns : 0;
        if (selected + step >= 0 && selected + step < looks.size())
            selected += step;
        return true;
    }

    @Override
    public void tick() {
        // The item may have been dropped or used up in the meantime.
        if (minecraft.player == null || !minecraft.player.getMainHandItem().is(item))
            onClose();
        else if (!held.getAsBoolean())
            finish();
    }

    private void finish() {
        onClose();
        if (selected != before)
            PacketDistributor.sendToServer(new StylePayload(selected));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        graphics.fill(0, 0, width, height, 0x50000000);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.render(graphics, mouseX, mouseY, partialTicks);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xf0201d1b);
        graphics.renderOutline(left, top, panelWidth, panelHeight, BRASS);
        graphics.renderOutline(left + 1, top + 1, panelWidth - 2, panelHeight - 2, DARK_BRASS);
        graphics.drawCenteredString(font, title, left + panelWidth / 2, top + 7, 0xfbdc7d);
        for (int i = 0; i < looks.size(); i++) {
            Vec2 at = positionOf(i);
            boolean active = i == selected;
            int x = Math.round(at.x) - CELL_WIDTH / 2, y = Math.round(at.y) - CELL_HEIGHT / 2;
            graphics.fill(x, y, x + CELL_WIDTH, y + CELL_HEIGHT, active ? 0xff5a4426 : 0xff34302c);
            graphics.renderOutline(x, y, CELL_WIDTH, CELL_HEIGHT, active ? 0xfffbdc7d : i == before ? 0xff8f8a80 : 0xff4a453f);
            PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(x + CELL_WIDTH / 2f, y + 27, 0);
            float scale = active ? 3 : 2.6f;
            pose.scale(scale, scale, scale);
            graphics.renderItem(looks.get(i), -8, -8);
            pose.popPose();
            pose.pushPose();
            pose.translate(0, 0, 500);
            graphics.drawCenteredString(font, titles.get(i), x + CELL_WIDTH / 2, y + CELL_HEIGHT - 11, active ? 0xfbdc7d : 0xd8d2c8);
            pose.popPose();
        }
        graphics.drawCenteredString(font, hint(), left + panelWidth / 2, top + panelHeight - 13, 0x9a948a);
    }
}