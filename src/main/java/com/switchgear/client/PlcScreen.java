package com.switchgear.client;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.switchgear.client.LadderSheet.Tool;
import com.switchgear.plc.Ladder;
import com.switchgear.plc.Ladder.Contact;
import com.switchgear.plc.Ladder.Output;
import com.switchgear.plc.Ladder.Rung;
import com.switchgear.plc.PlcDevice;
import com.switchgear.plc.PlcException;
import com.switchgear.plc.PlcLivePayload;
import com.switchgear.plc.PlcProgram;
import com.switchgear.plc.PlcProgramPayload;
import com.switchgear.plc.PlcTemplate;
import com.switchgear.plc.PlcWatchPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The program of a PLC as a ladder diagram or as text, which is checked with every change, and a list of programs to start from. */
public class PlcScreen extends Screen {
    private static final int MAX_WIDTH = 330;
    private static final int LIST_TOP = 24;
    private static final int LIST_WIDTH = 124;
    private static final int LINE = 10;

    private static final int HEADER = 18;
    private static final int TOP = HEADER + 4;
    private static final int STATUS = 14;
    private static final int TOOLS = 46;
    private static final int PROPERTIES = 92;
    private static final int MAX_UNDO = 50;
    /** [ticks] between two questions for the values of the running program */
    private static final int WATCH = 3;

    private enum View { LADDER, TEXT, LIST }

    /** What was used last is what opens next time. */
    private static View favourite = View.LADDER;

    private record Label(Supplier<String> text, int x, int y, int color) {
    }

    private final PlcDevice plc;
    private String text;
    private View view = favourite;
    private MultiLineEditBox editor;
    private Component status = Component.empty();
    private boolean valid;
    private PlcTemplate chosen = PlcTemplate.START_STOP;

    private final LadderSheet sheet = new LadderSheet(this::rebuildWidgets, () -> edited(null));
    private final Deque<String> undo = new ArrayDeque<>();
    /** The field that was typed into last: one step back takes all of it away. */
    private String typing;
    private final List<Label> labels = new ArrayList<>();
    private final PlcProgram.State live = new PlcProgram.State();
    private boolean powered;
    /** Whether an answer has come at all. */
    private boolean known;
    private int ticks;
    private boolean warned;

    private PlcScreen(PlcDevice plc) {
        super(Component.translatable("switchgear.plc.title"));
        this.plc = plc;
        this.text = plc.source;
        sheet.show(Ladder.read(text));
    }

    public static void open(PlcDevice plc) {
        Minecraft.getInstance().setScreen(new PlcScreen(plc));
    }

    public static void show(PlcLivePayload payload) {
        if (Minecraft.getInstance().screen instanceof PlcScreen screen && screen.plc.pos.equals(payload.pos())) {
            screen.live.showLive(payload.values());
            screen.powered = payload.powered();
            screen.known = true;
        }
    }

    /** What the PLC in the world runs now. */
    private String source() {
        if (minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(plc.pos) instanceof ElectricalPanelBlockEntity panel)
            for (var attachment : panel.getAttachments())
                if (attachment instanceof PlcDevice device)
                    return device.source;
        return plc.source;
    }

    private boolean isSaved() {
        return text.equals(source());
    }

    private int contentWidth() {
        return Math.min(MAX_WIDTH, width - 10);
    }

    private int left() {
        return (width - contentWidth()) / 2;
    }

    @Override
    protected void init() {
        editor = null;
        labels.clear();
        switch (view) {
            case LADDER -> initLadder();
            case TEXT -> initEditor();
            case LIST -> initList();
        }
        check();
    }

    private void show(View next) {
        if (next != View.LIST)
            favourite = next;
        if (next == View.LADDER)
            sheet.show(Ladder.read(text));
        view = next;
        rebuildWidgets();
    }

