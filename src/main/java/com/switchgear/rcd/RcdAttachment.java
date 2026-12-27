package com.switchgear.rcd;

import com.switchgear.ThreePoleAttachment;
import com.switchgear.client.RcdClient;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.cut_off_switch.SwitchingBehaviour;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

/**
 * Residual current device. Whatever leaves through the phases has to come back through the neutral.
 * If a part of it is missing, it flows to earth somewhere, and all four poles open.
 */
public class RcdAttachment extends ThreePoleAttachment {
    private static final int NEUTRAL = 3;
    private static final int ALL_POLES = 4;
    public static final int N_IN = AUX_TOP;
    public static final int N_OUT = AUX_BOTTOM;

    private static final double CLOSED_RESISTANCE = 0.005;
    private static final double OPEN_CIRCUIT = 1e+10d;
    /** Ticks with a residual current. More than one, because a tick is a single sample of a slow AC wave. */
    private static final int TRIP_TICKS = 2;
    private static final int TEST_TICKS = 5;
    /** The TEST button lets 2.5 times the trip current bypass the neutral pole, at 230 V. */
    private static final double TEST_LOAD = 2.5;

    /** Border between the lever and the TEST button, in the space of the model. */
    private static final double TEST_BORDER = 6.8 / 16;

    public final RcdType rcdType;
    private final SwitchingBehaviour[] poles = new SwitchingBehaviour[ALL_POLES];
    private final double[] poleResistance = new double[ALL_POLES];
    private final RMSHolder[] currents = new RMSHolder[POLES];
    private final RMSHolder residual = new RMSHolder(10);
    private int leakTicks;
    private int testTicks;
    private int syncCooldown;

    public boolean closed;
    /** Opened by a residual current, not by hand. */
    public boolean tripped;
    /** [A] While closed, the present residual current. After a trip, the one that caused it. */
    public double shownResidual;

    /** Client only: 0 = off, 1 = on. */
    public float lever = -1;
    public float prevLever;
    /** Client only. */
    public int buttonTicks;

    public RcdAttachment(PanelAttachmentType type, RcdType rcdType) {
        super(type, "n_in", "n_out");
        this.rcdType = rcdType;
        for (int i = 0; i < ALL_POLES; i++) {
            poles[i] = new SwitchingBehaviour();
            poleResistance[i] = OPEN_CIRCUIT;
        }
        for (int i = 0; i < POLES; i++)
            currents[i] = new RMSHolder(10);
    }

    private static int in(int pole) {
        return pole == NEUTRAL ? N_IN : LINE[pole];
    }

    private static int out(int pole) {
        return pole == NEUTRAL ? N_OUT : LOAD[pole];
    }

    @Override
    public int combTerminal(int bar) {
        return bar == POLES ? N_IN : super.combTerminal(bar);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        for (int i = 0; i < ALL_POLES; i++) {
            double r = poles[i].state == SwitchingBehaviour.SwitchState.CLOSED ? CLOSED_RESISTANCE : poles[i].resistance();
            poleResistance[i] = r;
            if (r < OPEN_CIRCUIT)
                bridges.bridge(nodes[in(i)], nodes[out(i)], ElectricalProperties.resistor(r));
        }
        if (testTicks > 0) {
            testTicks--;
            bridges.bridge(nodes[LOAD[0]], nodes[N_IN], ElectricalProperties.resistor(230 / (rcdType.amps() * TEST_LOAD)));
        }
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double[] sum = null;
        for (int i = 0; i < ALL_POLES; i++) {
            // Signed samples: RMS values could not be added up.
            double[] from = results.getVoltages(nodes[in(i)]);
            double[] to = results.getVoltages(nodes[out(i)]);
            double square = 0;
            if (poleResistance[i] < OPEN_CIRCUIT && from.length > 0 && from.length == to.length) {
                if (sum == null)
                    sum = new double[from.length];
                for (int s = 0; s < from.length; s++) {
                    double current = (from[s] - to[s]) / poleResistance[i];
                    sum[s] += current;
                    square += current * current / from.length;
                }
            }
            if (i < POLES)
                currents[i].add(Math.sqrt(square));
        }

        double leak = 0;
        if (sum != null) {
            for (double sample : sum)
                leak += sample * sample / sum.length;
            leak = Math.sqrt(leak);
        }
        residual.add(leak);

        boolean changed = false;
        leakTicks = closed && leak >= rcdType.amps() ? leakTicks + 1 : Math.max(0, leakTicks - 1);
        if (closed && leakTicks >= TRIP_TICKS) {
            closed = false;
            tripped = true;
            changed = true;
            shownResidual = leak;
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.MCB_TRIP.get(), 1, 0.85f);
        }

