package com.switchgear.motor;

import com.switchgear.Switchgear;
import com.george_vi.electroenergetics.CEEItems;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.content.wire_spool.EmptySpoolItem;
import com.george_vi.electroenergetics.content.wire_spool.WireSpoolItem;
import com.george_vi.electroenergetics.foundation.base.DirectionalKineticElectricBlock;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.foundation.block.IBE;
import com.switchgear.Turned;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.Map;

public class MotorBlock extends DirectionalKineticElectricBlock<MotorDevice> implements IBE<MotorBlockEntity> {
    /** Whether an {@link Encoder} sits behind it. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty ENCODER = net.minecraft.world.level.block.state.properties.BooleanProperty.create("encoder");

    public final MotorKind kind;
    private final Turned shape;
    final Turned rearShape;
    /** Of the third block, only for the longest ones. */
    final Turned tailShape;

    public MotorBlock(Properties properties, MotorKind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(ENCODER, false).setValue(MotorStyle.PROPERTY, MotorStyle.ORIGINAL));
        double left = 8 - kind.width / 2;
        double right = 8 + kind.width / 2;
        double top = 8 + kind.width / 2;
        shape = new Turned(Shapes.or(Block.box(left, 0, kind.front, right, top, Math.min(16, kind.rear)),
                Block.box(8 - kind.boxHalf, 0, kind.boxFront, 8 + kind.boxHalf, kind.boxTop + 0.5, kind.boxFront + kind.boxLength)));
        rearShape = MotorRearBlock.shape(left, right, top, 0, Math.max(1, Math.min(16, kind.rear - 16)));
        tailShape = MotorRearBlock.shape(left, right, top, 0, Math.max(1, kind.rear - 32));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(ENCODER, MotorStyle.PROPERTY));
    }

    @Override
    protected java.util.List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        java.util.List<ItemStack> drops = new java.util.ArrayList<>(super.getDrops(state, params));
        for (ItemStack drop : drops)
            if (drop.is(asItem()))
                state.getValue(MotorStyle.PROPERTY).set(drop);
        if (state.getValue(ENCODER) && !drops.isEmpty())
            drops.add(Switchgear.ENCODER.toStack());
        if (!drops.isEmpty() && params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY) instanceof MotorBlockEntity be)
            drops.addAll(MotorAddon.items(be));
        return drops;
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, net.minecraft.world.phys.HitResult target, LevelReader level, BlockPos pos, Player player) {
        return MotorStyle.item(state);
    }

    // ---- the other blocks of long motors

    /** @param block 1 for the one behind the motor, 2 for the one after that */
    private static BlockPos rearPos(BlockPos pos, BlockState state, int block) {
        return pos.relative(state.getValue(FACING).getOpposite(), block);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        if (state != null)
            state = state.setValue(MotorStyle.PROPERTY, MotorStyle.of(context.getItemInHand()));
        if (state == null || !kind.isLong())
            return state;
        Level level = context.getLevel();
        for (int i = 1; i < kind.length(); i++) {
            BlockPos rear = rearPos(context.getClickedPos(), state, i);
            if (level.getBlockState(rear).canBeReplaced(context) && level.getWorldBorder().isWithinBounds(rear) && !level.isOutsideBuildHeight(rear))
                continue;
            if (context.getPlayer() != null)
                context.getPlayer().displayClientMessage(Component.translatable("switchgear.motor.no_space", kind.length() - 1).withStyle(ChatFormatting.RED), true);
            return null;
        }
        return state;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level.isClientSide() || !kind.isLong() || oldState.is(this))
            return;
        for (int i = 1; i < kind.length(); i++) {
            BlockPos rear = rearPos(pos, state, i);
            if (level.getBlockState(rear).canBeReplaced())
                level.setBlockAndUpdate(rear, Switchgear.MOTOR_REAR.get().defaultBlockState().setValue(FACING, state.getValue(FACING))
                        .setValue(MotorRearBlock.TAIL, i == 2 ? kind.tail() : 0).setValue(MotorStyle.PROPERTY, state.getValue(MotorStyle.PROPERTY)));
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (level.isClientSide() || !kind.isLong() || newState.is(this))
            return;
        for (int i = 1; i < kind.length(); i++) {
            BlockPos rear = rearPos(pos, state, i);
            BlockState rearState = level.getBlockState(rear);
            if (rearState.is(Switchgear.MOTOR_REAR.get()) && rearState.getValue(FACING) == state.getValue(FACING) && rearState.getValue(MotorRearBlock.TAIL) == (i == 2 ? kind.tail() : 0))
                level.removeBlock(rear, false);
        }
    }

    /** Takes the encoder, the fan and the sensor off first. Turning a long motor would leave its other blocks behind. */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if (MotorAddon.takeOff(context.getLevel(), context.getClickedPos(), state, context.getPlayer()))
            return InteractionResult.SUCCESS;
        return kind.isLong() ? InteractionResult.PASS : super.onWrenched(state, context);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape.get(state.getValue(FACING));
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face == state.getValue(FACING);
    }

    // ---- terminal box

    /** Client only: set while Electro Energetics marks the terminal under the cursor. */
    public static boolean markingTerminals;

    public static boolean isBoxOpen(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof MotorBlockEntity be && be.boxOpen;
    }

    /** The studs, because the closest of these is the one that gets clicked. */
    @Override
    public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) {
        Map<Integer, Vec3> nodes = Turned.nodes(kind.studs, state.getValue(FACING));
        nodes.remove(kind.nodeNames.length);
        if (state.getValue(ENCODER))
            Encoder.addNodes(kind, state.getValue(FACING), nodes);
        MotorAddon.addNodes(level, pos, kind, state.getValue(FACING), nodes);
        return nodes;
    }

    /** The end of the wire, at the gland behind the box. The cores inside of the box are drawn by the motor. */
    @Override
    public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int id) {
        if (Encoder.isTerminal(id))
            return Turned.node(kind.encoder, state.getValue(FACING), id - Encoder.S1);
        MotorAddon addon = MotorAddon.at(id);
        if (addon != null)
            return addon.position(kind, state.getValue(FACING), id);
        return Turned.node(markingTerminals && level.isClientSide() ? kind.studs : kind.exits, state.getValue(FACING), id);
    }

    @Override
    public boolean isNodeAccessible(Level level, BlockPos pos, BlockState state, int id) {
        return Encoder.isTerminal(id) || MotorAddon.at(id) != null || isBoxOpen(level, pos);
    }

    private boolean isBox(BlockPos pos, BlockState state, BlockHitResult hit) {
        Vec3 middle = Turned.node(kind.studs, state.getValue(FACING), kind.nodeNames.length).add(Vec3.atLowerCornerOf(pos));
        return hit.getLocation().distanceTo(middle) < 5.4 / 16;
    }

    private static void toggleBox(Level level, BlockPos pos, Player player, boolean hint) {
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof MotorBlockEntity be))
            return;
        be.boxOpen = !be.boxOpen;
        be.setChanged();
        be.sendData();
        level.playSound(null, pos, be.boxOpen ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.4f, 1.5f);
        if (hint)
            player.displayClientMessage(Component.translatable("switchgear.motor.box_opened"), true);
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        if (Encoder.isTerminal(id))
            return Component.translatable("switchgear.node.encoder_" + (id - Encoder.S1 + 1));
        MotorAddon addon = MotorAddon.at(id);
        if (addon != null)
            return Component.translatable("switchgear.node." + addon.id + "_" + (id - addon.node + 1));
        return Component.translatable("switchgear.node." + kind.nodeNames[Math.min(id, kind.nodeNames.length - 1)]);
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return 1.6f / 16f;
    }

    /** An empty hand opens the terminal box or reverses a single phase motor, a copper wire spool rewinds a burnt one. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        MotorAddon addon = MotorAddon.of(stack);
        if (addon != null) {
            if (addon.isOn(level, pos))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (level instanceof ServerLevel server)
                addon.putOn(server, pos, state, player, stack);
            return ItemInteractionResult.SUCCESS;
        }
        if (stack.is(Switchgear.ENCODER.get())) {
            if (state.getValue(ENCODER))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (level instanceof ServerLevel server)
                Encoder.putOn(server, pos, state, player, stack);
            return ItemInteractionResult.SUCCESS;
        }
        boolean rewind = CEEItems.COPPER_WIRE_SPOOL.isIn(stack)
                && level.getBlockEntity(pos) instanceof MotorBlockEntity be && be.burnt;
        boolean wiring = stack.getItem() instanceof WireSpoolItem || stack.getItem() instanceof com.switchgear.socket.PlugItem || stack.getItem() instanceof EmptySpoolItem;
        if (!rewind && (stack.isEmpty() && isBox(pos, state, hit) || wiring && !isBoxOpen(level, pos) && !(state.getValue(ENCODER) && Encoder.isNear(kind, pos, state, hit)) && !MotorAddon.isNear(level, kind, pos, state, hit))) {
            toggleBox(level, pos, player, wiring);
            return ItemInteractionResult.SUCCESS;
        }
        if (!rewind && !(stack.isEmpty() && !kind.threePhase()))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!(level instanceof ServerLevel server))
            return ItemInteractionResult.SUCCESS;
        MotorDevice device = DevicesSavedData.load(server).getDevice(pos, MotorDevice.class);
        if (device == null)
            return ItemInteractionResult.SUCCESS;

        if (rewind) {
            device.repair();
            if (!player.isCreative())
                stack.shrink(1);
            AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 1, 1);
            player.displayClientMessage(Component.translatable("switchgear.motor.repaired").withStyle(ChatFormatting.GREEN), true);
        } else {
            device.reversed = !device.reversed;
            player.displayClientMessage(Component.translatable("switchgear.motor." + (device.reversed ? "reverse" : "forward")), true);
        }
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    public SimulatedDeviceType<MotorDevice> getDevice() {
        return Switchgear.MOTOR_DEVICES.get(kind).get();
    }

    @Override
    public Class<MotorBlockEntity> getBlockEntityClass() {
        return MotorBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends MotorBlockEntity> getBlockEntityType() {
        return Switchgear.MOTOR_BLOCK_ENTITY.get();
    }
}