    @Override
    public void tick() {
        super.tick();
        if (ticks++ % WATCH == 0)
            PacketDistributor.sendToServer(new PlcWatchPayload(plc.pos));
        sheet.live = known && powered && isSaved() ? live : null;
    }

    // Text and list.

    private void initEditor() {
        int content = contentWidth();
        int editorHeight = Math.max(60, height - 150);
        editor = new MultiLineEditBox(font, left(), 28, content, editorHeight, Component.translatable("switchgear.plc.placeholder"), title);
        editor.setCharacterLimit(PlcProgram.MAX_LENGTH);
        editor.setValue(text);
        editor.setValueListener(value -> {
            text = value;
            warned = false;
            check();
        });
        addRenderableWidget(editor);
        int first = Math.min(content / 2, font.width(Component.translatable("switchgear.plc.templates")) + 12);
        int part = (content - first - 12) / 3;
        button("switchgear.plc.templates", 0, first, () -> show(View.LIST));
        button("switchgear.ladder.ladder", first + 4, part, () -> show(View.LADDER));
        button("switchgear.ladder.save", first + part + 8, part, this::save);
        button("switchgear.ladder.close", first + 2 * part + 12, part, this::onClose);
        setInitialFocus(editor);
    }

    private void initList() {
        PlcTemplate[] templates = PlcTemplate.values();
        // Everything has to fit into the smallest window too.
        int step = Math.min(20, (height - 30 - LIST_TOP) / templates.length);
        for (int i = 0; i < templates.length; i++) {
            PlcTemplate template = templates[i];
            Button button = Button.builder(Component.translatable(template.nameKey()), b -> {
                chosen = template;
                rebuildWidgets();
            }).bounds(left(), LIST_TOP + i * step, LIST_WIDTH, step - 1).build();
            button.active = template != chosen;
            addRenderableWidget(button);
        }
        int half = (contentWidth() - 4) / 2;
        button("switchgear.plc.use", 0, half, () -> {
            remember(null);
            text = chosen.text(I18n::get);
            warned = false;
            show(favourite);
        });
        button("gui.back", half + 4, half, () -> show(favourite));
    }

    private void button(String key, int x, int buttonWidth, Runnable action) {
        addRenderableWidget(Button.builder(Component.translatable(key), b -> action.run()).bounds(left() + x, height - 26, buttonWidth, 20).build());
    }

    // Ladder.

    /** A dark button without a frame of stone. */
    private static class Flat extends Button {
        private final boolean selected;
        private final Tool icon;
        private final char edge;

        Flat(int x, int y, int width, int height, Component label, boolean selected, Tool icon, char edge, Runnable action) {
            super(x, y, width, height, label, b -> action.run(), DEFAULT_NARRATION);
            this.selected = selected;
            this.icon = icon;
            this.edge = edge;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            var font = Minecraft.getInstance().font;
            int color = active ? 0xffffffff : 0xff5a6268;
            g.fill(getX(), getY(), getX() + width, getY() + height, selected ? 0xff2c5a38 : active && isHovered() ? 0xff3a434a : 0xff262c31);
            g.renderOutline(getX(), getY(), width, height, selected ? 0xff9dffae : isFocused() ? 0xffffffff : LadderSheet.EDGE);
            int middle = getX() + width / 2;
            if (icon == null) {
                g.drawCenteredString(font, getMessage(), middle, getY() + (height - 8) / 2, color);
                return;
            }
            boolean labelled = height > 20;
            int y = getY() + (labelled ? 8 : height / 2);
            draw(g, middle, y, color);
            if (labelled)
                g.drawCenteredString(font, getMessage(), middle, getY() + height - 10, 0xffd0d8dc);
        }

