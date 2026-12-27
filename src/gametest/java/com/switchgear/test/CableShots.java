package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.cable.CableEntryDevice;
import com.switchgear.cable.PanoWires;
import com.switchgear.device.InverterDevice;
import com.switchgear.device.PanelDevice;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketDevice;
import com.switchgear.socket.SocketKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.AllItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Two cabinets with one cable between them, two sockets and two plugged in motors. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class CableShots {
    private static final BlockPos INVERTER = new BlockPos(4, -59, 0);
    private static final BlockPos ENTRY_A = new BlockPos(3, -59, 0);
    private static final BlockPos ENTRY_B = new BlockPos(-2, -59, 0);
    private static final BlockPos BIG = new BlockPos(-4, -59, 0);
    private static final BlockPos SMALL = new BlockPos(-6, -59, 0);
    private static final BlockPos BATTERY = new BlockPos(6, -60, 0);
    private static final BlockPos MOTOR_A = new BlockPos(-4, -60, -3);
    private static final BlockPos MOTOR_B = new BlockPos(-6, -60, -3);
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"cables".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 40 -> Shots.server(CableShots::build);
            case 60 -> Shots.server(CableShots::wire);
            case 70 -> { mc.options.hideGui = true; Shots.look(0.5, -59.3, -4.2, 0, 8); }
            case 200 -> Shots.shot("1_kablo");
            case 201 -> Shots.look(-1.6, -59.0, -4.6, 42, 18);
            case 230 -> Shots.shot("2_prizler");
            case 231 -> { mc.options.hideGui = false; Shots.look(BIG.getX() + 0.5, -60.1, -1.6, 0, 0); }
            case 260 -> Shots.shot("3_priz_gozluk");
            case 261 -> Shots.look(ENTRY_B.getX() + 0.5, -60.0, -1.6, 0, 0);
            case 290 -> Shots.shot("4_giris");
            case 300 -> mc.stop();
            default -> { }
        }
    }

    private static PanelDevice device(ServerLevel level, BlockPos pos) {
        return (PanelDevice) java.util.Arrays.stream(DevicesSavedData.load(level).getDevice(pos, ElectricalPanelDevice.class).attachments).filter(java.util.Objects::nonNull).findFirst().orElseThrow();
    }

    private static void build(ServerLevel level) {
        ServerPlayer player = level.players().getFirst();
        level.setDayTime(6000);
        player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
        for (int x = -7; x <= 5; x++)
            for (int y = -60; y <= -58; y++)
                level.setBlockAndUpdate(new BlockPos(x, y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        for (BlockPos pos : new BlockPos[]{INVERTER, ENTRY_A, ENTRY_B}) {
            level.setBlockAndUpdate(pos, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            Shots.insert(level, player, pos, Switchgear.DEVICES.get(pos == INVERTER ? "inverter" : "cable_entry").toStack(), 8);
        }
        level.setBlockAndUpdate(BIG, Switchgear.SOCKETS.get(SocketKind.THREE_PHASE).get().defaultBlockState().setValue(SocketBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(SMALL, Switchgear.SOCKETS.get(SocketKind.SINGLE_PHASE).get().defaultBlockState().setValue(SocketBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(MOTOR_A, Switchgear.MOTORS.get(MotorKind.KW_10).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(MOTOR_B, Switchgear.MOTORS.get(MotorKind.SINGLE_1_5).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(BATTERY, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
    }

    private static void wire(ServerLevel level) {
        DevicesSavedData.load(level).getDevice(BATTERY, CreativeBatteryDevice.class).voltage = 230;
        InWorldNode plus = new InWorldNode(1, BATTERY);
        InWorldNode minus = new InWorldNode(0, BATTERY);
        InverterDevice inverter = (InverterDevice) device(level, INVERTER);
        CableEntryDevice a = (CableEntryDevice) device(level, ENTRY_A);
        CableEntryDevice b = (CableEntryDevice) device(level, ENTRY_B);
        Shots.connect(level, plus, inverter.node(3));
        Shots.connect(level, minus, inverter.node(2));
        for (int i = 0; i < 3; i++)
            Shots.connect(level, inverter.node(InverterDevice.LOAD[i]), a.node(CableEntryDevice.CORE_NODES[i]));
        InfrastructureSavedData wires = InfrastructureSavedData.load(level);
        wires.connect(a.cableNode(), b.cableNode(), PanoWires.FIVE_CORE.get());
        wires.connect(b.cableNode(), new InWorldNode(SocketDevice.CABLE, BIG), PanoWires.FIVE_CORE.get());
        Shots.connect(level, plus, new InWorldNode(0, SMALL));
        Shots.connect(level, minus, new InWorldNode(3, SMALL));
        inverter.started = true;
        plug(level, SocketKind.THREE_PHASE, MOTOR_A, BIG);
        plug(level, SocketKind.SINGLE_PHASE, MOTOR_B, SMALL);
    }

    private static void plug(ServerLevel level, SocketKind kind, BlockPos machine, BlockPos socket) {
        ServerPlayer player = level.players().getFirst();
        ItemStack plug = Switchgear.PLUGS.get(kind).toStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, plug);
        plug.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(machine), Direction.UP, machine, false)));
        level.getBlockState(socket).useItemOn(plug, level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(socket), Direction.NORTH, socket, false));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }
}