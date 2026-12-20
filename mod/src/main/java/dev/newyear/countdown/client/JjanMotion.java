package dev.newyear.countdown.client;

import dev.newyear.countdown.jjan.JjanRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * 잔이 움직이는 모습 (원작 glass.js 의 GlassEntity.update · hit · splash 와 effects.js 의 drops · clinkSparks).
 * 잔은 움직인 만큼 관성으로 기울었다 스프링처럼 돌아오고(lean), 술은 잔이 기울어도 수평을 지키려고 출렁인다(slosh).
 * 부딪히면 밀린 쪽으로 기우뚱하고 술이 출렁이며 거품·기포가 일고, 세게 부딪히면 잔 테두리에서 방울이 튄다. 닿은 곳에서는 반짝임이 터진다.
 * 위치는 그리는 쪽이 프레임마다 알려 주고(내 잔은 물리, 남의 잔은 보간), 여기서는 보이는 움직임만 계산한다. 좌표는 테이블 로컬(블록).
 */
final class JjanMotion {
    /** 가속도(블록/초²) → 기울기·출렁임 (원작 0.00022, 0.00035 per cm/s²). */
    private static final double LEAN_K = 0.00022 / JjanRules.CM, SLOSH_K = 0.00035 / JjanRules.CM;

    record Key(BlockPos pos, int seat, UUID player) {}

    static final class Glass {
        long frame = Long.MIN_VALUE;
        boolean seen;
        double x, y, z, vx, vz, ax, az, pvx, pvz;
        /** 기울기 (라디안, 잔 로컬 x·z 축) 와 그 속도. */
        double leanX, leanZ, leanVX, leanVZ;
        /** 수면 기울기 (복셀당 복셀) 와 그 속도. */
        double sloshX, sloshZ, sloshVX, sloshVZ;
        double foamBoost, bubbleBurst, rattleCd, spillCd;
    }

    /** 튀는 방울 하나, 또는 반짝임 하나. */
    static final class Drop {
        double x, y, z, vx, vy, vz, size, life, age, drag, floor;
        /** 방울이 떨어지는 가속도 (블록/초², 원작 drops 의 gravity). */
        double gravity = 420 * JjanRules.CM;
        int rgb;
        boolean spark;
    }

    private static final Map<Key, Glass> GLASSES = new HashMap<>();
    private static final Map<BlockPos, List<Drop>> DROPS = new HashMap<>();

    private JjanMotion() {}

    static void clear() {
        GLASSES.clear();
        DROPS.clear();
    }

    static Glass get(Key key) {
        return GLASSES.computeIfAbsent(key, k -> new Glass());
    }

    static Glass peek(Key key) {
        return GLASSES.get(key);
    }

    /** 월드(테이블 로컬) 방향 → 잔 로컬 (잔은 angle 만큼 Y 축으로 돌아 있다. 원작 toLocal). */
    static double[] toGlass(double wx, double wz, double angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return new double[]{wx * c - wz * s, wx * s + wz * c};
    }

