package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.fireworks.FireworksVolume;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** '음악 및 소리': 갈래별 음량 슬라이더 바로 아래에 불꽃놀이 소리·불꽃놀이 음악 슬라이더 한 줄. */
@Mixin(SoundOptionsScreen.class)
public abstract class SoundOptionsScreenMixin extends OptionsSubScreen {
    private SoundOptionsScreenMixin(Screen lastScreen, Options options, Component title) {
        super(lastScreen, options, title);
    }

    @Inject(method = "addOptions", at = @At(value = "INVOKE", ordinal = 0, shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/components/OptionsList;addSmall([Lnet/minecraft/client/OptionInstance;)V"))
    private void newyearcountdown$fireworksVolumes(CallbackInfo ci) {
        if (list != null) list.addSmall(FireworksVolume.soundOption(), FireworksVolume.musicOption());
    }
}
