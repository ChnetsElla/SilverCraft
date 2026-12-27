package com.silvercraft.silvercraft.mixin;

import com.silvercraft.silvercraft.ModToolMaterials;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public class ItemStackHurtEnemyMixin {
    /**
     * 银具代价：银质工具/武器命中亡灵生物时，在原版武器攻击的耐久消耗（1 点）
     * 之外额外消耗耐久——与"银蚀伤害"（对亡灵 +7 伤害）互为代价。
     * 额外消耗按武器的耐久附魔等级削减（I/II/III 分别 -2/-4/-7，III 级归零），
     * 削减后的剩余消耗依然经 hurtAndBreak 参与原版耐久概率减免。
     * hurtEnemy 仅在攻击真实命中时被调用（无敌帧内的挥击不触发），
     * 与银蚀伤害的触发时机一致。
     *
     * 注意：hurtEnemy 有两个 return 分支（有/无 WEAPON 组件），
     * 必须用 RETURN（注入所有 return）而非 TAIL（只注入最后一个 return）——
     * 银质武器全带 WEAPON 组件，走第一个 return，TAIL 注入点对它们不可达。
     */
    @Inject(
        method = "hurtEnemy(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)Z",
        at = @At("RETURN")
    )
    private void silvercraft$extraUndeadDurabilityCost(LivingEntity target, LivingEntity attacker, CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack)(Object)this;
        if (self.isEmpty()) return;
        if (!self.is(ModToolMaterials.SILVER_TOOLS_AND_WEAPONS)) return;
        if (self.getItem() instanceof com.silvercraft.silvercraft.SoulCapturingMirrorItem) return; // 摄魂镜无银蚀代价
        if (!target.getType().builtInRegistryHolder().is(EntityTypeTags.UNDEAD)) return;

        int cost = ModToolMaterials.getSilverErosionDurabilityCost(unbreakingLevel(self, target));
        if (cost <= 0) return; // 耐久 III：银蚀代价归零，只剩原版消耗

        self.hurtAndBreak(cost, attacker, EquipmentSlot.MAINHAND);
    }

    /** 武器的耐久附魔等级（无附魔/无组件为 0） */
    private static int unbreakingLevel(ItemStack stack, LivingEntity context) {
        ItemEnchantments enchantments = stack.get(DataComponents.ENCHANTMENTS);
        if (enchantments == null) return 0;
        Holder<Enchantment> unbreaking = context.level().registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.UNBREAKING);
        return enchantments.getLevel(unbreaking);
    }
}
