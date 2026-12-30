package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.cable.CableDraft;
import com.switchgear.cable.CableEntryDevice;
import com.switchgear.cable.CableKind;
import com.switchgear.device.Cabinets;
import com.switchgear.device.ThreePhaseTransformerDevice;
import com.switchgear.device.PhaseRelayDevice;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorDevice;
import com.switchgear.motor.MotorKind;
import com.switchgear.rcd.RcdAttachment;
import com.switchgear.rcd.RcdType;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketDevice;
import com.switchgear.socket.SocketKind;
import com.george_vi.electroenergetics.CEEDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Dry type transformers, the five core cable, sockets and plugs. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class CableTests {
    private static final BlockPos S1 = Rig.source(0);

    // ---- transformers

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 200)
    public static void dryUp(GameTestHelper helper) {
        transform(helper, ThreePhaseTransformerDevice.Kind.DRY, true);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 200)
    public static void dryDown(GameTestHelper helper) {
        transform(helper, ThreePhaseTransformerDevice.Kind.DRY, false);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 200)
    public static void radiatorUp(GameTestHelper helper) {
        transform(helper, ThreePhaseTransformerDevice.Kind.RADIATOR, true);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 200)
    public static void oilUp(GameTestHelper helper) {
        transform(helper, ThreePhaseTransformerDevice.Kind.OIL, true);
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 200)
    public static void oilDown(GameTestHelper helper) {
        transform(helper, ThreePhaseTransformerDevice.Kind.OIL, false);
    }

    /** Fed without its neutral, loaded with 80 percent. From 400 to 690 V, or the other way round. */
    private static void transform(GameTestHelper helper, ThreePhaseTransformerDevice.Kind kind, boolean up) {
        Kit kit = new Kit(helper);
        kit.supply();
        ThreePhaseTransformerDevice transformer = kit.panel(Kit.A, kind.id);
        PhaseRelayDevice relay = kit.panel(Kit.A.above(), "phase_relay");
        for (int i = 0; i < 3; i++)
            kit.resistor(Rig.load(i));
        int[] in = up ? ThreePhaseTransformerDevice.LINE : ThreePhaseTransformerDevice.LOAD;
        int[] out = up ? ThreePhaseTransformerDevice.LOAD : ThreePhaseTransformerDevice.LINE;
        int neutral = up ? ThreePhaseTransformerDevice.N_OUT : ThreePhaseTransformerDevice.N_IN;
        double volts = up ? 690 : 400;
        double watts = 0.8 * kind.watts;
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wireSupply();
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.plus(Rig.source(i)), transformer.node(in[i]));
                        kit.wire(transformer.node(out[i]), kit.node(Rig.load(i), 0));
                        kit.wire(kit.node(Rig.load(i), 1), transformer.node(neutral));
                        kit.wire(transformer.node(out[i]), relay.node(3 - i));
                        kit.ohms(Rig.load(i), volts * volts / watts);
                    }
                    kit.supplyAc((up ? 400 : 690) / Math.sqrt(3), 1);
                })
                .thenExecuteAfter(80, () -> {
                    for (int i = 0; i < 3; i++) {
                        kit.near(volts / Math.sqrt(3), relay.shown[i], volts * 0.025, "phase " + i);
                        kit.near(watts / (Math.sqrt(3) * 690), transformer.shown[3 + i], watts / 12_000, "current " + i);
                    }
                    kit.near(400, transformer.shown[6], 12, "upper side");
                    helper.assertFalse(transformer.overheated, "overheated at 80 % load");
                    // The phase sequence stays the same, or motors would turn the other way.
                    helper.assertTrue(relay.shown[3] > 0, "sequence: " + relay.shown[3]);
                })
                .thenSucceed();
    }

    /** What 690 V are for: the windings of a motor in star get their 400 V, for full power. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 400)
    public static void motorInStarOn690Volts(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos source = new BlockPos(1, 1, 1);
        BlockPos motor = new BlockPos(6, 1, 6);
        helper.setBlock(source, Switchgear.SOURCE.get());
        ThreePhaseTransformerDevice transformer = kit.panel(Kit.A, ThreePhaseTransformerDevice.Kind.OIL.id);
        kit.motor(motor, MotorKind.KW_5);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.node(source, i), transformer.node(ThreePhaseTransformerDevice.LINE[i]));
                        kit.wire(transformer.node(ThreePhaseTransformerDevice.LOAD[i]), kit.node(motor, i));
                    }
                    kit.wire(kit.node(motor, 4), kit.node(motor, 5));
                    kit.wire(kit.node(motor, 5), kit.node(motor, 6));
                })
                .thenExecuteAfter(160, () -> {
                    kit.near(256, kit.motor(motor).rpm, 3, "speed");
                    kit.near(398, kit.motor(motor).volts, 10, "voltage of a winding");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 700)
    public static void dryTransformerNeedsCoolAir(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.supply();
        ThreePhaseTransformerDevice transformer = kit.panel(Kit.A, "transformer_3p_400_690_dry");
        for (int i = 0; i < 3; i++)
            kit.resistor(Rig.load(i));
        Cabinets cabinets = Cabinets.of(helper.getLevel());
        BlockPos abs = helper.absolutePos(Kit.A);
        boolean[] hot = {false};
        helper.onEachTick(() -> { if (hot[0]) cabinets.setTemperature(abs, 105); });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wireSupply();
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.plus(Rig.source(i)), transformer.node(ThreePhaseTransformerDevice.LINE[i]));
                        kit.wire(transformer.node(ThreePhaseTransformerDevice.LOAD[i]), kit.node(Rig.load(i), 0));
                        kit.wire(kit.node(Rig.load(i), 1), transformer.node(ThreePhaseTransformerDevice.N_OUT));
                        kit.ohms(Rig.load(i), 690 * 690 / 15_000d);
                    }
                    kit.supplyAc(400 / Math.sqrt(3), 1);
                })
                .thenExecuteAfter(200, () -> {
                    float t = cabinets.temperature(abs);
                    helper.assertTrue(t > 28 && t < 36, "cabinet after 10 s at full load: " + t);
                    helper.assertFalse(transformer.overheated, "overheated in cool air");
                    hot[0] = true;
                })
                .thenWaitUntil(() -> helper.assertTrue(transformer.overheated, "waiting for the cut-out in hot air"))
                .thenExecute(() -> { hot[0] = false; cabinets.setTemperature(abs, 25); })
                .thenExecuteAfter(30, () -> kit.near(0, transformer.shown[0], 0.5, "voltage while off"))
                .thenSucceed();
    }

    // ---- cable

    private static final BlockPos LEFT = new BlockPos(7, 2, 5);
    private static final BlockPos RIGHT = new BlockPos(1, 2, 5);

    private static void useOn(Bench kit, BlockPos pos, ItemStack stack, Vec3 local, Direction face) {
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos abs = kit.helper.absolutePos(pos);
        stack.useOn(new UseOnContext(kit.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atLowerCornerOf(abs).add(local), face, abs, false)));
    }

    /** Clicks on one terminal of a block. The box of a motor is opened for that. */
    private static void click(Bench kit, BlockPos pos, ItemStack stack, int id) {
        var level = kit.helper.getLevel();
        BlockPos abs = kit.helper.absolutePos(pos);
        if (level.getBlockEntity(abs) instanceof com.switchgear.motor.MotorBlockEntity motor)
            motor.boxOpen = true;
        var state = level.getBlockState(abs);
        useOn(kit, pos, stack, ((com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock<?>) state.getBlock()).getNodePositions(level, abs, state).get(id), Direction.NORTH);
    }

    /** The first terminals of a machine, one after the other */
    private static void choose(Bench kit, BlockPos pos, ItemStack stack, int count) {
        for (int i = 0; i < count; i++)
            click(kit, pos, stack, i);
    }

    // ---- cables to single terminals

    private static List<com.switchgear.cable.SplitCables.Cable> cablesAt(GameTestHelper helper, BlockPos pos) {
        BlockPos abs = helper.absolutePos(pos);
        return com.switchgear.cable.SplitCables.get(helper.getLevel()).all().stream()
                .filter(cable -> cable.cores().stream().anyMatch(core -> core.node1().sourcePos().equals(abs) || core.node2().sourcePos().equals(abs))).toList();
    }

    private static int pieces(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(SOCKET)).inflate(6)).stream()
                .filter(e -> e.getItem().is(Switchgear.CABLE_PIECE.get())).mapToInt(e -> e.getItem().getCount()).sum();
    }

    /** From the terminals of a socket to those of a motor. The order decides which way it turns, and all cores go together. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 500)
    public static void cableCoreByCore(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.supply();
        socket(kit, SOCKET, SocketKind.THREE_PHASE);
        kit.motor(MACHINE, MotorKind.THREE_PHASE);
        int earth = MotorKind.THREE_PHASE.earthNode();
        var wires = com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData.load(helper.getLevel());
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wireSupply();
                    for (int i = 0; i < 3; i++)
                        kit.wire(kit.plus(Rig.source(i)), kit.node(SOCKET, i));
                    kit.wire(kit.minus(S1), kit.node(SOCKET, 3));
                    kit.supplyAc(230, 1);
                    ItemStack spool = Switchgear.CABLE_SPOOL.toStack();
                    for (int id : new int[]{0, 1, 2, 4})
                        click(kit, SOCKET, spool, id);
                    var draft = spool.get(Switchgear.CABLE_DRAFT.get());
                    helper.assertTrue(draft.ready() && draft.firstCores().equals(List.of(0, 1, 2, 4)), "the first end is " + draft);
                    click(kit, MACHINE, spool, 0);
                    click(kit, MACHINE, spool, 0);
                    helper.assertTrue(spool.get(Switchgear.CABLE_DRAFT.get()).second().size() == 1, "the same terminal counts twice");
                    for (int id : new int[]{1, 2, earth})
                        click(kit, MACHINE, spool, id);
                    helper.assertTrue(spool.isEmpty() && cablesAt(helper, MACHINE).size() == 1, "was not connected");
                    for (int i = 0; i < 3; i++)
                        helper.assertTrue(wires.isConnected(kit.node(SOCKET, i), kit.node(MACHINE, i)), "core " + i + " ends somewhere else");
                    helper.assertTrue(wires.isConnected(kit.node(SOCKET, 4), kit.node(MACHINE, earth)), "no earth");
                })
                .thenExecuteAfter(60, () -> {
                    kit.near(128, kit.motor(MACHINE).rpm, 2, "speed");
                    // One core that nobody sees takes the others along.
                    wires.removeConnection(new com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection(kit.node(SOCKET, 0), kit.node(MACHINE, 0)));
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(cablesAt(helper, MACHINE).isEmpty() && wires.getConnections(kit.node(MACHINE, 1)).isEmpty() && wires.getConnections(kit.node(MACHINE, earth)).isEmpty(), "some cores stay");
                    // One for every block, as with other wires.
                    helper.assertTrue(pieces(helper) >= 3 && pieces(helper) <= 5, pieces(helper) + " pieces of the cable on the floor");
                    kit.near(0, kit.motor(MACHINE).rpm, 0.1, "speed without the cable");
                    // Two phases swapped, and without an earth: the last terminal once more ends it.
                    ItemStack spool = Switchgear.CABLE_SPOOL.toStack();
                    for (int id : new int[]{1, 0, 2, 2})
                        click(kit, SOCKET, spool, id);
                    helper.assertTrue(spool.get(Switchgear.CABLE_DRAFT.get()).ready(), "the first end goes on");
                    choose(kit, MACHINE, spool, 3);
                    helper.assertTrue(spool.isEmpty(), "three cores were not connected");
                })
                .thenExecuteAfter(80, () -> {
                    kit.near(-128, kit.motor(MACHINE).rpm, 2, "speed with two phases swapped");
                    helper.setBlock(MACHINE, Blocks.AIR);
                })
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(cablesAt(helper, SOCKET).isEmpty() && wires.getConnections(kit.node(SOCKET, 1)).stream().noneMatch(c -> c.isAny(kit.node(MACHINE, 0))), "the cable outlives the motor");
                    helper.assertTrue(pieces(helper) >= 6 && pieces(helper) <= 10, pieces(helper) + " pieces after the motor was broken");
                })
                .thenSucceed();
    }

    /** From the cable terminal of an entry to a machine. Neutral and earth find their cores by their names. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void cableFromAnEntryToAMotor(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        CableEntryDevice entry = kit.panel(LEFT, "cable_entry");
        kit.motor(MACHINE, MotorKind.SINGLE_1_5);
        BlockPos heater = new BlockPos(2, 1, 6);
        kit.resistor(heater);
        int earth = MotorKind.SINGLE_1_5.earthNode();
        var wires = com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData.load(helper.getLevel());
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), entry.node(CableEntryDevice.CORE_NODES[0]));
                    kit.wire(kit.minus(S1), entry.node(CableEntryDevice.CORE_NODES[3]));
                    kit.volts(S1, 230);
                    ItemStack spool = Switchgear.CABLE_SPOOL.toStack();
                    useOn(kit, LEFT, spool, ENTRY, Direction.NORTH);
                    choose(kit, MACHINE, spool, 2);
                    helper.assertTrue(spool.get(Switchgear.CABLE_DRAFT.get()).secondCores().equals(List.of(0, 3)), "cores " + spool.get(Switchgear.CABLE_DRAFT.get()).secondCores());
                    click(kit, MACHINE, spool, earth);
                    helper.assertTrue(spool.isEmpty() && cablesAt(helper, MACHINE).size() == 1, "was not connected");
                    helper.assertTrue(wires.isConnected(entry.cableNode(), kit.node(MACHINE, 1)) && wires.isConnected(entry.node(CableEntryDevice.CORE_NODES[3]), kit.node(MACHINE, 1)), "wrong ends");

                    // Two cores to a heater, finished by a second click. One terminal alone is no cable.
                    ItemStack other = Switchgear.CABLE_SPOOL.toStack();
                    click(kit, heater, other, 0);
                    click(kit, heater, other, 0);
                    helper.assertFalse(other.get(Switchgear.CABLE_DRAFT.get()).ready(), "one core is enough");
                    click(kit, heater, other, 1);
                    click(kit, heater, other, 1);
                    useOn(kit, LEFT, other, ENTRY, Direction.NORTH);
                    helper.assertTrue(other.isEmpty() && cablesAt(helper, heater).size() == 1, "the heater was not connected");
                    var copy = com.switchgear.cable.SplitCables.get(helper.getLevel()).save(new net.minecraft.nbt.CompoundTag(), helper.getLevel().registryAccess());
                    helper.assertTrue(copy.getList("Cables", net.minecraft.nbt.Tag.TAG_COMPOUND).size() >= 2, "not saved");
                })
                .thenExecuteAfter(60, () -> {
                    kit.near(128, kit.motor(MACHINE).rpm, 1, "speed");
                    helper.assertTrue(cablesAt(helper, MACHINE).size() == 1 && cablesAt(helper, heater).size() == 1, "the cables did not stay");
                })
                .thenSucceed();
    }

    /** Three cores for a motor of one phase, two for a heater. Each end is complete as soon as the cores are used up. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void thinCablesToMachines(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        CableEntryDevice entry = kit.panel(LEFT, "cable_entry");
        kit.motor(MACHINE, MotorKind.SINGLE_1_5);
        BlockPos heater = new BlockPos(2, 1, 6);
        kit.resistor(heater);
        int earth = MotorKind.SINGLE_1_5.earthNode();
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), entry.node(CableEntryDevice.CORE_NODES[0]));
                    kit.wire(kit.minus(S1), entry.node(CableEntryDevice.CORE_NODES[3]));
                    kit.volts(S1, 230);
                    ItemStack three = Switchgear.CABLE_SPOOLS.get(CableKind.THREE).toStack(), two = Switchgear.CABLE_SPOOLS.get(CableKind.TWO).toStack();
                    for (int id : new int[]{earth, 0, 1})
                        click(kit, MACHINE, three, id);
                    var draft = three.get(Switchgear.CABLE_DRAFT.get());
                    helper.assertTrue(draft.ready() && draft.firstCores().equals(List.of(4, 0, 3)), "three cores: " + draft);
                    useOn(kit, LEFT, three, ENTRY, Direction.NORTH);
                    useOn(kit, LEFT, two, ENTRY, Direction.NORTH);
                    helper.assertTrue(two.get(Switchgear.CABLE_DRAFT.get()).firstCores().equals(List.of(0, 3)), "two cores: " + two.get(Switchgear.CABLE_DRAFT.get()));
                    choose(kit, heater, two, 2);
                    helper.assertTrue(three.isEmpty() && two.isEmpty() && cablesAt(helper, MACHINE).size() == 1 && cablesAt(helper, heater).size() == 1, "not connected");
                    helper.assertTrue(cablesAt(helper, heater).getFirst().cores().size() == 2 && cablesAt(helper, MACHINE).getFirst().cores().size() == 3, "wrong number of cores");
                })
                .thenExecuteAfter(60, () -> {
                    kit.near(128, kit.motor(MACHINE).rpm, 1, "speed");
                    kit.near(230, Math.abs(kit.voltage(heater)), 5, "volts at the heater");
                    helper.setBlock(heater, Blocks.AIR);
                })
                .thenExecuteAfter(10, () -> helper.assertTrue(cablesAt(helper, heater).isEmpty() && helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(heater)).inflate(6)).stream()
                        .anyMatch(e -> e.getItem().is(Switchgear.CABLE_PIECES.get(CableKind.TWO).get())), "no piece of the thin cable"))
                .thenSucceed();
    }

    /** From entry to entry: L1, L2, L3 and PE arrive, N does not. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void fourCoresHaveNoNeutral(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        CableEntryDevice a = kit.panel(LEFT, "cable_entry");
        CableEntryDevice b = kit.panel(RIGHT, "cable_entry");
        BlockPos earth = new BlockPos(2, 1, 6), neutral = new BlockPos(4, 1, 6);
        kit.resistor(earth);
        kit.resistor(neutral);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    ItemStack spool = Switchgear.CABLE_SPOOLS.get(CableKind.FOUR).toStack();
                    useOn(kit, LEFT, spool, ENTRY, Direction.NORTH);
                    useOn(kit, RIGHT, spool, ENTRY, Direction.NORTH);
                    helper.assertTrue(spool.isEmpty(), "not connected");
                    kit.wire(kit.plus(S1), a.node(CableEntryDevice.CORE_NODES[2]));
                    kit.wire(kit.minus(S1), a.node(CableEntryDevice.CORE_NODES[3]));
                    kit.wire(kit.minus(S1), a.node(CableEntryDevice.CORE_NODES[4]));
                    kit.wire(b.node(CableEntryDevice.CORE_NODES[2]), kit.node(earth, 0));
                    kit.wire(b.node(CableEntryDevice.CORE_NODES[4]), kit.node(earth, 1));
                    kit.wire(b.node(CableEntryDevice.CORE_NODES[2]), kit.node(neutral, 0));
                    kit.wire(b.node(CableEntryDevice.CORE_NODES[3]), kit.node(neutral, 1));
                    kit.volts(S1, 100);
                    // The last core becomes the neutral when that is asked for.
                    CableDraft draft = CableDraft.start(CableKind.FOUR);
                    for (int core : new int[]{3, -1, -1, -1})
                        draft = draft.next() < 0 ? draft : draft.with(kit.node(earth, draft.first().size()), core);
                    helper.assertTrue(draft.firstCores().equals(List.of(3, 0, 1, 2)) && draft.next() < 0, "cores " + draft.firstCores());
                })
                .thenExecuteAfter(40, () -> {
                    kit.near(100, Math.abs(kit.voltage(earth)), 3, "volts over the earth core");
                    kit.near(0, Math.abs(kit.voltage(neutral)), 1, "volts over the neutral");
                })
                .thenSucceed();
    }

    private static void pullCable(Kit kit, BlockPos a, Vec3 atA, BlockPos b, Vec3 atB) {
        ItemStack spool = Switchgear.CABLE_SPOOL.toStack();
        useOn(kit, a, spool, atA, Direction.NORTH);
        kit.helper.assertTrue(spool.has(CEEDataComponents.SELECTED_NODE), "the first end was not accepted");
        useOn(kit, b, spool, atB, Direction.NORTH);
        kit.helper.assertTrue(spool.isEmpty(), "the second end was not accepted");
    }

    private static final Vec3 ENTRY = new Vec3(0.5, 3 / 16d, 11 / 16d);

    @GameTest(template = "empty", timeoutTicks = 700)
    public static void oneCableCarriesFiveCores(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.supply();
        for (int i = 0; i < 3; i++)
            kit.resistor(Rig.load(i));
        CableEntryDevice a = kit.panel(LEFT, "cable_entry");
        CableEntryDevice b = kit.panel(RIGHT, "cable_entry");
        BlockPos earth = new BlockPos(4, 1, 5);
        kit.resistor(earth);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    ItemStack spool = Switchgear.CABLE_SPOOL.toStack();
                    useOn(kit, S1, spool, new Vec3(0.5, 0.5, 0.5), Direction.NORTH);
                    helper.assertFalse(spool.has(CEEDataComponents.SELECTED_NODE), "the cable fits a battery");
                    useOn(kit, LEFT, spool, new Vec3(4 / 16d, 13 / 16d, 11 / 16d), Direction.NORTH);
                    helper.assertFalse(spool.has(CEEDataComponents.SELECTED_NODE), "the cable fits a single terminal");
                    pullCable(kit, LEFT, ENTRY, RIGHT, ENTRY);

                    kit.wireSupply();
                    kit.supplyVolts(230);
                    for (int i = 0; i < 3; i++) {
                        kit.volts(Rig.source(i), 200 + 10 * i);
                        kit.wire(kit.plus(Rig.source(i)), a.node(CableEntryDevice.CORE_NODES[i]));
                        kit.wire(b.node(CableEntryDevice.CORE_NODES[i]), kit.node(Rig.load(i), 0));
                        kit.wire(kit.node(Rig.load(i), 1), b.node(CableEntryDevice.CORE_NODES[3]));
                        kit.ohms(Rig.load(i), 23);
                    }
                    kit.wire(kit.minus(S1), a.node(CableEntryDevice.CORE_NODES[3]));
                    // The earth core on its own: from L1 at the far end back to the neutral.
                    kit.wire(b.node(CableEntryDevice.CORE_NODES[0]), kit.node(earth, 0));
                    kit.wire(kit.node(earth, 1), b.node(CableEntryDevice.CORE_NODES[4]));
                    kit.wire(a.node(CableEntryDevice.CORE_NODES[4]), kit.minus(S1));
                    kit.ohms(earth, 100);
                })
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(a.shown[3] == 1 && b.shown[3] == 1, "cables " + a.shown[3] + " and " + b.shown[3]);
                    // Every core keeps its own voltage.
                    for (int i = 0; i < 3; i++)
                        kit.near(200 + 10 * i, b.shown[i], 1.5, "voltage of L" + (i + 1) + " at the far end");
                    var earthing = kit.device(earth, com.george_vi.electroenergetics.content.electronic_components.resistor.ResistorDevice.class);
                    helper.assertTrue(earthing != null, "no resistor");
                    kit.ohms(Rig.load(1), 0.5);
                })
                .thenWaitUntil(() -> helper.assertTrue(a.shown[3] == 0 && b.shown[3] == 0, "waiting for the cable to melt at 400 A"))
                .thenExecuteAfter(15, () -> kit.near(0, b.shown[0], 0.5, "voltage behind the melted cable"))
                .thenSucceed();
    }

    // ---- sockets

    private static final BlockPos SOCKET = new BlockPos(4, 2, 3);
    private static final BlockPos MACHINE = new BlockPos(4, 1, 6);

    private static SocketDevice socket(Bench kit, BlockPos pos, SocketKind kind) {
        kit.helper.setBlock(pos, Switchgear.SOCKETS.get(kind).get().defaultBlockState().setValue(SocketBlock.FACING, Direction.NORTH));
        return kit.device(pos, SocketDevice.class);
    }

    private static void useSocket(Bench kit, BlockPos pos, ItemStack stack) {
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos abs = kit.helper.absolutePos(pos);
        kit.helper.getLevel().getBlockState(abs).useItemOn(stack, kit.helper.getLevel(), kit.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs), Direction.NORTH, abs, false));
    }

    private static int plugsOnTheFloor(GameTestHelper helper, SocketKind kind) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(SOCKET)).inflate(4)).stream()
                .filter(e -> e.getItem().is(Switchgear.PLUGS.get(kind).get())).mapToInt(e -> e.getItem().getCount()).sum();
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 400)
    public static void plugRunsAThreePhaseMotor(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.supply();
        SocketDevice socket = socket(kit, SOCKET, SocketKind.THREE_PHASE);
        kit.motor(MACHINE, MotorKind.THREE_PHASE);
        ItemStack plug = Switchgear.PLUGS.get(SocketKind.THREE_PHASE).toStack();
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wireSupply();
                    for (int i = 0; i < 3; i++)
                        kit.wire(kit.plus(Rig.source(i)), kit.node(SOCKET, i));
                    kit.wire(kit.minus(S1), kit.node(SOCKET, 3));
                    kit.supplyAc(230, 1);

                    useSocket(kit, SOCKET, plug);
                    helper.assertTrue(socket.machine() == null && plug.getCount() == 1, "plugged in without a machine");
                    ItemStack wrong = Switchgear.PLUGS.get(SocketKind.SINGLE_PHASE).toStack();
                    choose(kit, MACHINE, wrong, 2);
                    useSocket(kit, SOCKET, wrong);
                    helper.assertTrue(socket.machine() == null && wrong.getCount() == 1, "a single phase plug fits a three phase socket");
                    // Two of three terminals are not enough.
                    choose(kit, MACHINE, plug, 2);
                    useSocket(kit, SOCKET, plug);
                    helper.assertTrue(socket.machine() == null && plug.getCount() == 1, "plugged in without L3");
                    plug.remove(Switchgear.PLUG_MACHINE.get());
                    plug.remove(Switchgear.PLUG_NODES.get());

                    choose(kit, MACHINE, plug, plug.is(Switchgear.PLUGS.get(SocketKind.THREE_PHASE).get()) ? 3 : 2);
                    helper.assertTrue(plug.has(Switchgear.PLUG_MACHINE.get()), "the plug does not fit the motor");
                    useSocket(kit, SOCKET, plug);
                    helper.assertTrue(socket.machine() != null && plug.isEmpty(), "was not plugged in");
                })
                .thenExecuteAfter(60, () -> {
                    kit.near(128, kit.motor(MACHINE).rpm, 2, "speed");
                    helper.assertTrue(helper.getBlockState(SOCKET).getValue(SocketBlock.PLUGGED), "no plug in the model");
                    kit.player.getInventory().clearContent();
                    useSocket(kit, SOCKET, ItemStack.EMPTY);
                    helper.assertTrue(socket.machine() == null, "was not pulled");
                    helper.assertTrue(kit.player.getInventory().countItem(Switchgear.PLUGS.get(SocketKind.THREE_PHASE).get()) == 1, "the plug was not given back");
                })
                .thenExecuteAfter(60, () -> {
                    kit.near(0, kit.motor(MACHINE).rpm, 0.1, "speed without the plug");
                    helper.assertFalse(helper.getBlockState(SOCKET).getValue(SocketBlock.PLUGGED), "plug still in the model");
                    helper.assertTrue(plugsOnTheFloor(helper, SocketKind.THREE_PHASE) == 0, "one plug too many");
                    // Breaking the machine leaves the plug.
                    ItemStack again = Switchgear.PLUGS.get(SocketKind.THREE_PHASE).toStack();
                    choose(kit, MACHINE, again, 3);
                    useSocket(kit, SOCKET, again);
                    helper.assertTrue(socket.machine() != null, "was not plugged in again");
                    helper.setBlock(MACHINE, Blocks.AIR);
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(socket.machine() == null, "still plugged into a missing machine");
                    helper.assertTrue(plugsOnTheFloor(helper, SocketKind.THREE_PHASE) == 1, "plugs on the floor: " + plugsOnTheFloor(helper, SocketKind.THREE_PHASE));
                })
                .thenSucceed();
    }

    /** The socket is fed by a five core cable. Then a load of 44 A is too much for 16 A. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void singlePhaseSocketOnTheCable(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(S1);
        CableEntryDevice entry = kit.panel(LEFT, "cable_entry");
        SocketDevice socket = socket(kit, SOCKET, SocketKind.SINGLE_PHASE);
        kit.motor(MACHINE, MotorKind.SINGLE_1_5);
        BlockPos heater = new BlockPos(2, 1, 6);
        kit.resistor(heater);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wire(kit.plus(S1), entry.node(CableEntryDevice.CORE_NODES[0]));
                    kit.wire(kit.minus(S1), entry.node(CableEntryDevice.CORE_NODES[3]));
                    kit.volts(S1, 230);
                    pullCable(kit, LEFT, ENTRY, SOCKET, new Vec3(0.5, 3.8 / 16, 14 / 16d));
                    ItemStack plug = Switchgear.PLUGS.get(SocketKind.SINGLE_PHASE).toStack();
                    choose(kit, MACHINE, plug, plug.is(Switchgear.PLUGS.get(SocketKind.THREE_PHASE).get()) ? 3 : 2);
                    useSocket(kit, SOCKET, plug);
                    helper.assertTrue(socket.machine() != null, "was not plugged in");
                })
                .thenExecuteAfter(60, () -> {
                    kit.near(128, kit.motor(MACHINE).rpm, 1, "speed");
                    useSocket(kit, SOCKET, ItemStack.EMPTY);
                    // Any machine with two terminals will do.
                    kit.ohms(heater, 5);
                    ItemStack plug = Switchgear.PLUGS.get(SocketKind.SINGLE_PHASE).toStack();
                    choose(kit, heater, plug, 2);
                    useSocket(kit, SOCKET, plug);
                    helper.assertTrue(socket.machine() != null, "the resistor was not plugged in");
                })
                .thenWaitUntil(() -> helper.assertTrue(socket.machine() == null, "waiting for the socket to give up at 44 A"))
                .thenExecuteAfter(2, () -> helper.assertTrue(plugsOnTheFloor(helper, SocketKind.SINGLE_PHASE) == 1, "no plug on the floor"))
                .thenSucceed();
    }

    // ---- earth

    @GameTest(template = "empty")
    public static void everyMotorHasAnEarthTerminal(GameTestHelper helper) {
        for (MotorKind kind : MotorKind.values()) {
            MotorBlock block = Switchgear.MOTORS.get(kind).get();
            BlockPos pos = helper.absolutePos(MACHINE);
            var nodes = block.getNodePositions(helper.getLevel(), pos, block.defaultBlockState());
            helper.assertTrue(nodes.size() == (kind.isSynchronous() ? 6 : kind.threePhase() ? 7 : 3) && nodes.containsKey(kind.earthNode()), kind + " has the terminals " + nodes.keySet());
            helper.assertTrue(kind.nodeNames[kind.earthNode()].equals("pe"), kind + ": wrong earth terminal");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void earthedThreePhaseMotorTripsTheRcd(GameTestHelper helper) {
        earthFault(helper, SocketKind.THREE_PHASE, MotorKind.KW_5);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void earthedSinglePhaseMotorTripsTheRcd(GameTestHelper helper) {
        earthFault(helper, SocketKind.SINGLE_PHASE, MotorKind.SINGLE_1_5);
    }

    /** A burnt motor stays unnoticed until its housing is earthed through the plug. */
    private static void earthFault(GameTestHelper helper, SocketKind kind, MotorKind motorKind) {
        RcdRig rig = new RcdRig(helper, RcdType.FIRE);
        BlockPos socketPos = new BlockPos(1, 1, 3);
        BlockPos motorPos = new BlockPos(1, 1, 5);
        SocketDevice socket = socket(rig, socketPos, kind);
        helper.setBlock(motorPos, Switchgear.MOTORS.get(motorKind).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    rig.wireAll(230, 230, 230);
                    for (int i = 0; i < 3; i++)
                        if (kind.hasCore(i))
                            rig.wire(rig.rcd.node(RcdAttachment.LOAD[i]), rig.node(socketPos, i));
                    rig.wire(rig.rcd.node(RcdAttachment.N_OUT), rig.node(socketPos, 3));
                    ItemStack plug = Switchgear.PLUGS.get(kind).toStack();
                    choose(rig, motorPos, plug, kind.machineNodes);
                    useSocket(rig, socketPos, plug);
                    helper.assertTrue(socket.machine() != null, "was not plugged in");
                    rig.lever();
                })
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(rig.rcd.closed, "a healthy motor trips the RCD");
                    rig.near(0, rig.rcd.shownResidual, 0.001, "residual with a healthy motor");
                    rig.device(motorPos, MotorDevice.class).burnt = true;
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(rig.rcd.closed, "tripped without an earth");
                    rig.wire(rig.node(socketPos, SocketDevice.EARTH), rig.node(RcdRig.LEAK_ROD, 0));
                })
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(rig.rcd.tripped && !rig.rcd.closed, "the RCD does not see the earth fault, residual " + rig.rcd.shownResidual);
                    rig.device(motorPos, MotorDevice.class).repair();
                    rig.lever();
                })
                .thenExecuteAfter(30, () -> helper.assertTrue(rig.rcd.closed, "trips with an earthed healthy motor"))
                .thenSucceed();
    }

    /** Breaking a socket takes its cable and cord along, and a cable whose end has vanished does not stay either. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void noCableIsLeftHanging(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        CableEntryDevice entry = kit.panel(LEFT, "cable_entry");
        SocketDevice socket = socket(kit, SOCKET, SocketKind.THREE_PHASE);
        kit.motor(MACHINE, MotorKind.KW_5);
        BlockPos nowhere = helper.absolutePos(new BlockPos(7, 4, 7));
        var wires = com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData.load(helper.getLevel());
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    pullCable(kit, LEFT, ENTRY, SOCKET, new Vec3(0.5, 1.8 / 16, 13 / 16d));
                    ItemStack plug = Switchgear.PLUGS.get(SocketKind.THREE_PHASE).toStack();
                    choose(kit, MACHINE, plug, plug.is(Switchgear.PLUGS.get(SocketKind.THREE_PHASE).get()) ? 3 : 2);
                    useSocket(kit, SOCKET, plug);
                    helper.assertTrue(socket.machine() != null, "was not plugged in");
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(wires.getConnections(entry.cableNode()).size() == 1, "no cable");
                    helper.getLevel().destroyBlock(helper.absolutePos(SOCKET), true);
                    helper.assertTrue(wires.getConnections(entry.cableNode()).isEmpty(), "the cable outlives the socket");
                    helper.assertTrue(wires.getConnections(kit.node(MACHINE, 1)).isEmpty(), "the cord outlives the socket");
                    wires.registerOrUpdateNodes(nowhere, List.of(SocketDevice.CABLE));
                    wires.connect(entry.cableNode(), new com.george_vi.electroenergetics.foundation.nodes.InWorldNode(SocketDevice.CABLE, nowhere),
                            com.switchgear.cable.PanoWires.FIVE_CORE.get());
                })
                .thenExecuteAfter(10, () -> helper.assertTrue(wires.getConnections(entry.cableNode()).size() == 1, "gave up on the other end too early"))
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(wires.getConnections(entry.cableNode()).isEmpty(), "a cable to nowhere stays");
                    wires.removeNodes(nowhere);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void cableRecipes(GameTestHelper helper) {
        for (String id : List.of("two_core_cable", "two_core_cable_spool", "three_core_cable", "three_core_cable_spool", "four_core_cable", "four_core_cable_spool", "five_core_cable", "five_core_cable_spool", "socket_three_phase", "socket_single_phase", "plug_three_phase", "plug_single_phase"))
            helper.assertTrue(Kit.craftable(helper, id), id + " has no recipe");
        helper.succeed();
    }
}