        private void draw(GuiGraphics g, int middle, int y, int color) {
            switch (icon) {
                case OPEN, CLOSED, EDGE -> {
                    int half = width > 30 ? 13 : 8;
                    g.fill(middle - half, y, middle - 4, y + 1, color);
                    g.fill(middle + 4, y, middle + half, y + 1, color);
                    LadderSheet.drawContact(g, middle, y, icon == Tool.CLOSED, edge, color, color, color);
                }
                case BRANCH -> {
                    g.renderOutline(middle - 8, y - 4, 16, 9, color);
                    g.fill(middle - 13, y - 4, middle + 13, y - 3, color);
                }
                case COIL -> {
                    g.fill(middle - 13, y, middle - 6, y + 1, color);
                    g.fill(middle + 6, y, middle + 13, y + 1, color);
                    g.pose().pushPose();
                    g.pose().translate(middle, y + 0.5, 0);
                    g.pose().scale(0.85f, 0.85f, 1);
                    LadderSheet.drawCoil(g, 0, 0, color, false);
                    g.pose().popPose();
                }
                case TIMER, COUNTER -> {
                    g.renderOutline(middle - 12, y - 6, 24, 12, color);
                    g.drawCenteredString(Minecraft.getInstance().font, icon == Tool.TIMER ? "TON" : "CTU", middle, y - 4, color);
                }
                case DELETE -> {
                    for (int i = 0; i < 10; i++) {
                        g.fill(middle - 5 + i, y - 5 + i, middle - 3 + i, y - 4 + i, 0xffff7a6a);
                        g.fill(middle + 4 - i, y - 5 + i, middle + 6 - i, y - 4 + i, 0xffff7a6a);
                    }
                }
            }
        }
    }

    private Flat flat(int x, int y, int w, int h, Component label, boolean selected, Runnable action) {
        return addRenderableWidget(new Flat(x, y, w, h, label, selected, null, (char) 0, action));
    }

    private void initLadder() {
        int x = width - 4;
        x = header(x, "switchgear.ladder.close", this::onClose);
        x = header(x, "switchgear.ladder.save", this::save);
        x = header(x, "switchgear.ladder.text", () -> show(View.TEXT));
        header(x, "switchgear.plc.templates", () -> show(View.LIST));

        Tool[] tools = Tool.values();
        int step = Math.min(30, (height - TOP - 2) / tools.length);
        for (int i = 0; i < tools.length; i++) {
            Tool tool = tools[i];
            Flat button = addRenderableWidget(new Flat(4, TOP + i * step, TOOLS, step - 2, Component.translatable(tool.key()), sheet.tool == tool, tool,
                    tool == Tool.EDGE ? 'R' : 0, () -> {
                // Something is selected already, so there is nothing to ask.
                if (tool == Tool.DELETE && sheet.rung != null && !sheet.title) {
                    sheet.delete(sheet.rung, sheet.contact);
                    return;
                }
                sheet.tool = sheet.tool == tool ? null : tool;
                rebuildWidgets();
            }));
            button.setTooltip(Tooltip.create(Component.translatable(tool.key() + ".hint")));
        }

        sheet.setX(TOOLS + 8);
        sheet.setY(TOP);
        sheet.setWidth(width - TOOLS - PROPERTIES - 16);
        sheet.setHeight(height - TOP - STATUS - 6);
        addRenderableWidget(sheet);
        initProperties(width - PROPERTIES - 4 + 5, TOP + 5, PROPERTIES - 10);
    }

    private int header(int right, String key, Runnable action) {
        Component label = Component.translatable(key);
        int w = font.width(label) + 10;
        flat(right - w, 2, w, HEADER - 4, label, false, action);
        return right - w - 3;
    }

    private void label(int x, int y, int color, Supplier<String> text) {
        labels.add(new Label(text, x, y, color));
    }

    private void label(int x, int y, int color, String key) {
        label(x, y, color, () -> I18n.get(key));
    }

    private EditBox field(int x, int y, int w, int length, String value, Consumer<String> listener) {
        EditBox field = new EditBox(font, x, y, w, 14, Component.empty());
        field.setMaxLength(length);
        field.setValue(value);
        field.moveCursorToStart(false);
        field.setResponder(listener);
        return addRenderableWidget(field);
    }

