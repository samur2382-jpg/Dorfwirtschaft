package de.dorfwirtschaft.core;

public final class Distribution {
    private Distribution() {}

    public static boolean valid(int[] shares) {
        if (shares == null || shares.length != 4) return false;
        int sum = 0;
        for (int s : shares) {
            if (s < 0) return false;
            sum += s;
        }
        return sum == 100;
    }

    /** Größte-Reste-Verfahren: die Teile ergeben immer exakt den Gesamtbetrag. */
    public static long[] split(long total, int[] shares) {
        long[] out = new long[shares.length];
        long[] rest = new long[shares.length];
        long given = 0;
        for (int i = 0; i < shares.length; i++) {
            out[i] = total * shares[i] / 100;
            rest[i] = total * shares[i] % 100;
            given += out[i];
        }
        for (; given < total; given++) {
            int best = 0;
            for (int i = 1; i < rest.length; i++) if (rest[i] > rest[best]) best = i;
            out[best]++;
            rest[best] = -1;
        }
        return out;
    }
}
