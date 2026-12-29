package com.switchgear.door;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.switchgear.ThreePoleAttachment;
import com.switchgear.home.HomePanelBlock;
import net.createmod.catnip.math.VecHelper;
import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * The walls between a door and the panel behind it. They are drawn by the door, but stand in the block of the panel, so the panel
 * has to be as solid there as it looks.
 */
public class DoorFrame {
    /** [pixels] */
    static final double THICK = 0.7;
    /** Where the housing of the panel itself begins */
    private static final double DEPTH = 11;
    private static final BooleanProperty[] SIDES = {DoorBlock.LEFT, DoorBlock.RIGHT, DoorBlock.TOP, DoorBlock.BOTTOM};
    /** By the sides that have a wall, as bits. */
    private static final VoxelShaper[] WALLS = new VoxelShaper[1 << SIDES.length];

    static {
        for (int sides = 1; sides < WALLS.length; sides++)
            WALLS[sides] = VoxelShaper.forHorizontal(walls(sides, 0, DEPTH), Direction.NORTH);
    }

    /** Seen from the front, x grows to the left. */
    static VoxelShape walls(int sides, double from, double to) {
        VoxelShape[] each = {Block.box(16 - THICK, 0, from, 16, 16, to), Block.box(0, 0, from, THICK, 16, to),
                Block.box(0, 16 - THICK, from, 16, 16, to), Block.box(0, 0, from, 16, THICK, to)};
        VoxelShape all = Shapes.empty();
        for (int i = 0; i < each.length; i++)
            if ((sides & 1 << i) != 0)
                all = Shapes.or(all, each[i]);
        return all;
    }

    static int sides(BlockState door) {
        int sides = 0;
        for (int i = 0; i < SIDES.length; i++)
            if (door.getValue(SIDES[i]))
                sides |= 1 << i;
        return sides;
    }

    /** @return the walls in the block of this panel */
    private static int around(BlockGetter level, BlockPos pos, BlockState panel) {
        Direction facing = panel.getValue(ElectricalPanelBlock.FACING);
        BlockState door = level.getBlockState(pos.relative(facing));
        return door.getBlock() instanceof DoorBlock && door.getValue(DoorBlock.FACING) == facing ? sides(door) : 0;
    }

    public static VoxelShape with(VoxelShape shape, BlockGetter level, BlockPos pos, BlockState panel) {
        int sides = around(level, pos, panel);
        return sides == 0 ? shape : Shapes.or(shape, WALLS[sides].get(panel.getValue(ElectricalPanelBlock.FACING)));
    }

    /** Whether this is a wall and not the panel. */
    public static boolean isHit(BlockGetter level, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        BlockState panel = level.getBlockState(pos);
        if (!(panel.getBlock() instanceof ElectricalPanelBlock) || panel.getBlock() instanceof HomePanelBlock)
            return false;
        int sides = around(level, pos, panel);
        if (sides == 0)
            return false;
        Vec3 at = VecHelper.rotateCentered(hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)), panel.getValue(ElectricalPanelBlock.FACING).toYRot() + 180, Direction.Axis.Y).scale(16);
        double wide = THICK + 0.05;
        return at.z < DEPTH - 0.01 && ((sides & 1) != 0 && at.x > 16 - wide || (sides & 2) != 0 && at.x < wide
                || (sides & 4) != 0 && at.y > 16 - wide || (sides & 8) != 0 && at.y < wide);
    }

    /** A click on a wall is one on the door. */
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        var level = event.getLevel();
        if (ThreePoleAttachment.isPanelTool(event.getItemStack()) || event.getEntity().isSecondaryUseActive() && !event.getItemStack().isEmpty() || !isHit(level, event.getHitVec()))
            return;
        Direction facing = level.getBlockState(event.getPos()).getValue(ElectricalPanelBlock.FACING);
        BlockPos door = event.getPos().relative(facing);
        // In a corner, where nothing is mounted
        Vec3 corner = VecHelper.rotateCentered(new Vec3(0.02, 0.02, 13 / 16d), -(facing.toYRot() + 180), Direction.Axis.Y).add(Vec3.atLowerCornerOf(door));
        ItemInteractionResult result = level.getBlockState(door).useItemOn(event.getItemStack(), level, event.getEntity(), event.getHand(), new BlockHitResult(corner, facing, door, false));
        if (!result.consumesAction())
            return;
        event.setCancellationResult(result.result());
        event.setCanceled(true);
    }
}