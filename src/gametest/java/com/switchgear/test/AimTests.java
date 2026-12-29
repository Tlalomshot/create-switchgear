package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.ThreePoleAttachment;
import com.switchgear.device.BreakerDevice;
import com.switchgear.door.DoorBlock;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Clicks like a player does: aims from the eye at what is drawn, and hits whatever is in the way. */
@GameTestHolder(TestMod.FIRST)
@PrefixGameTestTemplate(false)
public class AimTests {
    private static final BlockPos PANEL = new BlockPos(4, 2, 4);

    /** Where the buttons are drawn: their middle, on the front of the button. */
    private static final double[] GRAY = {5.2, 8.4}, YELLOW = {5.2, 6.4}, LEVER = {10, 7.4};

    private static Vec3 global(BlockPos abs, Direction facing, double x, double y, double z) {
        return VecHelper.rotateCentered(new Vec3(x / 16, y / 16, z / 16), -(facing.toYRot() + 180), Direction.Axis.Y).add(Vec3.atLowerCornerOf(abs));
    }

    @GameTest(template = "empty")
    public static void everyButtonOfABreakerCanBeHit(GameTestHelper helper) {
        int wrong = 0, tried = 0;
        StringBuilder first = new StringBuilder();
        for (String id : new String[]{"mccb", "breaker_3p"})
            for (Direction facing : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
                Kit kit = new Kit(helper);
                BlockPos abs = helper.absolutePos(PANEL);
                helper.setBlock(PANEL, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, facing));
                ItemStack stack = Switchgear.DEVICES.get(id).toStack();
                kit.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                helper.getLevel().getBlockState(abs).useItemOn(stack, helper.getLevel(), kit.player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(global(abs, facing, 8, 8, 11), facing, abs, false));
                // The next panels catch what misses this one.
                for (int side = -1; side <= 1; side++)
                    for (int up = -1; up <= 1; up++)
                        if (side != 0 || up != 0)
                            helper.setBlock(PANEL.relative(facing.getClockWise(), side).above(up), CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, facing));
                helper.setBlock(PANEL.relative(facing), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.OPEN, true));
                BreakerDevice breaker = (BreakerDevice) ((ElectricalPanelDevice) kit.device(PANEL, ElectricalPanelDevice.class)).attachments[0];
                for (double distance : new double[]{13, 18, 22, 26, 32, 40, 48})
                    for (double side : new double[]{-24, -16, -8, 0, 8, 16, 24, 32})
                        for (double height : new double[]{-14, 0, 12, 24})
                            for (double[] target : new double[][]{GRAY, YELLOW, LEVER}) {
                                Vec3 eye = global(abs, facing, side, height, 8 - distance);
                                Vec3 aim = global(abs, facing, target[0], target[1], 8.1);
                                kit.player.setPos(eye.x, eye.y - kit.player.getEyeHeight(), eye.z);
                                BlockHitResult hit = helper.getLevel().clip(new ClipContext(eye, eye.add(aim.subtract(eye).normalize().scale(4.5)),
                                        ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, kit.player));
                                // The leaf of the door hides it from there.
                                BlockPos clicked = hit.getBlockPos();
                                if (!(helper.getLevel().getBlockState(clicked).getBlock() instanceof ElectricalPanelBlock))
                                    continue;
                                // So does the wall of its frame.
                                if (com.switchgear.door.DoorFrame.isHit(helper.getLevel(), hit))
                                    continue;
                                tried++;
                                breaker.settings[0] = 3;
                                breaker.settings[1] = 1;
                                breaker.closed = false;
                                kit.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                if (!net.neoforged.neoforge.common.CommonHooks.onRightClickBlock(kit.player, InteractionHand.MAIN_HAND, clicked, hit).isCanceled())
                                    helper.getLevel().getBlockState(clicked).useItemOn(ItemStack.EMPTY, helper.getLevel(), kit.player, InteractionHand.MAIN_HAND, hit);
                                var slider = com.switchgear.slider.SliderTarget.find(helper.getLevel(), kit.player, ItemStack.EMPTY, hit);
                                int expected = target == GRAY ? 0 : target == YELLOW ? 1 : -1;
                                if ((slider == null ? -1 : slider.slider().id()) != expected || breaker.settings[0] != 3 || breaker.settings[1] != 1 || breaker.closed != (target == LEVER)) {
                                    if (wrong++ < 12)
                                        first.append(String.format("%n%s %s eye %.0f %.0f %.0f at %.1f %.1f: %d %d %s, hit %s", id, facing, side, height, distance,
                                                target[0], target[1], breaker.settings[0], breaker.settings[1], breaker.closed, hit.getDirection()));
                                }
                            }
                for (int side = -1; side <= 1; side++)
                    for (int up = -1; up <= 1; up++)
                        helper.setBlock(PANEL.relative(facing.getClockWise(), side).above(up), net.minecraft.world.level.block.Blocks.AIR);
                helper.setBlock(PANEL.relative(facing), net.minecraft.world.level.block.Blocks.AIR);
                helper.setBlock(PANEL, net.minecraft.world.level.block.Blocks.AIR);
            }
        LogUtils.getLogger().info("[aim] {} of {} clicks wrong{}", wrong, tried, first);
        helper.assertTrue(wrong == 0 && tried > 1500, wrong + " of " + tried + " clicks do something else");
        helper.succeed();
    }
}
