package com.silvercraft.silvercraft;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;

/**
 * 银具机制回归测试（GameTest）。
 * 运行方式：gradlew runGameTestServer（fabric-api.gametest 已启用）。
 */
public class SilverGameTests {

    /** 银具攻击亡灵：原版 1 点 + 银蚀代价 7 点 = 共 8 点耐久损耗 */
    @GameTest
    public void attackUndeadCostsExtraDurability(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = new ItemStack(ModItems.SILVER_SWORD);
        player.setItemSlot(EquipmentSlot.MAINHAND, sword);

        Mob zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 1, 1, 1);
        player.attack(zombie);

        int expected = 1 + ModToolMaterials.SILVER_TOOLS_AND_WEAPONS_UNDEAD_DURABILITY_COST;
        helper.assertValueEqual(sword.getDamageValue(), expected, "攻击亡灵后的耐久损耗");
        helper.succeed();
    }

    /** 银具攻击非亡灵：仅原版 1 点，不触发银蚀代价 */
    @GameTest
    public void attackNonUndeadHasNoExtraDurability(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = new ItemStack(ModItems.SILVER_SWORD);
        player.setItemSlot(EquipmentSlot.MAINHAND, sword);

        Mob cow = helper.spawnWithNoFreeWill(EntityTypes.COW, 1, 1, 1);
        player.attack(cow);

        helper.assertValueEqual(sword.getDamageValue(), 1, "攻击非亡灵后的耐久损耗");
        helper.succeed();
    }

    /** 银具耐久附魔减免：I/II/III 分别将银蚀代价 7 削减至 5/3/0（III 级归零） */
    @GameTest
    public void unbreakingReducesErosionDurabilityCost(GameTestHelper helper) {
        helper.assertValueEqual(ModToolMaterials.getSilverErosionDurabilityCost(0), 7, "无耐久附魔的银蚀代价");
        helper.assertValueEqual(ModToolMaterials.getSilverErosionDurabilityCost(1), 5, "耐久I的银蚀代价");
        helper.assertValueEqual(ModToolMaterials.getSilverErosionDurabilityCost(2), 3, "耐久II的银蚀代价");
        helper.assertValueEqual(ModToolMaterials.getSilverErosionDurabilityCost(3), 0, "耐久III的银蚀代价");
        helper.assertValueEqual(ModToolMaterials.getSilverErosionDurabilityCost(5), 0, "耐久III以上的银蚀代价");

        // 端到端：耐久III银剑攻击亡灵——银蚀代价归零，只剩常规 1 点（受概率减免，实际 ≤1）
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = new ItemStack(ModItems.SILVER_SWORD);
        sword.enchant(enchantmentHolder(helper, Enchantments.UNBREAKING), 3);
        player.setItemSlot(EquipmentSlot.MAINHAND, sword);

        Mob zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 1, 1, 1);
        player.attack(zombie);
        helper.assertTrue(sword.getDamageValue() <= 1, "耐久III银剑攻击亡灵后耐久损耗应不超过 1，实际 " + sword.getDamageValue());

        helper.succeed();
    }

    // ---------- 亡灵杀手（Smite）机制 ----------

    /** 银具+亡灵杀手V 攻击亡灵：穿全套钻石甲与无甲掉血一致（V 级完全无视护甲） */
    @GameTest
    public void smiteSilverIgnoresUndeadArmor(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = new ItemStack(ModItems.SILVER_SWORD);
        sword.enchant(smiteHolder(helper), 5);
        player.setItemSlot(EquipmentSlot.MAINHAND, sword);

        Mob armored = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 1, 1, 1);
        armored.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        armored.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        armored.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
        armored.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        Mob naked = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 3, 1, 3);

        recoverAttackCooldown(player);
        player.attack(armored);
        recoverAttackCooldown(player);
        player.attack(naked);

        helper.assertValueEqual(armored.getHealth(), naked.getHealth(), "穿甲与无甲僵尸受击后的血量");
        helper.succeed();
    }

    /**
     * 银具+亡灵杀手 与 无附魔银具：攻击亡灵伤害一致（原版亡灵杀手伤害加成被取消）；
     * 普通铁剑+亡灵杀手V：原版伤害加成照常保留。
     * 说明：makeMockPlayer 是匿名 Player 子类，其攻击不计算附魔伤害
     * （ServerPlayer.getEnchantedDamage 才走 EnchantmentHelper.modifyDamage），
     * 因此这里直调该静态方法验证真实玩家链路（银具取消 / 普通武器保留）。
     */
    @GameTest
    public void smiteSilverHasNoVanillaDamageBonus(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Mob zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 1, 1, 1);

        ItemStack smiteSilver = new ItemStack(ModItems.SILVER_SWORD);
        smiteSilver.enchant(smiteHolder(helper), 5);
        ItemStack smiteIron = new ItemStack(Items.IRON_SWORD);
        smiteIron.enchant(smiteHolder(helper), 5);

        // 银具：附魔亡灵杀手后原版伤害加成应被取消（保持 0 基线）
        float silverWithSmite = EnchantmentHelper.modifyDamage(
            helper.getLevel(), smiteSilver, zombie, smiteSilver.getDamageSource(player), 0.0F);
        helper.assertValueEqual(silverWithSmite, 0.0F, "银具亡灵杀手伤害加成（应取消）");

        // 普通铁剑：亡灵杀手V 加成照常（2.5 + 2.5×4 = 12.5）
        float ironWithSmite = EnchantmentHelper.modifyDamage(
            helper.getLevel(), smiteIron, zombie, smiteIron.getDamageSource(player), 0.0F);
        helper.assertValueEqual(ironWithSmite, 12.5F, "铁剑亡灵杀手V 伤害加成（原版保留）");

        helper.succeed();
    }

    /**
     * 锋利（Sharpness）机制：银具攻击亡灵时锋利伤害被取消（银蚀体系中不叠加）；
     * 银具攻击非亡灵、普通武器攻击亡灵均保持原版锋利效果。
     * 与 smite 用例同理，直调 EnchantmentHelper.modifyDamage 验证真实玩家链路。
     */
    @GameTest
    public void sharpnessSilverNoBonusVsUndead(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Mob zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 1, 1, 1);
        Mob cow = helper.spawnWithNoFreeWill(EntityTypes.COW, 3, 1, 3);

        ItemStack sharpSilver = new ItemStack(ModItems.SILVER_SWORD);
        sharpSilver.enchant(enchantmentHolder(helper, Enchantments.SHARPNESS), 5);
        ItemStack sharpIron = new ItemStack(Items.IRON_SWORD);
        sharpIron.enchant(enchantmentHolder(helper, Enchantments.SHARPNESS), 5);

        // 银具 + 锋利V 攻击亡灵：加成取消（保持 0 基线）
        float silverVsUndead = EnchantmentHelper.modifyDamage(
            helper.getLevel(), sharpSilver, zombie, sharpSilver.getDamageSource(player), 0.0F);
        helper.assertValueEqual(silverVsUndead, 0.0F, "银具锋利对亡灵的伤害加成（应取消）");

        // 银具 + 锋利V 攻击非亡灵：原版加成照常（锋利V = 1.0 + 0.5×4 = 3.0）
        float silverVsCow = EnchantmentHelper.modifyDamage(
            helper.getLevel(), sharpSilver, cow, sharpSilver.getDamageSource(player), 0.0F);
        helper.assertValueEqual(silverVsCow, 3.0F, "银具锋利对非亡灵的伤害加成（原版保留）");

        // 普通铁剑 + 锋利V 攻击亡灵：原版加成照常
        float ironVsUndead = EnchantmentHelper.modifyDamage(
            helper.getLevel(), sharpIron, zombie, sharpIron.getDamageSource(player), 0.0F);
        helper.assertValueEqual(ironVsUndead, 3.0F, "铁剑锋利对亡灵的伤害加成（原版保留）");

        helper.succeed();
    }

    // ---------- 辅助 ----------

    private static Holder<Enchantment> enchantmentHolder(GameTestHelper helper, ResourceKey<Enchantment> key) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    private static Holder<Enchantment> smiteHolder(GameTestHelper helper) {
        return enchantmentHolder(helper, Enchantments.SMITE);
    }

    /** 恢复玩家攻击冷却（两次 attack 之间调用，保证伤害计算一致） */
    private static void recoverAttackCooldown(Player player) {
        for (int i = 0; i < 25; i++) {
            player.tick();
        }
    }
}
