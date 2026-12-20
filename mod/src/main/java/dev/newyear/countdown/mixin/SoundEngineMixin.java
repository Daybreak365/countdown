package dev.newyear.countdown.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.newyear.countdown.client.fireworks.FireworksVolume;
import net.minecraft.client.Options;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 불꽃 소리는 '음악 및 소리'의 불꽃놀이 소리·불꽃놀이 음악 음량을 따른다: 원래 갈래(주변 환경·플레이어·음반)의 음량 대신 그 값을 곱한다.
 * 틀 때(play)와 틱·음량 새로 고침(calculateVolume(SoundInstance)) 모두 같은 계산을 지나므로 둘 다 감싼다.
 * 소리 크기만 바꾸고 들리는 거리(감쇠 거리)는 그대로 둔다.
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    @Shadow
    @Final
    private Options options;

    @WrapOperation(method = {"play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;",
            "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundEngine;calculateVolume(FLnet/minecraft/sounds/SoundSource;)F"))
    private float newyearcountdown$fireworksVolume(SoundEngine engine, float volume, SoundSource source, Operation<Float> original,
                                                   @Local(argsOnly = true) SoundInstance sound) {
        float own = FireworksVolume.of(sound);
        if (own < 0) return original.call(engine, volume, source);
        return Mth.clamp(volume, 0f, 1f) * Mth.clamp(options.getFinalSoundSourceVolume(SoundSource.MASTER), 0f, 1f) * own;
    }
}
