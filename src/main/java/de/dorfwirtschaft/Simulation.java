package de.dorfwirtschaft;

import de.dorfwirtschaft.block.MailboxBlock;
import de.dorfwirtschaft.core.*;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.entity.ItemEntity;

import java.util.*;

/** Verbindet die Minecraft-Welt mit dem Wirtschaftskern. Läuft ausschließlich auf dem Server. */
public final class Simulation {
    private static final Random RANDOM = new Random();
    private static final String[] NAMES = {"Eichenwald", "Birkenfurt", "Steinbrück", "Mühlenau", "Lindenhain",
            "Rabenfels", "Weidenbach", "Falkenried"};
    private static int ticks;

    private Simulation() {}

    static String dim(ServerWorld world) {
        return world.getRegistryKey().getValue().toString();
    }

    static ServerWorld world(MinecraftServer server, String dimension) {
        return server.getWorld(RegistryKey.of(RegistryKeys.WORLD, Identifier.of(dimension)));
    }

    public static Village village(ServerWorld world, BlockPos pos, String owner) {
        WorldData data = WorldData.get(world.getServer());
        String key = dim(world) + "@" + pos.asLong();
        Village v = data.economy.villages.get(key);
        if (v == null) {
            v = new Village();
            v.key = key;
            v.dimension = dim(world);
            v.pos = pos.asLong();
            v.owner = owner;
            v.name = "Dorf " + NAMES[Math.floorMod(key.hashCode(), NAMES.length)];
            v.shares = Dorfwirtschaft.config.shares.clone();
            v.lastMcDay = world.getTimeOfDay() / 24000L;
            data.economy.villages.put(key, v);
            census(world);
            data.markDirty();
        }
        return v;
    }

    public static Mailbox mailbox(ServerWorld world, BlockPos pos, String owner) {
        WorldData data = WorldData.get(world.getServer());
        String key = dim(world) + "@" + pos.asLong();
        Mailbox box = data.economy.mailboxes.computeIfAbsent(key, k -> {
            Mailbox m = new Mailbox();
            m.dimension = dim(world);
            m.pos = pos.asLong();
            m.owner = owner;
            return m;
        });
        if (box.village == null || !data.economy.villages.containsKey(box.village)) {
            Village v = nearestVillage(data.economy, world, pos, Dorfwirtschaft.config.radius * 1.5);
            box.village = v == null ? null : v.key;
            box.readUpTo = 0;
        }
        data.markDirty();
        return box;
    }

    public static Village nearestVillage(EconomyData d, ServerWorld world, BlockPos pos, double maxDistance) {
        Village best = null;
        double bestDistance = maxDistance * maxDistance;
        for (Village v : d.villages.values()) {
            if (!v.dimension.equals(dim(world))) continue;
            double distance = pos.getSquaredDistance(BlockPos.fromLong(v.pos));
            if (distance <= bestDistance) {
                best = v;
                bestDistance = distance;
            }
        }
        return best;
    }

    static void tick(MinecraftServer server) {
        if (++ticks % 100 != 0) return;
        WorldData data = WorldData.get(server);
        EconomyData economy = data.economy;

        for (Village v : new ArrayList<>(economy.villages.values())) {
            ServerWorld world = world(server, v.dimension);
            BlockPos pos = BlockPos.fromLong(v.pos);
            if (world == null || !world.isPosLoaded(pos)) continue;
            if (!world.getBlockState(pos).isOf(ModContent.TAX_CHEST)) {
                dropTreasury(world, pos, v);
                Economy.dissolve(economy, v);
                data.markDirty();
            }
        }

        boolean fullCensus = ticks % 600 == 0;
        for (ServerWorld world : server.getWorlds()) {
            if (fullCensus) census(world);
            long mcDay = world.getTimeOfDay() / 24000L;
            for (Village v : new ArrayList<>(economy.villages.values())) {
                if (!v.dimension.equals(dim(world)) || !world.isPosLoaded(BlockPos.fromLong(v.pos))) continue;
                if (mcDay > v.lastMcDay) {
                    census(world);
                    runDay(world, v, mcDay);
                }
                // Nach "/time set" zurückgesprungene Zeit: nur den Zähler nachziehen.
                if (mcDay != v.lastMcDay) {
                    v.lastMcDay = mcDay;
                    data.markDirty();
                }
            }
        }
        syncMailboxes(server, economy);
    }

