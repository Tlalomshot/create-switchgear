package com.switchgear.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.door.DoorState;
import com.switchgear.door.OperatorPanel;
import com.switchgear.plc.PlcDevice;
import com.switchgear.plc.PlcProgram;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;

import java.util.function.Function;

/** What an operator panel on a door shows. */
class OperatorScreen {
    private static final int[] KEY_COLORS = {0xff2f9e4c, 0xffc23b3b, 0xff3a72c4, 0xffc48a2a};
    private static final int[] PRESSED_COLORS = {0xff7af09a, 0xffff8a80, 0xff8ab8ff, 0xffffd27a};
    private static final int UNUSED = 0xff2c3a42;
    private static final int TEXT = 0xffe6f4fa;
    private static final int SOFT = 0xff7fa8b8;
    /** z of the screen and of the keys on it, relative to the front of a housing */
    private static final float SCREEN = 8.6f - 12.1f;
    private static final float KEY = 8.6f - 11.9f;

    private final PoseStack ms;
    private final MultiBufferSource buffer;
    private final Function<PartialModel, SuperByteBuffer> part;

    /** @param ms turned with the door, for the text, @param part gives a model that is turned with the door */
    OperatorScreen(PoseStack ms, MultiBufferSource buffer, Function<PartialModel, SuperByteBuffer> part) {
        this.ms = ms;
        this.buffer = buffer;
        this.part = part;
    }

    private void text(String text, double x, double top, double height, double width, int color, float raised) {
        double fitting = Math.min(height, width * 9 / Math.max(1, Minecraft.getInstance().font.width(text)));
        PanelText.draw(ms, buffer, text, (float) x, (float) (top - (height - fitting) / 2), (float) fitting, color, LightTexture.FULL_BRIGHT, raised);
    }

    /** A plate of one color. The model is in the middle of the block. */
    private void plate(PartialModel model, double x, double y, int color, PoseStack level) {
        part.apply(model).translate((x - 8) / 16, (y - 8) / 16, 0).color(color).disableDiffuse().light(LightTexture.FULL_BRIGHT)
                .renderInto(level, buffer.getBuffer(RenderType.solid()));
    }

    private void lamp(double x, double y, boolean on, int color, PoseStack level) {
        plate(PanoPartialModels.HMI_LAMP, x, y, on ? color : UNUSED, level);
    }

    /** @param level not turned, because the models are turned by themselves */
    void draw(DoorState door, PoseStack level) {
        CompoundTag tag = door.hmi;
        if (!tag.getBoolean("On"))
            return;
        int status = tag.getInt("Status");
        String key = status == OperatorPanel.NO_PLC ? "no_plc" : status == PlcDevice.PANEL_NO_POWER ? "no_power" : status == PlcDevice.PANEL_ERROR ? "error" : null;
        if (key != null) {
            text(I18n.get("switchgear.hmi." + key), 8, 9.6, 1.6, 8, 0xffff7060, SCREEN);
            text(I18n.get("switchgear.hmi." + key + ".hint"), 8, 7.4, 1, 8, SOFT, SCREEN);
            return;
        }
        text(I18n.get("switchgear.hmi.page_" + door.hmiPage), 9.2, 12.5, 1.2, 5.6, TEXT, SCREEN);
        text((door.hmiPage + 1) + "/" + OperatorPanel.PAGES + " \u25b6", 4.9, 12.5, 1.1, 2.4, SOFT, SCREEN);
        switch (door.hmiPage) {
            case 0 -> keys(tag, level);
            case 1 -> terminals(tag, level);
            default -> values(tag);
        }
    }

    private void keys(CompoundTag tag, PoseStack level) {
        for (int i = 0; i < PlcProgram.OWN; i++) {
            double x = 11 - 3 * i;
            lamp(x + 0.6, 10.4, (tag.getInt("Outputs") >> i & 1) == 1, 0xffff6a50, level);
            text("Q" + (i + 1), x - 0.7, 10.95, 1.1, 1.6, SOFT, SCREEN);
        }
        for (int i = 0; i < OperatorPanel.KEYS; i++) {
            boolean used = (tag.getInt("Keys") >> i & 1) == 1, pressed = (tag.getInt("Pressed") >> i & 1) == 1;
            double x = OperatorPanel.keyX(i), y = OperatorPanel.keyY(i);
            plate(PanoPartialModels.HMI_KEY, x, y, !used ? UNUSED : (pressed ? PRESSED_COLORS : KEY_COLORS)[i], level);
            text(used ? tag.getString("Key" + i) : "H" + (i + 1), x, y + 0.6, 1.2, 3.6, !used ? 0xff4f626c : pressed ? 0xff10181c : 0xffffffff, KEY);
        }
    }

    private void terminals(CompoundTag tag, PoseStack level) {
        text("I", 10.9, 10.9, 1.1, 2, SOFT, SCREEN);
        text("Q", 5.1, 10.9, 1.1, 2, SOFT, SCREEN);
        for (int row = 0; row <= Math.min(2, tag.getInt("Modules")); row++) {
            double y = 8.9 - 1.9 * row;
            text((3 * row + 1) + "-" + (3 * row + 3), 8, y + 0.5, 1, 2, SOFT, SCREEN);
            for (int i = 0; i < 3; i++) {
                lamp(12 - 1.1 * i, y, (tag.getInt("Inputs") >> 3 * row + i & 1) == 1, 0xff5ad16a, level);
                lamp(6.2 - 1.1 * i, y, (tag.getInt("Outputs") >> 3 * row + i & 1) == 1, 0xffff6a50, level);
            }
        }
    }

    private void values(CompoundTag tag) {
        int lines = tag.getInt("Lines");
        if (lines == 0)
            text(I18n.get("switchgear.hmi.no_values"), 8, 8.8, 1.2, 8, SOFT, SCREEN);
        for (int i = 0; i < lines; i++)
            text(tag.getString("Line" + i), 8, 10.7 - 1.7 * i, 1.4, 8.2, tag.getBoolean("Done" + i) ? 0xff7dff8f : TEXT, SCREEN);
    }
}
