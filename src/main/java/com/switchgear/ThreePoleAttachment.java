package com.switchgear;

import java.util.ArrayList;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.HolderLookup;
import com.simibubi.create.AllSoundEvents;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.switchgear.thermal.ThermalModel;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.content.wire_spool.EmptySpoolItem;
import com.george_vi.electroenergetics.content.wire_spool.WireSpoolItem;
import com.george_vi.electroenergetics.foundation.CEELang;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.simibubi.create.AllItems;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Takes a whole panel. Seen from the front, the columns are L1/T1, L2/T2, L3/T3 and one more pair of terminals.
 */
public abstract class ThreePoleAttachment extends PanelAttachment {
    public static final int POLES = 3;
    /** The panel lists its nodes right to left: 0-3 is the upper row, 4-7 the lower one. */
    public static final int[] LINE = {3, 2, 1};
    public static final int[] LOAD = {7, 6, 5};
    public static final int AUX_TOP = 0;
    public static final int AUX_BOTTOM = 4;

    /** Front of the housing in the space of the model. */
    public static final double FRONT = 8.6 / 16;
    /** Where clicks are measured: on the buttons, which stick out a bit. */
    public static final double BUTTONS = 8.2 / 16;

    private static final String[] NODE_NAMES = {null, "l3", "l2", "l1", null, "t3", "t2", "t1"};

    /** RMS values, synced to the client. */
    public final double[] shownCurrents = new double[POLES];

    private final String auxTop;
    private final String auxBottom;

    protected ThreePoleAttachment(PanelAttachmentType type, String auxTop, String auxBottom) {
        super(type);
        this.auxTop = auxTop;
        this.auxBottom = auxBottom;
    }

    public InWorldNode node(int index) {
        return nodes[index];
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        String name = id == AUX_TOP ? auxTop : id == AUX_BOTTOM ? auxBottom : NODE_NAMES[id];
        return Component.translatable("switchgear.node." + name);
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return 2.5f / 16f;
    }

    /** The hitbox of the panel lies behind the housing, so follow the line of sight back to its front. */
    protected double clickedX(Player player, BlockHitResult hitResult) {
        return clickedPoint(player, hitResult).x / 16;
    }

    /** @return pixels of the model */
    protected Vec2 clickedPoint(Player player, BlockHitResult hitResult) {
        Vec3 hit = toModelSpace(hitResult.getLocation());
        Vec3 eye = toModelSpace(player.getEyePosition());
        if (eye.z < BUTTONS && hit.z > BUTTONS)
            hit = eye.lerp(hit, (BUTTONS - eye.z) / (hit.z - eye.z));
        return new Vec2((float) hit.x * 16, (float) hit.y * 16);
    }

    private Vec3 toModelSpace(Vec3 global) {
        return VecHelper.rotateCentered(global.subtract(Vec3.atLowerCornerOf(pos)), panelFacing.toYRot() + 180, Direction.Axis.Y);
    }

    /** Wires and the wrench have to reach the panel itself. */
    public static boolean isPanelTool(ItemStack stack) {
        return stack.getItem() instanceof WireSpoolItem || stack.getItem() instanceof EmptySpoolItem || AllItems.WRENCH.isIn(stack);
    }

    // ---- comb busbar: joins L1, L2, L3 and N of the devices next to each other, across panels

    /** Rated current. */
    public static final int COMB_AMPS = 100;
    private static final double COMB_RESISTANCE = 0.0004;
    private static final double COMB_MELTING_HEAT = 1.3 * 1.3;
    private static final int BARS = 4;

    public boolean comb;
    private final ThermalModel combHeat = new ThermalModel();
    private ThreePoleAttachment combNext;

    /** @return index of the upper terminal that belongs to L1, L2, L3 or N, or -1 */
    public int combTerminal(int bar) {
        return bar < POLES ? LINE[bar] : -1;
    }

    private boolean fitsComb() {
        for (int bar = 0; bar < BARS; bar++)
            if (combTerminal(bar) >= 0)
                return true;
        return false;
    }

    private InWorldNode combNode(int bar) {
        return new InWorldNode(2_000_000 + slot.ordinal() * 10 + bar, pos);
    }

    private PanelAttachment[] panel(BlockPos at) {
        if (level instanceof ServerLevel server) {
            ElectricalPanelDevice device = DevicesSavedData.load(server).getDevice(at, ElectricalPanelDevice.class);
            return device == null ? new PanelAttachment[0] : device.attachments;
        }
        return level.getBlockEntity(at) instanceof ElectricalPanelBlockEntity be ? be.getAttachments() : new PanelAttachment[0];
    }

