package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.BellSession;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 타종 중에는 마우스 이동이 플레이어 시선을 돌리지 않고 당목을 움직이는 입력으로만 쓰이게 한다.
 * (시선을 돌렸다가 되돌리는 방식은 3인칭에서 캐릭터가 덜덜 떨려 보이는 원인이었다.)
 * 짠 의자에서는 짠 화면이 마우스를 받으므로 여기서 할 일이 없다.
 */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$captureLook(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
        if ((Object) this == Minecraft.getInstance().player && dev.newyear.countdown.client.BlackoutPose.mine()) {   // 쓰러져 있는 동안은 고개를 돌릴 수 없다
            ci.cancel();
            return;
        }
        if ((Object) this == Minecraft.getInstance().player) {
            if (dev.newyear.countdown.client.MatchSession.isActive()) {   // 당구: 마우스가 조준과 큐를 움직인다
                dev.newyear.countdown.client.MatchSession.look(cursorDeltaX * 0.15, cursorDeltaY * 0.15);
                ci.cancel();
                return;
            }
            if (dev.newyear.countdown.client.DartsClient.turn((Entity) (Object) this, cursorDeltaX, cursorDeltaY)) {
                ci.cancel();
                return;
            }
        }
        if (BellSession.isActive() && (Object) this == Minecraft.getInstance().player) {
            BellSession.addLook(cursorDeltaX * 0.15);
            ci.cancel();
        }
    }
}
