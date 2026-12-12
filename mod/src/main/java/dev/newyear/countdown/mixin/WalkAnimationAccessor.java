package dev.newyear.countdown.mixin;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 영상 되돌려 보기: 기록한 걷기 동작(다리 흔들림)을 꼭두각시에 그대로 넣는다. */
@Mixin(WalkAnimationState.class)
public interface WalkAnimationAccessor {
    @Accessor("position")
    void newyearcountdown$setPosition(float v);

    @Accessor("speed")
    void newyearcountdown$setSpeed(float v);

    @Accessor("speedOld")
    void newyearcountdown$setSpeedOld(float v);
}
