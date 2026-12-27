package com.silvercraft.silvercraft;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

/**
 * 生物群系的 ResourceKey 定义（风格同 ModBlockIds / ModEntityIds）。
 * 后续新增群系时，先在此定义 key，再到 ModBiomes 中注册群系实例。
 */
public class ModBiomeIds {

    public static ResourceKey<Biome> create(String name) {
        return ResourceKey.create(Registries.BIOME, SilverCraft.id(name));
    }

    // 【示例】银光林（主世界风格群系）：
    // public static final ResourceKey<Biome> SILVER_GROVE = create("silver_grove");

    // 【示例】银辉荒域（下界风格群系）：
    // public static final ResourceKey<Biome> SILVER_WASTES = create("silver_wastes");
}
