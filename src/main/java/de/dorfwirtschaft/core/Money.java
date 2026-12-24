package de.dorfwirtschaft.core;

/** Kontobeträge werden in Hundertstel-Smaragden gespeichert, damit Brot weniger als 1 Smaragd kosten kann. */
public final class Money {
    public static final long EMERALD = 100;
    private Money() {}

    public static String format(long cents) {
        long abs = Math.abs(cents);
        String s = (cents < 0 ? "-" : "") + abs / EMERALD;
        if (abs % EMERALD != 0) s += "," + (abs % EMERALD < 10 ? "0" : "") + abs % EMERALD;
        return s + " Sm.";
    }
}