        for (int i = 0; i < ALL_POLES; i++) {
            poles[i].isClosed = closed;
            poles[i].postTick(results.getVoltageAt(nodes[in(i)], nodes[out(i)]), getCenter(), level);
        }
        sync(changed);
    }

    private void sync(boolean force) {
        if (syncCooldown > 0)
            syncCooldown--;
        double leak = tripped ? shownResidual : residual.get();
        boolean different = Math.abs(shownResidual - leak) > Math.max(0.0005, shownResidual * 0.03);
        for (int i = 0; i < POLES; i++)
            different |= Math.abs(shownCurrents[i] - currents[i].get()) > Math.max(0.2, shownCurrents[i] * 0.02);
        if (!force && (!different || syncCooldown > 0))
            return;

        syncCooldown = 5;
        shownResidual = leak;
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
        boolean test = clickedX(player, hitResult) < TEST_BORDER;
        if (level.isClientSide()) {
            if (test)
                buttonTicks = 4;
            return ItemInteractionResult.SUCCESS;
        }

        if (test) {
            testTicks = TEST_TICKS;
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.CONTACT_CLOSE.get(), 0.4f, 1.6f);
        } else {
            closed = !closed;
            tripped = false;
            shownResidual = 0;
            leakTicks = 0;
            CEESoundEvents.playOnServer(level, pos, (closed ? CEESoundEvents.MCB_CLOSE : CEESoundEvents.MCB_TRIP).get(), 1, 0.85f);
        }
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void tickClient(ElectricalPanelBlockEntity be) {
        RcdClient.tick(this);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void render(ElectricalPanelBlockEntity be, float partialTicks, PoseStack ms,
                       MultiBufferSource buffer, int light, int overlay) {
        transformPose(ms, be);
        com.switchgear.client.CombClient.render(this, be.getBlockState(), ms, buffer, light);
        RcdClient.render(this, be.getBlockState(), partialTicks, ms, buffer, light);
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
        String state = tripped ? "tripped" : closed ? "on" : "off";
        addLine(tooltip, "relay", Component.translatable("switchgear.goggles.rcd." + state)
                .withStyle(tripped ? ChatFormatting.RED : closed ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        long milliamps = Math.round(shownResidual * 1000);
        addLine(tooltip, tripped ? "residual_trip" : "residual", Component.literal(milliamps + " mA")
                .withStyle(tripped || milliamps >= rcdType.milliamps ? ChatFormatting.RED
                        : milliamps * 2 >= rcdType.milliamps ? ChatFormatting.YELLOW : ChatFormatting.AQUA));
        addCurrents(tooltip, Double.MAX_VALUE);
        if (tripped)
            addHint(tooltip, "rcd_hint");
        return true;
    }

    @Override
    public void read(CompoundTag tag, boolean clientPacket, HolderLookup.Provider registries) {
        super.read(tag, clientPacket, registries);
        closed = tag.getBoolean("Closed");
        tripped = tag.getBoolean("Tripped");
        shownResidual = tag.getDouble("ShownResidual");
        for (int i = 0; i < POLES; i++)
            shownCurrents[i] = tag.getDouble("ShownCurrent" + i);
        if (clientPacket)
            return;

        for (int i = 0; i < ALL_POLES; i++)
            poles[i] = new SwitchingBehaviour(tag.getCompound("Pole" + i));
        for (int i = 0; i < POLES; i++)
            currents[i].read(tag, "Current" + i);
        residual.read(tag, "Residual");
    }

    @Override
    public void write(CompoundTag tag, boolean clientPacket, HolderLookup.Provider registries) {
        super.write(tag, clientPacket, registries);
        tag.putBoolean("Closed", closed);
        tag.putBoolean("Tripped", tripped);
        tag.putDouble("ShownResidual", shownResidual);
        for (int i = 0; i < POLES; i++)
            tag.putDouble("ShownCurrent" + i, shownCurrents[i]);
        if (clientPacket)
            return;

        for (int i = 0; i < ALL_POLES; i++)
            tag.put("Pole" + i, poles[i].write());
        for (int i = 0; i < POLES; i++)
            currents[i].write(tag, "Current" + i);
        residual.write(tag, "Residual");
    }
}