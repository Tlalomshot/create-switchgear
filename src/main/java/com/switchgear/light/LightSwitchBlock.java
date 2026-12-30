package com.switchgear.light;

import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.switchgear.Switchgear;
import com.switchgear.ThreePoleAttachment;
import com.switchgear.slider.Slider;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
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

/** A light switch, two of them in one frame, or a dimmer. */
public class LightSwitchBlock extends SimpleElectricalDeviceBlock<LightSwitchDevice> {
    public static final int MAX = 10;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** The left one of two */
    public static final BooleanProperty ON = BooleanProperty.create("on");
    /** The right one of two */
    public static final BooleanProperty SECOND = BooleanProperty.create("second");
    /** Of the dimmer, in tenths of the voltage */
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 1, MAX);

    public final SwitchKind kind;

    public LightSwitchBlock(Properties properties, SwitchKind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(ON, false).setValue(SECOND, false).setValue(LEVEL, MAX).setValue(HomeStyle.PROPERTY, HomeStyle.MODERN));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(FACING, ON, SECOND, LEVEL, HomeStyle.PROPERTY));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        return defaultBlockState().setValue(FACING, face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite())
                .setValue(HomeStyle.PROPERTY, HomeStyle.of(context.getItemInHand()));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SwitchKind.shape(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    /** @return whether a point is on the right half, as one sees it from the front */
    private static boolean isRight(BlockState state, BlockPos pos, Vec3 point) {
        Direction right = state.getValue(FACING).getCounterClockWise();
        Vec3 from = point.subtract(Vec3.atCenterOf(pos));
        return from.x * right.getStepX() + from.z * right.getStepZ() > 0;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (ThreePoleAttachment.isPanelTool(stack))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide())
            return ItemInteractionResult.SUCCESS;
        if (stack.is(asItem()) && HomeStyle.of(stack) != state.getValue(HomeStyle.PROPERTY)) {
            level.setBlock(pos, state.setValue(HomeStyle.PROPERTY, HomeStyle.of(stack)), Block.UPDATE_ALL);
            com.simibubi.create.AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 0.6f, 1.1f);
            return ItemInteractionResult.SUCCESS;
        }
        BooleanProperty key = kind == SwitchKind.DOUBLE && isRight(state, pos, hit.getLocation()) ? SECOND : ON;
        BlockState changed = state.cycle(key);
        level.setBlock(pos, changed, Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3f, changed.getValue(key) ? 0.9f : 0.8f);
        return ItemInteractionResult.SUCCESS;
    }

    /** @return null if there is nothing to choose */
    public Slider slider(BlockState state) {
        return kind == SwitchKind.DIMMER ? new Slider(0, Slider.title(kind.id), state.getValue(LEVEL) - 1, MAX, choice -> Component.literal("%" + (choice + 1) * 100 / MAX)) : null;
    }

    /** @return whether there is such a choice */
    public boolean slide(Level level, BlockPos pos, BlockState state, int choice) {
        if (kind != SwitchKind.DIMMER || choice < 0 || choice >= MAX)
            return false;
        level.setBlock(pos, state.setValue(LEVEL, choice + 1).setValue(ON, true), Block.UPDATE_ALL);
        com.simibubi.create.AllSoundEvents.SCROLL_VALUE.playOnServer(level, pos, 0.5f, 0.8f + choice * 0.05f);
        return true;
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        return InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(HomeStyle.of(stack).title().copy().withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip." + kind.id, kind.amps).withStyle(ChatFormatting.GRAY));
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
        for (int i = 0; i < SwitchKind.nodeCount(); i++)
            nodes.put(i, SwitchKind.node(i, state.getValue(FACING)));
        return nodes;
    }

    @Override
    public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int id) {
        return SwitchKind.node(id, state.getValue(FACING));
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return 1.6f / 16f;
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        return Component.translatable("switchgear.node." + kind.nodeNames[Math.min(id, kind.nodeNames.length - 1)]);
    }

    @Override
    public SimulatedDeviceType<LightSwitchDevice> getDevice() {
        return Switchgear.SWITCH_DEVICES.get(kind).get();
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
