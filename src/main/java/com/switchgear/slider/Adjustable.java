package com.switchgear.slider;

import net.minecraft.world.entity.player.Player;

/** A device in a panel with settings. A short click on a button only shows its setting, a long one opens a slider with all choices. */
public interface Adjustable {
    /** @return the setting whose button is at this place, in pixels of the model, or null */
    Slider sliderAt(double x, double y);

    /** Server only. The values come from outside. @return whether there is such a setting and such a choice */
    boolean slide(Player player, int id, int value);
}
