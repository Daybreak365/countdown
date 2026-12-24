package dev.newyear.countdown.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.newyear.countdown.protect.Zones;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

/** 발사기로 보호 구역에 보트·수레·거치대를 놓지 못한다. */
@Mixin(DispenserBlock.class)
abstract class DispenserZoneMixin {
    @WrapMethod(method = "dispenseFrom")
    private void newyear$dispense(ServerLevel level, BlockState state, BlockPos pos, Operation<Void> original) {
        Zones.dispensing(() -> original.call(level, state, pos));
    }
}
