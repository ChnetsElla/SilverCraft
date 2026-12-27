package com.silvercraft.silvercraft;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;

/**
 * 世界生成挂载入口（唯一）：将 data/silvercraft/worldgen/placed_feature/ 下
 * 的矿物生成定义注入群系。由 ModBlocks.registerBlocks() 末尾调用。
 *
 * 【用法】
 * 注入主世界全部群系：
 *   ModWorldGen.registerOre("silver_ore_placed");
 *
 * 注入特定群系（可变参数，任意数量；原版 key 见 net.minecraft.world.level.biome.Biomes）：
 *   ModWorldGen.registerOre("silver_ore_placed",
 *       Biomes.JUNGLE, Biomes.DESERT);
 *   自定义群系用 ModBiomeIds 中定义的 key。
 *
 * 注入一类群系（按标签，如原版 #minecraft:is_forest、#minecraft:is_mountain）：
 *   ModWorldGen.registerOre("silver_ore_placed",
 *       TagKey.create(Registries.BIOME, Identifier.withDefaultNamespace("is_forest")));
 */
public class ModWorldGen {

    /** 注入主世界全部群系的地下矿物生成 */
    public static void registerOre(String name) {
        addFeature(BiomeSelectors.foundInOverworld(), name);
    }

    /** 注入指定群系（一个或多个）的地下矿物生成 */
    @SafeVarargs
    public static void registerOre(String name, ResourceKey<Biome>... biomes) {
        addFeature(BiomeSelectors.includeByKey(biomes), name);
    }

    /** 注入匹配标签的群系（如 #minecraft:is_forest）的地下矿物生成 */
    public static void registerOre(String name, TagKey<Biome> biomeTag) {
        addFeature(BiomeSelectors.tag(biomeTag), name);
    }

    /** 注入主世界除指定群系外全部群系的地下矿物生成 */
    @SafeVarargs
    public static void registerOreExcluding(String name, ResourceKey<Biome>... excludedBiomes) {
        addFeature(
            BiomeSelectors.foundInOverworld().and(BiomeSelectors.excludeByKey(excludedBiomes)),
            name
        );
    }

    private static void addFeature(java.util.function.Predicate<BiomeSelectionContext> selector, String name) {
        BiomeModifications.addFeature(
            selector,
            GenerationStep.Decoration.UNDERGROUND_ORES,
            ResourceKey.create(Registries.PLACED_FEATURE, SilverCraft.id(name))
        );
    }
}
