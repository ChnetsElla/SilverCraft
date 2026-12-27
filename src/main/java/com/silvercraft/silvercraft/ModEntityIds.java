package com.silvercraft.silvercraft;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;

/**
 * 实体类型的 ResourceKey 定义（风格同 ModBlockIds / ModItemIds）。
 * 后续新增实体时，先在此定义 key，再到 ModEntities 中注册实体类型。
 */
public class ModEntityIds {

    public static ResourceKey<EntityType<?>> create(String name) {
        return ResourceKey.create(Registries.ENTITY_TYPE, SilverCraft.id(name));
    }

    // 【示例】银傀儡：
    // public static final ResourceKey<EntityType<?>> SILVER_GOLEM = create("silver_golem");

    // 【示例】银光游魂：
    // public static final ResourceKey<EntityType<?>> SILVER_WISP = create("silver_wisp");
}
