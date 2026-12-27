package com.silvercraft.silvercraft.mixin;

import com.silvercraft.silvercraft.ModToolMaterials;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import org.apache.commons.lang3.mutable.MutableFloat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Enchantment.class)
public class EnchantmentMixin {
    /**
     * 银具伤害附魔重构（攻击亡灵目标时）：
     * - 亡灵杀手：不再提供原版伤害加成（银蚀伤害体系已由 LivingEntityDamageMixin 提供），
     *   改由 CombatRulesMixin 按附魔等级无视亡灵护甲（每级 20%，V 级完全无视）。
     * - 锋利：银蚀效果中不叠加锋利伤害（对亡灵无效）；对非亡灵目标锋利照常生效。
     * 普通武器上的这两项附魔均不受影响。
     */
    @Inject(
        method = "modifyDamage(Lnet/minecraft/server/level/ServerLevel;ILnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lorg/apache/commons/lang3/mutable/MutableFloat;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void silvercraft$noDamageEnchantBonusOnSilverVsUndead(ServerLevel level, int amplifier, ItemStack stack, Entity victim,
                                                        DamageSource source, MutableFloat result, CallbackInfo ci) {
        if (victim.getType().builtInRegistryHolder().is(EntityTypeTags.UNDEAD)
            && stack.is(ModToolMaterials.SILVER_TOOLS_AND_WEAPONS)
            && !(stack.getItem() instanceof com.silvercraft.silvercraft.SoulCapturingMirrorItem)) {
            Enchantment self = (Enchantment)(Object)this;
            var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            Enchantment smite = enchantments.getOrThrow(Enchantments.SMITE).value();
            Enchantment sharpness = enchantments.getOrThrow(Enchantments.SHARPNESS).value();
            if (self == smite || self == sharpness) {
                // 取消原版伤害加成（不修改 result）
                ci.cancel();
            }
        }
    }
}
