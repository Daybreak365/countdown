package dev.newyear.countdown.ai.mixin;

import dev.newyear.countdown.ai.script.WishValue;
import java.util.function.Consumer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** 소원이 부른 몹(철 골렘·좀비 피글린…)은 칩 재료를 떨어뜨리지 않는다. */
@Mixin(LivingEntity.class)
abstract class WishMobLootMixin {
    @ModifyVariable(method = "dropFromLootTable(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;ZLnet/minecraft/resources/ResourceKey;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"), argsOnly = true)
    private Consumer<ItemStack> wishai$loot(Consumer<ItemStack> out) {
        if (!((LivingEntity) (Object) this).entityTags().contains("wishai")) return out;
        return s -> { if (WishValue.of(s) <= 0) out.accept(s); };
    }
}
