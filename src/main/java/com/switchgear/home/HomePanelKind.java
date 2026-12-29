package com.switchgear.home;

/** Panels for homes. */
public enum HomePanelKind {
    /** White plastic with a white door. */
    CONSUMER_UNIT("consumer_unit", false, true),
    /** White plastic with a smoked door, for the meters and breakers of a whole house. */
    APARTMENT("apartment_panel", true, false),
    /** American: gray steel. */
    LOAD_CENTER("load_center", false, true);

    public final String id;
    /** Whether one can look through its door. */
    public final boolean clear;
    /** Whether there is a list of the circuits inside the door. */
    public final boolean paper;

    HomePanelKind(String id, boolean clear, boolean paper) {
        this.id = id;
        this.clear = clear;
        this.paper = paper;
    }
}
