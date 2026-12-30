package com.switchgear.client;

import com.switchgear.Switchgear;
import com.switchgear.motor.MotorKind;
import com.switchgear.motor.NamePlate;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** The plate of a motor as large as the screen allows: what it takes and how it is wired. */
public class NamePlateScreen extends Screen {
    private static final int WIDTH = 256, HEIGHT = 214;
    private static final int METAL = 0xffd3d8d4, LIGHT = 0xffeef1ee, INK = 0xff1c1d20, FAINT = 0xff6d7470, FRAME = 0xff4a4f4c;
    private static final int[] COLORS = {0xff7a4a22, 0xff1c1c1e, 0xff7d8288};

    private final MotorKind kind;
    private final BlockPos pos;
    private int left;
    private int top;

    public NamePlateScreen(MotorKind kind, BlockPos pos) {
        super(Switchgear.MOTORS.get(kind).get().getName());
        this.kind = kind;
        this.pos = pos;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("switchgear.plate." + key, args);
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        onClose();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (minecraft != null && minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        graphics.fill(0, 0, width, height, 0x70000000);
    }

    /** A field of the plate: what it is, small, and its value. */
    private void field(GuiGraphics g, int x, int y, int w, String label, String value) {
        g.renderOutline(x, y, w + 1, 23, FRAME);
        small(g, label, x + 3, y + 3, FAINT);
        int space = w - 6, wide = font.width(value);
        float scale = Math.min(1, space / (float) wide);
        g.pose().pushPose();
        g.pose().translate(x + 3 + (space - wide * scale) / 2, y + 12 + (1 - scale) * 4, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, value, 0, 0, INK, false);
        g.pose().popPose();
    }

    private void small(GuiGraphics g, String text, float x, float y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    private void smallCentered(GuiGraphics g, String text, float x, float y, int color, int space) {
        float scale = Math.min(0.75f, space / (float) Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x - font.width(text) * scale / 2, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    private static void screw(GuiGraphics g, int x, int y) {
        g.fill(x - 3, y - 2, x + 3, y + 2, 0xff8d9490);
        g.fill(x - 2, y - 3, x + 2, y + 3, 0xff8d9490);
        g.fill(x - 2, y - 1, x + 2, y + 1, 0xff55595a);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        super.render(g, mouseX, mouseY, partialTicks);
        g.fill(left - 2, top - 2, left + WIDTH + 2, top + HEIGHT + 2, 0xff2b2e2c);
        g.fill(left, top, left + WIDTH, top + HEIGHT, METAL);
        g.fill(left, top, left + WIDTH, top + 1, LIGHT);
        g.fill(left, top, left + 1, top + HEIGHT, LIGHT);
        for (int x : new int[]{left + 7, left + WIDTH - 7})
            for (int y : new int[]{top + 7, top + HEIGHT - 7})
                screw(g, x, y);

        // Name of the maker, and what it is
        g.fill(left + 16, top + 6, left + 94, top + 28, INK);
        g.drawString(font, "SWITCHGEAR", left + 16 + (78 - font.width("SWITCHGEAR")) / 2, top + 13, METAL, false);
        g.drawString(font, (kind.threePhase() ? "3~ " : "1~ ") + text("motor").getString(), left + 100, top + 8, INK, false);
        small(g, text("type." + NamePlate.type(kind)).getString(), left + 100, top + 20, INK);
        String serial = "No. " + NamePlate.serial(pos);
        small(g, serial, left + WIDTH - 16 - font.width(serial) * 0.75f, top + 9, INK);

        int x = left + 8, y = top + 33, all = WIDTH - 16;
        field(g, x, y, 80, "kW (HP)", NamePlate.kilowatts(kind) + " (" + NamePlate.horsepower(kind) + ")");
        field(g, x + 80, y, 80, text("speed").getString(), NamePlate.rpm(kind));
        field(g, x + 160, y, all - 160, "Hz", "50");
        y += 22;
        field(g, x, y, 80, "V", NamePlate.volts(kind));
        field(g, x + 80, y, 80, "A", NamePlate.amps(kind));
        boolean cage = !kind.isSlipRing() && !kind.isSynchronous();
        field(g, x + 160, y, all - 160, cage ? "Ip/In" : kind.isSlipRing() ? text("rotor").getString() : text("excitation").getString(),
                cage ? "6.5" : kind.isSlipRing() ? NamePlate.number(230 / kind.amps * 0.6) + " \u03a9" : "24 V DC");
        y += 26;

        NamePlate.Scheme[] schemes = NamePlate.schemes(kind);
        int w = all / schemes.length;
        for (int i = 0; i < schemes.length; i++)
            scheme(g, schemes[i], x + i * w, y, w, 104);
        y += 108;
        String line = kind.hasSixEnds() ? text("three_wires", kind.isHighVoltage() ? 690 : 400).getString() : text("terminals").getString();
        smallCentered(g, line, left + WIDTH / 2f, y + 1, INK, WIDTH - 32);
        smallCentered(g, "CREATE: SWITCHGEAR", left + WIDTH / 2f, y + 11, FAINT, WIDTH - 32);
    }

    private static void terminal(GuiGraphics g, int x, int y) {
        g.fill(x - 3, y - 2, x + 4, y + 3, INK);
        g.fill(x - 2, y - 3, x + 3, y + 4, INK);
        g.fill(x - 1, y - 1, x + 2, y + 2, 0xffd08a50);
    }

    private void scheme(GuiGraphics g, NamePlate.Scheme s, int x, int y, int w, int h) {
        g.renderOutline(x, y, w + 1, h, FRAME);
        boolean two = s.upper() != null;
        // Its voltage and the sign for it
        g.drawString(font, s.title(), x + 5, y + 5, INK, false);
        sign(g, s.joint(), x + w - 14, y + 5);
        int count = s.lower().length, step = 30, first = x + w / 2 - (count - 1) * step / 2;
        int up = y + 36, low = two ? y + 62 : y + 48;
        for (int i = 0; i < count; i++) {
            int at = first + i * step, color = count == 3 ? COLORS[i] : i == 0 ? 0xffa03030 : 0xff2f55a0;
            if (two && s.joint() == NamePlate.Joint.DELTA)
                g.fill(at - 1, up, at + 2, low, INK);
            g.fill(at - 1, low, at + 2, low + 18, color);
            if (two)
                smallCentered(g, s.upper()[i], at + 0.5f, up - 11, INK, 28);
            g.drawString(font, s.lower()[i], at + 6, low - 4, INK, false);
            g.drawString(font, s.leads()[i], at - font.width(s.leads()[i]) / 2 + 1, low + 20, color, false);
        }
        if (two && s.joint() == NamePlate.Joint.STAR)
            g.fill(first, up - 1, first + (count - 1) * step, up + 2, INK);
        for (int i = 0; i < count; i++) {
            if (two)
                terminal(g, first + i * step, up);
            terminal(g, first + i * step, low);
        }
        if (s.note() != null)
            smallCentered(g, text("note." + s.note()).getString(), x + w / 2f, y + h - 9, 0xff9a2a2a, w - 6);
    }

    /** A triangle or a star, as they are drawn everywhere */
    private static void sign(GuiGraphics g, NamePlate.Joint joint, int x, int y) {
        if (joint == NamePlate.Joint.DELTA) {
            for (int i = 0; i < 8; i++) {
                int half = (i + 1) / 2;
                g.fill(x + 4 - half, y + i, x + 5 - half, y + i + 1, INK);
                g.fill(x + 4 + half, y + i, x + 5 + half, y + i + 1, INK);
            }
            g.fill(x, y + 7, x + 9, y + 8, INK);
        } else if (joint == NamePlate.Joint.STAR) {
            for (int i = 0; i < 4; i++) {
                g.fill(x + i, y + i, x + i + 1, y + i + 1, INK);
                g.fill(x + 8 - i, y + i, x + 9 - i, y + i + 1, INK);
            }
            g.fill(x + 4, y + 4, x + 5, y + 8, INK);
        }
    }
}