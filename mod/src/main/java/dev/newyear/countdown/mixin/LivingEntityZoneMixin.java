package dev.newyear.countdown.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.newyear.countdown.protect.Zones;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

/** 밖에서 타고 온 보트·수레를 보호 구역 안에 버려 두지 못한다. */
@Mixin(LivingEntity.class)
abstract class LivingEntityZoneMixin {
    @WrapMethod(method = "stopRiding")
    private void newyear$leave(Operation<Void> original) {
        Entity vehicle = ((LivingEntity) (Object) this).getVehicle();
        original.call();
        if (vehicle != null && (Object) this instanceof ServerPlayer p && p.getVehicle() != vehicle) Zones.left(p, vehicle);
    }
}
