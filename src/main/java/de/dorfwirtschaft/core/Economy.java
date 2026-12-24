package de.dorfwirtschaft.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** Die Wirtschaftssimulation. Geld wird nur beim erstmaligen Registrieren erzeugt, danach zirkuliert es. */
public final class Economy {
    private static final int STOCK_LIMIT = 16;

    private Economy() {}

    // ---------------------------------------------------------------- Register

    public static Account register(EconomyData d, Village v, Config c, String id, Random r) {
        Account a = d.accounts.get(id);
        if (a == null) {
            a = new Account();
            a.id = id;
            a.name = "Bewohner " + id.substring(0, Math.min(4, id.length())).toUpperCase();
            int emeralds = c.startMinEmeralds + r.nextInt(c.startMaxEmeralds - c.startMinEmeralds + 1);
            a.balance = emeralds * Money.EMERALD;
            d.issued += a.balance;
            d.accounts.put(id, a);
        }
        if (!v.key.equals(a.village)) v.log(a.name + " wurde ins Steuerregister aufgenommen");
        a.village = v.key;
        a.awaySince = -1;
        return a;
    }

    /** Tod: das Vermögen fällt an die Dorfreserve. */
    public static void death(EconomyData d, String id) {
        Account a = d.accounts.remove(id);
        if (a == null) return;
        Village v = a.village == null ? null : d.villages.get(a.village);
        if (v == null) {
            d.withdrawn += a.balance;
        } else {
            v.funds[Village.RESERVE] += a.balance;
            v.log(a.name + " ist gestorben, " + Money.format(a.balance) + " an die Reserve");
        }
    }

    public static void expireAbsent(EconomyData d, Village v, Config c, long mcDay) {
        for (Account a : d.members(v)) {
            if (!a.present() && mcDay - a.awaySince >= c.departureDays) {
                v.log(a.name + " hat das Steuergebiet verlassen");
                a.village = null;
            }
        }
    }

    public static void dissolve(EconomyData d, Village v) {
        for (Account a : d.members(v)) a.village = null;
        d.withdrawn += v.treasury();
        d.villages.remove(v.key);
    }

    // ---------------------------------------------------------------- Tagesablauf

    /** @param taxKey eindeutig je Minecraft-Tag; verhindert doppelte Besteuerung, auch über mehrere Truhen. */
    public static DayStats runDay(EconomyData d, Village v, Config c, long taxKey, Random r) {
        v.day++;
        List<Account> members = d.members(v);
        members.removeIf(a -> !a.present());
        DayStats s = new DayStats();
        s.day = v.day;
        s.residents = members.size();
        for (Account a : members) a.earnedToday = a.spentToday = 0;
        Collections.shuffle(members, r);

        produce(members);
        trade(v, members, s, r);
        hireServices(v, members, s);
        publicSpending(v, members, s, c, r);
        collectTaxes(v, members, s, c, taxKey);
        statistics(v, members, s);

        v.history.add(s);
        while (v.history.size() > 60) v.history.remove(0);
        v.letters.add(Reports.daily(d, v, s));
        while (v.letters.size() > 30) v.letters.remove(0);
        return s;
    }

    private static void produce(List<Account> members) {
        for (Account a : members) {
            Good g = a.profession.product;
            if (a.child || g == null) continue;
            int amount = a.hunger >= 2 ? (a.profession.output + 1) / 2 : a.profession.output;
            int room = Math.max(0, STOCK_LIMIT - a.stock(g));
            a.addStock(g, Math.min(amount, room));
        }
    }

