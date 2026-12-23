package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.BowlBlockEntity;
import dev.newyear.countdown.casino.BowlRules;
import dev.newyear.countdown.casino.BowlSim;
import dev.newyear.countdown.casino.BowlTable;
import dev.newyear.countdown.casino.MatchTableEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 볼링 치는 몸짓. 받침대에서 공을 집어 가슴 앞에 두 손으로 들고, 네 걸음을 걸으며 공을 앞으로 내밀었다가 뒤로 흔들고,
 * 왼발로 미끄러지며 놓은 뒤 팔을 앞으로 끝까지 올린다. 공의 자리도 같은 셈에서 나와서 손과 늘 붙어 있다.
 */
final class BowlPose {
    private static final double PX = 0.9375 / 16;
    /** 뒤로 가장 높이 든 때, 놓은 뒤 자세를 지키는 틱. */
    private static final double BACK = 18.5, HOLD = 30;

    /** 레인마다: 공을 집은 사람과 집어 든 정도 0 ~ 1, 자세를 잡은 정도, 공이 손을 떠난 자리(로컬). */
    static final class View {
        int who = -1;
        boolean got;
        double grab, lean;
        double[] from;
        long fromKey;
        private long nanos;
    }

    private static final Map<BlockPos, View> VIEWS = new HashMap<>();

    private BowlPose() {}

    static void clear() {
        VIEWS.clear();
    }

    // ------------------------------------------------------------------ 진행

    /** 걸어 나간 틱: 0 = 서 있음, RELEASE 에서 공이 발 옆을 지난다. 놓은 뒤에도 이어진다. */
    private static double elapsed(BowlBlockEntity be, double time) {
        double r = BowlSession.rolled(be);
        if (r >= 0) return BowlRules.RELEASE + BowlSession.off() + r;
        if (be.phase == BowlBlockEntity.AIM) return BowlSession.aiming(be) ? BowlSession.elapsed() : be.runAt == MatchTableEntity.NEVER ? 0 : Math.max(0, time - be.runAt);
        if (be.last == null) return 0;
        return BowlRules.RELEASE + be.last.off() + time - be.throwAt;
    }

    /** 굴러온 틱. 내가 놓은 공은 서버의 답을 기다리지 않고 바로 구른다. */
    static double rollTime(BowlBlockEntity be, double time) {
        double r = BowlSession.rolled(be);
        return r >= 0 ? r : time - be.throwAt;
    }

