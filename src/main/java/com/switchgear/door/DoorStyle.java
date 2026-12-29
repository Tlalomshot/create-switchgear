package com.switchgear.door;

import com.switchgear.Switchgear;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/** What a door looks like. Nothing else depends on it. Doors save the number, so new ones belong at the end. */
public enum DoorStyle {
    ORIGINAL(true), GLASS(true), STEEL(true), LOUVRED(true), HAZARD(false), RUSTY(false), BLACK(false), BLUE(false);

    /** Whether a dye tints it. The others have their own paint. */
    public final boolean paintable;

    DoorStyle(boolean paintable) {
        this.paintable = paintable;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable("switchgear.door_style." + id());
    }

    public static DoorStyle byNumber(int number) {
        return number < 0 || number >= values().length ? ORIGINAL : values()[number];
    }

    /** Doors, and the modules of standing cabinets, which bring doors with them. */
    public static boolean fits(ItemStack stack) {
        return stack.is(Switchgear.DOOR.get().asItem()) || stack.is(Switchgear.CABINET_MODULE.get());
    }

    public static DoorStyle of(ItemStack stack) {
        return byNumber(stack.getOrDefault(Switchgear.DOOR_STYLE.get(), 0));
    }

    /** The original has no component, so that it stacks with the doors that are crafted. */
    public ItemStack set(ItemStack stack) {
        if (this == ORIGINAL)
            stack.remove(Switchgear.DOOR_STYLE.get());
        else
            stack.set(Switchgear.DOOR_STYLE.get(), ordinal());
        return stack;
    }
}