package de.dorfwirtschaft.core;

import java.util.List;
import java.util.Map;

public final class Reports {
    private static final String[] GROUPS = {"Farmer", "Schmiede", "Fischer", "Metzger", "Bibliothekare", "Andere"};

    private Reports() {}

    public static Letter daily(EconomyData d, Village v, DayStats s) {
        Letter l = new Letter();
        l.day = s.day;
        l.title = "Tagesbericht - Tag " + s.day;
        List<String> t = l.lines;
        t.add("h|TAGESBERICHT - TAG " + s.day);
        t.add("t|Steuergebiet: " + v.name);
        t.add("h|Eingenommene Steuern");
        for (String g : GROUPS) t.add("kv|" + g + "|" + Money.format(s.taxByGroup.getOrDefault(g, 0L)));
        t.add("kv|Gesamteinnahmen|" + Money.format(s.taxes));
        t.add("kv|Bezahlt / säumig|" + s.paid + " / " + s.unpaid);
        t.add("h|Verteilung");
        for (int i = 0; i < 4; i++) {
            t.add("kv|" + Village.FUND_NAMES[i] + " (" + v.shares[i] + " %)|" + Money.format(s.distributed[i]));
        }
        t.add("h|Ausgaben");
        if (s.spending.isEmpty()) t.add("t|Heute keine öffentlichen Ausgaben.");
        for (Map.Entry<String, Long> e : s.spending.entrySet()) t.add("kv|" + e.getKey() + "|" + Money.format(e.getValue()));
        t.add("kv|Kontostand der Steuertruhe|" + Money.format(s.treasury));
        t.add("h|Markt und Wohlstand");
        t.add("kv|Handel|" + s.trades + " Käufe, " + Money.format(s.tradeVolume));
        t.add("kv|Durchschnittsvermögen|" + Money.format(s.averageWealth));
        t.add("kv|Reichster / Ärmster|" + Money.format(s.richest) + " / " + Money.format(s.poorest));
        t.add("kv|In Schwierigkeiten|" + s.struggling);

        // Vergleich mit dem Stand vor sieben Tagen (in history steht s bereits als letzter Eintrag).
        int old = v.history.size() - 8;
        if (old >= 0) {
            DayStats w = v.history.get(old);
            t.add("h|Veränderung zur Vorwoche");
            t.add("kv|Steuern|" + change(w.taxes, s.taxes));
            t.add("kv|Handelsvolumen|" + change(w.tradeVolume, s.tradeVolume));
            t.add("kv|Durchschnittsvermögen|" + change(w.averageWealth, s.averageWealth));
            t.add("kv|Bewohner|" + change(w.residents, s.residents));
            for (Good g : Good.values()) {
                t.add("kv|Preis " + g.label + "|" + change(w.prices.getOrDefault(g, g.base), s.prices.get(g)));
            }
        } else {
            t.add("t|Der Wochenvergleich beginnt ab Tag 8.");
        }
        return l;
    }

    static String change(long before, long now) {
        if (before == 0) return now == 0 ? "±0 %" : "neu";
        long p = Math.round((now - before) * 100.0 / before);
        return (p > 0 ? "+" : p == 0 ? "±" : "") + p + " %";
    }
}