    private static void trade(Village v, List<Account> members, DayStats s, Random r) {
        int n = Good.values().length;
        int[] supply = new int[n];
        int[] demand = new int[n];
        for (Account a : members) for (Good g : Good.values()) supply[g.ordinal()] += a.stock(g);

        for (Account buyer : members) {
            eat(v, buyer, members, demand, s);
            if (buyer.child) continue;
            for (Good g : Good.values()) {
                // Gebrauchsgüter werden nur gelegentlich benötigt.
                if (g.food() || buyer.profession.product == g || r.nextInt(g == Good.BUILDING ? 10 : 7) != 0) continue;
                if (v.price(g) > willingness(buyer, g)) continue; // zu teuer: Nachfrage sinkt
                demand[g.ordinal()]++;
                buy(v, buyer, g, members, s);
            }
        }

        for (Good g : Good.values()) {
            int i = g.ordinal();
            long price = v.price(g);
            double change = 0.15 * (demand[i] - supply[i] / 2.0) / Math.max(1.0, demand[i] + supply[i] / 2.0);
            if (demand[i] == 0 && supply[i] == 0) change = 0;
            // Ohne Käufer erholt sich ein Preis langsam Richtung Grundwert.
            if (demand[i] == 0 && price < g.base) change = 0.03;
            long next = Math.round(price * (1 + change));
            v.prices.put(g, Math.max(g.base / 2, Math.min(g.base * 3, next)));
        }
    }

    /** Wohlhabende geben einen Teil ihres Vermögens für Dienste ärmerer Nachbarn aus - so bleibt Geld im Umlauf. */
    private static void hireServices(Village v, List<Account> members, DayStats s) {
        List<Account> poor = new ArrayList<>(members);
        poor.removeIf(a -> a.child);
        if (poor.size() < 2) return;
        poor.sort(Comparator.comparingLong(a -> a.balance));
        int next = 0;
        for (Account rich : members) {
            long spend = (rich.balance - 25 * Money.EMERALD) * 15 / 100;
            if (spend <= 0) continue;
            long each = spend / 3;
            for (int i = 0; i < 3 && each > 0; i++) {
                Account worker = poor.get(next++ % ((poor.size() + 1) / 2));
                if (worker == rich) continue;
                rich.balance -= each;
                rich.spentToday += each;
                worker.balance += each;
                worker.earnedToday += each;
                s.tradeVolume += each;
                v.log(worker.name + " arbeitet für " + rich.name + " (" + Money.format(each) + ")");
            }
        }
    }

    /** Zahlungsbereitschaft: Reiche und Hungrige zahlen mehr. */
    static long willingness(Account a, Good g) {
        double wealth = Math.min(2.0, a.balance / (20.0 * Money.EMERALD));
        double factor = 0.9 + 0.6 * wealth + (g.food() ? 0.4 * Math.min(3, a.hunger) : 0);
        return Math.round(g.base * factor);
    }

    private static void eat(Village v, Account a, List<Account> members, int[] demand, DayStats s) {
        for (Good g : new Good[]{Good.BREAD, Good.FISH, Good.MEAT}) {
            if (a.stock(g) > 0) {
                a.addStock(g, -1);
                a.hunger = 0;
                return;
            }
        }
        Good best = null;
        for (Good g : new Good[]{Good.BREAD, Good.FISH, Good.MEAT}) {
            if (v.price(g) <= willingness(a, g) && seller(members, a, g) != null
                    && (best == null || v.price(g) < v.price(best))) best = g;
        }
        if (best == null) {
            demand[Good.BREAD.ordinal()]++; // ungedeckter Bedarf treibt den Brotpreis
            a.hunger++;
            return;
        }
        demand[best.ordinal()]++;
        if (buy(v, a, best, members, s)) {
            a.addStock(best, -1);
            a.hunger = 0;
        } else {
            a.hunger++;
        }
    }

    private static Account seller(List<Account> members, Account buyer, Good g) {
        Account best = null;
        for (Account a : members) {
            if (a != buyer && a.stock(g) > 0 && (best == null || a.stock(g) > best.stock(g))) best = a;
        }
        return best;
    }

