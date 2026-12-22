package dev.newyear.countdown.mixin;

import dev.newyear.countdown.protect.Zones;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 폭발은 보호 구역의 블록을 건드리지 않는다. */
@Mixin(ServerExplosion.class)
abstract class ServerExplosionZoneMixin {
    @Shadow @Final private ServerLevel level;

    @Inject(method = "calculateExplodedPositions", at = @At("RETURN"), cancellable = true)
    private void newyear$spare(CallbackInfoReturnable<List<BlockPos>> cir) {
        List<BlockPos> l = cir.getReturnValue();
        if (l.stream().noneMatch(p -> Zones.frozen(level, p))) return;
        List<BlockPos> keep = new ArrayList<>(l);
        keep.removeIf(p -> Zones.frozen(level, p));
        cir.setReturnValue(keep);
    }
}
