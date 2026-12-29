package com.switchgear.socket;

import com.switchgear.Switchgear;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import java.util.Locale;

/** What sockets and plugs look like. Nothing else depends on it, and every plug fits both. */
public enum SocketStyle implements StringRepresentable {
    ZINC, COLORED;

    public static final EnumProperty<SocketStyle> PROPERTY = EnumProperty.create("style", SocketStyle.class);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable("switchgear.socket_style." + getSerializedName());
    }

    public static boolean fits(ItemStack stack) {
        return stack.getItem() instanceof PlugItem || stack.getItem() instanceof BlockItem item && item.getBlock() instanceof SocketBlock;
    }

    public static SocketStyle of(ItemStack stack) {
        int style = stack.getOrDefault(Switchgear.SOCKET_STYLE.get(), 0);
        return style < 0 || style >= values().length ? ZINC : values()[style];
    }

    /** Zinc has no component, so that it stacks with the ones that are crafted. */
    public ItemStack set(ItemStack stack) {
        if (this == ZINC)
            stack.remove(Switchgear.SOCKET_STYLE.get());
        else
            stack.set(Switchgear.SOCKET_STYLE.get(), ordinal());
        return stack;
    }
}