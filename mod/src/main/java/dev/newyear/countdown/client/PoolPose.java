package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.MatchTableEntity;
import dev.newyear.countdown.casino.PoolBlockEntity;
import dev.newyear.countdown.casino.PoolSim;
import dev.newyear.countdown.casino.PoolTable;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 당구 치는 몸짓. 큐볼과 겨눈 방향에서 큐의 자리가 정해지고, 거기에 맞춰 허리를 숙이고 왼손은 큐대 받침(브리지), 오른손은 큐 뒤를 쥔다.
 * 설 자리에 닿으면 숙이고, 치고 나면 큐를 앞으로 밀어낸 채 잠깐 있다가 일어선다. 기다리는 사람은 큐를 세워 든다.
 */
final class PoolPose {
    /** 큐의 길이, 큐볼에서 왼손까지의 가장 가까운 거리. */
    static final double LENGTH = 1.32, BRIDGE = 0.21;
    /** 왼손은 큐의 왼쪽에 붙는다: 큐가 손에 묻히지 않고 엄지 위로 지나간다. */
    private static final double HAND = 0.105;
    /** 친 뒤 숙인 채로 있는 틱. */
    static final double HOLD = 15;
    private static final double PX = 0.9375 / 16, HIP = 24.016 * PX - 12 * PX;

    /** 테이블마다: 자리의 사람이 숙인 정도 0 ~ 1, 눈사람이 서 있는 곳. */
    static final class View {
        final double[] lean = new double[2];
        double[] snow;
        double snowYaw, hop;
        private long nanos;
    }

    private static final Map<BlockPos, View> VIEWS = new HashMap<>();

    private PoolPose() {}

    static void clear() {
        VIEWS.clear();
    }

    /** 큐: 끝(tip)에서 뒤쪽으로 향하는 단위 방향, 길이는 LENGTH. 로컬 좌표. */
    record Cue(double x, double y, double z, double dx, double dy, double dz) {
        Vec3 at(double s) {
            return new Vec3(x + dx * s, y + dy * s, z + dz * s);
        }
    }

    /** 지금 치는 방향 {dx, dz}: 겨누는 중이면 조준, 구르는 중이면 친 방향. */
    static double[] dir(PoolBlockEntity be) {
        return be.phase == PoolBlockEntity.ROLL ? new double[]{be.shot.dx(), be.shot.dz()} : new double[]{be.aimX, be.aimZ};
    }

    /** 큐 끝이 큐볼에서 떨어진 거리. */
    private static double gap(PoolBlockEntity be, double time) {
        if (be.phase == PoolBlockEntity.ROLL) {
            double t = time - be.shotAt, from = 0.05 + be.shot.power() * 0.30;
            if (t < PoolBlockEntity.STRIKE) return from * (1 - Math.pow(Math.max(0, t) / PoolBlockEntity.STRIKE, 2.2));
            double through = 0.05 + be.shot.power() * 0.12;
            return -through * MatchTables.smooth((t - PoolBlockEntity.STRIKE) / 4);
        }
        MatchTableEntity.Seat s = be.active();
        // 눈사람은 큐를 몇 번 흔들어 본다
        return s != null && s.snowman() ? 0.10 + 0.075 * Math.sin(time * 0.42) : 0.04 + be.pull * 0.31;
    }

    /** 큐볼을 겨눈 큐. */
    static Cue aimed(PoolBlockEntity be, double time) {
        double[] d = dir(be);
        boolean rolling = be.phase == PoolBlockEntity.ROLL;
        double side = rolling ? be.shot.side() : be.side, top = rolling ? be.shot.top() : be.top, cx = be.x[0], cz = be.z[0];
        // 뒤쪽 난간에 걸리지 않게 큐 뒤를 든다
        double tx = d[0] == 0 ? 9 : ((d[0] > 0 ? -1 : 1) * (PoolSim.HX + 0.02) - cx) / -d[0], tz = d[1] == 0 ? 9 : ((d[1] > 0 ? -1 : 1) * (PoolSim.HZ + 0.02) - cz) / -d[1];
        double rail = Math.max(0.05, Math.min(tx, tz)), up = Math.max(0.055, Math.min(0.5, Math.atan2(PoolTable.RAIL_TOP + 0.022 - PoolTable.TOP - PoolSim.R, rail)));
        double c = Math.cos(up), s = Math.sin(up), g = PoolSim.R + gap(be, time);
        double bx = cx - d[1] * side * PoolSim.R * 0.5, by = PoolTable.TOP + PoolSim.R + top * PoolSim.R * 0.5, bz = cz + d[0] * side * PoolSim.R * 0.5;
        return new Cue(bx - d[0] * c * g, by + s * g, PoolTable.CZ + bz - d[1] * c * g, -d[0] * c, s, -d[1] * c);
    }

