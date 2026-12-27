package com.silvercraft.silvercraft;

import com.mojang.serialization.Codec;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.block.Block;


public class ModToolMaterials {

    public static final int SILVER_TOOLS_AND_WEAPONS_ADD_ATTACHS = 7;

    /** 银具代价：每次攻击亡灵生物额外消耗的耐久值（在原版武器攻击消耗 1 点之上） */
    public static final int SILVER_TOOLS_AND_WEAPONS_UNDEAD_DURABILITY_COST = 7;

    /**
     * 银具耐久附魔减免：耐久 I/II/III 分别将银蚀的额外耐久消耗减少 2/4/7 点
     * （III 级时银蚀代价归零，耐久机制与普通 III 级耐久武器完全一致——
     * 只剩原版武器攻击的 1 点消耗，继续走原版耐久概率减免）。
     * 减免后的剩余消耗依然经 hurtAndBreak 参与原版耐久概率减免。
     */
    public static int getSilverErosionDurabilityCost(int unbreakingLevel) {
        if (unbreakingLevel <= 0) return SILVER_TOOLS_AND_WEAPONS_UNDEAD_DURABILITY_COST;
        int reduction = switch (Math.min(3, unbreakingLevel)) {
            case 1 -> 2;
            case 2 -> 4;
            default -> 7; // III 及以上
        };
        return Math.max(0, SILVER_TOOLS_AND_WEAPONS_UNDEAD_DURABILITY_COST - reduction);
    }

    /** 银具附魔亡灵杀手：每级无视亡灵护甲的比例（V 级 = 1.0，完全无视护甲） */
    public static final float SMITE_ARMOR_IGNORE_PER_LEVEL = 0.2F;

    public static final int GROWING_XZ_ACRION = 32;

    public static final int GROWING_Y_ACRION = 16;

    /**
     * 亡灵触发判定系数：附近亡灵的距离 ≤ 其追踪距离 × 此系数时，银具/银甲机制生效。
     * 客户端（发光/粒子）与服务端（放置光源）必须使用同一系数，保证两者同步。
     */
    public static final double UNDEAD_TRIGGER_RANGE_MULTIPLIER = 1.1;

    public static final DataComponentType<String> CUSTOM_TOOLTIP_TOOLS = Registry.register(
        BuiltInRegistries.DATA_COMPONENT_TYPE,
        Identifier.fromNamespaceAndPath("silvercraft", "custom_tooltip"),
        DataComponentType.<String>builder().persistent(Codec.STRING).build()
    );

    // 定义"无法正确采集"的方块标签，决定工具的挖掘等级
    public static final TagKey<Block> INCORRECT_FOR_SILVER_TOOL = TagKey.create(
        Registries.BLOCK, 
        Identifier.fromNamespaceAndPath("silvercraft", "incorrect_for_silver_tool"));

    // 修复物品标签（铁砧修复用）
     public static final TagKey<Item> REPAIRS_SILVER_TOOL = TagKey.create(
        Registries.ITEM,
        Identifier.fromNamespaceAndPath("silvercraft", "repairs_silver_tool")
    );

    public static final TagKey<Item> SILVER_ARMORS = TagKey.create(
        Registries.ITEM, 
        Identifier.fromNamespaceAndPath("silvercraft", "silver_armors")
    );

    public static final TagKey<Item> SILVER_TOOLS_AND_WEAPONS = TagKey.create(
        Registries.ITEM, 
        Identifier.fromNamespaceAndPath("silvercraft", "silver_tools_and_weapons")
    );

    public static final ToolMaterial SILVER = new ToolMaterial(
        ModToolMaterials.INCORRECT_FOR_SILVER_TOOL,// 无法采集的方块标签
        167,                                // 耐久度（参考：铁为250）
        14,                                     // 挖掘速度（参考：铁为6.0）
        1.0f,                     //攻击力加成
        24,                        //附魔能力
        ModToolMaterials.REPAIRS_SILVER_TOOL         //修复物品标签
    );

    @Environment(EnvType.CLIENT)
    public static void registerClientTooltips() {
        ItemTooltipCallback.EVENT.register((stack, context, tooltipType, lines) -> {
            // 如果物品属于银质工具/武器标签（摄魂镜不显示银蚀伤害提示）
            if (stack.is(SILVER_TOOLS_AND_WEAPONS)
                    && !(stack.getItem() instanceof SoulCapturingMirrorItem)) {
                // 动态读取常量，并添加灰色提示
                lines.add(Component.translatable(" %s tooltip.silvercraft.silver_erosion".formatted(SILVER_TOOLS_AND_WEAPONS_ADD_ATTACHS))
                    .withStyle(ChatFormatting.DARK_GREEN));
            }
        });
    }
}

