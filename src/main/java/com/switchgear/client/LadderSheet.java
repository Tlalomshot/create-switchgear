package com.switchgear.client;

import com.switchgear.plc.Ladder;
import com.switchgear.plc.Ladder.Contact;
import com.switchgear.plc.Ladder.Node;
import com.switchgear.plc.Ladder.Output;
import com.switchgear.plc.Ladder.Parallel;
import com.switchgear.plc.Ladder.Rung;
import com.switchgear.plc.Ladder.Series;
import com.switchgear.plc.PlcProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The diagram in the window of a PLC: draws the rungs, shows where the power flows and takes the parts that are put into it. */
public class LadderSheet extends AbstractWidget {
    /** What a click on the diagram does. Without a tool it selects. */
    public enum Tool {
        OPEN, CLOSED, EDGE, BRANCH, COIL, TIMER, COUNTER, DELETE;

        String key() {
            return "switchgear.ladder.tool." + name().toLowerCase(java.util.Locale.ROOT);
        }

        boolean isContact() {
            return this == OPEN || this == CLOSED || this == EDGE;
        }

        Output output() {
            return this == COIL ? Output.COIL : this == TIMER ? Output.TON : this == COUNTER ? Output.CTU : null;
        }
    }

    static final int ON = 0xff4dff6e;
    static final int OFF = 0xff7c868c;
    static final int TEXT = 0xffffffff;
    static final int NAME = 0xffa8c4d8;
    static final int EDGE = 0xff4a5258;
    static final int SELECTED = 0xffffd34d;
    private static final int GLOW = 0x504dff6e;
    private static final int SHEET = 0xff101315;
    private static final int BAND_COLOR = 0xff20282e;
    private static final int RAIL = 0xffe8b060;

    private static final int BAND = 12;
    private static final int ROW = 36;
    /** From the top of a row to its wire. */
    private static final int WIRE = 19;
    private static final int CELL = 46;
    private static final int MIN_CELL = 38;
    /** Room for the output at the end of a rung. */
    private static final int OUTPUT = 60;
    private static final int MARGIN = 7;

    private enum Area { CONTACT, WIRE, OUTPUT, TITLE, TEXT, NEW }

    /** Something to click on. */
    private record Hit(Area area, Rung rung, Contact contact, Series series, int x, int y, int w, int h) {
        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private final Font font = Minecraft.getInstance().font;
    private final Runnable onSelect;
    private final Runnable onEdit;
    private final List<Hit> hits = new ArrayList<>();
    Ladder ladder;
    private Map<String, String> names = new HashMap<>();
    Tool tool;
    /** The selected rung, with one of its contacts, or its title, or otherwise its output. */
    Rung rung;
    Contact contact;
    boolean title;
    /** Null while the diagram is not what the PLC runs. */
    PlcProgram.State live;
    private Contact dragFrom;
    private int cell = CELL;
    private double scrollX;
    private double scrollY;
    private int contentWidth;
    private int contentHeight;
    private boolean toEnd;

    public LadderSheet(Runnable onSelect, Runnable onEdit) {
        super(0, 0, 10, 10, Component.translatable("switchgear.plc.title"));
        this.onSelect = onSelect;
        this.onEdit = onEdit;
    }

    void show(Ladder ladder) {
        this.ladder = ladder;
        select(null, null, false);
        refresh();
    }

    void refresh() {
        names = new HashMap<>();
        ladder.names(names);
    }

    void select(Rung rung, Contact contact, boolean title) {
        this.rung = rung;
        this.contact = contact;
        this.title = title;
    }

    // Drawing.

    private static int color(boolean on) {
        return on ? ON : OFF;
    }

    private static void wire(GuiGraphics g, int x1, int x2, int y, boolean on) {
        g.fill(x1, y - 1, x2, y + 1, color(on));
    }

    private static void post(GuiGraphics g, int x, int y1, int y2, boolean on) {
        g.fill(x - 1, y1 - 1, x + 1, y2 + 1, color(on));
    }