    /** 세워 든 큐: 오른손 앞 (발 자리와 몸 방향은 월드). raise = 이겨서 치켜든 정도. */
    private static Cue carried(PoolBlockEntity be, Vec3 feet, float yaw, double raise) {
        Vec3 top = be.local(MatchTables.world(feet, yaw, 0.36 + 0.06 * raise, 1.36 + 0.75 * raise, 0.27)), end = be.local(MatchTables.world(feet, yaw, 0.40 + 0.02 * raise, 0.045 + 0.75 * raise, 0.22));
        Vec3 d = end.subtract(top).normalize();
        return new Cue(top.x, top.y, top.z, d.x, d.y, d.z);
    }

    private static Cue mix(Cue a, Cue b, double k) {
        if (k <= 0) return a;
        if (k >= 1) return b;
        // 휘두르며 옮겨 가는 모습: 끝점 둘을 따로 옮긴다
        Vec3 p = a.at(0).lerp(b.at(0), k), q = a.at(LENGTH).lerp(b.at(LENGTH), k), d = q.subtract(p).normalize();
        return new Cue(p.x, p.y, p.z, d.x, d.y, d.z);
    }

    static View view(PoolBlockEntity be) {
        if (VIEWS.size() > 32) VIEWS.clear();
        View v = VIEWS.computeIfAbsent(be.getBlockPos().immutable(), k -> new View());
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - v.nanos) / 1e9);
        if (dt < 0.001) return v;
        v.nanos = now;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return v;
        double time = MatchTables.time();
        double[] d = dir(be), at = PoolTable.stand(be.x[0], be.z[0], d[0], d[1]);
        boolean down = be.phase == PoolBlockEntity.AIM && be.stance || be.phase == PoolBlockEntity.ROLL && time - be.shotAt < HOLD;
        for (int i = 0; i < 2; i++) {
            boolean on = down && be.playing() && i == be.turn && i < be.seats.size();
            if (on && !be.seats.get(i).snowman()) {
                Player p = mc.level.getPlayerByUUID(be.seats.get(i).id);
                if (p == null) on = false;
                else {
                    Vec3 l = be.local(MatchTables.feet(p));
                    on = Math.hypot(l.x - at[0], l.z - PoolTable.CZ - at[1]) < 0.28;
                }
            } else if (on) on = v.snow != null && Math.hypot(v.snow[0] - at[0], v.snow[1] - at[1]) < 0.05;
            v.lean[i] = Math.max(0, Math.min(1, v.lean[i] + (on ? dt : -dt) / 0.32));
        }
        snowman(be, v, d, at, dt);
        return v;
    }

    private static void snowman(PoolBlockEntity be, View v, double[] d, double[] at, double dt) {
        int i = be.seats.size() == 2 && be.seats.get(1).snowman() ? 1 : -1;
        if (i < 0 || be.phase == MatchTableEntity.OPEN) {
            v.snow = null;
            return;
        }
        double[] wait = {-PoolTable.OX - 0.55, -PoolTable.OZ - 0.45};
        if (v.snow == null) {
            v.snow = wait;
            v.snowYaw = Math.atan2(-wait[0], -wait[1]);
        }
        boolean mine = be.playing() && be.turn == 1 && (be.phase == PoolBlockEntity.AIM && be.stance || be.phase == PoolBlockEntity.ROLL && MatchTables.time() - be.shotAt < HOLD);
        // 사람 차례에는 큐볼과 먼 쪽 끝으로 비켜 선다
        if (!mine && be.turn == 0 && d[0] > 0) wait[0] = -wait[0];
        double[] to = mine ? at : be.turn == 1 ? v.snow : wait;
        boolean walk = Math.hypot(v.snow[0] - to[0], v.snow[1] - to[1]) > 1e-3 && v.lean[1] < 0.2;
        double face;
        if (walk) {
            double[] next = PoolTable.walk(v.snow, to, dt * 4.4);
            face = Math.atan2(next[0] - v.snow[0], next[1] - v.snow[1]);
            v.snow = next;
            v.hop += dt * 11;
        } else {
            face = mine ? Math.atan2(d[0], d[1]) : Math.atan2(-v.snow[0], -v.snow[1]);
            v.hop = Math.ceil(v.hop / Math.PI - 1e-6) * Math.PI;
        }
        double turn = Math.atan2(Math.sin(face - v.snowYaw), Math.cos(face - v.snowYaw));
        v.snowYaw += turn * (1 - Math.exp(-dt * 10));
    }

    /** 자리 i 의 사람이 쥔 큐 (로컬). 멀리 있으면 null. */
    static Cue cue(PoolBlockEntity be, View v, int i, double time) {
        double k = MatchTables.smooth(v.lean[i]);
        MatchTableEntity.Seat s = be.seats.get(i);
        if (s.snowman()) {
            if (v.snow == null) return null;
            double sy = Math.sin(v.snowYaw), cy = Math.cos(v.snowYaw), hx = v.snow[0] - cy * 0.44 + sy * 0.12, hz = PoolTable.CZ + v.snow[1] + sy * 0.44 + cy * 0.12, y = Math.abs(Math.sin(v.hop)) * 0.12;
            return mix(new Cue(hx, 1.40 + y, hz, 0, -1, 0), aimed(be, time), k);
        }
        Minecraft mc = Minecraft.getInstance();
        if (PoolSession.aiming(be) && mc.player != null && s.id.equals(mc.player.getUUID())) return aimed(be, time);   // 내 화면에서는 몸이 따라오기를 기다리지 않는다
        Player p = mc.level.getPlayerByUUID(s.id);
        if (p == null || !near(be, p)) return null;
        if (p == mc.player && !PoolSession.viewing() && mc.options.getCameraType().isFirstPerson()) return null;   // 1인칭 눈앞에 큐가 떠 보이지 않게
        double raise = be.phase == MatchTableEntity.OVER && s.won ? MatchTables.smooth((time - be.overAt) / 6) * MatchTables.smooth((70 - time + be.overAt) / 10) : 0;
        return mix(carried(be, MatchTables.feet(p), MatchTables.bodyYaw(p), raise), aimed(be, time), i == be.turn ? k : 0);
    }

    private static boolean near(PoolBlockEntity be, Player p) {
        Vec3 l = be.local(p.position());
        return Math.abs(l.x) < 4.5 && Math.abs(l.z - PoolTable.CZ) < 3.8 && !p.isSpectator();
    }

    // ------------------------------------------------------------------ 플레이어 모델

    private static int seat(PoolBlockEntity be, Player p) {
        for (int i = 0; i < be.seats.size(); i++) if (be.seats.get(i).id.equals(p.getUUID())) return i;
        return -1;
    }

    /** 렌더 상태를 뽑을 때: 큐를 쥐었으니 손에 든 것을 치우고, 칠 때는 몸이 겨눈 쪽을 본다. */
    static void extract(Player p, AvatarRenderState st) {
        PoolBlockEntity be = MatchTables.of(p.getUUID(), PoolBlockEntity.class);
        if (be == null || !near(be, p)) return;
        MatchTables.emptyHands(st);
        float k = (float) MatchTables.smooth(view(be).lean[seat(be, p)]);
        if (k <= 0) return;
        double[] d = dir(be);
        st.bodyRot = net.minecraft.util.Mth.rotLerp(k, st.bodyRot, MatchTables.yaw(be, d[0], d[1]));
        st.yRot *= 1 - k;
        st.xRot *= 1 - k;
        st.walkAnimationSpeed *= 1 - k;
    }

    /** 내가 겨누는 화면에서는 카메라를 가리지 않게 왼팔만 그린다. */
    static boolean armOnly(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getId() == entityId && PoolSession.armOnly();
    }

    static void apply(HumanoidModel<?> model, Player p, AvatarRenderState st) {
        boolean arm = armOnly(st.id);
        if (model instanceof PlayerModel) model.head.visible = !arm;
        PoolBlockEntity be = MatchTables.of(p.getUUID(), PoolBlockEntity.class);
        if (be == null || !near(be, p)) return;
        View v = view(be);
        int i = seat(be, p);
        double time = MatchTables.time();
        Cue cue = cue(be, v, i, time);
        if (cue == null) return;
        float k = i == be.turn ? (float) MatchTables.smooth(v.lean[i]) : 0;
        if (arm) {
            model.body.visible = model.rightArm.visible = model.rightLeg.visible = model.leftLeg.visible = false;
            model.leftArm.visible = k > 0.75f;
        }
        double[] rightS = {-5, 2, 0}, leftS = {5, 2, 0};
        double stand = 0, forward = 0;
        if (k > 0) {
            // 허리를 숙인다: 엉덩이는 그 자리에, 큐볼이 멀면 더 깊이
            double[] d = dir(be);
            Vec3 l = be.local(new Vec3(st.x, st.y, st.z));
            stand = (be.x[0] - l.x) * d[0] + (be.z[0] + PoolTable.CZ - l.z) * d[1];
            double lean = Math.max(0.95, Math.min(1.32, 1.0 + (stand - PoolTable.STANCE) * 0.5)), back = 2.5, twist = 0.5;
            double[][] a = ArmIk.matrix(lean * k, 0, 0), b = ArmIk.matrix(0, twist * k, 0), r = new double[3][3];
            for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int n = 0; n < 3; n++) r[x][y] += a[x][n] * b[n][y];
            double[] hip = ArmIk.mul(r, 0, 12, 0), rs = ArmIk.mul(r, -5, 2, 0), ls = ArmIk.mul(r, 5, 2, 0);
            float nx = (float) -hip[0], ny = (float) (12 - hip[1]), nz = (float) (back * k - hip[2]);
            float[] e = ArmIk.euler(r);
            model.body.setPos(nx, ny, nz);
            model.body.setRotation(e[0], e[1], e[2]);
            model.head.setPos(nx, ny, nz);
            model.head.xRot = model.head.xRot * (1 - k) + 0.10f * k;
            rightS = new double[]{nx + rs[0], ny + rs[1], nz + rs[2]};
            leftS = new double[]{nx + ls[0], ny + ls[1], nz + ls[2]};
            model.rightArm.setPos((float) rightS[0], (float) rightS[1], (float) rightS[2]);
            model.leftArm.setPos((float) leftS[0], (float) leftS[1], (float) leftS[2]);
            model.rightLeg.setPos(-2.2f, 12, (float) back * k);
            model.leftLeg.setPos(2.2f, 12, (float) back * k);
            model.rightLeg.setRotation(0.16f * k, 0.12f * k, 0.05f * k);
            model.leftLeg.setRotation(-0.42f * k, 0, -0.06f * k);
            Limbs.bend(model.leftLeg, 0.22f * k);
            forward = -(rightS[2]) * PX;
        }
        // 오른손: 세워 든 큐의 가운데 위, 칠 때는 어깨 아래에서 앞뒤로 민다
        double grip = 0.36 * (1 - k) + k * Math.max(0.62, stand - forward + 0.06 - PoolSim.R - 0.04);
        double[] hand = MatchTables.model(st, world(be, cue.at(Math.min(LENGTH - 0.06, grip))));
        MatchTables.arm(model.rightArm, ArmIk.solve(rightS, hand, k > 0.3 ? new double[]{-0.35, -1, 0.8} : new double[]{-0.5, 1, 0.6}, -1), 1);
        if (k > 0) {
            // 왼손: 큐가 지나가는 받침. 팔이 닿는 데까지 큐볼 가까이 짚는다
            Vec3 ball = new Vec3(be.x[0], PoolTable.TOP + PoolSim.R, PoolTable.CZ + be.z[0]);
            double[] d = dir(be), best = null;
            for (double s = BRIDGE; s < 1.0; s += 0.03) {
                Vec3 at = new Vec3(ball.x - d[0] * s + d[1] * HAND, 0, ball.z - d[1] * s - d[0] * HAND);
                boolean rail = Math.abs(at.x) > PoolSim.HX || Math.abs(at.z - PoolTable.CZ) > PoolSim.HZ;
                best = MatchTables.model(st, world(be, new Vec3(at.x, (rail ? PoolTable.RAIL_TOP : PoolTable.TOP) + 0.055, at.z)));
                double x = best[0] - leftS[0], y = best[1] - leftS[1], z = best[2] - leftS[2];
                if (x * x + y * y + z * z < 9.6 * 9.6) break;
            }
            MatchTables.arm(model.leftArm, ArmIk.solve(leftS, best, new double[]{1, 0.3, 0.2}, 1), k);
        }
        if (be.phase == MatchTableEntity.OVER) MatchTables.ending(model, be.seats.get(i).won, time - be.overAt, false);
    }

    private static Vec3 world(PoolBlockEntity be, Vec3 l) {
        return be.world(l.x, l.y, l.z);
    }
}
