package de.dorfwirtschaft;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import de.dorfwirtschaft.core.Config;
import de.dorfwirtschaft.core.Economy;
import de.dorfwirtschaft.core.Village;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemGroups;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Dorfwirtschaft implements ModInitializer {
    public static final String MOD_ID = "dorfwirtschaft";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    public static Config config = new Config();

    @Override
    public void onInitialize() {
        loadConfig();
        ModContent.register();
        Net.register();

        ItemGroupEvents.modifyEntriesEvent(ItemGroups.FUNCTIONAL).register(entries -> {
            entries.add(ModContent.TAX_CHEST);
            entries.add(ModContent.MAILBOX);
        });
        ServerTickEvents.END_SERVER_TICK.register(Simulation::tick);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof VillagerEntity && entity.getEntityWorld() instanceof net.minecraft.server.world.ServerWorld world) {
                WorldData data = WorldData.get(world.getServer());
                Economy.death(data.economy, entity.getUuid().toString());
                data.markDirty();
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> dispatcher.register(
                CommandManager.literal(MOD_ID)
                        .requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
                        .then(CommandManager.literal("tag")
                                .executes(ctx -> simulate(ctx.getSource(), 1))
                                .then(CommandManager.argument("anzahl", IntegerArgumentType.integer(1, 30))
                                        .executes(ctx -> simulate(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "anzahl")))))
                        .then(CommandManager.literal("name")
                                .then(CommandManager.argument("name", StringArgumentType.greedyString())
                                        .executes(ctx -> rename(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))));
    }

    private static Village nearest(ServerCommandSource source) {
        return Simulation.nearestVillage(WorldData.get(source.getServer()).economy, source.getWorld(),
                BlockPos.ofFloored(source.getPosition()), config.radius);
    }

    /** Testbefehl: simuliert sofort einen oder mehrere Wirtschaftstage. */
    private static int simulate(ServerCommandSource source, int days) {
        Village v = nearest(source);
        if (v == null) {
            source.sendError(Text.translatable("message.dorfwirtschaft.no_village"));
            return 0;
        }
        Simulation.census(source.getWorld());
        for (int i = 0; i < days; i++) Simulation.runDay(source.getWorld(), v, -(v.day + 1L));
        source.sendFeedback(() -> Text.translatable("message.dorfwirtschaft.simulated", days, v.name), false);
        return days;
    }

    private static int rename(ServerCommandSource source, String name) {
        Village v = nearest(source);
        if (v == null) {
            source.sendError(Text.translatable("message.dorfwirtschaft.no_village"));
            return 0;
        }
        v.name = name.replace('|', ' ').substring(0, Math.min(32, name.length()));
        WorldData.get(source.getServer()).markDirty();
        source.sendFeedback(() -> Text.literal(v.name), false);
        return 1;
    }

    private static void loadConfig() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + ".json");
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            if (Files.exists(path)) {
                Config loaded = gson.fromJson(Files.readString(path), Config.class);
                if (loaded != null) config = loaded;
                config.sanitize();
            } else {
                Files.writeString(path, gson.toJson(config));
            }
        } catch (IOException | com.google.gson.JsonParseException e) {
            LOG.warn("Konfiguration {} konnte nicht gelesen werden, Standardwerte werden benutzt", path, e);
        }
    }
}
