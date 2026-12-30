package com.switchgear.client;

import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorBlockEntity;
import com.switchgear.door.DoorState;
import com.switchgear.door.DoorStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

public class DoorRenderer extends SafeBlockEntityRenderer<DoorBlockEntity> {
    private static final float OPEN_ANGLE = -92;
    /** Light instead of paint, in the order of the dyes: white, orange, magenta, light blue, and so on. */
    private static final int[] LED_COLORS = {0xffffff, 0xff8a1a, 0xff3ae0, 0x5ac8ff, 0xffe02a, 0x9cff2a, 0xff8ab8, 0xb8c0c8,
            0xe0e8f0, 0x1affe8, 0xa03aff, 0x2a5aff, 0xffb46a, 0x1fff4a, 0xff2214, 0x8a5aff};
    /** The paint of the dyed panels, in the same order. */
    private static final int[] PLATE_COLORS = {0xcccccc, 0xb36934, 0x8f3d96, 0x3c7d94, 0xb38134, 0x518e33, 0xdb688e, 0x2f373c,
            0x5b5b5b, 0x397a87, 0x6e3f94, 0x3c4783, 0x543328, 0x215228, 0x84283e, 0x1a1a1a};
    /** The hinges are at the outer edges of the front. */
    private static final float PIVOT_Z = 13 / 16f;

