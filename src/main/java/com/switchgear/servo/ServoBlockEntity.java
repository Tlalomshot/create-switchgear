package com.switchgear.servo;

import com.george_vi.electroenergetics.foundation.CEELang;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Mechanical side of a servo. */
public class ServoBlockEntity extends GeneratingKineticBlockEntity {
    /** Degrees in a tick at 1 RPM. */
    private static final double DEGREES = 0.3;
    private static final double TOLERANCE = 0.01;
    /** [ticks] between two orders of a drive. Create breaks shafts that change their speed more often. */
    private static final int ORDER_TICKS = 12;

    private ServoValue[] values;
    private float generated;
    /** Of the shaft, clockwise from where it was placed. */
    private double angle;
    /** Ticks until the angle is reached. The speed is chosen so that this comes out even. */
    private int remaining;
    private double target;
    /** Whether a drive decides, and what it wants: [degrees] or [RPM]. */
    private boolean driven;
    private double commanded;
    private double lastOrder;
    private int orderCooldown;
    private boolean checkedTerminals;
    private boolean powered;
    private boolean signal;
    private double volts;
    private double shownVolts;

    /** Client only: for the mark on the flange. */
    private double shownAngle;
    private double prevAngle;

    public ServoBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public ServoKind kind() {
        return ((ServoBlock) getBlockState().getBlock()).kind;
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
        values = new ServoValue[]{new ServoValue(this, new Box(4.5), kind(), 0), new ServoValue(this, new Box(11.5), kind(), 1)};
        behaviours.addAll(List.of(values));
    }

    /** 0 = without a signal, 1 = with it */
    public ServoValue value(int index) {
        return values[index];
    }

    /** Called by the device in every tick. */
    void follow(boolean powered, boolean signal, double volts) {
        if (this.powered != powered || this.signal != signal || Math.abs(this.shownVolts - volts) > 3) {
            this.powered = powered;
            this.signal = signal;
            shownVolts = volts;
            updateHold();
            sendData();
        }
        this.volts = volts;
    }

    /** Called by the device in every tick. */
    void followDrive(boolean driven, double angle, boolean rotates, double rpm) {
        if (this.driven != driven) {
            this.driven = driven;
            commanded = kind() == ServoKind.POSITION ? this.angle : 0;
            sendData();
        }
        if (orderCooldown > 0)
            orderCooldown--;
        if (!driven)
            return;
        double order;
        if (kind() == ServoKind.CONTINUOUS)
            order = rotates ? Mth.clamp(Math.round(rpm), -256, 256) : 0;
        else if (!rotates)
            order = Mth.clamp(Math.round(angle * 2) / 2d, -180, 180);
        else // a rotating field has no angle
            return;
        // The tick of a change shows something in between.
        boolean settled = Math.abs(order - lastOrder) <= 1;
        lastOrder = order;
        if (order != commanded && settled && orderCooldown == 0) {
            commanded = order;
            orderCooldown = ORDER_TICKS;
        }
    }

    /** [degrees] or [RPM] */
    private double wanted() {
        return driven ? commanded : values[signal ? 1 : 0].getValue();
    }

    public boolean isMoving() {
        return generated != 0;
    }

    /** At the angle, or at the wanted speed. */
    public boolean isDone() {
        double wanted = wanted();
        return kind() == ServoKind.POSITION ? remaining == 0 && Math.abs(angle - wanted) < TOLERANCE : !isOverStressed() && generated == wanted;
    }

