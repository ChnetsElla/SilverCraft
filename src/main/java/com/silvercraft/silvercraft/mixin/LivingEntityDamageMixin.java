package com.silvercraft.silvercraft.mixin;

import com.silvercraft.silvercraft.ModParticles;
import com.silvercraft.silvercraft.ModSounds;
import com.silvercraft.silvercraft.ModToolMaterials;
import com.silvercraft.silvercraft.SilverRepelHandler;
import com.silvercraft.silvercraft.SoulCapturingMirrorItem;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel; 
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class LivingEntityDamageMixin {
        // 【1. 银具额外伤害】：拦截 hurtServer 方法
    @ModifyVariable(
        method = "hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z", 
        at = @At("HEAD"), 
        argsOnly = true, 
        ordinal = 0
    )
    private float modifyIncomingDamage(float amount, ServerLevel level, DamageSource source) {
        // 如果目标（this）是亡灵
        if (((LivingEntity)(Object)this).getType().builtInRegistryHolder().is(EntityTypeTags.UNDEAD)) {
            // 且攻击者是玩家
            if (source.getEntity() instanceof Player player) {
                // 且主手拿着银具（摄魂镜不造成银蚀伤害）
                if (player.getMainHandItem().is(ModToolMaterials.SILVER_TOOLS_AND_WEAPONS)
                        && !(player.getMainHandItem().getItem() instanceof SoulCapturingMirrorItem)) {
                    // 【核心】：额外增加 7 点伤害
                    return amount + ModToolMaterials.SILVER_TOOLS_AND_WEAPONS_ADD_ATTACHS; 
                }
            }
        }
        return amount;
    }

    // 【银蚀特效】：挂在 hurtServer 入口（HEAD）而非 actuallyHurt——
    // 满级抗性会把伤害清零并令 hurtServer 提前返回，actuallyHurt 根本不会执行，
    // 因此特效（嘶嘶声、烟雾、火焰粒子）必须放在伤害流程之前，才能无视抗性触发。
    @Inject(
        method = "hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z",
        at = @At("HEAD")
    )
    private void silvercraft$silverErosionEffects(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!((Object) this instanceof Mob mob)) return;
        if (!mob.getType().builtInRegistryHolder().is(EntityTypeTags.UNDEAD)) return;
        if (!(source.getEntity() instanceof Player player)) return;
        ItemStack weapon = player.getMainHandItem();
        if (!weapon.is(ModToolMaterials.SILVER_TOOLS_AND_WEAPONS)) return;
        if (weapon.getItem() instanceof SoulCapturingMirrorItem) return; // 摄魂镜无银蚀特效

        // 播放嘶嘶声
        level.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
            ModSounds.SILVER_FIRES,
            SoundSource.PLAYERS,
            0.8f, // 音量
            1.0f  // 音调
        );

        // 2. 在亡灵的身体中心生成烟雾粒子
        double x = mob.getX();
        double y = mob.getY() + mob.getBbHeight() / 2.0;
        double z = mob.getZ();

        // 发送 10 个灰白烟
        level.sendParticles(
            ParticleTypes.CAMPFIRE_COSY_SMOKE,
            x, y, z,
            10,     // 粒子数量
            0.2, 0.2, 0.2, // 随机偏移量
            0.07    // 粒子运动速度
        );

        // 几个白色银焰粒子，增加“灼烧感”
        level.sendParticles(
            ModParticles.SILVER_FLAME,
            x, y, z,
            7,
            0.2, 0.2, 0.2,
            0.02
        );
    }

    // 记录激怒状态
    @Inject(method = "actuallyHurt", at = @At("TAIL"))
    private void onHurt(ServerLevel level, DamageSource source, float amount, CallbackInfo ci) { // 参数加上了 ServerLevel
        if ((Object) this instanceof Mob mob && source.getEntity() instanceof Player player) {
            SilverRepelHandler.recordProvocation(mob, player);
        }
    }
}