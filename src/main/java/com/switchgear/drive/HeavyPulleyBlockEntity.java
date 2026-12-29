package com.switchgear.drive;

import com.george_vi.electroenergetics.foundation.CEELang;
import com.simibubi.create.content.contraptions.elevator.ElevatorContraption;
import com.simibubi.create.content.contraptions.elevator.ElevatorPulleyBlockEntity;
import com.switchgear.PanoConfig;
import com.switchgear.elevator.ElevatorControllerDevice;
import com.switchgear.elevator.Elevators;
import com.switchgear.mixin.ElevatorPulleyAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public class HeavyPulleyBlockEntity extends ElevatorPulleyBlockEntity {
    /** [SU per RPM] without a car, as much as the pulley of Create */
    public static final float EMPTY = 4;

    /** Blocks that hang on this one. Pulleys that hold the same car share it. */
    private float load;
    /** Whether a controller drives the elevator. */
    private boolean driven;
    /** How much faster than the pulley of Create */
    public static final float FASTER = 1.5f;
    /** [blocks per tick, and tick] of a slow shaft and of a fast one */
    private static final float[] ACCELERATION = {0.035f, 0.07f}, BRAKING = {0.025f, 0.055f};
    /** [ticks] until the acceleration is there, so that the car starts gently */
    private static final int START = 5;
    /** Part of the way that is left, every tick, just before the floor */
    private static final float LANDING = 0.35f;
    private static final float THERE = 1 / 64f;

    /** [blocks per tick] downwards */
    private float carSpeed;
    private float acceleration;
    private long movedAt = Long.MIN_VALUE;

    public HeavyPulleyBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public float load() {
        return load;
    }

    public boolean isDriven() {
        return driven;
    }

    /** @return the one that moves the car, or null if that is a pulley of Create */
    private HeavyPulleyBlockEntity leader() {
        if (getMirrorParent() == null)
            return this;
        return level.getBlockEntity(getMirrorParent()) instanceof HeavyPulleyBlockEntity parent ? parent : null;
    }

    private float share(HeavyPulleyBlockEntity leader) {
        if (leader == null || !leader.running)
            return 0;
        // The car comes later than its pulley when a world is loaded.
        if (leader.movedContraption == null || leader.movedContraption.getContraption() == null)
            return load;
        int pulleys = 1;
        if (leader.mirrorChildren != null)
            for (BlockPos child : leader.mirrorChildren)
                if (level.getBlockEntity(child) instanceof HeavyPulleyBlockEntity)
                    pulleys++;
        return (float) leader.movedContraption.getContraption().getBlocks().size() / pulleys;
    }

    private boolean hasController() {
        ElevatorControllerDevice controller = movedContraption != null && movedContraption.getContraption() instanceof ElevatorContraption elevator
                ? Elevators.controller(level, elevator.getGlobalColumn()) : null;
        if (controller != null)
            controller.needsToBrake(Mth.ceil(carSpeed * carSpeed / (2 * braking())) + 1);
        return controller != null;
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide())
            return;
        HeavyPulleyBlockEntity leader = leader();
        boolean drivenNow = leader == this ? hasController() : leader != null && leader.driven;
        float loadNow = share(leader);
        if (drivenNow == driven && loadNow == load && getBlockState().getValue(HeavyPulleyBlock.LIT) == driven)
            return;
        driven = drivenNow;
        if (loadNow != load) {
            load = loadNow;
            if (hasNetwork())
                getOrCreateNetwork().updateStressFor(this, calculateStressApplied());
        }
        if (getBlockState().getValue(HeavyPulleyBlock.LIT) != driven)
            level.setBlock(worldPosition, getBlockState().setValue(HeavyPulleyBlock.LIT, driven), Block.UPDATE_CLIENTS);
        notifyUpdate();
    }

    @Override
    public float calculateStressApplied() {
        float impact = PanoConfig.SPEC.isLoaded() ? Math.max(EMPTY, load * PanoConfig.ELEVATOR_STRESS_PER_BLOCK.get().floatValue()) : EMPTY;
        lastStressApplied = impact;
        return impact;
    }

    /** This is asked for several times every tick, and for every picture. */
    @Override
    public float getMovementSpeed() {
        if (movedAt != level.getGameTime()) {
            movedAt = level.getGameTime();
            moveOn();
        }
        // The target may have changed since then. A car that has arrived is pulled to its floor at once, however far that is.
        ElevatorPulleyAccessor pulley = (ElevatorPulleyAccessor) this;
        pulley.switchgear$setArrived(isThere(pulley.switchgear$targetOffset() - offset));
        // Where a car waits between two floors, both sides have to agree.
        return level.isClientSide() && !driven && Math.abs(carSpeed) < THERE ? clientOffsetDiff / 2 : carSpeed;
    }

    /** Without a controller the car slows down and waits. */
    private void moveOn() {
        ElevatorPulleyAccessor pulley = (ElevatorPulleyAccessor) this;
        int target = pulley.switchgear$targetOffset();
        if (!level.isClientSide() && target != pulley.switchgear$sentTarget()) {
            pulley.switchgear$setSentTarget(target);
            sendData();
        }
        float way = target - offset;
        carSpeed = isThere(way) ? way : next(way, driven ? highest() : 0);
        if (carSpeed != 0 && !level.isClientSide())
            setChanged();
    }

    private static boolean isThere(float way) {
        return Math.abs(way) < THERE;
    }

    /** What the shaft allows, also while the car waits for a controller. */
    private float highest() {
        return Math.min(Math.abs(convertToLinear(getSpeed() * 2)) * FASTER, 1.99f);
    }

    private float braking() {
        return Mth.lerp(Math.min(1, highest()), BRAKING[0], BRAKING[1]);
    }

    /** @param way to the floor, @param highest speed */
    private float next(float way, float highest) {
        float towards = Math.signum(way), speed = carSpeed * towards, braking = braking(), full = Mth.lerp(Math.min(1, highest), ACCELERATION[0], ACCELERATION[1]);
        if (speed < 0) {
            // It was called back.
            acceleration = 0;
            return Math.min(0, speed + braking) * towards;
        }
        if (speed < highest) {
            acceleration = Math.min(acceleration + full / START, full);
            speed = Math.min(highest, speed + acceleration);
        } else {
            acceleration = 0;
            speed = Math.max(highest, speed - braking);
        }
        // Even braking, which turns into a slow landing without a jolt.
        float left = Math.abs(way), low = braking / (LANDING * LANDING);
        float allowed = left < low ? LANDING * left : (float) Math.sqrt(2 * braking * (left - low / 2));
        return Math.min(speed, allowed) * towards;
    }

    @Override
    public void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putFloat("Load", load);
        tag.putBoolean("Driven", driven);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        load = tag.getFloat("Load");
        driven = tag.getBoolean("Driven");
    }

    static String number(double value) {
        return Math.abs(value - Math.rint(value)) < 0.05 ? String.format("%,.0f", value) : String.format("%,.1f", value);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        CEELang.builder().add(getBlockState().getBlock().getName()).forGoggles(tooltip);
        Tooltips.state(tooltip, driven ? "pulley.driven" : load > 0 ? "pulley.waiting" : "pulley.empty", driven);
        if (load > 0)
            Tooltips.value(tooltip, "pulley_load", number(load));
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        return true;
    }
}