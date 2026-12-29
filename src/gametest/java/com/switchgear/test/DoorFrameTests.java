package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.switchgear.Switchgear;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorFrame;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The walls of a door that reach back to the panel are as solid as they look. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class DoorFrameTests {
    private static final BlockPos PANEL = new BlockPos(4, 3, 4);

    private static Vec3 global(BlockPos abs, Direction facing, double x, double y, double z) {
        return VecHelper.rotateCentered(new Vec3(x / 16, y / 16, z / 16), -(facing.toYRot() + 180), Direction.Axis.Y).add(Vec3.atLowerCornerOf(abs));
    }

    private static BlockHitResult look(GameTestHelper helper, Kit kit, Vec3 from, Vec3 to, ClipContext.Block what) {
        return helper.getLevel().clip(new ClipContext(from, to, what, ClipContext.Fluid.NONE, kit.player));
    }

    /** From both sides, above and below, at the space between door and panel. Open and closed, to all sides. */
    @GameTest(template = "empty")
    public static void wallsAreSolid(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos abs = helper.absolutePos(PANEL);
        double[][] outside = {{24, 8}, {-8, 8}, {8, 24}, {8, -8}};
        for (Direction facing : Direction.Plane.HORIZONTAL)
            for (boolean open : new boolean[]{false, true}) {
                helper.setBlock(PANEL, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, facing));
                helper.setBlock(PANEL.relative(facing), net.minecraft.world.level.block.Blocks.AIR);
                for (double[] at : outside)
                    helper.assertTrue(look(helper, kit, global(abs, facing, at[0], at[1], 5), global(abs, facing, 8, 8, 5), ClipContext.Block.COLLIDER).getType() == HitResult.Type.MISS, "a wall without a door");
                helper.setBlock(PANEL.relative(facing), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.OPEN, open));
                for (double[] at : outside)
                    // One in the block of the panel, and one in the block of the door.
                    for (double z : new double[]{5, -1}) {
                        for (ClipContext.Block what : new ClipContext.Block[]{ClipContext.Block.OUTLINE, ClipContext.Block.COLLIDER}) {
                            BlockHitResult hit = look(helper, kit, global(abs, facing, at[0], at[1], z), global(abs, facing, 8, 8, z), what);
                            helper.assertTrue(hit.getType() == HitResult.Type.BLOCK, "nothing at " + at[0] + ", " + at[1] + ", " + z + " to the " + facing + ", open " + open);
                            helper.assertTrue(z < 0 || DoorFrame.isHit(helper.getLevel(), hit), "takes the wall for the panel");
                        }
                    }
                BlockHitResult front = look(helper, kit, global(abs, facing, 8, 8, -30), global(abs, facing, 8, 8, 15), ClipContext.Block.OUTLINE);
                helper.assertFalse(DoorFrame.isHit(helper.getLevel(), front), "takes the panel for a wall");
                // An empty hand opens and closes it from the side.
                BlockHitResult side = look(helper, kit, global(abs, facing, 24, 8, 5), global(abs, facing, 8, 8, 5), ClipContext.Block.OUTLINE);
                kit.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                helper.assertTrue(net.neoforged.neoforge.common.CommonHooks.onRightClickBlock(kit.player, InteractionHand.MAIN_HAND, side.getBlockPos(), side).isCanceled(), "the click goes through");
                helper.assertTrue(helper.getBlockState(PANEL.relative(facing)).getValue(DoorBlock.OPEN) != open, "the door does not move");
                helper.setBlock(PANEL.relative(facing), net.minecraft.world.level.block.Blocks.AIR);
            }
        helper.succeed();
    }

    /** Between two doors of one cabinet there is no wall. */
    @GameTest(template = "empty")
    public static void wideCabinetsAreOpenInside(GameTestHelper helper) {
        Kit kit = new Kit(helper);
        BlockPos[] panels = {PANEL, PANEL.east()};
        for (BlockPos panel : panels) {
            helper.setBlock(panel, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            helper.setBlock(panel.north(), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
        }
        for (BlockPos panel : panels) {
            BlockPos door = helper.absolutePos(panel.north());
            helper.getLevel().setBlockAndUpdate(door, Block.updateFromNeighbourShapes(helper.getLevel().getBlockState(door), helper.getLevel(), door));
        }
        BlockPos abs = helper.absolutePos(PANEL);
        helper.assertTrue(look(helper, kit, global(abs, Direction.NORTH, 8, 8, 5), global(abs, Direction.NORTH, 24, 8, 5), ClipContext.Block.COLLIDER).getType() == HitResult.Type.MISS, "a wall in the middle");
        helper.assertTrue(look(helper, kit, global(abs, Direction.NORTH, -8, 8, 5), global(abs, Direction.NORTH, 24, 8, 5), ClipContext.Block.COLLIDER).getType() == HitResult.Type.BLOCK, "no wall at the end");
        helper.succeed();
    }
}