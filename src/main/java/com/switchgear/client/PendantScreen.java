package com.switchgear.client;

import com.switchgear.pendant.PendantBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The pendant in the hand, large enough for the mouse. The world goes on behind it, so that one sees what moves. */
public class PendantScreen extends Screen {
    private static final float SCALE = 1.4f;

    public PendantScreen() {
        super(Component.translatable("item.switchgear.pendant_remote"));
    }

    private float left() {
        return width - 70;
    }

    private float top() {
        return height / 2f - PendantClient.HEIGHT * SCALE / 2 + 6;
    }

    /** @return the bit of the button, 4 for the mushroom button, or -1 */
    public int buttonAt(double mouseX, double mouseY) {
        double x = (mouseX - left()) / SCALE, y = (mouseY - top()) / SCALE;
        for (int i = 0; i < PendantClient.PLACES.length; i++) {
            int half = i == 4 ? 14 : 9;
            if (Math.abs(x - PendantClient.PLACES[i][0]) <= half && Math.abs(y - PendantClient.PLACES[i][1]) <= half)
                return i;
        }
        return -1;
    }

    /** For tests: where a button is on the screen */
    public double[] place(int button) {
        return new double[]{left() + PendantClient.PLACES[button][0] * SCALE, top() + PendantClient.PLACES[button][1] * SCALE};
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
    }

    @Override
    public void tick() {
        if (PendantClient.held() == null)
            onClose();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        int at = buttonAt(x, y);
        if (at < 0) {
            onClose();
        } else if (at == 4) {
            PendantClient.pushStop();
        } else {
            PendantClient.mouse = 1 << at;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        PendantClient.mouse = 0;
        return true;
    }

    /** The finger slides from one button to the next. */
    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (PendantClient.mouse != 0) {
            int at = buttonAt(x, y);
            PendantClient.mouse = at >= 0 && at < 4 ? 1 << at : PendantClient.mouse;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (minecraft != null && minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        // The arrows are buttons here and do not walk through a menu.
        return key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void removed() {
        PendantClient.mouse = 0;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        PendantBlockEntity pendant = PendantClient.held();
        if (pendant == null)
            return;
        graphics.pose().pushPose();
        graphics.pose().translate(left(), top(), 0);
        graphics.pose().scale(SCALE, SCALE, 1);
        PendantClient.picture(graphics, 0, 0, PendantClient.pressed(), pendant, buttonAt(mouseX, mouseY));
        graphics.pose().popPose();
        var state = Component.translatable("switchgear.pendant.state." + (pendant.isStopped() ? "stopped" : pendant.state().name().toLowerCase(java.util.Locale.ROOT)));
        graphics.drawString(font, state, width - 8 - font.width(state), (int) top() - 32, pendant.isStopped() ? 0xff7070 : pendant.state() == PendantBlockEntity.State.READY ? 0x70e080 : 0xffc040);
    }
}