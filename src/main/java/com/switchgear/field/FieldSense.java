package com.switchgear.field;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.switchgear.Switchgear;
import com.switchgear.device.Cabinets;
import com.switchgear.motor.MotorDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;

import java.util.Set;
import java.util.function.Predicate;

/** What the sensors see. */
class FieldSense {
    /** What the inductive sensor feels besides blocks that sound like metal. */
    private static final TagKey<Item> METAL = TagKey.create(Registries.ITEM, Switchgear.rl("metal"));
    private static final Set<SoundType> METAL_SOUNDS = Set.of(SoundType.METAL, SoundType.COPPER, SoundType.NETHERITE_BLOCK, SoundType.ANVIL, SoundType.CHAIN, SoundType.COPPER_GRATE);
    /** [blocks] from the middle of a belt segment. Items that follow each other have to be told apart. */
    private static final float WINDOW = 0.3f;

    /** @param facing away from the block that the sensor is mounted on, @param setting what a click has chosen */
    static double sense(FieldKind kind, Level level, BlockPos pos, Direction facing, int setting) {
        return switch (kind) {
            case FLOAT_SWITCH -> liquid(level, pos, facing);
            case LIGHT_SENSOR -> Math.max(0, level.getBrightness(LightLayer.SKY, pos) - level.getSkyDarken());
            case TEMPERATURE_SENSOR -> temperature(level, pos, facing);
            case INDUCTIVE_SENSOR -> metal(level, pos, facing) ? 1 : 0;
            case PHOTO_SENSOR -> interrupted(level, pos, facing, kind.settings()[setting]) ? 1 : 0;
            default -> touched(level, pos.relative(facing)) ? 1 : 0;
        };
    }

