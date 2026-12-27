package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.contactor.ContactorAttachment;
import com.switchgear.contactor.ContactorSize;
import com.switchgear.device.AuxRelayDevice;
import com.switchgear.device.Cabinets;
import com.switchgear.device.CapacitorDevice;
import com.switchgear.device.PowerFactorRelayDevice;
import com.switchgear.device.ThermostatDevice;
import com.switchgear.device.ThreePhaseMeter;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorButton;
import com.switchgear.door.DoorDevice;
import com.switchgear.door.DoorState;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldDevice;
import com.switchgear.field.FieldKind;
import com.switchgear.motor.MotorKind;
import com.switchgear.source.ThreePhaseSourceDevice;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Buttons, energy meter, lock, sensors, signals, transfer switch, star-delta and reactive power. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class ExtraTests {
    private static final BlockPos S1 = Rig.source(0);
    private static final BlockPos PANEL = new BlockPos(2, 2, 5);
    private static final BlockPos DOOR = PANEL.north();
    private static final BlockPos SOURCE = new BlockPos(1, 1, 1);
    private static final BlockPos MOTOR = new BlockPos(6, 1, 6);

    private static BlockHitResult hit(Kit kit, BlockPos pos, double x, double y) {
        BlockPos abs = kit.helper.absolutePos(pos);
        return new BlockHitResult(Vec3.atLowerCornerOf(abs).add(x / 16, y / 16, 13 / 16d), Direction.NORTH, abs, false);
    }

    private static void touch(Kit kit, BlockPos pos, ItemStack stack, double x, double y) {
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        kit.helper.getLevel().getBlockState(kit.helper.absolutePos(pos))
                .useItemOn(stack, kit.helper.getLevel(), kit.player, InteractionHand.MAIN_HAND, hit(kit, pos, x, y));
    }

    private static DoorState door(Kit kit, BlockPos panel) {
        kit.placePanel(panel);
        kit.helper.setBlock(panel.north(), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        return kit.device(panel.north(), DoorDevice.class).state;
    }

    private static void field(GameTestHelper helper, BlockPos pos, FieldKind kind, Direction facing) {
        helper.setBlock(pos, Switchgear.FIELD.get(kind).get().defaultBlockState().setValue(FieldBlock.FACING, facing));
    }

    private static int signal(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).getValue(FieldBlock.SIGNAL);
    }

    /** Stop in series with start, and a contact of the relay parallel to start. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void startStopCircuit(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        DoorState door = door(kit, PANEL);
        AuxRelayDevice relay = kit.panel(Kit.B, "aux_relay_220v");
        touch(kit, DOOR, Switchgear.DOOR_BUTTONS.get(DoorButton.START).toStack(), 8, 11);
        touch(kit, DOOR, Switchgear.DOOR_BUTTONS.get(DoorButton.STOP).toStack(), 8, 5);
        helper.assertTrue(door.upper == DoorButton.START && door.lower == DoorButton.STOP, "buttons are not mounted");
        touch(kit, DOOR, Switchgear.DOOR_LED.toStack(), 8, 11);
        helper.assertFalse(door.hasLed, "an LED on top of a button");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(S1, 230);
                    kit.wire(kit.plus(S1), kit.node(DOOR, 0));
                    kit.wire(kit.node(DOOR, 1), kit.node(DOOR, 2));
                    kit.wire(kit.node(DOOR, 3), relay.node(AuxRelayDevice.A1));
                    kit.wire(kit.node(DOOR, 2), relay.node(3));
                    kit.wire(relay.node(7), relay.node(AuxRelayDevice.A1));
                    kit.wire(relay.node(AuxRelayDevice.A2), kit.minus(S1));
                })
                .thenExecuteAfter(20, () -> { helper.assertFalse(relay.pulled, "pulled without START"); touch(kit, DOOR, ItemStack.EMPTY, 8, 11); })
                .thenExecuteAfter(10, () -> helper.assertTrue(door.upperPressed && relay.pulled, "START does not pull"))
                .thenExecuteAfter(40, () -> {
                    helper.assertFalse(door.upperPressed, "START stays pressed");
                    helper.assertTrue(relay.pulled, "does not hold itself");
                    touch(kit, DOOR, ItemStack.EMPTY, 8, 5);
                })
                .thenExecuteAfter(50, () -> {
                    helper.assertFalse(relay.pulled || door.lowerPressed, "STOP does not release");
                    // The same with an emergency stop, which stays pressed.
                    kit.player.setItemInHand(InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack());
                    Switchgear.DOOR.get().onWrenched(helper.getBlockState(DOOR), new UseOnContext(kit.player, InteractionHand.MAIN_HAND, hit(kit, DOOR, 8, 5)));
                    helper.assertTrue(door.lower == null && door.upper != null, "wrench");
                    touch(kit, DOOR, Switchgear.DOOR_BUTTONS.get(DoorButton.EMERGENCY).toStack(), 8, 5);
                    touch(kit, DOOR, ItemStack.EMPTY, 8, 5);
                })
                .thenExecuteAfter(3, () -> {
                    // The wires went with the old button.
                    kit.wire(kit.plus(S1), kit.node(DOOR, 0));
                    kit.wire(kit.node(DOOR, 1), kit.node(DOOR, 2));
                })
                .thenExecuteAfter(40, () -> { helper.assertTrue(door.lowerPressed, "emergency stop came back"); touch(kit, DOOR, ItemStack.EMPTY, 8, 11); })
                .thenExecuteAfter(15, () -> { helper.assertFalse(relay.pulled, "starts with the emergency stop pressed"); touch(kit, DOOR, ItemStack.EMPTY, 8, 5); })
                .thenExecuteAfter(30, () -> touch(kit, DOOR, ItemStack.EMPTY, 8, 11))
                .thenExecuteAfter(40, () -> helper.assertTrue(relay.pulled, "does not start after the emergency stop was released"))
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void keysAndLabels(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        DoorState door = door(kit, PANEL);
        ItemStack key = Switchgear.CABINET_KEY.toStack();
        ItemStack other = Switchgear.CABINET_KEY.toStack();
        touch(kit, DOOR, key, 3, 3);
        helper.assertTrue(door.lock != 0, "not locked");
        touch(kit, DOOR, ItemStack.EMPTY, 3, 3);
        helper.assertFalse(helper.getBlockState(DOOR).getValue(DoorBlock.OPEN), "a locked door opened");
        touch(kit, DOOR, other, 3, 3);
        helper.assertTrue(door.lock != 0, "another key opens it");
        touch(kit, DOOR, key, 3, 3);
        helper.assertTrue(door.lock == 0, "its own key does not open it");
        ItemStack tag = new ItemStack(Items.NAME_TAG);
        tag.set(DataComponents.CUSTOM_NAME, Component.literal("POMPA"));
        touch(kit, DOOR, tag, 3, 3);
        helper.assertTrue("POMPA".equals(door.label), "label " + door.label);
        DoorState copy = new DoorState();
        copy.read(door.write());
        helper.assertTrue(copy.write().equals(door.write()), "saved data differs");
        touch(kit, DOOR, ItemStack.EMPTY, 3, 3);
        helper.assertTrue(helper.getBlockState(DOOR).getValue(DoorBlock.OPEN), "does not open");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void lampShinesInAnOpenCabinet(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        DoorState door = door(kit, PANEL);
        touch(kit, DOOR, Switchgear.CABINET_LAMP.toStack(), 3, 3);
        helper.assertTrue(door.hasLamp, "not mounted");
        helper.startSequence()
                .thenExecuteAfter(8, () -> { kit.volts(S1, 24); kit.wire(kit.plus(S1), kit.node(DOOR, 13)); kit.wire(kit.node(DOOR, 14), kit.minus(S1)); })
                .thenExecuteAfter(15, () -> {
                    helper.assertTrue(door.lampOn && !helper.getBlockState(DOOR).getValue(DoorBlock.LIT), "lit behind a closed door");
                    touch(kit, DOOR, ItemStack.EMPTY, 3, 3);
                })
                .thenExecuteAfter(5, () -> { helper.assertTrue(helper.getBlockState(DOOR).getValue(DoorBlock.LIT), "dark in an open cabinet"); kit.volts(S1, 0); })
                .thenExecuteAfter(15, () -> helper.assertFalse(helper.getBlockState(DOOR).getValue(DoorBlock.LIT), "lit without power"))
                .thenSucceed();
    }

    /** A capacitor supplies what the motor needs, so the meter before both of them shows less current. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 500)
    public static void meterSeesCompensation(GameTestHelper helper) {
        compensation(helper, 3);
    }

    /** The readings waver more, because every tick shows another moment of the wave. */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void meterSeesCompensationWithOneSample(GameTestHelper helper) {
        compensation(helper, 12);
    }

    private static void compensation(GameTestHelper helper, double tolerance) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        DoorState door = door(kit, PANEL);
        touch(kit, DOOR, Switchgear.DOOR_METER.toStack(), 8, 8);
        helper.assertTrue(door.hasMeter, "not mounted");
        CapacitorDevice capacitor = kit.panel(new BlockPos(4, 2, 5), "capacitor_5kvar");
        kit.motor(MOTOR, MotorKind.KW_20);
        double[] before = new double[2];
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (int i = 0; i < 4; i++)
                        kit.wire(kit.node(SOURCE, i), kit.node(DOOR, 6 + i));
                    for (int i = 0; i < 3; i++)
                        kit.wire(kit.node(DOOR, 10 + i), kit.node(MOTOR, i));
                })
                .thenExecuteAfter(160, () -> {
                    double[] m = door.meter;
                    LogUtils.getLogger().info("[pano] meter with a motor: {}", java.util.Arrays.toString(m));
                    kit.near(231, m[0], tolerance, "voltage");
                    kit.near(kit.motor(MOTOR).current, m[3], tolerance * 0.15, "current");
                    helper.assertTrue(m[6] > 200 && m[7] > 3000, "power " + m[6] + " W, " + m[7] + " var");
                    helper.assertTrue(ThreePhaseMeter.powerFactor(m[6], m[7]) < 0.7, "power factor of an idle motor");
                    helper.assertTrue(m[9] > 0, "no energy");
                    before[0] = m[3];
                    before[1] = m[7];
                    for (int i = 0; i < 3; i++)
                        kit.wire(kit.node(DOOR, 10 + i), capacitor.node(CapacitorDevice.PHASES[i]));
                })
                .thenExecuteAfter(100, () -> {
                    double[] m = door.meter;
                    LogUtils.getLogger().info("[pano] meter with a capacitor: {}", java.util.Arrays.toString(m));
                    kit.near(before[1] - 5000, m[7], 350, "reactive power with a capacitor");
                    helper.assertTrue(m[3] < before[0] * 0.75, "current " + before[0] + " A before, " + m[3] + " A now");
                    kit.device(SOURCE, ThreePhaseSourceDevice.class).voltage = 0;
                })
                .thenExecuteAfter(60, () -> helper.assertTrue(door.meter[0] < 5 && door.meter[3] < 1, "still " + door.meter[0] + " V, " + door.meter[3] + " A"))
                .thenSucceed();
    }

    /** Without the supply, motor and capacitor must not keep each other alive. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 400)
    public static void isolatedMotorAndCapacitorFade(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        ContactorAttachment contactor = contactor(kit, PANEL);
        CapacitorDevice capacitor = kit.panel(new BlockPos(4, 2, 5), "capacitor_10kvar");
        kit.motor(MOTOR, MotorKind.KW_20);
        double[] peak = {0};
        helper.onEachTick(() -> { if (helper.getTick() > 5) peak[0] = Math.max(peak[0], kit.motor(MOTOR).volts); });
        BlockPos control = new BlockPos(1, 1, 3);
        kit.battery(control);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(control, 230);
                    kit.wire(kit.plus(control), contactor.node(ContactorAttachment.A1));
                    kit.wire(kit.minus(control), contactor.node(ContactorAttachment.A2));
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(SOURCE, i), contactor.node(ContactorAttachment.LINE[i]));
                        kit.wire(contactor.node(ContactorAttachment.LOAD[i]), kit.node(MOTOR, i));
                        kit.wire(contactor.node(ContactorAttachment.LOAD[i]), capacitor.node(CapacitorDevice.PHASES[i]));
                    }
                })
                .thenExecuteAfter(150, () -> { kit.near(256, kit.motor(MOTOR).rpm, 3, "speed"); peak[0] = 0; kit.volts(control, 0); })
                .thenExecuteAfter(120, () -> {
                    LogUtils.getLogger().info("[pano] peak voltage after disconnecting: {} V", peak[0]);
                    helper.assertTrue(peak[0] < 280, "peak voltage " + peak[0]);
                    helper.assertTrue(kit.motor(MOTOR).volts < 20, "still " + kit.motor(MOTOR).volts + " V");
                })
                .thenSucceed();
    }

    private static ContactorAttachment contactor(Kit kit, BlockPos pos) {
        kit.placePanel(pos);
        kit.use(pos, Switchgear.CONTACTORS.get(ContactorSize.A95).toStack());
        return (ContactorAttachment) kit.attachment(pos);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 700)
    public static void powerFactorRelaySwitchesTheBanks(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        PowerFactorRelayDevice relay = kit.panel(PANEL, "power_factor_relay");
        ContactorAttachment[] contactors = new ContactorAttachment[2];
        CapacitorDevice[] banks = new CapacitorDevice[2];
        for (int i = 0; i < 2; i++) {
            contactors[i] = contactor(kit, new BlockPos(2 + 2 * i, 4, 5));
            banks[i] = kit.panel(new BlockPos(3 + 2 * i, 4, 5), i == 0 ? "capacitor_5kvar" : "capacitor_10kvar");
        }
        kit.motor(MOTOR, MotorKind.KW_20);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.node(SOURCE, 0), relay.node(PowerFactorRelayDevice.L1));
                    kit.wire(kit.node(SOURCE, 1), relay.node(2));
                    kit.wire(kit.node(SOURCE, 2), relay.node(1));
                    kit.wire(kit.node(SOURCE, 0), relay.node(PowerFactorRelayDevice.C));
                    var phases = new com.george_vi.electroenergetics.foundation.nodes.InWorldNode[]{relay.node(PowerFactorRelayDevice.T1), kit.node(SOURCE, 1), kit.node(SOURCE, 2)};
                    for (int i = 0; i < 3; i++) {
                        kit.wire(phases[i], kit.node(MOTOR, i));
                        for (int b = 0; b < 2; b++) {
                            kit.wire(phases[i], contactors[b].node(ContactorAttachment.LINE[i]));
                            kit.wire(contactors[b].node(ContactorAttachment.LOAD[i]), banks[b].node(CapacitorDevice.PHASES[i]));
                        }
                    }
                    for (int b = 0; b < 2; b++) {
                        kit.wire(relay.node(PowerFactorRelayDevice.STEPS[b]), contactors[b].node(ContactorAttachment.A1));
                        kit.wire(contactors[b].node(ContactorAttachment.A2), kit.node(SOURCE, 3));
                    }
                })
                .thenExecuteAfter(600, () -> {
                    LogUtils.getLogger().info("[pano] power factor relay: {} W, {} var, steps {}", relay.shown[0], relay.shown[1], java.util.Arrays.toString(relay.on));
                    helper.assertTrue(relay.on[0] && !relay.on[1], "steps " + java.util.Arrays.toString(relay.on) + " at " + relay.shown[1] + " var");
                    helper.assertTrue(contactors[0].closed, "contactor of the first step");
                    helper.assertTrue(Math.abs(relay.shown[1]) < 1200, "left " + relay.shown[1] + " var");
                })
                .thenSucceed();
    }

    /** Three motors: as before, in star and in delta. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 500)
    public static void starStartsWithAThirdOfTheCurrent(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        BlockPos[] motors = {new BlockPos(2, 1, 6), new BlockPos(4, 1, 6), new BlockPos(6, 1, 6)};
        for (BlockPos motor : motors)
            kit.motor(motor, MotorKind.KW_10);
        double[] peak = new double[3];
        helper.onEachTick(() -> {
            if (helper.getTick() > 5)
                for (int i = 0; i < 3; i++)
                    peak[i] = Math.max(peak[i], kit.motor(motors[i]).current);
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (BlockPos motor : motors)
                        for (int i = 0; i < 3; i++)
                            kit.wire(kit.node(SOURCE, i), kit.node(motor, i));
                    kit.wire(kit.node(motors[1], 4), kit.node(motors[1], 5));
                    kit.wire(kit.node(motors[1], 5), kit.node(motors[1], 6));
                    // U-W2, V-U2, W-V2
                    kit.wire(kit.node(motors[2], 0), kit.node(motors[2], 6));
                    kit.wire(kit.node(motors[2], 1), kit.node(motors[2], 4));
                    kit.wire(kit.node(motors[2], 2), kit.node(motors[2], 5));
                })
                .thenExecuteAfter(300, () -> {
                    LogUtils.getLogger().info("[pano] starting currents, plain, star, delta: {}", java.util.Arrays.toString(peak));
                    for (BlockPos motor : motors)
                        kit.near(256, kit.motor(motor).rpm, 3, "speed of " + motor);
                    kit.near(400, kit.motor(motors[2]).volts, 6, "winding in delta");
                    kit.near(231, kit.motor(motors[1]).volts, 4, "winding in star");
                    kit.near(1, peak[2] / peak[0], 0.15, "delta against plain");
                    kit.near(1 / 3d, peak[1] / peak[0], 0.06, "star against plain");
                    helper.assertFalse(kit.motor(motors[1]).burnt || kit.motor(motors[2]).burnt, "burnt");
                })
                .thenSucceed();
    }

    private static void fill(GameTestHelper helper, BlockPos tank, int amount) {
        var handler = helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, helper.absolutePos(tank), Direction.NORTH);
        helper.assertTrue(handler != null, "the tank has no fluid handler");
        var action = net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        if (amount > 0)
            handler.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, amount), action);
        else
            handler.drain(-amount, action);
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void sensorsSwitch(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos water = new BlockPos(2, 2, 2);
        BlockPos limit = new BlockPos(5, 2, 2);
        BlockPos light = new BlockPos(2, 2, 6);
        BlockPos tower = new BlockPos(6, 1, 6);
        BlockPos siren = new BlockPos(4, 1, 6);
        for (BlockPos pos : new BlockPos[]{water, limit})
            helper.setBlock(pos.south(), Blocks.STONE);
        helper.setBlock(water.south(), com.simibubi.create.AllBlocks.FLUID_TANK.getDefaultState());
        field(helper, water, FieldKind.FLOAT_SWITCH, Direction.NORTH);
        field(helper, limit, FieldKind.LIMIT_SWITCH, Direction.NORTH);
        field(helper, light, FieldKind.LIGHT_SENSOR, Direction.UP);
        field(helper, tower, FieldKind.SIGNAL_TOWER, Direction.UP);
        field(helper, siren, FieldKind.SIREN, Direction.UP);
        kit.battery(S1.above(3));
        BlockPos battery = S1.above(3);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(battery, 24);
                    kit.wire(kit.plus(battery), kit.node(water, 0));
                    kit.wire(kit.node(water, 1), kit.node(tower, 1));
                    kit.wire(kit.node(water, 2), kit.node(tower, 2));
                    kit.wire(kit.plus(battery), kit.node(limit, 0));
                    kit.wire(kit.node(limit, 1), kit.node(siren, 0));
                    kit.wire(kit.node(siren, 1), kit.minus(battery));
                    kit.wire(kit.node(tower, 3), kit.minus(battery));
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(signal(helper, tower) == 4, "tower without water: " + signal(helper, tower));
                    helper.assertTrue(signal(helper, siren) == 0 && signal(helper, limit) == 0, "limit switch is active");
                    fill(helper, water.south(), 8000);
                    helper.setBlock(limit.north(), Blocks.STONE);
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(signal(helper, tower) == 2, "tower with water: " + signal(helper, tower));
                    helper.assertTrue(signal(helper, siren) == 1 && signal(helper, limit) == 1, "limit switch does not see a block");
                    FieldDevice sensor = kit.device(light, FieldDevice.class);
                    BlockPos abs = helper.absolutePos(light);
                    int sky = Math.max(0, helper.getLevel().getBrightness(net.minecraft.world.level.LightLayer.SKY, abs) - helper.getLevel().getSkyDarken());
                    helper.assertTrue(sensor.signal == (sky <= 7 ? 1 : 0), "light sensor at " + sky);
                    fill(helper, water.south(), -8000);
                    helper.setBlock(limit.north(), Blocks.AIR);
                })
                .thenWaitUntil(() -> helper.assertTrue(signal(helper, limit) == 0 && signal(helper, siren) == 0 && signal(helper, tower) == 4, "waiting for the sensors"))
                .thenSucceed();
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 700)
    public static void transferSwitchChangesTheSupply(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos generator = new BlockPos(6, 1, 1);
        BlockPos ats = new BlockPos(4, 2, 5);
        helper.setBlock(SOURCE, Switchgear.SOURCE.get());
        helper.setBlock(generator, Switchgear.SOURCE.get());
        helper.setBlock(ats.south(), Blocks.STONE);
        field(helper, ats, FieldKind.TRANSFER_SWITCH, Direction.NORTH);
        kit.motor(MOTOR, MotorKind.KW_5);
        BlockPos start = new BlockPos(1, 1, 6);
        BlockPos lamp = new BlockPos(3, 1, 7);
        kit.battery(start);
        field(helper, lamp, FieldKind.SIREN, Direction.UP);
        FieldDevice[] device = new FieldDevice[1];
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    device[0] = kit.device(ats, FieldDevice.class);
                    kit.device(generator, ThreePhaseSourceDevice.class).voltage = 0;
                    for (int i = 0; i < 4; i++) {
                        kit.wire(kit.node(SOURCE, i), kit.node(ats, i));
                        kit.wire(kit.node(generator, i), kit.node(ats, 4 + i));
                        if (i < 3)
                            kit.wire(kit.node(ats, 8 + i), kit.node(MOTOR, i));
                    }
                    kit.volts(start, 24);
                    kit.wire(kit.plus(start), kit.node(ats, 12));
                    kit.wire(kit.node(ats, 13), kit.node(lamp, 0));
                    kit.wire(kit.node(lamp, 1), kit.minus(start));
                })
                .thenExecuteAfter(120, () -> {
                    helper.assertTrue(device[0].signal == FieldDevice.MAINS, "supply " + device[0].signal);
                    kit.near(256, kit.motor(MOTOR).rpm, 3, "speed on the mains");
                    helper.assertTrue(signal(helper, lamp) == 0, "generator started for nothing");
                    kit.device(SOURCE, ThreePhaseSourceDevice.class).voltage = 0;
                })
                .thenExecuteAfter(50, () -> {
                    helper.assertTrue(device[0].signal == 0 && signal(helper, lamp) == 1, "does not ask for the generator: " + device[0].signal);
                    kit.device(generator, ThreePhaseSourceDevice.class).voltage = 400;
                })
                .thenExecuteAfter(120, () -> {
                    helper.assertTrue(device[0].signal == FieldDevice.GENERATOR && signal(helper, ats) == 2, "supply " + device[0].signal);
                    kit.near(256, kit.motor(MOTOR).rpm, 3, "speed on the generator");
                    kit.device(SOURCE, ThreePhaseSourceDevice.class).voltage = 400;
                })
                .thenExecuteAfter(60, () -> helper.assertTrue(device[0].signal == FieldDevice.GENERATOR, "went back too early"))
                .thenExecuteAfter(180, () -> {
                    helper.assertTrue(device[0].signal == FieldDevice.MAINS, "supply after the return " + device[0].signal);
                    helper.assertTrue(signal(helper, lamp) == 0, "generator still runs");
                    kit.near(256, kit.motor(MOTOR).rpm, 3, "speed after the return");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void thermostatFollowsTheCabinet(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        ThermostatDevice thermostat = kit.panel(PANEL, "thermostat");
        Cabinets cabinets = Cabinets.of(helper.getLevel());
        BlockPos abs = helper.absolutePos(PANEL);
        kit.click(PANEL, 3.4, 7);
        helper.assertTrue(thermostat.settings[0] == 3, "right side of the dial gives " + thermostat.settings[0]);
        kit.click(PANEL, 6.6, 7);
        helper.assertTrue(thermostat.settings[0] == 2, "left side of the dial gives " + thermostat.settings[0]);
        helper.startSequence()
                .thenExecuteAfter(5, () -> { helper.assertFalse(thermostat.hot, "hot at 25 degrees"); cabinets.setTemperature(abs, 60); })
                .thenExecuteAfter(3, () -> { helper.assertTrue(thermostat.hot, "cold at 60 degrees"); cabinets.setTemperature(abs, 30); })
                .thenExecuteAfter(3, () -> helper.assertFalse(thermostat.hot, "still hot at 30 degrees"))
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void everyNewItemHasARecipe(GameTestHelper helper) {
        java.util.List<String> ids = new java.util.ArrayList<>(java.util.List.of("door_meter", "cabinet_lamp", "cabinet_key", "thermostat", "power_factor_relay",
                "capacitor_2_5kvar", "capacitor_5kvar", "capacitor_10kvar"));
        for (DoorButton button : DoorButton.values())
            ids.add(button.id);
        for (FieldKind kind : FieldKind.values())
            ids.add(kind.id);
        for (String id : ids)
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Switchgear.rl(id)).isPresent(), id + " has no recipe");
        helper.succeed();
    }
}