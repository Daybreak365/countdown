package dev.newyear.countdown.ai.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.newyear.countdown.ai.script.RuntimeItems;
import net.minecraft.world.level.storage.loot.functions.EnchantedCountIncreaseFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 약탈도 바닐라 최고 단계까지만 듣는다. */
@Mixin(EnchantedCountIncreaseFunction.class)
abstract class WishLootingMixin {
    @ModifyExpressionValue(method = "run", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getEnchantmentLevel(Lnet/minecraft/core/Holder;Lnet/minecraft/world/entity/LivingEntity;)I"))
    private int wishai$cap(int level) {
        return Math.min(level, RuntimeItems.MAX_BONUS);
    }
}
