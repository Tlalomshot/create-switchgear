package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.Cabinets;
import com.switchgear.device.InverterDevice;
import com.switchgear.device.PowerSupplyDevice;
import com.switchgear.device.TransformerPanelDevice;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorBlockEntity;
import com.switchgear.door.DoorDevice;
import com.switchgear.door.DoorState;
import com.switchgear.door.FanKind;
import com.simibubi.create.AllItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Transformers, power supplies, fans, the temperature of cabinets and doors. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class CabinetTests {
    private static final BlockPos S1 = Rig.source(0);
    private static final BlockPos S2 = Rig.source(1);
    private static final BlockPos R1 = Rig.load(0);

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void everyTransformerHasItsVoltage(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.battery(S2);
        List<TransformerPanelDevice> transformers = new ArrayList<>();
        for (TransformerPanelDevice.Kind kind : TransformerPanelDevice.Kind.values()) {
            int i = transformers.size();
            transformers.add(kit.panel(new BlockPos(1 + i % 6, 2 + i / 6, 4), kind.id));
        }
        helper.assertTrue(transformers.size() == 11, transformers.size() + " transformers");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(S1, 400);
                    kit.volts(S2, 230);
                    for (TransformerPanelDevice t : transformers) {
                        BlockPos source = t.kind.primary == 400 ? S1 : S2;
                        kit.wire(kit.plus(source), t.node(TransformerPanelDevice.P1));
                        kit.wire(kit.minus(source), t.node(TransformerPanelDevice.P2));
                    }
                })
                .thenExecuteAfter(30, () -> {
                    for (TransformerPanelDevice t : transformers)
                        kit.near(t.kind.secondary, t.shown[1], t.kind.secondary * 0.01 + 0.06, t.id);
                })
                .thenSucceed();
    }

    // ---- power supplies

    private static void wireSupply(Kit kit, PowerSupplyDevice supply, double watts) {
        kit.wire(kit.plus(S1), supply.node(PowerSupplyDevice.L));
        kit.wire(kit.minus(S1), supply.node(PowerSupplyDevice.N));
        kit.wire(supply.node(PowerSupplyDevice.PLUS), kit.node(R1, 0));
        kit.wire(supply.node(PowerSupplyDevice.MINUS), kit.node(R1, 1));
        kit.ohms(R1, supply.kind.volts * supply.kind.volts / watts);
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void powerSupply12(GameTestHelper helper) {
        powerSupply(helper, PowerSupplyDevice.Kind.V12, false);
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void powerSupply24(GameTestHelper helper) {
        powerSupply(helper, PowerSupplyDevice.Kind.V24, false);
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void powerSupply36(GameTestHelper helper) {
        powerSupply(helper, PowerSupplyDevice.Kind.V36, false);
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void powerSupply48(GameTestHelper helper) {
        powerSupply(helper, PowerSupplyDevice.Kind.V48, false);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 300)
    public static void powerSupplyOnAc(GameTestHelper helper) {
        powerSupply(helper, PowerSupplyDevice.Kind.V24, true);
    }

    private static void powerSupply(GameTestHelper helper, PowerSupplyDevice.Kind kind, boolean ac) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(R1);
        PowerSupplyDevice supply = kit.panel(Kit.A, kind.id);
        double rated = (double) kind.watts / kind.volts;
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    wireSupply(kit, supply, kind.watts);
                    if (ac)
                        kit.ac(S1, 230, 0);
                    else
                        kit.volts(S1, 110); // works on a small mains voltage too
                })
                .thenExecuteAfter(80, () -> {
                    helper.assertTrue(supply.state == PowerSupplyDevice.State.ON, "state " + supply.state);
                    // Positive: the plus terminal really is plus.
                    kit.near(kind.volts * 0.99, supply.shown[1], kind.volts * 0.01, "output voltage");
                    kit.near(rated, supply.shown[2], rated * 0.04, "output current");
                    kit.ohms(R1, 0.01);
                })
                .thenExecuteAfter(15, () -> { helper.assertTrue(supply.state == PowerSupplyDevice.State.OVERLOAD, "short circuit: " + supply.state); kit.ohms(R1, 1000); })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(supply.state == PowerSupplyDevice.State.ON, "did not come back: " + supply.state);
                    kit.near(kind.volts, supply.shown[1], kind.volts * 0.01, "voltage after the short circuit");
                    if (ac)
                        kit.ac(S1, 400, 0);
                    else
                        kit.volts(S1, 400);
                })
                .thenExecuteAfter(20, () -> helper.assertTrue(supply.state == PowerSupplyDevice.State.INPUT_TOO_HIGH, "at 400 V: " + supply.state))
                .thenSucceed();
    }

    /** Without a load nothing empties its capacitor but itself. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void powerSupplyStopsWithoutInput(GameTestHelper helper) {
        stopsWithoutInput(helper, false);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 400)
    public static void powerSupplyStopsWithoutInputOnAc(GameTestHelper helper) {
        stopsWithoutInput(helper, true);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void idleInverterStopsWithoutInput(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        InverterDevice inverter = kit.panel(Kit.A, "inverter");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), inverter.node(InverterDevice.LINE[0]));
                    kit.wire(kit.minus(S1), inverter.node(InverterDevice.LINE[1]));
                    kit.volts(S1, 400);
                    inverter.started = true;
                })
                .thenExecuteAfter(150, () -> {
                    helper.assertTrue(inverter.fault == InverterDevice.Fault.NONE && Math.abs(inverter.shown[0]) > 1, "not running: " + inverter.fault);
                    kit.volts(S1, 0);
                })
                .thenExecuteAfter(80, () -> helper.assertTrue(inverter.fault == InverterDevice.Fault.UNDERVOLTAGE, "runs without power: " + inverter.fault + ", " + inverter.shown[0]))
                .thenSucceed();
    }

    private static void stopsWithoutInput(GameTestHelper helper, boolean ac) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.resistor(R1);
        PowerSupplyDevice supply = kit.panel(Kit.A, "smps_24v");
        Runnable on = () -> { if (ac) kit.ac(S1, 230, 0); else kit.volts(S1, 230); };
        helper.startSequence()
                .thenExecuteAfter(8, () -> { wireSupply(kit, supply, 5); on.run(); })
                .thenExecuteAfter(80, () -> { helper.assertTrue(supply.state == PowerSupplyDevice.State.ON, "state " + supply.state); kit.volts(S1, 0); })
                .thenExecuteAfter(35, () -> {
                    helper.assertTrue(supply.state == PowerSupplyDevice.State.OFF, "with 5 W: " + supply.state);
                    kit.near(0, supply.shown[1], 0.1, "output voltage");
                    kit.ohms(R1, 1_000_000);
                    on.run();
                })
                .thenExecuteAfter(60, () -> { helper.assertTrue(supply.state == PowerSupplyDevice.State.ON, "does not come back: " + supply.state); kit.volts(S1, 0); })
                .thenExecuteAfter(5, () -> { helper.assertTrue(supply.state == PowerSupplyDevice.State.ON, "stops in a short gap"); on.run(); })
                .thenExecuteAfter(40, () -> { helper.assertTrue(supply.state == PowerSupplyDevice.State.ON, "stopped by a short gap"); kit.volts(S1, 0); })
                .thenExecuteAfter(35, () -> helper.assertTrue(supply.state == PowerSupplyDevice.State.OFF, "without a load: " + supply.state))
                .thenSucceed();
    }
    // ---- fans

    /** Puts a panel with a closed door at a position, and the fan on the door. @return the door */
    private static BlockPos doorAt(Kit kit, BlockPos panel) {
        kit.placePanel(panel);
        kit.helper.setBlock(panel.north(), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        return panel.north();
    }

    private static DoorState mountFan(Kit kit, BlockPos door, FanKind kind) {
        touch(kit, door, Switchgear.FANS.get(kind).toStack(), 8, 8);
        DoorState state = kit.device(door, DoorDevice.class).state;
        kit.helper.assertTrue(state.fan == kind, kind + " was not mounted");
        return state;
    }

    @GameTest(template = "empty")
    public static void fansOnlyFitDoors(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        FanKind last = null;
        for (FanKind kind : FanKind.values()) {
            for (FanKind weak : FanKind.values())
                if (kind.strong && !weak.strong && weak.volts == kind.volts)
                    helper.assertTrue(kind.cooling() >= 5 * weak.cooling() && kind.dc == weak.dc, kind + " is not stronger than " + weak);
            helper.assertTrue(kind.retired() || List.of(24, 120, 230, 400).contains(kind.volts), kind + " should be gone");
            if (last != null && last.dc == kind.dc && last.strong == kind.strong)
                helper.assertTrue(kind.watts > last.watts && kind.volts > last.volts && kind.cooling() > last.cooling(), kind + " after " + last);
            last = kind;
            helper.assertTrue(Kit.craftable(helper, kind.id), kind + " has no recipe");
        }
        kit.placePanel(Kit.A);
        kit.use(Kit.A, Switchgear.FANS.get(FanKind.DC_24).toStack());
        var panel = kit.device(Kit.A, com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice.class);
        helper.assertTrue(java.util.Arrays.stream(panel.attachments).allMatch(java.util.Objects::isNull), "a fan went into the panel");

        BlockPos door = doorAt(kit, Kit.B);
        DoorState state = mountFan(kit, door, FanKind.DC_24);
        touch(kit, door, Switchgear.DOOR_LED.toStack(), 8, 11);
        helper.assertFalse(state.hasLed, "an LED on top of the fan");
        ItemStack wrench = AllItems.WRENCH.asStack();
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        Switchgear.DOOR.get().onWrenched(helper.getBlockState(door), new UseOnContext(kit.player, InteractionHand.MAIN_HAND, frontHit(helper, door, 6, 9)));
        helper.assertTrue(state.fan == null, "wrench does not take the fan off");
        touch(kit, door, Switchgear.DOOR_SWITCH.toStack(), 8, 5);
        touch(kit, door, Switchgear.FANS.get(FanKind.STRONG_DC_24).toStack(), 8, 8);
        helper.assertTrue(state.hasSwitch && state.fan == null, "a fan over the switch");
        helper.succeed();
    }

    /** A 24 V fan on a 24 V supply, then with plus and minus swapped. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void dcFanNeedsThePolarity(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        PowerSupplyDevice supply = kit.panel(new BlockPos(4, 2, 5), "smps_24v");
        BlockPos a = doorAt(kit, new BlockPos(6, 2, 5));
        BlockPos b = doorAt(kit, new BlockPos(2, 2, 5));
        DoorState[] fans = new DoorState[2];
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    fans[0] = mountFan(kit, a, FanKind.DC_24);
                    fans[1] = mountFan(kit, b, FanKind.DC_24);
                    kit.wire(kit.plus(S1), supply.node(PowerSupplyDevice.L));
                    kit.wire(kit.minus(S1), supply.node(PowerSupplyDevice.N));
                    kit.volts(S1, 230);
                    kit.wire(supply.node(PowerSupplyDevice.PLUS), kit.node(a, 4));
                    kit.wire(supply.node(PowerSupplyDevice.MINUS), kit.node(a, 5));
                    kit.wire(supply.node(PowerSupplyDevice.PLUS), kit.node(b, 5));
                    kit.wire(supply.node(PowerSupplyDevice.MINUS), kit.node(b, 4));
                })
                .thenExecuteAfter(100, () -> {
                    kit.near(1, fans[0].fanSpeed, 0.05, "fan speed");
                    kit.near(0, fans[1].fanSpeed, 0.001, "speed with the wrong polarity");
                    kit.near(24, fans[1].fanInput, 0.5, "voltage at the second fan");
                    kit.near(1, supply.shown[2], 0.1, "current of two 12 W fans");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 200)
    public static void acFanRunsOnAcAndDcFanDoesNot(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.battery(S2);
        BlockPos a = doorAt(kit, new BlockPos(6, 2, 5));
        BlockPos b = doorAt(kit, new BlockPos(2, 2, 5));
        DoorState[] fans = new DoorState[2];
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    fans[0] = mountFan(kit, a, FanKind.AC_230);
                    fans[1] = mountFan(kit, b, FanKind.STRONG_DC_24);
                    kit.wire(kit.plus(S1), kit.node(a, 4));
                    kit.wire(kit.minus(S1), kit.node(a, 5));
                    kit.wire(kit.plus(S2), kit.node(b, 4));
                    kit.wire(kit.minus(S2), kit.node(b, 5));
                    kit.ac(S1, 230, 0);
                    kit.ac(S2, 24, 0);
                })
                .thenExecuteAfter(60, () -> { kit.near(1, fans[0].fanSpeed, 0.05, "AC fan on AC"); kit.near(0, fans[1].fanSpeed, 0.01, "DC fan on AC"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void overvoltageBurnsAFan(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        BlockPos door = doorAt(kit, Kit.A);
        DoorState[] fan = new DoorState[1];
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    fan[0] = mountFan(kit, door, FanKind.STRONG_DC_24);
                    kit.wire(kit.plus(S1), kit.node(door, 4));
                    kit.wire(kit.minus(S1), kit.node(door, 5));
                    kit.volts(S1, 48);
                })
                .thenExecuteAfter(70, () -> {
                    helper.assertTrue(fan[0].fanBurnt, "24 V fan survived 48 V");
                    kit.volts(S1, 24);
                    mountFan(kit, door, FanKind.STRONG_DC_24);
                })
                .thenExecuteAfter(60, () -> { helper.assertFalse(fan[0].fanBurnt, "the new fan is burnt too"); kit.near(1, fan[0].fanSpeed, 0.05, "speed of the new fan"); })
                .thenSucceed();
    }

    // ---- temperature

    /** Three equal hot cabinets: with a fan in the door, without a door, and behind a closed door. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void fansCoolAndDoorsInsulate(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        BlockPos withFan = new BlockPos(1, 2, 5);
        BlockPos bare = new BlockPos(4, 2, 5);
        BlockPos closed = new BlockPos(7, 2, 5);
        BlockPos fanDoor = doorAt(kit, withFan);
        kit.panel(withFan, "time_relay");
        kit.panel(bare, "time_relay");
        doorAt(kit, closed);
        kit.panel(closed, "time_relay");
        DoorState[] fan = new DoorState[1];
        Cabinets cabinets = Cabinets.of(helper.getLevel());
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    fan[0] = mountFan(kit, fanDoor, FanKind.AC_230);
                    kit.wire(kit.plus(S1), kit.node(fanDoor, 4));
                    kit.wire(kit.minus(S1), kit.node(fanDoor, 5));
                    kit.volts(S1, 230);
                })
                .thenExecuteAfter(60, () -> {
                    for (BlockPos pos : List.of(withFan, bare, closed))
                        cabinets.setTemperature(helper.absolutePos(pos), 85);
                })
                .thenExecuteAfter(200, () -> {
                    float a = cabinets.temperature(helper.absolutePos(withFan));
                    float b = cabinets.temperature(helper.absolutePos(bare));
                    float c = cabinets.temperature(helper.absolutePos(closed));
                    com.mojang.logging.LogUtils.getLogger().info("[pano] after 10 s from 85 degrees: fan {}, bare {}, closed door {}", a, b, c);
                    helper.assertTrue(a < 35, "with a fan: " + a);
                    helper.assertTrue(b > 70 && b < 82, "bare: " + b);
                    helper.assertTrue(c > b + 2, "closed: " + c + ", bare: " + b);
                    kit.near(a, fan[0].temperature, 1, "temperature shown by the fan");
                    // Through an open door it blows into the room.
                    DoorBlock.toggle(helper.getLevel(), helper.absolutePos(fanDoor), helper.getBlockState(fanDoor));
                })
                // What the fan did before still counts in the next update of the cabinet.
                .thenExecuteAfter(25, () -> cabinets.setTemperature(helper.absolutePos(withFan), 85))
                .thenExecuteAfter(100, () -> {
                    float a = cabinets.temperature(helper.absolutePos(withFan));
                    helper.assertTrue(a > 70, "cooled through an open door: " + a);
                })
                .thenSucceed();
    }

    /** A loaded transformer warms the whole cabinet, and heat stops converters and power supplies. */
    /** A held mouse button opens the doors once, instead of slamming them again and again. */
    @GameTest(template = "empty")
    public static void heldButtonOpensOnce(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos[] doors = {new BlockPos(3, 2, 4), new BlockPos(4, 2, 4), new BlockPos(3, 3, 4), new BlockPos(4, 3, 4)};
        for (BlockPos door : doors)
            helper.setBlock(door, Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        Runnable use = () -> {
            BlockPos abs = helper.absolutePos(doors[0]);
            helper.getLevel().getBlockState(abs).useItemOn(ItemStack.EMPTY, helper.getLevel(), kit.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(abs), Direction.NORTH, abs, false));
        };
        helper.startSequence()
                .thenExecuteAfter(8, use)
                .thenExecuteAfter(4, use)
                .thenExecuteAfter(2, () -> {
                    for (BlockPos door : doors)
                        helper.assertTrue(helper.getBlockState(door).getValue(DoorBlock.OPEN), "closed again at " + door);
                })
                .thenExecuteAfter(10, use)
                .thenExecuteAfter(1, () -> helper.assertFalse(helper.getBlockState(doors[3]).getValue(DoorBlock.OPEN), "does not close"))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 500)
    public static void lossesHeatAndHeatStops(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.battery(S2);
        kit.resistor(R1);
        TransformerPanelDevice transformer = kit.panel(Kit.A, "transformer_380_220");
        BlockPos next = Kit.A.above();
        PowerSupplyDevice supply = kit.panel(next, "smps_24v");
        BlockPos other = new BlockPos(1, 2, 4);
        InverterDevice inverter = kit.panel(other, "inverter");
        Cabinets cabinets = Cabinets.of(helper.getLevel());
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(S1, 400);
                    kit.volts(S2, 230);
                    kit.wire(kit.plus(S1), transformer.node(TransformerPanelDevice.P1));
                    kit.wire(kit.minus(S1), transformer.node(TransformerPanelDevice.P2));
                    kit.wire(transformer.node(TransformerPanelDevice.S1), kit.node(R1, 0));
                    kit.wire(transformer.node(TransformerPanelDevice.S2), kit.node(R1, 1));
                    kit.ohms(R1, 230 * 230 / 2500d);
                    kit.wire(kit.plus(S2), supply.node(PowerSupplyDevice.L));
                    kit.wire(kit.minus(S2), supply.node(PowerSupplyDevice.N));
                    kit.wire(kit.plus(S2), inverter.node(InverterDevice.LINE[0]));
                    kit.wire(kit.minus(S2), inverter.node(InverterDevice.LINE[1]));
                    inverter.started = true;
                })
                .thenExecuteAfter(200, () -> {
                    float t = cabinets.temperature(helper.absolutePos(next));
                    helper.assertTrue(t > 26 && t < 32, "neighbour of the transformer after 10 s: " + t);
                    helper.assertTrue(supply.state == PowerSupplyDevice.State.ON && inverter.fault == InverterDevice.Fault.NONE, "not running");
                    cabinets.setTemperature(helper.absolutePos(Kit.A), 95);
                    cabinets.setTemperature(helper.absolutePos(next), 95);
                    cabinets.setTemperature(helper.absolutePos(other), 95);
                })
                .thenExecuteAfter(25, () -> {
                    helper.assertTrue(supply.state == PowerSupplyDevice.State.OVERHEAT, "power supply at 95 degrees: " + supply.state);
                    helper.assertTrue(inverter.fault == InverterDevice.Fault.OVERHEAT, "converter at 95 degrees: " + inverter.fault);
                    inverter.started = false;
                    cabinets.setTemperature(helper.absolutePos(Kit.A), 40);
                    cabinets.setTemperature(helper.absolutePos(next), 40);
                    cabinets.setTemperature(helper.absolutePos(other), 40);
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(supply.state == PowerSupplyDevice.State.ON, "power supply after cooling: " + supply.state);
                    helper.assertTrue(inverter.fault == InverterDevice.Fault.NONE, "converter after cooling: " + inverter.fault);
                })
                .thenSucceed();
    }

    // ---- doors

    private static final BlockPos PANEL = new BlockPos(4, 2, 5);
    private static final BlockPos DOOR = PANEL.north();

    private static BlockHitResult frontHit(GameTestHelper helper, BlockPos pos, double x, double y) {
        BlockPos abs = helper.absolutePos(pos);
        return new BlockHitResult(Vec3.atLowerCornerOf(abs).add(x / 16, y / 16, 13 / 16d), Direction.NORTH, abs, false);
    }

    private static void touch(Kit kit, BlockPos pos, ItemStack stack, double x, double y) {
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        kit.helper.getLevel().getBlockState(kit.helper.absolutePos(pos))
                .useItemOn(stack, kit.helper.getLevel(), kit.player, InteractionHand.MAIN_HAND, frontHit(kit.helper, pos, x, y));
    }

    private static boolean open(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).getValue(DoorBlock.OPEN);
    }

    /** Places doors like a player, by clicking on the fronts of the panels. */
    @GameTest(template = "empty")
    public static void doorsJoinAndOpenTogether(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        List<BlockPos> doors = new ArrayList<>();
        for (int x = 3; x <= 4; x++)
            for (int y = 1; y <= 2; y++) {
                BlockPos panel = new BlockPos(x, y, 5);
                kit.placePanel(panel);
                ItemStack stack = new ItemStack(Switchgear.DOOR.get());
                kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                BlockPos abs = helper.absolutePos(panel);
                stack.useOn(new UseOnContext(kit.player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atLowerCornerOf(abs).add(0.5, 0.5, 11 / 16d), Direction.NORTH, abs, false)));
                doors.add(panel.north());
                BlockState state = helper.getBlockState(panel.north());
                helper.assertTrue(state.is(Switchgear.DOOR.get()) && state.getValue(DoorBlock.FACING) == Direction.NORTH, "door is not before the panel: " + state);
            }
        // Seen from the front, x grows to the left.
        BlockState lowerLeft = helper.getBlockState(new BlockPos(4, 1, 4));
        helper.assertTrue(lowerLeft.getValue(DoorBlock.LEFT) && lowerLeft.getValue(DoorBlock.BOTTOM)
                && !lowerLeft.getValue(DoorBlock.RIGHT) && !lowerLeft.getValue(DoorBlock.TOP), "frame " + lowerLeft);
        BlockPos right = helper.absolutePos(new BlockPos(3, 1, 4));
        BlockState rightState = helper.getLevel().getBlockState(right);
        helper.assertTrue(DoorBlock.leaf(helper.getLevel(), right, rightState).equals(new DoorBlock.Leaf(true, 0, true, false)), "right leaf");
        helper.assertTrue(DoorBlock.leaf(helper.getLevel(), right.east(), rightState).equals(new DoorBlock.Leaf(false, 0, true, false)), "left leaf");
        touch(kit, doors.getFirst(), ItemStack.EMPTY, 3, 14);
        for (BlockPos door : doors)
            helper.assertTrue(open(helper, door), "closed: " + door);
        // A second click only counts after the doors have swung.
        helper.runAfterDelay(12, () -> {
        touch(kit, doors.getLast(), ItemStack.EMPTY, 3, 1);
        for (BlockPos door : doors)
            helper.assertFalse(open(helper, door), "open: " + door);
        // Paint reaches all of them and stays on the item.
        touch(kit, doors.getFirst(), new ItemStack(Items.BLUE_DYE), 3, 14);
        helper.assertTrue(kit.device(doors.getLast(), DoorDevice.class).state.color == DyeColor.BLUE, "paint does not spread");
        helper.succeed();
        });
    }

    /** Rows of every width part in the middle. */
    @GameTest(template = "empty")
    public static void doorsPartInTheMiddle(GameTestHelper helper) {
        // Seen from the front, from left to right: hinge side and distance to the hinges.
        String[] expected = {"L0", "L0 R0", "L0 L1 R0", "L0 L1 R1 R0", "L0 L1 L2 R1 R0"};
        for (int width = 1; width <= 5; width++) {
            helper.setBlock(new BlockPos(6 - width, 2, 4), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
            List<String> found = new ArrayList<>();
            int inner = 0;
            for (int i = 0; i < width; i++) {
                BlockPos pos = helper.absolutePos(new BlockPos(5 - i, 2, 4));
                DoorBlock.Leaf leaf = DoorBlock.leaf(helper.getLevel(), pos, helper.getLevel().getBlockState(pos));
                found.add((leaf.right() ? "R" : "L") + leaf.distance());
                inner += leaf.inner() ? 1 : 0;
            }
            helper.assertTrue(String.join(" ", found).equals(expected[width - 1]) && inner == Math.min(2, width), "leaves of " + width + " doors: " + found + ", " + inner + " inner");
        }
        helper.succeed();
    }

    /** An LED lights at the voltage it is set to, not at the next lower one. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void ledNeedsItsVoltage(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.placePanel(PANEL);
        helper.setBlock(DOOR, Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        DoorState[] door = new DoorState[1];
        var sequence = helper.startSequence().thenExecuteAfter(8, () -> {
            door[0] = kit.device(DOOR, DoorDevice.class).state;
            touch(kit, DOOR, Switchgear.DOOR_LED.toStack(), 8, 11);
            kit.wire(kit.plus(S1), kit.node(DOOR, 2));
            kit.wire(kit.node(DOOR, 3), kit.minus(S1));
        });
        for (int i = 1; i < DoorState.LED_VOLTAGES.length; i++) {
            int setting = i;
            sequence = sequence.thenExecute(() -> { door[0].ledVoltage = setting; kit.volts(S1, DoorState.LED_VOLTAGES[setting - 1]); })
                    .thenExecuteAfter(15, () -> {
                        helper.assertTrue(door[0].ledBrightness == 0, door[0].ledVolts() + " V LED lights at " + door[0].ledInput);
                        kit.volts(S1, door[0].ledVolts());
                    })
                    .thenExecuteAfter(15, () -> helper.assertTrue(door[0].ledBrightness == 1 && !door[0].ledBurnt, door[0].ledVolts() + " V LED: " + door[0].ledBrightness));
        }
        sequence.thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void doorSwitchAndLed(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        kit.placePanel(PANEL);
        helper.setBlock(DOOR, Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        DoorState[] door = new DoorState[1];
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    door[0] = kit.device(DOOR, DoorDevice.class).state;
                    touch(kit, DOOR, Switchgear.DOOR_SWITCH.toStack(), 8, 5);
                    touch(kit, DOOR, Switchgear.DOOR_LED.toStack(), 8, 11);
                    helper.assertTrue(door[0].hasSwitch && door[0].hasLed, "fixtures are not mounted");
                    touch(kit, DOOR, ItemStack.EMPTY, 8, 11);
                    helper.assertTrue(door[0].ledVolts() == 230, "a click sets the LED to " + door[0].ledVolts());
                    kit.slideDoor(DOOR, 2, 1);
                    helper.assertTrue(door[0].ledVolts() == 24, "LED is set to " + door[0].ledVolts());
                    touch(kit, DOOR, new ItemStack(Items.RED_DYE), 8, 11);
                    helper.assertTrue(door[0].ledColor == DyeColor.RED && door[0].color == null, "LED color");
                    helper.assertFalse(open(helper, DOOR), "using the fixtures opened the door");

                    DoorBlock block = Switchgear.DOOR.get();
                    BlockPos abs = helper.absolutePos(DOOR);
                    helper.assertTrue(block.getNodePositions(helper.getLevel(), abs, helper.getBlockState(DOOR)).size() == 4, "terminals");
                    helper.assertFalse(block.isNodeAccessible(helper.getLevel(), abs, helper.getBlockState(DOOR), 0), "terminals of a closed door");
                    // Plus, switch, LED, minus.
                    kit.volts(S1, 24);
                    kit.wire(kit.plus(S1), kit.node(DOOR, 0));
                    kit.wire(kit.node(DOOR, 1), kit.node(DOOR, 2));
                    kit.wire(kit.node(DOOR, 3), kit.minus(S1));
                })
                .thenExecuteAfter(15, () -> { helper.assertTrue(door[0].ledBrightness == 0, "lit while the switch is off"); touch(kit, DOOR, ItemStack.EMPTY, 8, 5); })
                .thenExecuteAfter(15, () -> {
                    helper.assertTrue(door[0].switchOn && door[0].ledBrightness == 1, "brightness " + door[0].ledBrightness);
                    var be = (DoorBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(DOOR));
                    helper.assertTrue(be.state == door[0], "the block entity does not follow");
                    var drops = Block.getDrops(helper.getBlockState(DOOR), helper.getLevel(), helper.absolutePos(DOOR), be, kit.player, AllItems.WRENCH.asStack());
                    helper.assertTrue(drops.stream().anyMatch(s -> s.is(Switchgear.DOOR_SWITCH.get()))
                            && drops.stream().anyMatch(s -> s.is(Switchgear.DOOR_LED.get())), "drops " + drops);
                    DoorDevice copy = new DoorDevice(helper.getLevel(), helper.absolutePos(DOOR), null, Switchgear.DOOR_DEVICE.get());
                    var saved = new net.minecraft.nbt.CompoundTag();
                    kit.device(DOOR, DoorDevice.class).write(saved);
                    copy.read(saved);
                    var again = new net.minecraft.nbt.CompoundTag();
                    copy.write(again);
                    helper.assertTrue(saved.equals(again), "saved data differs");
                    kit.volts(S1, 230);
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(door[0].ledBurnt && door[0].ledBrightness == 0, "24 V LED survived 230 V");
                    touch(kit, DOOR, Switchgear.DOOR_LED.toStack(), 8, 11);
                    helper.assertFalse(door[0].ledBurnt, "burnt LED was not replaced");
                    kit.volts(S1, 24);
                    // A wrench takes the switch off.
                    ItemStack wrench = AllItems.WRENCH.asStack();
                    kit.player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
                    Switchgear.DOOR.get().onWrenched(helper.getBlockState(DOOR), new UseOnContext(kit.player, InteractionHand.MAIN_HAND, frontHit(helper, DOOR, 8, 5)));
                    helper.assertTrue(!door[0].hasSwitch && door[0].hasLed, "wrench");
                })
                .thenExecuteAfter(10, () -> helper.assertTrue(door[0].ledBrightness == 0, "lit without a switch"))
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void doorRecipes(GameTestHelper helper) {
        for (String id : List.of("panel_door", "door_switch", "door_led"))
            helper.assertTrue(Kit.craftable(helper, id), id + " has no recipe");
        helper.setBlock(DOOR, Blocks.AIR);
        helper.succeed();
    }
}