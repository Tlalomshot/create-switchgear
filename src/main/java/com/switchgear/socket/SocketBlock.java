package com.switchgear.socket;

import com.switchgear.Switchgear;
import com.switchgear.ThreePoleAttachment;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.simibubi.create.foundation.block.IBE;
import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Wall socket. Its terminals are on the top, the entry for a five core cable is at the bottom. */
public class SocketBlock extends SimpleElectricalDeviceBlock<SocketDevice> implements IBE<SocketBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty PLUGGED = BooleanProperty.create("plugged");
    private static final String[] NODE_NAMES = {"l1", "l2", "l3", "n", "pe", "cable", "cable", "l_out", "n_out"};

    private static final VoxelShaper BIG = VoxelShaper.forHorizontal(box(2, 2, 10, 14, 14, 16), Direction.NORTH);
    private static final VoxelShaper SMALL = VoxelShaper.forHorizontal(box(4, 4, 11, 12, 13, 16), Direction.NORTH);

    public final SocketKind kind;

    public SocketBlock(Properties properties, SocketKind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PLUGGED, false).setValue(SocketStyle.PROPERTY, SocketStyle.ZINC));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(FACING, PLUGGED, SocketStyle.PROPERTY));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        return defaultBlockState().setValue(FACING, face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite())
                .setValue(SocketStyle.PROPERTY, SocketStyle.of(context.getItemInHand()));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (kind == SocketKind.THREE_PHASE ? BIG : SMALL).get(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    /** A plug that looks like its socket */
    static ItemStack plug(BlockState socket, SocketKind kind) {
        ItemStack plug = Switchgear.PLUGS.get(kind.plug()).toStack();
        return socket.getBlock() instanceof SocketBlock ? socket.getValue(SocketStyle.PROPERTY).set(plug) : plug;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext context, List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(SocketStyle.of(stack).title().copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.socket_style.change").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, net.minecraft.world.phys.HitResult target, net.minecraft.world.level.LevelReader level, BlockPos pos, Player player) {
        return state.getValue(SocketStyle.PROPERTY).set(new ItemStack(this));
    }

    /** A plug goes in, an empty hand pulls it out, a socket in another look changes this one. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (ThreePoleAttachment.isPanelTool(stack))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (stack.is(asItem()) && SocketStyle.of(stack) != state.getValue(SocketStyle.PROPERTY)) {
            if (!level.isClientSide()) {
                level.setBlock(pos, state.setValue(SocketStyle.PROPERTY, SocketStyle.of(stack)), Block.UPDATE_ALL);
                com.simibubi.create.AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 0.6f, 1.1f);
            }
            return ItemInteractionResult.SUCCESS;
        }
        boolean plug = stack.getItem() instanceof PlugItem;
        if (!plug && !(stack.isEmpty() && state.getValue(PLUGGED)))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!(level instanceof ServerLevel server))
            return ItemInteractionResult.SUCCESS;
        SocketDevice device = DevicesSavedData.load(server).getDevice(pos, SocketDevice.class);
        if (device == null)
            return ItemInteractionResult.SUCCESS;

        if (plug) {
            PlugItem.plugIn(stack, server, pos, device, player);
        } else if (device.machine() != null) {
            device.pull();
            if (!player.isCreative())
                player.getInventory().placeItemBackInInventory(plug(state, kind));
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.CONTACT_OPEN.get(), 0.7f, 0.8f);
        }
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = new ArrayList<>(super.getDrops(state, params));
        for (ItemStack drop : drops)
            if (drop.is(asItem()))
                state.getValue(SocketStyle.PROPERTY).set(drop);
        if (state.getValue(PLUGGED))
            drops.add(plug(state, kind));
        return drops;
    }

    @Override
    public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) {
        Map<Integer, Vec3> nodes = new HashMap<>();
        for (int id = 0; id <= kind.lastNode(); id++)
            if (id >= SocketDevice.CABLE || kind.hasCore(id))
                nodes.put(id, getNodePosition(level, pos, state, id));
        return nodes;
    }

    @Override
    public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int id) {
        return kind.nodes.getNodePos(state.getValue(FACING), id);
    }

    @Override
    public boolean isNodeAccessible(Level level, BlockPos pos, BlockState state, int id) {
        return id != SocketDevice.PLUG;
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return (id == SocketDevice.CABLE ? 3 : 1.8f) / 16f;
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        String name = kind != SocketKind.THREE_PHASE && id == 0 ? "l" : NODE_NAMES[id];
        return Component.translatable("switchgear.node." + name);
    }

    @Override
    public SimulatedDeviceType<SocketDevice> getDevice() {
        return Switchgear.SOCKET_DEVICES.get(kind).get();
    }

    @Override
    public Class<SocketBlockEntity> getBlockEntityClass() {
        return SocketBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends SocketBlockEntity> getBlockEntityType() {
        return Switchgear.SOCKET_BLOCK_ENTITY.get();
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