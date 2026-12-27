package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.elevator.ElevatorPulleyBlock;
import com.simibubi.create.content.contraptions.elevator.ElevatorPulleyBlockEntity;
import com.switchgear.Switchgear;
import com.switchgear.elevator.ElevatorControllerDevice;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldKind;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Arrays;
import java.util.Objects;

/** An elevator with its call stations and the controller in a panel. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class ElevatorShots {
    private static final BlockPos BATTERY = new BlockPos(5, -60, 1);
    private static final BlockPos PANEL = new BlockPos(3, -59, 0);
    private static final BlockPos PULLEY = new BlockPos(0, -50, 0);
    private static final int[] FLOORS = {-59, -55};
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"elevator".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 40 -> Shots.server(ElevatorShots::build);
            case 60 -> Shots.server(ElevatorShots::start);
            case 61 -> { mc.options.hideGui = true; Shots.look(-0.5, -59.7, -5.5, 0, -12); }
            case 125 -> Shots.shot("el_genis");
            // A real click on the upper button.
            case 126 -> Shots.look(-1.5, -56.1, -1.0, 0, 0);
            case 140 -> mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, (net.minecraft.world.phys.BlockHitResult) mc.hitResult);
            case 148 -> Shots.shot("el_kat");
            case 149 -> Shots.look(3.5, -60.1, -0.9, 0, 0);
            case 162 -> Shots.shot("el_kart");
            case 163 -> { mc.options.hideGui = false; mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)); }
            case 172 -> Shots.shot("el_esya");
            case 178 -> mc.stop();
            default -> { }
        }
    }

    private static void build(ServerLevel level) {
        level.setDayTime(6000);
        var player = level.players().getFirst();
        for (int x = -3; x <= 5; x++)
            for (int y = -60; y <= -52; y++)
                level.setBlockAndUpdate(new BlockPos(x, y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        var pulley = AllBlocks.ELEVATOR_PULLEY.getDefaultState();
        level.setBlockAndUpdate(PULLEY, pulley);
        Direction side = Direction.fromAxisAndDirection(((ElevatorPulleyBlock) pulley.getBlock()).getRotationAxis(pulley), Direction.AxisDirection.POSITIVE);
        level.setBlockAndUpdate(PULLEY.relative(side), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, side.getOpposite()));
        level.setBlockAndUpdate(new BlockPos(0, FLOORS[0], 0), AllBlocks.REDSTONE_CONTACT.getDefaultState().setValue(BlockStateProperties.FACING, Direction.WEST));
        for (int y : FLOORS) {
            level.setBlockAndUpdate(new BlockPos(-1, y, 0), AllBlocks.ELEVATOR_CONTACT.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
            level.setBlockAndUpdate(new BlockPos(-2, y, 0), Switchgear.FIELD.get(FieldKind.ELEVATOR_STATION).get().defaultBlockState().setValue(FieldBlock.FACING, Direction.NORTH));
        }
        level.setBlockAndUpdate(PANEL, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getAbilities().mayfly = player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.getInventory().setItem(9, Switchgear.DEVICES.get("elevator_controller").toStack());
        player.getInventory().setItem(10, new net.minecraft.world.item.ItemStack(Switchgear.FIELD.get(FieldKind.ELEVATOR_STATION).get()));
        Shots.insert(level, player, PANEL, Switchgear.DEVICES.get("elevator_controller").toStack(), 7);
        level.setBlockAndUpdate(BATTERY.north(), CEEBlocks.CREATIVE_BATTERY.getDefaultState());
    }

    private static void start(ServerLevel level) {
        BlockPos battery = BATTERY.north();
        DevicesSavedData.load(level).getDevice(battery, CreativeBatteryDevice.class).voltage = 24;
        InWorldNode plus = new InWorldNode(1, battery), minus = new InWorldNode(0, battery);
        var controller = (ElevatorControllerDevice) Arrays.stream(((ElectricalPanelBlockEntity) level.getBlockEntity(PANEL)).getAttachments()).filter(Objects::nonNull).findFirst().orElseThrow();
        Shots.connect(level, plus, controller.node(ElevatorControllerDevice.L));
        Shots.connect(level, minus, controller.node(ElevatorControllerDevice.M));
        for (int y : FLOORS) {
            Shots.connect(level, plus, new InWorldNode(0, new BlockPos(-2, y, 0)));
            Shots.connect(level, minus, new InWorldNode(1, new BlockPos(-2, y, 0)));
        }
        ((ElevatorPulleyBlockEntity) level.getBlockEntity(PULLEY)).clicked();
    }
}
