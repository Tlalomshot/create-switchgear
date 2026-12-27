package com.switchgear.thermal;

import com.switchgear.slider.Slider;
import com.switchgear.slider.Adjustable;
import com.switchgear.Switchgear;
import com.switchgear.ThreePoleAttachment;
import com.switchgear.client.ThermalRelayClient;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.cut_off_switch.SwitchingBehaviour;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllSoundEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

/** Overload relay. The motor current flows through it, the 95-96 contact belongs in series with a contactor coil. */
public class ThermalRelayAttachment extends ThreePoleAttachment implements Adjustable {
    public static final int C95 = AUX_TOP;
    public static final int C96 = AUX_BOTTOM;

    /** [A] */
    public static final int[] SETTINGS = {10, 12, 16, 20, 25, 32, 40, 50, 63, 80, 100};
    /** For the motors from 75 kW. As many as of the small one. */
    public static final int[] BIG_SETTINGS = {80, 100, 130, 160, 190, 200, 230, 275, 315, 400, 500};
    public static final int DEFAULT_SETTING = 4;

    /** Border between the controls, in the space of the model. */
    private static final double RESET_BORDER = 6.6 / 16;

    private static final double HEATER_RESISTANCE = 0.002;
    private static final double BIG_HEATER_RESISTANCE = 0.0002;
    private static final double OPEN_CIRCUIT = 1e+10d;

    /** A phase counts as lost when it carries less than this part of the strongest one. */
    private static final double PHASE_LOSS_RATIO = 0.2;
    /** Phase loss is ignored on small loads. */
    private static final double PHASE_LOSS_MIN_LOAD = 0.4;
    public static final int PHASE_LOSS_TICKS = 60;

    public enum Trip {
        NONE, OVERLOAD, PHASE_LOSS
    }

    public final boolean big;
    public final int[] settings;
    private final double heater;
    private final ThermalModel[] strips = new ThermalModel[POLES];
    private final RMSHolder[] currents = new RMSHolder[POLES];
    private SwitchingBehaviour contact = new SwitchingBehaviour();
    private int phaseLossTicks;
    private int syncCooldown;

    public int setting = DEFAULT_SETTING;
    public Trip trip = Trip.NONE;
    /** Share of the heat needed to trip, synced to the client. */
    public float shownHeat;

    /** Client only, in degrees. */
    public float dial = Float.NaN;
    public float prevDial;

    public ThermalRelayAttachment(PanelAttachmentType type) {
        this(type, false);
    }

    public ThermalRelayAttachment(PanelAttachmentType type, boolean big) {
        super(type, "95", "96");
        this.big = big;
        settings = big ? BIG_SETTINGS : SETTINGS;
        heater = big ? BIG_HEATER_RESISTANCE : HEATER_RESISTANCE;
        for (int i = 0; i < POLES; i++) {
            strips[i] = new ThermalModel();
            currents[i] = new RMSHolder(10);
        }
    }

    public static int settingOf(ItemStack stack) {
        return Mth.clamp(stack.getOrDefault(Switchgear.THERMAL_SETTING.get(), DEFAULT_SETTING), 0, SETTINGS.length - 1);
    }

    public int amps() {
        return settings[setting];
    }

    /** The comb is too thin for the big one. */
    @Override
    public int combTerminal(int bar) {
        return big ? -1 : super.combTerminal(bar);
    }

