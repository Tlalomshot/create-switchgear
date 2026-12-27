package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.cable.CableEntryDevice;
import com.switchgear.cable.PanoWires;
import com.switchgear.device.CableDuctDevice;
import com.switchgear.tray.CableTrayBlock;
import com.switchgear.tray.CableTrayDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TestMod.SECOND)
@PrefixGameTestTemplate(false)
public class TrayTests {
    private static final BlockPos BATTERY = new BlockPos(1, 1, 1);
    private static final BlockPos LOAD = new BlockPos(6, 1, 1);

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void ductsJoinAcrossPanels(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        kit.resistor(LOAD);
        CableDuctDevice[] ducts = new CableDuctDevice[3];
        for (int i = 0; i < 3; i++)
            ducts[i] = kit.panel(new BlockPos(3 + i, 2, 5), "cable_duct");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(BATTERY, 230);
                    kit.ohms(LOAD, 100);
                    kit.wire(kit.plus(BATTERY), ducts[0].node(CableDuctDevice.terminal(0, true)));
                    kit.wire(kit.minus(BATTERY), ducts[0].node(CableDuctDevice.terminal(3, true)));
                    kit.wire(ducts[2].node(CableDuctDevice.terminal(0, false)), kit.node(LOAD, 0));
                    kit.wire(ducts[2].node(CableDuctDevice.terminal(3, false)), kit.node(LOAD, 1));
                })
                .thenExecuteAfter(15, () -> {
                    kit.near(230, ducts[2].shown[0], 2, "voltage at the other end");
                    kit.near(0, ducts[2].shown[1] < 200 ? 0 : 1, 0.1, "wires 1 and 2 are mixed up");
                    helper.setBlock(new BlockPos(4, 2, 5), Blocks.AIR);
                })
                .thenExecuteAfter(15, () -> kit.near(0, ducts[2].shown[0], 2, "voltage without the duct in between"))
                .thenSucceed();
    }

    /** Clicks on the side of a stone. */
    private static BlockPos place(Kit kit, BlockPos stone, Direction side) {
        kit.helper.setBlock(stone, Blocks.STONE);
        ItemStack stack = new ItemStack(Switchgear.TRAY.get());
        kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos abs = kit.helper.absolutePos(stone);
        stack.useOn(new UseOnContext(kit.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs).relative(side, 0.5), side, abs, false)));
        BlockPos tray = stone.relative(side);
        kit.helper.assertTrue(kit.helper.getBlockState(tray).is(Switchgear.TRAY.get()), "no tray at " + tray);
        return tray;
    }

    private static void cable(Kit kit, InWorldNode a, InWorldNode b) {
        InfrastructureSavedData.load(kit.helper.getLevel()).connect(a, b, PanoWires.FIVE_CORE.get());
    }

    /** Along a wall, up to the ceiling and out into the room. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void traysCarryAllFiveCores(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        kit.battery(BATTERY);
        kit.resistor(LOAD);
        CableEntryDevice in = kit.panel(new BlockPos(1, 2, 3), "cable_entry");
        CableEntryDevice out = kit.panel(new BlockPos(7, 2, 3), "cable_entry");
        BlockPos first = place(kit, new BlockPos(2, 2, 7), Direction.NORTH);
        BlockPos middle = place(kit, new BlockPos(3, 2, 7), Direction.NORTH);
        place(kit, new BlockPos(4, 2, 7), Direction.NORTH);
        place(kit, new BlockPos(4, 3, 7), Direction.NORTH);
        BlockPos last = place(kit, new BlockPos(4, 4, 5), Direction.DOWN);
        helper.assertTrue(helper.getBlockState(last).getValue(CableTrayBlock.FACING) == Direction.DOWN, "ceiling");
        helper.startSequence()
                .thenExecuteAfter(8, () -> {
                    kit.volts(BATTERY, 230);
                    kit.ohms(LOAD, 100);
                    cable(kit, in.cableNode(), kit.node(first, CableTrayDevice.CABLE));
                    cable(kit, kit.node(last, CableTrayDevice.CABLE), out.cableNode());
                })
                .thenExecute(() -> {
                    kit.wire(kit.plus(BATTERY), in.cores()[0]);
                    kit.wire(kit.minus(BATTERY), in.cores()[3]);
                    kit.wire(out.cores()[0], kit.node(LOAD, 0));
                    kit.wire(out.cores()[3], kit.node(LOAD, 1));
                })
                .thenExecuteAfter(30, () -> {
                    CableTrayDevice end = kit.device(last, CableTrayDevice.class);
                    helper.assertTrue(end.cores()[0].equals(kit.device(first, CableTrayDevice.class).cores()[0]), "the corner does not join");
                    double volts = out.shown[0];
                    kit.near(230, volts, 3, "voltage behind the trays");
                    // Another cable between two pieces of the same run must do no harm.
                    cable(kit, kit.node(first, CableTrayDevice.CABLE), kit.node(last, CableTrayDevice.CABLE));
                })
                .thenExecuteAfter(10, () -> { kit.near(230, out.shown[0], 3, "voltage with a loop"); helper.setBlock(middle, Blocks.AIR); })
                .thenExecuteAfter(30, () -> {
                    kit.near(230, out.shown[0], 3, "the loop does not replace the missing piece");
                    helper.setBlock(first, Blocks.AIR);
                })
                .thenExecuteAfter(30, () -> kit.near(0, out.shown[0], 2, "voltage after the first piece was removed"))
                .thenSucceed();
    }
}
