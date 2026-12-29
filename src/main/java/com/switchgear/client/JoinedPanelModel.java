package com.switchgear.client;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.switchgear.home.HomePanelBlock;
import com.switchgear.rail.DinRail;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The panel of Electro Energetics without the wall to the next one, if both have a rail. The back of the panel is drawn
 * on to the edge of the block instead, so that a row of panels looks like one cabinet with one long rail.
 */
public class JoinedPanelModel extends BakedModelWrapper<BakedModel> {
    /** Bits of the open sides. Left and right as one looks at the front. */
    public static final int LEFT = 1;
    public static final int RIGHT = 2;
    private static final ModelProperty<Integer> OPEN = new ModelProperty<>();

    /** Walls of the model, in blocks */
    private static final float WALL = 2 / 16f;
    private static final float EPSILON = 1e-3f;
    private static final int VERTEX = 8;

    /** What the terrain was built with. */
    private static final Map<ElectricalPanelBlockEntity, Integer> DRAWN = new WeakHashMap<>();

    public JoinedPanelModel(BakedModel panel) {
        super(panel);
    }

    static void wrap(ModelEvent.ModifyBakingResult event) {
        BuiltInRegistries.BLOCK.stream().filter(block -> block instanceof ElectricalPanelBlock && !(block instanceof HomePanelBlock))
                .flatMap(block -> block.getStateDefinition().getPossibleStates().stream())
                .forEach(state -> event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state), (id, model) -> new JoinedPanelModel(model)));
    }

    // ---- neighbours

    /** @return the bits of the sides without a wall */
    public static int openSides(BlockGetter level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof HomePanelBlock)
            return (state.getValue(HomePanelBlock.LEFT) ? 0 : LEFT) | (state.getValue(HomePanelBlock.RIGHT) ? 0 : RIGHT);
        if (!(state.getBlock() instanceof ElectricalPanelBlock) || !hasRail(level, pos))
            return 0;
        Direction facing = state.getValue(ElectricalPanelBlock.FACING);
        return (joins(level, pos.relative(facing.getClockWise()), facing) ? LEFT : 0) | (joins(level, pos.relative(facing.getCounterClockWise()), facing) ? RIGHT : 0);
    }

    private static boolean joins(BlockGetter level, BlockPos pos, Direction facing) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof ElectricalPanelBlock && !(state.getBlock() instanceof HomePanelBlock) && state.getValue(ElectricalPanelBlock.FACING) == facing && hasRail(level, pos);
    }

    private static boolean hasRail(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ElectricalPanelBlockEntity panel && DinRail.isIn(panel);
    }

    /** Rails come and go without a change of the block, so the terrain has to be told. @return the open sides */
    public static int refresh(ElectricalPanelBlockEntity panel) {
        if (panel.getLevel() == null)
            return 0;
        int open = openSides(panel.getLevel(), panel.getBlockPos(), panel.getBlockState());
        Minecraft mc = Minecraft.getInstance();
        if (panel.getLevel() != mc.level)
            return open;
        Integer before = DRAWN.put(panel, open);
        if (before == null ? open != 0 : before != open) {
            BlockPos pos = panel.getBlockPos();
            mc.levelRenderer.setBlocksDirty(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ());
        }
        return open;
    }

    // ---- model

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData own = super.getModelData(level, pos, state, data);
        int open = openSides(level, pos, state);
        return open == 0 ? own : own.derive().with(OPEN, open).build();
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
        List<BakedQuad> quads = super.getQuads(state, side, random, data, type);
        Integer open = data.get(OPEN);
        if (open == null || state == null || !state.hasProperty(ElectricalPanelBlock.FACING))
            return quads;
        Direction facing = state.getValue(ElectricalPanelBlock.FACING);
        List<BakedQuad> joined = new ArrayList<>(quads.size() + 4);
        for (BakedQuad quad : quads) {
            float[] x = new float[4], y = new float[4], z = new float[4];
            for (int i = 0; i < 4; i++)
                read(quad, i, facing, x, y, z);
            // Seen from the front, x grows to the left.
            boolean leftWall = all(x, 1 - WALL, 1), rightWall = all(x, 0, WALL);
            if (leftWall && (open & LEFT) != 0 || rightWall && (open & RIGHT) != 0) {
                // The outside of the back stays, and so do the ends of the whole column.
                if (all(z, 1, 1) || all(y, 1, 1) && state.getValue(ElectricalPanelBlock.TOP) || all(y, 0, 0) && state.getValue(ElectricalPanelBlock.BOTTOM))
                    joined.add(quad);
                continue;
            }
            if (leftWall || rightWall || all(z, 1, 1) || all(y, 1, 1) || all(y, 0, 0)) {
                joined.add(quad);
                continue;
            }
            // Painted panels are darker next to their walls. Without a wall, that half has the color of the middle.
            float middle = 0.5f, pixel = 1 / 16f;
            boolean left = (open & LEFT) != 0, right = (open & RIGHT) != 0;
            joined.add(piece(quad, facing, x, right ? 0 : WALL, middle, right ? middle - pixel : WALL, middle));
            joined.add(piece(quad, facing, x, middle, left ? 1 : 1 - WALL, middle, left ? middle + pixel : 1 - WALL));
        }
        return joined;
    }

    /** Position of a vertex in the space of the model that faces north. */
    private static void read(BakedQuad quad, int i, Direction facing, float[] x, float[] y, float[] z) {
        int[] v = quad.getVertices();
        float vx = Float.intBitsToFloat(v[i * VERTEX]), vz = Float.intBitsToFloat(v[i * VERTEX + 2]);
        y[i] = Float.intBitsToFloat(v[i * VERTEX + 1]);
        x[i] = switch (facing) {
            case EAST -> vz;
            case SOUTH -> 1 - vx;
            case WEST -> 1 - vz;
            default -> vx;
        };
        z[i] = switch (facing) {
            case EAST -> 1 - vx;
            case SOUTH -> 1 - vz;
            case WEST -> vx;
            default -> vz;
        };
    }

    private static boolean all(float[] values, float from, float to) {
        for (float value : values)
            if (value < from - EPSILON || value > to + EPSILON)
                return false;
        return true;
    }

    /** A part of a quad of the back. @param from and to where it is. @param first and last which part of the texture it gets */
    private static BakedQuad piece(BakedQuad quad, Direction facing, float[] x, float from, float to, float first, float last) {
        int[] old = quad.getVertices(), v = old.clone();
        for (int i = 0; i < 4; i++) {
            boolean low = x[i] < 0.5f;
            // The vertex with the same height at the other end of the quad
            int partner = partner(old, i, x);
            float share = ((low ? first : last) - x[i]) / (x[partner] - x[i]);
            for (int c = i * VERTEX + 4; c < i * VERTEX + 6; c++) {
                float a = Float.intBitsToFloat(old[c]), b = Float.intBitsToFloat(old[c + (partner - i) * VERTEX]);
                v[c] = Float.floatToRawIntBits(a + (b - a) * share);
            }
            put(v, i, facing, low ? from : to);
        }
        return new BakedQuad(v, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }
    private static int partner(int[] v, int i, float[] x) {
        for (int k = 0; k < 4; k++) {
            if (Math.abs(x[k] - x[i]) < EPSILON)
                continue;
            // Next to each other, not across: only x differs.
            int shared = 0;
            for (int axis = 0; axis < 3; axis++)
                if (Math.abs(Float.intBitsToFloat(v[k * VERTEX + axis]) - Float.intBitsToFloat(v[i * VERTEX + axis])) < EPSILON)
                    shared++;
            if (shared == 2)
                return k;
        }
        return i;
    }

    private static void put(int[] v, int i, Direction facing, float x) {
        switch (facing) {
            case EAST -> v[i * VERTEX + 2] = Float.floatToRawIntBits(x);
            case SOUTH -> v[i * VERTEX] = Float.floatToRawIntBits(1 - x);
            case WEST -> v[i * VERTEX + 2] = Float.floatToRawIntBits(1 - x);
            default -> v[i * VERTEX] = Float.floatToRawIntBits(x);
        }
    }
}
