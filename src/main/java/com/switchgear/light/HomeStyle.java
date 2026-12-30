package com.switchgear.light;

import com.switchgear.Switchgear;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import java.util.Locale;

/** What lamps and light switches look like. Nothing else depends on it. */
public enum HomeStyle implements StringRepresentable {
    MODERN, BRASS, WOOD;

    public static final EnumProperty<HomeStyle> PROPERTY = EnumProperty.create("style", HomeStyle.class);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable("switchgear.home_style." + getSerializedName());
    }

    public static boolean fits(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && (item.getBlock() instanceof LampBlock || item.getBlock() instanceof LightSwitchBlock);
    }

    public static HomeStyle of(ItemStack stack) {
        int style = stack.getOrDefault(Switchgear.HOME_STYLE.get(), 0);
        return style < 0 || style >= values().length ? MODERN : values()[style];
    }

    /** The first one has no component, so that it stacks with the ones that are crafted. */
    public ItemStack set(ItemStack stack) {
        if (this == MODERN)
            stack.remove(Switchgear.HOME_STYLE.get());
        else
            stack.set(Switchgear.HOME_STYLE.get(), ordinal());
        return stack;
    }

    static ItemStack item(Block block, BlockState state) {
        return state.getValue(PROPERTY).set(new ItemStack(block));
    }
}
