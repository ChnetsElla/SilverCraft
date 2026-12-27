package com.silvercraft.silvercraft;

import java.util.LinkedHashMap;
import java.util.Map;

import net.fabricmc.fabric.api.event.registry.DynamicRegistrySetupCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;

/**
 * 生物群系注册中心（风格同 ModEntities / ModSounds）。
 *
 * 26.3 起生物群系是纯数据驱动注册表（BuiltInRegistries 中已无 BIOME），
 * 因此这里通过 Fabric 的 DynamicRegistrySetupCallback 在动态注册表装载前
 * 将群系实例注入 Registry&lt;Biome&gt;——客户端与服务端都会触发回调，
 * 保证世界生成与网络同步一致。
 *
 * 【新增群系三步走】
 *
 * 1) 在 {@link ModBiomeIds} 中定义 ResourceKey：
 *    public static final ResourceKey<Biome> SILVER_GROVE = create("silver_grove");
 *
 * 2) 在本类中注册群系实例（createBiome 已封装 BiomeBuilder）：
 *    public static final Biome SILVER_GROVE = register(ModBiomeIds.SILVER_GROVE,
 *        createBiome(0.7F, 0.8F, true,
 *            BiomeGenerationSettings.EMPTY,           // 生成内容：原版 feature 需经 placed_feature 数据引入
 *            new MobSpawnSettings.Builder()           // 刷怪设置：按需 addSpawn
 *                .addSpawn(EntityType.WOLF, 5, 4, 4)));
 *
 * 3)（可选）让群系在维度中自然生成：
 *    - 下界：NetherBiomes.addNetherBiome(ModBiomeIds.SILVER_WASTES,
 *              new Climate.ParameterPoint(...));      // 见 fabric-biome-api-v1
 *    - 末地：TheEndBiomes.addHighlandsBiome(ModBiomeIds.XXX, 1.0);
 *    - 主世界：通过 multi_noise_biome_source_parameter_list 数据文件
 *              （data/silvercraft/worldgen/multi_noise_biome_source_parameter_list/xxx.json）
 *              将群系挂到气候参数上，或直接改用维度数据引用
 *
 * 提示：向"原版群系"追加内容（矿物/刷怪/feature）不需要自定义群系，
 * 直接用 ModWorldGen.registerOre 与 BiomeModifications 即可。
 */
public class ModBiomes {

    /** 待注入动态注册表的群系（注册顺序即生成顺序） */
    private static final Map<ResourceKey<Biome>, Biome> BIOMES_TO_REGISTER = new LinkedHashMap<>();

    /** 注册生物群系：initialize() 前调用，装载时注入 Registry<Biome> */
    public static Biome register(ResourceKey<Biome> key, Biome biome) {
        BIOMES_TO_REGISTER.put(key, biome);
        return biome;
    }

    /**
     * 生物群系构建辅助（封装 Biome.BiomeBuilder + BiomeSpecialEffects）。
     *
     * @param temperature       温度（0.0 ~ 2.0，影响降水形式与草色计算）
     * @param downfall          降雨量（0.0 ~ 1.0）
     * @param hasPrecipitation  是否有降水
     * @param generationSettings 生成内容（无自定义内容用 BiomeGenerationSettings.EMPTY）
     * @param spawnSettings     刷怪设置构建器
     */
    public static Biome createBiome(float temperature, float downfall, boolean hasPrecipitation,
                                    BiomeGenerationSettings generationSettings,
                                    MobSpawnSettings.Builder spawnSettings) {
        return createBiome(temperature, downfall, hasPrecipitation,
            generationSettings, spawnSettings, null, null, null, null);
    }

    /**
     * 完整版群系构建：额外指定特效色（0xAARRGGBB，无需覆盖的颜色传 null）。
     * 示例：银光林的银白草色 + 银蓝水色
     *   createBiome(0.7F, 0.8F, true, gen, spawns, 0xD8E8E6, 0xC2D6D4, 0x8FA6A4, 0x9FD8E8)
     */
    public static Biome createBiome(float temperature, float downfall, boolean hasPrecipitation,
                                    BiomeGenerationSettings generationSettings,
                                    MobSpawnSettings.Builder spawnSettings,
                                    Integer grassColor, Integer foliageColor,
                                    Integer dryFoliageColor, Integer waterColor) {
        BiomeSpecialEffects.Builder effects = new BiomeSpecialEffects.Builder();
        if (grassColor != null) effects.grassColorOverride(grassColor);
        if (foliageColor != null) effects.foliageColorOverride(foliageColor);
        if (dryFoliageColor != null) effects.dryFoliageColorOverride(dryFoliageColor);
        if (waterColor != null) effects.waterColor(waterColor);

        return new Biome.BiomeBuilder()
            .hasPrecipitation(hasPrecipitation)
            .temperature(temperature)
            .downfall(downfall)
            .specialEffects(effects.build())
            .generationSettings(generationSettings)
            .mobSpawnSettings(spawnSettings.build())
            .build();
    }

    public static void initialize() {
        // 动态注册表装载前，把所有已注册群系注入 Registry<Biome>
        //（客户端与服务端均触发，保证世界生成与网络同步一致）
        DynamicRegistrySetupCallback.EVENT.register(view ->
            view.getOptional(Registries.BIOME).ifPresent(registry ->
                BIOMES_TO_REGISTER.forEach((key, biome) -> {
                    if (!registry.containsKey(key)) {
                        Registry.register(registry, key, biome);
                    }
                })));
    }
}