    /** The settings of what is selected. */
    private void initProperties(int x, int y, int w) {
        Rung rung = sheet.rung;
        Contact contact = sheet.contact;
        if (rung == null || rung.isText() && !sheet.title) {
            String key = rung != null ? "switchgear.ladder.only_text.hint" : sheet.tool != null ? sheet.tool.key() + ".hint" : "switchgear.ladder.help";
            for (FormattedCharSequence line : font.split(Component.translatable(key), w)) {
                StringBuilder plain = new StringBuilder();
                line.accept((index, style, code) -> {
                    plain.appendCodePoint(code);
                    return true;
                });
                label(x, y, LadderSheet.NAME, plain::toString);
                y += LINE;
            }
            return;
        }
        if (sheet.title) {
            int index = sheet.ladder.rungs.indexOf(rung);
            label(x, y, LadderSheet.TEXT, "switchgear.ladder.title");
            field(x, y + 12, w, Ladder.TITLE_LENGTH, rung.title(), value -> {
                rung.setTitle(value);
                edited("title");
            });
            int half = (w - 2) / 2;
            flat(x, y + 32, half, 14, Component.translatable("switchgear.ladder.up"), false, () -> move(rung, -1)).active = index > 0;
            flat(x + half + 2, y + 32, half, 14, Component.translatable("switchgear.ladder.down"), false, () -> move(rung, 1)).active = index < sheet.ladder.rungs.size() - 1;
            return;
        }

        boolean coil = contact == null && rung.output == Output.COIL;
        label(x, y, LadderSheet.TEXT, contact != null ? contact.edge != 0 ? contact.edge == 'R' ? "switchgear.ladder.rise" : "switchgear.ladder.fall"
                : contact.negated ? "switchgear.ladder.closed" : "switchgear.ladder.open"
                : "switchgear.ladder." + rung.output.name().toLowerCase(java.util.Locale.ROOT));
        y += 12;
        if (contact != null) {
            int quarter = (w - 6) / 4;
            for (int i = 0; i < 4; i++) {
                char edge = i == 2 ? 'R' : i == 3 ? 'F' : 0;
                boolean negated = i == 1;
                boolean selected = contact.edge == edge && (edge != 0 || contact.negated == negated);
                addRenderableWidget(new Flat(x + i * (quarter + 2), y, quarter, 15, Component.empty(), selected, i == 1 ? Tool.CLOSED : i == 0 ? Tool.OPEN : Tool.EDGE, edge, () -> {
                    contact.edge = edge;
                    contact.negated = negated;
                    change(rung);
                })).setTooltip(Tooltip.create(Component.translatable("switchgear.ladder." + new String[]{"open", "closed", "rise", "fall"}[i])));
            }
            y += 19;
        } else if (rung.output.isTimer()) {
            Output[] kinds = {Output.TON, Output.TOF, Output.TP};
            int third = (w - 4) / 3;
            for (int i = 0; i < 3; i++) {
                Output kind = kinds[i];
                flat(x + i * (third + 2), y, third, 14, Component.literal(kind.name()), rung.output == kind, () -> {
                    sheet.ladder.setOutput(rung, kind);
                    change(rung);
                }).setTooltip(Tooltip.create(Component.translatable("switchgear.ladder." + kind.name().toLowerCase(java.util.Locale.ROOT))));
            }
            y += 18;
        }

        int third = (w - 4) / 3;
        char group = contact != null ? contact.group : rung.group;
        int number = contact != null ? contact.number : rung.number;
        if (contact != null || coil) {
            char[] groups = contact != null ? new char[]{'I', 'Q', 'M', 'T', 'C', 'H'} : new char[]{'Q', 'M'};
            for (int i = 0; i < groups.length; i++) {
                char next = groups[i];
                flat(x + i % 3 * (third + 2), y + i / 3 * 15, third, 13, Component.literal("" + next), next == group,
                        () -> address(rung, contact, next, Math.min(number, PlcProgram.size(next))))
                        .setTooltip(Tooltip.create(Component.translatable("switchgear.ladder.group." + Character.toLowerCase(next))));
            }
            y += (groups.length + 2) / 3 * 15 + 3;
        }
        for (int i = 0; i < 9; i++) {
            int next = i + 1;
            flat(x + i % 3 * (third + 2), y + i / 3 * 15, third, 13, Component.literal("" + next), next == number,
                    () -> address(rung, contact, group, next)).active = next <= PlcProgram.size(group);
        }
        y += 48;
        if (contact == null && !coil) {
            boolean timer = rung.output.isTimer();
            label(x, y + 3, LadderSheet.NAME, timer ? "switchgear.ladder.seconds" : "switchgear.ladder.target");
            field(x + w - 40, y, 40, 7, Ladder.number(rung.limit), value -> {
                try {
                    rung.limit = Double.parseDouble(value);
                } catch (NumberFormatException e) {
                    return; // not finished yet
                }
                rung.changed();
                edited("limit " + rung.address());
            }).setFilter(value -> value.matches(timer ? "\\d{0,4}(\\.\\d{0,2})?" : "\\d{0,6}"));
            y += 18;
        }
        String address = "" + group + number;
        label(x, y, LadderSheet.NAME, "switchgear.ladder.name");
        field(x, y + 10, w, Ladder.NAME_LENGTH, sheet.ladder.name(address), value -> {
            sheet.ladder.setName(address, value);
            edited("name " + address);
        });
        label(x, y + 29, LadderSheet.ON, () -> sheet.live == null ? "" : I18n.get("switchgear.ladder.now",
                contact == null && !coil ? sheet.value(rung) : sheet.live.get(group, number) ? "1" : "0"));
    }

