package com.switchgear.client;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.home.HomePanelBlock;
import com.switchgear.home.HomePanelKind;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Draws the piece of the door that is in front of a panel. All pieces of a door turn around the same hinge. */
public class HomePanelDoor {
    private static final float ANGLE = 105;
    /** [ticks] */
    private static final float DURATION = 7;
    private static final float HINGE = 5.6f / 16;
    private static final int LONGEST = 64;

    /**
     * How far the doors are open, and when that was. Every case has one entry, at its lower left panel: the blocks of a case do not
     * change in the same frame, and panels outside the screen are not drawn, but the door has to stay in one piece.
     */
    private static final Map<ElectricalPanelBlockEntity, float[]> MOVING = new WeakHashMap<>();

    private static final List<java.util.function.Consumer<MultiBufferSource>> LATER = new ArrayList<>();

    private static float opened(ElectricalPanelBlockEntity panel, BlockPos corner) {
        if (panel.getLevel().getBlockEntity(corner) instanceof ElectricalPanelBlockEntity first && first.getBlockState().getBlock() instanceof HomePanelBlock)
            panel = first;
        boolean open = panel.getBlockState().getValue(HomePanelBlock.OPEN);
        float now = AnimationTickHolder.getRenderTime(panel.getLevel()), target = open ? 1 : 0;
        float[] state = MOVING.computeIfAbsent(panel, p -> new float[]{target, now});
        float step = Math.max(0, now - state[1]) / DURATION;
        state[1] = now;
        state[0] = Mth.approach(state[0], target, step);
        return state[0] * state[0] * (3 - 2 * state[0]);
    }

    /** To be drawn after all devices, because one looks through it. */
    static void later(java.util.function.Consumer<MultiBufferSource> glass) {
        LATER.add(glass);
    }

    /** After all devices. */
    static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || LATER.isEmpty())
            return;
        MultiBufferSource.BufferSource buffer = Minecraft.getInstance().renderBuffers().bufferSource();
        buffer.endBatch(RenderType.solid());
        buffer.endLastBatch();
        LATER.forEach(door -> door.accept(buffer));
        LATER.clear();
        buffer.endBatch(RenderType.translucent());
    }

    /** @return the number of further panels of the case on this side */
    private static int count(ElectricalPanelBlockEntity panel, BlockState state, Direction side, net.minecraft.world.level.block.state.properties.BooleanProperty end) {
        var pos = panel.getBlockPos().mutable();
        for (int i = 0; i < LONGEST; i++) {
            BlockState here = panel.getLevel().getBlockState(pos);
            if (here.getBlock() != state.getBlock() || here.getValue(end))
                return i;
            pos.move(side);
        }
        return 0;
    }

    public static void render(ElectricalPanelBlockEntity panel, HomePanelBlock block, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light) {
        if (panel.getLevel() == null)
            return;
        BlockState state = panel.getBlockState();
        Direction left = HomePanelBlock.left(state);
        int toLeft = count(panel, state, left, HomePanelBlock.LEFT), toRight = count(panel, state, left.getOpposite(), HomePanelBlock.RIGHT);
        int above = count(panel, state, Direction.UP, HomePanelBlock.TOP), below = count(panel, state, Direction.DOWN, HomePanelBlock.BOTTOM);
        int width = toLeft + toRight + 1;

        // One leaf with its hinge at the right, or two for wide cases.
        int rightLeaf = width <= 2 ? width : width / 2;
        boolean right = toRight < rightLeaf;
        int leaf = right ? rightLeaf : width - rightLeaf, toHinge = right ? toRight : toLeft;
        boolean free = toHinge == leaf - 1, hinge = toHinge == 0;

        // Seen from the front, x grows to the left.
        float x = right ? -toHinge : 1 + toHinge;
        float angle = opened(panel, panel.getBlockPos().relative(left, toLeft).below(below)) * ANGLE * (right ? 1 : -1);
        float yaw = 180 - state.getValue(HomePanelBlock.FACING).toYRot();
        Map<String, PartialModel> parts = PanoPartialModels.HOME_DOORS.get(block.kind);
        // What is behind the glass has to be there first.
        boolean later = block.kind.clear && panel.getLevel() == Minecraft.getInstance().level;
        PoseStack pose = later ? new PoseStack() : ms;
        if (later) {
            pose.last().pose().set(ms.last().pose());
            pose.last().normal().set(ms.last().normal());
        }

        java.util.function.Consumer<String> draw = name -> {
            java.util.function.Consumer<MultiBufferSource> now = to -> CachedBuffers.partial(parts.get(name), state)
                    .rotateYCenteredDegrees(yaw).translate(x, 0, HINGE).rotateYDegrees(angle).translate(-x, 0, -HINGE).light(light)
                    .renderInto(pose, to.getBuffer(block.kind.clear ? RenderType.translucent() : RenderType.solid()));
            if (later)
                LATER.add(now);
            else
                now.accept(buffer);
        };
        draw.accept("");
        if (right ? free : hinge)
            draw.accept("_left");
        if (right ? hinge : free)
            draw.accept("_right");
        if (above == 0)
            draw.accept("_top");
        if (below == 0)
            draw.accept("_bottom");
        boolean middle = below == (above + below) / 2;
        // Two leaves have one latch.
        if (free && middle && right)
            draw.accept("_latch");
        if (hinge && middle && block.kind.paper)
            draw.accept("_paper");
        if (block.kind == HomePanelKind.APARTMENT && free && right && below == 0)
            draw.accept("_sign");
    }
}
