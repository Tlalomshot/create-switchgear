package com.switchgear.motor;

import com.switchgear.device.RotatingField;
import com.george_vi.electroenergetics.foundation.CEELang;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

/** Mechanical side of a motor. */
public class MotorBlockEntity extends GeneratingKineticBlockEntity {
    /** Create does not like networks that change their speed in every tick. */
    private static final int UPDATE_INTERVAL = 5;

    private float generated;
    private float strength;
    private float load;
    private int cooldown;
    private boolean checkedTerminals;

    /** Lid of the terminal box. */
    public boolean boxOpen;
    /** Client only: 0 = closed, 1 = open. */
    public float lid = -1;
    public float prevLid;
    /** Client only: the terminals that have a wire, as bits. */
    public int wired;

    /** Copies for the goggles. */
    public boolean burnt;
    /** Of a single phase motor */
    private boolean reversed;
    /** See {@link MotorAddon}. */
    public boolean fan;
    public boolean sensor;
    /** 0 to 1 */
    private float fanSpeed;
    /** Client only: angle of the fan. */
    public float blades;
    public float prevBlades;
    private boolean braked;
    private double volts;
    private double current;
    private double heat;
    private boolean lowSampling;
    private boolean overvoltage;
    private int limit;
    private boolean delta;
    private int windingSpeed;
    private boolean mixedSpeeds;
    /** Of the special rotors: resistance at the rings, or DC of the excitation. */
    private double rotorValue;
    private double vars;
    private boolean inStep;
    private boolean tooEarly;

    private boolean growling;
    private double frequency = 1;

    /** Client only sounds. Kept as Objects, so that this class can be loaded on a server. */
    private final Object[] sounds = new Object[MotorWave.values().length];
    /** Client only, see MotorSound. Compared with 256 RPM. */
    public double heardSpeed;
    /** Client only, see MotorShake. */
    public float shake;
    public float prevShake;
    public int shakeTicks;
    public boolean hidden;

    public MotorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public MotorKind kind() {
        return ((MotorBlock) getBlockState().getBlock()).kind;
    }

    /** Share of the capacity that is used. */
    public double load() {
        return Float.isFinite(load) ? Math.min(1.5, load) : 0;
    }

    /** How much it suffers: 1 while it starts at full voltage or cannot turn, 0 up to its rated current. */
    public double strain() {
        if (burnt || volts < 20)
            return 0;
        return Mth.clamp((current / kind().amps - 1.15) / 3 + (growling ? 0.6 : 0), 0, 1);
    }

    /** Current compared with the rated one, 0 without power. */
    public double humming() {
        return burnt || volts < 20 ? 0 : Math.max(0.05, current / kind().amps);
    }

    /** Of the supply, compared with 50 Hz */
    public double frequency() {
        return frequency;
    }

