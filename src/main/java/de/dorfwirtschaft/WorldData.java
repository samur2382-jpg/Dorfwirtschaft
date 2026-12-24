package de.dorfwirtschaft;

import com.mojang.serialization.Codec;
import de.dorfwirtschaft.core.EconomyData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateType;

import java.nio.ByteBuffer;

/** Speichert die Wirtschaft als komprimierten Block in data/dorfwirtschaft.dat der Oberwelt. */
public class WorldData extends PersistentState {
    public final EconomyData economy;

    private static final Codec<WorldData> CODEC = Codec.BYTE_BUFFER.fieldOf("blob").codec().xmap(
            buffer -> {
                ByteBuffer copy = buffer.duplicate();
                byte[] bytes = new byte[copy.remaining()];
                copy.get(bytes);
                return new WorldData(EconomyData.fromBytes(bytes));
            },
            data -> ByteBuffer.wrap(data.economy.toBytes()));

    // DataFixTypes null: wird von der Fabric Object Builder API unterstützt.
    private static final PersistentStateType<WorldData> TYPE = new PersistentStateType<>(
            Dorfwirtschaft.MOD_ID, () -> new WorldData(new EconomyData()), CODEC, null);

    private WorldData(EconomyData economy) {
        this.economy = economy;
    }

    public static WorldData get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE);
    }
}
