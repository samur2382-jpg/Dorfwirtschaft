package de.dorfwirtschaft.core;

public enum Good {
    BREAD("Brot", 40, "minecraft:bread"),
    FISH("Fisch", 50, "minecraft:cod"),
    MEAT("Fleisch", 65, "minecraft:cooked_beef"),
    TOOL("Werkzeug", 220, "minecraft:iron_pickaxe"),
    GEAR("Ausrüstung", 320, "minecraft:iron_chestplate"),
    BOOK("Bücher & Wissen", 180, "minecraft:book"),
    CLOTH("Kleidung", 130, "minecraft:leather_tunic"),
    BUILDING("Baumaterial", 50, "minecraft:bricks");

    public final String label;
    public final long base;
    public final String icon;

    Good(String label, long base, String icon) {
        this.label = label;
        this.base = base;
        this.icon = icon;
    }

    public boolean food() { return this == BREAD || this == FISH || this == MEAT; }
}