    public double heat() {
        double max = 0;
        for (ThermalModel strip : strips)
            max = Math.max(max, strip.heat());
        return max;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        for (int i = 0; i < POLES; i++)
            bridges.bridge(nodes[LINE[i]], nodes[LOAD[i]], ElectricalProperties.resistor(heater));
        double r = contact.resistance();
        if (r < OPEN_CIRCUIT)
            bridges.bridge(nodes[C95], nodes[C96], ElectricalProperties.resistor(r));
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double strongest = 0;
        double weakest = Double.MAX_VALUE;
        for (int i = 0; i < POLES; i++) {
            double current = results.getVoltageAt(nodes[LINE[i]], nodes[LOAD[i]]) / heater;
            strips[i].tick(current, amps());
            currents[i].add(current);
            strongest = Math.max(strongest, currents[i].get());
            weakest = Math.min(weakest, currents[i].get());
        }

        boolean phaseLost = strongest > amps() * PHASE_LOSS_MIN_LOAD && weakest < strongest * PHASE_LOSS_RATIO;
        phaseLossTicks = phaseLost ? phaseLossTicks + 1 : 0;

        boolean changed = false;
        if (trip == Trip.NONE) {
            if (heat() >= ThermalModel.TRIP_HEAT)
                trip = Trip.OVERLOAD;
            else if (phaseLossTicks >= PHASE_LOSS_TICKS)
                trip = Trip.PHASE_LOSS;
            if (trip != Trip.NONE) {
                changed = true;
                CEESoundEvents.playOnServer(level, pos, CEESoundEvents.MCB_TRIP.get(), 0.8f, 1.3f);
            }
        }

        double contactVoltage = results.getVoltageAt(nodes[C95], nodes[C96]);
        contact.isClosed = trip == Trip.NONE;
        contact.postTick(contactVoltage, getCenter(), level);

        sync(changed);
    }

    private void sync(boolean force) {
        if (syncCooldown > 0)
            syncCooldown--;
        float heat = (float) (heat() / ThermalModel.TRIP_HEAT);
        boolean different = Math.abs(shownHeat - heat) > 0.01;
        for (int i = 0; i < POLES; i++)
            different |= Math.abs(shownCurrents[i] - currents[i].get()) > Math.max(0.2, shownCurrents[i] * 0.02);
        if (!force && (!different || syncCooldown > 0))
            return;

        syncCooldown = 5;
        shownHeat = heat;
        for (int i = 0; i < POLES; i++)
            shownCurrents[i] = currents[i].get();
        sendData();
    }

    @Override
    public ItemInteractionResult onInteract(ItemStack stack, Player player, InteractionHand hand, BlockHitResult hitResult) {
        ItemInteractionResult used = useComb(stack, player);
        if (used != null)
            return used;
        if (isPanelTool(stack))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide())
            return ItemInteractionResult.SUCCESS;

        double x = clickedX(player, hitResult);
        if (x < RESET_BORDER)
            reset(player);
        else
            choose(player, setting);
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    public Slider sliderAt(double x, double y) {
        return x / 16 < RESET_BORDER ? null : new Slider(0, Slider.title("motor_current"), setting, SETTINGS.length, choice -> Component.literal(settings[choice] + " A"));
    }

    @Override
    public boolean slide(Player player, int id, int value) {
        if (id != 0 || value < 0 || value >= SETTINGS.length)
            return false;
        choose(player, value);
        return true;
    }