    static void drawContact(GuiGraphics g, int middle, int y, boolean negated, char edge, int before, int after, int inside) {
        g.fill(middle - 5, y - 6, middle - 3, y + 6, before);
        g.fill(middle + 3, y - 6, middle + 5, y + 6, after);
        if (negated)
            for (int i = 0; i < 12; i++)
                g.fill(middle - 6 + i, y + 5 - i, middle - 4 + i, y + 6 - i, inside);
        if (edge != 0) {
            g.fill(middle, y - 4, middle + 1, y + 4, inside);
            for (int i = 0; i < 3; i++) {
                int tip = edge == 'R' ? y - 4 + i : y + 3 - i;
                g.fill(middle - i, tip, middle + i + 1, tip + 1, inside);
            }
        }
    }

    static void drawCoil(GuiGraphics g, int middle, int y, int color, boolean glow) {
        for (int dy = -7; dy < 7; dy++)
            for (int dx = -7; dx < 7; dx++) {
                double r = Math.hypot(dx + 0.5, dy + 0.5);
                if (r < 7.2 && (r > 5.4 || glow))
                    g.fill(middle + dx, y + dy, middle + dx + 1, y + dy + 1, r > 5.4 ? color : GLOW);
            }
    }

    private void centered(GuiGraphics g, String text, int middle, int y, int color, int width) {
        String shown = font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - 4) + "\u2026";
        g.drawString(font, shown, middle - font.width(shown) / 2, y, color, false);
    }

    private static void outline(GuiGraphics g, Hit hit, int color) {
        g.renderOutline(hit.x, hit.y, hit.w, hit.h, color);
    }

    private static int rows(Series series) {
        int rows = 1;
        for (Node node : series.parts)
            if (node instanceof Parallel parallel)
                rows = Math.max(rows, rows(parallel));
        return rows;
    }

    private static int rows(Parallel parallel) {
        return parallel.branches.stream().mapToInt(LadderSheet::rows).sum();
    }

    private static int columns(Series series) {
        return series.parts.stream().mapToInt(LadderSheet::columns).sum();
    }

    private static int columns(Node node) {
        return node instanceof Parallel parallel ? Math.max(1, parallel.branches.stream().mapToInt(LadderSheet::columns).max().orElse(1)) : 1;
    }

    private static int columns(Rung rung) {
        return rung.isText() ? 1 : Math.max(columns(rung.logic), rung.reset == null ? 0 : columns(rung.reset));
    }

    private boolean isClosed(Contact contact) {
        // An edge lasts for one tick, which nobody would see.
        return live != null && (contact.edge == 0 && live.get(contact.group, contact.number)) != contact.negated;
    }

    /** @return whether power comes out at its end */
    private boolean drawSeries(GuiGraphics g, Rung rung, Series series, int x, int y, boolean power) {
        for (Node node : series.parts) {
            int width = columns(node) * cell;
            if (node instanceof Parallel parallel) {
                boolean out = false;
                int branchY = y;
                int last = y;
                int start = hits.size();
                for (Series branch : parallel.branches) {
                    boolean branchOut = drawSeries(g, rung, branch, x, branchY, power);
                    int end = x + columns(branch) * cell;
                    wire(g, end, x + width, branchY, branchOut);
                    if (end < x + width)
                        hits.add(start, new Hit(Area.WIRE, rung, null, branch, end, branchY - WIRE, x + width - end, ROW));
                    out |= branchOut;
                    last = branchY;
                    branchY += rows(branch) * ROW;
                }
                post(g, x, y, last, power);
                post(g, x + width, y, last, out);
                power = out;
            } else {
                Contact contact = (Contact) node;
                boolean closed = isClosed(contact);
                boolean out = power && closed;
                int middle = x + cell / 2;
                wire(g, x, middle - 4, y, power);
                wire(g, middle + 4, x + width, y, out);
                if (closed)
                    g.fill(middle - 3, y - 6, middle + 3, y + 6, GLOW);
                drawContact(g, middle, y, contact.negated, contact.edge, color(power), color(out), color(closed));
                centered(g, contact.address(), middle, y - 16, TEXT, cell);
                centered(g, names.getOrDefault(contact.address(), ""), middle, y + 8, NAME, cell - 2);
                hits.add(new Hit(Area.CONTACT, rung, contact, series, x, y - WIRE + 1, cell, ROW));
                power = out;
            }
            x += width;
        }
        return power;
    }

