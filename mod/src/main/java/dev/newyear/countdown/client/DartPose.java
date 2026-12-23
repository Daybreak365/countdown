package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.DartsBlockEntity;
import dev.newyear.countdown.casino.DartsRules;
import dev.newyear.countdown.casino.DartsTable;
import dev.newyear.countdown.casino.MatchTableEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 다트 던지는 몸짓: 다트를 눈앞에 들고, 겨누면 뺨 옆으로 당겼다가, 팔을 앞으로 쭉 뻗어 던진다. 왼손은 남은 다트를 쥔다. */
final class DartPose {
    /** 몸을 기준으로 한 손의 자리 (오른쪽, 위, 앞). */
    private static final double[] READY = {0.20, 1.36, 0.36}, DRAWN = {0.17, 1.53, 0.17}, THROWN = {0.09, 1.52, 0.62}, LEFT = {-0.15, 1.00, 0.30};
    /** 팔을 뻗는 틱, 뻗은 채로 있는 틱, 다시 드는 틱. */
    static final double SNAP = 1.6, REST = 7, BACK = 13;

    private DartPose() {}

    /** 던지는 자리에 서서 다트를 쥐고 있는 사람인지. */
    static boolean ready(DartsBlockEntity be, Player p) {
        return (be.phase == DartsBlockEntity.THROW || be.phase == DartsBlockEntity.FLY) && be.myTurn(p.getUUID()) && DartsTable.behindLine(be.local(p.position()));
    }

    /** 겨눈 정도 0 ~ 1. */
    static double drawn(DartsBlockEntity be, double time) {
        return be.aimAt == MatchTableEntity.NEVER ? 0 : MatchTables.smooth((time - be.aimAt) / 7);
    }

    /** 던진 뒤의 동작 0 ~ 1 (1 = 다 뻗음). */
    static double thrown(DartsBlockEntity be, double time) {
        double t = time - be.throwAt;
        if (be.throwAt == MatchTableEntity.NEVER || t < 0 || t > BACK) return 0;
        return t < SNAP ? Math.pow(t / SNAP, 0.7) : t < REST ? 1 : 1 - MatchTables.smooth((t - REST) / (BACK - REST));
    }

    /** 오른손의 자리 (몸 기준). */
    static double[] hand(DartsBlockEntity be, double time) {
        double t = time - be.throwAt, out = thrown(be, time), k = drawn(be, time);
        double[] from = t >= 0 && t < SNAP ? DRAWN : READY, r = new double[3];
        for (int i = 0; i < 3; i++) {
            double base = from[i] + (DRAWN[i] - from[i]) * k;
            r[i] = base + (THROWN[i] - base) * out;
        }
        // 겨누는 동안 다트 끝을 앞뒤로 살짝 고른다
        r[2] += k * (1 - out) * 0.012 * Math.sin(time * 0.35);
        return r;
    }

    /** 오른손에 다트가 있는지 (던진 뒤 다음 것을 옮겨 쥐기 전에는 비어 있다). */
    static boolean loaded(DartsBlockEntity be, double time) {
        return be.phase == DartsBlockEntity.THROW && (be.throwAt == MatchTableEntity.NEVER || time - be.throwAt > REST + 2);
    }

    /** 왼손에 남은 다트 수. */
    static int spare(DartsBlockEntity be, double time) {
        return Math.max(0, DartsRules.DARTS - be.darts.size() - (be.phase == DartsBlockEntity.FLY ? 1 : 0) - (loaded(be, time) ? 1 : 0));
    }

    static void extract(Player p, AvatarRenderState st) {
        DartsBlockEntity be = MatchTables.of(p.getUUID(), DartsBlockEntity.class);
        if (be != null && ready(be, p)) MatchTables.emptyHands(st);
    }

    static void apply(HumanoidModel<?> model, Player p, AvatarRenderState st) {
        DartsBlockEntity be = MatchTables.of(p.getUUID(), DartsBlockEntity.class);
        if (be == null) return;
        double time = MatchTables.time();
        if (be.phase == MatchTableEntity.OVER) {
            boolean any = be.seats.stream().anyMatch(s -> s.won);
            if (any && be.local(p.position()).length() < 7) MatchTables.ending(model, be.seat(p.getUUID()).won, time - be.overAt, true);
            return;
        }
        if (!ready(be, p)) return;
        // 던지는 발(오른발)을 앞에 두고 몸을 조금 기울인다
        float k = (float) Math.max(drawn(be, time), thrown(be, time));
        model.rightLeg.xRot -= 0.20f;
        model.leftLeg.xRot += 0.16f;
        double[] h = hand(be, time);
        MatchTables.arm(model.rightArm, ArmIk.solve(new double[]{-5, 2, 0}, ArmIk.px(h[0], h[1], h[2]), new double[]{-0.35, 1, -0.55}, -1), 1);
        MatchTables.arm(model.leftArm, ArmIk.solve(new double[]{5, 2, 0}, ArmIk.px(LEFT[0], LEFT[1], LEFT[2]), new double[]{0.6, 1, 0.5}, 1), 1);
        model.head.zRot += 0.06f * k;
    }

    /** 두 손의 월드 자리: {오른손, 왼손}. */
    static Vec3[] hands(DartsBlockEntity be, Player p, double time) {
        Vec3 feet = MatchTables.feet(p);
        float yaw = MatchTables.bodyYaw(p);
        double[] h = hand(be, time);
        return new Vec3[]{MatchTables.world(feet, yaw, h[0], h[1], h[2]), MatchTables.world(feet, yaw, LEFT[0], LEFT[1], LEFT[2])};
    }
}
