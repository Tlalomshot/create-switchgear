package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.cabinet.CabinetBaseBlock;
import com.switchgear.device.BreakerDevice;
import com.switchgear.door.DoorBlock;
import com.switchgear.drive.ElectricClutchBlock;
import com.switchgear.drive.ElectricValveBlock;
import com.switchgear.drive.MotorPumpBlock;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.WireType;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class DriveTests {
    private static final BlockPos BATTERY = new BlockPos(1, 1, 1);

    private static float speed(GameTestHelper helper, BlockPos pos) {
        return ((KineticBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos))).getSpeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void clutchJoinsTheShafts(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        BlockPos motor = new BlockPos(4, 1, 6);
        BlockPos clutch = motor.north();
        BlockPos shaft = clutch.north();
        helper.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.NORTH));
        helper.setBlock(clutch, Switchgear.CLUTCH.get().defaultBlockState().setValue(ElectricClutchBlock.FACING, Direction.NORTH));
        helper.setBlock(shaft, AllBlocks.SHAFT.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    kit.volts(BATTERY, 0);
                    kit.wire(kit.plus(BATTERY), kit.node(clutch, 0));
                    kit.wire(kit.minus(BATTERY), kit.node(clutch, 1));
                })
                .thenExecuteAfter(15, () -> {
                    helper.assertTrue(speed(helper, clutch) != 0, "the clutch itself does not turn");
                    kit.near(0, speed(helper, shaft), 0.1, "shaft without voltage");
                    kit.volts(BATTERY, 24);
                })
                .thenExecuteAfter(15, () -> { kit.near(Math.abs(speed(helper, motor)), Math.abs(speed(helper, shaft)), 0.1, "shaft with voltage"); kit.volts(BATTERY, 0); })
                .thenExecuteAfter(15, () -> { kit.near(0, speed(helper, shaft), 0.1, "shaft after switching off"); kit.volts(BATTERY, 230); })
                .thenExecuteAfter(15, () -> helper.assertTrue(speed(helper, shaft) != 0, "does not engage again"))
                .thenSucceed();
    }

    private static IFluidHandler tank(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(pos), Direction.NORTH);
    }

    /** Motor, pump, valve and two tanks. The motor is directly behind the pump, which takes its looks. */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void pumpAndValveMoveWater(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos motor = new BlockPos(4, 1, 6);
        BlockPos pump = motor.north();
        BlockPos from = pump.north();
        BlockPos valve = pump.above();
        BlockPos to = valve.above();
        kit.battery(BATTERY);
        BlockPos supply = new BlockPos(7, 1, 1);
        kit.battery(supply);
        helper.setBlock(pump, Switchgear.PUMP.get().defaultBlockState().setValue(MotorPumpBlock.HORIZONTAL_FACING, Direction.NORTH));
        helper.assertTrue(helper.getBlockState(pump).getValue(MotorPumpBlock.MOTOR) == 0, "a motor out of nothing");
        kit.motor(motor, MotorKind.SINGLE_0_37);
        helper.assertTrue(helper.getBlockState(pump).getValue(MotorPumpBlock.MOTOR) == MotorKind.SINGLE_0_37.ordinal() + 1, "the pump does not see the motor");
        helper.setBlock(from, AllBlocks.FLUID_TANK.getDefaultState());
        helper.setBlock(to, AllBlocks.FLUID_TANK.getDefaultState());
        helper.setBlock(valve, Switchgear.VALVE.get().defaultBlockState().setValue(ElectricValveBlock.AXIS, Direction.Axis.Y));
        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    tank(helper, from).fill(new FluidStack(Fluids.WATER, 8000), IFluidHandler.FluidAction.EXECUTE);
                    kit.volts(BATTERY, 0);
                    kit.volts(supply, 230);
                    kit.wire(kit.plus(BATTERY), kit.node(valve, 0));
                    kit.wire(kit.minus(BATTERY), kit.node(valve, 1));
                    kit.wire(kit.plus(supply), kit.node(motor, 0));
                    kit.wire(kit.minus(supply), kit.node(motor, 1));
                })
                .thenExecuteAfter(80, () -> {
                    helper.assertTrue(Math.abs(speed(helper, pump)) > 100, "pump turns with " + speed(helper, pump));
                    kit.near(0, tank(helper, to).getFluidInTank(0).getAmount(), 0, "water behind a closed valve");
                    kit.volts(BATTERY, 24);
                })
                .thenExecuteAfter(100, () -> {
                    int moved = tank(helper, to).getFluidInTank(0).getAmount();
                    com.mojang.logging.LogUtils.getLogger().info("[pano] pump: {} mB in 5 s", moved);
                    helper.assertTrue(moved > 500, "moved " + moved + " mB");
                    kit.near(8000, moved + tank(helper, from).getFluidInTank(0).getAmount(), 1, "all of the water");
                    kit.volts(BATTERY, 0);
                })
                .thenExecuteAfter(20, () -> helper.assertFalse(helper.getBlockState(valve).getValue(ElectricValveBlock.OPEN), "valve stays open"))
                .thenExecute(() -> helper.setBlock(motor, Blocks.AIR))
                .thenExecuteAfter(5, () -> helper.assertTrue(helper.getBlockState(pump).getValue(MotorPumpBlock.MOTOR) == 0 && speed(helper, pump) == 0, "the pump keeps the motor"))
                .thenSucceed();
    }

    private static InteractionResult module(Kit kit, ItemStack stack, BlockPos pos, Direction face, double x, boolean sneak) {
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        kit.player.setYRot(0); // looks south, so that the front is in the north
        kit.player.setShiftKeyDown(sneak);
        BlockPos abs = kit.helper.absolutePos(pos);
        Vec3 at = Vec3.atLowerCornerOf(abs).add(x, 0.5, 0.5).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.4));
        return stack.useOn(new UseOnContext(kit.player, InteractionHand.MAIN_HAND, new BlockHitResult(at, face, abs, false)));
    }

    private static boolean cell(GameTestHelper helper, int x, int y) {
        return CEEBlocks.ELECTRICAL_PANEL.has(helper.getBlockState(new BlockPos(x, y, 5))) && helper.getBlockState(new BlockPos(x, y, 4)).getBlock() instanceof DoorBlock;
    }

    @GameTest(template = "empty")
    public static void standingCabinetGrows(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos floor = new BlockPos(4, 0, 5);
        helper.setBlock(floor, Blocks.STONE);
        ItemStack stack = Switchgear.CABINET_MODULE.toStack(3);
        module(kit, stack, floor, Direction.UP, 0.5, false);
        helper.assertTrue(stack.isEmpty() && cell(helper, 4, 2) && cell(helper, 4, 3) && !cell(helper, 4, 4), "new cabinet, " + stack.getCount() + " modules left");
        helper.assertTrue(helper.getBlockState(new BlockPos(4, 1, 5)).getValue(CabinetBaseBlock.FACING) == Direction.NORTH, "faces the wrong way");
        helper.assertTrue(kit.use(new BlockPos(4, 2, 5), Switchgear.DEVICES.get("mccb").toStack()).consumesAction(), "nothing can be put into it");
        var breaker = kit.attachment(new BlockPos(4, 2, 5));

        stack = Switchgear.CABINET_MODULE.toStack(2);
        module(kit, stack, new BlockPos(4, 2, 4), Direction.NORTH, 0.1, false);
        helper.assertTrue(stack.getCount() == 2 && !cell(helper, 3, 2), "built without enough modules");
        stack = Switchgear.CABINET_MODULE.toStack(10);
        // Seen from the front, x grows to the left.
        module(kit, stack, new BlockPos(4, 2, 4), Direction.NORTH, 0.1, false);
        helper.assertTrue(stack.getCount() == 7 && cell(helper, 3, 2) && cell(helper, 3, 3), "to the right, " + stack.getCount() + " left");
        module(kit, stack, new BlockPos(4, 2, 4), Direction.NORTH, 0.9, false);
        helper.assertTrue(stack.getCount() == 4 && cell(helper, 5, 2) && cell(helper, 5, 3), "to the left, " + stack.getCount() + " left");
        module(kit, stack, new BlockPos(4, 2, 4), Direction.NORTH, 0.5, true);
        helper.assertTrue(stack.getCount() == 1 && cell(helper, 3, 4) && cell(helper, 4, 4) && cell(helper, 5, 4), "upwards, " + stack.getCount() + " left");
        helper.assertTrue(kit.attachment(new BlockPos(4, 2, 5)) == breaker, "what was inside is gone");
        var middle = helper.getBlockState(new BlockPos(4, 1, 5));
        helper.assertFalse(middle.getValue(CabinetBaseBlock.LEFT) || middle.getValue(CabinetBaseBlock.RIGHT), "the base has an end in the middle");
        var door = helper.getBlockState(new BlockPos(4, 3, 4));
        helper.assertFalse(door.getValue(DoorBlock.LEFT) || door.getValue(DoorBlock.RIGHT) || door.getValue(DoorBlock.TOP) || door.getValue(DoorBlock.BOTTOM), "frame in the middle of the door");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void markerPaintsThePhases(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos source = new BlockPos(1, 1, 1);
        BlockPos motor = new BlockPos(5, 1, 5);
        helper.setBlock(source, Switchgear.SOURCE.get());
        kit.motor(motor, MotorKind.KW_5);
        helper.runAfterDelay(3, () -> {
            var wires = InfrastructureSavedData.load(helper.getLevel());
            int[][] pairs = {{0, 0}, {1, 1}, {2, 2}, {4, 3}};
            for (int[] pair : pairs)
                wires.connect(kit.node(source, pair[0]), kit.node(motor, pair[1]), CEEWireTypes.STANDARD.get());
            ItemStack stack = Switchgear.PHASE_MARKER.toStack();
            BlockPos abs = helper.absolutePos(motor);
            stack.onItemUseFirst(new UseOnContext(helper.getLevel(), kit.player, InteractionHand.MAIN_HAND, stack, new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false)));
            DyeColor[] expected = {DyeColor.BROWN, DyeColor.BLACK, DyeColor.GRAY, DyeColor.LIME};
            for (int i = 0; i < 4; i++) {
                var type = wires.getConnectionData(new InWorldNodeConnection(kit.node(source, pairs[i][0]), kit.node(motor, pairs[i][1]))).wireType();
                helper.assertTrue(type instanceof WireType.Dyeable wire && wire.getColor() == expected[i], "wire " + i + " is " + type);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void drivesHaveRecipes(GameTestHelper helper) {
        for (String id : java.util.List.of("electric_clutch", "electric_valve", "motor_pump", "cabinet_module", "phase_marker"))
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Switchgear.rl(id)).isPresent(), id + " has no recipe");
        // The pump has a model for every motor, in the order of the motors.
        helper.assertTrue(MotorPumpBlock.MOTOR.getPossibleValues().size() == MotorKind.values().length + 1, "motors of the pump");
        helper.succeed();
    }
}