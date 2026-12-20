package dev.newyear.countdown.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.PhantomSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 팬텀 없음: 잠을 안 자도 팬텀이 생기지 않는다. 이미 있던 팬텀은 NoPhantoms 가 치운다. */
@Mixin(PhantomSpawner.class)
public abstract class PhantomSpawnerMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$noPhantoms(ServerLevel level, boolean spawnEnemies, CallbackInfo ci) {
        ci.cancel();
    }
}
