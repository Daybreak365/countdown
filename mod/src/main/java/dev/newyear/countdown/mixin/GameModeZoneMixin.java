package dev.newyear.countdown.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.newyear.countdown.protect.ZoneFlag;
import dev.newyear.countdown.protect.Zones;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** 허락된 사람이 부수고 놓는 동안에는 구역의 변경 막기를 잠시 연다. */
@Mixin(ServerPlayerGameMode.class)
abstract class GameModeZoneMixin {
    @Shadow @Final protected ServerPlayer player;

    @WrapMethod(method = "destroyBlock")
    private boolean newyear$break(BlockPos pos, Operation<Boolean> original) {
        if (!Zones.allows(player, player.level(), pos, ZoneFlag.BREAK)) return false;
        Zones.enter();
        try {
            return original.call(pos);
        } finally {
            Zones.exit();
        }
    }

    @WrapMethod(method = "useItemOn")
    private InteractionResult newyear$use(ServerPlayer p, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
        BlockPos at = hit.getBlockPos();
        boolean open = Zones.allows(p, level, at, ZoneFlag.PLACE) && Zones.allows(p, level, at.relative(hit.getDirection()), ZoneFlag.PLACE);
        if (open) Zones.enter();
        try {
            return Zones.usingItem(p, stack, hand, () -> original.call(p, level, stack, hand, hit));
        } finally {
            if (open) Zones.exit();
        }
    }

    @WrapMethod(method = "useItem")
    private InteractionResult newyear$useItem(ServerPlayer p, Level level, ItemStack stack, InteractionHand hand, Operation<InteractionResult> original) {
        boolean open = Zones.editing(p);
        if (open) Zones.enter();
        try {
            return Zones.usingItem(p, stack, hand, () -> original.call(p, level, stack, hand));
        } finally {
            if (open) Zones.exit();
        }
    }
}
