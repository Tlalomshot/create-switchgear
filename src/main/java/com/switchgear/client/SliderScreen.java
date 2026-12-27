package com.switchgear.client;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.platform.Window;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBehaviour.ValueSettings;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBoard;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsFormatter;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsScreen;
import com.switchgear.slider.Slider;
import com.switchgear.slider.SliderPayload;
import com.switchgear.slider.SliderTarget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.function.IntConsumer;

/** The slider of Create. With few choices the bar is stretched, so that each of them is easy to hit. */
public class SliderScreen extends ValueSettingsScreen {
    private final Slider slider;
    private final IntConsumer chosen;
    private final int stretch;
    /** [ticks] until the mouse is where the slider starts. Whoever lets go sooner did not choose anything. */
    private static final int SETTLED = 3;
    private int open;

    public SliderScreen(SliderTarget target) {
        this(target.slider(), choice -> PacketDistributor.sendToServer(new SliderPayload(target.pos(), target.part(), target.slider().id(), choice)));
    }

    /** @param chosen gets the choice, if it is another one than before */
    public SliderScreen(Slider slider, IntConsumer chosen) {
        this(slider, chosen, Mth.clamp(60 / Math.max(1, slider.count() - 1), 1, 16));
    }

    private SliderScreen(Slider slider, IntConsumer chosen, int stretch) {
        super(BlockPos.ZERO, board(slider, stretch), new ValueSettings(0, slider.value() * stretch), hovered -> { }, 0);
        this.slider = slider;
        this.chosen = chosen;
        this.stretch = stretch;
    }

    private static ValueSettingsBoard board(Slider slider, int stretch) {
        return new ValueSettingsBoard(slider.title(), (slider.count() - 1) * stretch, slider.big() * stretch, ImmutableList.of(Slider.title("select")),
                new ValueSettingsFormatter(settings -> slider.text().apply(Mth.clamp(Math.round(settings.value() / (float) stretch), 0, slider.count() - 1))));
    }

    private int choiceAt(int x, int y) {
        return Mth.clamp(Math.round(super.getClosestCoordinate(x, y).value() / (float) stretch), 0, slider.count() - 1);
    }

    /** Only on the choices, not between them. */
    @Override
    public ValueSettings getClosestCoordinate(int x, int y) {
        return new ValueSettings(0, choiceAt(x, y) * stretch);
    }

    /** Where the mouse has to be for a choice. */
    public Vec2 positionOf(int choice) {
        return getCoordinateOfValue(0, choice * stretch);
    }

    @Override
    protected void renderWindow(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.renderWindow(graphics, mouseX, mouseY, partialTicks);
        Component detail = slider.detail().apply(choiceAt(mouseX, mouseY));
        if (detail != null)
            graphics.drawCenteredString(font, detail, width / 2, guiTop - 27, 0xfbdc7d);
    }

    @Override
    public void tick() {
        super.tick();
        open++;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int before = choiceAt((int) x, (int) y);
        int choice = Mth.clamp(before + (int) Math.signum(scrollY) * (hasShiftDown() ? slider.big() : 1), 0, slider.count() - 1);
        if (choice == before)
            return false;
        Window window = minecraft.getWindow();
        Vec2 to = positionOf(choice);
        GLFW.glfwSetCursorPos(window.getWindow(), to.x * window.getGuiScale(), to.y * window.getGuiScale());
        return true;
    }

    @Override
    protected void saveAndClose(double x, double y) {
        int choice = choiceAt((int) x, (int) y);
        if (open >= SETTLED && choice != slider.value())
            chosen.accept(choice);
        onClose();
    }
}
