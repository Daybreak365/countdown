package dev.newyear.countdown.mixin;

import dev.newyear.countdown.protect.Zones;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 몹이 왜 태어났는지 기억한다 (저장하지 않음). 보호 구역이 세상에 들어오기 직전에 이것을 보고 막는다. */
@Mixin(Mob.class)
abstract class MobZoneMixin implements Zones.Born {
    @Unique
    private EntitySpawnReason newyear$reason;

    @Override
    public EntitySpawnReason newyear$reason() {
        return newyear$reason;
    }

    @Override
    public void newyear$born(EntitySpawnReason reason) {
        newyear$reason = reason;
    }

    /** 종류를 거치지 않고 바로 만든 몹 (마을 습격 좀비). */
    @Inject(method = "finalizeSpawn", at = @At("HEAD"))
    private void newyear$remember(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, SpawnGroupData group, CallbackInfoReturnable<SpawnGroupData> cir) {
        if (newyear$reason == null) newyear$reason = reason;
    }
}
