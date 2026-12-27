package com.switchgear.field;

import com.switchgear.slider.Slider;
import com.switchgear.Switchgear;
import com.switchgear.ThreePoleAttachment;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.foundation.block.IBE;
import net.createmod.catnip.math.VecHelper;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.Map;

public class FieldBlock extends SimpleElectricalDeviceBlock<FieldDevice> implements IBE<FieldBlockEntity> {
    /** Away from the block that it is mounted on. */
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    /** See {@link FieldDevice#signal}. */
    public static final IntegerProperty SIGNAL = IntegerProperty.create("signal", 0, 7);

    public final FieldKind kind;

    public FieldBlock(Properties properties, FieldKind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SIGNAL, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(FACING, SIGNAL));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        // Its display has to stand upright.
        if (kind == FieldKind.ELEVATOR_STATION && face.getAxis().isVertical())
            face = context.getHorizontalDirection().getOpposite();
        return defaultBlockState().setValue(FACING, face);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return kind.shape(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    /** An empty hand shows the level that the sensor reacts to. The slider changes it. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (kind == FieldKind.ELEVATOR_STATION && !ThreePoleAttachment.isPanelTool(stack))
            return callElevator(state, level, pos, player, hit);
        int[] settings = kind.settings();
        if (settings == null || !stack.isEmpty() || ThreePoleAttachment.isPanelTool(stack))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level instanceof ServerLevel server) {
            FieldDevice device = DevicesSavedData.load(server).getDevice(pos, FieldDevice.class);
            if (device != null)
                slide(server, pos, state, player, device.setting);
        }
        return ItemInteractionResult.SUCCESS;
    }

    private static ItemInteractionResult callElevator(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        Vec3 point = VecHelper.rotateCentered(hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)), state.getValue(FACING).toYRot() + 180, Direction.Axis.Y).scale(16);
        if (state.getValue(FACING).getAxis().isVertical() || point.y > 9.2)
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level instanceof ServerLevel server) {
            FieldDevice device = DevicesSavedData.load(server).getDevice(pos, FieldDevice.class);
            String problem = device == null ? "no_power" : device.pressCall(point.y > 6);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_ON, net.minecraft.sounds.SoundSource.BLOCKS, 0.6f, problem == null ? 1.3f : 0.8f);
            if (problem != null)
                player.displayClientMessage(Component.translatable("switchgear.elevator." + problem).withStyle(net.minecraft.ChatFormatting.GOLD), true);
        }
        return ItemInteractionResult.SUCCESS;
    }

    /** Client only. @return null if there is nothing to choose */
    public Slider slider(Level level, BlockPos pos) {
        int[] settings = kind.settings();
        if (settings == null || !(level.getBlockEntity(pos) instanceof FieldBlockEntity be))
            return null;
        return new Slider(0, Slider.title(kind.id), Math.min(be.setting(), settings.length - 1), settings.length, choice -> kind.describe(settings[choice]));
    }

    /** @return whether there is such a choice */
    public boolean slide(ServerLevel level, BlockPos pos, BlockState state, Player player, int choice) {
        int[] settings = kind.settings();
        FieldDevice device = DevicesSavedData.load(level).getDevice(pos, FieldDevice.class);
        if (settings == null || device == null || choice < 0 || choice >= settings.length)
            return false;
        if (choice != device.setting)
            AllSoundEvents.SCROLL_VALUE.playOnServer(level, pos, 0.5f, 0.8f + choice * 0.1f);
        device.setting = choice;
        player.displayClientMessage(Component.translatable("switchgear.field.setting." + kind.id, settings[device.setting]), true);
        // Shows how far the beam reaches now.
        if (kind == FieldKind.PHOTO_SENSOR)
            for (int i = 0; i <= 4 * settings[device.setting]; i++) {
                Vec3 at = Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(state.getValue(FACING).getNormal()).scale(0.5 + i / 4d));
                level.sendParticles(net.minecraft.core.particles.DustParticleOptions.REDSTONE, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            }
        return true;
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
    public boolean canSelfConnect(Level level, BlockPos pos, BlockState state, int id1, int id2) {
        return true;
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        return Component.translatable("switchgear.node." + kind.nodeNames[Math.min(id, kind.nodeNames.length - 1)]);
    }

    @Override
    public SimulatedDeviceType<FieldDevice> getDevice() {
        return Switchgear.FIELD_DEVICES.get(kind).get();
    }

    @Override
    public Class<FieldBlockEntity> getBlockEntityClass() {
        return FieldBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends FieldBlockEntity> getBlockEntityType() {
        return Switchgear.FIELD_BLOCK_ENTITY.get();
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