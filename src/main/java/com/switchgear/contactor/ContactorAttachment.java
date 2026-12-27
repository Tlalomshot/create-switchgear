package com.switchgear.contactor;

import com.switchgear.ThreePoleAttachment;
import com.switchgear.client.ContactorClient;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.content.cut_off_switch.SwitchingBehaviour;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.CEELang;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.SendSparkPacket;
import com.george_vi.electroenergetics.foundation.device.ElectricalDevice;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllItems;
import com.simibubi.create.AllSoundEvents;
import net.createmod.catnip.platform.CatnipServices;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

/** Three pole contactor with its coil between A1 and A2. */
public class ContactorAttachment extends ThreePoleAttachment {
    public static final int A1 = AUX_TOP;
    public static final int A2 = AUX_BOTTOM;

    /** Contacts weld when this multiple of the rated current flows for {@link #WELD_TICKS} ticks. */
    public static final double WELD_CURRENT = 8;
    public static final int WELD_TICKS = 4;
    private static final double OVERHEAT_CURRENT = 1.5;
    private static final double WELD_HEAT_CURRENT = 3;
    private static final double OPEN_CIRCUIT = 1e+10d;
    private static final double WORN_RESISTANCE = 0.05;

    public final ContactorSize size;
    public final ContactorCoil coil = new ContactorCoil();
    private final SwitchingBehaviour[] poles = new SwitchingBehaviour[POLES];
    private final double[] poleResistance = new double[POLES];
    private final RMSHolder[] currents = new RMSHolder[POLES];
    public double shownVoltage;

    public boolean closed;
    public boolean welded;
    /** 0 = new contacts, 1 = completely worn. */
    public float wear;
    public float temp;
    private int surgeTicks;
    private int syncCooldown;

    /** Client only: 0 = released, 1 = pulled in. */
    public float armature = -1;
    public float prevArmature;
    /** Client only sound instance. Kept as an Object, so that this class can be loaded on a server. */
    public Object hum;

    public ContactorAttachment(PanelAttachmentType type, ContactorSize size) {
        super(type, "a1", "a2");
        this.size = size;
        for (int i = 0; i < POLES; i++) {
            poles[i] = new SwitchingBehaviour();
            currents[i] = new RMSHolder(10);
            poleResistance[i] = OPEN_CIRCUIT;
        }
    }

