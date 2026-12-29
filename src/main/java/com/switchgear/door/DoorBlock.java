package com.switchgear.door;

import com.switchgear.slider.Slider;
import com.switchgear.Switchgear;
import com.switchgear.ThreePoleAttachment;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.foundation.block.IBE;
import net.createmod.catnip.math.VecHelper;
import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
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
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Door in the block before a panel. Doors that touch each other open together. A row of them parts in the middle and
 * swings around both ends, a single door around its left side. The terminals of the switch and the LED sit on the sill, where an open door leaves them free.
 */
public class DoorBlock extends SimpleElectricalDeviceBlock<DoorDevice> implements IBE<DoorBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    /** Whether the cabinet lamp shines. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** Whether the frame ends on this side, seen from the front. */
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");
    public static final BooleanProperty TOP = BooleanProperty.create("top");
    public static final BooleanProperty BOTTOM = BooleanProperty.create("bottom");

    /** Centers of the fixtures on the front, in pixels of the model. */
    public static final double FIXTURE_X = 8;
    public static final double LED_Y = 11;
    public static final double SWITCH_Y = 5;
    private static final double FIXTURE_RADIUS = 2.5;
    private static final double FAN_RADIUS = 6;

    private static final int MAX_DOORS = 64;
    /** [ticks] As long as the doors need to swing. */
    private static final int TOGGLE_PAUSE = 9;
    private static final NodeConfigurator NODES = new NodeConfigurator.Builder()
            .add(13, 1.7f, 15.4f).add(10.5f, 1.7f, 15.4f).add(5.5f, 1.7f, 15.4f).add(3, 1.7f, 15.4f)
            .add(10, 1.7f, 15.4f).add(6, 1.7f, 15.4f)
            // Energy meter: L1, L2, L3, N, and the outputs.
            .add(14, 1.7f, 15.4f).add(12, 1.7f, 15.4f).add(10, 1.7f, 15.4f).add(8, 1.7f, 15.4f)
            .add(6, 1.7f, 15.4f).add(4, 1.7f, 15.4f).add(2, 1.7f, 15.4f)
            // Lamp
            .add(13.4f, 14.2f, 15.2f).add(2.6f, 14.2f, 15.2f)
            // Third terminal of what is turned, below and above.
            .add(8, 1.7f, 15.4f).add(1, 1.7f, 15.4f).simple(Direction.NORTH);
    private static final String[] NODE_NAMES = {"switch_1", "switch_2", "led_1", "led_2", "plus", "minus",
            "l1", "l2", "l3", "n", "t1", "t2", "t3", "lamp_1", "lamp_2", "selector_2", "selector_2"};

    private static final VoxelShaper CLOSED = VoxelShaper.forHorizontal(box(0, 0, 13, 16, 16, 16), Direction.NORTH);
    private static final VoxelShaper SILL_AND_RIGHT_DOOR = VoxelShaper.forHorizontal(
            Shapes.or(box(0, 0, 14.6, 16, 1.5, 16), box(0, 0, 0, 2, 16, 13)), Direction.NORTH);
    private static final VoxelShaper SILL = VoxelShaper.forHorizontal(box(0, 0, 14.6, 16, 1.5, 16), Direction.NORTH);
    private static final VoxelShaper SILL_AND_DOOR = VoxelShaper.forHorizontal(
            Shapes.or(box(0, 0, 14.6, 16, 1.5, 16), box(14, 0, 0, 16, 16, 13)), Direction.NORTH);

    private final Map<BlockState, VoxelShape> shapes;

    public DoorBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(OPEN, false).setValue(LIT, false)
                .setValue(LEFT, true).setValue(RIGHT, true).setValue(TOP, true).setValue(BOTTOM, true));
        shapes = getShapeForEachState(DoorBlock::shape);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(FACING, OPEN, LIT, LEFT, RIGHT, TOP, BOTTOM));
    }

    // ---- connected doors

    private static Direction left(BlockState state) {
        return state.getValue(FACING).getClockWise();
    }

    private static boolean joins(BlockGetter level, BlockPos pos, BlockState state) {
        BlockState other = level.getBlockState(pos);
        return other.getBlock() instanceof DoorBlock && other.getValue(FACING) == state.getValue(FACING);
    }

    private static BlockState withFrame(BlockGetter level, BlockPos pos, BlockState state) {
        Direction left = left(state);
        return state.setValue(LEFT, !joins(level, pos.relative(left), state))
                .setValue(RIGHT, !joins(level, pos.relative(left.getOpposite()), state))
                .setValue(TOP, !joins(level, pos.above(), state))
                .setValue(BOTTOM, !joins(level, pos.below(), state));
    }

    /**
     * The part of a row that swings as one piece.
     *
     * @param right    whether the hinges are at the right end, seen from the front
     * @param distance number of doors between this one and the hinges
     * @param inner    whether the leaf ends with this door, on the side away from the hinges
     * @param single   whether there is no other leaf
     */
    public record Leaf(boolean right, int distance, boolean inner, boolean single) {
    }

    private static int neighbours(BlockGetter level, BlockPos pos, BlockState state, Direction direction) {
        int count = 0;
        while (count < MAX_DOORS && joins(level, pos.relative(direction, count + 1), state))
            count++;
        return count;
    }

    /** With an odd number of doors the left leaf gets the one in the middle. */
    public static Leaf leaf(BlockGetter level, BlockPos pos, BlockState state) {
        int before = neighbours(level, pos, state, left(state));
        int after = neighbours(level, pos, state, left(state).getOpposite());
        int width = before + 1 + after;
        int leftWidth = (width + 1) / 2;
        boolean right = before >= leftWidth;
        return new Leaf(right, right ? after : before, before == (right ? leftWidth : leftWidth - 1), width == 1);
    }

    /** The uppermost door at the left end, the same for every door of a cabinet. */
    static BlockPos leader(BlockGetter level, BlockPos pos, BlockState state) {
        BlockPos hinge = pos.relative(left(state), neighbours(level, pos, state, left(state)));
        for (int i = 0; i < 16 && joins(level, hinge.above(), state); i++)
            hinge = hinge.above();
        return hinge;
    }

    private static Set<BlockPos> connected(Level level, BlockPos start, BlockState state) {
        Set<BlockPos> found = new LinkedHashSet<>(List.of(start));
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(found);
        while (!todo.isEmpty() && found.size() < MAX_DOORS) {
            BlockPos pos = todo.poll();
            for (Direction direction : new Direction[]{Direction.UP, Direction.DOWN, left(state), left(state).getOpposite()}) {
                BlockPos next = pos.relative(direction);
                if (joins(level, next, state) && found.add(next))
                    todo.add(next);
            }
        }
        return found;
    }

    /** Opens or closes all connected doors. */
    public static void toggle(Level level, BlockPos pos, BlockState state) {
        boolean open = !state.getValue(OPEN);
        for (BlockPos door : connected(level, pos, state))
        {
            level.setBlock(door, level.getBlockState(door).setValue(OPEN, open), Block.UPDATE_ALL);
            if (level.getBlockEntity(door) instanceof DoorBlockEntity be)
                be.toggledAt = level.getGameTime();
        }
        level.playSound(null, pos, open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6f, 0.9f);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        Direction facing = face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite();
        BlockState state = defaultBlockState().setValue(FACING, facing);
        // A new door joins its neighbours, also when they are open.
        for (Direction direction : new Direction[]{Direction.UP, Direction.DOWN, left(state), left(state).getOpposite()}) {
            BlockPos next = context.getClickedPos().relative(direction);
            if (joins(context.getLevel(), next, state))
                state = state.setValue(OPEN, context.getLevel().getBlockState(next).getValue(OPEN));
        }
        return withFrame(context.getLevel(), context.getClickedPos(), state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return withFrame(level, pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state);
    }

    private static VoxelShape shape(BlockState state) {
        VoxelShaper shape = !state.getValue(OPEN) ? CLOSED : state.getValue(LEFT) ? SILL_AND_DOOR : state.getValue(RIGHT) ? SILL_AND_RIGHT_DOOR : SILL;
        VoxelShape own = shape.get(state.getValue(FACING));
        int sides = state.getValue(OPEN) ? DoorFrame.sides(state) : 0;
        return sides == 0 ? own : Shapes.or(own, VoxelShaper.forHorizontal(DoorFrame.walls(sides, 14.6, 16), Direction.NORTH).get(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    // ---- interaction

    private static Vec3 onFront(BlockState state, BlockPos pos, Vec3 hit) {
        return VecHelper.rotateCentered(hit.subtract(Vec3.atLowerCornerOf(pos)), state.getValue(FACING).toYRot() + 180, Direction.Axis.Y).scale(16);
    }

    private static boolean near(Vec3 point, double y) {
        return Math.hypot(point.x - FIXTURE_X, point.y - y) < FIXTURE_RADIUS;
    }

    private static DoorState stateOf(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            DoorDevice device = DevicesSavedData.load(server).getDevice(pos, DoorDevice.class);
            if (device != null)
                return device.state;
        }
        return level.getBlockEntity(pos) instanceof DoorBlockEntity be ? be.state : new DoorState();
    }

    /** Sends the changes to the players and creates or removes terminals. */
    private void changed(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server))
            return;
        withBlockEntityDo(level, pos, be -> be.follow(stateOf(level, pos), true));
        ensureNodesExist(server, pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (ThreePoleAttachment.isPanelTool(stack))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (stack.getItem() instanceof CabinetKeyItem) {
            if (!level.isClientSide())
                useKey(stack, state, level, pos, player);
            return ItemInteractionResult.SUCCESS;
        }
        if (stack.is(asItem()) && !state.getValue(OPEN) && DoorStyle.of(stack) != stateOf(level, pos).style) {
            // Another door in the hand changes the look of the whole cabinet.
            if (!level.isClientSide()) {
                for (BlockPos door : connected(level, pos, state)) {
                    stateOf(level, door).style = DoorStyle.of(stack);
                    changed(level, door, level.getBlockState(door));
                }
                AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 0.6f, 1.1f);
            }
            return ItemInteractionResult.SUCCESS;
        }
        if (state.getValue(OPEN)) {
            // Whatever is in the hand is probably meant for the panel.
            if (!stack.isEmpty())
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        } else if (useFixture(stack, state, level, pos, player, onFront(state, pos, hit.getLocation()))) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!level.isClientSide() && lockOf(level, pos, state) != 0) {
            level.playSound(null, pos, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 0.7f, 1.2f);
            player.displayClientMessage(Component.translatable("switchgear.door.is_locked").withStyle(ChatFormatting.RED), true);
            return ItemInteractionResult.SUCCESS;
        }
        if (!level.isClientSide() && !(level.getBlockEntity(pos) instanceof DoorBlockEntity be && level.getGameTime() - be.toggledAt < TOGGLE_PAUSE))
            toggle(level, pos, state);
        return ItemInteractionResult.SUCCESS;
    }

    /** Number of the key for this door and the ones that open with it, or 0. */
    private static int lockOf(Level level, BlockPos pos, BlockState state) {
        for (BlockPos door : connected(level, pos, state)) {
            int lock = stateOf(level, door).lock;
            if (lock != 0)
                return lock;
        }
        return 0;
    }

    private void useKey(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player) {
        int lock = lockOf(level, pos, state);
        int key = CabinetKeyItem.number(stack, level);
        String message = state.getValue(OPEN) ? "close_first" : lock == 0 ? "locked" : lock == key ? "unlocked" : "wrong_key";
        boolean done = message.endsWith("locked");
        if (done)
            for (BlockPos door : connected(level, pos, state)) {
                stateOf(level, door).lock = lock == 0 ? key : 0;
                changed(level, door, level.getBlockState(door));
            }
        level.playSound(null, pos, done ? SoundEvents.IRON_TRAPDOOR_CLOSE : SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 0.5f, 1.9f);
        player.displayClientMessage(Component.translatable("switchgear.door." + message).withStyle(done ? ChatFormatting.GREEN : ChatFormatting.RED), true);
    }

    /** Uses up one item, for something that was mounted with it. */
    private void mounted(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player) {
        if (!player.isCreative())
            stack.shrink(1);
        AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 0.6f, 1.4f);
        changed(level, pos, state);
    }

    private static void occupied(Player player) {
        player.displayClientMessage(Component.translatable("switchgear.door.occupied").withStyle(ChatFormatting.RED), true);
    }

    /** Buttons, the energy meter, the lamp and the label. */
    private boolean mountOther(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, DoorState door, Vec3 point) {
        boolean server = !level.isClientSide();
        for (DoorButton button : DoorButton.values()) {
            if (!stack.is(Switchgear.DOOR_BUTTONS.get(button).get()))
                continue;
            if (!server)
                return true;
            boolean free = !door.covered();
            boolean upper = door.upperFree() && (point.y > 8 || !door.lowerFree());
            if (!free || !upper && !door.lowerFree()) {
                occupied(player);
                return true;
            }
            if (upper) {
                door.upper = button;
                door.upperPressed = false;
                door.upperPosition = button.firstPosition;
            } else {
                door.lower = button;
                door.lowerPressed = false;
                door.lowerPosition = button.firstPosition;
            }
            mounted(stack, state, level, pos, player);
            return true;
        }
        if (stack.is(Switchgear.DOOR_METER.get())) {
            if (server && !door.empty()) {
                occupied(player);
            } else if (server) {
                door.hasMeter = true;
                java.util.Arrays.fill(door.meter, 0);
                mounted(stack, state, level, pos, player);
            }
            return true;
        }
        if (stack.is(Switchgear.DOOR_HMI.get())) {
            if (server && !door.empty()) {
                occupied(player);
            } else if (server) {
                door.hasHmi = true;
                door.hmi = new CompoundTag();
                door.hmiPage = door.hmiChoice = 0;
                mounted(stack, state, level, pos, player);
            }
            return true;
        }
        if (stack.is(Switchgear.CABINET_LAMP.get())) {
            if (server && door.hasLamp) {
                occupied(player);
            } else if (server) {
                door.hasLamp = true;
                mounted(stack, state, level, pos, player);
            }
            return true;
        }
        if (stack.is(Items.NAME_TAG)) {
            if (server) {
                Component name = stack.get(DataComponents.CUSTOM_NAME);
                door.label = name == null || name.getString().isBlank() ? null : name.getString();
                if (door.label == null) {
                    changed(level, pos, state);
                    player.displayClientMessage(Component.translatable("switchgear.door.label_hint"), true);
                } else {
                    mounted(stack, state, level, pos, player);
                }
            }
            return true;
        }
        return false;
    }

    private boolean useFixture(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, Vec3 point) {
        DoorState door = stateOf(level, pos);
        boolean server = !level.isClientSide();
        if (stack.getItem() instanceof FanItem fan) {
            if (server)
                mountFan(stack, state, level, pos, player, door, fan.kind);
            return true;
        }
        if (mountOther(stack, state, level, pos, player, door, point))
            return true;
        if (stack.is(Switchgear.DOOR_SWITCH.get()) || stack.is(Switchgear.DOOR_LED.get())) {
            boolean led = stack.is(Switchgear.DOOR_LED.get());
            if (door.covered() || (led ? door.upper : door.lower) != null) {
                if (server)
                    occupied(player);
                return true;
            }
            // A burnt LED may be replaced directly.
            if (led ? door.hasLed && !door.ledBurnt : door.hasSwitch)
                return true;
            if (server) {
                if (led) {
                    door.hasLed = true;
                    door.ledBurnt = false;
                } else {
                    door.hasSwitch = true;
                }
                if (!player.isCreative())
                    stack.shrink(1);
                AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 0.6f, 1.4f);
                changed(level, pos, state);
            }
            return true;
        }
        if (stack.getItem() instanceof DyeItem dye) {
            if (server) {
                if (door.hasLed && near(point, LED_Y)) {
                    door.ledColor = dye.getDyeColor();
                    changed(level, pos, state);
                } else if (!door.style.paintable) {
                    player.displayClientMessage(Component.translatable("switchgear.door_style.no_paint").withStyle(ChatFormatting.RED), true);
                    return true;
                } else {
                    paint(level, pos, state, dye.getDyeColor());
                }
                level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
            }
            return true;
        }
        if (door.hasMeter && Math.abs(point.x - 8) < 5 && Math.abs(point.y - 8.5) < 4.5) {
            if (server) {
                if (player.isShiftKeyDown()) {
                    door.meter[9] = 0;
                    player.displayClientMessage(Component.translatable("switchgear.door.meter_reset"), true);
                } else {
                    door.meterPage = (door.meterPage + 1) % 5;
                }
                AllSoundEvents.SCROLL_VALUE.playOnServer(level, pos, 0.5f, 0.8f + door.meterPage * 0.1f);
                changed(level, pos, state);
            }
            return true;
        }
        if (door.hasHmi && OperatorPanel.hits(point.x, point.y)) {
            DoorDevice device = server ? DevicesSavedData.load((ServerLevel) level).getDevice(pos, DoorDevice.class) : null;
            if (device != null) {
                String message = device.touch(point.x, point.y, player.isShiftKeyDown());
                boolean done = message == null || message.equals("changed");
                if (message != null)
                    player.displayClientMessage(Component.translatable("switchgear.hmi." + message).withStyle(done ? ChatFormatting.GREEN : ChatFormatting.GOLD), true);
                level.playSound(null, pos, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.BLOCKS, 0.4f, done ? 1.9f : 0.9f);
                changed(level, pos, state);
            }
            return true;
        }
        boolean upperButton = door.upper != null && near(point, LED_Y);
        if (upperButton || door.lower != null && near(point, SWITCH_Y)) {
            if (server) {
                DoorDevice device = DevicesSavedData.load((ServerLevel) level).getDevice(pos, DoorDevice.class);
                DoorButton button = upperButton ? door.upper : door.lower;
                if (button.turns()) {
                    int before = upperButton ? door.upperPosition : door.lowerPosition;
                    turn(level, pos, state, player, door, upperButton, button == DoorButton.SELECTOR ? button.turned(before, point.x < FIXTURE_X, player.isShiftKeyDown()) : before);
                } else if (device != null) {
                    device.press(upperButton);
                    CEESoundEvents.playOnServer(level, pos, CEESoundEvents.CONTACT_CLOSE.get(), 0.5f, 1.5f);
                    changed(level, pos, state);
                }
            }
            return true;
        }
        if (door.hasLed && near(point, LED_Y)) {
            if (server)
                chooseLed(level, pos, state, player, door, door.ledVoltage);
            return true;
        }
        if (door.hasSwitch && near(point, SWITCH_Y)) {
            if (server) {
                door.switchOn = !door.switchOn;
                CEESoundEvents.playOnServer(level, pos, (door.switchOn ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.6f, 1.3f);
                changed(level, pos, state);
            }
            return true;
        }
        return false;
    }

    private void turn(Level level, BlockPos pos, BlockState state, Player player, DoorState door, boolean upper, int position) {
        DoorButton button = upper ? door.upper : door.lower;
        int before = upper ? door.upperPosition : door.lowerPosition;
        if (upper)
            door.upperPosition = position;
        else
            door.lowerPosition = position;
        if (button == DoorButton.SELECTOR && position != before)
            CEESoundEvents.playOnServer(level, pos, (position == 1 ? CEESoundEvents.CONTACT_OPEN : CEESoundEvents.CONTACT_CLOSE).get(), 0.6f, 1.3f);
        else if (position != before)
            AllSoundEvents.SCROLL_VALUE.playOnServer(level, pos, 0.5f, 0.8f + position * 0.005f);
        player.displayClientMessage(Component.translatable("item.switchgear." + button.id).append(": " + button.describe(position)), true);
        changed(level, pos, state);
    }

    private void chooseLed(Level level, BlockPos pos, BlockState state, Player player, DoorState door, int voltage) {
        if (voltage != door.ledVoltage)
            AllSoundEvents.SCROLL_VALUE.playOnServer(level, pos, 0.5f, 0.8f + voltage * 0.08f);
        door.ledVoltage = voltage;
        player.displayClientMessage(Component.translatable("switchgear.door.led_voltage", door.ledVolts()), true);
        changed(level, pos, state);
    }

    // The settings for the sliders.
    private static final int UPPER = 0, LOWER = 1, LED = 2;

    private static Slider slider(DoorState door, int id) {
        if (door.covered())
            return null;
        if (id == LED)
            return !door.hasLed ? null : new Slider(LED, Slider.title("led_voltage"), door.ledVoltage, DoorState.LED_VOLTAGES.length,
                    choice -> Component.literal(DoorState.LED_VOLTAGES[choice] + " V"));
        DoorButton button = id == UPPER ? door.upper : id == LOWER ? door.lower : null;
        return button == null || !button.turns() ? null : new Slider(id, Component.translatable("item.switchgear." + button.id),
                id == UPPER ? door.upperPosition : door.lowerPosition, button.positions, choice -> Component.literal(button.describe(choice)));
    }

    /** @return what can be adjusted at this place of a closed door, or null */
    public static Slider sliderAt(Level level, BlockPos pos, BlockState state, Vec3 hit) {
        if (state.getValue(OPEN))
            return null;
        Vec3 point = onFront(state, pos, hit);
        DoorState door = stateOf(level, pos);
        return near(point, LED_Y) ? slider(door, door.upper != null ? UPPER : LED) : near(point, SWITCH_Y) ? slider(door, LOWER) : null;
    }

    /** Server only. @return whether there is such a setting and such a choice */
    public boolean slide(Level level, BlockPos pos, BlockState state, Player player, int id, int value) {
        DoorState door = stateOf(level, pos);
        Slider slider = state.getValue(OPEN) ? null : slider(door, id);
        if (slider == null || value < 0 || value >= slider.count())
            return false;
        if (id == LED)
            chooseLed(level, pos, state, player, door, value);
        else
            turn(level, pos, state, player, door, id == UPPER, value);
        return true;
    }

    private void mountFan(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, DoorState door, FanKind kind) {
        if (!door.empty() && !(door.fan != null && door.fanBurnt)) {
            occupied(player);
            return;
        }
        door.fan = kind;
        door.fanBurnt = false;
        door.fanSpeed = 0;
        DoorDevice device = DevicesSavedData.load((ServerLevel) level).getDevice(pos, DoorDevice.class);
        if (device != null)
            device.renewFan();
        if (!player.isCreative())
            stack.shrink(1);
        AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 0.6f, 1.2f);
        changed(level, pos, state);
    }

    private void paint(Level level, BlockPos pos, BlockState state, DyeColor color) {
        for (BlockPos door : connected(level, pos, state)) {
            stateOf(level, door).color = color;
            changed(level, door, level.getBlockState(door));
        }
    }

    /** Takes off the fixture that was hit. */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (state.getValue(OPEN))
            return InteractionResult.PASS;
        DoorState door = stateOf(level, pos);
        Vec3 point = onFront(state, pos, context.getClickLocation());
        boolean fan = door.fan != null && Math.hypot(point.x - 8, point.y - 8) < FAN_RADIUS;
        boolean led = door.hasLed && near(point, LED_Y);
        boolean upper = door.upper != null && near(point, LED_Y);
        boolean lower = door.lower != null && near(point, SWITCH_Y);
        boolean meter = door.hasMeter && Math.abs(point.x - 8) < 5 && Math.abs(point.y - 8.5) < 4.5;
        boolean sw = door.hasSwitch && near(point, SWITCH_Y);
        boolean hmi = door.hasHmi && OperatorPanel.hits(point.x, point.y);
        // The lamp is behind the door, so any other place will do.
        boolean lamp = door.hasLamp && !hmi && !fan && !led && !upper && !lower && !meter && !sw;
        if (!fan && !led && !upper && !lower && !meter && !sw && !lamp && !hmi)
            return InteractionResult.PASS;
        if (level.isClientSide())
            return InteractionResult.SUCCESS;
        if (lockOf(level, pos, state) != 0) {
            if (context.getPlayer() != null)
                context.getPlayer().displayClientMessage(Component.translatable("switchgear.door.is_locked").withStyle(ChatFormatting.RED), true);
            return InteractionResult.SUCCESS;
        }
        ItemStack drop = hmi ? Switchgear.DOOR_HMI.toStack() : upper ? Switchgear.DOOR_BUTTONS.get(door.upper).toStack() : lower ? Switchgear.DOOR_BUTTONS.get(door.lower).toStack()
                : meter ? Switchgear.DOOR_METER.toStack() : lamp ? Switchgear.CABINET_LAMP.toStack() : fan ? door.fanBurnt ? ItemStack.EMPTY : Switchgear.FANS.get(door.fan).toStack()
                : led ? door.ledBurnt ? ItemStack.EMPTY : Switchgear.DOOR_LED.toStack() : Switchgear.DOOR_SWITCH.toStack();
        if (hmi)
            door.hasHmi = false;
        else if (upper)
            door.upper = null;
        else if (lower)
            door.lower = null;
        else if (meter)
            door.hasMeter = false;
        else if (lamp)
            door.hasLamp = door.lampOn = false;
        else if (fan)
            door.fan = null;
        else if (led)
            door.hasLed = door.ledBurnt = false;
        else
            door.hasSwitch = door.switchOn = false;
        if (context.getPlayer() != null && !context.getPlayer().isCreative() && !drop.isEmpty())
            context.getPlayer().getInventory().placeItemBackInInventory(drop);
        AllSoundEvents.WRENCH_REMOVE.playOnServer(level, pos, 1, 1);
        changed(level, pos, state);
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        if (lockOf(context.getLevel(), context.getClickedPos(), state) == 0)
            return super.onSneakWrenched(state, context);
        if (!context.getLevel().isClientSide() && context.getPlayer() != null)
            context.getPlayer().displayClientMessage(Component.translatable("switchgear.door.is_locked").withStyle(ChatFormatting.RED), true);
        return InteractionResult.SUCCESS;
    }

    // ---- the color stays on the item

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide())
            return;
        List<Integer> color = stack.get(Switchgear.SETTINGS.get());
        if (color != null && !color.isEmpty())
            stateOf(level, pos).color = DyeColor.byId(color.getFirst());
        dress(level, pos, stack);
    }

    /** Gives a new door the look of its item. A plain one looks like the doors next to it. */
    public void dress(Level level, BlockPos pos, ItemStack stack) {
        BlockState state = level.getBlockState(pos);
        DoorStyle style = DoorStyle.of(stack);
        for (Direction direction : new Direction[]{Direction.UP, Direction.DOWN, left(state), left(state).getOpposite()})
            if (style == DoorStyle.ORIGINAL && joins(level, pos.relative(direction), state))
                style = stateOf(level, pos.relative(direction)).style;
        stateOf(level, pos).style = style;
        changed(level, pos, state);
    }

    /** The middle mouse button takes the look, too. */
    @Override
    public ItemStack getCloneItemStack(BlockState state, net.minecraft.world.phys.HitResult target, net.minecraft.world.level.LevelReader level, BlockPos pos, Player player) {
        ItemStack stack = super.getCloneItemStack(state, target, level, pos, player);
        return stack.is(asItem()) && level.getBlockEntity(pos) instanceof DoorBlockEntity be ? be.state.style.set(stack) : stack;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = new ArrayList<>(super.getDrops(state, params));
        if (!(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof DoorBlockEntity be))
            return drops;
        for (ItemStack drop : drops)
            if (drop.is(asItem())) {
                be.state.style.set(drop);
                if (be.state.color != null)
                    drop.set(Switchgear.SETTINGS.get(), List.of(be.state.color.getId()));
            }
        for (DoorButton button : new DoorButton[]{be.state.lower, be.state.upper})
            if (button != null)
                drops.add(Switchgear.DOOR_BUTTONS.get(button).toStack());
        if (be.state.hasMeter)
            drops.add(Switchgear.DOOR_METER.toStack());
        if (be.state.hasHmi)
            drops.add(Switchgear.DOOR_HMI.toStack());
        if (be.state.hasLamp)
            drops.add(Switchgear.CABINET_LAMP.toStack());
        if (be.state.hasSwitch)
            drops.add(Switchgear.DOOR_SWITCH.toStack());
        if (be.state.hasLed && !be.state.ledBurnt)
            drops.add(Switchgear.DOOR_LED.toStack());
        if (be.state.fan != null && !be.state.fanBurnt)
            drops.add(Switchgear.FANS.get(be.state.fan).toStack());
        return drops;
    }

    // ---- terminals

    @Override
    public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) {
        DoorState door = stateOf(level, pos);
        Map<Integer, Vec3> nodes = new HashMap<>();
        for (int id = 0; id < NODE_NAMES.length; id++)
            if (id < 2 ? !door.lowerFree() : id < 4 ? !door.upperFree() : id < 6 ? door.fan != null || door.hasHmi : id < 13 ? door.hasMeter : id < 15 ? door.hasLamp
                    : (id == 15 ? door.lower : door.upper) != null && (id == 15 ? door.lower : door.upper).turns())
                nodes.put(id, getNodePosition(level, pos, state, id));
        return nodes;
    }

    @Override
    public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int id) {
        return NODES.getNodePos(state.getValue(FACING), id);
    }

    @Override
    public boolean isNodeAccessible(Level level, BlockPos pos, BlockState state, int id) {
        return state.getValue(OPEN);
    }

    @Override
    public boolean canSelfConnect(Level level, BlockPos pos, BlockState state, int id1, int id2) {
        return true;
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return 2 / 16f;
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        DoorState door = stateOf(level, pos);
        DoorButton turned = id < 2 || id == 15 ? door.lower : id < 4 || id == 16 ? door.upper : null;
        if (turned != null && turned.turns()) {
            int terminal = id >= 15 ? 2 : id % 2;
            return Component.translatable("switchgear.node." + (turned == DoorButton.SELECTOR ? new String[]{"selector_common", "selector_1", "selector_2"}
                    : new String[]{"pot_high", "pot_slider", "pot_low"})[terminal]);
        }
        if (id < 2 && door.lower != null || id >= 2 && id < 4 && door.upper != null)
            return Component.translatable("switchgear.node.button_" + (id % 2 + 1));
        return Component.translatable("switchgear.node." + NODE_NAMES[Math.min(id, NODE_NAMES.length - 1)]);
    }

    @Override
    public CompoundTag getDefaultDeviceData(Level level, BlockPos pos, BlockState state) {
        CompoundTag tag = new CompoundTag();
        if (level.getBlockEntity(pos) instanceof DoorBlockEntity be)
            tag.put("Door", be.state.write());
        return tag;
    }

    @Override
    public SimulatedDeviceType<DoorDevice> getDevice() {
        return Switchgear.DOOR_DEVICE.get();
    }

    @Override
    public Class<DoorBlockEntity> getBlockEntityClass() {
        return DoorBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends DoorBlockEntity> getBlockEntityType() {
        return Switchgear.DOOR_BLOCK_ENTITY.get();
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