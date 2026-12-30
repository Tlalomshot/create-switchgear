package com.switchgear.client;

import com.switchgear.wiretag.WireTag;
import com.switchgear.wiretag.WireTagTextPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** What the next tag says. */
public class WireTagScreen extends Screen {
    private final String before;
    private final boolean yellow;
    private EditBox text;

    public WireTagScreen(String before, boolean yellow) {
        super(Component.translatable("switchgear.wire_tag.title"));
        this.before = before;
        this.yellow = yellow;
    }

    @Override
    protected void init() {
        text = new EditBox(font, width / 2 - 30, height / 2 - 10, 60, 20, title);
        text.setMaxLength(WireTag.LONGEST);
        text.setFilter(value -> value.isEmpty() || WireTag.clean(value).equalsIgnoreCase(value));
        text.setValue(before);
        text.setHighlightPos(0);
        addRenderableWidget(text);
        setInitialFocus(text);
        addRenderableWidget(Button.builder(Component.literal("-"), button -> step(-1)).bounds(width / 2 - 54, height / 2 - 10, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+"), button -> step(1)).bounds(width / 2 + 34, height / 2 - 10, 20, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> finish()).bounds(width / 2 - 40, height / 2 + 18, 80, 20).build());
    }

    private void step(int by) {
        String value = text.getValue();
        if (by > 0)
            text.setValue(WireTag.next(value));
        else if (value.matches(".*[0-9]")) {
            String number = value.replaceAll("^.*?([0-9]+)$", "$1");
            text.setValue(value.substring(0, value.length() - number.length()) + Math.max(0, Integer.parseInt(number) - 1));
        }
    }

    private void finish() {
        PacketDistributor.sendToServer(new WireTagTextPayload(WireTag.clean(text.getValue())));
        onClose();
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            finish();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        graphics.fill(0, 0, width, height, 0x50000000);
        int x = width / 2, y = height / 2;
        graphics.fill(x - 72, y - 36, x + 72, y + 46, 0xf0201d1b);
        graphics.renderOutline(x - 72, y - 36, 144, 82, yellow ? 0xffd9a321 : 0xffd8d8d2);
        graphics.drawCenteredString(font, title, x, y - 28, 0xe8e0d0);
    }
}