    /** Called by the device in every tick. */
    void update(MotorDevice device, double torque) {
        if (kind().hasBrake() && device.braked != braked) {
            braked = device.braked;
            if (hasNetwork())
                getOrCreateNetwork().updateStressFor(this, calculateStressApplied());
            cooldown = 0;
            sendData();
        }
        if (cooldown > 0 && !(braked && device.rpm == 0 && generated != 0)) {
            cooldown--;
            return;
        }
        float speed = Math.round(device.rpm);
        float wantedStrength = Math.round(torque * 20) / 20f;
        boolean kineticChange = speed != generated || wantedStrength != strength || reversed != device.reversed;
        double value = kind().isSlipRing() ? device.rotorOhms() : device.excitation();
        boolean reading = Math.abs(fanSpeed - device.fanSpeed()) > 0.05 || device.fanSpeed() == 0 != (fanSpeed == 0) || growling != device.growling || Math.abs(frequency - device.frequency) > 0.03 || inStep != device.inStep() || tooEarly != device.excitedTooEarly() || Math.abs(rotorValue - value) > Math.max(0.05, rotorValue * 0.05) || Math.abs(vars - device.vars()) > Math.max(100, Math.abs(vars) * 0.05) || burnt != device.burnt || windingSpeed != device.speed || mixedSpeeds != device.mixedSpeeds || overvoltage != device.overvoltage || limit != (int) device.limit || delta != device.delta || Math.abs(volts - device.volts) > 2 || Math.abs(heat - device.heat()) > 0.02
                || Math.abs(current - device.current) > Math.max(0.2, current * 0.03);
        if (!kineticChange && !reading)
            return;
        cooldown = UPDATE_INTERVAL;
        burnt = device.burnt;
        reversed = device.reversed;
        fanSpeed = (float) device.fanSpeed();
        growling = device.growling;
        frequency = device.frequency;
        overvoltage = device.overvoltage;
        limit = (int) device.limit;
        delta = device.delta;
        windingSpeed = device.speed;
        mixedSpeeds = device.mixedSpeeds;
        rotorValue = value;
        vars = device.vars();
        inStep = device.inStep();
        tooEarly = device.excitedTooEarly();
        volts = device.volts;
        current = device.current;
        heat = device.heat();
        lowSampling = !RotatingField.showsRealAc();
        if (kineticChange) {
            generated = speed;
            strength = wantedStrength;
            reActivateSource = true;
        }
        sendData();
        setChanged();
    }

    @Override
    public void tick() {
        super.tick();
        if (!checkedTerminals && level instanceof net.minecraft.server.level.ServerLevel server) {
            // Motors from older worlds do not have all of their terminals yet.
            checkedTerminals = true;
            if (getBlockState().getBlock() instanceof MotorBlock block)
                block.ensureNodesExist(server, worldPosition, getBlockState());
        }
        if (level == null || !level.isClientSide())
            return;
        com.switchgear.client.MotorShake.tick(this);
        if (blades > 36_000)
            blades = 0;
        prevBlades = blades;
        blades += fanSpeed * 47;
        float target = boxOpen ? 1 : 0;
        if (lid < 0)
            lid = target;
        prevLid = lid;
        lid = Mth.approach(lid, target, 0.15f);
        if (lid > 0 && level.getGameTime() % 5 == 0 || lid == 0 && target == 1)
            wired = com.switchgear.client.MotorRenderer.wiredTerminals(this);
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (level != null && level.isClientSide())
            com.switchgear.client.MotorShake.forget(this);
    }

    /** Also the blocks behind it, which it draws while it shakes. */
    @Override
    protected net.minecraft.world.phys.AABB createRenderBoundingBox() {
        return super.createRenderBoundingBox().inflate(kind().length() - (fan ? 0.5 : 1));
    }

    @Override
    public float getGeneratedSpeed() {
        return convertToDirection(generated, getBlockState().getValue(MotorBlock.FACING));
    }

    @Override
    public float calculateAddedStressCapacity() {
        // Constant torque: the capacity shrinks with the speed, as the power does.
        float capacity = (float) (kind().stress() * strength / kind().ratedRpm());
        lastCapacityProvided = capacity;
        return capacity;
    }

    /** The closed brake holds twice as much as the motor can move. */
    @Override
    public float calculateStressApplied() {
        float held = kind().hasBrake() && braked ? (float) (2 * kind().stress() / kind().ratedRpm()) : 0;
        lastStressApplied = held;
        return held;
    }

    @Override
    public void updateFromNetwork(float maxStress, float currentStress, int networkSize) {
        super.updateFromNetwork(maxStress, currentStress, networkSize);
        load = maxStress == 0 ? 0 : currentStress / maxStress;
    }

    @Override
    public int getFlickerScore() {
        // Otherwise Create breaks the block while it speeds up.
        return 0;
    }

    /** For a schematic */
    @Override
    public void writeSafe(CompoundTag tag, HolderLookup.Provider registries) {
        super.writeSafe(tag, registries);
        tag.putBoolean("Reversed", reversed);
        tag.putBoolean("Fan", fan);
        tag.putBoolean("Sensor", sensor);
    }