    private void drawBlock(GuiGraphics g, Rung rung, int x, int y, int bottom, int right, boolean power) {
        boolean done = live != null && live.get(rung.group, rung.number);
        int left = right - 6 - 50;
        int middle = left + 25;
        wire(g, right - 6, right, y, done);
        g.fill(left, y - 15, left + 50, bottom + 14, 0xff1b2024);
        g.renderOutline(left, y - 15, 50, bottom - y + 29, color(power || done));
        centered(g, rung.output + " " + rung.address(), middle, y - 12, TEXT, 48);
        int now = live == null ? 0 : rung.output == Output.CTU ? live.count(rung.number) : live.ticks(rung.number);
        double target = rung.output == Output.CTU ? rung.limit : rung.limit * 20;
        centered(g, value(rung), middle, y - 2, NAME, 48);
        g.fill(left + 4, y + 8, left + 46, y + 10, OFF);
        g.fill(left + 4, y + 8, left + 4 + (int) Math.round(42 * Mth.clamp(now / Math.max(1, target), 0, 1)), y + 10, ON);
        if (rung.output == Output.CTU)
            g.drawString(font, "R", left + 4, bottom - 4, TEXT, false);
    }

    /** The time or count of an output, with where it is now if that is known. */
    String value(Rung rung) {
        String target = Ladder.number(rung.limit);
        if (rung.output == Output.CTU)
            return live == null ? target : live.count(rung.number) + "/" + target;
        return live == null ? target + " s" : live.ticks(rung.number) / 2 / 10f + "/" + target + " s";
    }

    private void drawRung(GuiGraphics g, Rung rung, int number, int x, int y, int right) {
        g.fill(getX() + 1, y, getX() + width - 1, y + BAND, BAND_COLOR);
        String heading = rung.title();
        g.drawString(font, number + "  " + (heading.isEmpty() ? "" : heading), getX() + 5, y + 2, heading.isEmpty() ? OFF : NAME, false);
        hits.add(new Hit(Area.TITLE, rung, null, null, getX() + 1, y, width - 2, BAND));
        int height = height(rung);
        int wireY = y + BAND + WIRE;
        g.fill(x - 2, y + BAND, x, y + height, RAIL);
        g.fill(right, y + BAND, right + 2, y + height, RAIL);
        if (rung.isText()) {
            g.drawString(font, font.plainSubstrByWidth(rung.line(Ladder.Words.ENGLISH).strip(), right - x - 12), x + 6, wireY - 10, TEXT, false);
            g.drawString(font, font.plainSubstrByWidth(Component.translatable("switchgear.ladder.only_text").getString(), right - x - 12), x + 6, wireY + 2, OFF, false);
            hits.add(new Hit(Area.TEXT, rung, null, null, x, wireY - WIRE + 1, right - x, ROW - 2));
            return;
        }
        boolean on = live != null;
        int output = right - OUTPUT;
        boolean power = drawSide(g, rung, rung.logic, x, wireY, output, on);
        int bottom = wireY;
        if (rung.reset != null) {
            bottom += rows(rung.logic) * ROW;
            drawSide(g, rung, rung.reset, x, bottom, output, on);
        }
        if (rung.output == Output.COIL) {
            boolean set = on && live.get(rung.group, rung.number);
            int middle = output + OUTPUT / 2;
            wire(g, output, middle - 6, wireY, power);
            wire(g, middle + 6, right, wireY, power);
            drawCoil(g, middle, wireY, color(set), set);
            centered(g, rung.address(), middle, wireY - 16, TEXT, OUTPUT);
            centered(g, names.getOrDefault(rung.address(), ""), middle, wireY + 8, NAME, OUTPUT - 4);
        } else
            drawBlock(g, rung, output, wireY, bottom, right, power);
        hits.add(new Hit(Area.OUTPUT, rung, null, null, output, wireY - WIRE + 1, OUTPUT, bottom - wireY + ROW));
    }

