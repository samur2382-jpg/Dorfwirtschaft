package de.dorfwirtschaft.core;

public class Config {
    public int radius = 100;
    public int taxEmeralds = 1;
    /** Anteile in Prozent: Verwaltung, Infrastruktur, Händlerfonds, Reserve. */
    public int[] shares = {40, 25, 20, 15};
    public int startMinEmeralds = 10;
    public int startMaxEmeralds = 30;
    public int departureDays = 2;
    /** Spielername, der über neue Post benachrichtigt wird. Leer = wer den Briefkasten aufgestellt hat. */
    public String recipientName = "";

    public void sanitize() {
        radius = Math.max(8, Math.min(radius, 256));
        taxEmeralds = Math.max(0, Math.min(taxEmeralds, 64));
        startMinEmeralds = Math.max(0, startMinEmeralds);
        startMaxEmeralds = Math.max(startMinEmeralds, startMaxEmeralds);
        departureDays = Math.max(0, departureDays);
        if (recipientName == null) recipientName = "";
        if (!Distribution.valid(shares)) shares = new int[]{40, 25, 20, 15};
    }
}
