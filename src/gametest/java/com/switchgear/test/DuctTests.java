package com.switchgear.test;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachment;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.switchgear.Switchgear;
import com.switchgear.cable.PanoWires;
import com.switchgear.cable.SlimCableEntryDevice;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.SlimConnectorDevice;
import com.switchgear.duct.Duct;
import com.switchgear.duct.DuctNetwork;
import com.switchgear.duct.Edge;
import com.switchgear.duct.PanelDucts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Ducts that hide the wires, and the devices of which two fit above each other. */
@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class DuctTests {
    private static final BlockPos BATTERY = new BlockPos(1, 1, 1), LOAD = new BlockPos(6, 1, 1);

    /** A click with an item. @param x and y in pixels of the model, x grows to the left */
    private static PanelAttachment insert(Kit kit, BlockPos pos, String id, double x, double y) {
        BlockPos abs = kit.helper.absolutePos(pos);
        var level = kit.helper.getLevel();
        var state = level.getBlockState(abs);
        Direction facing = state.getValue(ElectricalPanelBlock.FACING), left = facing.getClockWise();
        Vec3 at = Vec3.atCenterOf(abs).add(Vec3.atLowerCornerOf(left.getNormal()).scale(x / 16 - 0.5)).add(0, y / 16 - 0.5, 0).add(Vec3.atLowerCornerOf(facing.getNormal()).scale(-3 / 16d));
        List<PanelAttachment> before = new ArrayList<>(devices(kit, pos));
        var stack = Switchgear.DEVICES.get(id).toStack();
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        state.useItemOn(stack, level, kit.player, InteractionHand.MAIN_HAND, new BlockHitResult(at, facing, abs, false));
        List<PanelAttachment> after = new ArrayList<>(devices(kit, pos));
        after.removeAll(before);
        kit.helper.assertTrue(after.size() == 1, id + " does not fit at " + x + ", " + y);
        return after.getFirst();
    }

    private static List<PanelAttachment> devices(Kit kit, BlockPos pos) {
        ElectricalPanelDevice panel = kit.device(pos, ElectricalPanelDevice.class);
        return panel == null ? List.of() : java.util.Arrays.stream(panel.attachments).filter(java.util.Objects::nonNull).toList();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void twoRowsOfTerminalsInOnePanel(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        kit.resistor(LOAD);
        BlockPos pos = new BlockPos(3, 2, 5);
        kit.placePanel(pos);
        PanelDevice upper = (PanelDevice) insert(kit, pos, SlimConnectorDevice.TERMINALS, 8, 11), lower = (PanelDevice) insert(kit, pos, SlimConnectorDevice.TERMINALS, 8, 5);
        helper.assertTrue(upper.slot == ElectricalPanelSlot.HALF_UPPER && lower.slot == ElectricalPanelSlot.HALF_LOWER, "wrong places: " + upper.slot + ", " + lower.slot);
        helper.assertTrue(upper.nodes.length == 12 && java.util.stream.Stream.concat(java.util.Arrays.stream(upper.nodes), java.util.Arrays.stream(lower.nodes)).map(InWorldNode::id).distinct().count() == 24, "terminals are shared");
        helper.startSequence().thenExecuteAfter(8, () -> {
            kit.volts(BATTERY, 230);
            kit.ohms(LOAD, 100);
            // In at the top of the upper one, down to the lower one, out at its bottom
            kit.wire(kit.plus(BATTERY), upper.node(2));
            kit.wire(upper.node(8), lower.node(2));
            kit.wire(lower.node(8), kit.node(LOAD, 0));
            kit.wire(kit.minus(BATTERY), upper.node(5));
            kit.wire(upper.node(11), lower.node(5));
            kit.wire(lower.node(11), kit.node(LOAD, 1));
        }).thenExecuteAfter(15, () -> kit.near(230, kit.voltage(LOAD), 2, "voltage behind two rows")).thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void slimBusbarJoinsAll(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        kit.resistor(LOAD);
        BlockPos pos = new BlockPos(3, 2, 5);
        kit.placePanel(pos);
        PanelDevice bar = (PanelDevice) insert(kit, pos, SlimConnectorDevice.BUSBAR, 8, 5);
        helper.startSequence().thenExecuteAfter(8, () -> {
            kit.volts(BATTERY, 230);
            kit.ohms(LOAD, 100);
            kit.wire(kit.plus(BATTERY), bar.node(0));
            kit.wire(bar.node(9), kit.node(LOAD, 0));
            kit.wire(kit.minus(BATTERY), kit.node(LOAD, 1));
        }).thenExecuteAfter(15, () -> kit.near(230, kit.voltage(LOAD), 2, "voltage behind the busbar")).thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void slimEntriesPassACableOn(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        kit.resistor(LOAD);
        BlockPos left = new BlockPos(2, 2, 5), right = new BlockPos(6, 2, 5);
        kit.placePanel(left);
        kit.placePanel(right);
        SlimCableEntryDevice a = (SlimCableEntryDevice) insert(kit, left, SlimCableEntryDevice.ID, 8, 5), b = (SlimCableEntryDevice) insert(kit, right, SlimCableEntryDevice.ID, 8, 11);
        helper.startSequence().thenExecuteAfter(8, () -> {
            kit.volts(BATTERY, 230);
            kit.ohms(LOAD, 100);
            kit.wire(kit.plus(BATTERY), a.cores()[0]);
            kit.wire(kit.minus(BATTERY), a.cores()[3]);
            com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData.load(helper.getLevel()).connect(a.cableNode(), b.cableNode(), PanoWires.FIVE_CORE.get());
            kit.wire(b.cores()[0], kit.node(LOAD, 0));
            kit.wire(b.cores()[3], kit.node(LOAD, 1));
        }).thenExecuteAfter(20, () -> kit.near(230, kit.voltage(LOAD), 3, "voltage at the other end")).thenSucceed();
    }

    private static int ducts(GameTestHelper helper, BlockPos pos) {
        return PanelDucts.get(PanelDucts.panel(helper.getLevel(), helper.absolutePos(pos)));
    }

    /** A real click. @param x and y in pixels of the model */
    private static void click(Kit kit, net.minecraft.world.entity.player.Player player, BlockPos pos, net.minecraft.world.item.ItemStack stack, double x, double y, boolean sneaking) {
        BlockPos abs = kit.helper.absolutePos(pos);
        player.setPos(abs.getX() + x / 16, abs.getY() + y / 16 - player.getEyeHeight(), abs.getZ() - 2);
        player.setShiftKeyDown(sneaking);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atLowerCornerOf(abs).add(x / 16, y / 16, 11 / 16d), Direction.NORTH, abs, false);
        net.neoforged.neoforge.common.CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, abs, hit);
        player.setShiftKeyDown(false);
    }

    @GameTest(template = "empty")
    public static void ductsLieBetweenTheDevices(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos low = new BlockPos(3, 2, 5), high = low.above(), left = low.east();
        for (BlockPos pos : new BlockPos[]{low, high, left})
            kit.panel(pos, "aux_relay_24v");
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var stack = new net.minecraft.world.item.ItemStack(Switchgear.WIRE_DUCT.get(), 8);
        click(kit, player, low, stack, 8, 15, false);
        helper.assertTrue(ducts(helper, low) == Edge.TOP.bit() && ducts(helper, high) == Edge.BOTTOM.bit(), "not on both sides: " + ducts(helper, low) + ", " + ducts(helper, high));
        helper.assertTrue(stack.getCount() == 7, "costs " + (8 - stack.getCount()));
        click(kit, player, high, stack, 8, 1, false);
        helper.assertTrue(stack.getCount() == 7, "a second one at the same place");
        click(kit, player, low, stack, 15, 8, false);
        helper.assertTrue(ducts(helper, low) == (Edge.TOP.bit() | Edge.LEFT.bit()) && ducts(helper, left) == Edge.RIGHT.bit(), "not between left and right");
        click(kit, player, left, stack, 8, 15, false);

        var empty = net.minecraft.world.item.ItemStack.EMPTY;
        click(kit, player, low, empty, 6, 15, false);
        helper.assertTrue((ducts(helper, low) & Edge.TOP.openBit()) != 0 && (ducts(helper, high) & Edge.BOTTOM.openBit()) != 0 && (ducts(helper, low) & Edge.LEFT.openBit()) == 0, "wrong covers are off");
        click(kit, player, low, empty, 6, 15, false);
        click(kit, player, high, empty, 6, 1, true);
        helper.assertTrue((ducts(helper, low) & Edge.LEFT.openBit()) != 0 && (ducts(helper, left) & Edge.TOP.openBit()) != 0, "sneaking does not open all of them");
        int before = ducts(helper, low);
        click(kit, player, low, empty, 8, 8, false);
        helper.assertTrue(ducts(helper, low) == before, "a click on the device opens a duct");

        click(kit, player, high, com.simibubi.create.AllItems.WRENCH.asStack(), 8, 1, false);
        helper.assertTrue((ducts(helper, low) & Edge.TOP.bit()) == 0 && ducts(helper, high) == 0, "the wrench leaves a half");
        helper.assertTrue(player.getInventory().countItem(Switchgear.WIRE_DUCT.get()) == 1, "nothing comes back");
        // The device is still there and works.
        helper.assertTrue(devices(kit, low).size() == 1, "the device is gone");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void firstDuctsMoveToTheEdge(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos pos = new BlockPos(3, 2, 5), abs = helper.absolutePos(pos);
        kit.placePanel(pos);
        insert(kit, pos, SlimConnectorDevice.TERMINALS, 8, 11);
        helper.startSequence().thenExecuteAfter(5, () -> {
            var type = com.george_vi.electroenergetics.CEERegistries.PANEL_ATTACHMENT_TYPE.get(Switchgear.rl("wire_duct"));
            var panel = PanelDucts.panel(helper.getLevel(), abs);
            panel.getAttachments()[ElectricalPanelSlot.HALF_LOWER.ordinal()] = type.createNew(abs, new InWorldNode[0], helper.getLevel(), ElectricalPanelSlot.HALF_LOWER, Direction.NORTH, helper.getLevel().registryAccess());
            panel.attachmentUpdate();
        }).thenExecuteAfter(10, () -> {
            helper.assertTrue(ducts(helper, pos) == Edge.BOTTOM.bit(), "did not move: " + ducts(helper, pos));
            helper.assertTrue(devices(kit, pos).size() == 1, "devices in the panel: " + devices(kit, pos).size());
        }).thenSucceed();
    }
    private static Vec3 point(BlockPos pos, Direction facing, double x, double y, double z) {
        return Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(facing.getClockWise().getNormal()).scale(x / 16 - 0.5)).add(0, y / 16 - 0.5, 0).add(Vec3.atLowerCornerOf(facing.getOpposite().getNormal()).scale(z / 16 - 0.5));
    }

    /** Back to pixels of the first panel */
    private static double[] pixels(Vec3 at, BlockPos pos, Direction facing) {
        Vec3 d = at.subtract(Vec3.atCenterOf(pos));
        return new double[]{(d.dot(Vec3.atLowerCornerOf(facing.getClockWise().getNormal())) + 0.5) * 16, (d.y + 0.5) * 16, (d.dot(Vec3.atLowerCornerOf(facing.getOpposite().getNormal())) + 0.5) * 16};
    }

    @GameTest(template = "empty")
    public static void wiresGoThroughTheDucts(GameTestHelper helper) {
        BlockPos pos = new BlockPos(-20, 5, 30);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Direction left = facing.getClockWise();
            BlockPos far = pos.relative(left, 2), high = far.above(2);
            Vec3 from = point(pos, facing, 5, 3, 14), to = point(far, facing, 9, 13, 14);
            // Below three panels, up on the left of the last one
            List<Duct> ducts = new ArrayList<>();
            for (int i = 0; i < 3; i++)
                ducts.add(new Duct(pos.relative(left, i), facing, Edge.BOTTOM, false, false));
            for (int lane = 0; lane < 12; lane++) {
                var route = new DuctNetwork(ducts).route(from, pos, to, far, facing, lane);
                helper.assertTrue(route != null && route.ducts().size() == 3, facing + ": does not use the ducts");
                helper.assertTrue(route.points().getFirst().equals(from) && route.points().getLast().equals(to), "wrong ends");
                boolean inside = false;
                for (Vec3 at : route.points()) {
                    double[] p = pixels(at, pos, facing);
                    if (p[1] < 2) {
                        inside = true;
                        helper.assertTrue(p[1] > 0.4 && p[2] > 9.4 && p[2] < 14, facing + ": out of the duct at " + java.util.Arrays.toString(p));
                    }
                    helper.assertTrue(p[1] >= 1, facing + ": the wire, two pixels thick, comes out below the cabinet at " + p[1]);
                    helper.assertTrue(p[0] >= 4.9 && p[0] <= 41.1, facing + ": beside the way at " + p[0]);
                }
                helper.assertTrue(inside, facing + ": never in the duct");
            }
            helper.assertTrue(new DuctNetwork(ducts.subList(0, 2)).route(from, pos, to, far, facing, 0) == null, "through a gap");

            for (int i = 0; i < 3; i++)
                ducts.add(new Duct(far.above(i), facing, Edge.LEFT, false, true));
            DuctNetwork network = new DuctNetwork(ducts);
            helper.assertTrue(network.connected(ducts.getFirst()).size() == 6, facing + ": corner is not joined, " + network.connected(ducts.getFirst()));
            var up = network.route(from, pos, point(high, facing, 13, 9, 14), high, facing, 7);
            helper.assertTrue(up != null && up.ducts().size() == 6, facing + ": does not go up");
            for (Vec3 at : up.points())
                helper.assertTrue(pixels(at, pos, facing)[0] <= 47 && pixels(at, pos, facing)[1] >= 1, facing + ": the wire comes out at the side of the cabinet");
            // Flat ones have little room in front of the wall, and nothing is diagonal inside.
            for (int i = 2; i < up.points().size() - 2; i++) {
                double[] p = pixels(up.points().get(i - 1), pos, facing), q = pixels(up.points().get(i), pos, facing);
                helper.assertTrue(q[2] < 11, "in the wall at " + q[2]);
                helper.assertTrue(Math.abs(p[0] - q[0]) < 1.9 || Math.abs(p[1] - q[1]) < 1.9, "diagonal from " + java.util.Arrays.toString(p) + " to " + java.util.Arrays.toString(q));
            }
            helper.assertTrue(network.route(from, pos, point(pos, facing, 7, 3, 14), pos, facing, 0) == null, "a short bridge goes into the duct");
            // The device right below, with a duct in between, and the one after that
            var between = new DuctNetwork(List.of(new Duct(pos, facing, Edge.BOTTOM, false, false), new Duct(pos, facing, Edge.LEFT, false, false),
                    new Duct(pos.below(), facing, Edge.LEFT, false, false), new Duct(pos.below(), facing, Edge.BOTTOM, false, false)));
            for (double x : new double[]{3, 5, 13})
                helper.assertTrue(between.route(from, pos, point(pos.below(), facing, x, 13, 14), pos.below(), facing, 0) == null, "a wire to the device right below goes into the duct");
            helper.assertTrue(between.route(from, pos, point(pos.below(), facing, 5, 3, 14), pos.below(), facing, 0) != null, "a wire past the next device does not use the duct");
            helper.assertTrue(between.route(from, pos, point(pos, facing, 13, 3, 14), pos, facing, 0) != null, "a wire along a row does not use the duct");
            helper.assertTrue(network.route(from, pos, point(far.relative(facing), facing, 9, 3, 14), far.relative(facing), facing, 0) == null, "into a panel in front of it");
        }
        helper.succeed();
    }
}