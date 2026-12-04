package dev.newyear.countdown.jjan.mixin;

import dev.newyear.countdown.jjan.JjanService;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 짠 앉은뱅이술(한산소곡주): 다리가 풀린 동안은 Shift 를 눌러도 짠 의자에서 일어나지 못한다.
 * 바닐라는 서버의 Player.rideTick 에서 wantsToStopRiding()(= Shift)이면 내린다. 그 물음에만 "아니"라고 답하므로
 * 사망·텔레포트·접속 종료·테이블 철거처럼 다른 길로 내리는 것은 막지 않는다.
 */
@Mixin(Player.class)
public abstract class JjanLegsMixin {
    @Shadow
    protected abstract boolean wantsToStopRiding();

    @Redirect(method = "rideTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;wantsToStopRiding()Z"))
    private boolean newyearcountdown$legs(Player self) {
        boolean wants = wantsToStopRiding();
        if (wants && JjanService.legsLocked(self)) {
            JjanService.legsNotice(self);
            return false;
        }
        return wants;
    }
}
