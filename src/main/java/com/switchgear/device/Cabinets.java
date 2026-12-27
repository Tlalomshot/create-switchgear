package com.switchgear.device;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.switchgear.PanoConfig;
import com.switchgear.door.DoorDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Temperature inside of the panels of a level. Touching panels share their air. The losses of the devices heat it,
 * the walls and the fans cool it, and closed doors keep the heat in.
 */
public class Cabinets {
    public static final float AMBIENT = 25;
    private static final int INTERVAL = 20;
    private static final int MAX_PANELS = 64;
    /** [W/K] per panel */
    private static final double OPEN_COOLING = 4;
    private static final double CLOSED_COOLING = 1.5;
    /** [J/K] per panel */
    private static final double HEAT_CAPACITY = 400;

    private static final Map<Level, Cabinets> LEVELS = new WeakHashMap<>();

    private final Map<BlockPos, Float> temperatures = new HashMap<>();
    /** Sums of loss and cooling since the last update. */
    private final Map<BlockPos, double[]> reports = new HashMap<>();
    private int ticks;

    /** From here on it smokes. */
    public static final float WARNING = 80;
    public static final float CRITICAL = 90;
    /** [s] above the critical temperature */
    public static final int COUNTDOWN = 10;
    private static final float EXPLOSION = 3;
    /** Seconds above the critical temperature, for every panel of a cabinet. */
    private final Map<BlockPos, Integer> critical = new HashMap<>();

    public static Cabinets of(Level level) {
        return LEVELS.computeIfAbsent(level, l -> new Cabinets());
    }

    /**
     * To be called by a device in every tick.
     *
     * @param panel   position of the panel
     * @param loss    [W] that turn into heat
     * @param cooling [W/K]
     */
    public void report(BlockPos panel, double loss, double cooling) {
        double[] sum = reports.computeIfAbsent(panel, p -> new double[2]);
        sum[0] += loss;
        sum[1] += cooling;
    }

    /** Highest voltages of the arcs since the last update. */
    private final Map<BlockPos, Double> arcs = new HashMap<>();

    /** To be called in every tick in which there is an arc between the terminals of a device. */
    public void arc(BlockPos panel, double watts, double volts) {
        report(panel, watts, 0);
        arcs.merge(panel, volts, Math::max);
    }

    public float temperature(BlockPos pos) {
        return temperatures.getOrDefault(pos, AMBIENT);
    }

    /** For tests and saved devices. */
    public void setTemperature(BlockPos pos, float temperature) {
        temperatures.put(pos, temperature);
    }

    public static void tick(ServerLevel level) {
        Cabinets cabinets = LEVELS.get(level);
        if (cabinets != null && ++cabinets.ticks % INTERVAL == 0)
            cabinets.update(level);
    }

