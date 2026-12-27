package com.switchgear.test;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.elevator.ElevatorColumn;
import com.simibubi.create.content.contraptions.elevator.ElevatorContactBlock;
import com.simibubi.create.content.contraptions.elevator.ElevatorPulleyBlock;
import com.simibubi.create.content.contraptions.elevator.ElevatorPulleyBlockEntity;
import com.switchgear.Switchgear;
import com.switchgear.elevator.ElevatorControllerDevice;
import com.switchgear.elevator.ElevatorControllerDevice.State;
import com.switchgear.elevator.ElevatorQueue;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldDevice;
import com.switchgear.field.FieldKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** With a real elevator of Create: a pulley, a car, and three floors. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class ElevatorTests {
    private static final BlockPos BATTERY = new BlockPos(1, 1, 1);
    private static final BlockPos PANEL = new BlockPos(1, 2, 6);
    private static final BlockPos PULLEY = new BlockPos(5, 12, 4);
    private static final int[] FLOORS = {2, 6, 10};

    private static class Shaft {
        final GameTestHelper helper;
        final Kit kit;
        final ElevatorControllerDevice controller;
        /** Heights at which the car stood, in this order. */
        final List<Integer> stops = new ArrayList<>();
        /** Whether the motor only turns while the contact of the controller is closed. */
        boolean switched;

        Shaft(GameTestHelper helper) {
            this.helper = helper;
            kit = new Kit(helper);
            kit.battery(BATTERY);
            controller = kit.panel(PANEL, "elevator_controller");
            // The frame of a test has a ceiling.
            for (int x = 4; x <= 7; x++)
                for (int y = 1; y <= 13; y++)
                    for (int z = 3; z <= 5; z++)
                        helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            BlockState pulley = AllBlocks.ELEVATOR_PULLEY.getDefaultState();
            helper.setBlock(PULLEY, pulley);
            motor(true);
            helper.setBlock(new BlockPos(5, FLOORS[0], 4), AllBlocks.REDSTONE_CONTACT.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
            for (int y : FLOORS) {
                helper.setBlock(contact(y), AllBlocks.ELEVATOR_CONTACT.getDefaultState().setValue(BlockStateProperties.FACING, Direction.WEST));
                helper.setBlock(contact(y).east(), Blocks.STONE);
                helper.setBlock(station(y), Switchgear.FIELD.get(FieldKind.ELEVATOR_STATION).get().defaultBlockState().setValue(FieldBlock.FACING, Direction.NORTH));
            }
            helper.onEachTick(() -> {
                if (switched)
                    motor(controller.running());
                if (controller.state == State.READY && !controller.floor.isEmpty()) {
                    int y = target();
                    if (stops.isEmpty() || stops.getLast() != y)
                        stops.add(y);
                }
            });
        }

        void motor(boolean on) {
            BlockState pulley = helper.getBlockState(PULLEY);
            Direction.Axis axis = ((ElevatorPulleyBlock) pulley.getBlock()).getRotationAxis(pulley);
            Direction side = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
            boolean there = AllBlocks.CREATIVE_MOTOR.has(helper.getBlockState(PULLEY.relative(side)));
            if (on && !there)
                helper.setBlock(PULLEY.relative(side), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, side.getOpposite()));
            else if (!on && there)
                helper.setBlock(PULLEY.relative(side), Blocks.AIR);
        }

        static BlockPos contact(int y) {
            return new BlockPos(6, y, 4);
        }

        static BlockPos station(int y) {
            return new BlockPos(7, y, 3);
        }

        ElevatorColumn column() {
            return ElevatorColumn.get(helper.getLevel(), ElevatorContactBlock.getColumnCoords(helper.getLevel(), helper.absolutePos(contact(FLOORS[0]))));
        }

        int target() {
            return column().getTargetedYLevel() - helper.absolutePos(BlockPos.ZERO).getY();
        }

        void press(int y, boolean up) {
            String answer = kit.device(station(y), FieldDevice.class).pressCall(up);
            helper.assertTrue(answer == null, "floor " + y + " answers " + answer + ", controller " + controller.state);
        }

        void wire() {
            kit.volts(BATTERY, 24);
            kit.wire(kit.plus(BATTERY), controller.node(ElevatorControllerDevice.L));
            kit.wire(kit.minus(BATTERY), controller.node(ElevatorControllerDevice.M));
            for (int y : FLOORS) {
                kit.wire(kit.plus(BATTERY), kit.node(station(y), 0));
                kit.wire(kit.minus(BATTERY), kit.node(station(y), 1));
            }
        }

        void assemble() {
            ((ElevatorPulleyBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(PULLEY))).clicked();
        }
    }

    /** Create would forget the first call. Here the car stops on its way, and then takes whoever goes down. */
    @GameTest(template = "empty", timeoutTicks = 3000)
    public static void callsAreServedOnTheWay(GameTestHelper helper) {
        Shaft shaft = new Shaft(helper);
        helper.startSequence()
                .thenExecuteAfter(10, () -> { shaft.wire(); shaft.assemble(); })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(shaft.controller.state == State.READY, "with an elevator it is " + shaft.controller.state);
                    helper.assertTrue(shaft.stops.equals(List.of(2)), "the car starts at " + shaft.stops);
                    shaft.controller.settings[0] = 0;
                    shaft.press(10, false);
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(shaft.controller.state == State.MOVING && shaft.controller.arrow == 1, "after a call it is " + shaft.controller.state);
                    shaft.press(6, true);
                    shaft.press(6, false);
                })
                .thenExecuteAfter(3, () -> helper.assertTrue(shaft.controller.waiting == 2 && shaft.kit.device(Shaft.station(6), FieldDevice.class).signal == 3, "both lamps of the station should be lit"))
                .thenWaitUntil(() -> helper.assertTrue(shaft.stops.equals(List.of(2, 6, 10, 6)), "stops " + shaft.stops))
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(shaft.kit.device(Shaft.station(6), FieldDevice.class).signal == 0, "a lamp is still lit");
                    // What the cabin and the contacts of Create do.
                    BlockPos lowest = helper.absolutePos(Shaft.contact(2));
                    BlockState state = helper.getLevel().getBlockState(lowest);
                    ((ElevatorContactBlock) state.getBlock()).callToContactAndUpdate(shaft.column(), state, helper.getLevel(), lowest, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(shaft.stops.equals(List.of(2, 6, 10, 6, 2)), "after a call from Create " + shaft.stops))
                .thenSucceed();
    }

    /** A contactor can switch the motor, because the contact opens when the car stands. */
    @GameTest(template = "empty", timeoutTicks = 2500)
    public static void motorOnlyRunsWhenItIsNeeded(GameTestHelper helper) {
        Shaft shaft = new Shaft(helper);
        helper.startSequence()
                .thenExecuteAfter(10, () -> { shaft.wire(); shaft.assemble(); })
                .thenExecuteAfter(60, () -> { shaft.switched = true; helper.assertFalse(shaft.controller.running(), "runs without a call"); })
                .thenExecuteAfter(20, () -> { helper.assertTrue(shaft.controller.state == State.READY, "lost the elevator without a motor: " + shaft.controller.state); shaft.press(6, true); })
                .thenWaitUntil(() -> helper.assertTrue(shaft.stops.equals(List.of(2, 6)), "stops " + shaft.stops))
                .thenExecuteAfter(10, () -> {
                    helper.assertFalse(shaft.controller.running(), "keeps running");
                    shaft.kit.wire(shaft.kit.plus(BATTERY), shaft.controller.node(ElevatorControllerDevice.RECALL));
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(shaft.controller.state == State.RECALL, "with a voltage at RECALL it is " + shaft.controller.state);
                    helper.assertTrue(shaft.kit.device(Shaft.station(10), FieldDevice.class).pressCall(false) != null, "takes a call during a recall");
                })
                .thenWaitUntil(() -> helper.assertTrue(shaft.target() == 2 && !shaft.controller.running(), "waiting for the recall"))
                .thenExecuteAfter(5, () -> shaft.kit.wire(shaft.kit.plus(BATTERY), shaft.controller.node(ElevatorControllerDevice.STOP)))
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(shaft.controller.state == State.STOPPED, "with a voltage at STOP it is " + shaft.controller.state);
                    shaft.kit.volts(BATTERY, 0);
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(shaft.controller.state == State.NO_POWER, "without power it is " + shaft.controller.state);
                    helper.assertTrue(shaft.kit.device(Shaft.station(6), FieldDevice.class).pressCall(true) != null, "a station works without power");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void queueGoesOnInItsDirection(GameTestHelper helper) {
        ElevatorQueue queue = new ElevatorQueue();
        helper.assertTrue(queue.next(5) == null, "goes somewhere without a call");
        queue.addCabin(20);
        queue.addHall(10, false);
        queue.addHall(15, true);
        queue.addHall(1, true);
        helper.assertTrue(queue.next(5) == 1, "the closest one is not the first");
        queue.arrived(1);
        List<Integer> order = new ArrayList<>();
        int floor = 1;
        for (Integer next = queue.next(floor); next != null && order.size() < 9; next = queue.next(floor)) {
            order.add(next);
            queue.arrived(floor = next);
        }
        helper.assertTrue(order.equals(List.of(15, 20, 10)), "order " + order);
        queue.addCabin(20);
        queue.addHall(12, true);
        queue.addHall(14, false);
        helper.assertTrue(queue.next(10) == 12, "does not stop on its way");
        helper.assertTrue(queue.onTheWay(10.5, 20, 3) == 20 && queue.onTheWay(8.5, 20, 3) == 12, "cannot stop that fast");

        // Whatever is called, every floor is served once and nobody waits forever.
        var random = new java.util.Random(7);
        for (int round = 0; round < 500; round++) {
            queue.clear();
            TreeSet<Integer> open = new TreeSet<>();
            int at = random.nextInt(10);
            for (int i = 0; i < 6; i++) {
                int call = random.nextInt(10);
                if (call == at)
                    continue;
                open.add(call);
                if (random.nextInt(3) == 0)
                    queue.addCabin(call);
                else
                    queue.addHall(call, random.nextBoolean());
            }
            for (int step = 0; step < 25 && queue.size() > 0; step++) {
                Integer next = queue.next(at);
                helper.assertTrue(next != null && next != at, "stuck at " + at + " with " + queue.size() + " calls");
                queue.arrived(at = next);
                open.remove(at);
            }
            helper.assertTrue(open.isEmpty() && queue.size() == 0, "never came to " + open);
        }
        ElevatorQueue copy = new ElevatorQueue();
        queue.addHall(3, true);
        queue.next(1);
        copy.read(queue.write());
        helper.assertTrue(copy.isCalled(3, true) && copy.direction() == 1 && copy.size() == 1, "calls are lost when it is saved");
        helper.succeed();
    }
}
