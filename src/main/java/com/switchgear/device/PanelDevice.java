package com.switchgear.device;

import com.switchgear.slider.Slider;
import com.switchgear.slider.Adjustable;
import com.switchgear.Switchgear;
import com.switchgear.ThreePoleAttachment;
import com.switchgear.client.PanelDeviceClient;
import com.switchgear.rail.HalfWidthType;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.george_vi.electroenergetics.simulation.infrastructure.WireData;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllSoundEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec2;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Common base of the panel equipment: settings that stay on the item, synced readings, clicks on the front
 * and a renderer that only needs a description from {@link #draw}.
 */
public abstract class PanelDevice extends ThreePoleAttachment implements Adjustable {
    public final String id;
    private final String[] nodeNames;
    private final int[] defaults;
    /** Number of choices of every setting. */
    private final int[] choices;
    public final int[] settings;
    /** Readings, synced to the client. */
    public final double[] shown;
    private boolean changed;
    private int syncCooldown;

    /** Inside of the cabinet, synced to the client. */
    public float temperature = Cabinets.AMBIENT;

    /** Client only. */
    public double animation = Double.NaN;
    public double prevAnimation;

    /** @param nodeNames in the order of the panel: the upper row from right to left, then the lower one */
    protected PanelDevice(PanelAttachmentType type, String id, String[] nodeNames, int[] choices, int[] defaults, int readings) {
        super(type, "", "");
        this.id = id;
        this.nodeNames = nodeNames;
        this.choices = choices;
        this.defaults = defaults;
        this.settings = defaults.clone();
        this.shown = new double[readings];
    }

    /** By the names of the upper terminals. */
    @Override
    public int combTerminal(int bar) {
        for (int i = 0; i < nodeNames.length / 2; i++) {
            String name = nodeNames[i];
            if (bar == POLES ? name.equals("n") : name.equals("l" + (bar + 1)) || bar == 0 && name.equals("l"))
                return i;
        }
        return -1;
    }

    /** Half as wide devices from older worlds still sit in the slot for the whole panel. */
    @Override
    public void initialize() {
        super.initialize();
        if (type instanceof HalfWidthType && slot == ElectricalPanelSlot.FULL_SLOT && level instanceof ServerLevel server)
            server.getServer().tell(new TickTask(server.getServer().getTickCount(), () -> narrow(server)));
    }

    private void narrow(ServerLevel server) {
        ElectricalPanelDevice panel = DevicesSavedData.load(server).getDevice(pos, ElectricalPanelDevice.class);
        if (panel == null || panel.attachments[slot.ordinal()] != this)
            return;
        ElectricalPanelSlot half = ElectricalPanelSlot.HALF_RIGHT;
        PanelAttachment moved = type.createNew(pos, HalfWidthType.nodes(pos, half), level, half, panelFacing, level.registryAccess());
        CompoundTag tag = new CompoundTag();
        write(tag, false, level.registryAccess());
        moved.read(tag, false, level.registryAccess());
        moved.label = label;

        InfrastructureSavedData wires = InfrastructureSavedData.load(server);
        List<Integer> ids = new ArrayList<>();
        List<Integer> movedIds = new ArrayList<>();
        Map<InWorldNode, InWorldNode> renamed = new HashMap<>();
        for (int i = 0; i < nodes.length; i++) {
            renamed.put(nodes[i], moved.nodes[i]);
            ids.add(nodes[i].id());
            movedIds.add(moved.nodes[i].id());
        }
        ids.addAll(movedIds);
        wires.registerOrUpdateNodes(pos, ids);
        for (InWorldNode node : nodes)
            for (InWorldNodeConnection wire : new ArrayList<>(wires.getConnections(node))) {
                WireData data = wires.removeConnection(wire);
                if (data != null)
                    wires.connect(renamed.getOrDefault(wire.node1(), wire.node1()), renamed.getOrDefault(wire.node2(), wire.node2()), data);
            }
        panel.attachments[slot.ordinal()] = null;
        panel.attachments[half.ordinal()] = moved;
        wires.registerOrUpdateNodes(pos, movedIds);
        moved.sendData();
    }

    // ---- state

    /** Everything except settings and readings. Called for packets too. */
    protected abstract void save(CompoundTag tag);

    protected abstract void load(CompoundTag tag);

    @Override
    public final void write(CompoundTag tag, boolean clientPacket, HolderLookup.Provider registries) {
        super.write(tag, clientPacket, registries);
        tag.putIntArray("Settings", settings);
        tag.putFloat("Temperature", temperature);
        for (int i = 0; i < shown.length; i++)
            tag.putDouble("Shown" + i, shown[i]);
        save(tag);
    }

    @Override
    public final void read(CompoundTag tag, boolean clientPacket, HolderLookup.Provider registries) {
        super.read(tag, clientPacket, registries);
        applySettings(tag.getIntArray("Settings"));
        temperature = tag.contains("Temperature") ? tag.getFloat("Temperature") : Cabinets.AMBIENT;
        for (int i = 0; i < shown.length; i++)
            shown[i] = tag.getDouble("Shown" + i);
        load(tag);
    }

    private void applySettings(int[] values) {
        for (int i = 0; i < Math.min(values.length, settings.length); i++)
            settings[i] = Mth.clamp(values[i], 0, choices[i] - 1);
    }

    /** Sends the state to the players at the end of this tick. */
    protected void markChanged() {
        changed = true;
    }

    /** Has to be called at the end of every tick. Small changes are sent at most four times a second. */
    protected void sync(double... readings) {
        Cabinets cabinets = Cabinets.of(level);
        if (heatLoss() > 0)
            cabinets.report(pos, heatLoss(), 0);
        if (feelsHeat() && Math.abs(cabinets.temperature(pos) - temperature) >= 0.5f) {
            temperature = cabinets.temperature(pos);
            changed = true;
        }
        if (syncCooldown > 0)
            syncCooldown--;
        boolean different = false;
        for (int i = 0; i < shown.length; i++)
            different |= Math.abs(shown[i] - readings[i]) > Math.max(0.05, Math.abs(shown[i]) * 0.02);
        if (!changed && (!different || syncCooldown > 0))
            return;
        changed = false;
        syncCooldown = 5;
        System.arraycopy(readings, 0, shown, 0, shown.length);
        sendData();
    }

    protected void play(SoundEvent sound, float volume, float pitch) {
        CEESoundEvents.playOnServer(level, pos, sound, volume, pitch);
    }

    /** RMS of a voltage within this tick, always positive. */
    protected double volts(SimulationResults results, int from, int to) {
        return Math.abs(results.getVoltageAt(nodes[from], nodes[to]));
    }

    /** [W] that heat the cabinet */
    protected double heatLoss() {
        return 0;
    }

    /** Whether the temperature of the cabinet matters to it. */
    protected boolean feelsHeat() {
        return false;
    }

    // ---- interaction

    /** @return the setting whose button is at this place, or -1 */
    protected int settingAt(double x, double y) {
        return -1;
    }

    /** What the slider calls a setting. @return null if players may not choose it */
    protected String settingName(int setting) {
        return null;
    }

    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal(Integer.toString(choice));
    }

    /** @return what else there is to say about a choice, or null */
    protected Component choiceDetail(int setting, int choice) {
        return null;
    }

    /** What a short click chooses. Usually it only tells the setting, because that is changed too easily by accident. */
    protected int clickedChoice(Player player, int setting, double x) {
        return settings[setting];
    }

    protected void settingChanged(int setting) {
    }

    @Override
    public Slider sliderAt(double x, double y) {
        int setting = settingAt(x, y);
        return setting < 0 ? null : new Slider(setting, sliderTitle(setting), settings[setting], choices[setting], choice -> choiceText(setting, choice)).withDetail(choice -> choiceDetail(setting, choice));
    }

    protected Component sliderTitle(int setting) {
        return Slider.title(settingName(setting));
    }

    @Override
    public boolean slide(Player player, int setting, int choice) {
        if (setting < 0 || setting >= settings.length || settingName(setting) == null || choice < 0 || choice >= choices[setting])
            return false;
        choose(player, setting, choice);
        return true;
    }

    /** Server only. Coordinates are pixels of the model. Not called for the buttons of the settings. */
    protected void onClick(Player player, ItemStack stack, double x, double y) {
    }

    /** @return whether something was opened on the client instead of sending a click */
    protected boolean onClientClick(ItemStack stack, double x, double y) {
        return false;
    }

    @Override
    public ItemInteractionResult onInteract(ItemStack stack, Player player, InteractionHand hand, BlockHitResult hitResult) {
        ItemInteractionResult used = useComb(stack, player);
        if (used != null)
            return used;
        if (isPanelTool(stack))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        Vec2 point = clickedPoint(player, hitResult);
        int setting = settingAt(point.x, point.y);
        if (level.isClientSide())
            onClientClick(stack, point.x, point.y);
        else if (setting >= 0)
            choose(player, setting, clickedChoice(player, setting, point.x));
        else
            onClick(player, stack, point.x, point.y);
        return ItemInteractionResult.SUCCESS;
    }

    protected void choose(Player player, int setting, int value) {
        if (value != settings[setting]) {
            settings[setting] = value;
            settingChanged(setting);
            markChanged();
            AllSoundEvents.SCROLL_VALUE.playOnServer(level, pos, 0.5f, 0.8f + 0.5f * value / choices[setting]);
        }
        player.displayClientMessage(describeSetting(setting), true);
    }

    protected Component describeSetting(int setting) {
        return Component.empty();
    }

    protected static void message(Player player, String key, ChatFormatting color, Object... args) {
        player.displayClientMessage(Component.translatable("switchgear." + key, args).withStyle(color), true);
    }

    @Override
    public void onInserted(ItemStack stack, Player player, InteractionHand hand, BlockHitResult hitResult) {
        List<Integer> values = stack.get(Switchgear.SETTINGS.get());
        if (values != null)
            applySettings(values.stream().mapToInt(Integer::intValue).toArray());
    }

    /** Settings of a new item. */
    protected int[] itemDefaults() {
        return defaults;
    }

    @Override
    public List<ItemStack> getDrops() {
        ItemStack stack = defaultDroppedStack();
        if (!Arrays.equals(settings, itemDefaults()))
            stack.set(Switchgear.SETTINGS.get(), IntStream.of(settings).boxed().toList());
        return withComb(List.of(stack));
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        return Component.translatable("switchgear.node." + nodeName(id));
    }

    @Override
    protected String nodeName(int id) {
        return nodeNames[id];
    }

    // ---- looks

    public abstract void draw(PanelVisuals visuals);

    public double animationTarget() {
        return 0;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void tickClient(ElectricalPanelBlockEntity be) {
        double target = animationTarget();
        if (Double.isNaN(animation))
            animation = target;
        prevAnimation = animation;
        animation += Mth.clamp(target - animation, -0.5, 0.5);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void render(ElectricalPanelBlockEntity be, float partialTicks, PoseStack ms,
                       MultiBufferSource buffer, int light, int overlay) {
        transformPose(ms, be);
        com.switchgear.client.CombClient.render(this, be.getBlockState(), ms, buffer, light);
        PanelDeviceClient.render(this, be.getBlockState(), partialTicks, ms, buffer, light);
    }

    /** Lines below the name. */
    protected abstract void describe(List<Component> tooltip);

    @Override
    @OnlyIn(Dist.CLIENT)
    public boolean addToGoggleTooltip(ElectricalPanelBlockEntity be, List<Component> tooltip, boolean isPlayerSneaking) {
        int start = tooltip.size();
        return describeAll(tooltip) && com.switchgear.GoggleText.shorten(tooltip, start, isPlayerSneaking);
    }

    @OnlyIn(Dist.CLIENT)
    private boolean describeAll(List<Component> tooltip) {
        addHeader(tooltip);
        describe(tooltip);
        if (feelsHeat())
            addLine(tooltip, "cabinet", Component.literal(Math.round(temperature) + " \u00b0C")
                    .withStyle(temperature > 70 ? ChatFormatting.RED : temperature > 50 ? ChatFormatting.YELLOW : ChatFormatting.AQUA));
        return true;
    }

    protected static void addState(List<Component> tooltip, String state, ChatFormatting color) {
        addLine(tooltip, "state", Component.translatable("switchgear.state." + state).withStyle(color));
    }

    protected static void addValue(List<Component> tooltip, String key, String value) {
        addLine(tooltip, key, Component.literal(value).withStyle(ChatFormatting.AQUA));
    }

    public static String number(double value) {
        return value == Math.rint(value) ? Long.toString(Math.round(value)) : String.format("%.1f", value);
    }
}