    static boolean buy(Village v, Account buyer, Good g, List<Account> members, DayStats s) {
        Account seller = seller(members, buyer, g);
        long price = v.price(g);
        if (seller == null || buyer.balance < price) return false;
        buyer.balance -= price;
        buyer.spentToday += price;
        seller.balance += price;
        seller.earnedToday += price;
        seller.addStock(g, -1);
        buyer.addStock(g, 1);
        s.trades++;
        s.tradeVolume += price;
        v.log(buyer.name + " kauft " + g.label + " von " + seller.name + " für " + Money.format(price));
        return true;
    }

    // ---------------------------------------------------------------- Öffentliche Ausgaben

    private static void pay(Village v, int fund, Account to, long amount) {
        v.funds[fund] -= amount;
        to.balance += amount;
        to.earnedToday += amount;
    }

    private static void publicSpending(Village v, List<Account> members, DayStats s, Config c, Random r) {
        if (members.isEmpty()) return;
        List<Account> poorFirst = new ArrayList<>(members);
        poorFirst.sort(Comparator.comparingLong(a -> a.balance));
        long tax = c.taxEmeralds * Money.EMERALD;

        // Reserve: Nothilfe für alle, die die nächste Steuer nicht zahlen könnten.
        long aid = 0;
        for (Account a : poorFirst) {
            long need = Math.min(tax * 2 - a.balance, v.funds[Village.RESERVE]);
            if (a.balance < tax && need > 0) {
                pay(v, Village.RESERVE, a, need);
                aid += need;
            }
        }
        note(s, "Nothilfe für Bedürftige", aid);

        // Händlerfonds: kauft Überschüsse auf und versorgt Hungrige.
        long food = 0;
        for (Account hungry : poorFirst) {
            if (hungry.hunger == 0) continue;
            for (Good g : new Good[]{Good.BREAD, Good.FISH, Good.MEAT}) {
                Account from = seller(members, hungry, g);
                if (from == null || v.funds[Village.TRADE] < v.price(g)) continue;
                pay(v, Village.TRADE, from, v.price(g));
                food += v.price(g);
                from.addStock(g, -1);
                hungry.hunger = 0;
                break;
            }
        }
        note(s, "Lebensmittelhandel", food);
        long surplus = 0, budget = v.funds[Village.TRADE] / 2;
        for (Account a : members) {
            Good g = a.profession.product;
            while (g != null && a.stock(g) > STOCK_LIMIT / 2 && budget >= v.price(g) / 2) {
                long price = v.price(g) / 2; // Großhandelspreis, Ware geht in den Export-/Vorratsbestand
                pay(v, Village.TRADE, a, price);
                budget -= price;
                surplus += price;
                a.addStock(g, -1);
            }
        }
        note(s, "Ankauf von Überschüssen", surplus);

        // Infrastruktur: Aufträge an Steinmetze und Handwerker, sonst Tagelohn.
        long works = v.funds[Village.INFRA] * 3 / 4, orders = 0;
        for (Account a : members) {
            for (Good g : new Good[]{Good.BUILDING, Good.TOOL}) {
                if (a.stock(g) > 0 && works >= v.price(g)) {
                    pay(v, Village.INFRA, a, v.price(g));
                    works -= v.price(g);
                    orders += v.price(g);
                    a.addStock(g, -1);
                }
            }
        }
        note(s, "Material für Wege und Häuser", orders);
        note(s, "Löhne für öffentliche Arbeiten", wages(v, Village.INFRA, works, poorFirst, r));

        // Verwaltung: Löhne (Wache, Schreiber, Boten) an die ärmere Hälfte.
        note(s, "Öffentliche Versorgung und Ämter", wages(v, Village.ADMIN, v.funds[Village.ADMIN] * 3 / 4, poorFirst, r));

        // Überfüllte Reserve fließt in die Verwaltung zurück, damit kein Geld versickert.
        long cap = members.size() * 5 * Money.EMERALD;
        if (v.funds[Village.RESERVE] > cap) {
            v.funds[Village.ADMIN] += v.funds[Village.RESERVE] - cap;
            v.funds[Village.RESERVE] = cap;
        }
    }

