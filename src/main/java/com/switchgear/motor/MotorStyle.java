package com.switchgear.motor;

import com.switchgear.Switchgear;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** What a motor looks like. Nothing else depends on it. The item remembers it, and the block gets it when it is placed. */
public enum MotorStyle implements StringRepresentable {
    ORIGINAL, CAST, OPEN, CLASSIC, HEAVY;

    public static final EnumProperty<MotorStyle> PROPERTY = EnumProperty.create("style", MotorStyle.class);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** End of the names of its models. */
    public String suffix() {
        return this == ORIGINAL ? "" : "_" + getSerializedName();
    }

    public Component title() {
        return Component.translatable("switchgear.motor_style." + getSerializedName());
    }

    public static MotorStyle of(ItemStack stack) {
        int style = stack.getOrDefault(Switchgear.MOTOR_STYLE.get(), 0);
        return style < 0 || style >= values().length ? ORIGINAL : values()[style];
    }

    /** The original has no component, so that it stacks with the motors that are crafted. */
    public ItemStack set(ItemStack stack) {
        if (this == ORIGINAL)
            stack.remove(Switchgear.MOTOR_STYLE.get());
        else
            stack.set(Switchgear.MOTOR_STYLE.get(), ordinal());
        return stack;
    }

    /** The item of a motor that looks like this one. */
    static ItemStack item(BlockState motor) {
        return motor.getValue(PROPERTY).set(new ItemStack(motor.getBlock()));
    }
}
