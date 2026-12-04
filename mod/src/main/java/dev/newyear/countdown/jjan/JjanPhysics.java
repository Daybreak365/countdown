package dev.newyear.countdown.jjan;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 내 잔 하나의 물리. 웹 원작 game.js 의 stepMe·collide 를 그대로 옮기고 단위만 cm → 블록({@link JjanRules#CM})으로 바꿨다.
 * 클라이언트가 프레임마다 돌린다: 잡으면 잔이 들려 커서 자리로 스프링처럼 따라가고(살짝 출렁이며 멈춘다), 놓으면 받침으로 돌아가 내려앉는다.
 * 다른 잔과 닿으면 겹치지 않게 밀려나며 조금 튕기고, 다가오던 속도가 충분하면 짠({@link Hit})을 알린다.
 * 남의 잔은 움직이지 않는다. 원작처럼 각자 자기 잔만 움직이고, 부딪힌 잔은 흔들리는 연출만 한다.
 * Minecraft 와 무관한 계산이라 단위 테스트로 검증한다. 좌표는 모두 테이블 로컬(블록), 잔 바닥 기준.
 */
public final class JjanPhysics {
    /** 한 프레임을 나누는 횟수 (원작 4). 작은 잔끼리 한 번에 통과하지 않게. */
    public static final int SUBSTEPS = 4;
    /** 수평 스프링·감쇠, 수직 스프링·감쇠 (원작 값: 단위 없는 1/s², 1/s 라 그대로 쓴다). */
    static final double K = 240, D = 29, KY = 160, DY = 24;
    /** 가속·속도 상한 (원작 9000cm/s², 420cm/s). */
    static final double MAX_ACCEL = 9000 * JjanRules.CM, MAX_SPEED = 420 * JjanRules.CM;
    /** 부딪힌 뒤 튕기는 정도 (원작: 다가오던 속도의 1.2 배를 되돌린다 = 0.2 만큼 튕긴다). */
    static final double BOUNCE = 1.2;

    /**
     * 다른 잔. 바닥 위치와 수평 속도(블록/초), 접촉 반지름, 몸통이 닿는 높이 구간(절대 높이 low..high).
     * clinkable 이 false 면(술을 만들거나 마시는 중) 몸으로는 밀어내지만 짠은 되지 않는다.
     */
    public record Other(int seat, double x, double y, double z, double vx, double vz, double radius, double low, double high, boolean clinkable) {}

    /**
     * 짠 한 번: 상대 자리, 세기(0.05..1), 내 잔이 밀려난 방향(수평 단위 벡터), 닿은 곳(로컬).
     * countable 은 원작 countClink 조건(충분히 떨어졌다 다시 왔고 0.65초가 지났다)을 넘었는지. 실제로 셀지는 서버가 정한다.
     */
    public record Hit(int seat, double strength, double nx, double nz, double x, double y, double z, boolean countable) {}

    /** 내 잔 치수 (블록): 접촉 반지름, 바닥에서 몸통이 닿기 시작하는 높이, 전체 높이, 몸통 가운데. */
    public record Dims(double radius, double contactLow, double height, double contactMid) {}

    public double x, y, z, vx, vy, vz;
    private double time;
    private final Set<Integer> touching = new HashSet<>(), countSpent = new HashSet<>();
    private final Map<Integer, Double> soundAt = new HashMap<>(), countAt = new HashMap<>();

    /** 잔을 (x, y, z) 에 멈춰 둔다 (새 주문, 자리 옮김, 화면 전환). */
    public void reset(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        vx = vy = vz = 0;
        touching.clear();
        countSpent.clear();
    }

    public double speed() {
        return Math.hypot(vx, vz);
    }

    /**
     * dt 초 진행한다 (원작처럼 프레임 시간은 0.05초까지만). held 면 (tx, tz) 로, 아니면 받침 (homeX, homeZ) 로 간다.
     * 든 잔은 몸통 가운데가 상판 위 LIFT 높이에, 내려놓은 잔은 상판(top)에 온다. 짠이 나면 out 에 더한다.
     */
    public void step(JjanTables.Def def, double dt, boolean held, double tx, double tz, double homeX, double homeZ, double top,
                     Dims me, List<Other> others, List<Hit> out) {
        dt = Math.min(0.05, Math.max(0, dt));
        if (dt <= 0) return;
        // 커서가 탁자 밖을 가리키면 가장 가까운 끝으로 간다. 목표를 밖에 두고 벽에 밀어붙이면 끝에서 들러붙었다가 튀듯이 움직인다
        double[] t = held ? def.clampReach(tx, tz) : new double[]{homeX, homeZ};
        double gx = t[0], gz = t[1];
        double lifted = top + JjanRules.LIFT - me.contactMid();
        double h = dt / SUBSTEPS;
        for (int i = 0; i < SUBSTEPS; i++) {
            time += h;
            // 든 잔, 그리고 상판 밖(ㄷ자 가운데 빈 곳) 위에 있는 잔은 공중에 머문다
            double gy = held || !def.inRegion(x, z) ? lifted : top;
            double ax = (gx - x) * K - vx * D, az = (gz - z) * K - vz * D, ay = (gy - y) * KY - vy * DY;
            double am = Math.hypot(ax, az);
            if (am > MAX_ACCEL) { ax *= MAX_ACCEL / am; az *= MAX_ACCEL / am; }
            vx += ax * h; vz += az * h; vy += ay * h;
            double sp = Math.hypot(vx, vz);
            if (sp > MAX_SPEED) { vx *= MAX_SPEED / sp; vz *= MAX_SPEED / sp; }
            x += vx * h; y += vy * h; z += vz * h;
            if (y < top && def.inRegion(x, z)) { y = top; vy = Math.max(0, vy); }
            collide(def, homeX, homeZ, me, others, out);
        }
    }

    private void collide(JjanTables.Def def, double homeX, double homeZ, Dims me, List<Other> others, List<Hit> out) {
        keepOnTable(def);
        double r = me.radius();
        double myLow = y + me.contactLow(), myTop = y + me.height();
        for (Other o : others) {
            int key = o.seat();
            double dx = x - o.x(), dz = z - o.z(), dist = Math.hypot(dx, dz);
            double minD = r + o.radius();
            boolean apart = myTop < o.low() || o.high() < myLow;
            if (apart || dist > minD + JjanRules.COUNT_REARM_GAP) countSpent.remove(key);
            if (apart || dist >= minD) {
                if (apart || dist > minD + JjanRules.SOUND_REARM_GAP) touching.remove(key);
                continue;
            }
            if (dist < 1e-4) {   // 정확히 겹쳤으면 받침 쪽으로 빼낸다
                dx = homeX - o.x();
                dz = homeZ - o.z();
                dist = Math.hypot(dx, dz);
                if (dist < 1e-6) { dx = 1; dz = 0; dist = 1; }
            }
            double nx = dx / dist, nz = dz / dist;
            double push = minD - Math.hypot(x - o.x(), z - o.z());
            x += nx * push;
            z += nz * push;
            double rel = (vx - o.vx()) * nx + (vz - o.vz()) * nz;
            if (rel >= 0) continue;
            vx -= BOUNCE * rel * nx;
            vz -= BOUNCE * rel * nz;
            if (!o.clinkable() || -rel <= JjanRules.CLINK_MIN_SPEED || touching.contains(key)
                    || time - soundAt.getOrDefault(key, -1e9) <= JjanRules.SOUND_GAP_SECONDS) continue;
            touching.add(key);
            soundAt.put(key, time);
            boolean count = !countSpent.contains(key) && time - countAt.getOrDefault(key, -1e9) >= JjanRules.COUNT_GAP_SECONDS;
            if (count) {
                countSpent.add(key);
                countAt.put(key, time);
            }
            double y0 = Math.max(myLow, o.low()), y1 = Math.min(myTop, o.high());
            out.add(new Hit(key, JjanRules.clinkStrength(-rel), nx, nz, x - nx * r, (y0 + y1) / 2, z - nz * r, count));
        }
        keepOnTable(def);
    }

    /** 탁자 밖으로 나가지 않게: 갈 수 있는 곳 밖이면 가장 가까운 안쪽 점으로 옮기고, 바깥으로 향하던 속도는 없앤다. */
    private void keepOnTable(JjanTables.Def def) {
        if (def.inReach(x, z)) return;
        double[] p = def.clampReach(x, z);
        double ox = x - p[0], oz = z - p[1], d = Math.hypot(ox, oz);
        x = p[0];
        z = p[1];
        if (d < 1e-9) return;
        ox /= d;
        oz /= d;
        double vn = vx * ox + vz * oz;
        if (vn > 0) { vx -= vn * ox; vz -= vn * oz; }
    }
}
