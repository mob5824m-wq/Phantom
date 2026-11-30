package com.phantom.client.module;

/** Module categories, also used for ClickGUI navigation ordering. */
public enum Category {
    COMBAT("Combat", 0xFFE05252),
    MOVEMENT("Movement", 0xFF52B6E0),
    PLAYER("Player", 0xFF70C97A),
    RENDER("Render", 0xFFB77BE8),
    WORLD("World", 0xFFE0A94F),
    MISC("Misc", 0xFF8A9CB8);

    private final String displayName;
    private final int color;

    Category(String displayName, int color) {
        this.displayName = displayName;
        this.color = color;
    }

    public String displayName() { return displayName; }
    public int color() { return color; }
}
