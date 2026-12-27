package com.switchgear.client;

import com.switchgear.plc.PlcDevice;
import com.switchgear.plc.PlcException;
import com.switchgear.plc.PlcProgram;
import com.switchgear.plc.PlcProgramPayload;
import com.switchgear.plc.PlcTemplate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/** Editor for the program, which is checked while typing, and a list of programs to start from. */
public class PlcScreen extends Screen {
    private static final int MAX_WIDTH = 330;
    private static final int LIST_TOP = 24;
    private static final int LIST_WIDTH = 124;
    private static final int LINE = 10;

    private final PlcDevice plc;
    private String text;
    private MultiLineEditBox editor;
    private Component status = Component.empty();
    private boolean valid;
    /** Whether the list is shown instead of the editor. */
    private boolean choosing;
    private PlcTemplate chosen = PlcTemplate.START_STOP;

    private PlcScreen(PlcDevice plc) {
        super(Component.translatable("switchgear.plc.title"));
        this.plc = plc;
        this.text = plc.source;
    }

    public static void open(PlcDevice plc) {
        Minecraft.getInstance().setScreen(new PlcScreen(plc));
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
        if (choosing)
            initList();
        else
            initEditor();
        check();
    }

    private void initEditor() {
        int content = contentWidth();
        int editorHeight = Math.max(60, height - 150);
        editor = new MultiLineEditBox(font, left(), 28, content, editorHeight, Component.translatable("switchgear.plc.placeholder"), title);
        editor.setCharacterLimit(PlcProgram.MAX_LENGTH);
        editor.setValue(text);
        editor.setValueListener(value -> {
            text = value;
            check();
        });
        addRenderableWidget(editor);
        int third = (content - 8) / 3;
        button("switchgear.plc.templates", 0, third, () -> choose(true));
        button("switchgear.plc.save", third + 4, third, this::save);
        button("gui.cancel", 2 * (third + 4), third, this::onClose);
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
            text = chosen.text(I18n::get);
            choose(false);
        });
        button("gui.back", half + 4, half, () -> choose(false));
    }

    private void button(String key, int x, int buttonWidth, Runnable action) {
        addRenderableWidget(Button.builder(Component.translatable(key), b -> action.run()).bounds(left() + x, height - 26, buttonWidth, 20).build());
    }

    private void choose(boolean list) {
        choosing = list;
        rebuildWidgets();
    }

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
        PacketDistributor.sendToServer(new PlcProgramPayload(plc.pos, text));
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, choosing ? Component.translatable("switchgear.plc.templates") : title, width / 2, 12, 0xffffff);
        if (choosing) {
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
        graphics.drawString(font, status, left(), y, valid ? 0x7dff8f : 0xff7060);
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