    /** [%] of the tank behind it. Open water next to it counts as full. */
    private static double liquid(Level level, BlockPos pos, Direction facing) {
        var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, pos.relative(facing.getOpposite()), facing);
        if (tank != null) {
            double amount = 0;
            double capacity = 0;
            for (int i = 0; i < tank.getTanks(); i++) {
                amount += tank.getFluidInTank(i).getAmount();
                capacity += tank.getTankCapacity(i);
            }
            return capacity == 0 ? 0 : 100 * amount / capacity;
        }
        for (Direction direction : Direction.values())
            if (!level.getFluidState(pos.relative(direction)).isEmpty())
                return 100;
        return 0;
    }

    private static boolean touched(Level level, BlockPos pos) {
        if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty())
            return true;
        for (Entity entity : level.getEntities((Entity) null, new AABB(pos), e -> !e.isSpectator()))
            if (!(entity instanceof AbstractContraptionEntity contraption) || !contraptionBlock(contraption, pos).isAir())
                return true;
        return false;
    }

    /** The box of a contraption is much bigger than its blocks. */
    private static BlockState contraptionBlock(AbstractContraptionEntity entity, BlockPos pos) {
        if (entity.getContraption() == null)
            return Blocks.AIR.defaultBlockState();
        var block = entity.getContraption().getBlocks().get(BlockPos.containing(entity.toLocalVector(Vec3.atCenterOf(pos), 1)));
        return block == null ? Blocks.AIR.defaultBlockState() : block.state();
    }

    // ---- items on belts and depots

    private static TransportedItemStackHandlerBehaviour carrier(Level level, BlockPos pos) {
        return BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
    }

    private static boolean carries(TransportedItemStackHandlerBehaviour carrier, Predicate<ItemStack> wanted) {
        boolean[] found = {false};
        if (carrier != null)
            carrier.handleCenteredProcessingOnAllItems(WINDOW, item -> {
                found[0] |= wanted.test(item.stack);
                return TransportedResult.doNothing();
            });
        return found[0];
    }

    /** Items on a belt lie in the block above it, so a sensor next to that one sees them too. */
    private static boolean carriedPast(Level level, BlockPos pos, Direction facing, Predicate<ItemStack> wanted) {
        return facing.getAxis().isHorizontal() && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && carries(carrier(level, pos.below()), wanted);
    }

    // ---- photoelectric

    /** Whatever moves through the beam. Blocks only end it. */
    private static boolean interrupted(Level level, BlockPos pos, Direction facing, int range) {
        int reach = 0;
        for (int i = 1; i <= range; i++) {
            BlockPos cell = pos.relative(facing, i);
            if (!level.isLoaded(cell))
                break;
            TransportedItemStackHandlerBehaviour carrier = carrier(level, cell);
            if (carries(carrier, stack -> true) || carriedPast(level, cell, facing, stack -> true))
                return true;
            if (carrier == null && !level.getBlockState(cell).getCollisionShape(level, cell).isEmpty())
                break;
            reach = i;
        }
        if (reach == 0)
            return false;
        AABB beam = AABB.encapsulatingFullBlocks(pos.relative(facing), pos.relative(facing, reach)).deflate(0.05);
        for (Entity entity : level.getEntities((Entity) null, beam, e -> !e.isSpectator())) {
            if (!(entity instanceof AbstractContraptionEntity contraption))
                return true;
            for (int i = 1; i <= reach; i++)
                if (!contraptionBlock(contraption, pos.relative(facing, i)).isAir())
                    return true;
        }
        return false;
    }

    // ---- inductive

    private static boolean isMetal(ItemStack stack) {
        return stack.is(METAL);
    }

    private static boolean isMetal(Level level, BlockPos pos, BlockState state) {
        return !state.isAir() && (METAL_SOUNDS.contains(state.getSoundType(level, pos, null)) || isMetal(new ItemStack(state.getBlock())));
    }

    private static boolean metal(Level level, BlockPos pos, Direction facing) {
        BlockPos cell = pos.relative(facing);
        TransportedItemStackHandlerBehaviour carrier = carrier(level, cell);
        if (carries(carrier, FieldSense::isMetal) || carriedPast(level, cell, facing, FieldSense::isMetal))
            return true;
        if (carrier == null && isMetal(level, cell, level.getBlockState(cell)))
            return true;
        for (Entity entity : level.getEntities((Entity) null, new AABB(cell), e -> !e.isSpectator())) {
            boolean metal = switch (entity) {
                case ItemEntity item -> isMetal(item.getItem());
                case AbstractContraptionEntity contraption -> isMetal(level, cell, contraptionBlock(contraption, cell));
                case AbstractMinecart cart -> true;
                case IronGolem golem -> true;
                case LivingEntity living -> {
                    for (ItemStack armor : living.getArmorSlots())
                        if (isMetal(armor))
                            yield true;
                    yield false;
                }
                default -> false;
            };
            if (metal)
                return true;
        }
        return false;
    }

    // ---- temperature

    /** [degrees C] of the block behind it. What is beside it counts half, and the climate always. */
    private static double temperature(Level level, BlockPos pos, Direction facing) {
        double ambient = level.getBiome(pos).value().getBaseTemperature() * 25;
        Direction behind = facing.getOpposite();
        double own = source(level, pos.relative(behind), facing);
        double value = Double.isNaN(own) ? ambient : own;
        for (Direction side : Direction.values()) {
            double other = side == behind ? Double.NaN : source(level, pos.relative(side), side.getOpposite());
            if (other > ambient)
                value = Math.max(value, (other + ambient) / 2);
        }
        return value;
    }

    /** @return NaN if it is as warm as the air */
    private static double source(Level level, BlockPos pos, Direction side) {
        if (!level.isLoaded(pos))
            return Double.NaN;
        BlockState state = level.getBlockState(pos);
        if (level.getBlockEntity(pos) instanceof ElectricalPanelBlockEntity)
            return Cabinets.of(level).temperature(pos);
        if (level instanceof ServerLevel server) {
            MotorDevice motor = DevicesSavedData.load(server).getDevice(pos, MotorDevice.class);
            // At 100 % its winding burns.
            if (motor != null)
                return 25 + 130 * motor.heat();
        }
        if (state.hasProperty(BlazeBurnerBlock.HEAT_LEVEL))
            return switch (state.getValue(BlazeBurnerBlock.HEAT_LEVEL)) {
                case NONE -> Double.NaN;
                case SMOULDERING -> 100;
                case FADING -> 400;
                case KINDLED -> 600;
                case SEETHING -> 1200;
            };
        if ((state.getBlock() instanceof AbstractFurnaceBlock || state.getBlock() instanceof CampfireBlock) && state.getValue(BlockStateProperties.LIT))
            return 300;
        if (state.is(BlockTags.FIRE))
            return 600;
        if (state.is(Blocks.MAGMA_BLOCK))
            return 150;
        if (state.is(BlockTags.ICE))
            return -5;
        if (state.is(BlockTags.SNOW))
            return 0;
        var fluid = level.getFluidState(pos);
        if (!fluid.isEmpty())
            return fluid.getFluidType().getTemperature() - 273;
        var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
        if (tank != null && tank.getTanks() > 0 && !tank.getFluidInTank(0).isEmpty())
            return tank.getFluidInTank(0).getFluidType().getTemperature(tank.getFluidInTank(0)) - 273;
        return Double.NaN;
    }
}