    private boolean drawSide(GuiGraphics g, Rung rung, Series series, int x, int y, int output, boolean on) {
        int end = x + columns(series) * cell;
        hits.add(new Hit(Area.WIRE, rung, null, series, x, y - WIRE + 1, output - x, ROW - 2));
        boolean power = drawSeries(g, rung, series, x, y, on);
        wire(g, end, output + 4, y, power);
        return power;
    }

    private static int height(Rung rung) {
        return BAND + (rung.isText() ? 1 : rows(rung.logic) + (rung.reset == null ? 0 : rows(rung.reset))) * ROW + 4;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        int inner = width - 2 * MARGIN - 4;
        int columns = ladder.rungs.stream().mapToInt(LadderSheet::columns).max().orElse(1);
        cell = Mth.clamp((inner - OUTPUT) / columns, MIN_CELL, CELL);
        contentWidth = Math.max(inner, columns * cell + OUTPUT);
        contentHeight = ladder.rungs.stream().mapToInt(LadderSheet::height).sum() + 22;
        if (toEnd)
            scrollY = contentHeight;
        toEnd = false;
        scrollX = Mth.clamp(scrollX, 0, contentWidth - inner);
        scrollY = Mth.clamp(scrollY, 0, Math.max(0, contentHeight - height));

        g.fill(getX(), getY(), getX() + width, getY() + height, SHEET);
        g.enableScissor(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1);
        int x = getX() + MARGIN - (int) scrollX;
        int y = getY() + 1 - (int) scrollY;
        for (int i = 0; i < ladder.rungs.size(); i++) {
            Rung next = ladder.rungs.get(i);
            drawRung(g, next, i + 1, x, y, x + contentWidth);
            y += height(next);
        }
        Hit add = new Hit(Area.NEW, null, null, null, getX() + 1, y, width - 2, Math.max(20, getY() + height - y));
        hits.add(add);
        boolean over = isHovered() && add.contains(mouseX, mouseY);
        g.drawCenteredString(font, Component.translatable("switchgear.ladder.new"), getX() + width / 2, y + 7, over ? ON : NAME);

        for (Hit hit : hits)
            if (hit.rung != null && hit.rung == rung && (contact != null ? hit.contact == contact
                    : title ? hit.area == Area.TITLE : hit.area == Area.OUTPUT || hit.area == Area.TEXT))
                outline(g, hit, SELECTED);
        if (isHovered())
            drawTool(g, at(mouseX, mouseY), mouseX);
        g.disableScissor();

        if (contentHeight > height) {
            int size = Math.max(12, height * height / contentHeight);
            int top = getY() + (int) ((height - size) * scrollY / (contentHeight - height));
            g.fill(getX() + width - 3, top, getX() + width - 1, top + size, NAME);
        }
        if (contentWidth > inner) {
            int size = Math.max(12, width * inner / contentWidth);
            int left = getX() + (int) ((width - size) * scrollX / (contentWidth - inner));
            g.fill(left, getY() + height - 3, left + size, getY() + height - 1, NAME);
        }
        g.renderOutline(getX(), getY(), width, height, EDGE);
    }

    /** Shows what a click would do. */
    private void drawTool(GuiGraphics g, Hit hit, int mouseX) {
        if (hit == null)
            return;
        if (tool == null) {
            if (hit.area == Area.CONTACT || hit.area == Area.OUTPUT || hit.area == Area.TITLE || hit.area == Area.TEXT)
                outline(g, hit, 0x60ffffff);
        } else if (tool.isContact()) {
            if (hit.area == Area.CONTACT) {
                int x = isAfter(hit, mouseX) ? hit.x + hit.w : hit.x;
                g.fill(x - 1, hit.y, x + 1, hit.y + hit.h, SELECTED);
            } else if (hit.area == Area.WIRE)
                outline(g, hit, SELECTED);
        } else if (tool == Tool.DELETE) {
            if (hit.area != Area.WIRE && hit.area != Area.NEW)
                outline(g, hit, 0xffff6050);
        } else if (tool == Tool.BRANCH) {
            for (Hit other : hits)
                if (other.contact != null && (other.contact == dragFrom || other == hit))
                    outline(g, other, SELECTED);
        } else if (hit.rung != null && !hit.rung.isText())
            for (Hit other : hits)
                if (other.rung == hit.rung && other.area == Area.OUTPUT)
                    outline(g, other, SELECTED);
    }

