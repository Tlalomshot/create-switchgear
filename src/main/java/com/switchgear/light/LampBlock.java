package com.switchgear.light;

import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.switchgear.Switchgear;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A lamp for a house. Everything about it is in its state, so schematics take it along. */
public class LampBlock extends SimpleElectricalDeviceBlock<LampDevice> {
    /** Away from the block that it is mounted on. */
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final IntegerProperty LIGHT = IntegerProperty.create("light", 0, 15);

    public final LampKind kind;

    public LampBlock(Properties properties, LampKind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, kind.facing(Direction.NORTH, Direction.SOUTH)).setValue(LIGHT, 0).setValue(HomeStyle.PROPERTY, HomeStyle.MODERN));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(FACING, LIGHT, HomeStyle.PROPERTY));
    }

    // ---- the upper half of a standing one

    private static BlockState top(BlockState state) {
        return Switchgear.FLOOR_LAMP_TOP.get().defaultBlockState().setValue(HomeStyle.PROPERTY, state.getValue(HomeStyle.PROPERTY)).setValue(LIGHT, state.getValue(LIGHT));
    }

    /** Changes the state, and the upper half with it. */
    private void change(Level level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
        if (kind == LampKind.FLOOR && level.getBlockState(pos.above()).is(Switchgear.FLOOR_LAMP_TOP.get()))
            level.setBlock(pos.above(), top(state), Block.UPDATE_ALL);
    }

    void shine(Level level, BlockPos pos, BlockState state, int light) {
        change(level, pos, state.setValue(LIGHT, light));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos above = context.getClickedPos().above();
        if (kind == LampKind.FLOOR && (context.getLevel().isOutsideBuildHeight(above) || !context.getLevel().getBlockState(above).canBeReplaced(context)))
            return null;
        return defaultBlockState().setValue(FACING, kind.facing(context.getClickedFace(), context.getHorizontalDirection())).setValue(HomeStyle.PROPERTY, HomeStyle.of(context.getItemInHand()));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (kind == LampKind.FLOOR && !level.isClientSide())
            level.setBlock(pos.above(), top(state), Block.UPDATE_ALL);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (kind == LampKind.FLOOR && !newState.is(this) && level.getBlockState(pos.above()).is(Switchgear.FLOOR_LAMP_TOP.get()))
            level.removeBlock(pos.above(), false);
    }

    // ----

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return kind.shape(state.getValue(HomeStyle.PROPERTY), state.getValue(FACING));
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    /** The same lamp in another look changes this one. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(asItem()) || HomeStyle.of(stack) == state.getValue(HomeStyle.PROPERTY))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide()) {
            change(level, pos, state.setValue(HomeStyle.PROPERTY, HomeStyle.of(stack)));
            com.simibubi.create.AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 0.6f, 1.1f);
        }
        return ItemInteractionResult.SUCCESS;
    }

    /** It only fits the way it was put there. */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        return InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(HomeStyle.of(stack).title().copy().withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal((int) LampDevice.VOLTS + " V, " + kind.watts + " W").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.home_style.change").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return HomeStyle.item(this, state);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        for (ItemStack drop : drops)
            if (drop.is(asItem()))
                state.getValue(HomeStyle.PROPERTY).set(drop);
        return drops;
    }

    @Override
    public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) {
        Map<Integer, Vec3> nodes = new HashMap<>();
        for (int i = 0; i < kind.nodeCount(); i++)
            nodes.put(i, kind.node(i, state.getValue(FACING)));
        return nodes;
    }

    @Override
    public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int id) {
        return kind.node(id, state.getValue(FACING));
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return 1.6f / 16f;
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        return Component.translatable("switchgear.node." + (id == 0 ? "l" : "n"));
    }

    @Override
    public SimulatedDeviceType<LampDevice> getDevice() {
        return Switchgear.LAMP_DEVICES.get(kind).get();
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
