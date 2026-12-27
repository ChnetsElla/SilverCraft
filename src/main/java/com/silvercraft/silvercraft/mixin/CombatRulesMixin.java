package com.silvercraft.silvercraft.mixin;

import com.silvercraft.silvercraft.ModToolMaterials;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(CombatRules.class)
public class CombatRulesMixin {
    /**
     * 银具亡灵杀手护甲穿透：银质工具/武器附魔亡灵杀手攻击亡灵生物时，
     * 按附魔等级无视其护甲的减伤（每级 20%，V 级完全无视护甲）。
     * 与原版 BYPASSES_ARMOR 不同：护甲的耐久损耗（hurtArmor）仍正常发生，
     * 只削减参与减伤公式计算的护甲值。
     */
    @ModifyVariable(
        method = "getDamageAfterAbsorb(Lnet/minecraft/world/entity/LivingEntity;FLnet/minecraft/world/damagesource/DamageSource;FF)F",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 1 // 第 2 个 float 参数：armor（victim, damage, source, armor, toughness）
    )
    private static float silvercraft$smitePiercesUndeadArmor(float armor, LivingEntity victim, float damage, DamageSource source) {
        if (armor <= 0.0F) return armor;
        if (!victim.getType().builtInRegistryHolder().is(EntityTypeTags.UNDEAD)) return armor;
        if (!(source.getEntity() instanceof Player player)) return armor;

        ItemStack weapon = player.getMainHandItem();
        if (!weapon.is(ModToolMaterials.SILVER_TOOLS_AND_WEAPONS)) return armor;
        if (weapon.getItem() instanceof com.silvercraft.silvercraft.SoulCapturingMirrorItem) return armor; // 摄魂镜不穿透护甲

        return pierceArmor(victim, weapon, armor);
    }

    /** 按武器亡灵杀手等级削减护甲参与值 */
    private static float pierceArmor(LivingEntity victim, ItemStack weapon, float armor) {
        ItemEnchantments enchantments = weapon.get(DataComponents.ENCHANTMENTS);
        if (enchantments == null) return armor;

        Holder<Enchantment> smite = victim.level().registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.SMITE);
        int level = enchantments.getLevel(smite);
        if (level <= 0) return armor;

        float ignore = Math.min(1.0F, level * ModToolMaterials.SMITE_ARMOR_IGNORE_PER_LEVEL);
        return armor * (1.0F - ignore);
    }
}
