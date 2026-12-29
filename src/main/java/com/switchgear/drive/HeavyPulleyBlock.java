package com.switchgear.drive;

import com.simibubi.create.content.contraptions.elevator.ElevatorPulleyBlock;
import com.simibubi.create.content.contraptions.elevator.ElevatorPulleyBlockEntity;
import com.switchgear.PanoConfig;
import com.switchgear.Switchgear;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import java.util.List;

/** An elevator pulley that feels the weight of its car, and only moves for an elevator controller. */
public class HeavyPulleyBlock extends ElevatorPulleyBlock {
    /** Its lamp: a controller drives it. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public HeavyPulleyBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(LIT));
    }

    @Override
    public BlockEntityType<? extends ElevatorPulleyBlockEntity> getBlockEntityType() {
        return Switchgear.PULLEY_BLOCK_ENTITY.get();
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        // Server configs are not there yet in the title screen, where some mods collect the tooltips.
        if (PanoConfig.SPEC.isLoaded())
            tooltip.add(Component.translatable("switchgear.tooltip.pulley.weight", HeavyPulleyBlockEntity.number(PanoConfig.ELEVATOR_STRESS_PER_BLOCK.get())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.pulley.faster").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.pulley.controller").withStyle(ChatFormatting.GRAY));
    }
}