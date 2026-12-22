package dev.newyear.countdown.ai.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.newyear.countdown.ai.script.WishBlocks;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 소원이 만든 광물 블록·광석·원목은 캐도 칩 재료가 되지 않는다. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class WishBlockStateMixin {
    @ModifyReturnValue(method = "getDrops", at = @At("RETURN"))
    private List<ItemStack> wishai$drops(List<ItemStack> drops, LootParams.Builder params) {
        return WishBlocks.drops((BlockState) (Object) this, params, drops);
    }
}
