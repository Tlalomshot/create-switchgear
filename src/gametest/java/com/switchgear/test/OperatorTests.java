package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.belt.behaviour.DirectBeltInputBehaviour;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.switchgear.Switchgear;
import com.switchgear.device.Cabinets;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorBlockEntity;
import com.switchgear.door.DoorDevice;
import com.switchgear.door.DoorState;
import com.switchgear.door.OperatorPanel;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldDevice;
import com.switchgear.field.FieldKind;
import com.switchgear.plc.PlcDevice;
import com.switchgear.plc.PlcException;
import com.switchgear.plc.PlcProgram;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The operator panel, and the sensors that tell a PLC about items and temperatures. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class OperatorTests {
    private static final BlockPos S1 = Rig.source(0);

    private static void field(GameTestHelper helper, BlockPos pos, FieldKind kind, Direction facing) {
        helper.setBlock(pos, Switchgear.FIELD.get(kind).get().defaultBlockState().setValue(FieldBlock.FACING, facing));
    }

    private static void expect(GameTestHelper helper, BlockPos pos, boolean on, String what) {
        helper.assertTrue(helper.getBlockState(pos).getValue(FieldBlock.SIGNAL) == (on ? 1 : 0), what + (on ? " is not seen" : " is seen"));
    }

    private static void hold(GameTestHelper helper, BlockPos depot, ItemStack stack) {
        ((DepotBlockEntity) helper.getBlockEntity(depot)).setHeldItem(stack);
    }

    private static ItemEntity drop(GameTestHelper helper, BlockPos pos, ItemStack stack) {
        ItemEntity item = new ItemEntity(helper.getLevel(), 0, 0, 0, stack);
        item.setPos(Vec3.atBottomCenterOf(helper.absolutePos(pos)).add(0, 0.2, 0));
        item.setNoGravity(true);
        item.setDeltaMovement(Vec3.ZERO);
        helper.getLevel().addFreshEntity(item);
        return item;
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void inductiveSensorFeelsMetal(GameTestHelper helper) {
        BlockPos sensor = new BlockPos(3, 2, 5), front = sensor.north();
        field(helper, sensor, FieldKind.INDUCTIVE_SENSOR, Direction.NORTH);
        ItemEntity[] item = {null};
        helper.startSequence()
                .thenExecuteAfter(12, () -> { expect(helper, sensor, false, "air"); helper.setBlock(front, Blocks.STONE); })
                .thenExecuteAfter(12, () -> { expect(helper, sensor, false, "stone"); helper.setBlock(front, Blocks.IRON_BLOCK); })
                .thenExecuteAfter(12, () -> { expect(helper, sensor, true, "an iron block"); helper.setBlock(front, Blocks.AIR); item[0] = drop(helper, front, new ItemStack(Items.OAK_LOG)); })
                .thenExecuteAfter(12, () -> { expect(helper, sensor, false, "a log"); item[0].setItem(new ItemStack(Items.IRON_INGOT)); })
                .thenExecuteAfter(12, () -> { expect(helper, sensor, true, "an ingot"); item[0].discard(); helper.setBlock(front.below(), AllBlocks.DEPOT.getDefaultState()); })
                .thenExecuteAfter(12, () -> { expect(helper, sensor, false, "an empty depot"); hold(helper, front.below(), new ItemStack(Items.DIAMOND)); })
                .thenExecuteAfter(12, () -> { expect(helper, sensor, false, "a diamond on a depot"); hold(helper, front.below(), new ItemStack(Items.IRON_PICKAXE)); })
                .thenExecuteAfter(12, () -> expect(helper, sensor, true, "a pickaxe on a depot"))
                .thenSucceed();
    }

    /** The range is 4 blocks at first. Blocks end the beam, but do not count. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void photoSensorSeesWhatPasses(GameTestHelper helper) {
        BlockPos sensor = new BlockPos(1, 2, 3);
        field(helper, sensor, FieldKind.PHOTO_SENSOR, Direction.EAST);
        ItemEntity[] item = {null};
        helper.startSequence()
                .thenExecuteAfter(12, () -> { expect(helper, sensor, false, "air"); helper.setBlock(sensor.east(3), Blocks.STONE); })
                .thenExecuteAfter(12, () -> { expect(helper, sensor, false, "a wall"); item[0] = drop(helper, sensor.east(4), new ItemStack(Items.OAK_LOG)); })
                .thenExecuteAfter(12, () -> { expect(helper, sensor, false, "an item behind the wall"); helper.setBlock(sensor.east(3), Blocks.AIR); })
                .thenExecuteAfter(12, () -> {
                    expect(helper, sensor, true, "an item 4 blocks away");
                    var player = new Kit(helper).player;
                    helper.getBlockState(sensor).useItemOn(ItemStack.EMPTY, helper.getLevel(), player, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(helper.absolutePos(sensor)), Direction.UP, helper.absolutePos(sensor), false));
                    // 8 blocks. Turned back twice, it is 2.
                    new Kit(helper).device(sensor, FieldDevice.class).setting = 1;
                })
                .thenExecuteAfter(12, () -> {
                    expect(helper, sensor, false, "an item out of range");
                    item[0].discard();
                    helper.setBlock(sensor.east(), AllBlocks.DEPOT.getDefaultState());
                    hold(helper, sensor.east(), new ItemStack(Items.OAK_LOG));
                })
                .thenExecuteAfter(12, () -> expect(helper, sensor, true, "an item on a depot"))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void temperatureSensorSwitches(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos burner = new BlockPos(2, 2, 3), panel = new BlockPos(5, 2, 3);
        kit.placePanel(panel);
        helper.setBlock(burner, Blocks.STONE);
        field(helper, burner.north(), FieldKind.TEMPERATURE_SENSOR, Direction.NORTH);
        field(helper, panel.south(), FieldKind.TEMPERATURE_SENSOR, Direction.SOUTH);
        helper.startSequence()
                .thenExecuteAfter(15, () -> {
                    expect(helper, burner.north(), false, "a stone");
                    expect(helper, panel.south(), false, "a cold cabinet");
                    helper.setBlock(burner, AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED));
                    Cabinets.of(helper.getLevel()).setTemperature(helper.absolutePos(panel), 75);
                })
                .thenExecuteAfter(8, () -> {
                    expect(helper, burner.north(), true, "a blaze burner");
                    expect(helper, panel.south(), true, "a hot cabinet");
                    // 300 degrees, against 200 and then 400
                    helper.setBlock(burner, Blocks.CAMPFIRE);
                    kit.device(burner.north(), FieldDevice.class).setting = 6;
                    Cabinets.of(helper.getLevel()).setTemperature(helper.absolutePos(panel), 25);
                })
                .thenExecuteAfter(8, () -> {
                    expect(helper, burner.north(), true, "a campfire at 200 degrees");
                    expect(helper, panel.south(), false, "a cabinet that has cooled down");
                    kit.device(burner.north(), FieldDevice.class).setting = 7;
                })
                .thenExecuteAfter(8, () -> expect(helper, burner.north(), false, "a campfire at 400 degrees"))
                .thenSucceed();
    }

    /** Items on a real belt, counted by the program of a PLC. */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void plcCountsItemsOnABelt(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos start = new BlockPos(1, 1, 5), end = new BlockPos(6, 1, 5), sensor = new BlockPos(4, 2, 6), panel = new BlockPos(6, 3, 2);
        for (BlockPos pos : new BlockPos[]{start, end})
            helper.setBlock(pos, AllBlocks.SHAFT.getDefaultState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
        BeltConnectorItem.createBelts(helper.getLevel(), helper.absolutePos(start), helper.absolutePos(end));
        BlockPos motor = start.north();
        helper.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(CreativeMotorBlock.FACING, Direction.SOUTH));
        ((CreativeMotorBlockEntity) helper.getBlockEntity(motor)).generatedSpeed.setValue(-64);
        // Beside the block above the belt
        field(helper, sensor, FieldKind.PHOTO_SENSOR, Direction.NORTH);
        kit.battery(S1);
        PlcDevice plc = kit.panel(panel, "plc");
        plc.setSource("# C1: ADET\nC1 = CTU(I1, 0, 5)\nQ1 = C1");
        Runnable insert = () -> {
            var input = BlockEntityBehaviour.get(helper.getLevel(), helper.absolutePos(new BlockPos(2, 1, 5)), DirectBeltInputBehaviour.TYPE);
            helper.assertTrue(input != null && input.handleInsertion(new ItemStack(Items.OAK_LOG), Direction.UP, false).isEmpty(), "the belt takes no item");
        };
        var sequence = helper.startSequence().thenExecuteAfter(10, () -> {
            kit.volts(S1, 24);
            kit.wire(kit.plus(S1), plc.node(PlcDevice.L));
            kit.wire(kit.minus(S1), plc.node(PlcDevice.M));
            kit.wire(kit.plus(S1), kit.node(sensor, 0));
            kit.wire(kit.node(sensor, 1), plc.node(PlcDevice.INPUTS[0]));
        });
        for (int i = 0; i < 4; i++)
            sequence = sequence.thenExecuteAfter(12, insert);
        sequence.thenExecuteAfter(80, () -> {
                    helper.assertTrue(plc.panel().getString("Line0").equals("ADET 4/5"), "after 4 items: " + plc.panel().getString("Line0"));
                    helper.assertFalse(plc.output(0), "switches too early");
                    insert.run();
                })
                .thenExecuteAfter(80, () -> helper.assertTrue(plc.output(0), "5 items: " + plc.panel().getString("Line0")))
                .thenSucceed();
    }

    // ---- operator panel

    private static void touch(Kit kit, BlockPos door, ItemStack stack, double x, double y) {
        BlockPos abs = kit.helper.absolutePos(door);
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        kit.helper.getLevel().getBlockState(abs).useItemOn(stack, kit.helper.getLevel(), kit.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atLowerCornerOf(abs).add(x / 16, y / 16, 13 / 16d), Direction.NORTH, abs, false));
    }

    private static void key(Kit kit, BlockPos door, int key) {
        touch(kit, door, ItemStack.EMPTY, OperatorPanel.keyX(key), OperatorPanel.keyY(key));
    }

    /** The PLC is in the next panel. Its keys start and stop, its header turns the page. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void operatorPanelRunsThePlc(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos panel = new BlockPos(3, 2, 5), door = panel.north();
        kit.placePanel(panel);
        PlcDevice plc = kit.panel(panel.east(), "plc");
        plc.setSource("# H1: BASLAT, H2: DURDUR\nQ1 = (H1 OR Q1) AND NOT H2\nC1 = CTU(H1, 0, 9)");
        helper.setBlock(door, Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        kit.battery(S1);
        DoorState[] state = {null};
        helper.startSequence()
                .thenExecuteAfter(10, () -> {
                    ItemStack stack = new ItemStack(Switchgear.DOOR_HMI.get(), 2);
                    touch(kit, door, stack, 8, 8);
                    state[0] = kit.device(door, DoorDevice.class).state;
                    helper.assertTrue(state[0].hasHmi && stack.getCount() == 1, "not mounted");
                    ItemStack button = Switchgear.DOOR_LED.toStack();
                    touch(kit, door, button, 8, 11);
                    helper.assertTrue(button.getCount() == 1 && !state[0].hasLed, "there is no room for an LED");
                    kit.volts(S1, 24);
                    kit.wire(kit.plus(S1), plc.node(PlcDevice.L));
                    kit.wire(kit.minus(S1), plc.node(PlcDevice.M));
                })
                .thenExecuteAfter(15, () -> { helper.assertFalse(state[0].hmi.getBoolean("On"), "on without power"); key(kit, door, 0); })
                .thenExecuteAfter(5, () -> {
                    helper.assertFalse(plc.output(0), "works without power");
                    kit.wire(kit.plus(S1), kit.node(door, 4));
                    kit.wire(kit.minus(S1), kit.node(door, 5));
                })
                .thenExecuteAfter(30, () -> {
                    var tag = state[0].hmi;
                    helper.assertTrue(tag.getInt("Status") == PlcDevice.PANEL_RUN && tag.getInt("Keys") == 3 && tag.getString("Key0").equals("BASLAT"), "the screen shows " + tag);
                    key(kit, door, 2);
                    key(kit, door, 0);
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(plc.output(0) && (state[0].hmi.getInt("Outputs") & 1) == 1, "H1 does not start it");
                    helper.assertTrue(state[0].hmi.getInt("Pressed") == 0 && state[0].hmi.getString("Line0").equals("C1 1/9"), "after the key: " + state[0].hmi);
                    key(kit, door, 1);
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertFalse(plc.output(0), "H2 does not stop it");
                    touch(kit, door, ItemStack.EMPTY, 8, 12);
                    helper.assertTrue(state[0].hmiPage == 1, "page " + state[0].hmiPage);
                    // On the other pages there are no keys.
                    key(kit, door, 0);
                    helper.assertTrue(state[0].hmiPage == 2, "page " + state[0].hmiPage);
                    touch(kit, door, ItemStack.EMPTY, 8, 12);
                    helper.assertTrue(state[0].hmiPage == 0, "page " + state[0].hmiPage);
                    helper.assertFalse(helper.getBlockState(door).getValue(DoorBlock.OPEN), "a touch opens the door");
                    DoorState copy = new DoorState();
                    copy.read(state[0].write());
                    helper.assertTrue(copy.hasHmi && copy.hmi.equals(state[0].hmi), "not saved");
                    helper.setBlock(panel.east(), Blocks.AIR);
                })
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(state[0].hmi.getBoolean("On") && state[0].hmi.getInt("Status") == OperatorPanel.NO_PLC, "without a PLC: " + state[0].hmi);
                    var drops = Block.getDrops(helper.getBlockState(door), helper.getLevel(), helper.absolutePos(door), helper.getBlockEntity(door));
                    helper.assertTrue(drops.stream().anyMatch(s -> s.is(Switchgear.DOOR_HMI.get())), "it is lost with the door");
                })
                .thenSucceed();
    }

    /** Keys are read, never written, and there are four of them. */
    @GameTest(template = "empty")
    public static void keysInPrograms(GameTestHelper helper) throws PlcException {
        PlcProgram.compile("Q1 = H4 OR NOT H1");
        for (String wrong : new String[]{"H1 = I1", "Q1 = H5"})
            try {
                PlcProgram.compile(wrong);
                helper.fail("compiles: " + wrong);
            } catch (PlcException expected) {
                // as it should be
            }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void newItemsAreComplete(GameTestHelper helper) {
        for (String id : new String[]{"door_hmi", "inductive_sensor", "photo_sensor", "temperature_sensor"})
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Switchgear.rl(id)).isPresent(), id + " has no recipe");
        FieldKind[] kinds = {FieldKind.INDUCTIVE_SENSOR, FieldKind.PHOTO_SENSOR, FieldKind.TEMPERATURE_SENSOR};
        for (int i = 0; i < kinds.length; i++) {
            BlockPos pos = new BlockPos(2 + 2 * i, 2, 3);
            field(helper, pos, kinds[i], Direction.UP);
            helper.assertTrue(helper.getBlockState(pos).is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE), kinds[i] + " cannot be mined");
            helper.getLevel().destroyBlock(helper.absolutePos(pos), true);
        }
        int dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(new BlockPos(4, 2, 3))).inflate(3)).size();
        helper.assertTrue(dropped == 3, dropped + " sensors drop themselves");
        helper.succeed();
    }
}
