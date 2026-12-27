package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.FuseBaseDevice;
import com.switchgear.device.InverterDevice;
import com.switchgear.device.PanelDevice;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.switchgear.plc.PlcDevice;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;

/** Builds a wall with every device and two motors, takes screenshots and closes the game. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class Shots {
    private static final int COLUMNS = 10;
    private static final BlockPos TOP_LEFT = new BlockPos(3, -57, 0);
    private static final BlockPos BATTERY = new BlockPos(-8, -60, 0);
    private static final BlockPos BIG = new BlockPos(-11, -60, 0);
    private static final BlockPos SMALL = new BlockPos(-14, -60, 0);
    private static boolean creating;
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"panels".equals(System.getProperty("switchgear.shots")))
            return;
        Minecraft mc = Minecraft.getInstance();
        if (!ready())
            return;
        ticks++;
        switch (ticks) {
            case 40 -> server(Shots::build);
            case 60 -> server(Shots::wire);
            case 70 -> { mc.options.hideGui = true; look(1, -58.6, -2.7, 0, 0); }
            case 120 -> server(level -> ((InverterDevice) device(level, "inverter")).started = true);
            case 200 -> shot("1_pano");
            case 201 -> { mc.options.hideGui = false; look(x("inverter") + 0.5, y("inverter") - 1.1, -1.4, 0, 0); }
            case 230 -> shot("2_surucu");
            case 231 -> look(x("plc") + 0.5, y("plc") - 1.1, -1.4, 0, 0);
            case 260 -> shot("3_plc");
            case 261 -> look(-8.5, -60, -2.6, 0, 25);
            case 300 -> shot("4_trifaze");
            case 301 -> look(-11.5, -60, -2.6, 0, 25);
            case 330 -> shot("5_monofaze");
            case 331 -> { mc.options.hideGui = true; look(-6.5, -60, -4, 30, 12); }
            case 360 -> shot("6_motorlar");
            case 361 -> { mc.options.hideGui = false; openPlc(); }
            case 375 -> shot("7_program");
            case 385 -> mc.stop();
            default -> { }
        }
    }

    /** Creates a world from the title screen. @return whether the player is in it */
    static boolean ready() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null)
            return mc.player != null && mc.getSingleplayerServer() != null;
        if (!creating && mc.screen instanceof TitleScreen) {
            creating = true;
            LevelSettings settings = new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                    new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("shots" + System.currentTimeMillis(), settings,
                    new WorldOptions(1, false, false),
                    r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                    mc.screen);
        }
        return false;
    }

    private static List<String> ids() {
        return new ArrayList<>(Switchgear.DEVICES.keySet());
    }

    private static BlockPos place(String id) {
        int i = ids().indexOf(id);
        return TOP_LEFT.offset(-(i % COLUMNS), -(i / COLUMNS), 0);
    }

    private static double x(String id) {
        return place(id).getX();
    }

    private static double y(String id) {
        return place(id).getY();
    }

    private static void openPlc() {
        Minecraft mc = Minecraft.getInstance();
        BlockPos pos = place("plc");
        var be = (com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity) mc.level.getBlockEntity(pos);
        com.switchgear.client.PlcScreen.open((PlcDevice) be.getAttachments()[ElectricalPanelSlot.FULL_SLOT.ordinal()]);
    }

    static void look(double x, double y, double z, float yaw, float pitch) {
        server(level -> {
            ServerPlayer player = level.players().getFirst();
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.teleportTo(level, x, y, z, yaw, pitch);
        });
    }

    static void server(java.util.function.Consumer<ServerLevel> action) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> action.accept(server.overworld()));
    }

    static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), c -> { });
    }

    static void insert(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack stack, double x) {
        level.getBlockState(pos).useItemOn(stack, level, player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atLowerCornerOf(pos).add(x / 16, 0.5, 11 / 16d), Direction.NORTH, pos, false));
    }

    private static PanelDevice device(ServerLevel level, String id) {
        return (PanelDevice) java.util.Arrays.stream(DevicesSavedData.load(level).getDevice(place(id), ElectricalPanelDevice.class).attachments).filter(java.util.Objects::nonNull).findFirst().orElseThrow();
    }

    private static void build(ServerLevel level) {
        ServerPlayer player = level.players().getFirst();
        level.setDayTime(6000);
        player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
        for (int x = -7; x <= 4; x++)
            for (int y = 0; y < 5; y++)
                level.setBlockAndUpdate(new BlockPos(x, -60 + y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        for (String id : ids()) {
            BlockPos pos = place(id);
            level.setBlockAndUpdate(pos, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            insert(level, player, pos, Switchgear.DEVICES.get(id).toStack(), 7);
        }
        FuseBaseDevice fuses = (FuseBaseDevice) device(level, "fuse_base");
        fuses.links[0] = 63;
        fuses.links[1] = 100;
        fuses.links[2] = 160;
        fuses.blown[1] = true;
        fuses.sendData();
        int[] shown = {0, 2, 3, 7, 8, 10, 11, 16};
        for (int i : shown)
            player.getInventory().add(Switchgear.DEVICES.get(ids().get(i)).toStack());
        player.getInventory().add(Switchgear.MOTORS.get(MotorKind.THREE_PHASE).toStack());

        level.setBlockAndUpdate(BATTERY, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
        level.setBlockAndUpdate(BIG, Switchgear.MOTORS.get(MotorKind.THREE_PHASE).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.WEST));
        level.setBlockAndUpdate(BIG.west(), AllBlocks.SHAFT.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.X));
        level.setBlockAndUpdate(SMALL, Switchgear.MOTORS.get(MotorKind.SINGLE_PHASE).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.WEST));
        level.setBlockAndUpdate(SMALL.west(), AllBlocks.COGWHEEL.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.X));
    }

    static void connect(ServerLevel level, InWorldNode a, InWorldNode b) {
        InfrastructureSavedData.load(level).connect(a, b, CEEWireTypes.COPPER.get());
    }

    private static void wire(ServerLevel level) {
        DevicesSavedData.load(level).getDevice(BATTERY, CreativeBatteryDevice.class).voltage = 230;
        InWorldNode plus = new InWorldNode(1, BATTERY);
        InWorldNode minus = new InWorldNode(0, BATTERY);
        PanelDevice inverter = device(level, "inverter");
        connect(level, plus, inverter.node(3));
        connect(level, minus, inverter.node(2));
        for (int i = 0; i < 3; i++)
            connect(level, inverter.node(InverterDevice.LOAD[i]), new InWorldNode(i, BIG));
        connect(level, plus, new InWorldNode(0, SMALL));
        connect(level, minus, new InWorldNode(1, SMALL));
        PanelDevice plc = device(level, "plc");
        connect(level, plus, plc.node(PlcDevice.L));
        connect(level, minus, plc.node(PlcDevice.M));
        connect(level, plus, plc.node(PlcDevice.INPUTS[0]));
        PanelDevice timer = device(level, "time_relay");
        connect(level, plus, timer.node(0));
        connect(level, minus, timer.node(4));
        PanelDevice lamps = device(level, "phase_lamps");
        for (int i = 1; i < 4; i++)
            connect(level, plus, lamps.node(i));
        connect(level, minus, lamps.node(0));
    }
}