    static void runDay(ServerWorld world, Village v, long taxKey) {
        WorldData data = WorldData.get(world.getServer());
        DayStats stats = Economy.runDay(data.economy, v, Dorfwirtschaft.config, taxKey, RANDOM);
        data.markDirty();

        BlockPos pos = BlockPos.fromLong(v.pos);
        if (stats.paid > 0) {
            world.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    ModContent.TAX_SOUND, SoundCategory.BLOCKS, 1.0f, 1.0f);
            int effects = 0;
            for (Account a : data.economy.members(v)) {
                Entity e = world.getEntity(UUID.fromString(a.id));
                if (e != null && a.present() && effects++ < 40) {
                    world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, e.getX(), e.getY() + 2.2, e.getZ(),
                            5, 0.25, 0.2, 0.25, 0.0);
                }
            }
        }
        deliver(world.getServer(), data.economy, v);
    }

    private static void deliver(MinecraftServer server, EconomyData d, Village v) {
        Set<String> notified = new HashSet<>();
        for (Mailbox box : d.mailboxes.values()) {
            if (!v.key.equals(box.village)) continue;
            ServerWorld world = world(server, box.dimension);
            BlockPos pos = BlockPos.fromLong(box.pos);
            if (world != null && world.isPosLoaded(pos)) {
                world.playSound(null, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                        ModContent.MAIL_SOUND, SoundCategory.BLOCKS, 1.0f, 1.0f);
            }
            String name = Dorfwirtschaft.config.recipientName.isBlank() ? box.owner : Dorfwirtschaft.config.recipientName;
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(name);
            if (player != null && notified.add(name)) {
                player.sendMessage(Text.translatable("message.dorfwirtschaft.mail", v.name, v.day), false);
            }
        }
    }

    /** Fahne am Briefkasten an den Lesestand anpassen und abgebaute Briefkästen vergessen. */
    static void syncMailboxes(MinecraftServer server, EconomyData d) {
        for (Iterator<Mailbox> it = d.mailboxes.values().iterator(); it.hasNext(); ) {
            Mailbox box = it.next();
            ServerWorld world = world(server, box.dimension);
            BlockPos pos = BlockPos.fromLong(box.pos);
            if (world == null || !world.isPosLoaded(pos)) continue;
            BlockState state = world.getBlockState(pos);
            if (!state.isOf(ModContent.MAILBOX)) {
                it.remove();
                WorldData.get(server).markDirty();
                continue;
            }
            Village v = box.village == null ? null : d.villages.get(box.village);
            boolean unread = v != null && !v.letters.isEmpty() && v.letters.get(v.letters.size() - 1).day > box.readUpTo;
            if (state.get(MailboxBlock.MAIL) != unread) {
                world.setBlockState(pos, state.with(MailboxBlock.MAIL, unread));
            }
        }
    }

    /** Erfasst Dorfbewohner: Registrierung, Beruf, Zuzug und Wegzug. */
    static void census(ServerWorld world) {
        WorldData data = WorldData.get(world.getServer());
        EconomyData d = data.economy;
        Config c = Dorfwirtschaft.config;
        long mcDay = world.getTimeOfDay() / 24000L;
        double r2 = (double) c.radius * c.radius;

        List<Village> loaded = new ArrayList<>();
        for (Village v : d.villages.values()) {
            if (v.dimension.equals(dim(world)) && world.isPosLoaded(BlockPos.fromLong(v.pos))) loaded.add(v);
        }
        Set<String> seen = new HashSet<>();
        for (Village v : loaded) {
            BlockPos center = BlockPos.fromLong(v.pos);
            List<VillagerEntity> found = world.getEntitiesByType(EntityType.VILLAGER,
                    new Box(center).expand(c.radius), Entity::isAlive);
            for (VillagerEntity villager : found) {
                BlockPos at = villager.getBlockPos();
                if (at.getSquaredDistance(center) > r2) continue;
                String id = villager.getUuid().toString();
                if (!seen.add(id)) continue;
                Account known = d.accounts.get(id);
                Village home = known == null || known.village == null ? null : d.villages.get(known.village);
                // Bisherige Truhe bleibt zuständig, solange der Bewohner in ihrem Radius ist.
                if (home == null || !home.dimension.equals(dim(world))
                        || at.getSquaredDistance(BlockPos.fromLong(home.pos)) > r2) {
                    home = nearestVillage(d, world, at, c.radius);
                }
                if (home == null) continue;
                Account a = Economy.register(d, home, c, id, RANDOM);
                a.profession = Profession.byId(villager.getVillagerData().profession().getKey()
                        .map(k -> k.getValue().getPath()).orElse("none"));
                a.child = villager.isBaby();
                a.lastPos = at.asLong();
                a.name = villager.getCustomName() != null
                        ? villager.getCustomName().getString().replace('|', ' ')
                        : a.profession.label + " " + id.substring(0, 4).toUpperCase();
            }
        }
        for (Village v : loaded) {
            for (Account a : d.members(v)) {
                if (seen.contains(a.id)) continue;
                Entity elsewhere = world.getEntity(UUID.fromString(a.id));
                // Nicht geladen und letzter Ort nicht geladen: unbekannt, also weiterhin Bewohner.
                if (elsewhere != null || world.isPosLoaded(BlockPos.fromLong(a.lastPos))) {
                    if (a.present()) a.awaySince = mcDay;
                }
            }
            Economy.expireAbsent(d, v, c, mcDay);
        }
        data.markDirty();
    }

    private static void dropTreasury(ServerWorld world, BlockPos pos, Village v) {
        long emeralds = v.treasury() / Money.EMERALD;
        while (emeralds > 0) {
            int n = (int) Math.min(64, emeralds);
            world.spawnEntity(new ItemEntity(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    new ItemStack(Items.EMERALD, n)));
            emeralds -= n;
        }
    }
}
