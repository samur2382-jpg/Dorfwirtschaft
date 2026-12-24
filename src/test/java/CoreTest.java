import de.dorfwirtschaft.core.*;
import java.util.Random;

/** Eigenständiger Test des Wirtschaftskerns (ohne Minecraft). */
public class CoreTest {
    static int checks;
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
        checks++;
    }

    static Village village(EconomyData d, String key) {
        Village v = new Village();
        v.key = v.name = key;
        d.villages.put(key, v);
        return v;
    }

    static void fill(EconomyData d, Village v, Config c, int n, Random r) {
        Profession[] p = Profession.values();
        for (int i = 0; i < n; i++) Economy.register(d, v, c, v.key + "-" + i, r).profession = p[i % p.length];
    }

    public static void main(String[] args) {
        Config c = new Config();
        Random r = new Random(7);

        EconomyData d = new EconomyData();
        Village a = village(d, "a"), b = village(d, "b");
        fill(d, a, c, 1, r);
        Account x = d.accounts.get("a-0");
        DayStats s = Economy.runDay(d, a, c, 1, r);
        check(s.paid == 1 && s.taxes == 100, "1: Bewohner zahlt 1 Smaragd");
        x.awaySince = 1;
        check(Economy.runDay(d, a, c, 2, r).taxes == 0, "2: außerhalb wird nicht besteuert");
        Economy.expireAbsent(d, a, c, 3);
        check(x.village == null, "2: nach Frist aus dem Register entfernt");
        Economy.register(d, a, c, x.id, r);
        long issued = d.issued;
        Economy.runDay(d, a, c, 3, r);
        check(Economy.runDay(d, a, c, 3, r).taxes == 0, "3: nicht zweimal am Tag");
        Economy.register(d, b, c, x.id, r);
        check(d.members(a).isEmpty() && d.members(b).size() == 1, "4: nur ein Steuergebiet");
        check(Economy.runDay(d, b, c, 3, r).taxes == 0, "4: zweite Truhe besteuert nicht erneut");
        check(d.issued == issued, "Rückkehr erzeugt kein neues Geld");

        for (long total = 0; total < 3000; total++) {
            long[] p = Distribution.split(total, c.shares);
            check(p[0] + p[1] + p[2] + p[3] == total, "5: Summe");
        }
        long[] p = Distribution.split(2600, c.shares);
        check(p[0] == 1040 && p[1] == 650 && p[2] == 520 && p[3] == 390, "5: Anteile");

        EconomyData big = new EconomyData();
        Village v = village(big, "gross");
        fill(big, v, c, 60, r);
        int trades = 0, changed = 0;
        for (int day = 1; day <= 200; day++) {
            DayStats st = Economy.runDay(big, v, c, day, r);
            trades += st.trades;
            check(big.moneyHeld() == big.moneyExpected(), "Geldmenge erhalten, Tag " + day);
            for (Account acc : big.accounts.values()) {
                check(acc.balance >= 0, "kein negatives Konto");
                for (int n : acc.stock.values()) check(n >= 0 && n <= 40, "Warenbestand begrenzt");
            }
            for (long f : v.funds) check(f >= 0, "kein negativer Fonds");
            if (day % 40 == 0) System.out.println("Tag " + day + " Steuer=" + Money.format(st.taxes) + " säumig=" + st.unpaid
                    + " Käufe=" + st.trades + " Schnitt=" + Money.format(st.averageWealth) + " arm=" + Money.format(st.poorest)
                    + " reich=" + Money.format(st.richest) + " Not=" + st.struggling + " Truhe=" + Money.format(st.treasury));
        }
        check(v.today().struggling <= 9, "Balance: höchstens 15 % in Not, sind " + v.today().struggling);
        check(v.today().taxes >= 5000, "Balance: Steueraufkommen bleibt stabil");
        check(v.today().richest > v.today().poorest * 3, "Reich und Arm unterscheiden sich");
        check(trades > 1000, "6: Handel findet statt");
        for (Good g : Good.values()) if (v.price(g) != g.base) changed++;
        check(changed >= 4, "7: Preise bewegen sich");

        // 7 gezielt: Knappheit verteuert, Überangebot verbilligt.
        EconomyData e = new EconomyData();
        Village w = village(e, "w");
        fill(e, w, c, 1, r);
        Account only = e.accounts.get("w-0");
        only.profession = Profession.NONE;
        Economy.runDay(e, w, c, 1, r);
        check(w.price(Good.BREAD) > Good.BREAD.base, "7: Knappheit erhöht den Preis");
        only.profession = Profession.FARMER;
        long before = w.price(Good.BREAD);
        Economy.runDay(e, w, c, 2, r);
        check(w.price(Good.BREAD) < before, "7: Überangebot senkt den Preis");

        check(v.letters.size() == 30 && v.letters.get(29).title.endsWith("Tag 200"), "8: tägliche Post");
        check(v.letters.get(29).lines.contains("h|Veränderung zur Vorwoche"), "8: Wochenvergleich");

        EconomyData loaded = EconomyData.fromBytes(big.toBytes());
        check(loaded.accounts.size() == 60 && loaded.moneyHeld() == big.moneyHeld(), "9: Konten");
        check(loaded.villages.get("gross").day == 200 && loaded.villages.get("gross").price(Good.TOOL) == v.price(Good.TOOL), "9: Dorf");
        check(Economy.runDay(loaded, loaded.villages.get("gross"), c, 200, r).taxes == 0, "9: kein Doppeleinzug nach Neustart");

        long held = big.moneyHeld();
        Economy.death(big, "gross-3");
        check(big.moneyHeld() == held && big.moneyHeld() == big.moneyExpected(), "Erbe geht an die Reserve");
        Economy.donate(big, v, 5);
        Economy.withdraw(big, v, (int) (v.funds[Village.ADMIN] / 100));
        check(big.moneyHeld() == big.moneyExpected(), "Spende und Entnahme");
        Economy.dissolve(big, v);
        check(big.moneyHeld() == big.moneyExpected() && big.villages.isEmpty(), "Auflösen");

        long t0;
        EconomyData perf = new EconomyData();
        Village pv = village(perf, "p");
        fill(perf, pv, c, 500, r);
        t0 = System.nanoTime();
        Economy.runDay(perf, pv, c, 1, r);
        System.out.println("500 Bewohner, ein Tag: " + (System.nanoTime() - t0) / 1_000_000 + " ms");
        System.out.println("ALLE " + checks + " PRÜFUNGEN BESTANDEN");
    }
}
