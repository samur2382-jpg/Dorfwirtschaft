package de.dorfwirtschaft;

import de.dorfwirtschaft.block.MailboxBlock;
import de.dorfwirtschaft.block.TaxChestBlock;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import java.util.function.Function;

public final class ModContent {
    public static Block TAX_CHEST;
    public static Block MAILBOX;
    public static SoundEvent TAX_SOUND;
    public static SoundEvent MAIL_SOUND;

    private ModContent() {}

    public static Identifier id(String path) {
        return Identifier.of(Dorfwirtschaft.MOD_ID, path);
    }

    static void register() {
        TAX_CHEST = block("tax_chest", TaxChestBlock::new, false);
        MAILBOX = block("mailbox", MailboxBlock::new, true);
        TAX_SOUND = sound("tax_collect");
        MAIL_SOUND = sound("mail_arrive");
    }

    private static Block block(String name, Function<AbstractBlock.Settings, Block> factory, boolean seeThrough) {
        RegistryKey<Block> key = RegistryKey.of(RegistryKeys.BLOCK, id(name));
        AbstractBlock.Settings settings = AbstractBlock.Settings.create()
                .registryKey(key).strength(2.5f).sounds(BlockSoundGroup.WOOD);
        if (seeThrough) settings.nonOpaque();
        Block block = Registry.register(Registries.BLOCK, key, factory.apply(settings));
        RegistryKey<Item> itemKey = RegistryKey.of(RegistryKeys.ITEM, id(name));
        Registry.register(Registries.ITEM, itemKey,
                new BlockItem(block, new Item.Settings().registryKey(itemKey).useBlockPrefixedTranslationKey()));
        return block;
    }

    private static SoundEvent sound(String name) {
        return Registry.register(Registries.SOUND_EVENT, id(name), SoundEvent.of(id(name)));
    }
}
