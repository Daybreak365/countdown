package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.fireworks.MusicClient;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 불꽃 쇼의 곡이나 신문지 자리의 노래가 나오는 동안에는 바닐라 배경음악을 멈추고 새로 틀지 않는다. */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {
    @Shadow
    private SoundInstance currentMusic;

    @Shadow
    public abstract void stopPlaying();

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$quietDuringShowMusic(CallbackInfo ci) {
        if (!MusicClient.holdsMusic() && !dev.newyear.countdown.client.NewspaperSeat.holdsMusic()) return;
        if (currentMusic != null) stopPlaying();
        ci.cancel();
    }
}
