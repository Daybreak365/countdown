package dev.newyear.countdown.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.newyear.countdown.client.ChipPouchWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 가방 아래의 칩 보관함은 창 밖이 아니다: 물건을 끌다가 그 위에서 놓아도 땅에 버리지 않는다. */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class AbstractRecipeBookScreenMixin {
    @ModifyReturnValue(method = "hasClickedOutside", at = @At("RETURN"))
    private boolean newyearcountdown$pouchIsInside(boolean outside, double mx, double my, int xo, int yo) {
        return outside && !ChipPouchWidget.over((Screen) (Object) this, mx, my);
    }
}