    private void address(Rung rung, Contact contact, char group, int number) {
        if (contact != null) {
            contact.group = group;
            contact.number = number;
        } else {
            rung.group = group;
            rung.number = number;
        }
        change(rung);
    }

    private void change(Rung rung) {
        rung.changed();
        edited(null);
        rebuildWidgets();
    }

    private void move(Rung rung, int by) {
        sheet.ladder.move(rung, by);
        edited(null);
        rebuildWidgets();
    }

    private void remember(String field) {
        if (field == null || !field.equals(typing)) {
            undo.push(text);
            if (undo.size() > MAX_UNDO)
                undo.removeLast();
        }
        typing = field;
    }

    /** @param field the one that was typed into, or null */
    private void edited(String field) {
        String next = sheet.ladder.text(new Ladder.Words(I18n.get("switchgear.plc.word.and"), I18n.get("switchgear.plc.word.or"), I18n.get("switchgear.plc.word.not")));
        if (next.equals(text))
            return;
        remember(field);
        text = next;
        warned = false;
        sheet.live = null;
        sheet.refresh();
        check();
    }

    private void undo() {
        if (undo.isEmpty())
            return;
        text = undo.pop();
        typing = null;
        warned = false;
        sheet.show(Ladder.read(text));
        rebuildWidgets();
    }

    // Both.

    private void check() {
        try {
            PlcProgram.compile(text);
            valid = true;
            status = Component.translatable("switchgear.plc.ok");
        } catch (PlcException e) {
            valid = false;
            status = e.describe();
        }
    }

    private void save() {
        if (text.length() <= PlcProgram.MAX_LENGTH)
            PacketDistributor.sendToServer(new PlcProgramPayload(plc.pos, text));
    }