    private void reset(Player player) {
        if (trip == Trip.NONE) {
            message(player, "ready", ChatFormatting.GRAY);
        } else if (heat() > ThermalModel.RESET_HEAT) {
            AllSoundEvents.DENY.playOnServer(level, pos, 0.5f, 1);
            message(player, "too_hot", ChatFormatting.RED);
        } else {
            trip = Trip.NONE;
            phaseLossTicks = 0;
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.MCB_CLOSE.get(), 0.8f, 1.3f);
            message(player, "reset", ChatFormatting.GREEN);
        }
    }

    private void choose(Player player, int changed) {
        if (changed != setting) {
            setting = changed;
            AllSoundEvents.SCROLL_VALUE.playOnServer(level, pos, 0.5f, 0.8f + setting * 0.04f);
        }
        player.displayClientMessage(Component.translatable("switchgear.thermal.setting", amps()), true);
    }

    private static void message(Player player, String key, ChatFormatting color) {
        player.displayClientMessage(Component.translatable("switchgear.thermal." + key).withStyle(color), true);
    }

    @Override
    public void onInserted(ItemStack stack, Player player, InteractionHand hand, BlockHitResult hitResult) {
        setting = settingOf(stack);
    }

    @Override
    public List<ItemStack> getDrops() {
        ItemStack stack = defaultDroppedStack();
        if (setting != DEFAULT_SETTING)
            stack.set(Switchgear.THERMAL_SETTING.get(), setting);
        return withComb(List.of(stack));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void tickClient(ElectricalPanelBlockEntity be) {
        ThermalRelayClient.tick(this);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void render(ElectricalPanelBlockEntity be, float partialTicks, PoseStack ms,
                       MultiBufferSource buffer, int light, int overlay) {
        transformPose(ms, be);
        com.switchgear.client.CombClient.render(this, be.getBlockState(), ms, buffer, light);
        ThermalRelayClient.render(this, be.getBlockState(), partialTicks, ms, buffer, light);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public boolean addToGoggleTooltip(ElectricalPanelBlockEntity be, List<Component> tooltip, boolean isPlayerSneaking) {
        int start = tooltip.size();
        return describeAll(tooltip) && com.switchgear.GoggleText.shorten(tooltip, start, isPlayerSneaking);
    }

    @OnlyIn(Dist.CLIENT)
    private boolean describeAll(List<Component> tooltip) {
        addHeader(tooltip);
        ChatFormatting color = trip == Trip.NONE ? ChatFormatting.GREEN : ChatFormatting.RED;
        addLine(tooltip, "relay", Component.translatable("switchgear.goggles.trip." + trip.name().toLowerCase(java.util.Locale.ROOT))
                .withStyle(color));
        addCurrents(tooltip, amps());
        addLine(tooltip, "setting", Component.literal(amps() + "A").withStyle(ChatFormatting.AQUA));
        addLine(tooltip, "heat", Component.literal("%" + Math.round(shownHeat * 100))
                .withStyle(shownHeat > 0.95f ? ChatFormatting.RED : shownHeat > 0.7f ? ChatFormatting.YELLOW : ChatFormatting.AQUA));
        if (trip != Trip.NONE)
            addHint(tooltip, shownHeat * ThermalModel.TRIP_HEAT > ThermalModel.RESET_HEAT ? "cooling_hint" : "reset_hint");
        return true;
    }

    @Override
    public void read(CompoundTag tag, boolean clientPacket, HolderLookup.Provider registries) {
        super.read(tag, clientPacket, registries);
        setting = tag.contains("Setting") ? Mth.clamp(tag.getInt("Setting"), 0, SETTINGS.length - 1) : DEFAULT_SETTING;
        trip = Trip.values()[Mth.clamp(tag.getInt("Trip"), 0, Trip.values().length - 1)];
        shownHeat = tag.getFloat("ShownHeat");
        for (int i = 0; i < POLES; i++)
            shownCurrents[i] = tag.getDouble("ShownCurrent" + i);
        if (clientPacket)
            return;

        phaseLossTicks = tag.getInt("PhaseLossTicks");
        contact = new SwitchingBehaviour(tag.getCompound("Contact"));
        for (int i = 0; i < POLES; i++) {
            strips[i].read(tag, "Heat" + i);
            currents[i].read(tag, "Current" + i);
        }
    }

    @Override
    public void write(CompoundTag tag, boolean clientPacket, HolderLookup.Provider registries) {
        super.write(tag, clientPacket, registries);
        tag.putInt("Setting", setting);
        tag.putInt("Trip", trip.ordinal());
        tag.putFloat("ShownHeat", shownHeat);
        for (int i = 0; i < POLES; i++)
            tag.putDouble("ShownCurrent" + i, shownCurrents[i]);
        if (clientPacket)
            return;

        tag.putInt("PhaseLossTicks", phaseLossTicks);
        tag.put("Contact", contact.write());
        for (int i = 0; i < POLES; i++) {
            strips[i].write(tag, "Heat" + i);
            currents[i].write(tag, "Current" + i);
        }
    }
}