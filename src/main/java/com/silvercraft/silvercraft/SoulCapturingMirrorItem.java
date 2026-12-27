package com.silvercraft.silvercraft;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;

/**
 * 摄魂镜：右键亡灵生物后，将其临时变成玩家的随从（自 1.21.11 移植到 26.3 映射）。
 */
public class SoulCapturingMirrorItem extends Item {
    public SoulCapturingMirrorItem(Item.Properties settings) {
        super(settings);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity entity, InteractionHand hand) {
        // 无论成败都播挥手动画（与右键亡灵一致的手部动作）
        player.swing(hand, SwingAnimation.DEFAULT, false);
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return entity instanceof Mob && entity.getType().builtInRegistryHolder().is(EntityTypeTags.UNDEAD)
                    ? InteractionResult.SUCCESS
                    : InteractionResult.PASS;
        }

        if (!(entity instanceof Mob mob) || !entity.getType().builtInRegistryHolder().is(EntityTypeTags.UNDEAD)) {
            serverPlayer.sendSystemMessage(
                    Component.translatable("message.silvercraft.soul_mirror.not_undead"), true);
            return InteractionResult.FAIL;
        }

        SoulCapturingHandler.capture(serverPlayer, mob);
        // 26.3：对玩家物品扣耐久走 hurtAndBreak(int, LivingEntity, InteractionHand)
        stack.hurtAndBreak(5, player, hand);
        return InteractionResult.SUCCESS_SERVER;
    }

    /** 空气右键也播挥手动画（原版对空使用物品不挥手） */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.swing(hand, SwingAnimation.DEFAULT, false);
        return InteractionResult.PASS;
    }
}
