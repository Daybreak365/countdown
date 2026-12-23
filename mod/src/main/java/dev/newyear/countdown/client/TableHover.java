package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoTableEntity;
import dev.newyear.countdown.casino.TableKind;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 조준점이 가리키는 기계와 그 로컬 자리 (핀볼 · 섯다 · 포켓볼 · 다트 · 볼링이 함께 쓴다). */
record TableHover<T extends CasinoTableEntity>(T be, Vec3 at) {
    static <T extends CasinoTableEntity> TableHover<T> of(TableKind<T> kind) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        T be = kind.tableAt(mc.level, hit.getBlockPos());
        return be == null ? null : new TableHover<>(be, be.local(hit.getLocation()));
    }

    static BlockPos pos() {
        for (TableKind<?> k : List.of(Casino.PINBALL, Casino.SEOTDA, Casino.POOL, Casino.DARTS, Casino.BOWL)) {
            TableHover<?> h = of(k);
            if (h != null) return h.be.getBlockPos();
        }
        return null;
    }
}
