package dev.newyear.countdown.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalLongRef;
import java.util.Iterator;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.TicketStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 만료된 청크 티켓을 치울 때, 같은 청크에 더 가깝거나 같은 단계의 티켓이 남아 있으면 청크의 단계는 그대로다.
 * 바닐라는 그래도 이웃 청크까지 다시 계산해 같은 값을 얻는다 (서버 틱의 대부분). 단계가 바뀔 때만 알린다.
 */
@Mixin(TicketStorage.class)
public abstract class TicketStorageMixin {
    /** 이 청크에서 치운 티켓 중 가장 낮은 단계를 적어 둔다. 남은 단계가 그보다 높지 않으면 치우기 전과 단계가 같다. */
    @WrapOperation(method = "removeTicketIf", require = 0, at = @At(value = "INVOKE", target = "Ljava/util/Iterator;remove()V"))
    private void newyearcountdown$noteRemoved(Iterator<Ticket> it, Operation<Void> original, @Local Ticket ticket, @Local long chunk,
                                              @Share("any") LocalBooleanRef any, @Share("chunk") LocalLongRef at, @Share("lowest") LocalIntRef lowest) {
        original.call(it);
        int level = ticket.getTicketLevel();
        lowest.set(any.get() && at.get() == chunk ? Math.min(lowest.get(), level) : level);
        at.set(chunk);
        any.set(true);
    }

    @WrapOperation(method = "removeTicketIf", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/TicketStorage$ChunkUpdated;update(JIZ)V"))
    private void newyearcountdown$onlyChanged(TicketStorage.ChunkUpdated listener, long chunk, int level, boolean onlyDecreased, Operation<Void> original,
                                              @Share("any") LocalBooleanRef any, @Share("chunk") LocalLongRef at, @Share("lowest") LocalIntRef lowest) {
        if (!any.get() || at.get() != chunk || level > lowest.get()) original.call(listener, chunk, level, onlyDecreased);
    }
}
