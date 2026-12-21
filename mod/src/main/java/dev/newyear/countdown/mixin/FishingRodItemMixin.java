package dev.newyear.countdown.mixin;

import dev.newyear.countdown.fishing.FloatEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 바닐라 낚싯대가 겨울 낚시의 찌를 던진다. 던지는 빠르기와 소리, 몹을 거는 것은 바닐라 그대로다. */
@Mixin(FishingRodItem.class)
public abstract class FishingRodItemMixin {
    @Redirect(method = "use", at = @At(value = "NEW", target = "(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;II)Lnet/minecraft/world/entity/projectile/FishingHook;"))
    private FishingHook newyearcountdown$cast(Player player, Level level, int luck, int lureSpeed) {
        return FloatEntity.cast(player, level, luck, lureSpeed);
    }
}
