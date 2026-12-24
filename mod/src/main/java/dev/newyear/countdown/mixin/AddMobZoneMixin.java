package dev.newyear.countdown.mixin;

import dev.newyear.countdown.protect.Zones;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 저절로 생긴 몹이 세상에 들어오는 마지막 문: 스포너·습격·순찰·구조물처럼 자리 고르기를 건너뛰는 길까지 막는다. */
@Mixin({ServerLevel.class, WorldGenRegion.class})
abstract class AddMobZoneMixin {
    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void newyear$guardSpawn(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Zones.Born b && Zones.blocksSpawn(((ServerLevelAccessor) this).getLevel(), entity.blockPosition(), b.newyear$reason())) cir.setReturnValue(false);
        else if ((Object) this instanceof ServerLevel l && Zones.refusesPlaced(l, entity)) {
            ItemStack back = Zones.isDispensing() ? entity.getPickResult() : null;
            if (back != null && !back.isEmpty()) entity.spawnAtLocation(l, back.copyWithCount(1));
            cir.setReturnValue(false);
        }
    }
}
