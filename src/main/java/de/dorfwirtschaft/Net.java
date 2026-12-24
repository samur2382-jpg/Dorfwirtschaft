package de.dorfwirtschaft;

import com.google.gson.Gson;
import de.dorfwirtschaft.core.*;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.List;

public final class Net {
    private Net() {}

    public record Open(String json) implements CustomPayload {
        public static final CustomPayload.Id<Open> ID = new CustomPayload.Id<>(ModContent.id("open"));
        public static final PacketCodec<RegistryByteBuf, Open> CODEC =
                PacketCodecs.string(262144).xmap(Open::new, Open::json).cast();

        @Override
        public CustomPayload.Id<Open> getId() { return ID; }
    }

    /** Format: "position;aktion" */
    public record Press(String data) implements CustomPayload {
        public static final CustomPayload.Id<Press> ID = new CustomPayload.Id<>(ModContent.id("press"));
        public static final PacketCodec<RegistryByteBuf, Press> CODEC =
                PacketCodecs.string(128).xmap(Press::new, Press::data).cast();

        @Override
        public CustomPayload.Id<Press> getId() { return ID; }
    }

    static void register() {
        PayloadTypeRegistry.playS2C().register(Open.ID, Open.CODEC);
        PayloadTypeRegistry.playC2S().register(Press.ID, Press.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Press.ID, (payload, context) ->
                context.server().execute(() -> press(context.player(), payload.data())));
    }

    private static void press(ServerPlayerEntity player, String data) {
        String[] parts = data.split(";", 2);
        if (parts.length != 2) return;
        BlockPos pos;
        try {
            pos = BlockPos.fromLong(Long.parseLong(parts[0]));
        } catch (NumberFormatException e) {
            return;
        }
        ServerWorld world = (ServerWorld) player.getEntityWorld();
        // Dem Client wird nicht vertraut: Abstand und Blocktyp prüfen.
        if (player.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64 || !world.isPosLoaded(pos)) return;
        String[] action = parts[1].split(":");
        WorldData store = WorldData.get(world.getServer());

        if (world.getBlockState(pos).isOf(ModContent.MAILBOX) && action[0].equals("read") && action.length == 2) {
            Mailbox box = Simulation.mailbox(world, pos, player.getName().getString());
            if (mayManage(player, box.owner) || player.getName().getString().equals(Dorfwirtschaft.config.recipientName)) {
                try {
                    box.readUpTo = Math.max(box.readUpTo, Integer.parseInt(action[1]));
                } catch (NumberFormatException e) {
                    return;
                }
                store.markDirty();
                Simulation.syncMailboxes(world.getServer(), store.economy);
            }
            return;
        }
        if (!world.getBlockState(pos).isOf(ModContent.TAX_CHEST)) return;
        Village v = Simulation.village(world, pos, player.getName().getString());
        if (mayManage(player, v.owner)) {
            switch (action[0]) {
                case "withdraw" -> {
                    int n = (int) Math.min(8, v.funds[Village.ADMIN] / Money.EMERALD);
                    if (Economy.withdraw(store.economy, v, n)) {
                        player.getInventory().offerOrDrop(new ItemStack(Items.EMERALD, n));
                    }
                }
                case "share" -> {
                    if (action.length == 3) {
                        try {
                            Economy.adjustShare(v, Integer.parseInt(action[1]), Integer.parseInt(action[2]));
                        } catch (NumberFormatException e) {
                            return;
                        }
                    }
                }
                default -> { }
            }
        }
        if (action[0].equals("donate")) {
            for (int i = 0; i < player.getInventory().size(); i++) {
                ItemStack stack = player.getInventory().getStack(i);
                if (stack.isOf(Items.EMERALD)) {
                    stack.decrement(1);
                    Economy.donate(store.economy, v, 1);
                    break;
                }
            }
        }
        store.markDirty();
        openTaxChest(player, pos);
    }

    private static boolean mayManage(ServerPlayerEntity player, String owner) {
        return owner.isEmpty() || owner.equals(player.getName().getString()) || player.isCreativeLevelTwoOp();
    }

    private static void send(ServerPlayerEntity player, View view) {
        ServerPlayNetworking.send(player, new Open(new Gson().toJson(view)));
    }

