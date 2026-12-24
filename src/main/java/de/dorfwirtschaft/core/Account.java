package de.dorfwirtschaft.core;

import java.util.EnumMap;
import java.util.Map;

/** Wirtschaftliches Konto eines Dorfbewohners. Bleibt erhalten, auch wenn er das Dorf verlässt. */
public class Account {
    public String id = "";
    public String name = "";
    public Profession profession = Profession.NONE;
    public boolean child;
    /** Schlüssel des Steuergebiets, null wenn in keinem. Ein Feld: doppelte Zugehörigkeit ist unmöglich. */
    public String village;
    public long balance;
    public long arrears;
    public int hunger;
    public Map<Good, Integer> stock = new EnumMap<>(Good.class);
    public long lastTaxKey = Long.MIN_VALUE;
    public long lastPos;
    /** Minecraft-Tag, seit dem er außerhalb ist; -1 = anwesend. */
    public long awaySince = -1;
    public long earnedToday;
    public long spentToday;

    public int stock(Good g) { return stock.getOrDefault(g, 0); }
    public void addStock(Good g, int n) { stock.merge(g, n, Integer::sum); }
    public boolean present() { return awaySince < 0; }
}
