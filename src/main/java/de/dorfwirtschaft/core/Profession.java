package de.dorfwirtschaft.core;

/** Berufe nach Vanilla-ID; bestimmen, was ein Dorfbewohner pro Tag herstellt. */
public enum Profession {
    FARMER("Farmer", "Farmer", Good.BREAD, 7),
    FISHERMAN("Fischer", "Fischer", Good.FISH, 6),
    BUTCHER("Metzger", "Metzger", Good.MEAT, 5),
    TOOLSMITH("Werkzeugschmied", "Schmiede", Good.TOOL, 2),
    WEAPONSMITH("Waffenschmied", "Schmiede", Good.GEAR, 1),
    ARMORER("Rüstungsschmied", "Schmiede", Good.GEAR, 1),
    LIBRARIAN("Bibliothekar", "Bibliothekare", Good.BOOK, 2),
    CARTOGRAPHER("Kartograf", "Andere", Good.BOOK, 1),
    CLERIC("Geistlicher", "Andere", Good.BOOK, 1),
    FLETCHER("Pfeilmacher", "Andere", Good.TOOL, 1),
    LEATHERWORKER("Gerber", "Andere", Good.CLOTH, 2),
    SHEPHERD("Schäfer", "Andere", Good.CLOTH, 2),
    MASON("Steinmetz", "Andere", Good.BUILDING, 5),
    NITWIT("Tagelöhner", "Andere", null, 0),
    NONE("Ohne Beruf", "Andere", null, 0);

    public final String label;
    public final String group;
    public final Good product;
    public final int output;

    Profession(String label, String group, Good product, int output) {
        this.label = label;
        this.group = group;
        this.product = product;
        this.output = output;
    }

    public static Profession byId(String path) {
        for (Profession p : values()) if (p.name().equalsIgnoreCase(path)) return p;
        return NONE;
    }
}
