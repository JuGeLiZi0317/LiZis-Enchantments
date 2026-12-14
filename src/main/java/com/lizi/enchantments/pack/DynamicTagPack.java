package com.lizi.enchantments.pack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.api.LiziEnchantmentApi;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModEnchantments;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * 动态内存数据包（SERVER_DATA）。
 * 在世界加载与 /reload 时根据 LiziEnchantmentsConfig 动态生成：
 * - minecraft:tags/enchantment/in_enchanting_table.json
 * - minecraft:tags/enchantment/tradeable.json
 * - minecraft:tags/enchantment/on_random_loot.json
 * - minecraft:tags/enchantment/treasure.json（已启用且 allowEnchantingTable == false 的宝藏附魔，自动接入原版村民双倍定价）
 * 避免将附魔写死在静态标签中，实现配置热改 + /reload 即时生效。
 */
public final class DynamicTagPack {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final ResourceLocation TAG_IN_ENCHANTING_TABLE =
            ResourceLocation.withDefaultNamespace("tags/enchantment/in_enchanting_table.json");
    private static final ResourceLocation TAG_TRADEABLE =
            ResourceLocation.withDefaultNamespace("tags/enchantment/tradeable.json");
    private static final ResourceLocation TAG_ON_RANDOM_LOOT =
            ResourceLocation.withDefaultNamespace("tags/enchantment/on_random_loot.json");
    private static final ResourceLocation TAG_TREASURE =
            ResourceLocation.withDefaultNamespace("tags/enchantment/treasure.json");

    private static final String PACK_ID = LiziEnchantments.MOD_ID + "_dynamic_tags";

