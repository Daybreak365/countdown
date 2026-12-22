package dev.newyear.countdown.ai.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.newyear.countdown.ai.script.RuntimeItems;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 행운은 바닐라 최고 단계까지만 듣는다: 소원으로 받은 행운 255 곡괭이가 광석 하나에서 백 개를 캐지 못하게. */
@Mixin(ApplyBonusCount.class)
abstract class WishFortuneMixin {
    @ModifyExpressionValue(method = "run", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getItemEnchantmentLevel(Lnet/minecraft/core/Holder;Lnet/minecraft/world/item/ItemInstance;)I"))
    private int wishai$cap(int level) {
        return Math.min(level, RuntimeItems.MAX_BONUS);
    }
}