    static View view(BowlBlockEntity be) {
        if (VIEWS.size() > 32) VIEWS.clear();
        View v = VIEWS.computeIfAbsent(be.getBlockPos().immutable(), k -> new View());
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - v.nanos) / 1e9);
        if (dt < 0.001) return v;
        v.nanos = now;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return v;
        double time = MatchTables.time();
        boolean mine = be.phase != BowlBlockEntity.CLEAR && BowlSession.rolled(be) >= 0;
        int who = mine ? -1 : be.phase == BowlBlockEntity.AIM ? be.turn : be.phase == BowlBlockEntity.CLEAR && time - be.clearAt > 48 ? be.next() : -1;
        if (who != v.who) {
            v.who = who;
            v.got = false;
            v.grab = v.lean = 0;
        }
        Player p = who < 0 || who >= be.seats.size() ? null : mc.level.getPlayerByUUID(be.seats.get(who).id);
        if (p == null) v.got = false;
        else {
            Vec3 l = be.local(MatchTables.feet(p));
            double[] pick = BowlTable.pick(who);
            boolean aim = be.phase == BowlBlockEntity.AIM, set = aim && be.stance && Math.hypot(l.x - be.aimX + BowlTable.ASIDE, l.z - BowlTable.STANCE_Z) < 0.4, run = aim && elapsed(be, time) > 0;
            if (aim && !be.stance || !BowlTable.onApproach(l)) v.got = false;
            else if (set || run || Math.hypot(l.x - pick[0], l.z - pick[1]) < 0.4) v.got = true;
            if (run) v.grab = Math.max(v.grab, 0.9);
            v.lean = step(v.lean, set || run, dt / 0.3);
        }
        v.grab = step(v.grab, v.got, dt / 0.42);
        // 공이 손을 떠난 자리를 적어 둔다
        long key = mine ? BowlSession.releaseKey() : be.phase == BowlBlockEntity.ROLL ? be.throwAt : v.fromKey;
        if (key != v.fromKey) {
            v.fromKey = key;
            Player b = be.turn < be.seats.size() ? mc.level.getPlayerByUUID(be.seats.get(be.turn).id) : null;
            float off = mine ? BowlSession.off() : be.last == null ? 0 : be.last.off();
            v.from = b == null ? null : place(be, b, shape(BowlRules.RELEASE + off).ball);
        }
        return v;
    }

    private static double step(double v, boolean up, double by) {
        return Mth.clamp(v + (up ? by : -by), 0, 1);
    }

    /** 모델 px 를 그 사람이 레인을 보고 선 자리에서 로컬 좌표로. */
    private static double[] place(BowlBlockEntity be, Player p, double[] px) {
        Vec3 w = be.local(MatchTables.world(MatchTables.feet(p), heading(be), -px[0] * PX, (24.016 - px[1]) * PX, -px[2] * PX));
        return new double[]{w.x, w.y, w.z};
    }

    private static float heading(BowlBlockEntity be) {
        return MatchTables.yaw(be, be.aimSlope, -1);
    }

    /** 사람이 든 공의 가운데 (로컬). 아무도 들지 않았으면 null. */
    static double[] held(BowlBlockEntity be, View v, double time) {
        if (v.who < 0 || v.grab <= 0) return null;
        Player p = Minecraft.getInstance().level.getPlayerByUUID(be.seats.get(v.who).id);
        if (p == null) return null;
        double k = MatchTables.smooth(v.grab), e = be.phase == BowlBlockEntity.AIM ? elapsed(be, time) : 0;
        double[] px = shape(e).ball, rack = BowlTable.rackBall(v.who), at;
        if (v.lean < 1 && e <= 0) {
            // 걸어오는 동안에는 몸이 보는 쪽에 붙어 온다
            Vec3 w = be.local(MatchTables.world(MatchTables.feet(p), MatchTables.bodyYaw(p), -px[0] * PX, (24.016 - px[1]) * PX, -px[2] * PX));
            at = new double[]{w.x, w.y, w.z};
        } else at = place(be, p, px);
        for (int i = 0; i < 3; i++) at[i] = rack[i] + (at[i] - rack[i]) * k;
        at[1] += 0.16 * 4 * k * (1 - k) * (1 - k);
        return at;
    }

    /** 굴러가는 공 {x, y, z} (로컬). 처음 몇 틱은 손을 떠난 자리에서 레인으로 내려앉는다. */
    static double[] rolling(BowlBlockEntity be) {
        double t = Math.max(0, rollTime(be, MatchTables.time()));
        View v = view(be);
        BowlSim s = be.run();
        double x, y, z, sx = be.aimX;
        if (s != null) {
            s.advance(t);
            x = s.x[0];
            y = s.y[0];
            z = s.z[0];
            sx = be.last.x();
        } else {
            z = -BowlSim.SPEED * t / 20;
            x = be.aimX - z * be.aimSlope;
            y = BowlSim.R;
        }
        double[] at = {x, BowlTable.LANE_Y + y, BowlTable.FOUL + z};
        if (v.from != null) {
            double k = 1 - MatchTables.smooth(t / 7), land = landing(v);
            at[0] += (v.from[0] - sx) * k;
            at[2] += (v.from[2] - BowlTable.FOUL) * k;
            double h = v.from[1] - BowlTable.LANE_Y - BowlSim.R;
            if (t < land) at[1] += h * (1 - (t / land) * (t / land));
        }
        return at;
    }

    /** 공이 레인에 닿는 틱. */
    static double landing(View v) {
        double h = v.from == null ? 0 : Math.max(0, v.from[1] - BowlTable.LANE_Y - BowlSim.R);
        return 1.2 + 6 * Math.sqrt(h);
    }

    // ------------------------------------------------------------------ 몸의 모양

    /** 한 순간의 자세 (모델 px): 허리의 숙임·비틀기, 엉덩이가 내려간 만큼, 두 발 {옆, 뒤, 든 높이}, 공과 두 손. */
    private record Shape(double[][] turn, double nx, double ny, double nz, double drop, double[] rs, double[] ls, double[] right, double[] left, double[] ball, double[] footR, double[] footL) {}

    private static double key(double t, double... k) {
        if (t <= k[0]) return k[1];
        for (int i = 2; i < k.length; i += 2) if (t < k[i]) return k[i - 1] + (k[i + 1] - k[i - 1]) * MatchTables.smooth((t - k[i - 2]) / (k[i] - k[i - 2]));
        return k[k.length - 1];
    }

    /** 팔이 아래로 늘어진 데서 앞으로 든 각도 (도). */
    private static double swing(double e) {
        if (e < BACK) return -3 + 65 * Math.cos(Math.PI * Math.max(0, e - 6) / (BACK - 6));
        if (e < BowlRules.RELEASE) return -68 + 72 * Math.pow((e - BACK) / (BowlRules.RELEASE - BACK), 1.8);
        double s = Math.min(1, (e - BowlRules.RELEASE) / 13);
        return 4 + 128 * (1 - (1 - s) * (1 - s));
    }

    private static Shape shape(double e) {
        double r = BowlRules.RELEASE;
        double lean = key(e, 0, 0.10, 6, 0.16, BACK, 0.46, r, 0.66, r + 9, 0.44, r + 24, 0.36), twist = key(e, 6, 0, BACK, 0.36, r, 0.05, r + 9, -0.26), drop = key(e, 0, 0.5, 8, 0.7, BACK, 1.2, r, 2.7, r + 24, 2.4);
        double[][] a = ArmIk.matrix(lean, 0, 0), b = ArmIk.matrix(0, twist, 0), m = new double[3][3];
        for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int n = 0; n < 3; n++) m[x][y] += a[x][n] * b[n][y];
        double[] hip = ArmIk.mul(m, 0, 12, 0), rs = ArmIk.mul(m, -5, 2, 0), ls = ArmIk.mul(m, 5, 2, 0);
        double nx = -hip[0], ny = 12 + drop - hip[1], nz = -hip[2];
        for (double[] s : new double[][]{rs, ls}) {
            s[0] += nx;
            s[1] += ny;
            s[2] += nz;
        }
        // 공: 가슴 앞 → 앞으로 내밀기 → 흔들기
        double f = Math.toRadians(swing(e)), out = MatchTables.smooth(e / 6), side = -5.7 + 1.0 * MatchTables.smooth((e - BACK) / (r - BACK));
        double[] hold = {-1.5, 6.6 + drop, -7.2 + nz * 0.6}, dir = {0, Math.cos(f), -Math.sin(f)}, ball = new double[3], right = new double[3], left = new double[3];
        for (int i = 0; i < 3; i++) {
            double arm = (i == 0 ? side : rs[i]) + dir[i] * 11.4, hand = (i == 0 ? side : rs[i]) + dir[i] * 9.6;
            ball[i] = hold[i] + (arm - hold[i]) * out;
            double under = hold[i] + new double[]{-1.7, 1.2, 0.5}[i];
            right[i] = under + (hand - under) * out;
            double cup = hold[i] + new double[]{2.0, 0.9, 0.3}[i], wide = ls[i] + new double[]{8.6, 2.6, 2.2}[i];
            left[i] = cup + (wide - cup) * MatchTables.smooth((e - 5) / 8);
        }
        // 네 걸음: 오른발, 왼발, 오른발, 왼발로 미끄러진다
        double p = Math.max(0, Math.min(4, e / r * 4)), amp = (4.2 + 0.5 * p) * Math.min(1, p), c = Math.cos(Math.PI * (p - 1)), s = Math.sin(Math.PI * (p - 1)), slide = MatchTables.smooth((e - r + 3) / 8);
        double[] footR = {0, -amp * c, 1.6 * Math.max(0, -s) * Math.min(1, p)}, footL = {0, amp * c, p >= 3 ? 0.2 : 1.6 * Math.max(0, s)};
        footR[0] += 5.2 * slide;
        footR[1] += (11.5 - footR[1]) * slide;
        footR[2] += (1.2 - footR[2]) * slide;
        footL[1] += (-5.0 - footL[1]) * slide;
        return new Shape(m, nx, ny, nz, drop, rs, ls, right, left, ball, footR, footL);
    }

    // ------------------------------------------------------------------ 플레이어 모델

    private static int seat(BowlBlockEntity be, Player p) {
        for (int i = 0; i < be.seats.size(); i++) if (be.seats.get(i).id.equals(p.getUUID())) return i;
        return -1;
    }

    private static boolean near(BowlBlockEntity be, Player p) {
        return !p.isSpectator() && BowlTable.onApproach(be.local(p.position()));
    }

    /** 던지는 자세를 얼마나 잡았는지 0 ~ 1, 그때의 걸어 나간 틱. */
    private static double[] pose(BowlBlockEntity be, View v, int i, double time) {
        if (i == be.turn && (be.phase == BowlBlockEntity.AIM && BowlSession.rolled(be) >= 0 || be.phase == BowlBlockEntity.ROLL || be.phase == BowlBlockEntity.CLEAR && v.who != i)) {
            double e = elapsed(be, time);
            return new double[]{1 - MatchTables.smooth((e - BowlRules.RELEASE - HOLD) / 10), e, 1};
        }
        if (i != v.who) return null;
        return new double[]{MatchTables.smooth(v.grab), be.phase == BowlBlockEntity.AIM ? elapsed(be, time) : 0, MatchTables.smooth(v.lean)};
    }

    static void extract(Player p, AvatarRenderState st) {
        BowlBlockEntity be = MatchTables.of(p.getUUID(), BowlBlockEntity.class);
        if (be == null || !near(be, p)) return;
        MatchTables.emptyHands(st);
        double[] k = pose(be, view(be), seat(be, p), MatchTables.time());
        if (k == null || k[0] <= 0) return;
        float t = (float) (k[0] * k[2]);
        st.bodyRot = Mth.rotLerp(t, st.bodyRot, heading(be));
        st.yRot *= 1 - t;
        st.xRot *= 1 - t;
        if (k[1] > 0) st.walkAnimationSpeed *= 1 - t;
    }

    static void apply(HumanoidModel<?> model, Player p, AvatarRenderState st) {
        BowlBlockEntity be = MatchTables.of(p.getUUID(), BowlBlockEntity.class);
        if (be == null || !near(be, p)) return;
        int i = seat(be, p);
        double time = MatchTables.time();
        View v = view(be);
        double[] now = pose(be, v, i, time);
        if (now != null && now[0] > 0) {
            float k = (float) now[0];
            Shape s = shape(now[1]);
            boolean step = now[1] > 0;
            if (step || now[2] > 0) {
                float w = step ? k : (float) (k * now[2]);
                float[] e = ArmIk.euler(s.turn);
                model.body.setPos((float) s.nx * w, (float) s.ny * w, (float) s.nz * w);
                model.body.setRotation(e[0] * w, e[1] * w, e[2] * w);
                model.head.setPos((float) s.nx * w, (float) s.ny * w, (float) s.nz * w);
                model.head.xRot = model.head.xRot * (1 - w) + 0.06f * w;
                shoulder(model.rightArm, -5, s.rs, w);
                shoulder(model.leftArm, 5, s.ls, w);
                leg(model.rightLeg, -1.9f, s.footR, s.drop, w);
                leg(model.leftLeg, 1.9f, s.footL, s.drop, w);
            }
            double[] ball = v.who == i && v.grab < 1 ? MatchTables.model(st, world(be, held(be, v, time))) : null;
            double[] rs = {model.rightArm.x, model.rightArm.y, model.rightArm.z}, ls = {model.leftArm.x, model.leftArm.y, model.leftArm.z};
            // 받침대에서 집어 드는 동안에는 두 손이 공을 따라간다
            double[] right = ball == null ? s.right : new double[]{ball[0] - 1.7, ball[1] + 1.2, ball[2] + 0.5}, left = ball == null ? s.left : new double[]{ball[0] + 2.0, ball[1] + 0.9, ball[2] + 0.3};
            float arms = v.who == i ? Math.min(1, k * 4) : k;
            MatchTables.arm(model.rightArm, ArmIk.solve(rs, right, now[1] > 9 ? new double[]{-0.3, 0.2, 1} : new double[]{-0.7, 1, 0.5}, -1), arms);
            MatchTables.arm(model.leftArm, ArmIk.solve(ls, left, new double[]{0.7, 1, 0.5}, 1), arms);
        }
        if (be.phase == BowlBlockEntity.CLEAR && i == be.turn && v.who != i) {
            // 스트라이크와 스페어는 팔을 번쩍, 하나도 못 넘기면 고개를 떨군다
            double t = time - be.clearAt;
            float k = (float) (MatchTables.smooth(t / 5) * MatchTables.smooth((30 - t) / 9));
            if (be.knocked == BowlRules.PINS || be.spare) {
                float pump = (float) Math.sin(t * 0.8) * 0.28f;
                MatchTables.arm(model.rightArm, new float[]{-2.75f + pump, 0f, -0.35f, -0.5f - pump}, k);
                MatchTables.arm(model.leftArm, new float[]{-2.75f + pump, 0f, 0.35f, -0.5f - pump}, k);
                model.head.xRot += (-0.3f - model.head.xRot) * k;
            } else if (be.knocked == 0) model.head.xRot += (0.6f - model.head.xRot) * k;
        }
        if (be.phase == MatchTableEntity.OVER && (!be.solo())) MatchTables.ending(model, be.seats.get(i).won, time - be.overAt, true);
    }

    private static Vec3 world(BowlBlockEntity be, double[] l) {
        return l == null ? be.world(0, 1, 0) : be.world(l[0], l[1], l[2]);
    }

    private static void shoulder(ModelPart arm, double x, double[] at, float k) {
        arm.setPos((float) (x + (at[0] - x) * k), (float) (2 + (at[1] - 2) * k), (float) (at[2] * k));
    }

    /** 다리: 발이 정해진 자리에 놓이게 무릎을 굽힌다. foot = {옆, 뒤, 든 높이}. */
    private static void leg(ModelPart leg, float x, double[] foot, double drop, float k) {
        double down = 12 - drop - foot[2], l = Math.min(11.9, Math.sqrt(foot[1] * foot[1] + down * down + foot[0] * foot[0])), bend = Math.acos(l / 12);
        leg.setPos(x, (float) (12 + drop * k), 0);
        leg.xRot += ((float) (Math.atan2(foot[1], down) - bend) - leg.xRot) * k;
        leg.yRot *= 1 - k;
        leg.zRot += ((float) -Math.atan2(foot[0], down) - leg.zRot) * k;
        Limbs.bend(leg, (float) (2 * bend) * k);
    }
}
