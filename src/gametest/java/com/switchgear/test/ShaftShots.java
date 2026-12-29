package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.elevator.ElevatorColumn;
import com.simibubi.create.content.contraptions.elevator.ElevatorContactBlock;
import com.simibubi.create.content.contraptions.elevator.ElevatorPulleyBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import com.switchgear.Switchgear;
import com.switchgear.drive.HeavyPulleyBlockEntity;
import com.switchgear.elevator.ElevatorControllerDevice;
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

/** A ride in a very long shaft, with an uneven motor. Writes down what the player sees and what the server says. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class ShaftShots {
    private static final BlockPos PULLEY = new BlockPos(0, 92, 0), PANEL = new BlockPos(3, -59, 0), BATTERY = new BlockPos(5, -60, 0);
    private static final int[] FLOORS = {-59, 86};
    private static int ticks = -1;
    private static volatile double[] server;
    private static double worst, torn, jump, last = Double.NaN, lastStep, away;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"shaft".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (ticks > 95)
            measure(mc);
        switch (ticks) {
            case 20 -> Shots.server(ShaftShots::build);
            case 45 -> Shots.server(ShaftShots::start);
            case 60 -> Shots.server(level -> ((HeavyPulleyBlockEntity) level.getBlockEntity(PULLEY)).clicked());
            case 80 -> Shots.server(level -> {
                var pulley = (HeavyPulleyBlockEntity) level.getBlockEntity(PULLEY);
                LogUtils.getLogger().info("[shaft] speed {} running {} car {} offset {} problem {} below {}", pulley.getSpeed(), pulley.running, pulley.movedContraption, pulley.offset,
                        pulley.getLastAssemblyException() == null ? null : pulley.getLastAssemblyException().component.getString(), level.getBlockState(new BlockPos(0, FLOORS[0], 0)));
                if (pulley.movedContraption == null)
                    throw new IllegalStateException("no car");
            });
            case 85 -> Shots.server(level -> {
                var player = level.players().getFirst();
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
                player.teleportTo(level, 0.5, -57.9, -1.5, 0, 10);
            });
            case 100 -> call(1);
            case 330 -> { report("up, even"); call(0); }
            case 560 -> { report("down, even"); call(1); }
            case 900 -> { report("up, uneven"); call(0); }
            case 1240 -> { report("down, uneven"); mc.stop(); }
            default -> { }
        }
        // Like a motor that is too weak: it slows down, stops for a moment and comes back.
        if (ticks >= 560 && ticks % 6 == 0) {
            int[] speeds = {256, 180, 60, 0, 0, 120, 256, 256, 30, 200};
            int speed = speeds[ticks / 6 % speeds.length];
            Shots.server(level -> speed(level, speed));
        }
        // Without power the controller lets go.
        if (ticks >= 560 && ticks % 70 == 0)
            Shots.server(level -> volts(level, 0));
        if (ticks >= 560 && ticks % 70 == 20)
            Shots.server(level -> volts(level, 24));
    }

    private static void measure(Minecraft mc) {
        Shots.server(level -> {
            if (level.getBlockEntity(PULLEY) instanceof HeavyPulleyBlockEntity pulley && pulley.movedContraption != null)
                server = new double[]{pulley.offset, pulley.movedContraption.getY(), pulley.getSpeed()};
        });
        double[] there = server;
        if (there == null || !(mc.level.getBlockEntity(PULLEY) instanceof HeavyPulleyBlockEntity here) || here.movedContraption == null)
            return;
        double y = here.movedContraption.getY(), step = Double.isNaN(last) ? 0 : y - last;
        worst = Math.max(worst, Math.abs(here.offset - there[0]));
        torn = Math.max(torn, Math.abs(PULLEY.getY() - 1 - here.offset - y));
        jump = Math.max(jump, Math.abs(step - lastStep));
        away = Math.max(away, Math.abs(mc.player.getY() - y - 1));
        if (ticks % 5 == 0)
            LogUtils.getLogger().info("[shaft] {} rpm {}/{} driven {} offset {}/{} car {}/{} step {} player {}", ticks, here.getSpeed(), there[2], here.isDriven(), here.offset, there[0], y, there[1], step, mc.player.getY());
        last = y;
        lastStep = step;
    }

    private static void report(String what) {
        LogUtils.getLogger().info("[shaft] === {}: apart {}, car off its rope {}, jump {}, player away {}", what, worst, torn, jump, away);
        worst = torn = jump = away = 0;
    }

    private static void call(int floor) {
        Shots.server(level -> {
            BlockPos pos = new BlockPos(-1, FLOORS[floor], 0);
            var state = level.getBlockState(pos);
            ((ElevatorContactBlock) state.getBlock()).callToContactAndUpdate(ElevatorColumn.get(level, ElevatorContactBlock.getColumnCoords(level, pos)), state, level, pos, false);
        });
    }

    private static Direction side() {
        var pulley = Switchgear.PULLEY.get().defaultBlockState();
        return Direction.fromAxisAndDirection(((ElevatorPulleyBlock) pulley.getBlock()).getRotationAxis(pulley), Direction.AxisDirection.POSITIVE);
    }

    private static void speed(ServerLevel level, int rpm) {
        if (level.getBlockEntity(PULLEY.relative(side())) instanceof CreativeMotorBlockEntity motor)
            ((ScrollValueBehaviour) BlockEntityBehaviour.get(motor, ScrollValueBehaviour.TYPE)).setValue(rpm);
    }

    private static void volts(ServerLevel level, double volts) {
        DevicesSavedData.load(level).getDevice(BATTERY, CreativeBatteryDevice.class).voltage = (float) volts;
    }

    private static void build(ServerLevel level) {
        level.setDayTime(6000);
        var player = level.players().getFirst();
        level.setBlockAndUpdate(PULLEY, Switchgear.PULLEY.get().defaultBlockState());
        level.setBlockAndUpdate(PULLEY.relative(side()), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, side().getOpposite()));
        level.setBlockAndUpdate(new BlockPos(0, FLOORS[0], 0), AllBlocks.REDSTONE_CONTACT.getDefaultState().setValue(BlockStateProperties.FACING, Direction.WEST));
        level.setBlockAndUpdate(new BlockPos(0, FLOORS[0], -1), Blocks.SLIME_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(0, FLOORS[0], -2), Blocks.OAK_PLANKS.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(1, FLOORS[0], -1), Blocks.OAK_PLANKS.defaultBlockState());
        for (int y : FLOORS)
            level.setBlockAndUpdate(new BlockPos(-1, y, 0), AllBlocks.ELEVATOR_CONTACT.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        level.setBlockAndUpdate(PANEL, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
        Shots.insert(level, player, PANEL, Switchgear.DEVICES.get("elevator_controller").toStack(), 7);
        level.setBlockAndUpdate(BATTERY, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
    }

    private static void start(ServerLevel level) {
        speed(level, 256);
        volts(level, 24);
        var controller = (ElevatorControllerDevice) Arrays.stream(((ElectricalPanelBlockEntity) level.getBlockEntity(PANEL)).getAttachments()).filter(Objects::nonNull).findFirst().orElseThrow();
        Shots.connect(level, new InWorldNode(1, BATTERY), controller.node(ElevatorControllerDevice.L));
        Shots.connect(level, new InWorldNode(0, BATTERY), controller.node(ElevatorControllerDevice.M));
    }
}