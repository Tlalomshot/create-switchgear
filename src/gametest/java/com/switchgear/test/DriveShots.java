package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.drive.ElectricClutchBlock;
import com.switchgear.drive.ElectricValveBlock;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Servos, pumps on motors, clutch, valve and a standing cabinet. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class DriveShots {
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"drive".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 40 -> Shots.server(DriveShots::build);
            case 50 -> { mc.options.hideGui = true; }
            // Every design from the front and from behind.
            case 60 -> Shots.look(1.35, -59.35, -1.05, 38, 32);
            case 72 -> Shots.shot("sv_a");
            case 73 -> Shots.look(5.35, -59.35, -1.05, 38, 32);
            case 85 -> Shots.shot("sv_b");
            case 86 -> Shots.look(9.35, -59.35, -1.05, 38, 32);
            case 98 -> Shots.shot("sv_c");
            case 99 -> Shots.look(13.35, -59.35, -1.05, 38, 32);
            case 111 -> Shots.shot("sv_d");
            case 112 -> Shots.look(-7.6, -58.9, -2.4, -30, 32);
            case 124 -> Shots.shot("dr_pompa");
            case 125 -> Shots.look(-13.5, -59.0, -2.8, 0, 28);
            case 137 -> Shots.shot("dr_vana");
            case 138 -> Shots.look(-20.5, -58.4, -5.2, 12, 12);
            case 150 -> Shots.shot("dr_pano");
            case 151 -> {
                Shots.look(-10.9, -58.9, -1.3, 35, 40);
                BlockPos clutch = new BlockPos(-12, -60, 0);
                mc.level.setBlock(clutch, mc.level.getBlockState(clutch).setValue(ElectricClutchBlock.POWERED, true), 8);
            }
            case 163 -> Shots.shot("dr_kavrama");
            case 164 -> Shots.look(-4.6, -58.9, -1.7, 38, 38);
            case 176 -> Shots.shot("dr_pompa2");
            // What the goggles show, short and while sneaking.
            case 177 -> {
                mc.options.hideGui = false;
                Shots.server(level -> level.players().getFirst().setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, com.simibubi.create.AllItems.GOGGLES.asStack()));
                Shots.look(-5.5, -60, 4.6, 180, 20);
            }
            case 215 -> Shots.shot("gz_kisa");
            case 216 -> mc.options.keyShift.setDown(true);
            case 235 -> Shots.shot("gz_uzun");
            case 236 -> { mc.options.keyShift.setDown(false); mc.options.hideGui = true; Shots.look(3.2, -59.2, 9.2, 200, 26); }
            case 255 -> Shots.shot("dr_690");
            case 256 -> mc.stop();
            default -> { }
        }
    }

    private static void build(ServerLevel level) {
        level.setDayTime(6000);
        for (int x = -26; x <= 16; x++)
            for (int z = -5; z <= 6; z++)
                level.setBlockAndUpdate(new BlockPos(x, -61, z), Blocks.SMOOTH_STONE.defaultBlockState());
        for (int i = 0; i < 4; i++) {
            BlockPos pos = new BlockPos(i * 4, -60, 0);
            var servo = Switchgear.SERVOS.get(com.switchgear.servo.ServoKind.values()[i % 2]).get().defaultBlockState();
            level.setBlockAndUpdate(pos, servo.setValue(com.switchgear.servo.ServoBlock.FACING, i < 2 ? Direction.NORTH : Direction.UP));
            level.setBlockAndUpdate(pos.offset(-1, 0, 1), servo.setValue(com.switchgear.servo.ServoBlock.FACING, Direction.SOUTH));
        }
        MotorKind[] red = {MotorKind.HV_55, MotorKind.HV_75, MotorKind.HV_90};
        for (int i = 0; i < 3; i++) {
            BlockPos at = new BlockPos(2 + 3 * i, -60, 4);
            level.setBlockAndUpdate(at, Switchgear.MOTORS.get(red[i]).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.SOUTH));
            level.setBlockAndUpdate(at.south(), Switchgear.REDUCER.get().defaultBlockState().setValue(com.switchgear.drive.ReducerBlock.FACING, Direction.SOUTH));
            level.setBlockAndUpdate(at.south(2), AllBlocks.SHAFT.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
        }
        MotorKind[] kinds = {MotorKind.KW_3, MotorKind.KW_10, MotorKind.KW_30, MotorKind.SINGLE_1_5};
        for (int i = 0; i < 4; i++) {
            BlockPos motor = new BlockPos(-4 - i * 2, -60, 1);
            level.setBlockAndUpdate(motor, Switchgear.MOTORS.get(kinds[i]).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
            level.setBlockAndUpdate(motor.north(), net.minecraft.world.level.block.Block.updateFromNeighbourShapes(Switchgear.PUMPS.get(com.switchgear.drive.PumpKind.values()[new int[]{0, 1, 2, 0}[i]]).get().defaultBlockState(), level, motor.north()));
        }
        for (int i = 0; i < 2; i++) {
            BlockPos clutch = new BlockPos(-12 - i, -60, 0);
            level.setBlockAndUpdate(clutch, Switchgear.CLUTCH.get().defaultBlockState().setValue(ElectricClutchBlock.FACING, Direction.NORTH).setValue(ElectricClutchBlock.POWERED, i == 1));
            level.setBlockAndUpdate(clutch.south(), AllBlocks.SHAFT.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
            BlockPos valve = new BlockPos(-14 - i, -60, 0);
            level.setBlockAndUpdate(valve, Switchgear.VALVE.get().defaultBlockState().setValue(ElectricValveBlock.AXIS, Direction.Axis.X).setValue(ElectricValveBlock.INVERTED, i == 1));
        }
        level.setBlockAndUpdate(new BlockPos(-16, -60, 0), AllBlocks.GLASS_FLUID_PIPE.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        // The parts of Create next to them.
        level.setBlockAndUpdate(new BlockPos(-17, -60, 0), AllBlocks.FLUID_VALVE.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP)
                .setValue(com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, false));
        level.setBlockAndUpdate(new BlockPos(-11, -60, 0), AllBlocks.CLUTCH.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        level.setBlockAndUpdate(new BlockPos(-6, -60, -1), AllBlocks.GLASS_FLUID_PIPE.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        level.setBlockAndUpdate(new BlockPos(-6, -59, 0), AllBlocks.GLASS_FLUID_PIPE.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        // One cabinet as it is built first, one enlarged.
        var player = level.players().getFirst();
        player.setYRot(0);
        ItemStack stack = Switchgear.CABINET_MODULE.toStack(64);
        for (int x : new int[]{-19, -23}) {
            use(level, player, stack, new BlockPos(x, -61, 0), Direction.UP, false);
            if (x == -23) {
                use(level, player, stack, new BlockPos(x, -59, -1), Direction.NORTH, false);
                use(level, player, stack, new BlockPos(x, -59, -1), Direction.NORTH, true);
            }
        }
    }

    private static void use(ServerLevel level, net.minecraft.world.entity.player.Player player, ItemStack stack, BlockPos pos, Direction face, boolean up) {
        player.setYRot(0);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos at = up ? pos.above() : pos;
        Direction side = up ? Direction.UP : face;
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), side, at, false)));
    }
}