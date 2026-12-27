package com.switchgear.device;

/** What a device looks like. Free of client classes, so that devices can describe themselves. */
public interface PanelVisuals {
    /** All coordinates are pixels of the model, seen from the front x grows to the left. */
    default void part(String name, double x, double y) {
        part(name, x, y, 0, 0);
    }

    /**
     * @param push    how far it is pressed into the housing, negative to pull it out
     * @param degrees clockwise
     */
    void part(String name, double x, double y, double push, double degrees);

    /** @param x center, @param top upper edge */
    default void text(String text, double x, double top, double height, int color) {
        text(text, x, top, height, color, 0);
    }

    /** @param raised how far the surface under the text sticks out of the housing */
    void text(String text, double x, double top, double height, int color, double raised);

    /** Follows {@link PanelDevice#animationTarget()} smoothly. */
    double animation();
}