    public static void openTaxChest(ServerPlayerEntity player, BlockPos pos) {
        ServerWorld world = (ServerWorld) player.getEntityWorld();
        Village v = Simulation.village(world, pos, player.getName().getString());
        Simulation.census(world);
        EconomyData d = WorldData.get(world.getServer()).economy;
        List<Account> members = d.members(v);
        DayStats today = v.today();
        long tax = Dorfwirtschaft.config.taxEmeralds * Money.EMERALD;
        long arrears = members.stream().mapToLong(a -> a.arrears).sum();
        long present = members.stream().filter(Account::present).count();

        View view = new View();
        view.pos = pos.asLong();
        view.title = "Steuertruhe - " + v.name;

        View.Page overview = new View.Page("Übersicht");
        List<String> l = overview.lines;
        l.add("item|minecraft:emerald|Steuerbestand|" + Money.format(v.treasury()));
        l.add("item|minecraft:villager_spawn_egg|Registrierte Bewohner|" + members.size());
        l.add("kv|Zuletzt bezahlt|" + (today == null ? "-" : today.paid + " Bewohner"));
        l.add("kv|Beim nächsten Einzug fällig|" + Money.format(present * tax));
        l.add("kv|Offene Rückstände|" + Money.format(arrears));
        l.add("kv|Einnahmen am letzten Tag|" + Money.format(today == null ? 0 : today.taxes));
        l.add("kv|Gesamteinnahmen|" + Money.format(v.totalTaxes));
        view.pages.add(overview);

        View.Page funds = new View.Page("Verteilung");
        int[] colors = {0xFF3F76C4, 0xFF8A6A3D, 0xFF2E9E57, 0xFFB8892A};
        for (int i = 0; i < 4; i++) {
            funds.lines.add("bar|" + Village.FUND_NAMES[i] + " (" + v.shares[i] + " %)|" + Money.format(v.funds[i])
                    + "|" + v.shares[i] / 100.0 + "|" + colors[i]);
        }
        if (today != null) {
            funds.lines.add("h|Ausgaben am letzten Tag");
            today.spending.forEach((what, amount) -> funds.lines.add("kv|" + what + "|" + Money.format(amount)));
        }
        funds.lines.add("t|Anteile ändern: unten; der Ausgleich kommt aus der Reserve.");
        view.pages.add(funds);

        View.Page stats = new View.Page("Statistik");
        spark(stats.lines, "Steuern", v, s -> s.taxes);
        spark(stats.lines, "Handelsvolumen", v, s -> s.tradeVolume);
        spark(stats.lines, "Durchschnittsvermögen", v, s -> s.averageWealth);
        stats.lines.add("h|Marktpreise");
        for (Good g : Good.values()) {
            stats.lines.add("item|" + g.icon + "|" + g.label + "|" + Money.format(v.price(g))
                    + " (" + Math.round(v.price(g) * 100.0 / g.base) + " %)");
        }
        view.pages.add(stats);

        View.Page people = new View.Page("Bewohner");
        members.stream().sorted((a, b) -> Long.compare(b.balance, a.balance)).limit(200).forEach(a ->
                people.lines.add("kv|" + a.name + (a.hunger >= 2 || a.arrears > 0 ? " (in Not)" : "")
                        + (a.present() ? "" : " (fort)") + "|" + Money.format(a.balance)));
        view.pages.add(people);

        View.Page log = new View.Page("Buchungen");
        for (int i = v.transactions.size() - 1; i >= 0; i--) log.lines.add("t|" + v.transactions.get(i));
        view.pages.add(log);

        view.actions.add(new View.Action("donate", "1 spenden"));
        if (mayManage(player, v.owner)) {
            view.actions.add(new View.Action("withdraw", "Entnehmen"));
            String[] shortNames = {"Verw.", "Infra", "Handel"};
            for (int i = 0; i < 3; i++) {
                view.actions.add(new View.Action("share:" + i + ":5", shortNames[i] + " +5"));
                view.actions.add(new View.Action("share:" + i + ":-5", shortNames[i] + " -5"));
            }
        }
        send(player, view);
    }

    private static void spark(List<String> lines, String label, Village v, java.util.function.ToLongFunction<DayStats> value) {
        StringBuilder values = new StringBuilder();
        for (DayStats s : v.history) values.append(values.length() == 0 ? "" : ",").append(value.applyAsLong(s));
        long last = v.today() == null ? 0 : value.applyAsLong(v.today());
        lines.add("spark|" + label + ": " + Money.format(last) + "|" + values);
    }

    public static void openMailbox(ServerPlayerEntity player, BlockPos pos) {
        ServerWorld world = (ServerWorld) player.getEntityWorld();
        Mailbox box = Simulation.mailbox(world, pos, player.getName().getString());
        Village v = box.village == null ? null : WorldData.get(world.getServer()).economy.villages.get(box.village);
        View view = new View();
        view.mailbox = true;
        view.pos = pos.asLong();
        String recipient = Dorfwirtschaft.config.recipientName.isBlank() ? box.owner : Dorfwirtschaft.config.recipientName;
        view.title = "Briefkasten von " + recipient;
        if (v != null) {
            for (int i = v.letters.size() - 1; i >= 0; i--) {
                Letter letter = v.letters.get(i);
                View.Page page = new View.Page("Tag " + letter.day);
                page.unread = letter.day > box.readUpTo;
                page.lines.add("t|An: " + recipient);
                page.lines.addAll(letter.lines);
                view.pages.add(page);
            }
        }
        if (view.pages.isEmpty()) {
            View.Page empty = new View.Page("Leer");
            empty.lines.add(v == null ? "t|Keine Steuertruhe in der Nähe." : "t|Die erste Post kommt am nächsten Morgen.");
            view.pages.add(empty);
        }
        send(player, view);
    }
}
