package com.switchgear.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.motor.MotorItem;
import com.switchgear.motor.MotorStyle;
import com.switchgear.variant.VariantPayload;
import com.switchgear.variant.Variants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec2;
import org.lwjgl.glfw.GLFW;

import java.util.function.BooleanSupplier;

/**
 * Shows all variants of the item in the hand while a key is held. The one under the mouse is taken when the key is let go.
 * Motors have a button for their look next to it.
 */
public class VariantScreen extends Screen {
    public static final int CELL_WIDTH = 50;
    private static final int CELL_HEIGHT = 52;
    private static final int GAP = 3;
    private static final int EDGE = 8;
    private static final int HEADER = 30;
    private static final int FOOTER = 16;
    private static final int LOOK_WIDTH = 66;
    private static final int LOOK_HEIGHT = 76;
    private static final int BRASS = 0xffd9a441;
    private static final int DARK_BRASS = 0xff6b4a24;
    /** [pixels] that the mouse has to move first. The game puts it into the middle when a screen opens. */
    private static final double STILL = 4;

    private final Variants family;
    private final int before;
    private final BooleanSupplier held;
    private final Chosen chosen;
    /** Null for everything but motors. */
    private MotorStyle style;
    private final MotorStyle styleBefore;
    private boolean onLook;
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

    public interface Chosen {
        /** @param style {@link VariantPayload#KEEP} for everything but motors */
        void accept(int choice, int style);
    }

    /** @param chosen gets the choice, if it is another one than before */
    public VariantScreen(Variants family, ItemStack stack, BooleanSupplier held, Chosen chosen) {
        super(family.title());
        this.family = family;
        this.held = held;
        this.chosen = chosen;
        before = selected = family.indexOf(stack);
        styleBefore = style = stack.getItem() instanceof MotorItem ? MotorStyle.of(stack) : null;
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
        if (style != null)
            left = Math.max(4, Math.min(left, width - panelWidth - GAP - LOOK_WIDTH - 4));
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
        float x = left + panelWidth / 2f + (choice % columns - (inRow - 1) / 2f) * (CELL_WIDTH + GAP);
        return new Vec2(x, top + HEADER + row * (CELL_HEIGHT + GAP) + CELL_HEIGHT / 2f);
    }

    public MotorStyle style() {
        return style;
    }

    /** The middle of the button for the look. */
    public Vec2 lookButton() {
        return new Vec2(left + panelWidth + GAP + LOOK_WIDTH / 2f, height / 2f);
    }

    private boolean isLook(double x, double y) {
        Vec2 at = lookButton();
        return style != null && Math.abs(x - at.x) <= LOOK_WIDTH / 2f && Math.abs(y - at.y) <= LOOK_HEIGHT / 2f;
    }

    private void nextLook(int step) {
        style = MotorStyle.values()[Math.floorMod(style.ordinal() + step, MotorStyle.values().length)];
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.2f, 0.4f));
    }

    /** Outside of the panel nothing changes. */
    private void point(double x, double y) {
        onLook = isLook(x, y);
        if (onLook) {
            // The way to the button leads over other motors, which nobody wants to have because of that.
            selected = before;
            return;
        }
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
        if (isLook(x, y)) {
            nextLook(button == 1 ? -1 : 1);
            return true;
        }
        point(x, y);
        finish();
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (isLook(x, y)) {
            nextLook(scrollY < 0 ? 1 : -1);
            return true;
        }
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
        if (selected != before || style != styleBefore)
            chosen.accept(selected, style == null ? VariantPayload.KEEP : style.ordinal());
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
        graphics.drawCenteredString(font, title, left + panelWidth / 2, top + 6, 0xfbdc7d);
        graphics.drawCenteredString(font, family.items().get(selected).getDescription(), left + panelWidth / 2, top + 17, 0xffffff);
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
            graphics.renderItem(stack(i), -8, -8);
            pose.popPose();
            pose.pushPose();
            pose.translate(0, 0, 500);
            Component note = family.note(i);
            if (note != null)
                graphics.drawCenteredString(font, note, x + CELL_WIDTH / 2, y + 3, active ? 0xffffff : 0xd9a441);
            graphics.drawCenteredString(font, family.name(i), x + CELL_WIDTH / 2, y + CELL_HEIGHT - 11, active ? 0xfbdc7d : 0xd8d2c8);
            pose.popPose();
        }
        graphics.drawCenteredString(font, hint(), left + panelWidth / 2, top + panelHeight - 13, 0x9a948a);
        if (style != null)
            renderLook(graphics);
    }

    /** Motors are shown as they will look. */
    private ItemStack stack(int choice) {
        ItemStack stack = new ItemStack(family.items().get(choice));
        return style == null ? stack : style.set(stack);
    }

    private void renderLook(GuiGraphics graphics) {
        Vec2 at = lookButton();
        int x = Math.round(at.x) - LOOK_WIDTH / 2, y = Math.round(at.y) - LOOK_HEIGHT / 2, middle = x + LOOK_WIDTH / 2;
        graphics.fill(x, y, x + LOOK_WIDTH, y + LOOK_HEIGHT, onLook ? 0xff5a4426 : 0xf0201d1b);
        frame(graphics, x, y, LOOK_WIDTH, LOOK_HEIGHT, onLook ? 0xfffbdc7d : BRASS);
        frame(graphics, x + 1, y + 1, LOOK_WIDTH - 2, LOOK_HEIGHT - 2, DARK_BRASS);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(middle, y + 36, 0);
        pose.scale(2.3f, 2.3f, 2.3f);
        graphics.renderItem(stack(selected), -8, -8);
        pose.popPose();
        pose.pushPose();
        pose.translate(0, 0, 500);
        graphics.drawCenteredString(font, Component.translatable("switchgear.motor_style"), middle, y + 5, 0xd9a441);
        graphics.drawCenteredString(font, style.title(), middle, y + LOOK_HEIGHT - 20, 0xffffff);
        // One dot for every look
        int count = MotorStyle.values().length;
        for (int i = 0; i < count; i++) {
            int dot = middle - (count * 6 - 2) / 2 + i * 6;
            graphics.fill(dot, y + LOOK_HEIGHT - 8, dot + 4, y + LOOK_HEIGHT - 5, i == style.ordinal() ? 0xfffbdc7d : 0xff6b655c);
        }
        pose.popPose();
    }
}
