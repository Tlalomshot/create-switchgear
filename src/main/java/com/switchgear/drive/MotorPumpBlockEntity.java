package com.switchgear.drive;

import com.george_vi.electroenergetics.foundation.CEELang;
import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** The pump of Create, but around a corner: its front is the outlet at the top, its back the inlet. */
public class MotorPumpBlockEntity extends PumpBlockEntity {
    /** While it puts pressure on the pipes, its speed counts for more. */
    private boolean pressing;

    public MotorPumpBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private PumpKind kind() {
        return getBlockState().getBlock() instanceof MotorPumpBlock pump ? pump.kind : PumpKind.MOTOR;
    }

    @Override
    public float getSpeed() {
        return pressing ? super.getSpeed() * kind().flow : super.getSpeed();
    }

    private Direction inlet() {
        return getBlockState().getValue(MotorPumpBlock.HORIZONTAL_FACING);
    }

    @Override
    protected boolean isFront(Direction side) {
        return side == Direction.UP;
    }

    @Override
    protected Direction getFront() {
        return Direction.UP;
    }

    @Override
    public boolean isSideAccessible(Direction side) {
        return getBlockState().getBlock() instanceof MotorPumpBlock && (side == Direction.UP || side == inlet());
    }

    /** Create takes the opposite of the front for the inlet. */
    @Override
    protected void distributePressureTo(Direction side) {
        pressing = true;
        super.distributePressureTo(side == Direction.DOWN ? inlet() : side);
        pressing = false;
    }

    @Override
    public void updatePressureChange() {
        if (level == null || level.isClientSide())
            return;
        for (Direction side : new Direction[]{Direction.UP, inlet()}) {
            BlockPos next = worldPosition.relative(side);
            FluidPropagator.propagateChangedPipe(level, next, level.getBlockState(next));
        }
        FluidTransportBehaviour own = getBehaviour(FluidTransportBehaviour.TYPE);
        if (own != null)
            own.wipePressure();
        updatePipeNetwork(true);
        updatePipeNetwork(false);
    }

    @Override
    public void tick() {
        super.tick();
        // Its own two ends have only got the pressure of a pump of Create.
        FluidTransportBehaviour own = getBehaviour(FluidTransportBehaviour.TYPE);
        if (kind().flow != 1 && own != null && own.interfaces != null)
            own.interfaces.forEach((side, end) -> end.getPressure().set(isPullingOnSide(isFront(side)), Math.abs(getSpeed()) * kind().flow));
        if (level == null || level.isClientSide() || getSpeed() == 0 || level.getGameTime() % 10 != 0)
            return;
        // Pipes that were changed lose their pressure, and only tell the pumps of Create about it.
        for (Direction side : new Direction[]{Direction.UP, inlet()}) {
            FluidTransportBehaviour pipe = FluidPropagator.getPipe(level, worldPosition.relative(side));
            if (pipe != null && !pipe.hasAnyPressure())
                updatePipeNetwork(side == Direction.UP);
        }
    }

    @Override
    public float calculateStressApplied() {
        lastStressApplied = kind().load;
        return lastStressApplied;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int start = tooltip.size();
        return describeAll(tooltip) && com.switchgear.GoggleText.shorten(tooltip, start, isPlayerSneaking);
    }

    private boolean describeAll(List<Component> tooltip) {
        boolean motor = getBlockState().getValue(MotorPumpBlock.MOTOR) > 0;
        CEELang.builder().add(getBlockState().getBlock().getName()).forGoggles(tooltip);
        boolean wrong = !motor && MotorPumpBlock.motorAt(level, worldPosition, inlet()) != null;
        Tooltips.state(tooltip, wrong ? "wrong_motor" : !motor ? "no_motor" : getSpeed() == 0 ? "no_power" : "running", getSpeed() != 0);
        Tooltips.value(tooltip, "speed", Math.round(Math.abs(getSpeed())) + " RPM");
        Tooltips.value(tooltip, "flow", String.format("%,d mB/s", kind().millibuckets(getSpeed())));
        Tooltips.value(tooltip, "stress", String.format("%,.0f SU", Math.abs(getSpeed()) * kind().load));
        if (!motor)
            Tooltips.hint(tooltip, wrong || kind() != PumpKind.MOTOR ? kind().id + "_hint" : "pump_hint");
        return true;
    }
}