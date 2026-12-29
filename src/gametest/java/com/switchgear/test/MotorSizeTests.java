package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.device.InverterDevice;
import com.switchgear.motor.MotorBlock;
import com.george_vi.electroenergetics.CEEItems;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import net.minecraft.world.item.Items;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorDevice;
import com.switchgear.motor.MotorKind;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class MotorSizeTests {
    private static final BlockPos FRONT = new BlockPos(4, 1, 5);
    private static final BlockPos REAR = new BlockPos(4, 1, 6);

    @GameTest(template = "empty")
    public static void motorsGrowWithThePower(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        MotorKind[] last = new MotorKind[2];
        int[] count = new int[2];
        for (MotorKind kind : MotorKind.values()) {
            kit.motor(FRONT, kind);
            helper.assertTrue(helper.getBlockState(REAR).is(Switchgear.MOTOR_REAR.get()) == kind.isLong(), kind + " has a wrong rear");
            helper.assertTrue(Kit.craftable(helper, kind.id), kind + " has no recipe");
            helper.assertTrue(kind.rear <= 48 && kind.front >= 1 && helper.getBlockState(REAR.south()).is(Switchgear.MOTOR_REAR.get()) == (kind.length() == 3), kind + " has a wrong length");
            helper.assertTrue(kind.stress() == kind.watts * 10d, kind + " has " + kind.stress() + " SU");
            helper.assertTrue(kind.width >= 8, kind + " is hardly wider than its shaft");
            helper.assertTrue(kind.boxTop + 0.5 <= 16 && kind.boxFront + kind.boxLength + 0.8 <= 16, kind + ": the terminal box leaves the block");
            if (kind.hasBrake() || kind.isTwoSpeed() || kind.isSlipRing() || kind.isSynchronous() || kind.isBig() || kind.length() == 3) {
                helper.setBlock(FRONT, Blocks.AIR);
                helper.assertTrue(helper.getBlockState(REAR).isAir() && helper.getBlockState(REAR.south()).isAir(), kind + " leaves its rear behind");
                continue;
            }
            int group = kind.threePhase() ? 0 : 1;
            count[group]++;
            MotorKind smaller = last[group];
            if (smaller != null)
                helper.assertTrue(kind.watts > smaller.watts && kind.width > smaller.width && kind.rear - kind.front > smaller.rear - smaller.front,
                        kind + " is not bigger than " + smaller);
            last[group] = kind;
            helper.setBlock(FRONT, Blocks.AIR);
            helper.assertTrue(helper.getBlockState(REAR).isAir(), kind + " leaves its rear behind");
        }
        helper.assertTrue(count[0] == 13 && count[1] == 6, count[0] + " three phase and " + count[1] + " single phase motors");
        helper.succeed();
    }

    private static int dropped(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(FRONT)).inflate(3)).stream()
                .filter(e -> e.getItem().is(Switchgear.MOTORS.get(MotorKind.KW_50).get().asItem())).mapToInt(e -> e.getItem().getCount()).sum();
    }

    /** Terminals can only be reached with an open box, and the wires end behind it. */
    @GameTest(template = "empty")
    public static void terminalBoxOpens(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        for (MotorKind kind : new MotorKind[]{MotorKind.SINGLE_0_37, MotorKind.KW_5, MotorKind.KW_50})
            for (Direction facing : Direction.values()) {
                helper.setBlock(FRONT, Switchgear.MOTORS.get(kind).get().defaultBlockState().setValue(MotorBlock.FACING, facing));
                BlockPos abs = helper.absolutePos(FRONT);
                var state = helper.getLevel().getBlockState(abs);
                MotorBlock block = (MotorBlock) state.getBlock();
                String name = kind + " to the " + facing;
                Vec3 lid = com.switchgear.Turned.node(kind.studs, facing, kind.nodeNames.length).add(Vec3.atLowerCornerOf(abs));
                Vec3 stud = com.switchgear.Turned.node(kind.studs, facing, 1).add(Vec3.atLowerCornerOf(abs));

                helper.assertTrue(InWorldNode.closestNode(helper.getLevel(), abs, state, 1.5f, stud) == null, name + ": terminals of a closed box");
                click(kit, abs, new ItemStack(Items.STICK), lid);
                helper.assertFalse(MotorBlock.isBoxOpen(helper.getLevel(), abs), name + ": a stick opens the box");
                click(kit, abs, ItemStack.EMPTY, Vec3.atCenterOf(abs));
                helper.assertFalse(MotorBlock.isBoxOpen(helper.getLevel(), abs), name + ": clicking on the body opens the box");
                click(kit, abs, ItemStack.EMPTY, lid);
                helper.assertTrue(MotorBlock.isBoxOpen(helper.getLevel(), abs), name + ": the box does not open");
                for (int i = 0; i < kind.nodeNames.length; i++) {
                    InWorldNode node = InWorldNode.closestNode(helper.getLevel(), abs, state, 1.5f, com.switchgear.Turned.node(kind.studs, facing, i).add(Vec3.atLowerCornerOf(abs)));
                    helper.assertTrue(node != null && node.id() == i, name + ": stud " + i + " gives " + node);
                    double behind = Math.abs(block.getNodePosition(helper.getLevel(), abs, state, i).subtract(com.switchgear.Turned.node(kind.studs, facing, i)).get(facing.getAxis()));
                    helper.assertTrue(behind > 2 / 16d, name + ": wire " + i + " does not end behind the box");
                }
                click(kit, abs, ItemStack.EMPTY, lid);
                helper.assertFalse(MotorBlock.isBoxOpen(helper.getLevel(), abs), name + ": the box does not close");
                click(kit, abs, CEEItems.COPPER_WIRE_SPOOL.asStack(), Vec3.atCenterOf(abs));
                helper.assertTrue(MotorBlock.isBoxOpen(helper.getLevel(), abs), name + ": a wire spool does not open the box");
                helper.setBlock(FRONT, Blocks.AIR);
            }
        helper.succeed();
    }

    private static void click(Kit kit, BlockPos abs, ItemStack stack, Vec3 at) {
        var level = kit.helper.getLevel();
        level.getBlockState(abs).useItemOn(stack, level, kit.player, InteractionHand.MAIN_HAND, new BlockHitResult(at, Direction.UP, abs, false));
    }

    @GameTest(template = "empty")
    public static void bothHalvesBreakTogether(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.motor(FRONT, MotorKind.KW_50);
        helper.getLevel().destroyBlock(helper.absolutePos(REAR), true);
        helper.assertTrue(helper.getBlockState(FRONT).isAir() && helper.getBlockState(REAR).isAir(), "half a motor is left");
        helper.assertTrue(dropped(helper) == 1, "breaking the rear drops " + dropped(helper));
        kit.motor(FRONT, MotorKind.KW_50);
        helper.getLevel().destroyBlock(helper.absolutePos(FRONT), true);
        helper.assertTrue(helper.getBlockState(FRONT).isAir() && helper.getBlockState(REAR).isAir(), "half a motor is left");
        helper.assertTrue(dropped(helper) == 2, "breaking the front drops " + (dropped(helper) - 1));

        // Creative players get no drops, whichever half they break.
        kit.motor(FRONT, MotorKind.KW_50);
        Player creative = helper.makeMockPlayer(GameType.CREATIVE);
        BlockPos rear = helper.absolutePos(REAR);
        var state = helper.getLevel().getBlockState(rear);
        state.getBlock().playerWillDestroy(helper.getLevel(), rear, state, creative);
        helper.getLevel().removeBlock(rear, false);
        helper.assertTrue(helper.getBlockState(FRONT).isAir() && dropped(helper) == 2, "creative mode drops the motor");
        helper.succeed();
    }

    /** Whichever of the three blocks breaks, in every direction, the motor is gone and drops once. */
    @GameTest(template = "empty")
    public static void threeBlocksBreakTogether(GameTestHelper helper) {
        BlockPos middle = new BlockPos(4, 4, 4);
        for (Direction facing : Direction.values())
            for (int broken = 0; broken < 3; broken++) {
                BlockPos front = middle.relative(facing), last = middle.relative(facing.getOpposite());
                helper.setBlock(front, Switchgear.MOTORS.get(MotorKind.HV_315).get().defaultBlockState().setValue(MotorBlock.FACING, facing));
                var tail = helper.getBlockState(last);
                helper.assertTrue(tail.is(Switchgear.MOTOR_REAR.get()) && tail.getValue(com.switchgear.motor.MotorRearBlock.TAIL) == 3, "third block to the " + facing + ": " + tail);
                BlockPos abs = helper.absolutePos(last);
                var shape = tail.getShape(helper.getLevel(), abs).bounds();
                helper.assertTrue(shape.getSize() > 0.9 && tail.getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL, "shape of the third block " + shape);
                helper.assertTrue(((com.switchgear.motor.MotorRearBlock) tail.getBlock()).getInformationSource(helper.getLevel(), abs, tail).equals(helper.absolutePos(front)), "the third block does not know its motor");
                BlockPos[] all = {front, middle, last};
                helper.getLevel().destroyBlock(helper.absolutePos(all[broken]), true);
                for (BlockPos pos : all)
                    helper.assertTrue(helper.getBlockState(pos).isAir(), "to the " + facing + ", " + broken + " broken: something is left");
                var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(middle)).inflate(4));
                helper.assertTrue(drops.stream().mapToInt(e -> e.getItem().getCount()).sum() == 1, "to the " + facing + ", " + broken + " broken: drops " + drops.size());
                drops.forEach(net.minecraft.world.entity.Entity::discard);
            }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void longMotorNeedsSpace(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos floor = helper.absolutePos(new BlockPos(4, 0, 4));
        helper.setBlock(new BlockPos(4, 0, 4), Blocks.STONE);
        for (Direction side : Direction.Plane.HORIZONTAL)
            helper.setBlock(new BlockPos(4, 1, 4).relative(side), Blocks.STONE);
        ItemStack stack = new ItemStack(Switchgear.MOTORS.get(MotorKind.KW_50).get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.setPos(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() - 1.5);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        helper.assertTrue(helper.getBlockState(new BlockPos(4, 1, 4)).isAir() && stack.getCount() == 1, "was placed between walls");
        for (Direction side : Direction.Plane.HORIZONTAL)
            helper.setBlock(new BlockPos(4, 1, 4).relative(side), Blocks.AIR);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        var placed = helper.getBlockState(new BlockPos(4, 1, 4));
        helper.assertTrue(placed.getBlock() instanceof MotorBlock, "was not placed in the open");
        BlockPos rear = new BlockPos(4, 1, 4).relative(placed.getValue(MotorBlock.FACING).getOpposite());
        helper.assertTrue(helper.getBlockState(rear).is(Switchgear.MOTOR_REAR.get()), "no rear at " + rear);
        helper.succeed();
    }

    /** The biggest motor on the frequency converter at full speed and full load. */
    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 500)
    public static void inverterDrives50kW(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.supply();
        kit.motor(new BlockPos(4, 1, 6), MotorKind.KW_50);
        BlockPos motorPos = new BlockPos(4, 1, 6);
        InverterDevice inverter = kit.panel(new BlockPos(4, 2, 3), "inverter");
        inverter.settings[0] = InverterDevice.SPEEDS.length - 1;
        boolean[] loaded = {false};
        helper.onEachTick(() -> {
            if (loaded[0])
                ((MotorBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(motorPos))).updateFromNetwork(100, 100, 2);
        });
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wireSupply();
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.plus(Rig.source(i)), inverter.node(InverterDevice.LINE[i]));
                        kit.wire(inverter.node(InverterDevice.LOAD[i]), kit.node(motorPos, i));
                    }
                    kit.supplyAc(230, 1);
                })
                .thenExecuteAfter(60, () -> inverter.started = true)
                .thenExecuteAfter(140, () -> {
                    helper.assertTrue(inverter.fault == InverterDevice.Fault.NONE, "fault " + inverter.fault);
                    kit.near(256, kit.motor(motorPos).rpm, 5, "speed without load");
                    loaded[0] = true;
                })
                .thenExecuteAfter(150, () -> {
                    MotorDevice motor = kit.motor(motorPos);
                    MotorBlockEntity be = (MotorBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(motorPos));
                    double stress = be.calculateAddedStressCapacity() * Math.abs(be.getGeneratedSpeed());
                    LogUtils.getLogger().info("[pano] 50 kW: {} RPM, {} V, {} A, {} SU, heat {}, fault {}", motor.rpm, motor.volts, motor.current,
                            stress, motor.heat(), inverter.fault);
                    helper.assertTrue(inverter.fault == InverterDevice.Fault.NONE, "fault " + inverter.fault);
                    kit.near(256 - MotorKind.KW_50.slip(), motor.rpm, 2, "speed at full load");
                    kit.near(85, motor.current, 6, "current at full load");
                    kit.near(500_000 * (1 - MotorKind.KW_50.slip() / 256), stress, 30_000, "stress capacity");
                    helper.assertFalse(motor.burnt, "burnt at full load");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", templateNamespace = TestMod.MICRO, batch = "microticks", timeoutTicks = 200)
    public static void smallestAndBiggestStartDirectly(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.supply();
        BlockPos small = new BlockPos(2, 1, 5);
        BlockPos big = new BlockPos(6, 1, 5);
        kit.motor(small, MotorKind.KW_1_5);
        kit.motor(big, MotorKind.KW_50);
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.wireSupply();
                    for (int i = 0; i < 3; i++) {
                        kit.wire(kit.plus(Rig.source(i)), kit.node(small, i));
                        kit.wire(kit.plus(Rig.source(i)), kit.node(big, i));
                    }
                    kit.supplyAc(230, 1);
                })
                .thenExecuteAfter(80, () -> {
                    kit.near(128, kit.motor(small).rpm, 2, "speed of 1.5 kW");
                    kit.near(128, kit.motor(big).rpm, 2, "speed of 50 kW");
                    helper.assertFalse(kit.motor(big).burnt || kit.motor(small).burnt, "burnt while starting");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void everySinglePhaseMotorRuns(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos battery = Rig.source(0);
        kit.battery(battery);
        java.util.Map<MotorKind, BlockPos> motors = new java.util.EnumMap<>(MotorKind.class);
        for (MotorKind kind : MotorKind.values())
            if (!kind.threePhase()) {
                BlockPos pos = new BlockPos(1 + motors.size() % 3 * 3, 1, 4 + motors.size() / 3 * 3);
                motors.put(kind, pos);
                kit.motor(pos, kind);
            }
        double[] start = {0};
        // It falls within a few ticks, so the highest one counts.
        helper.onEachTick(() -> start[0] = Math.max(start[0], kit.motor(motors.get(MotorKind.SINGLE_3)).current));
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    motors.values().forEach(pos -> {
                        kit.wire(kit.plus(battery), kit.node(pos, 0));
                        kit.wire(kit.minus(battery), kit.node(pos, 1));
                    });
                    kit.volts(battery, 230);
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(start[0] > 60, "starting current of 3 kW: " + start[0]);
                    motors.forEach((kind, pos) -> {
                        MotorDevice motor = kit.motor(pos);
                        MotorBlockEntity be = (MotorBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
                        kit.near(128, motor.rpm, 1, kind + " speed");
                        kit.near(kind.amps * 0.25, motor.current, kind.amps * 0.02, kind + " current without load");
                        kit.near(kind.watts * 10, be.calculateAddedStressCapacity() * Math.abs(be.getGeneratedSpeed()), kind.watts * 0.1, kind + " stress");
                    });
                })
                .thenSucceed();
    }
}