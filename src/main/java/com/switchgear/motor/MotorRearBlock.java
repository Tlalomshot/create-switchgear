package com.switchgear.motor;

import com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.mojang.serialization.MapCodec;
import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Second half of a long motor. Invisible, because the model of the first half covers both, and passes everything on to it. */
public class MotorRearBlock extends DirectionalBlock implements IWrenchable, IProxyHoveringInformation {
    private static final MapCodec<MotorRearBlock> CODEC = simpleCodec(MotorRearBlock::new);

    public MotorRearBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<MotorRearBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** The shaft side, like the motor itself. */
    public static BlockPos motorPos(BlockPos pos, BlockState state) {
        return pos.relative(state.getValue(FACING));
    }

    /** @return null if it is gone */
    private static MotorBlock motor(BlockGetter level, BlockPos pos, BlockState state) {
        BlockState front = level.getBlockState(motorPos(pos, state));
        return front.getBlock() instanceof MotorBlock motor && motor.kind.isLong()
                && front.getValue(MotorBlock.FACING) == state.getValue(FACING) ? motor : null;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        MotorBlock motor = motor(level, pos, state);
        return motor == null ? Shapes.block() : motor.rearShape.get(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    static VoxelShaper shape(double x1, double x2, double top, double z1, double z2) {
        return VoxelShaper.forDirectional(Block.box(x1, 0, z1, x2, top, z2), Direction.NORTH);
    }

    @Override
    public BlockPos getInformationSource(Level level, BlockPos pos, BlockState state) {
        return motorPos(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (motor(level, pos, state) == null)
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        BlockPos front = motorPos(pos, state);
        return level.getBlockState(front).useItemOn(stack, level, player, hand, hit.withPosition(front));
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        MotorBlock motor = motor(level, context.getClickedPos(), state);
        if (motor == null)
            return IWrenchable.super.onSneakWrenched(state, context);
        BlockPos front = motorPos(context.getClickedPos(), state);
        return motor.onSneakWrenched(level.getBlockState(front), new UseOnContext(level, context.getPlayer(), context.getHand(),
                context.getItemInHand(), new BlockHitResult(context.getClickLocation(), context.getClickedFace(), front, false)));
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        MotorBlock motor = motor(level, pos, state);
        if (motor != null && player.isCreative()) {
            // Without this, breaking the rear in creative mode would drop the motor.
            BlockPos front = motorPos(pos, state);
            motor.playerWillDestroy(level, front, level.getBlockState(front), player);
            level.removeBlock(front, false);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide() && !newState.is(this) && motor(level, pos, state) != null)
            level.destroyBlock(motorPos(pos, state), true);
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        MotorBlock motor = motor(level, pos, state);
        return motor == null ? ItemStack.EMPTY : new ItemStack(motor);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }
}