    public double angle() {
        return angle;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null)
            return;
        if (level.isClientSide()) {
            prevAngle = shownAngle;
            if (generated != 0 && !isOverStressed())
                shownAngle += generated * DEGREES;
            else
                shownAngle = Mth.lerp(0.5, shownAngle, angle);
            return;
        }
        if (!checkedTerminals && level instanceof net.minecraft.server.level.ServerLevel server && getBlockState().getBlock() instanceof ServoBlock block) {
            // The first servos had no terminals for a drive.
            checkedTerminals = true;
            block.ensureNodesExist(server, worldPosition, getBlockState());
        }
        double wanted = wanted();
        if (kind() == ServoKind.CONTINUOUS) {
            turn(powered ? (float) wanted : 0);
            return;
        }
        if (!powered) {
            remaining = 0;
            turn(0);
            return;
        }
        if (remaining > 0 && !isOverStressed()) {
            angle += generated * DEGREES;
            if (--remaining == 0) {
                angle = target;
                turn(0);
            }
        }
        if (remaining > 0 && target == wanted || Math.abs(angle - wanted) < TOLERANCE)
            return;
        target = wanted;
        double way = wanted - angle;
        remaining = Math.max(1, (int) Math.ceil(Math.abs(way) / (ServoKind.MAX_RPM * DEGREES)));
        turn((float) (way / remaining / DEGREES));
    }

    private void turn(float speed) {
        if (speed == generated)
            return;
        generated = speed;
        updateGeneratedRotation();
        updateHold();
        sendData();
        setChanged();
    }

    private void updateHold() {
        if (level != null && !level.isClientSide() && hasNetwork())
            getOrCreateNetwork().updateStressFor(this, calculateStressApplied());
    }

    @Override
    public float getGeneratedSpeed() {
        return convertToDirection(generated, getBlockState().getValue(ServoBlock.FACING));
    }

    /** The same power at every speed. */
    @Override
    public float calculateAddedStressCapacity() {
        lastCapacityProvided = generated == 0 ? 0 : ServoKind.POWER / Math.abs(generated);
        return lastCapacityProvided;
    }

    /** With voltage it holds its place against others, with twice its strength. */
    @Override
    public float calculateStressApplied() {
        lastStressApplied = powered && generated == 0 ? (float) (2 * ServoKind.POWER / ServoKind.MAX_RPM) : 0;
        return lastStressApplied;
    }

    /** Starting and stopping often is what it is made for. */
    @Override
    public int getFlickerScore() {
        return 0;
    }

    public float shownAngle(float partialTicks) {
        return (float) Mth.lerp(partialTicks, prevAngle, shownAngle);
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putFloat("Generated", generated);
        tag.putDouble("Angle", angle);
        tag.putInt("Remaining", remaining);
        tag.putDouble("TargetAngle", target);
        tag.putBoolean("Driven", driven);
        tag.putBoolean("Powered", powered);
        tag.putBoolean("SignalOn", signal);
        tag.putDouble("Volts", shownVolts);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        generated = tag.getFloat("Generated");
        angle = tag.getDouble("Angle");
        remaining = tag.getInt("Remaining");
        target = tag.getDouble("TargetAngle");
        driven = tag.getBoolean("Driven");
        powered = tag.getBoolean("Powered");
        signal = tag.getBoolean("SignalOn");
        shownVolts = tag.getDouble("Volts");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int start = tooltip.size();
        return describeAll(tooltip) && com.switchgear.GoggleText.shorten(tooltip, start, isPlayerSneaking);
    }

    private boolean describeAll(List<Component> tooltip) {
        CEELang.builder().add(getBlockState().getBlock().getName()).forGoggles(tooltip);
        boolean stalled = isOverStressed() && generated != 0;
        line(tooltip, "state", Component.translatable("switchgear.state." + (!powered ? "no_power" : stalled ? "blocked" : generated != 0 ? "running" : "holding"))
                .withStyle(stalled ? ChatFormatting.RED : powered ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        if (driven)
            line(tooltip, "servo_control", Component.translatable("item.switchgear.servo_drive").withStyle(ChatFormatting.AQUA));
        else
            line(tooltip, "servo_signal", Component.translatable("switchgear.goggles.servo_" + (signal ? "on" : "off")).withStyle(signal ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        if (kind() == ServoKind.POSITION)
            line(tooltip, "servo_angle", value(kind().format((int) Math.round(generated == 0 ? angle : target))));
        else
            line(tooltip, "speed", value(kind().format(Math.round(generated))));
        line(tooltip, "voltage", value(Math.round(shownVolts) + "V"));
        return true;
    }

    private static Component value(String text) {
        return Component.literal(text).withStyle(ChatFormatting.AQUA);
    }

    private static void line(List<Component> tooltip, String key, Component value) {
        CEELang.builder().add(Component.translatable("switchgear.goggles." + key).withStyle(ChatFormatting.GRAY)
                .append(" ").append(value)).forGoggles(tooltip, 1);
    }

    /** On the sides without a shaft, one next to the other. */
    private static class Box extends ValueBoxTransform.Sided {
        private final double along;

        Box(double along) {
            this.along = along;
        }

        @Override
        protected Vec3 getSouthLocation() {
            return VecHelper.voxelSpace(along, 8, 15.6);
        }

        @Override
        protected boolean isSideActive(BlockState state, Direction direction) {
            return direction.getAxis().isHorizontal() && direction.getAxis() != state.getValue(ServoBlock.FACING).getAxis();
        }
    }
}