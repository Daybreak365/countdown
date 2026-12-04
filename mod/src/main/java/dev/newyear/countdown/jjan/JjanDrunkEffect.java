package dev.newyear.countdown.jjan;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 짠 취기 단계(기분 좋음·알딸딸·어질어질·만취)를 바닐라 상태 효과로 보여 준다. 한 번에 지금 단계 하나만 붙는다(JjanService.syncEffect).
 * 효과 자체는 아무것도 하지 않는다: 흔들림·멀미·딸꾹질은 원래대로 취기 값이 만든다.
 * 우유·명령어·불사의 토템처럼 밖에서 이 효과를 지우면 술이 깬다(JjanService.effectRemoved).
 */
public final class JjanDrunkEffect extends MobEffect {
    public JjanDrunkEffect(int color) {
        super(MobEffectCategory.NEUTRAL, color);
    }
}
