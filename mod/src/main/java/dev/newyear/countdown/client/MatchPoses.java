package dev.newyear.countdown.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.player.Player;

/** 믹스인이 부르는 곳: 포켓볼·다트·볼링의 몸짓, 클릭 가져가기. */
public final class MatchPoses {
    private MatchPoses() {}

    public static void apply(HumanoidModel<?> model, Player p, AvatarRenderState st) {
        PoolPose.apply(model, p, st);
        DartPose.apply(model, p, st);
        BowlPose.apply(model, p, st);
    }

    public static void extract(Player p, AvatarRenderState st) {
        PoolPose.extract(p, st);
        DartPose.extract(p, st);
        BowlPose.extract(p, st);
    }

    public static boolean armOnly(int entityId) {
        return PoolPose.armOnly(entityId);
    }

    public static boolean captures() {
        return MatchSession.isActive() || DartsClient.captures();
    }
}