    /** @param side 1 = to the right, -1 = to the left. @return the next device if its comb touches this one */
    public ThreePoleAttachment combNeighbour(int side) {
        // Seen from the front, x grows to the left.
        ThreePoleAttachment next = closest(panel(pos), side, slot.center.x);
        if (next == null) {
            next = closest(panel(pos.relative(side > 0 ? panelFacing.getCounterClockWise() : panelFacing.getClockWise())), side, side > 0 ? 2 : -1);
            if (next != null && next.panelFacing != panelFacing)
                return null;
        }
        return next != null && next.comb ? next : null;
    }

    private static ThreePoleAttachment closest(PanelAttachment[] panel, int side, double from) {
        ThreePoleAttachment best = null;
        for (PanelAttachment other : panel)
            if (other instanceof ThreePoleAttachment device && (from - device.slot.center.x) * side > 0.01
                    && (best == null || (device.slot.center.x - best.slot.center.x) * side > 0))
                best = device;
        return best;
    }

    protected void bridgeComb(BridgeCollector bridges) {
        combNext = null;
        if (!comb)
            return;
        combNext = combNeighbour(1);
        ElectricalProperties copper = ElectricalProperties.resistor(COMB_RESISTANCE);
        for (int bar = 0; bar < BARS; bar++) {
            if (combTerminal(bar) >= 0)
                bridges.bridge(nodes[combTerminal(bar)], combNode(bar), copper);
            if (combNext != null)
                bridges.bridge(combNode(bar), combNext.combNode(bar), copper);
        }
    }

    protected void measureComb(SimulationResults results) {
        if (!comb)
            return;
        double strongest = 0;
        if (combNext != null)
            for (int bar = 0; bar < BARS; bar++)
                strongest = Math.max(strongest, Math.abs(results.getVoltageAt(combNode(bar), combNext.combNode(bar))) / COMB_RESISTANCE);
        combHeat.tick(strongest, COMB_AMPS);
        if (combHeat.heat() > COMB_MELTING_HEAT && CEEConfigs.server().componentDamage.get()) {
            comb = false;
            combHeat.coolDown();
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.SHORT_ARC.get(), 1, 0.8f);
            sendData();
        }
    }

    /** @return null if this click has nothing to do with a comb */
    protected ItemInteractionResult useComb(ItemStack stack, Player player) {
        boolean add = stack.is(Switchgear.COMB_BUSBAR.get());
        if (!add && !(comb && AllItems.WRENCH.isIn(stack)))
            return null;
        if (level.isClientSide())
            return ItemInteractionResult.SUCCESS;
        if (add && (comb || !fitsComb())) {
            AllSoundEvents.DENY.playOnServer(level, pos);
            player.displayClientMessage(Component.translatable("switchgear.comb." + (comb ? "occupied" : "wrong_device")).withStyle(ChatFormatting.RED), true);
            return ItemInteractionResult.SUCCESS;
        }
        comb = add;
        combHeat.coolDown();
        if (add && !player.isCreative())
            stack.shrink(1);
        if (!add && !player.isCreative())
            player.getInventory().placeItemBackInInventory(Switchgear.COMB_BUSBAR.toStack());
        CEESoundEvents.playOnServer(level, pos, (add ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.7f, 1.2f);
        return ItemInteractionResult.SUCCESS;
    }

    protected List<ItemStack> withComb(List<ItemStack> drops) {
        if (!comb)
            return drops;
        List<ItemStack> all = new ArrayList<>(drops);
        all.add(Switchgear.COMB_BUSBAR.toStack());
        return all;
    }

    @Override
    public List<ItemStack> getDrops() {
        return withComb(super.getDrops());
    }

    @Override
    public void read(CompoundTag tag, boolean clientPacket, HolderLookup.Provider registries) {
        comb = tag.getBoolean("Comb");
        combHeat.read(tag, "CombHeat");
    }

    @Override
    public void write(CompoundTag tag, boolean clientPacket, HolderLookup.Provider registries) {
        tag.putBoolean("Comb", comb);
        combHeat.write(tag, "CombHeat");
    }

    protected void addHeader(List<Component> tooltip) {
        CEELang.builder().add(label != null ? Component.literal(label) : defaultDroppedStack().getHoverName().copy())
                .forGoggles(tooltip);
    }

    protected void addCurrents(List<Component> tooltip, double limit) {
        boolean high = false;
        for (int i = 0; i < POLES; i++)
            high |= shownCurrents[i] > limit;
        addLine(tooltip, "current", Component.literal(String.format("%.1f / %.1f / %.1f A", shownCurrents[0], shownCurrents[1], shownCurrents[2]))
                .withStyle(high ? ChatFormatting.RED : ChatFormatting.AQUA));
    }

    protected static void addLine(List<Component> tooltip, String key, Component value) {
        CEELang.builder().add(Component.translatable("switchgear.goggles." + key).withStyle(ChatFormatting.GRAY)
                .append(" ").append(value)).forGoggles(tooltip, 1);
    }

    protected static void addHint(List<Component> tooltip, String key) {
        CEELang.builder().add(Component.translatable("switchgear.goggles." + key))
                .style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
    }
}