    public DoorRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    protected void renderSafe(DoorBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        BlockState state = be.getBlockState();
        DoorState door = be.state;
        float swing = be.swing(partialTicks);
        DoorBlock.Leaf place = DoorBlock.leaf(be.getLevel(), be.getBlockPos(), state);
        Leaf leaf = place.right() ? new Leaf(state, -place.distance(), -OPEN_ANGLE * swing) : new Leaf(state, place.distance() + 1, OPEN_ANGLE * swing);
        VertexConsumer solid = buffer.getBuffer(RenderType.solid());

        boolean original = door.style == DoorStyle.ORIGINAL;
        boolean first = place.distance() == 0;
        // Seen from the front
        int ends = ((place.right() ? place.inner() : first) ? 1 : 0) | ((place.right() ? first : place.inner()) ? 2 : 0)
                | (state.getValue(DoorBlock.TOP) ? 4 : 0) | (state.getValue(DoorBlock.BOTTOM) ? 8 : 0);
        SuperByteBuffer plate = leaf.part(!original ? PanoPartialModels.DOOR_STYLES[door.style.ordinal()][ends + (place.right() && !place.single() ? 0 : 16)] : door.color == null ? PanoPartialModels.DOOR_PLATE : PanoPartialModels.DOOR_PLATE_DYED);
        if (door.color != null && door.style.paintable)
            plate.color(0xff000000 | PLATE_COLORS[door.color.getId()]);
        plate.light(light).renderInto(ms, solid);
        // Both are modelled at the right edge, which is the wrong one for the right leaf.
        if (door.style == DoorStyle.BLACK && place.inner())
            leaf.part(PanoPartialModels.DOOR_BLACK_LINE).translate(place.right() ? 15 / 16d : 0, 0, 0).light(light).renderInto(ms, solid);
        if (door.style == DoorStyle.GLASS)
            glass(be, leaf, ends, ms, buffer, light);
        if (original && place.inner() && !place.single())
            leaf.part(PanoPartialModels.DOOR_EDGE).translate(place.right() ? 15.5 / 16 : 0, 0, 0).light(light).renderInto(ms, solid);
        if (place.inner() && state.getValue(DoorBlock.TOP))
            leaf.part(original ? PanoPartialModels.DOOR_HANDLE : PanoPartialModels.DOOR_STYLE_HANDLES[door.style.ordinal()]).translate(place.right() ? 13 / 16d : 0, 0, 0).light(light).renderInto(ms, solid);

        // The top row carries the lock.
        if (place.inner() && state.getValue(DoorBlock.TOP) && door.lock != 0)
            leaf.part(PanoPartialModels.DOOR_LOCK).translate(place.right() ? 13 / 16d : 0, 0, 0).light(light).renderInto(ms, solid);
        if (door.hasLamp)
            still(door.lampOn && state.getValue(DoorBlock.OPEN) ? PanoPartialModels.CABINET_LAMP_ON : PanoPartialModels.CABINET_LAMP, state)
                    .light(light).renderInto(ms, solid);
        if (door.hasMeter) {
            still(PanoPartialModels.DOOR_METER_TERMINALS, state).light(light).renderInto(ms, solid);
            leaf.part(PanoPartialModels.DOOR_METER).light(light).renderInto(ms, solid);
        }
        if (door.hasHmi) {
            still(PanoPartialModels.DOOR_HMI_TERMINALS, state).light(light).renderInto(ms, solid);
            leaf.part(PanoPartialModels.DOOR_HMI).light(light).renderInto(ms, solid);
            PoseStack turned = new PoseStack();
            turned.last().pose().set(ms.last().pose());
            turned.last().normal().set(ms.last().normal());
            leaf.pose(turned);
            new OperatorScreen(turned, buffer, leaf::part).draw(door, ms);
            solid = buffer.getBuffer(RenderType.solid());
        }
        button(leaf, door.lower, door.lowerPressed, door.lowerPosition, 0, ms, solid, light);
        button(leaf, door.upper, door.upperPressed, door.upperPosition, 6, ms, solid, light);
        if (door.lower != null && door.lower.turns())
            still(PanoPartialModels.DOOR_THIRD_TERMINAL, state).light(light).renderInto(ms, solid);
        if (door.upper != null && door.upper.turns())
            still(PanoPartialModels.DOOR_THIRD_TERMINAL, state).translate(-7 / 16f, 0, 0).light(light).renderInto(ms, solid);
        if (door.label != null)
            leaf.part(PanoPartialModels.DOOR_LABEL).light(light).renderInto(ms, solid);
        if (door.hasMeter || door.label != null) {
            ms.pushPose();
            leaf.pose(ms);
            if (door.label != null) {
                // Long texts get smaller.
                float width = net.minecraft.client.Minecraft.getInstance().font.width(door.label);
                float height = Math.min(1.4f, 11.4f * 9 / Math.max(1, width));
                PanelText.draw(ms, buffer, door.label, 8, 14.55f + height / 2, height, 0xff26282b, light, 8.6f - 12.75f);
            }
            if (door.hasMeter)
                display(door, ms, buffer);
            ms.popPose();
        }

        if (door.fan != null && door.fan.strong) {
            leaf.part(PanoPartialModels.DOOR_STRONG_FAN).light(light).renderInto(ms, solid);
            leaf.part(PanoPartialModels.DOOR_STRONG_FAN_CORNERS).color(door.fan.color).light(light).renderInto(ms, solid);
            leaf.part(PanoPartialModels.PARTS.get(door.fan.part))
                    .translate(0.5, 0.5, 0)
                    .rotateZDegrees(Mth.lerp(partialTicks, be.prevBlades, be.blades))
                    .translate(-0.5, -0.5, 0)
                    .light(light).renderInto(ms, solid);
        } else if (door.fan != null) {
            leaf.part(PanoPartialModels.DOOR_FAN).light(light).renderInto(ms, solid);
            // The blades are modelled in the middle of the block, for something half as big.
            leaf.part(PanoPartialModels.PARTS.get(door.fan.part))
                    .translate(0.5, 0.5, 12.25 / 16)
                    .rotateZDegrees(Mth.lerp(partialTicks, be.prevBlades, be.blades))
                    .scale(2, 2, 1)
                    .translate(-0.5, -0.5, -8.2 / 16)
                    .light(light).renderInto(ms, solid);
            leaf.part(PanoPartialModels.DOOR_FAN_GUARD).light(light).renderInto(ms, solid);
        }
        if (door.hasSwitch) {
            leaf.part(PanoPartialModels.DOOR_SWITCH).light(light).renderInto(ms, solid);
            leaf.part(PanoPartialModels.DOOR_SWITCH_KNOB)
                    .translate(DoorBlock.FIXTURE_X / 16, DoorBlock.SWITCH_Y / 16, 0)
                    .rotateZDegrees(door.switchOn ? 45 : -45)
                    .translate(-DoorBlock.FIXTURE_X / 16, -DoorBlock.SWITCH_Y / 16, 0)
                    .light(light).renderInto(ms, solid);
        }
        if (door.hasLed) {
            leaf.part(PanoPartialModels.DOOR_LED).light(light).renderInto(ms, solid);
            float shade = door.ledBurnt ? 0.12f : 0.35f + 0.65f * door.ledBrightness;
            int color = scale(LED_COLORS[door.ledColor.getId()], shade);
            SuperByteBuffer lens = leaf.part(PanoPartialModels.DOOR_LED_LENS).color(color);
            if (door.ledBrightness > 0)
                lens.disableDiffuse().light(LightTexture.FULL_BRIGHT);
            else
                lens.light(light);
            lens.renderInto(ms, solid);
        }
    }

    private static SuperByteBuffer still(PartialModel model, BlockState state) {
        return CachedBuffers.partial(model, state).rotateYCenteredDegrees(-state.getValue(DoorBlock.FACING).toYRot() + 180);
    }

