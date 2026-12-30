package com.switchgear.slider;

import com.switchgear.Switchgear;
import com.switchgear.ThreePoleAttachment;
import com.switchgear.door.DoorBlock;
import com.switchgear.field.FieldBlock;
import com.switchgear.rail.PanelAim;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec2;

/** @param part slot within a panel, 0 for everything else */
public record SliderTarget(BlockPos pos, int part, Slider slider) {
    /** @return what this player could adjust there, or null */
    public static SliderTarget find(Level level, Player player, ItemStack stack, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock)
            return stack.isEmpty() ? of(pos, 0, DoorBlock.sliderAt(level, pos, state, hit.getLocation())) : null;
        if (state.getBlock() instanceof FieldBlock field)
            return stack.isEmpty() ? of(pos, 0, field.slider(level, pos)) : null;
        if (state.getBlock() instanceof com.switchgear.light.LightSwitchBlock dimmer)
            return stack.isEmpty() ? of(pos, 0, dimmer.slider(state)) : null;
        if (stack.is(Switchgear.COMB_BUSBAR.get()))
            return null;
        ThreePoleAttachment device = PanelAim.aimed(level, player, stack, hit);
        if (!(device instanceof Adjustable adjustable))
            return null;
        Vec2 point = device.clickedPoint(player, hit);
        return of(device.pos, device.slot.ordinal(), adjustable.sliderAt(point.x, point.y));
    }

    private static SliderTarget of(BlockPos pos, int part, Slider slider) {
        return slider == null ? null : new SliderTarget(pos, part, slider);
    }

    public boolean sameButton(SliderTarget other) {
        return other != null && other.pos.equals(pos) && other.part == part && other.slider.id() == slider.id();
    }
}