    /**
     * 이번 프레임 위치를 알려 준다 (한 프레임에 한 번만 적분한다). angle = 잔이 돌아간 각, tiltX = 마시는 동작의 기울기.
     * 원작 update: 속도·가속도를 부드럽게 재고, 가속의 반대쪽으로 기울고(최대 0.3), 수면은 수평을 지키려 출렁인다.
     */
    static Glass update(Key key, long frame, double dt, double x, double y, double z, double angle, double tiltX) {
        Glass g = get(key);
        if (g.frame == frame) return g;
        // 한동안 그리지 않은 잔(테이블이 화면 밖)은 그사이 옮겨진 거리를 한 프레임에 움직인 것으로 치지 않는다
        boolean back = g.seen && frame - g.frame > 250_000_000L;
        g.frame = frame;
        if (back) g.vx = g.vz = g.ax = g.az = g.pvx = g.pvz = 0;
        if (!g.seen || back || dt <= 0) {
            g.seen = true;
            g.x = x; g.y = y; g.z = z;
            return g;
        }
        dt = Math.min(0.05, dt);
        double nvx = (x - g.x) / dt, nvz = (z - g.z) / dt;
        g.x = x; g.y = y; g.z = z;
        double kv = 1 - Math.exp(-dt * 30), ka = 1 - Math.exp(-dt * 14);
        g.vx += (nvx - g.vx) * kv;
        g.vz += (nvz - g.vz) * kv;
        double nax = (g.vx - g.pvx) / dt, naz = (g.vz - g.pvz) / dt;
        g.pvx = g.vx;
        g.pvz = g.vz;
        g.ax += (nax - g.ax) * ka;
        g.az += (naz - g.az) * ka;
        double[] a = toGlass(g.ax, g.az, angle);
        double tx = Mth.clamp(-a[1] * LEAN_K, -0.3, 0.3), tz = Mth.clamp(a[0] * LEAN_K, -0.3, 0.3);
        g.leanVX += ((tx - g.leanX) * 170 - g.leanVX * 13) * dt;
        g.leanVZ += ((tz - g.leanZ) * 170 - g.leanVZ * 13) * dt;
        g.leanX += g.leanVX * dt;
        g.leanZ += g.leanVZ * dt;
        double rx = g.leanX + tiltX, rz = g.leanZ;
        double sx = Mth.clamp(-Math.tan(rz) - a[0] * SLOSH_K, -1.6, 1.6), sz = Mth.clamp(Math.tan(rx) - a[1] * SLOSH_K, -1.6, 1.6);
        g.sloshVX += ((sx - g.sloshX) * 55 - g.sloshVX * 3.2) * dt;
        g.sloshVZ += ((sz - g.sloshZ) * 55 - g.sloshVZ * 3.2) * dt;
        g.sloshX = Mth.clamp(g.sloshX + g.sloshVX * dt, -1.8, 1.8);
        g.sloshZ = Mth.clamp(g.sloshZ + g.sloshVZ * dt, -1.8, 1.8);
        g.foamBoost *= Math.exp(-dt * 0.55);
        g.bubbleBurst *= Math.exp(-dt * 1.6);
        g.rattleCd -= dt;
        g.spillCd -= dt;
        return g;
    }

    /** 가속도 크기 (블록/초²): 얼음 달그락 소리에 쓴다. */
    static double accel(Glass g) {
        return Math.hypot(g.ax, g.az);
    }

    /**
     * 부딪혔다 (원작 hit). (nx, nz) = 이 잔이 밀려나는 방향(테이블 로컬). carb = 탄산 세기, foam = 거품이 있는지.
     */
    static void hit(Glass g, double strength, double nx, double nz, double angle, double carb, boolean foam) {
        double[] l = toGlass(nx, nz, angle);
        g.leanVX += l[1] * 7 * strength;
        g.leanVZ += -l[0] * 7 * strength;
        g.sloshVX -= l[0] * 5 * strength;
        g.sloshVZ -= l[1] * 5 * strength;
        if (carb > 0) g.bubbleBurst = Math.min(6, g.bubbleBurst + carb * 2.5 * strength);
        if (foam) g.foamBoost = Math.min(3, g.foamBoost + strength * 1.6);
    }

    // ------------------------------------------------------------------ 방울·반짝임

    static List<Drop> drops(BlockPos pos) {
        List<Drop> l = DROPS.get(pos);
        return l == null ? List.of() : l;
    }

    private static List<Drop> list(BlockPos pos) {
        List<Drop> l = DROPS.computeIfAbsent(pos, k -> new ArrayList<>());
        if (l.size() > 240) l.subList(0, l.size() - 240).clear();
        return l;
    }

    private static double rand(RandomSource r, double a, double b) {
        return a + (b - a) * r.nextDouble();
    }

    /**
     * 잔 테두리에서 방울이 튄다 (원작 splash). (cx, cy, cz) = 잔 바닥 가운데, rim = 테두리 반지름, level = 수면 높이(블록, 바닥 기준),
     * (dx, dz) = 튀는 방향, floor = 상판 높이.
     */
    static void splash(BlockPos pos, RandomSource r, int n, double cx, double cy, double cz, double rim, double level,
                       double dx, double dz, double strength, int rgb, int foamRgb, double floor) {
        List<Drop> l = list(pos);
        double base = Math.atan2(dz, dx);
        for (int i = 0; i < n; i++) {
            double a = base + rand(r, -0.9, 0.9), rr = rim * rand(r, 0.3, 1);
            Drop d = new Drop();
            d.x = cx + Math.cos(a) * rr;
            d.y = cy + level + 0.5 * JjanRules.CM;
            d.z = cz + Math.sin(a) * rr;
            d.vx = (dx * rand(r, 10, 30) * strength + rand(r, -8, 8)) * JjanRules.CM;
            d.vy = rand(r, 20, 55) * strength * JjanRules.CM;
            d.vz = (dz * rand(r, 10, 30) * strength + rand(r, -8, 8)) * JjanRules.CM;
            d.size = rand(r, 0.7, 1.2) * JjanRules.CM;
            d.life = 1.8;
            d.floor = floor + 0.3 * JjanRules.CM;
            d.rgb = foamRgb >= 0 && r.nextFloat() < 0.4f ? foamRgb : rgb;
            l.add(d);
        }
    }