    private DynamicTagPack() {
    }

    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) {
            return;
        }

        event.addRepositorySource(packConsumer -> {
            PackLocationInfo locationInfo = new PackLocationInfo(
                    PACK_ID,
                    Component.literal("LiZi's Enchantments Dynamic Tags"),
                    PackSource.BUILT_IN,
                    Optional.empty()
            );

            Pack.ResourcesSupplier resourcesSupplier = new Pack.ResourcesSupplier() {
                @Override
                public PackResources openPrimary(PackLocationInfo location) {
                    return new DynamicTagPackResources(location);
                }

                @Override
                public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                    return new DynamicTagPackResources(location);
                }
            };

            PackSelectionConfig selectionConfig = new PackSelectionConfig(true, Pack.Position.TOP, false);
            Pack pack = Pack.readMetaAndCreate(locationInfo, resourcesSupplier, PackType.SERVER_DATA, selectionConfig);
            if (pack != null) {
                packConsumer.accept(pack);
            }
        });
    }

    private static byte[] buildPackMcmetaBytes() {
        int packFormat = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
        JsonObject packObj = new JsonObject();
        packObj.addProperty("pack_format", packFormat);
        packObj.addProperty("description", "LiZi's Enchantments dynamic enchantment availability tags");

        JsonObject root = new JsonObject();
        root.add("pack", packObj);
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] buildTagBytes(String tagName, List<ResourceKey<Enchantment>> enchantments) {
        JsonObject root = new JsonObject();
        root.addProperty("replace", false);
        JsonArray values = new JsonArray();
        for (ResourceKey<Enchantment> key : enchantments) {
            values.add(key.location().toString());
        }
        root.add("values", values);
        LiziEnchantments.LOGGER.debug("[DynamicTagPack] Generated {} -> {}", tagName, values);
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private record ManagedEnchantment(
            ResourceKey<Enchantment> key,
            LiziEnchantmentsConfig.EnchantmentAccessConfig access
    ) {
    }

    private static final List<ManagedEnchantment> MANAGED_ENCHANTMENTS = List.of(
            new ManagedEnchantment(ModEnchantments.AUTO_SMELT, LiziEnchantmentsConfig.AUTO_SMELT),
            new ManagedEnchantment(ModEnchantments.WEIGHTLESS, LiziEnchantmentsConfig.WEIGHTLESS),
            new ManagedEnchantment(ModEnchantments.HOMING, LiziEnchantmentsConfig.HOMING),
            new ManagedEnchantment(ModEnchantments.BLADE_THROW, LiziEnchantmentsConfig.BLADE_THROW),
            new ManagedEnchantment(ModEnchantments.RAPID_BREACH, LiziEnchantmentsConfig.RAPID_BREACH),
            new ManagedEnchantment(ModEnchantments.PAYLOAD_SHOT, LiziEnchantmentsConfig.PAYLOAD_SHOT),
            new ManagedEnchantment(ModEnchantments.BEHEADING, LiziEnchantmentsConfig.BEHEADING),
            new ManagedEnchantment(ModEnchantments.ARMOR_PIERCING, LiziEnchantmentsConfig.ARMOR_PIERCING),
            new ManagedEnchantment(ModEnchantments.EXECUTION, LiziEnchantmentsConfig.EXECUTION),
            new ManagedEnchantment(ModEnchantments.LAVA_WALKER, LiziEnchantmentsConfig.LAVA_WALKER),
            new ManagedEnchantment(ModEnchantments.SWORD_ARRAY, LiziEnchantmentsConfig.SWORD_ARRAY),
            new ManagedEnchantment(ModEnchantments.SWORD_IMMORTAL, LiziEnchantmentsConfig.SWORD_IMMORTAL),
            new ManagedEnchantment(ModEnchantments.PICKAXE_THROW, LiziEnchantmentsConfig.PICKAXE_THROW),
            new ManagedEnchantment(ModEnchantments.PARRY, LiziEnchantmentsConfig.PARRY),
            new ManagedEnchantment(ModEnchantments.TRANSPOSITION, LiziEnchantmentsConfig.TRANSPOSITION),
            new ManagedEnchantment(ModEnchantments.SEISMIC_SLAM, LiziEnchantmentsConfig.SEISMIC_SLAM),
            new ManagedEnchantment(ModEnchantments.DISCORD, LiziEnchantmentsConfig.DISCORD),
            new ManagedEnchantment(ModEnchantments.HOME_RUN, LiziEnchantmentsConfig.HOME_RUN),
            new ManagedEnchantment(ModEnchantments.GRAPPLING, LiziEnchantmentsConfig.GRAPPLING),
            new ManagedEnchantment(ModEnchantments.RICOCHET, LiziEnchantmentsConfig.RICOCHET),
            new ManagedEnchantment(ModEnchantments.GRAVITY_WELL, LiziEnchantmentsConfig.GRAVITY_WELL),
            new ManagedEnchantment(ModEnchantments.SLIME_BOUNCE, LiziEnchantmentsConfig.SLIME_BOUNCE),
            new ManagedEnchantment(ModEnchantments.BURY_BONK, LiziEnchantmentsConfig.BURY_BONK),
            new ManagedEnchantment(ModEnchantments.EARTH_WAVE, LiziEnchantmentsConfig.EARTH_WAVE),
            new ManagedEnchantment(ModEnchantments.BOOGIE, LiziEnchantmentsConfig.BOOGIE),
            new ManagedEnchantment(ModEnchantments.DISARM, LiziEnchantmentsConfig.DISARM),
            new ManagedEnchantment(ModEnchantments.MEDUSA_GAZE, LiziEnchantmentsConfig.MEDUSA_GAZE)
    );

    private static List<ResourceKey<Enchantment>> collectEnchantments(
            Predicate<LiziEnchantmentsConfig.EnchantmentAccessConfig> builtinPredicate,
            Predicate<LiziEnchantmentApi.EnchantmentTagEntry> externalPredicate
    ) {
        Set<ResourceLocation> seen = new LinkedHashSet<>();
        List<ResourceKey<Enchantment>> list = new ArrayList<>(MANAGED_ENCHANTMENTS.size());
        for (ManagedEnchantment entry : MANAGED_ENCHANTMENTS) {
            if (builtinPredicate.test(entry.access()) && seen.add(entry.key().location())) {
                list.add(entry.key());
            }
        }
        for (LiziEnchantmentApi.EnchantmentTagEntry external : LiziEnchantmentApi.getRegisteredEntries()) {
            if (externalPredicate.test(external) && seen.add(external.key().location())) {
                list.add(external.key());
            }
        }
        return list;
    }

    private static Map<ResourceLocation, byte[]> generateDynamicTagFiles() {
        List<ResourceKey<Enchantment>> enchantingTable = collectEnchantments(
                LiziEnchantmentsConfig.EnchantmentAccessConfig::canUseEnchantingTable,
                LiziEnchantmentApi.EnchantmentTagEntry::canUseEnchantingTable
        );
        List<ResourceKey<Enchantment>> tradeable = collectEnchantments(
                LiziEnchantmentsConfig.EnchantmentAccessConfig::canUseVillagerTrade,
                LiziEnchantmentApi.EnchantmentTagEntry::canUseVillagerTrade
        );
        List<ResourceKey<Enchantment>> onRandomLoot = collectEnchantments(
                LiziEnchantmentsConfig.EnchantmentAccessConfig::canUseLootAndFishing,
                LiziEnchantmentApi.EnchantmentTagEntry::canUseLootAndFishing
        );
        List<ResourceKey<Enchantment>> treasure = collectEnchantments(
                LiziEnchantmentsConfig.EnchantmentAccessConfig::isTreasureEnchantment,
                LiziEnchantmentApi.EnchantmentTagEntry::isTreasureEnchantment
        );

        return Map.of(
                TAG_IN_ENCHANTING_TABLE, buildTagBytes("in_enchanting_table", enchantingTable),
                TAG_TRADEABLE, buildTagBytes("tradeable", tradeable),
                TAG_ON_RANDOM_LOOT, buildTagBytes("on_random_loot", onRandomLoot),
                TAG_TREASURE, buildTagBytes("treasure", treasure)
        );
    }

    private static final class DynamicTagPackResources extends AbstractPackResources {
        private final byte[] packMcmetaBytes;

        private DynamicTagPackResources(PackLocationInfo location) {
            super(location);
            this.packMcmetaBytes = buildPackMcmetaBytes();
        }

        @Nullable
        @Override
        public IoSupplier<InputStream> getRootResource(String... elements) {
            if (elements.length == 1 && "pack.mcmeta".equals(elements[0])) {
                return () -> new ByteArrayInputStream(this.packMcmetaBytes);
            }
            return null;
        }

        @Nullable
        @Override
        public IoSupplier<InputStream> getResource(PackType packType, ResourceLocation location) {
            if (packType != PackType.SERVER_DATA || !"minecraft".equals(location.getNamespace())) {
                return null;
            }
            byte[] bytes = generateDynamicTagFiles().get(location);
            return bytes != null ? () -> new ByteArrayInputStream(bytes) : null;
        }

        @Override
        public void listResources(PackType packType, String namespace, String path, ResourceOutput resourceOutput) {
            if (packType != PackType.SERVER_DATA || !"minecraft".equals(namespace)) {
                return;
            }
            String normalized = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
            if (!normalized.isEmpty()
                    && !"tags".equals(normalized)
                    && !"tags/enchantment".equals(normalized)) {
                return;
            }
            Map<ResourceLocation, byte[]> files = generateDynamicTagFiles();
            for (Map.Entry<ResourceLocation, byte[]> entry : files.entrySet()) {
                byte[] bytes = entry.getValue();
                resourceOutput.accept(entry.getKey(), () -> new ByteArrayInputStream(bytes));
            }
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            return type == PackType.SERVER_DATA ? Set.of("minecraft") : Set.of();
        }

        @Override
        public void close() {
            // 纯内存数据包，无需释放底层文件句柄
        }
    }
}
