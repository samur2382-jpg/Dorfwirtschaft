package de.dorfwirtschaft.core;

import com.google.gson.Gson;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Der gesamte gespeicherte Zustand. */
public class EconomyData {
    public Map<String, Account> accounts = new LinkedHashMap<>();
    public Map<String, Village> villages = new LinkedHashMap<>();
    public Map<String, Mailbox> mailboxes = new LinkedHashMap<>();
    /** Geldmengenbuchführung: Startkapital + Einzahlungen - Auszahlungen an Spieler. */
    public long issued, deposited, withdrawn;

    public List<Account> members(Village v) {
        List<Account> out = new ArrayList<>();
        for (Account a : accounts.values()) if (v.key.equals(a.village)) out.add(a);
        return out;
    }

    public long moneyHeld() {
        long sum = 0;
        for (Account a : accounts.values()) sum += a.balance;
        for (Village v : villages.values()) sum += v.treasury();
        return sum;
    }

    public long moneyExpected() { return issued + deposited - withdrawn; }

    public byte[] toBytes() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (Writer w = new OutputStreamWriter(new GZIPOutputStream(bytes), StandardCharsets.UTF_8)) {
            new Gson().toJson(this, w);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    public static EconomyData fromBytes(byte[] data) {
        try (Reader r = new InputStreamReader(new GZIPInputStream(new ByteArrayInputStream(data)), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(r, EconomyData.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
