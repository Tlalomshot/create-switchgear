package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.cable.CableEntryDevice;
import com.switchgear.cable.PanoWires;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorDevice;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketDevice;
import com.switchgear.socket.SocketKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.client.WireRenderer;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/** Measures frames and ticks while the cabinet of a copied world opens, and breaks a socket with a cable. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class DiagShots {
    private static final String WORLD = System.getProperty("switchgear.world", "kopya");
    private static int ticks = -1;
    private static boolean opening;
    private static long lastFrame;
    private static long tickStart;
    private static final List<Double> frames = new ArrayList<>();
    private static final List<Double> serverTicks = new ArrayList<>();
    private static BlockPos door;
    private static BlockPos socket;

    private static boolean off() {
        return !"diag".equals(System.getProperty("switchgear.shots"));
    }

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Post event) {
        if (off()) return;
        long now = System.nanoTime();
        if (lastFrame != 0) frames.add((now - lastFrame) / 1e6);
        lastFrame = now;
    }

    @SubscribeEvent
    public static void before(ServerTickEvent.Pre event) { tickStart = System.nanoTime(); }

    @SubscribeEvent
    public static void after(ServerTickEvent.Post event) {
        if (off()) return;
        synchronized (serverTicks) { serverTicks.add((System.nanoTime() - tickStart) / 1e6); }
    }

    private static String stats(List<Double> values) {
        double sum = 0, max = 0;
        for (double v : values) { sum += v; max = Math.max(max, v); }
        List<Double> sorted = values.stream().sorted().toList();
        return values.isEmpty() ? "-" : String.format("n %d avg %.2f p95 %.2f max %.2f ms", values.size(), sum / values.size(), sorted.get((int) (sorted.size() * 0.95)), max);
    }

    private static void report(String what) {
        synchronized (serverTicks) {
            LogUtils.getLogger().info("[diag] {}: frames {} | server {}", what, stats(frames), stats(serverTicks));
            serverTicks.clear();
        }
        frames.clear();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (off()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            if (!opening && mc.screen instanceof TitleScreen) {
                opening = true;
                mc.options.enableVsync().set(false);
                mc.options.framerateLimit().set(260);
                mc.createWorldOpenFlows().openWorld(WORLD, () -> { });
            } else if (opening && mc.screen != null && ticks++ % 40 == 0)
                LogUtils.getLogger().info("[diag] screen {}", mc.screen);
            return;
        }
        if (mc.player == null || mc.getSingleplayerServer() == null) return;
        if (door == null && ticks < 1000) ticks = 1000;
        if (holding && door != null) {
            boolean open = mc.level.getBlockState(door).getValue(DoorBlock.OPEN);
            if (open != wasOpen) toggles++;
            wasOpen = open;
        }
        switch (++ticks - 1000) {
            case 20 -> Shots.server(DiagShots::find);
            case 30 -> Shots.server(DiagShots::fill);
            case 50 -> Shots.server(DiagShots::energize);
            case 60 -> Shots.server(DiagShots::fixtures);
            case 80 -> Shots.look(door.getX() + 0.5, door.getY() - 1.6, door.getZ() + 7, 180, 0);
            case 95 -> report("warm up");
            case 120 -> { report("closed"); Shots.server(level -> level.getBlockState(door).useItemOn(net.minecraft.world.item.ItemStack.EMPTY, level, level.players().getFirst(),
                    net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(door.getCenter().add(0.4, 0.4, 0.3), Direction.SOUTH, door, false))); }
            case 122, 123, 124, 125, 126, 128 -> Shots.shot("a" + (ticks - 1120));
            case 140 -> { report("opening"); WireRenderer.addConnection(new com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection(new InWorldNode(5, door.offset(9, 0, 3)), new InWorldNode(5, door.offset(9, 0, 6))),
                    com.george_vi.electroenergetics.simulation.infrastructure.WireData.ofNoLength(PanoWires.FIVE_CORE.get())); }
            case 150 -> LogUtils.getLogger().info("[diag] ghost cables: {}", ghosts());
            case 230 -> { LogUtils.getLogger().info("[diag] ghost cables after 4 s: {}", ghosts()); mc.stop(); }            default -> { }
        }
    }

    private static void find(ServerLevel level) {
        DevicesSavedData devices = DevicesSavedData.load(level);
        double x = 0, y = 0;
        int n = 0;
        for (var device : devices.getDevices())
            if (device instanceof DoorDevice d) {
                door = d.pos;
                n++;
            }
        LogUtils.getLogger().info("[diag] {} doors, one at {}, {} devices", n, door, devices.getDevices().size());
        var state = level.getBlockState(door);
        Direction front = state.getValue(DoorBlock.FACING);
        if (state.getValue(DoorBlock.OPEN)) DoorBlock.toggle(level, door, state);
        BlockPos eye = door.relative(front, 6);
        Shots.look(eye.getX() + 0.5, Math.max(-60, door.getY() - 1), eye.getZ() + 0.5, front.getOpposite().toYRot(), 0);
    }

    private static final List<BlockPos> panels = new ArrayList<>();
    private static final BlockPos[] SOURCES = {new BlockPos(14, -60, 6), new BlockPos(15, -60, 6), new BlockPos(16, -60, 6)};

    /** A cabinet full of devices, all fed by three batteries. */
    private static void fill(ServerLevel level) {
        var player = level.players().getFirst();
        List<net.minecraft.world.item.ItemStack> items = new ArrayList<>();
        Switchgear.CONTACTORS.values().forEach(i -> items.add(i.toStack()));
        Switchgear.RCDS.values().forEach(i -> items.add(i.toStack()));
        items.add(Switchgear.THERMAL_RELAY.toStack());
        for (String id : new String[]{"breaker_3p", "mccb", "terminal_block", "phase_lamps", "inverter", "plc", "soft_starter", "time_relay", "phase_relay", "aux_relay_220v"})
            items.add(Switchgear.DEVICES.get(id).toStack());
        for (var device : DevicesSavedData.load(level).getDevices())
            if (device instanceof ElectricalPanelDevice panel && level.getBlockState(panel.pos).getBlock() instanceof ElectricalPanelBlock)
                panels.add(panel.pos);
        for (int i = 0; i < panels.size(); i++) {
            BlockPos pos = panels.get(i);
            Direction facing = level.getBlockState(pos).getValue(ElectricalPanelBlock.FACING);
            var at = pos.getCenter().add(facing.getStepX() * -0.2 + facing.getStepZ() * 0.05, 0, facing.getStepZ() * -0.2 + facing.getStepX() * 0.05);
            level.getBlockState(pos).useItemOn(items.get(i % items.size()).copy(), level, player, net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(at, facing, pos, false));
        }
        for (BlockPos source : SOURCES) level.setBlockAndUpdate(source, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
    }

    private static void energize(ServerLevel level) {
        DevicesSavedData devices = DevicesSavedData.load(level);
        var wires = InfrastructureSavedData.load(level);
        InWorldNode[] feed = new InWorldNode[4];
        for (int i = 0; i < 3; i++) {
            var battery = devices.getDevice(SOURCES[i], com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice.class);
            battery.voltage = 325;
            battery.acFrequency = 1;
            battery.phaseOffset = -120 * i;
            feed[i + 1] = new InWorldNode(1, SOURCES[i]);
            if (i > 0) Shots.connect(level, new InWorldNode(0, SOURCES[0]), new InWorldNode(0, SOURCES[i]));
        }
        feed[0] = new InWorldNode(0, SOURCES[0]);
        int count = 0;
        for (BlockPos pos : panels) {
            var state = level.getBlockState(pos);
            ((com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock<?>) state.getBlock()).ensureNodesExist(level, pos, state);
            for (var a : devices.getDevice(pos, ElectricalPanelDevice.class).attachments)
                if (a instanceof com.switchgear.ThreePoleAttachment) {
                    int half = a.nodes.length / 2;
                    for (int i = 0; i < half; i++) {
                        Shots.connect(level, feed[half == 3 ? i + 1 : i], a.nodes[i]);
                        count++;
                    }
                    if (a instanceof com.switchgear.device.BreakerDevice b) b.closed = true;
                }
        }
        LogUtils.getLogger().info("[diag] {} panels, {} wires, {} nodes", panels.size(), count, wires.getNodes().size());
    }

    private static void toggle(ServerLevel level) {
        long start = System.nanoTime();
        DoorBlock.toggle(level, door, level.getBlockState(door));
        LogUtils.getLogger().info("[diag] toggle itself {} ms", (System.nanoTime() - start) / 1e6);
    }

    private static int offset;
    private static boolean holding;
    private static int toggles;
    private static boolean wasOpen = true;

    private static long ghosts() {
        return WireRenderer.getAllConnections().stream().filter(w -> w.getSecond().wireType() == PanoWires.FIVE_CORE.get()).count();
    }

    private static BlockPos base() { return new BlockPos(40, -55 + offset, 40); }

    private static void gameMode(ServerLevel level, GameType type) {
        var player = level.players().getFirst();
        player.setGameMode(type);
        player.getAbilities().mayfly = player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }

    /** What the right mouse button does, from as near as people stand. */
    private static void click(Minecraft mc) {
        var hit = mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b ? b : null;
        LogUtils.getLogger().info("[diag] looking at {}", hit == null ? null : mc.level.getBlockState(hit.getBlockPos()));
        if (hit != null) mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
    }

    /** Switches, lamps and fans on the doors, all with wires. */
    private static void fixtures(ServerLevel level) {
        DevicesSavedData devices = DevicesSavedData.load(level);
        InWorldNode plus = new InWorldNode(1, SOURCES[0]), minus = new InWorldNode(0, SOURCES[0]);
        int i = 0;
        for (var device : devices.getDevices())
            if (device instanceof DoorDevice d && level.getBlockState(d.pos).getBlock() instanceof DoorBlock block) {
                if (i++ % 2 == 0) { d.state.hasLed = d.state.hasSwitch = d.state.switchOn = true; d.state.ledVoltage = 5; }
                else d.state.fan = com.switchgear.door.FanKind.AC_230;
                block.ensureNodesExist(level, d.pos, level.getBlockState(d.pos));
                ((com.switchgear.door.DoorBlockEntity) level.getBlockEntity(d.pos)).sendData();
                if (d.state.fan != null) {
                    Shots.connect(level, plus, new InWorldNode(4, d.pos));
                    Shots.connect(level, minus, new InWorldNode(5, d.pos));
                } else {
                    Shots.connect(level, plus, new InWorldNode(0, d.pos));
                    Shots.connect(level, new InWorldNode(1, d.pos), new InWorldNode(2, d.pos));
                    Shots.connect(level, minus, new InWorldNode(3, d.pos));
                }
                door = d.pos;
            }
        var state = level.getBlockState(door);
        Direction front = state.getValue(DoorBlock.FACING);
        gameMode(level, GameType.CREATIVE);
        level.players().getFirst().getInventory().setItem(8, net.minecraft.world.item.ItemStack.EMPTY);
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().player.getInventory().selected = 8);
        BlockPos eye = door.relative(front, 2);
        // Next to the lamp and the switch.
        Shots.look(eye.getX() + 0.9, door.getY() + 0.5 - 1.62, eye.getZ() + 0.5, front.getOpposite().toYRot(), 0);
    }

    private static void buildCable(ServerLevel level, int up) {
        offset = up;
        var player = level.players().getFirst();
        gameMode(level, GameType.CREATIVE);
        for (int x = -3; x <= 3; x++) level.setBlockAndUpdate(base().offset(x, 0, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        BlockPos panel = base().offset(2, 0, 0);
        socket = base().offset(-2, 0, 0);
        level.setBlockAndUpdate(panel, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
        Shots.insert(level, player, panel, Switchgear.DEVICES.get("cable_entry").toStack(), 7);
        level.setBlockAndUpdate(socket, Switchgear.SOCKETS.get(SocketKind.THREE_PHASE).get().defaultBlockState().setValue(SocketBlock.FACING, Direction.NORTH));
        Shots.look(base().getX() + 0.5, base().getY() - 1.2, base().getZ() - 3, 0, 0);
    }

    private static void wireCable(ServerLevel level, boolean plug) {
        if (plug) {
            BlockPos motor = base().offset(-2, -1, -2);
            level.setBlockAndUpdate(motor, Switchgear.MOTORS.get(com.switchgear.motor.MotorKind.KW_5).get().defaultBlockState());
            var player = level.players().getFirst();
            var stack = Switchgear.PLUGS.get(SocketKind.THREE_PHASE).toStack();
            var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
            stack.useOn(new net.minecraft.world.item.context.UseOnContext(level, player, hand, stack, new net.minecraft.world.phys.BlockHitResult(motor.getCenter(), Direction.UP, motor, false)));
            level.getBlockState(socket).useItemOn(stack, level, player, hand, new net.minecraft.world.phys.BlockHitResult(socket.getCenter(), Direction.NORTH, socket, false));
        }
        for (var attachment : DevicesSavedData.load(level).getDevice(base().offset(2, 0, 0), ElectricalPanelDevice.class).attachments)
            if (attachment instanceof CableEntryDevice entry)
                InfrastructureSavedData.load(level).connect(entry.cableNode(), new InWorldNode(SocketDevice.CABLE, socket), PanoWires.FIVE_CORE.get());
    }

    private static void wires(String when) {
        LogUtils.getLogger().info("[diag] {}: client {}", when, WireRenderer.getAllConnections().stream()
                .filter(w -> w.getSecond().wireType() == PanoWires.FIVE_CORE.get() || w.getSecond().wireType() == PanoWires.CORD.get()).map(w -> w.getFirst().toString()).toList());
        Shots.server(level -> LogUtils.getLogger().info("[diag] {}: server socket {} block {}", when,
                InfrastructureSavedData.load(level).getNodesAt(socket) == null ? "none" : InfrastructureSavedData.load(level).getNodesAt(socket).size(), level.getBlockState(socket)));
    }
}
