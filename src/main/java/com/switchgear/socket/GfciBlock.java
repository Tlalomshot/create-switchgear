package com.switchgear.socket;

import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.switchgear.ThreePoleAttachment;
import net.createmod.catnip.math.VecHelper;
import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Outlet with a black TEST and a red RESET button. */
public class GfciBlock extends SocketBlock {
    /** The RESET button has jumped out. */
    public static final BooleanProperty TRIPPED = BooleanProperty.create("tripped");
    private static final VoxelShaper SHAPE = VoxelShaper.forHorizontal(box(4, 2, 13, 12, 14, 16), Direction.NORTH);

    public GfciBlock(Properties properties) {
        super(properties, SocketKind.GFCI);
        registerDefaultState(defaultBlockState().setValue(TRIPPED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(TRIPPED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE.get(state.getValue(FACING));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        Vec3 at = VecHelper.rotateCentered(hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)), state.getValue(FACING).toYRot() + 180, Direction.Axis.Y);
        boolean buttons = at.y > 6.9 / 16 && at.y < 9 / 16d && hit.getDirection() == state.getValue(FACING);
        if (!buttons || stack.getItem() instanceof PlugItem || ThreePoleAttachment.isPanelTool(stack))
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        // Seen from the front, x grows to the left, where TEST is.
        if (level instanceof ServerLevel server && DevicesSavedData.load(server).getDevice(pos, SocketDevice.class) instanceof GfciDevice device)
            device.press(at.x > 0.5);
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }
}
