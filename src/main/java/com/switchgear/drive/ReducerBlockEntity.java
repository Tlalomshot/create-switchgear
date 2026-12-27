package com.switchgear.drive;

import com.george_vi.electroenergetics.foundation.CEELang;
import com.simibubi.create.content.kinetics.transmission.SplitShaftBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import com.simibubi.create.infrastructure.config.AllConfigs;
import com.switchgear.GoggleText;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Slower at the front, with the same power. Turned from the front, it is faster at the back. */
public class ReducerBlockEntity extends SplitShaftBlockEntity {
    public static final int LOWEST = 2;
    public static final int HIGHEST = 32;
    private static final int USUAL = 4;
    private static final float[] DOWN = new float[HIGHEST + 1];
    private static final float[] UP = new float[HIGHEST + 1];

    static {
        for (int ratio = LOWEST; ratio <= HIGHEST; ratio++) {
            DOWN[ratio] = safe(1f / ratio);
            UP[ratio] = safe(ratio);
        }
    }

    public ScrollValueBehaviour ratio;

    public ReducerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /**
     * Create calculates forth with a factor and back with 1 / factor. If rounding made the way back even a little faster,
     * each side would think that the other one drives it. So this takes the number close by whose inverse is rounded down the most.
     */
    static float safe(float factor) {
        float best = factor;
        double lowest = 1;
        float candidate = factor;
        for (int i = 0; i < 64; i++) {
            double error = (double) (1f / candidate) * candidate - 1;
            if (error < lowest) {
                lowest = error;
                best = candidate;
            }
            candidate = Math.nextDown(candidate);
        }
        return best;
    }

    /** @param faster whether it is turned from its slow side */
    public static float factor(int ratio, boolean faster) {
        return (faster ? UP : DOWN)[Math.clamp(ratio, LOWEST, HIGHEST)];
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
        ratio = new ScrollValueBehaviour(Component.translatable("switchgear.reducer.ratio"), this, new Box());
        ratio.between(LOWEST, HIGHEST).withFormatter(value -> "1:" + value);
        ratio.value = USUAL;
        ratio.withCallback(value -> {
            if (level == null || level.isClientSide())
                return;
            // Everything behind it has to find its new speed.
            detachKinetics();
            removeSource();
            updateSpeed = true;
        });
        behaviours.add(ratio);
    }

    private Direction front() {
        return getBlockState().getValue(ReducerBlock.FACING);
    }

    private Direction input() {
        return hasSource() ? getSourceFacing() : front().getOpposite();
    }

    /** Whether the other side would turn faster than anything may. */
    private boolean tooFast() {
        return input() == front() && Math.abs(getTheoreticalSpeed()) * ratio.getValue() > AllConfigs.server().kinetics.maxRotationSpeed.get();
    }

    @Override
    public float getRotationSpeedModifier(Direction face) {
        Direction input = input();
        if (face == input)
            return 1;
        // Create would break a block that turns too fast, so it lets go instead.
        return tooFast() ? 0 : factor(ratio.getValue(), input == front());
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int start = tooltip.size();
        CEELang.builder().add(getBlockState().getBlock().getName()).forGoggles(tooltip);
        Tooltips.value(tooltip, "ratio", "1:" + ratio.getValue());
        float in = Math.abs(getSpeed()), out = in * getRotationSpeedModifier(input().getOpposite());
        Tooltips.value(tooltip, "speed", number(in) + " \u2192 " + number(out) + " RPM");
        if (tooFast())
            Tooltips.state(tooltip, "too_fast", false);
        Tooltips.hint(tooltip, "reducer_hint");
        return GoggleText.shorten(tooltip, start, isPlayerSneaking);
    }

    private static String number(float rpm) {
        return Math.abs(rpm - Math.round(rpm)) < 0.05f ? Integer.toString(Math.round(rpm)) : String.format("%.1f", rpm);
    }

    /** On the four sides without a shaft. */
    private static class Box extends ValueBoxTransform.Sided {
        @Override
        protected Vec3 getSouthLocation() {
            return VecHelper.voxelSpace(8, 8, 15.2);
        }

        @Override
        protected boolean isSideActive(BlockState state, Direction side) {
            return side.getAxis() != state.getValue(ReducerBlock.FACING).getAxis();
        }
    }
}