    /** The comb is too thin for the big ones. */
    @Override
    public int combTerminal(int bar) {
        return size.isBig() ? -1 : super.combTerminal(bar);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        bridges.bridge(nodes[A1], nodes[A2], ElectricalProperties.resistor(ContactorCoil.RESISTANCE));
        for (int i = 0; i < POLES; i++) {
            double r = poles[i].resistance();
            if (r < OPEN_CIRCUIT) {
                if (poles[i].state == SwitchingBehaviour.SwitchState.CLOSED)
                    r += WORN_RESISTANCE * wear * wear * wear;
                bridges.bridge(nodes[LINE[i]], nodes[LOAD[i]], ElectricalProperties.resistor(r));
            }
            poleResistance[i] = r;
        }
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        coil.tick(results.getVoltageAt(nodes[A1], nodes[A2]));

        double maxCurrent = 0;
        double maxRms = 0;
        double[] voltages = new double[POLES];
        for (int i = 0; i < POLES; i++) {
            voltages[i] = results.getVoltageAt(nodes[LINE[i]], nodes[LOAD[i]]);
            double current = poleResistance[i] < OPEN_CIRCUIT ? voltages[i] / poleResistance[i] : 0;
            currents[i].add(current);
            maxCurrent = Math.max(maxCurrent, Math.abs(current));
            maxRms = Math.max(maxRms, currents[i].get());
        }

        boolean changed = false;
        if (CEEConfigs.server().componentDamage.get())
            changed = tickDamage(maxCurrent, maxRms);

        boolean shouldClose = coil.energized() || welded;
        if (shouldClose != closed) {
            closed = shouldClose;
            changed = true;
            if (!closed && CEEConfigs.server().componentDamage.get())
                wearDown(maxRms);
            CEESoundEvents.playOnServer(level, pos, (closed ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(),
                    0.8f, Math.max(0.55f, 1.15f - size.ordinal() * 0.15f));
            if (!closed && maxRms > 5 && level.isLoaded(pos))
                spark(SendSparkPacket.SparkSize.SMALL);
        }

        for (int i = 0; i < POLES; i++) {
            poles[i].isClosed = closed;
            poles[i].postTick(voltages[i], getCenter(), level);
        }

        // 5 W for the coil, the rest for the contacts.
        com.switchgear.device.Cabinets.of(level).report(pos, (coil.energized() ? 5 : 0) + 3 * maxRms * maxRms * size.heating(), 0);
        sync(changed);
    }

    /** @return whether the contacts welded in this tick */
    private boolean tickDamage(double maxCurrent, double maxRms) {
        // The RMS window remembers a short circuit after a breaker has cleared it, so its heat has to be limited.
        temp = ElectricalDevice.updateTemp(temp, (float) Math.min(maxRms, size.amps * WELD_CURRENT));
        if (temp > ElectricalDevice.finalTempAt((float) (size.amps * OVERHEAT_CURRENT)) && level.isLoaded(pos)
                && level.random.nextFloat() > 0.7f) {
            Vec3 center = getCenter();
            ((ServerLevel) level).sendParticles(ParticleTypes.SMOKE, center.x, center.y, center.z, 2, 0.1, 0.1, 0.1, 0);
        }

        if (!closed) {
            surgeTicks = 0;
            return false;
        }
        surgeTicks = maxCurrent > size.amps * WELD_CURRENT ? surgeTicks + 1 : Math.max(0, surgeTicks - 1);
        if (welded || (surgeTicks < WELD_TICKS &&
                temp <= ElectricalDevice.finalTempAt((float) (size.amps * WELD_HEAT_CURRENT))))
            return false;

        welded = true;
        CEESoundEvents.playOnServer(level, pos, CEESoundEvents.SHORT_ARC.get(), 0.8f, 0.8f);
        if (level.isLoaded(pos))
            spark(SendSparkPacket.SparkSize.MEDIUM);
        return true;
    }

    /** Opening under load burns the contacts, about 2000 operations at the rated current. */
    private void wearDown(double current) {
        double load = current / size.amps;
        wear = (float) Math.min(1, wear + Math.min(0.05, 0.0005 * load * load));
    }

    private void spark(SendSparkPacket.SparkSize sparkSize) {
        Vec3 center = getCenter();
        CatnipServices.NETWORK.sendToClientsAround((ServerLevel) level, center, 40, new SendSparkPacket(center, sparkSize));
    }

    private void sync(boolean force) {
        if (syncCooldown > 0)
            syncCooldown--;
        boolean different = Math.abs(shownVoltage - coil.voltage()) > 2;
        for (int i = 0; i < POLES; i++)
            different |= Math.abs(shownCurrents[i] - currents[i].get()) > Math.max(0.2, shownCurrents[i] * 0.02);
        if (!force && (!different || syncCooldown > 0))
            return;

        syncCooldown = 5;
        shownVoltage = coil.voltage();
        for (int i = 0; i < POLES; i++)
            shownCurrents[i] = currents[i].get();
        sendData();
    }

    @Override
    public ItemInteractionResult onInteract(ItemStack stack, Player player, InteractionHand hand, BlockHitResult hitResult) {
        ItemInteractionResult used = welded ? null : useComb(stack, player);
        if (used != null)
            return used;
        if (!AllItems.WRENCH.isIn(stack))
            return null;
        if (!level.isClientSide()) {
            if (!welded && wear < 0.01f) {
                player.displayClientMessage(Component.translatable("switchgear.contactor.healthy"), true);
                return ItemInteractionResult.SUCCESS;
            }
            welded = false;
            wear = 0;
            temp = 0;
            surgeTicks = 0;
            AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 1, 1);
            player.displayClientMessage(Component.translatable("switchgear.contactor.repaired")
                    .withStyle(ChatFormatting.GREEN), true);
        }
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void tickClient(ElectricalPanelBlockEntity be) {
        ContactorClient.tick(this);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void render(ElectricalPanelBlockEntity be, float partialTicks, PoseStack ms,
                       MultiBufferSource buffer, int light, int overlay) {
        transformPose(ms, be);
        com.switchgear.client.CombClient.render(this, be.getBlockState(), ms, buffer, light);
        ContactorClient.render(this, be.getBlockState(), partialTicks, ms, buffer, light);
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

        String state = welded ? "welded" : closed ? "closed" : "open";
        ChatFormatting color = welded ? ChatFormatting.RED : closed ? ChatFormatting.GREEN : ChatFormatting.GOLD;
        addLine(tooltip, "contacts", Component.translatable("switchgear.goggles.state." + state).withStyle(color));
        addLine(tooltip, "coil", CEELang.formatVoltage(shownVoltage).style(ChatFormatting.AQUA).component());
        addCurrents(tooltip, size.amps);
        if (wear >= 0.01f)
            addLine(tooltip, "wear", Component.literal("%" + Math.round(wear * 100))
                    .withStyle(wear > 0.7f ? ChatFormatting.RED : ChatFormatting.YELLOW));
        if (welded || wear > 0.7f)
            addHint(tooltip, "repair_hint");
        return true;
    }

    @Override
    public void read(CompoundTag tag, boolean clientPacket, HolderLookup.Provider registries) {
        super.read(tag, clientPacket, registries);
        closed = tag.getBoolean("Closed");
        welded = tag.getBoolean("Welded");
        wear = tag.getFloat("Wear");
        shownVoltage = tag.getDouble("ShownVoltage");
        for (int i = 0; i < POLES; i++)
            shownCurrents[i] = tag.getDouble("ShownCurrent" + i);
        if (clientPacket)
            return;

        temp = tag.getFloat("Temp");
        coil.read(tag.getCompound("Coil"));
        for (int i = 0; i < POLES; i++) {
            poles[i] = new SwitchingBehaviour(tag.getCompound("Pole" + i));
            currents[i].read(tag, "Current" + i);
        }
    }

    @Override
    public void write(CompoundTag tag, boolean clientPacket, HolderLookup.Provider registries) {
        super.write(tag, clientPacket, registries);
        tag.putBoolean("Closed", closed);
        tag.putBoolean("Welded", welded);
        tag.putFloat("Wear", wear);
        tag.putDouble("ShownVoltage", shownVoltage);
        for (int i = 0; i < POLES; i++)
            tag.putDouble("ShownCurrent" + i, shownCurrents[i]);
        if (clientPacket)
            return;

        tag.putFloat("Temp", temp);
        tag.put("Coil", coil.write());
        for (int i = 0; i < POLES; i++) {
            tag.put("Pole" + i, poles[i].write());
            currents[i].write(tag, "Current" + i);
        }
    }
}
