package com.switchgear.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.variant.Variants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec2;
import org.lwjgl.glfw.GLFW;

import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Shows all variants of the item in the hand while a key is held. The one under the mouse is taken when the key is let go. */
public class VariantScreen extends Screen {
    public static final int CELL_WIDTH = 50;
    private static final int CELL_HEIGHT = 52;
    private static final int GAP = 3;
    private static final int EDGE = 8;
    private static final int HEADER = 30;
    private static final int FOOTER = 16;
    private static final int BRASS = 0xffd9a441;
    private static final int DARK_BRASS = 0xff6b4a24;
    /** [pixels] that the mouse has to move first. The game puts it into the middle when a screen opens. */
    private static final double STILL = 4;

    private final Variants family;
    private final int before;
    private final BooleanSupplier held;
    private final IntConsumer chosen;
    private final int columns;
    private final int rows;
    private int selected;
    private double startX = Double.NaN;
    private double startY;
    private boolean moved;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;

    /** @param chosen gets the choice, if it is another one than before */
    public VariantScreen(Variants family, ItemStack stack, BooleanSupplier held, IntConsumer chosen) {
        super(family.title());
        this.family = family;
        this.held = held;
        this.chosen = chosen;
        before = selected = family.indexOf(stack);
        int count = family.items().size();
        columns = count <= 5 ? count : (count + 1) / 2;
        rows = (count + columns - 1) / columns;
    }

    @Override
    protected void init() {
        Component widest = family.items().stream().map(item -> item.getDescription()).max(java.util.Comparator.comparingInt(font::width)).orElse(title);
        int cells = columns * (CELL_WIDTH + GAP) - GAP;
        panelWidth = Math.max(cells, Math.max(font.width(hint()), Math.max(font.width(title), font.width(widest)))) + 2 * EDGE;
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
        int row = choice / columns;
        // The last row may be shorter.
        int inRow = Math.min(columns, family.items().size() - row * columns);
        float x = width / 2f + (choice % columns - (inRow - 1) / 2f) * (CELL_WIDTH + GAP);
        return new Vec2(x, top + HEADER + row * (CELL_HEIGHT + GAP) + CELL_HEIGHT / 2f);
    }

    /** Outside of the panel nothing changes. */
    private void point(double x, double y) {
        if (x < left - 20 || x > left + panelWidth + 20 || y < top - 20 || y > top + panelHeight + 20)
            return;
        double closest = Double.MAX_VALUE;
        for (int i = 0; i < family.items().size(); i++) {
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
        int count = family.items().size();
        selected = Math.floorMod(selected - (int) Math.signum(scrollY), count);
        // The mouse has to move again before it counts.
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
        if (selected + step >= 0 && selected + step < family.items().size())
            selected += step;
        return true;
    }

    @Override
    public void tick() {
        // The item may have been dropped or used up in the meantime.
        if (minecraft.player == null || family.indexOf(minecraft.player.getMainHandItem()) != before)
            onClose();
        else if (!held.getAsBoolean())
            finish();
    }

    private void finish() {
        onClose();
        if (selected != before)
            chosen.accept(selected);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        graphics.fill(0, 0, width, height, 0x50000000);
    }

    private static void frame(GuiGraphics graphics, int x, int y, int w, int h, int color) {
        graphics.fill(x, y, x + w, y + 1, color);
        graphics.fill(x, y + h - 1, x + w, y + h, color);
        graphics.fill(x, y + 1, x + 1, y + h - 1, color);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.render(graphics, mouseX, mouseY, partialTicks);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xf0201d1b);
        frame(graphics, left, top, panelWidth, panelHeight, BRASS);
        frame(graphics, left + 1, top + 1, panelWidth - 2, panelHeight - 2, DARK_BRASS);
        graphics.drawCenteredString(font, title, width / 2, top + 6, 0xfbdc7d);
        graphics.drawCenteredString(font, family.items().get(selected).getDescription(), width / 2, top + 17, 0xffffff);
        for (int i = 0; i < family.items().size(); i++) {
            Vec2 at = positionOf(i);
            boolean active = i == selected;
            int x = Math.round(at.x) - CELL_WIDTH / 2, y = Math.round(at.y) - CELL_HEIGHT / 2;
            graphics.fill(x, y, x + CELL_WIDTH, y + CELL_HEIGHT, active ? 0xff5a4426 : 0xff34302c);
            frame(graphics, x, y, CELL_WIDTH, CELL_HEIGHT, active ? 0xfffbdc7d : i == before ? 0xff8f8a80 : 0xff4a453f);
            PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(x + CELL_WIDTH / 2f, y + (family.note(i) == null ? 21 : 26), 0);
            float scale = (active ? 2.3f : 1.9f) * (family.note(i) == null ? 1 : 0.85f);
            pose.scale(scale, scale, scale);
            graphics.renderItem(new ItemStack(family.items().get(i)), -8, -8);
            pose.popPose();
            pose.pushPose();
            pose.translate(0, 0, 500);
            Component note = family.note(i);
            if (note != null)
                graphics.drawCenteredString(font, note, x + CELL_WIDTH / 2, y + 3, active ? 0xffffff : 0xd9a441);
            graphics.drawCenteredString(font, family.name(i), x + CELL_WIDTH / 2, y + CELL_HEIGHT - 11, active ? 0xfbdc7d : 0xd8d2c8);
            pose.popPose();
        }
        graphics.drawCenteredString(font, hint(), width / 2, top + panelHeight - 13, 0x9a948a);
    }
}