    private static long wages(Village v, int fund, long budget, List<Account> poorFirst, Random r) {
        List<Account> workers = new ArrayList<>();
        for (Account a : poorFirst.subList(0, (poorFirst.size() + 1) / 2)) if (!a.child) workers.add(a);
        if (workers.isEmpty()) workers = poorFirst;
        if (budget <= 0) return 0;
        long each = budget / workers.size(), rest = budget % workers.size();
        for (Account a : workers) pay(v, fund, a, each + (rest-- > 0 ? 1 : 0));
        return budget;
    }

    private static void note(DayStats s, String what, long amount) {
        if (amount > 0) s.spending.merge(what, amount, Long::sum);
    }

    // ---------------------------------------------------------------- Steuern

    private static void collectTaxes(Village v, List<Account> members, DayStats s, Config c, long taxKey) {
        long tax = c.taxEmeralds * Money.EMERALD;
        for (Account a : members) {
            if (a.lastTaxKey == taxKey) continue;
            a.lastTaxKey = taxKey;
            long due = tax;
            // Rückstände: höchstens eine zusätzliche Steuer pro Tag, nur wenn genug Geld da ist.
            long back = a.balance >= tax * 3 ? Math.min(tax, a.arrears) : 0;
            long paid = Math.min(a.balance, due);
            a.balance -= paid + back;
            a.arrears = Math.min(tax * 7, a.arrears - back + (due - paid));
            a.spentToday += paid + back;
            if (paid == due) s.paid++; else s.unpaid++;
            s.taxes += paid + back;
            s.taxByGroup.merge(a.profession.group, paid + back, Long::sum);
        }
        s.distributed = Distribution.split(s.taxes, v.shares);
        for (int i = 0; i < 4; i++) v.funds[i] += s.distributed[i];
        v.totalTaxes += s.taxes;
        if (s.taxes > 0) v.log("Steuern eingezogen: " + Money.format(s.taxes));
    }

    private static void statistics(Village v, List<Account> members, DayStats s) {
        long sum = 0, max = 0, min = members.isEmpty() ? 0 : Long.MAX_VALUE;
        for (Account a : members) {
            sum += a.balance;
            max = Math.max(max, a.balance);
            min = Math.min(min, a.balance);
            if (a.arrears > 0 || a.hunger >= 2) s.struggling++;
        }
        s.averageWealth = members.isEmpty() ? 0 : sum / members.size();
        s.richest = max;
        s.poorest = min;
        s.treasury = v.treasury();
        for (Good g : Good.values()) s.prices.put(g, v.price(g));
    }

    // ---------------------------------------------------------------- Spieleraktionen

    public static boolean withdraw(EconomyData d, Village v, int emeralds) {
        long amount = emeralds * Money.EMERALD;
        if (emeralds <= 0 || v.funds[Village.ADMIN] < amount) return false;
        v.funds[Village.ADMIN] -= amount;
        d.withdrawn += amount;
        v.log("Spieler entnimmt " + Money.format(amount) + " aus der Verwaltung");
        return true;
    }

    public static void donate(EconomyData d, Village v, int emeralds) {
        long amount = emeralds * Money.EMERALD;
        v.funds[Village.TRADE] += amount;
        d.deposited += amount;
        v.log("Spende an den Händlerfonds: " + Money.format(amount));
    }

    /** Verschiebt 5 Prozentpunkte zwischen einem Konto und der Reserve. */
    public static void adjustShare(Village v, int fund, int delta) {
        if (fund < 0 || fund >= Village.RESERVE || Math.abs(delta) != 5) return;
        int[] next = v.shares.clone();
        next[fund] += delta;
        next[Village.RESERVE] -= delta;
        if (Distribution.valid(next)) v.shares = next;
    }

}
