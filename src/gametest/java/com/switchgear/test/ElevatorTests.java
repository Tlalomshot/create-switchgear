package com.switchgear.test;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.elevator.ElevatorColumn;
import com.simibubi.create.content.contraptions.elevator.ElevatorContactBlock;
import com.simibubi.create.content.contraptions.elevator.ElevatorPulleyBlock;
import com.simibubi.create.content.contraptions.elevator.ElevatorPulleyBlockEntity;
import com.switchgear.Switchgear;
import com.switchgear.drive.HeavyPulleyBlock;
import com.switchgear.drive.HeavyPulleyBlockEntity;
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
            this(helper, AllBlocks.ELEVATOR_PULLEY.getDefaultState());
        }

        /** With the pulley of Create or the own one */
        Shaft(GameTestHelper helper, BlockState pulley) {
            this.helper = helper;
            kit = new Kit(helper);
            kit.battery(BATTERY);
            controller = kit.panel(PANEL, "elevator_controller");
            // The frame of a test has a ceiling.
            for (int x = 4; x <= 7; x++)
                for (int y = 1; y <= 13; y++)
                    for (int z = 3; z <= 5; z++)
                        helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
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

    /** Out of a schematic, it still knows the shaft of the original. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void aCopyFindsItsOwnShaft(GameTestHelper helper) {
        Shaft shaft = new Shaft(helper);
        BlockPos[] panels = {new BlockPos(1, 4, 6), new BlockPos(1, 6, 6)};
        BlockPos second = new BlockPos(1, 2, 3);
        ElevatorControllerDevice[] copies = new ElevatorControllerDevice[2];
        helper.startSequence()
                .thenExecuteAfter(10, () -> { shaft.wire(); shaft.assemble(); })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(shaft.controller.state == State.READY, "with an elevator it is " + shaft.controller.state);
                    helper.setBlock(second, AllBlocks.ELEVATOR_CONTACT.getDefaultState().setValue(BlockStateProperties.FACING, Direction.WEST));
                    helper.setBlock(second.east(), Blocks.STONE);
                    for (int i = 0; i < 2; i++) {
                        copies[i] = shaft.kit.panel(panels[i], "elevator_controller");
                        var saved = new net.minecraft.nbt.CompoundTag();
                        shaft.controller.write(saved, false, helper.getLevel().registryAccess());
                        helper.assertTrue(saved.contains("Column") && saved.contains("At"), "saved without its place: " + saved.getAllKeys());
                        // The way it was saved before
                        if (i == 1)
                            saved.remove("At");
                        copies[i].read(saved, false, helper.getLevel().registryAccess());
                    }
                })
                .thenExecuteAfter(5, () -> {
                    for (ElevatorControllerDevice copy : copies) {
                        shaft.kit.wire(shaft.kit.plus(BATTERY), copy.node(ElevatorControllerDevice.L));
                        shaft.kit.wire(shaft.kit.minus(BATTERY), copy.node(ElevatorControllerDevice.M));
                    }
                })
                .thenExecuteAfter(120, () -> {
                    var own = ElevatorContactBlock.getColumnCoords(helper.getLevel(), helper.absolutePos(second));
                    for (ElevatorControllerDevice copy : copies) {
                        helper.assertTrue(own.equals(copy.column()), "a copy is " + copy.state + " with " + copy.column() + " instead of " + own);
                        helper.assertTrue(copy.state == State.NO_ELEVATOR, "a copy without a car is " + copy.state);
                    }
                    helper.assertTrue(shaft.controller.state == State.READY && !own.equals(shaft.controller.column()), "the original is " + shaft.controller.state);
                })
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

    // ---- the own pulley

    private static HeavyPulleyBlockEntity pulley(GameTestHelper helper, BlockPos pos) {
        return (HeavyPulleyBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    private static float height(GameTestHelper helper) {
        return pulley(helper, PULLEY).offset;
    }

    /** It waits for a controller, stops when that loses its voltage, and goes on afterwards. */
    @GameTest(template = "empty", timeoutTicks = 2500)
    public static void ownPulleyNeedsAController(GameTestHelper helper) {
        Shaft shaft = new Shaft(helper, Switchgear.PULLEY.get().defaultBlockState());
        float[] at = new float[1];
        helper.startSequence()
                .thenExecuteAfter(10, shaft::assemble)
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(pulley(helper, PULLEY).running && pulley(helper, PULLEY).movedContraption != null, "no car");
                    helper.assertFalse(pulley(helper, PULLEY).isDriven() || helper.getBlockState(PULLEY).getValue(HeavyPulleyBlock.LIT), "driven by nobody");
                    at[0] = height(helper);
                    // A call from Create itself
                    BlockPos top = helper.absolutePos(Shaft.contact(10));
                    BlockState state = helper.getLevel().getBlockState(top);
                    ((ElevatorContactBlock) state.getBlock()).callToContactAndUpdate(shaft.column(), state, helper.getLevel(), top, false);
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(Math.abs(height(helper) - at[0]) < 0.01, "moves without a controller, from " + at[0] + " to " + height(helper));
                    shaft.wire();
                })
                .thenWaitUntil(() -> helper.assertTrue(at[0] - height(helper) > 2, "does not start with a controller, at " + height(helper)))
                .thenExecute(() -> {
                    helper.assertTrue(helper.getBlockState(PULLEY).getValue(HeavyPulleyBlock.LIT), "the lamp is dark");
                    shaft.kit.volts(BATTERY, 0);
                })
                .thenExecuteAfter(60, () -> {
                    at[0] = height(helper);
                    helper.assertTrue(at[0] > 2, "came to the top without power");
                    helper.assertFalse(helper.getBlockState(PULLEY).getValue(HeavyPulleyBlock.LIT), "the lamp is still lit");
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(Math.abs(height(helper) - at[0]) < 0.01, "does not stand still without power");
                    shaft.kit.volts(BATTERY, 24);
                })
                .thenWaitUntil(() -> helper.assertTrue(!shaft.stops.isEmpty() && shaft.stops.getLast() == 10 && Math.abs(height(helper) - 1) < 0.1, "stops " + shaft.stops + " at " + height(helper)))
                .thenExecute(() -> shaft.press(2, true))
                .thenWaitUntil(() -> helper.assertTrue(shaft.stops.getLast() == 2, "stops " + shaft.stops))
                .thenSucceed();
    }

    /** What a trip of eight blocks is like: its ticks, and the hardest jolt while it starts and stops. */
    private static class Trip {
        int ticks;
        double jolt;
        boolean done;
        private double last = Double.NaN;
        private double speed;

        void tick(ElevatorPulleyBlockEntity pulley) {
            if (done || pulley.movedContraption == null)
                return;
            double y = pulley.movedContraption.getY();
            if (!Double.isNaN(last)) {
                double now = y - last;
                jolt = Math.max(jolt, Math.abs(now - speed));
                speed = now;
                ticks++;
            }
            last = y;
            done = pulley.offset < 1.02 && Math.abs(speed) < 0.01;
        }
    }

    private static void race(GameTestHelper helper, int rpm, double faster) {
        Trip[] trips = {new Trip(), new Trip()};
        Shaft shaft = new Shaft(helper, AllBlocks.ELEVATOR_PULLEY.getDefaultState());
        int[] round = {-1};
        helper.onEachTick(() -> {
            if (round[0] >= 0)
                trips[round[0]].tick((ElevatorPulleyBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(PULLEY)));
        });
        Runnable speed = () -> helper.getLevel().getBlockEntity(helper.absolutePos(PULLEY.east()), com.simibubi.create.AllBlockEntityTypes.MOTOR.get()).orElseThrow()
                .getBehaviour(com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour.TYPE).setValue(rpm);
        Runnable go = () -> {
            helper.assertTrue(shaft.controller.state == State.READY, "is " + shaft.controller.state);
            round[0]++;
            shaft.press(10, false);
        };
        helper.startSequence()
                .thenExecuteAfter(10, () -> { speed.run(); shaft.wire(); })
                .thenExecuteAfter(10, shaft::assemble)
                .thenExecuteAfter(60, go)
                .thenWaitUntil(() -> helper.assertTrue(trips[0].done, "the one of Create is on its way"))
                .thenExecuteAfter(60, () -> shaft.press(2, true))
                .thenWaitUntil(() -> helper.assertTrue(shaft.stops.getLast() == 2, "on its way back"))
                .thenExecuteAfter(5, shaft::assemble)
                .thenExecuteAfter(5, () -> helper.setBlock(PULLEY, Switchgear.PULLEY.get().defaultBlockState()))
                .thenExecuteAfter(10, shaft::assemble)
                .thenExecuteAfter(120, go)
                .thenWaitUntil(() -> helper.assertTrue(trips[1].done, "the own one is on its way"))
                .thenExecute(() -> {
                    com.mojang.logging.LogUtils.getLogger().info("[yaris] {} RPM: Create {} tick, sarsinti {}; bizim {} tick, sarsinti {}", rpm, trips[0].ticks,
                            String.format("%.3f", trips[0].jolt), trips[1].ticks, String.format("%.3f", trips[1].jolt));
                    helper.assertTrue(trips[1].ticks * faster < trips[0].ticks, "takes " + trips[1].ticks + " ticks instead of " + trips[0].ticks);
                    helper.assertTrue(trips[1].jolt < trips[0].jolt, "jolts by " + trips[1].jolt + ", Create by " + trips[0].jolt);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 2500)
    public static void ownPulleyIsFasterWhenSlow(GameTestHelper helper) {
        race(helper, 32, 1.2);
    }

    @GameTest(template = "empty", timeoutTicks = 2500)
    public static void ownPulleyIsFasterWhenFast(GameTestHelper helper) {
        race(helper, 240, 1.1);
    }

    private static float stress(GameTestHelper helper, BlockPos pos) {
        HeavyPulleyBlockEntity pulley = pulley(helper, pos);
        return pulley.getOrCreateNetwork().members.get(pulley);
    }

    /** Twelve SU per RPM for every block, and two pulleys share them. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void biggerCarsAreHeavier(GameTestHelper helper) {
        Shaft shaft = new Shaft(helper, Switchgear.PULLEY.get().defaultBlockState());
        BlockPos second = PULLEY.west();
        helper.setBlock(second, Switchgear.PULLEY.get().defaultBlockState());
        BlockPos car = new BlockPos(5, FLOORS[0], 4);
        helper.startSequence()
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(Math.abs(stress(helper, PULLEY) - HeavyPulleyBlockEntity.EMPTY) < 0.01, "without a car " + stress(helper, PULLEY));
                    shaft.assemble();
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(pulley(helper, PULLEY).load() == 1 && Math.abs(stress(helper, PULLEY) - 12) < 0.01, "one block takes " + stress(helper, PULLEY));
                    shaft.assemble();
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(Math.abs(stress(helper, PULLEY) - HeavyPulleyBlockEntity.EMPTY) < 0.01, "still heavy after it was taken apart: " + stress(helper, PULLEY));
                    // Slime holds the car together, and the second pulley hangs above it.
                    for (BlockPos pos : List.of(car.west(), car.west().north(), car.west().south()))
                        helper.setBlock(pos, Blocks.SLIME_BLOCK);
                    shaft.assemble();
                })
                .thenExecuteAfter(20, () -> {
                    int blocks = pulley(helper, PULLEY).movedContraption.getContraption().getBlocks().size();
                    helper.assertTrue(blocks == 4, "the car has " + blocks + " blocks");
                    for (BlockPos pos : List.of(PULLEY, second))
                        helper.assertTrue(pulley(helper, pos).load() == 2 && Math.abs(stress(helper, pos) - 24) < 0.01, "takes " + stress(helper, pos) + " for " + pulley(helper, pos).load() + " blocks");
                    // Saved and loaded
                    var tag = pulley(helper, PULLEY).saveWithoutMetadata(helper.getLevel().registryAccess());
                    var copy = new HeavyPulleyBlockEntity(Switchgear.PULLEY_BLOCK_ENTITY.get(), PULLEY, Switchgear.PULLEY.get().defaultBlockState());
                    copy.loadWithComponents(tag, helper.getLevel().registryAccess());
                    helper.assertTrue(copy.load() == 2, "forgets its load");
                    helper.assertTrue(Kit.craftable(helper, "electric_elevator_pulley"), "no recipe");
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