    @Override
    public void onClose() {
        if (view == View.LIST) {
            show(favourite);
            return;
        }
        if (!warned && !isSaved()) {
            warned = true;
            return;
        }
        super.onClose();
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        // A button that has been replaced must not be pressed with the space bar.
        if (getFocused() != null && !children().contains(getFocused()))
            setFocused(null);
        if (view == View.LADDER && !(getFocused() instanceof EditBox)) {
            if (key == GLFW.GLFW_KEY_Z && hasControlDown()) {
                undo();
                return true;
            }
            if ((key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) && sheet.contact != null) {
                sheet.delete(sheet.rung, sheet.contact);
                return true;
            }
        }
        if (view == View.LADDER && key == GLFW.GLFW_KEY_ESCAPE && sheet.tool != null) {
            sheet.tool = null;
            rebuildWidgets();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (view != View.LADDER) {
            super.renderBackground(g, mouseX, mouseY, partialTick);
            return;
        }
        g.fill(0, 0, width, height, 0xff181b1e);
        g.fill(0, 0, width, HEADER, 0xff0c0e10);
        int x = width - PROPERTIES - 4;
        g.fill(x, TOP, x + PROPERTIES, height - STATUS - 6, 0xff1b2024);
        g.renderOutline(x, TOP, PROPERTIES, height - TOP - STATUS - 6, LadderSheet.EDGE);
        x = TOOLS + 8;
        g.fill(x, height - STATUS - 3, width - 4, height - 3, 0xff101315);
        g.renderOutline(x, height - STATUS - 3, width - 4 - x, STATUS, LadderSheet.EDGE);
    }

    private void renderStatus(GuiGraphics g, int x, int y) {
        String twice = sheet.ladder.doubleOutput();
        Component shown = status;
        int color = 0xff7dff8f;
        if (warned) {
            shown = Component.translatable("switchgear.ladder.unsaved");
            color = 0xffffb050;
        } else if (!valid)
            color = 0xffff7060;
        else if (view == View.LADDER && twice != null) {
            shown = Component.translatable("switchgear.ladder.double", twice);
            color = 0xffffb050;
        } else if (!isSaved()) {
            shown = Component.translatable("switchgear.ladder.changed");
            color = 0xffffd34d;
        } else if (known) {
            shown = Component.translatable(powered ? "switchgear.ladder.running" : "switchgear.ladder.no_power");
            color = powered ? color : 0xffffb050;
        }
        g.drawString(font, shown, x, y, color);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (view == View.LADDER) {
            if (width >= 380)
                graphics.drawString(font, title, 6, 5, 0xffffffff);
            for (Label label : labels)
                graphics.drawString(font, label.text.get(), label.x, label.y, label.color, false);
            renderStatus(graphics, TOOLS + 13, height - STATUS);
            Component tooltip = sheet.tooltip(mouseX, mouseY);
            if (tooltip != null)
                graphics.renderTooltip(font, tooltip, mouseX, mouseY);
            return;
        }
        graphics.drawCenteredString(font, view == View.LIST ? Component.translatable("switchgear.plc.templates") : title, width / 2, 12, 0xffffff);
        if (view == View.LIST) {
            int x = left() + LIST_WIDTH + 8;
            int y = LIST_TOP + 4;
            y = paragraph(graphics, Component.translatable(chosen.descriptionKey()), x, y, 0xffffff) + 6;
            graphics.drawString(font, Component.translatable("switchgear.plc.wiring"), x, y, 0xe8b060);
            y += LINE + 2;
            for (String line : I18n.get(chosen.wiringKey()).split("\n"))
                y = paragraph(graphics, Component.literal(line), x, y, 0xa8d4ff) + 1;
            return;
        }
        int y = editor.getY() + editor.getHeight() + 6;
        renderStatus(graphics, left(), y);
        for (int i = 1; i <= 5; i++)
            graphics.drawString(font, Component.translatable("switchgear.plc.help." + i), left(), y + 4 + i * 11, 0xa8b4b8);
    }

    /** @return where the next one starts */
    private int paragraph(GuiGraphics graphics, Component content, int x, int y, int color) {
        for (FormattedCharSequence line : font.split(content, contentWidth() - LIST_WIDTH - 8)) {
            graphics.drawString(font, line, x, y, color);
            y += LINE;
        }
        return y;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