    private void update(ServerLevel level) {
        DevicesSavedData devices = DevicesSavedData.load(level);
        Set<BlockPos> todo = new HashSet<>(reports.keySet());
        todo.addAll(temperatures.keySet());
        Map<BlockPos, Float> next = new HashMap<>();
        Map<BlockPos, Integer> nextCritical = new HashMap<>();
        List<BlockPos> explosions = new ArrayList<>();
        while (!todo.isEmpty()) {
            Set<BlockPos> cabinet = connected(devices, todo.iterator().next());
            todo.removeAll(cabinet);
            double loss = 0;
            double cooling = 0;
            double temperature = 0;
            int panels = 0;
            int seconds = 0;
            BlockPos hottest = null;
            double highestLoss = -1;
            for (BlockPos pos : cabinet) {
                ElectricalPanelDevice panel = devices.getDevice(pos, ElectricalPanelDevice.class);
                if (panel == null)
                    continue; // it was removed
                panels++;
                temperature += temperature(pos);
                seconds = Math.max(seconds, critical.getOrDefault(pos, 0));
                double own = reports.containsKey(pos) ? reports.get(pos)[0] : 0;
                if (own > highestLoss) {
                    highestLoss = own;
                    hottest = pos;
                }
                cooling += isClosed(devices, panel) ? CLOSED_COOLING : OPEN_COOLING;
                double[] report = reports.get(pos);
                if (report != null) {
                    loss += report[0] / INTERVAL;
                    cooling += report[1] / INTERVAL;
                }
            }
            if (panels == 0)
                continue;
            temperature /= panels;
            // Exact solution, which stays stable with strong fans.
            double target = AMBIENT + loss / cooling;
            temperature = target + (temperature - target) * Math.exp(-cooling * INTERVAL / 20d / (HEAT_CAPACITY * panels));
            spark(level, cabinet, temperature < WARNING);
            if (temperature >= WARNING && PanoConfig.CABINET_EXPLOSIONS.get() && level.isLoaded(hottest)) {
                seconds = temperature >= CRITICAL ? seconds + 1 : 0;
                if (seconds > COUNTDOWN) {
                    explosions.add(hottest);
                    continue; // what is left starts cold
                }
                warn(level, hottest, seconds);
                if (seconds > 0)
                    for (BlockPos pos : cabinet)
                        nextCritical.put(pos, seconds);
            }
            if (temperature > AMBIENT + 0.1)
                for (BlockPos pos : cabinet)
                    next.put(pos, (float) temperature);
        }
        temperatures.clear();
        temperatures.putAll(next);
        reports.clear();
        arcs.clear();
        critical.clear();
        critical.putAll(nextCritical);
        for (BlockPos pos : explosions)
            level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, EXPLOSION, Level.ExplosionInteraction.BLOCK);
    }

    private void spark(ServerLevel level, Set<BlockPos> cabinet, boolean message) {
        double volts = 0;
        BlockPos last = null;
        for (BlockPos pos : cabinet) {
            if (!arcs.containsKey(pos) || !level.isLoaded(pos))
                continue;
            volts = Math.max(volts, arcs.get(pos));
            last = pos;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.15);
        }
        if (last == null)
            return;
        CEESoundEvents.playOnServer(level, last, CEESoundEvents.SHORT_ARC.get(), 0.8f, 1.1f);
        for (ServerPlayer player : level.players())
            if (message && player.distanceToSqr(Vec3.atCenterOf(last)) < 16 * 16)
                player.displayClientMessage(Component.translatable("switchgear.cabinet.arcing", Math.round(volts)).withStyle(ChatFormatting.RED), true);
    }

    private static void warn(ServerLevel level, BlockPos pos, int seconds) {
        Vec3 middle = Vec3.atCenterOf(pos);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, middle.x, middle.y + 0.4, middle.z, seconds > 0 ? 14 : 4, 0.4, 0.3, 0.4, 0.02);
        if (seconds > 0)
            level.sendParticles(ParticleTypes.FLAME, middle.x, middle.y, middle.z, 8, 0.45, 0.4, 0.45, 0.01);
        level.playSound(null, pos, seconds > 0 ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, seconds > 0 ? 0.8f : 0.6f, 0.7f + seconds * 0.08f);
        // Nobody is told how many seconds are left. The flames have to be enough.
        if (seconds > 0)
            return;
        Component message = Component.translatable("switchgear.cabinet.hot").withStyle(ChatFormatting.GOLD);
        for (ServerPlayer player : level.players())
            if (player.distanceToSqr(middle) < 16 * 16)
                player.displayClientMessage(message, true);
    }

    /** All panels that touch each other. */
    public static Set<BlockPos> connected(DevicesSavedData devices, BlockPos start) {
        Set<BlockPos> found = new HashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        found.add(start);
        open.add(start);
        while (!open.isEmpty() && found.size() < MAX_PANELS) {
            BlockPos pos = open.poll();
            for (Direction direction : Direction.values()) {
                BlockPos neighbour = pos.relative(direction);
                if (!found.contains(neighbour) && devices.getDevice(neighbour) instanceof ElectricalPanelDevice) {
                    found.add(neighbour);
                    open.add(neighbour);
                }
            }
        }
        return found;
    }

    private static boolean isClosed(DevicesSavedData devices, ElectricalPanelDevice panel) {
        for (PanelAttachment attachment : panel.attachments)
            if (attachment != null)
                return devices.getDevice(attachment.pos.relative(attachment.panelFacing)) instanceof DoorDevice door && !door.open;
        return false;
    }
}