    private static void button(Leaf leaf, com.switchgear.door.DoorButton button, boolean pressed, int position, double y, PoseStack ms, VertexConsumer solid, int light) {
        if (button == null)
            return;
        leaf.part(button == com.switchgear.door.DoorButton.SELECTOR ? PanoPartialModels.DOOR_KNOB_BASE : button.turns() ? PanoPartialModels.DOOR_DIAL_BASE
                : button.latching ? PanoPartialModels.DOOR_EMERGENCY_BASE : PanoPartialModels.DOOR_BUTTON_BASE).translate(0, y / 16, 0).light(light).renderInto(ms, solid);
        leaf.part(PanoPartialModels.DOOR_BUTTONS.get(button)).translate(0, y / 16, pressed ? 0.45 / 16 : 0)
                .translate(DoorBlock.FIXTURE_X / 16, DoorBlock.SWITCH_Y / 16, 0).rotateZDegrees(button.degrees(position))
                .translate(-DoorBlock.FIXTURE_X / 16, -DoorBlock.SWITCH_Y / 16, 0).light(light).renderInto(ms, solid);
    }

    private static void display(DoorState door, PoseStack ms, MultiBufferSource buffer) {
        double[] m = door.meter;
        String[] lines = new String[3];
        for (int i = 0; i < 3; i++)
            lines[i] = switch (door.meterPage) {
                case 0 -> String.format("L%d %.0f V", i + 1, m[i]);
                case 1 -> String.format("L%d %.1f A", i + 1, m[3 + i]);
                case 2 -> i == 0 ? String.format("%.2f kW", m[6] / 1000) : i == 1 ? String.format("%.2f kVAr", m[7] / 1000)
                        : String.format("cos %.2f", com.switchgear.device.ThreePhaseMeter.powerFactor(m[6], m[7]));
                case 4 -> i == 0 ? "THD" : i == 1 ? String.format("%.1f %%", m[10]) : m[10] > 8 ? "!!" : m[10] > 3 ? "!" : "OK";
                default -> i == 0 ? String.format("%.1f Hz", m[8]) : i == 1 ? String.format("%.3f", m[9]) : "kWh";
            };
        for (int i = 0; i < 3; i++)
            PanelText.draw(ms, buffer, lines[i], 8, 11.2f - 1.75f * i, 1.5f, 0xff8fe8ff, LightTexture.FULL_BRIGHT, 8.6f - 12.1f);
    }

    private static int scale(int color, float factor) {
        int r = (int) ((color >> 16 & 255) * factor);
        int g = (int) ((color >> 8 & 255) * factor);
        int b = (int) ((color & 255) * factor);
        return 255 << 24 | r << 16 | g << 8 | b;
    }

    /** @param hinge where it turns, in blocks to the left of the right edge of this block */
    /** What is behind the glass has to be there first. Its model is shared, and turns only once if it is asked for when it is drawn. */
    private static void glass(DoorBlockEntity be, Leaf leaf, int ends, PoseStack ms, MultiBufferSource buffer, int light) {
        if (be.getLevel() != net.minecraft.client.Minecraft.getInstance().level) {
            leaf.part(PanoPartialModels.DOOR_GLASS[ends]).light(light).renderInto(ms, buffer.getBuffer(RenderType.translucent()));
            return;
        }
        PoseStack pose = new PoseStack();
        pose.last().pose().set(ms.last().pose());
        pose.last().normal().set(ms.last().normal());
        HomePanelDoor.later(to -> leaf.part(PanoPartialModels.DOOR_GLASS[ends]).light(light).renderInto(pose, to.getBuffer(RenderType.translucent())));
    }

    private record Leaf(BlockState state, int hinge, float angle) {
        /** The same for text. */
        void pose(PoseStack ms) {
            ms.translate(0.5, 0.5, 0.5);
            ms.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-state.getValue(DoorBlock.FACING).toYRot() + 180));
            ms.translate(hinge - 0.5, -0.5, PIVOT_Z - 0.5);
            ms.mulPose(com.mojang.math.Axis.YP.rotationDegrees(angle));
            ms.translate(-hinge, 0, -PIVOT_Z);
        }

        SuperByteBuffer part(PartialModel model) {
            return CachedBuffers.partial(model, state)
                    .rotateYCenteredDegrees(-state.getValue(DoorBlock.FACING).toYRot() + 180)
                    .translate(hinge, 0, PIVOT_Z)
                    .rotateYDegrees(angle)
                    .translate(-hinge, 0, -PIVOT_Z);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(DoorBlockEntity be) {
        return true;
    }
}