    @Override
    public com.simibubi.create.content.schematics.requirement.ItemRequirement getRequiredItems(BlockState state) {
        List<net.minecraft.world.item.ItemStack> items = new java.util.ArrayList<>(MotorAddon.items(this));
        if (Encoder.isOn(state))
            items.add(com.switchgear.Switchgear.ENCODER.toStack());
        var own = super.getRequiredItems(state);
        return items.isEmpty() ? own : own.union(new com.simibubi.create.content.schematics.requirement.ItemRequirement(com.simibubi.create.content.schematics.requirement.ItemRequirement.ItemUseType.CONSUME, items));
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putFloat("Generated", generated);
        tag.putFloat("Strength", strength);
        tag.putFloat("Load", load);
        tag.putBoolean("Burnt", burnt);
        tag.putBoolean("Reversed", reversed);
        tag.putBoolean("Fan", fan);
        tag.putBoolean("Sensor", sensor);
        tag.putFloat("FanSpeed", fanSpeed);
        tag.putBoolean("Braked", braked);
        tag.putBoolean("BoxOpen", boxOpen);
        tag.putDouble("Volts", volts);
        tag.putDouble("Current", current);
        tag.putDouble("Heat", heat);
        tag.putBoolean("LowSampling", lowSampling);
        tag.putBoolean("Overvoltage", overvoltage);
        tag.putInt("VoltageLimit", limit);
        tag.putBoolean("Delta", delta);
        tag.putInt("WindingSpeed", windingSpeed);
        tag.putBoolean("MixedSpeeds", mixedSpeeds);
        tag.putDouble("RotorValue", rotorValue);
        tag.putDouble("Vars", vars);
        tag.putBoolean("InStep", inStep);
        tag.putBoolean("Growling", growling);
        tag.putDouble("Frequency", frequency);
        tag.putBoolean("TooEarly", tooEarly);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        generated = tag.getFloat("Generated");
        strength = tag.getFloat("Strength");
        load = tag.getFloat("Load");
        burnt = tag.getBoolean("Burnt");
        reversed = tag.getBoolean("Reversed");
        MotorDevice device = clientPacket ? null : com.switchgear.compat.Placed.device(this, MotorDevice.class);
        if (device != null)
            device.reversed = reversed;
        fan = tag.getBoolean("Fan");
        sensor = tag.getBoolean("Sensor");
        fanSpeed = tag.getFloat("FanSpeed");
        braked = tag.getBoolean("Braked");
        boxOpen = tag.getBoolean("BoxOpen");
        volts = tag.getDouble("Volts");
        current = tag.getDouble("Current");
        heat = tag.getDouble("Heat");
        lowSampling = tag.getBoolean("LowSampling");
        overvoltage = tag.getBoolean("Overvoltage");
        limit = tag.getInt("VoltageLimit");
        delta = tag.getBoolean("Delta");
        windingSpeed = tag.getInt("WindingSpeed");
        mixedSpeeds = tag.getBoolean("MixedSpeeds");
        rotorValue = tag.getDouble("RotorValue");
        vars = tag.getDouble("Vars");
        inStep = tag.getBoolean("InStep");
        growling = tag.getBoolean("Growling");
        frequency = tag.contains("Frequency") ? tag.getDouble("Frequency") : 1;
        tooEarly = tag.getBoolean("TooEarly");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int start = tooltip.size();
        return describeAll(tooltip) && com.switchgear.GoggleText.shorten(tooltip, start, isPlayerSneaking);
    }

