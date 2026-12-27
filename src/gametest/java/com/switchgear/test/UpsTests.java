package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.UpsDevice;
import com.switchgear.motor.MotorKind;
import com.switchgear.source.ThreePhaseSourceDevice;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class UpsTests {
    private static final BlockPos BATTERY = new BlockPos(1, 1, 1);
    private static final BlockPos SOURCE = new BlockPos(4, 1, 1);
    private static final BlockPos PANEL = new BlockPos(4, 2, 5);
    private static final BlockPos LOAD = new BlockPos(6, 1, 7);

    /** The same UPS on all seven inputs, one after the other. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 1200)
    public static void upsChargesFromEveryInput(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        BlockPos other = new BlockPos(7, 2, 5);
        UpsDevice ups = kit.panel(PANEL, "ups");
        UpsDevice threePhase = kit.panel(other, "ups");
        var sequence = helper.startSequence().thenExecuteAfter(8, () -> {
            kit.wire(kit.plus(BATTERY), ups.node(UpsDevice.LINE[0]));
            kit.wire(kit.minus(BATTERY), ups.node(UpsDevice.N_IN));
            for (int i = 0; i < 3; i++)
                kit.wire(kit.node(SOURCE, i), threePhase.node(UpsDevice.LINE[i]));
            threePhase.settings[0] = 6;
        });
        double[] before = {0};
        for (int i = 0; i < 6; i++) {
            int input = i;
            sequence = sequence.thenExecute(() -> { ups.settings[0] = input; kit.volts(BATTERY, UpsDevice.INPUTS[input]); })
                    .thenExecuteAfter(25, () -> before[0] = ups.charge)
                    .thenExecuteAfter(40, () -> {
                        // Two seconds with half of the rated power.
                        kit.near(2 * 240, ups.charge - before[0], 80, "charged in two seconds from " + UpsDevice.INPUTS[input] + " V");
                        // One size too big must not charge it.
                        kit.volts(BATTERY, UpsDevice.INPUTS[input] * 1.5);
                    })
                    .thenExecuteAfter(25, () -> before[0] = ups.charge)
                    .thenExecuteAfter(10, () -> kit.near(before[0], ups.charge, 1, "charged with too much voltage"));
        }
        sequence.thenExecute(() -> helper.assertTrue(threePhase.inputGood && threePhase.charge > 2000, "three phases: " + threePhase.charge + " J")).thenSucceed();
    }

    /** All outputs, charged with 24 V DC. The load must not notice that the input fails. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 1600)
    public static void upsBridgesAFailure(GameTestHelper helper) {
        outputs(helper);
    }

    @GameTest(template = "empty", timeoutTicks = 1600)
    public static void upsBridgesAFailureWithOneSample(GameTestHelper helper) {
        outputs(helper);
    }

    private static void outputs(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        UpsDevice[] ups = new UpsDevice[7];
        var sequence = helper.startSequence();
        for (UpsDevice.Kind kind : UpsDevice.Kind.values()) {
            int k = kind.ordinal();
            double[] lowest = {Double.MAX_VALUE};
            boolean[] watching = {false};
            helper.onEachTick(() -> { if (watching[0]) lowest[0] = Math.min(lowest[0], ups[k].shown[1]); });
            double phase = kind.threePhase() ? kind.volts / Math.sqrt(3) : kind.volts;
            double tolerance = phase * 0.12;
            sequence = sequence.thenExecute(() -> {
                ups[k] = kit.panel(PANEL, "ups");
                ups[k].settings[UpsDevice.OUTPUT] = k;
                kit.resistor(LOAD);
            }).thenExecuteAfter(3, () -> {
                kit.volts(BATTERY, 24);
                ups[k].settings[0] = 1;
                ups[k].charge = kind.capacity() / 2;
                kit.ohms(LOAD, phase * phase / (kind.watts * 0.25));
                kit.wire(kit.plus(BATTERY), ups[k].node(UpsDevice.LINE[0]));
                kit.wire(kit.minus(BATTERY), ups[k].node(UpsDevice.N_IN));
                kit.wire(ups[k].node(UpsDevice.OUT[0]), kit.node(LOAD, 0));
                kit.wire(ups[k].node(UpsDevice.N_OUT), kit.node(LOAD, 1));
            }).thenExecuteAfter(60, () -> {
                helper.assertTrue(ups[k].state == UpsDevice.State.ONLINE, kind + " is " + ups[k].state);
                kit.near(kind.volts, ups[k].shown[1], kind.volts * 0.12, kind + " output");
                kit.near(kind.watts * 0.25, ups[k].shown[3], kind.watts * 0.08, kind + " power");
                watching[0] = true;
                kit.volts(BATTERY, 0);
            }).thenExecuteAfter(40, () -> {
                watching[0] = false;
                helper.assertTrue(ups[k].state == UpsDevice.State.BATTERY, kind + " without its input is " + ups[k].state);
                helper.assertTrue(lowest[0] > kind.volts * 0.8, kind + " sagged to " + lowest[0]);
                ups[k].charge = 1;
            }).thenExecuteAfter(15, () -> {
                helper.assertTrue(ups[k].state == UpsDevice.State.EMPTY, kind + " with an empty battery is " + ups[k].state);
                helper.setBlock(PANEL, net.minecraft.world.level.block.Blocks.AIR);
                helper.setBlock(LOAD, net.minecraft.world.level.block.Blocks.AIR);
            }).thenExecuteAfter(3, () -> { });
        }
        sequence.thenSucceed();
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 400)
    public static void upsRunsAMotorAndSurvivesAShortCircuit(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos motor = new BlockPos(2, 1, 6);
        UpsDevice ups = kit.panel(PANEL, "ups");
        ups.settings[UpsDevice.OUTPUT] = UpsDevice.Kind.V400.ordinal();
        kit.motor(motor, MotorKind.KW_1_5);
        kit.resistor(LOAD);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    ups.charge = ups.kind().capacity();
                    ups.state = UpsDevice.State.BATTERY;
                    for (int i = 0; i < 3; i++)
                        kit.wire(ups.node(UpsDevice.OUT[i]), kit.node(motor, i));
                })
                .thenExecuteAfter(120, () -> {
                    kit.near(256, kit.motor(motor).rpm, 4, "speed, UPS " + ups.state);
                    kit.ohms(LOAD, 0.01);
                    kit.wire(ups.node(UpsDevice.OUT[0]), kit.node(LOAD, 0));
                    kit.wire(ups.node(UpsDevice.OUT[1]), kit.node(LOAD, 1));
                })
                .thenExecuteAfter(30, () -> { helper.assertTrue(ups.state == UpsDevice.State.OVERLOAD, "short circuit: " + ups.state); kit.ohms(LOAD, 100_000); })
                .thenWaitUntil(() -> helper.assertTrue(ups.state == UpsDevice.State.BATTERY && kit.motor(motor).rpm > 200, "waiting for the next try, " + ups.state))
                .thenSucceed();
    }

    /** With real clicks on the blue button. The voltages between the old and the new one must not reach the load. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 400)
    public static void upsOutputIsChosenWithAButton(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        UpsDevice ups = kit.panel(PANEL, "ups");
        kit.resistor(LOAD);
        double[] highest = {0};
        boolean[] watching = {false};
        helper.onEachTick(() -> { if (watching[0]) highest[0] = Math.max(highest[0], kit.voltage(LOAD)); });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    helper.assertTrue(ups.kind() == UpsDevice.Kind.V24, "a new one has " + ups.kind());
                    kit.ohms(LOAD, 100_000);
                    kit.wire(ups.node(UpsDevice.OUT[0]), kit.node(LOAD, 0));
                    kit.wire(ups.node(UpsDevice.N_OUT), kit.node(LOAD, 1));
                    ups.charge = ups.kind().capacity();
                    ups.state = UpsDevice.State.BATTERY;
                })
                .thenExecuteAfter(20, () -> {
                    kit.near(24, kit.voltage(LOAD), 1, "before");
                    int input = ups.settings[0];
                    kit.step(PANEL, 9.3, 6.8, 4);
                    helper.assertTrue(ups.kind() == UpsDevice.Kind.V230 && ups.settings[0] == input && ups.settings[1] == 1, "after the slider " + ups.kind());
                })
                // The results of the last tick still have the old voltage.
                .thenExecuteAfter(2, () -> watching[0] = true)
                .thenExecuteAfter(UpsDevice.SWITCH_TICKS - 8, () -> {
                    watching[0] = false;
                    helper.assertTrue(highest[0] < 1, "the load got " + highest[0] + " V in between");
                })
                .thenExecuteAfter(40, () -> {
                    kit.near(230, ups.shown[1], 12, "after");
                    kit.near(UpsDevice.Kind.V24.capacity(), ups.charge, 500, "energy after the change");
                    kit.step(PANEL, 9.3, 6.8, -5);
                    helper.assertTrue(ups.kind() == UpsDevice.Kind.V12, "backwards " + ups.kind());
                    kit.near(UpsDevice.Kind.V24.capacity(), ups.charge, 500, "energy on the way");
                })
                .thenExecuteAfter(80, () -> {
                    kit.near(12, kit.voltage(LOAD), 1, "back");
                    helper.assertTrue(ups.charge <= UpsDevice.Kind.V12.capacity(), "more than a full battery: " + ups.charge);
                })
                .thenSucceed();
    }

    /** Before 0.29 there was one item for each output. They have to keep it, and turn into the new item. */
    @GameTest(template = "empty")
    public static void oldUpsKeepsItsOutput(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        var registries = helper.getLevel().registryAccess();
        for (UpsDevice.Kind kind : UpsDevice.Kind.values()) {
            kit.placePanel(PANEL);
            helper.assertTrue(kit.use(PANEL, Switchgear.OLD_UPS.get(kind).toStack()).consumesAction(), kind + " was not inserted");
            UpsDevice old = (UpsDevice) kit.attachment(PANEL);
            CompoundTag saved = new CompoundTag();
            old.write(saved, false, registries);
            saved.putIntArray("Settings", new int[]{2, 0, 50});
            UpsDevice loaded = (UpsDevice) old.type.createNew(old.pos, old.nodes, old.level, old.slot, old.panelFacing, registries);
            loaded.read(saved, false, registries);
            helper.assertTrue(loaded.kind() == kind && loaded.settings[0] == 2 && loaded.settings[1] == 0, kind + " was loaded as " + loaded.kind());
            helper.setBlock(PANEL, net.minecraft.world.level.block.Blocks.AIR);
            for (UpsDevice device : new UpsDevice[]{old, loaded}) {
                ItemStack drop = device.getDrops().getFirst();
                helper.assertTrue(drop.is(Switchgear.DEVICES.get("ups").get()), kind + " drops " + drop);
                kit.placePanel(PANEL);
                helper.assertTrue(kit.use(PANEL, drop).consumesAction(), "the drop was not inserted");
                helper.assertTrue(((UpsDevice) kit.attachment(PANEL)).kind() == kind, kind + " is lost on the item");
                helper.setBlock(PANEL, net.minecraft.world.level.block.Blocks.AIR);
            }
        }
        helper.succeed();
    }

    /** With a creative motor on the same shaft, which only turns it while the brake is open. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 500)
    public static void brakeStopsAndHolds(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos braked = new BlockPos(2, 1, 6);
        BlockPos plain = new BlockPos(6, 1, 6);
        helper.setBlock(BATTERY, Switchgear.SOURCE.get());
        kit.motor(braked, MotorKind.BRAKE_5);
        kit.motor(plain, MotorKind.KW_5);
        BlockPos shaft = braked.north();
        helper.setBlock(shaft, AllBlocks.SHAFT.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(BATTERY, i), kit.node(braked, i));
                        kit.wire(kit.node(BATTERY, i), kit.node(plain, i));
                    }
                })
                .thenExecuteAfter(100, () -> {
                    kit.near(256, kit.motor(braked).rpm, 3, "speed");
                    kit.near(256, Math.abs(speed(helper, shaft)), 3, "shaft");
                    kit.device(BATTERY, ThreePhaseSourceDevice.class).voltage = 0;
                })
                .thenExecuteAfter(14, () -> {
                    kit.near(0, kit.motor(braked).rpm, 0.1, "speed with a closed brake");
                    kit.near(0, speed(helper, shaft), 0.1, "shaft with a closed brake");
                    helper.assertTrue(kit.motor(plain).rpm > 100, "the motor without a brake stopped as fast: " + kit.motor(plain).rpm);
                    // Another motor on the same shaft.
                    helper.setBlock(shaft.north(), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.SOUTH));
                })
                .thenExecuteAfter(20, () -> {
                    KineticBlockEntity be = (KineticBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(shaft));
                    helper.assertTrue(be.getTheoreticalSpeed() != 0, "the other motor is not connected");
                    double held = 2 * MotorKind.BRAKE_5.stress() / 256;
                    var network = be.getOrCreateNetwork();
                    kit.near(held * Math.abs(be.getTheoreticalSpeed()), network.calculateStress(), held, "stress of the brake");
                })
                .thenSucceed();
    }

    private static float speed(GameTestHelper helper, BlockPos pos) {
        return ((KineticBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos))).getSpeed();
    }
}