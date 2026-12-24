package de.dorfwirtschaft.core;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Ein Steuergebiet (eine Steuertruhe) mit vier virtuellen Konten und eigenem Markt. */
public class Village {
    public static final String[] FUND_NAMES = {"Dorfverwaltung", "Öffentliche Infrastruktur", "Händlerfonds", "Dorfreserve"};
    public static final int ADMIN = 0, INFRA = 1, TRADE = 2, RESERVE = 3;

    public String key = "";
    public String dimension = "minecraft:overworld";
    public long pos;
    public String name = "Dorf";
    public String owner = "";
    public int[] shares = {40, 25, 20, 15};
    public long[] funds = new long[4];
    public int day;
    public long lastMcDay = Long.MIN_VALUE;
    public long totalTaxes;
    public Map<Good, Long> prices = new EnumMap<>(Good.class);
    public List<DayStats> history = new ArrayList<>();
    public List<String> transactions = new ArrayList<>();
    public List<Letter> letters = new ArrayList<>();

    public long price(Good g) { return prices.getOrDefault(g, g.base); }
    public long treasury() { return funds[0] + funds[1] + funds[2] + funds[3]; }

    public void log(String entry) {
        transactions.add("Tag " + day + ": " + entry);
        while (transactions.size() > 150) transactions.remove(0);
    }

    public DayStats today() { return history.isEmpty() ? null : history.get(history.size() - 1); }
}