    /**
     * 가지 꼭지를 똑 딴 자리에서 즙이 사방으로 조금 튄다 (원작 pluck 의 drops). (x, y, z) = 가지 입구(테이블 로컬), floor = 상판 높이.
     */
    static void squirt(BlockPos pos, RandomSource r, int n, double x, double y, double z, int rgb, double floor) {
        List<Drop> l = list(pos);
        for (int i = 0; i < n; i++) {
            Drop d = new Drop();
            d.x = x;
            d.y = y + 0.3 * JjanRules.CM;
            d.z = z;
            d.vx = rand(r, -10, 10) * JjanRules.CM;
            d.vy = rand(r, 12, 30) * JjanRules.CM;
            d.vz = rand(r, -10, 10) * JjanRules.CM;
            d.gravity = 160 * JjanRules.CM;
            d.size = rand(r, 0.5, 1.0) * JjanRules.CM;
            d.life = 1.2;
            d.floor = floor + 0.3 * JjanRules.CM;
            d.rgb = rgb;
            l.add(d);
        }
    }

    /** 닿은 곳에서 반짝임이 터진다 (원작 clinkSparks). */
    static void sparks(BlockPos pos, RandomSource r, double x, double y, double z, double strength) {
        List<Drop> l = list(pos);
        int n = (int) Math.round(4 + strength * 10);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, e = (r.nextDouble() - 0.3) * 1.4;
            double sp = (25 + r.nextDouble() * 45 * (0.4 + strength)) * JjanRules.CM;
            Drop d = new Drop();
            d.x = x; d.y = y; d.z = z;
            d.vx = Math.cos(a) * Math.cos(e) * sp;
            d.vy = Math.sin(e) * sp + 10 * JjanRules.CM;
            d.vz = Math.sin(a) * Math.cos(e) * sp;
            d.life = 0.25 + r.nextDouble() * 0.3;
            d.size = (0.7 + r.nextDouble() * 0.8) * JjanRules.CM;
            d.drag = 5;
            d.rgb = r.nextFloat() < 0.5f ? 0xFFF4D6 : 0xFFD27A;
            d.spark = true;
            d.floor = Double.NEGATIVE_INFINITY;
            l.add(d);
        }
    }

    /** 방울과 반짝임을 dt 초 움직인다. 방울은 떨어져 상판에 닿으면 사라지고, 반짝임은 금세 느려지며 꺼진다. */
    static void tick(double dt) {
        if (dt <= 0 || DROPS.isEmpty()) return;
        dt = Math.min(0.05, dt);
        for (Iterator<List<Drop>> lists = DROPS.values().iterator(); lists.hasNext(); ) {
            List<Drop> l = lists.next();
            for (Iterator<Drop> it = l.iterator(); it.hasNext(); ) {
                Drop d = it.next();
                d.age += dt;
                if (d.age >= d.life) { it.remove(); continue; }
                if (d.spark) {
                    double k = Math.exp(-d.drag * dt);
                    d.vx *= k; d.vy *= k; d.vz *= k;
                } else {
                    d.vy -= d.gravity * dt;
                }
                d.x += d.vx * dt;
                d.y += d.vy * dt;
                d.z += d.vz * dt;
                if (d.y < d.floor) it.remove();
            }
            if (l.isEmpty()) lists.remove();
        }
    }

    /** 오래 보지 않은 잔의 기록을 지운다. */
    static void prune(long frame, long maxAge) {
        if (GLASSES.size() < 64) return;
        GLASSES.values().removeIf(g -> frame - g.frame > maxAge);
    }
}
