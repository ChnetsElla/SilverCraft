package com.silvercraft.silvercraft;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;

/**
 * 实体注册中心（风格同 ModItems / ModBlockEntities）。
 *
 * 【新增实体四步走】
 *
 * 1) 在 {@link ModEntityIds} 中定义 ResourceKey：
 *    public static final ResourceKey<EntityType<?>> SILVER_GOLEM = create("silver_golem");
 *
 * 2) 在本类中注册实体类型（注意 Builder 需显式泛型，build 时传入同一个 key）：
 *    public static final EntityType<SilverGolemEntity> SILVER_GOLEM = register(
 *        ModEntityIds.SILVER_GOLEM,
 *        EntityType.Builder.<SilverGolemEntity>of(SilverGolemEntity::new, MobCategory.CREATURE)
 *            .sized(1.4F, 2.7F)       // 碰撞箱：宽 × 高
 *            .clientTrackingRange(10) // 客户端同步半径（区块）
 *            .build(ModEntityIds.SILVER_GOLEM)
 *    );
 *
 * 3) 在 initialize() 中注册实体属性（LivingEntity 子类必须有，否则无法生成/召唤）：
 *    FabricDefaultAttributeRegistry.register(SILVER_GOLEM, SilverGolemEntity.createAttributes());
 *
 * 4) 在 registerClientRenderers() 中注册客户端渲染器（由 SilverCraft.onInitializeClient 调用）：
 *    EntityRendererRegistry.register(SILVER_GOLEM, SilverGolemRenderer::new);
 *
 * 提示：若需自然生成，可在此调用 FabricDefaultAttributeRegistry 后，
 * 用 BiomeModifications.addSpawn 注入原版群系，或在 ModBiomes 的
 * 刷怪设置中 addSpawn 后把该群系加入对应维度。
 */
public class ModEntities {

    /** 通用实体注册：与 ModItems.register 风格一致 */
    public static <T extends Entity> EntityType<T> register(ResourceKey<EntityType<?>> key, EntityType.Builder<T> builder) {
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
    }

    /** 属性注册辅助：MobCategory 生物的默认属性挂载 */
    public static void registerAttributes(EntityType<? extends net.minecraft.world.entity.LivingEntity> type,
                                          AttributeSupplier.Builder attributes) {
        FabricDefaultAttributeRegistry.register(type, attributes);
    }

    public static void initialize() {
        // 【示例】
        // FabricDefaultAttributeRegistry.register(SILVER_GOLEM, SilverGolemEntity.createAttributes());
    }

    /** 客户端渲染器注册（由 SilverCraft.onInitializeClient 调用） */
    @Environment(EnvType.CLIENT)
    public static void registerClientRenderers() {
        // 【示例】
        // EntityRendererRegistry.register(ModEntities.SILVER_GOLEM, SilverGolemRenderer::new);
        // EntityRendererRegistry.register(ModEntities.SILVER_WISP, SilverWispRenderer::new);
    }
}
