package com.switchgear.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorRearBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Motors shake while they strain. Their housing belongs to the terrain, which cannot move, so it is taken out of there
 * for that time, and drawn by {@link MotorRenderer}.
 */
public class MotorShake extends BakedModelWrapper<BakedModel> {
    /** [blocks] Further away nobody sees it. */
    private static final int RANGE = 32;
    /** [blocks] */
    private static final float WAY = 0.45f / 16;
    /** [degrees] around the shaft */
    private static final float ROLL = 0.7f;
    /** [ticks] for which a motor is drawn twice, until the terrain has it again */
    private static final int OVERLAP = 12;
    private static final float START = 0.03f;

    private static final ModelProperty<Boolean> HIDDEN = new ModelProperty<>();
    /** Blocks that are missing in the terrain. It is built by other threads. */
    private static final Set<BlockPos> MISSING = ConcurrentHashMap.newKeySet();

    private MotorShake(BakedModel model) {
        super(model);
    }

    static void wrap(ModelEvent.ModifyBakingResult event) {
        BuiltInRegistries.BLOCK.stream().filter(block -> block instanceof MotorBlock || block instanceof MotorRearBlock)
                .flatMap(block -> block.getStateDefinition().getPossibleStates().stream())
                .forEach(state -> event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state), (id, model) -> new MotorShake(model)));
    }

    // ---- model

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData own = super.getModelData(level, pos, state, data);
        // The terrain is built from a copy. A real level belongs to a Ponder scene, or to something that falls or breaks.
        return level instanceof Level || !MISSING.contains(pos) ? own : own.derive().with(HIDDEN, true).build();
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
        return data.has(HIDDEN) ? List.of() : super.getQuads(state, side, random, data, type);
    }

    // ---- motors

    /** Called in every tick of the client. */
    public static void tick(MotorBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        be.prevShake = be.shake;
        if (be.getLevel() != mc.level)
            return;
        boolean near = mc.gameRenderer.getMainCamera().getPosition().closerThan(Vec3.atCenterOf(be.getBlockPos()), RANGE);
        float target = near ? (float) be.strain() : 0;
        be.shake += (target - be.shake) * 0.25f;
        if (be.shake > START)
            be.shakeTicks = 2 * OVERLAP;
        else if (be.shakeTicks > 0) {
            be.shakeTicks--;
            if (be.shakeTicks <= OVERLAP)
                be.shake = 0;
        }
        hide(be, be.shakeTicks > OVERLAP);
    }

    private static void hide(MotorBlockEntity be, boolean hidden) {
        if (be.hidden == hidden)
            return;
        be.hidden = hidden;
        for (int i = 0; i < be.kind().length(); i++) {
            BlockPos pos = part(be, i);
            if (hidden)
                MISSING.add(pos);
            else
                MISSING.remove(pos);
            Minecraft.getInstance().levelRenderer.setBlocksDirty(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ());
        }
    }

    private static BlockPos part(MotorBlockEntity be, int i) {
        return be.getBlockPos().relative(be.getBlockState().getValue(MotorBlock.FACING).getOpposite(), i);
    }

    /** The motor is not there any more. */
    public static void forget(MotorBlockEntity be) {
        hide(be, false);
    }

    /** Moves everything that is drawn after it. */
    static void move(MotorBlockEntity be, float partialTicks, PoseStack ms) {
        float strength = Mth.lerp(partialTicks, be.prevShake, be.shake);
        if (strength <= 0)
            return;
        double time = (be.getLevel().getGameTime() % 100_000 + partialTicks) / 20 * 2 * Math.PI;
        // Several frequencies, so that it does not look like a swing.
        float side = (float) (0.65 * Math.sin(time * 13) + 0.35 * Math.sin(time * 8.3 + 1));
        float up = (float) Math.abs(0.6 * Math.sin(time * 11 + 2) + 0.4 * Math.sin(time * 6.7));
        Direction facing = be.getBlockState().getValue(MotorBlock.FACING);
        float way = WAY * strength;
        if (facing.getAxis() == Direction.Axis.X)
            ms.translate(0, up * way, side * way);
        else
            ms.translate(side * way, facing.getAxis().isVertical() ? 0 : up * way, 0);
        ms.translate(0.5, 0.5, 0.5);
        ms.mulPose(Axis.of(facing.step()).rotationDegrees(side * strength * ROLL));
        ms.translate(-0.5, -0.5, -0.5);
    }

    /** The housing, exactly as it is in the terrain. */
    static void body(MotorBlockEntity be, PoseStack ms, MultiBufferSource buffer) {
        if (be.shakeTicks <= 0)
            return;
        Level level = be.getLevel();
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        RandomSource random = RandomSource.create();
        for (int i = 0; i < be.kind().length(); i++) {
            // The second block is a part of the model of the first.
            if (i == 1)
                continue;
            BlockPos pos = part(be, i), way = pos.subtract(be.getBlockPos());
            BlockState state = level.getBlockState(pos);
            if (i > 0 && !(state.getBlock() instanceof MotorRearBlock))
                continue;
            BakedModel model = blocks.getBlockModel(state);
            ms.pushPose();
            ms.translate(way.getX(), way.getY(), way.getZ());
            random.setSeed(state.getSeed(pos));
            for (RenderType type : model.getRenderTypes(state, random, ModelData.EMPTY))
                blocks.getModelRenderer().tesselateBlock(level, model, state, pos, ms, buffer.getBuffer(type), false, random, state.getSeed(pos), OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
            ms.popPose();
        }
    }
}