    private boolean describeAll(List<Component> tooltip) {
        CEELang.builder().add(getBlockState().getBlock().getName()).forGoggles(tooltip);
        boolean blocked = volts > 20 && Math.abs(generated) < 1;
        String state = burnt ? "burnt" : blocked ? "blocked" : generated != 0 ? "running" : "no_power";
        line(tooltip, "state", Component.translatable("switchgear.state." + state).append(generated == 0 ? "" : ", " + Math.round(Math.abs(generated)) + " RPM")
                .withStyle(burnt || blocked ? ChatFormatting.RED : generated != 0 ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        line(tooltip, "current", Component.literal(String.format("%.1fA, %dV", current, Math.round(volts)))
                .withStyle(current > kind().amps * 1.1 ? ChatFormatting.RED : ChatFormatting.AQUA));
        double capacity = kind().stress() * strength * Math.abs(generated) / kind().ratedRpm();
        line(tooltip, "stress", value(String.format("%,.0f / %,.0f SU", load * capacity, capacity)));
        if (kind().isSlipRing())
            line(tooltip, "rotor", rotorValue > 50 ? Component.translatable("switchgear.state.rings_open").withStyle(ChatFormatting.GOLD)
                    : rotorValue < 0.05 ? Component.translatable("switchgear.state.rings_joined").withStyle(ChatFormatting.GREEN) : value(String.format("%.2f \u03a9", rotorValue)));
        if (kind().isSynchronous()) {
            line(tooltip, "in_step", Component.translatable("switchgear.state." + (inStep ? "in_step" : "not_in_step")).withStyle(inStep ? ChatFormatting.GREEN : ChatFormatting.GOLD));
            line(tooltip, "excitation", value(String.format("%.0f V DC", rotorValue)));
            line(tooltip, "reactive_power", value(String.format("%.1f kVAr", vars / 1000)));
        }
        if (windingSpeed == TwoSpeedWinding.LOW || windingSpeed == TwoSpeedWinding.HIGH)
            line(tooltip, "speed", Component.translatable("switchgear.state.speed_" + (windingSpeed == TwoSpeedWinding.LOW ? "low" : "high")).withStyle(ChatFormatting.AQUA));
        if (kind().hasBrake())
            line(tooltip, "brake", Component.translatable("switchgear.state." + (braked ? "brake_closed" : "brake_open"))
                    .withStyle(braked ? ChatFormatting.GOLD : ChatFormatting.GREEN));
        line(tooltip, "heat", Component.literal("%" + Math.round(heat * 100))
                .withStyle(heat > 0.6 ? ChatFormatting.RED : ChatFormatting.AQUA));
        if (fan)
            line(tooltip, "fan", Component.translatable("switchgear.state." + (fanSpeed > 0 ? "running" : "no_power")).withStyle(fanSpeed > 0 ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        String hint = burnt ? "motor_burnt_hint" : kind().isSlipRing() && volts > 20 && rotorValue > 50 ? "rings_hint" : tooEarly ? "too_early_hint"
                : kind().isSynchronous() && !inStep && generated != 0 && rotorValue < 8 ? "excitation_hint" : mixedSpeeds ? "motor_mixed_hint" : overvoltage ? delta ? "motor_delta_hint" : kind().hasSixEnds() && !kind().isSmall() && limit == (int) MotorDevice.LIMIT_400 ? "motor_three_wires_hint" : "motor_limit_hint" : blocked && kind().threePhase()
                ? lowSampling ? "real_ac_hint" : "motor_blocked_hint" : state.equals("no_power") && !boxOpen ? "motor_box_hint" : null;
        if (hint != null)
            CEELang.builder().add(Component.translatable("switchgear.goggles." + hint, limit)).style(overvoltage && !burnt ? ChatFormatting.RED : ChatFormatting.DARK_GRAY).forGoggles(tooltip);
        return true;
    }

    private static Component value(String text) {
        return Component.literal(text).withStyle(ChatFormatting.AQUA);
    }

    private static void line(List<Component> tooltip, String key, Component value) {
        CEELang.builder().add(Component.translatable("switchgear.goggles." + key).withStyle(ChatFormatting.GRAY)
                .append(" ").append(value)).forGoggles(tooltip, 1);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void tickAudio() {
        super.tickAudio();
        com.switchgear.client.MotorSound.tick(this, sounds);
    }
}