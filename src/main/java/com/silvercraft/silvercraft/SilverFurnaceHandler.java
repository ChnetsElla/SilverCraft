package com.silvercraft.silvercraft;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 秽银烧炼机制：
 *
 * 用兰炭烧炼秽银类物品 —— 正常提纯（产出银）。
 * 用其他燃料烧炼秽银类物品 —— 熔炉照常燃烧、燃料照常消耗，
 * 但产物依然是输入的那种秽银品类（白烧一场）。
 *
 * 由于 canBurn/burn 是静态方法、只能拿到槽位列表，无法直接得知
 * "本炉次用什么点燃"，因此在点燃入口 consumeFuel（燃料被消耗前）
 * 记录"本次点燃是否为兰炭"，燃料耗尽后据此回溯判断。
 */
public final class SilverFurnaceHandler {
    // 秽银类物品标签
    public static final TagKey<Item> IMPURE_SILVER_TAG = TagKey.create(
        Registries.ITEM,
        Identifier.fromNamespaceAndPath("silvercraft", "impure_silver_items")
    );

    /**
     * 记录每次点燃所用的燃料是否为兰炭。
     * 键为熔炉的物品列表实例（同一熔炉终身为同一实例，烧炼全程稳定），
     * 用弱引用持有防止熔炉被移除后泄漏，写入时顺带清理失效条目。
     */
    private static final Map<WeakReference<NonNullList<ItemStack>>, Boolean> IGNITED_WITH_BLUE = new HashMap<>();

    // ---------- 判定 ----------

    /**
     * 本次烧炼是否应将产物替换为输入的秽银本身。
     * 燃料槽有燃料时按当前燃料判断；燃料耗尽（如最后一块燃料已被烧掉）
     * 则按点燃本炉次的燃料记录判断，防止"放1块煤白嫖提纯"的漏洞。
     * canBurn 与 burn 在同一 tick 内先后调用且其间物品列表不变，
     * 二者据此函数必然得到一致结论，不会出现产物与容量检查错位。
     */
    public static boolean shouldSubstitute(NonNullList<ItemStack> items) {
        if (items.size() < 3) return false;
        ItemStack ingredient = items.get(0);
        if (!ingredient.is(IMPURE_SILVER_TAG)) return false;

        ItemStack fuel = items.get(1);
        if (!fuel.isEmpty()) {
            return !fuel.is(ModItems.BLUE_CHARCOAL);
        }
        // 燃料已耗尽：按点燃该炉次的燃料判断（无记录时按兰炭宽容处理，避免误判白烧）
        return !ignitedWithBlue(items);
    }

    // ---------- 点燃记录（由 Mixin 在 consumeFuel 头部调用） ----------

    /** 燃料消耗前记录：本次点燃是否使用兰炭 */
    public static void recordIgnition(NonNullList<ItemStack> items, ItemStack fuel) {
        IGNITED_WITH_BLUE.entrySet().removeIf(
            e -> e.getKey().get() == null || e.getKey().get() == items);
        IGNITED_WITH_BLUE.put(new WeakReference<>(items), fuel.is(ModItems.BLUE_CHARCOAL));
    }

    private static boolean ignitedWithBlue(NonNullList<ItemStack> items) {
        for (Map.Entry<WeakReference<NonNullList<ItemStack>>, Boolean> e : IGNITED_WITH_BLUE.entrySet()) {
            if (e.getKey().get() == items) return e.getValue();
        }
        return false;
    }

    // ---------- canBurn / burn 替换逻辑 ----------

    /**
     * canBurn 替换判定：把"结果槽能否容纳产物"的检查对象
     * 从配方产物换成输入的秽银本身（1 个，与正常配方产量一致）。
     */
    public static boolean canBurnSubstituted(NonNullList<ItemStack> items, int maxStackSize) {
        ItemStack effective = items.get(0).copyWithCount(1);
        ItemStack resultSlot = items.get(2);
        if (resultSlot.isEmpty()) {
            return true;
        }
        if (!ItemStack.isSameItemSameComponents(resultSlot, effective)) {
            return false;
        }
        int resultCount = resultSlot.getCount() + effective.count();
        int maxResultCount = Math.min(maxStackSize, effective.getMaxStackSize());
        return resultCount <= maxResultCount;
    }

    /**
     * burn 替换：产出与输入同种的秽银（1 个），输入照常消耗 1 个。
     * 与原版 burn 语义一致（含结果槽堆叠）。
     */
    public static void burnSubstituted(NonNullList<ItemStack> items, ItemStack ingredient) {
        ItemStack effective = ingredient.copyWithCount(1);
        ItemStack resultSlot = items.get(2);
        if (resultSlot.isEmpty()) {
            items.set(2, effective);
        } else {
            resultSlot.grow(1);
        }
        ingredient.shrink(1);
    }

    // ---------- 白烧经验抑制 ----------

    /**
     * setRecipeUsed 在每次烧炼完成后被调用、用于累计烧炼经验。
     * 结果槽只能由 burn 写入（玩家与漏斗均无法放入），
     * 因此调用时结果槽里是秽银物品，必然意味着刚完成的是一次白烧，
     * 此时跳过计数即可修复"白烧增加经验"的问题。
     */
    public static boolean isWhiteBurnResult(NonNullList<ItemStack> items) {
        return items.size() >= 3 && items.get(2).is(IMPURE_SILVER_TAG);
    }

    private SilverFurnaceHandler() {}
}
