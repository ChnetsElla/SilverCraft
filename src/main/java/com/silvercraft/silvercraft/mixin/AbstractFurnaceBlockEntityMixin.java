package com.silvercraft.silvercraft.mixin;

import com.silvercraft.silvercraft.SilverFurnaceHandler;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractFurnaceBlockEntity.class)
public class AbstractFurnaceBlockEntityMixin {

    @Shadow
    protected NonNullList<ItemStack> items;

    /**
     * 机制：用非兰炭燃料烧炼秽银类——熔炉照常燃烧、燃料照常消耗，
     * 但产物依然是输入的那种秽银品类（白烧一场）；兰炭则正常提纯。
     * canBurn 与 burn 在同一 tick 内先后调用且物品列表不变，
     * 两者使用同一判定函数，结论必然一致。
     */
    @Inject(
        method = "canBurn(Lnet/minecraft/core/NonNullList;ILnet/minecraft/world/item/ItemStack;)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void silvercraft$substituteCanBurn(
            NonNullList<ItemStack> items,
            int maxStackSize,
            ItemStack burnResult,
            CallbackInfoReturnable<Boolean> cir) {
        if (SilverFurnaceHandler.shouldSubstitute(items)) {
            // 容量检查按“输入同种秽银为产物”进行
            cir.setReturnValue(SilverFurnaceHandler.canBurnSubstituted(items, maxStackSize));
        }
    }

    @Inject(
        method = "burn(Lnet/minecraft/core/NonNullList;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void silvercraft$substituteBurn(
            NonNullList<ItemStack> items,
            ItemStack ingredient,
            ItemStack result,
            CallbackInfo ci) {
        if (SilverFurnaceHandler.shouldSubstitute(items)) {
            // 产出与输入相同的秽银，输入照常消耗
            SilverFurnaceHandler.burnSubstituted(items, ingredient);
            ci.cancel();
        }
    }

    /**
     * consumeFuel 仅在点燃时被调用（此时燃料尚未消耗），
     * 在此记录“本炉次是否以兰炭点燃”，供燃料耗尽后回溯判定。
     */
    @Inject(
        method = "consumeFuel(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/NonNullList;Lnet/minecraft/world/item/ItemStack;)V",
        at = @At("HEAD")
    )
    private static void silvercraft$recordIgnitionFuel(
            ServerLevel level,
            BlockPos pos,
            NonNullList<ItemStack> items,
            ItemStack fuel,
            CallbackInfo ci) {
        SilverFurnaceHandler.recordIgnition(items, fuel);
    }

    /**
     * 白烧不累计烧炼经验：烧炼完成后 setRecipeUsed 会累计配方使用数
     * （取出产物时按计数发放经验）。白烧刚结束时结果槽必为秽银产物
     * （结果槽只能由 burn 写入），此时跳过计数，白烧便不再产生经验。
     */
    @Inject(
        method = "setRecipeUsed(Lnet/minecraft/world/item/crafting/RecipeHolder;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void silvercraft$skipWhiteBurnExperience(RecipeHolder<?> recipeUsed, CallbackInfo ci) {
        if (SilverFurnaceHandler.isWhiteBurnResult(this.items)) {
            ci.cancel();
        }
    }
}