    /** The full name of what is below the mouse, or null. */
    Component tooltip(int mouseX, int mouseY) {
        Hit hit = isHovered() && tool == null ? at(mouseX, mouseY) : null;
        if (hit == null || hit.area != Area.CONTACT && hit.area != Area.OUTPUT)
            return null;
        String address = hit.contact != null ? hit.contact.address() : hit.rung.address();
        String name = names.getOrDefault(address, "");
        return name.isEmpty() ? null : Component.literal(address + ": " + name);
    }

    // Input.

    private static boolean isAfter(Hit hit, double x) {
        return x >= hit.x + hit.w / 2.0;
    }

    private Hit at(double x, double y) {
        for (int i = hits.size() - 1; i >= 0; i--)
            if (hits.get(i).contains(x, y))
                return hits.get(i);
        return null;
    }

    private Contact part(Contact contact) {
        contact.negated = tool == Tool.CLOSED;
        contact.edge = tool == Tool.EDGE ? 'R' : 0;
        return contact;
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        Hit hit = at(mouseX, mouseY);
        if (hit == null)
            return;
        if (tool == null) {
            if (hit.area == Area.NEW)
                add(Output.COIL);
            else {
                select(hit.area == Area.WIRE ? null : hit.rung, hit.contact, hit.area == Area.TITLE);
                onSelect.run();
            }
            return;
        }
        if (hit.area == Area.NEW) {
            if (tool.output() != null)
                add(tool.output());
            else if (tool.isContact()) {
                Rung added = ladder.add(Output.COIL);
                Contact first = part((Contact) added.logic.parts.getFirst());
                toEnd = true;
                done(added, first);
            }
            return;
        }
        if (tool == Tool.DELETE) {
            if (hit.area != Area.WIRE)
                delete(hit.rung, hit.contact);
            return;
        }
        if (hit.rung.isText())
            return;
        if (tool.isContact()) {
            if (hit.area != Area.CONTACT && hit.area != Area.WIRE)
                return;
            Contact added = part(new Contact('I', ladder.unused('I')));
            if (hit.contact != null)
                Ladder.insert(hit.rung, hit.contact, isAfter(hit, mouseX), added);
            else {
                hit.series.parts.add(added);
                hit.rung.changed();
            }
            done(hit.rung, added);
        } else if (tool == Tool.BRANCH)
            dragFrom = hit.contact;
        else {
            ladder.setOutput(hit.rung, tool.output());
            done(hit.rung, null);
        }
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        Contact from = dragFrom;
        dragFrom = null;
        Hit hit = at(mouseX, mouseY);
        if (from == null || tool != Tool.BRANCH || hit == null || hit.contact == null)
            return;
        // Mostly it is there to keep the output on.
        boolean[] seals = {hit.rung.output != Output.COIL};
        Ladder.forEach(hit.rung.logic, other -> seals[0] |= other.address().equals(hit.rung.address()));
        Contact added = seals[0] ? new Contact('I', ladder.unused('I')) : new Contact(hit.rung.group, hit.rung.number);
        if (Ladder.branch(hit.rung, from, hit.contact, added))
            done(hit.rung, added);
    }

    private void add(Output output) {
        toEnd = true;
        done(ladder.add(output), null);
    }

    void delete(Rung rung, Contact contact) {
        if (contact != null)
            Ladder.remove(rung, contact);
        else
            ladder.remove(rung);
        done(null, null);
    }

    /** With shift the tool stays. */
    private void done(Rung rung, Contact contact) {
        if (!Screen.hasShiftDown())
            tool = null;
        select(rung, contact, false);
        onEdit.run();
        onSelect.run();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (Screen.hasShiftDown())
            this.scrollX -= (scrollY + scrollX) * 20;
        else {
            this.scrollY -= scrollY * 20;
            this.scrollX -= scrollX * 20;
        }
        return true;
    }

    /** The sheet is not a button. */
    @Override
    public void playDownSound(SoundManager sounds) {
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
