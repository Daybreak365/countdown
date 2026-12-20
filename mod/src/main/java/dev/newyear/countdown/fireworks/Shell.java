package dev.newyear.countdown.fireworks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 불꽃 한 발. 대본의 cue 하나와 시드에서 결정적으로 만들어지고, 어느 시각 t 의 모습이든 바로 계산한다.
 *
 * <h2>움직임 (공기 저항)</h2>
 * 별은 선형 공기 저항을 받는다: dv/dt = (v∞ − v) / τ, v∞ = 바람 + 중력·τ (다 느려진 뒤의 낙하 속도).
 * 해는 닫힌 꼴이다: p(e) = p0 + v0·A(e) + v∞·(e − A(e)), A(e) = τ(1 − e^(−e/τ)).
 * 같은 무리(group)의 별은 τ·v∞·시작 시각이 같아서 A 를 한 번만 구하면, 별 하나는 곱셈·덧셈 몇 번으로 끝난다.
 * 그래서 별을 매 틱 움직이지 않아도 되고, 늦게 들어와도·되감아도 같은 장면이 나온다.
 *
 * <h2>꼬리</h2>
 * 꼬리는 별이 지나온 자리(조금 전 시각의 위치)에 남은 불티다. 불티는 나온 뒤 처지므로(sparkFall)
 * 버들처럼 늘어진 모양이 저절로 생긴다.
 */
public final class Shell {
    static final int STROBE = 1, CRACKLE = 2, GLITTER = 4, SPLIT = 8;
    private static final float[] SPARK_GOLD = {1f, 0.62f, 0.26f};
    private static final float[] WARM_WHITE = {1f, 0.9f, 0.72f};
    private static final float[] FLASH = {1f, 0.95f, 0.86f};
    /** 다 타 가는 별·식은 꼬리 끝의 불씨 색. */
    private static final float[] EMBER = {1f, 0.36f, 0.09f};

    public final Cue cue;
    public final long seed;
    public final double tLaunch, tBreak;
    /** 빛이 다 꺼지는 시각, 연기까지 다 사라지는 시각. */
    public final double tVisualEnd, tEnd;
    /** 그리기 생략 판정용 경계 구 (세계 좌표). */
    public final double cx, cy, cz, boundR;
    /** 오르는 동안의 경계 구 (발사통~터지는 곳). 땅에서 쏘는 것은 위와 같다. */
    public final double liftX, liftY, liftZ, liftR;
    public final List<FwEvent> events;

    final boolean aerial;
    final double mx, my, mz, bx, by, bz;
    final float radius;
    final float[] mainColor;
    final double liftSec;
    final float liftHead, liftTail;
    final float flashI, flashSize, glowI;
    final boolean salute;
    final double windX, windZ;

    // 별 (구조체 배열)
    final List<Group> groups = new ArrayList<>();
    int n;
    double[] p0 = new double[96];
    float[] v0 = new float[96];
    float[] life = new float[32], changeAt = new float[32], size = new float[32], bright = new float[32], rank = new float[32], phase = new float[32];
    float[] colA = new float[96], colB = new float[96];
    int[] flags = new int[32];

    // 연기 (구조체 배열)
    int puffs;
    double[] sp = new double[48];
    float[] sv = new float[48];
    float[] sR0 = new float[16], sGrow = new float[16], sT0 = new float[16], sLife = new float[16], sAlpha = new float[16], sShade = new float[16], sRank = new float[16];


    static final class Group {
        double t0, tau, vix, viy, viz;
        float trail, trailI, sparkFall, warm, head;
        int from, to;
        float maxLife;
        final double[] a = new double[12], c = new double[12];

        void at(double e, int k) {
            if (e <= 0) {
                a[k] = 0;
                c[k] = 0;
                return;
            }
            double A = tau * (1.0 - Math.exp(-e / tau));
            a[k] = A;
            c[k] = e - A;
        }

        double A(double e) {
            return e <= 0 ? 0 : tau * (1.0 - Math.exp(-e / tau));
        }
    }

    // ------------------------------------------------------------------ 만들기

    public static Shell build(Cue cue, Site site, long showSeed, double windRight, double windFar) {
        long seed = cue.seed != 0 ? FwRandom.mix(cue.seed) : FwRandom.seed(showSeed, cue.index * 1_000_003L + cue.type.ordinal() * 31L + Double.doubleToLongBits(cue.t));
        return new Shell(cue, site, seed, windRight, windFar);
    }

    private Shell(Cue cue, Site site, long seed, double windRight, double windFar) {
        this.cue = cue;
        this.seed = seed;
        FwRandom rng = new FwRandom(seed);
        ShellType type = cue.type;
        double[] w = new double[3];
        site.dirToWorld(windRight, 0, windFar, w);
        this.windX = w[0];
        this.windZ = w[2];

        double[] m = new double[3];
        site.toWorld(cue.x, 0, cue.z, m);
        mx = m[0];
        my = m[1];
        mz = m[2];
        aerial = !type.ground;
        double h = cue.height();
        double off = h * Math.tan(Math.toRadians(Math.max(-60, Math.min(60, cue.tilt))));
        double az = Math.toRadians(cue.azimuth);
        double[] b = new double[3];
        if (aerial) site.toWorld(cue.x + off * Math.cos(az), h, cue.z + off * Math.sin(az), b);
        else b = m.clone();
        bx = b[0];
        by = b[1];
        bz = b[2];
        radius = (float) cue.radius();
        liftSec = cue.liftSeconds();
        tBreak = cue.t;
        tLaunch = aerial ? cue.t - liftSec : cue.t;
        salute = type == ShellType.SALUTE;

        float[] c1 = cue.color != null ? cue.color : FwColor.named(type.color);
        float[] c2 = cue.color2;
        mainColor = c2 == null ? c1 : FwColor.lerp(c1, c2, 0.5f, new float[3]);
        boolean glitter = cue.glitter != null ? cue.glitter : type.glitter;
        boolean tail = cue.tail || type == ShellType.PALM;
        liftHead = aerial ? (tail ? 1.25f : 0.55f) : 0f;
        liftTail = aerial ? (tail ? 1.0f : 0.35f) : 0f;

        double R = radius;
        double L = cue.burnSeconds();
        int count = cue.count > 0 ? cue.count : type.count;
        double windHeavy = 0.55, windLight = 1.0;
        int extraFlags = (cue.crackle ? CRACKLE : 0) | (cue.strobe ? STROBE : 0) | (glitter ? GLITTER : 0);
        float baseHead = (float) (type.headScale * (0.55 + R * 0.012));
        double inten = cue.intensity * type.brightness;

        switch (type) {
            case PEONY, CHRYSANTHEMUM, DAHLIA, WILLOW, KAMURO, BROCADE, CRACKLE, STROBE -> {
                int f = extraFlags | (type == ShellType.CRACKLE ? CRACKLE : 0) | (type == ShellType.STROBE ? STROBE : 0);
                double wf = (type == ShellType.WILLOW || type == ShellType.KAMURO) ? windLight : windHeavy;
                Group g = group(tBreak, type.tau, wf, type.fall, type.trail, type.trailIntensity, type.sparkFall,
                        type == ShellType.CHRYSANTHEMUM || type == ShellType.DAHLIA ? 0.55f : 0f, baseHead);
                double jit = type == ShellType.DAHLIA ? 0.08 : type == ShellType.PEONY ? 0.035 : 0.06;
                sphere(rng, g, count, R / type.tau, jit, 0.03, L, 0.12, c1, c2, cue.change, f, inten, 1f);
                if (cue.pistil != null) pistil(rng, cue.pistil, count, R, L, baseHead, inten, extraFlags & ~GLITTER);
            }
            case RING -> {
                double ang = Double.isNaN(cue.angle) ? rng.range(-35, 35) : cue.angle;
                Group g = group(tBreak, type.tau, windHeavy, type.fall, type.trail, type.trailIntensity, 0, 0f, baseHead);
                ring(rng, site, g, count, R, ang, rng.range(-25, 25), L, c1, c2, cue.change, extraFlags, inten, 0.25f);
                if (cue.pistil != null) pistil(rng, cue.pistil, 60, R, L, baseHead, inten, 0);
            }
            case SATURN -> {
                Group core = group(tBreak, type.tau, windHeavy, type.fall, type.trail, type.trailIntensity, 0, 0f, baseHead);
                sphere(rng, core, count, R * 0.55 / type.tau, 0.04, 0.03, L, 0.1, c1, null, cue.change, extraFlags, inten, 1f);
                double ang = Double.isNaN(cue.angle) ? rng.range(15, 35) : cue.angle;
                Group g = group(tBreak, type.tau, windHeavy, type.fall, type.trail * 1.5, type.trailIntensity, 0, 0f, baseHead * 0.95f);
                ring(rng, site, g, Math.max(36, count * 2 / 3), R * 1.05, ang, rng.range(-30, 30), L * 1.1,
                        c2 != null ? c2 : FwColor.named("gold"), null, null, extraFlags, inten, 0.2f);
            }
            case PALM -> {
                Group g = group(tBreak, type.tau, windHeavy, type.fall, type.trail, type.trailIntensity, type.sparkFall, 0.3f, baseHead);
                double spin = rng.next() * Math.PI * 2;
                for (int i = 0; i < count; i++) {
                    double a = spin + i * Math.PI * 2 / count + rng.range(-0.15, 0.15);
                    double el = Math.toRadians(rng.range(8, 55));
                    double dx = Math.cos(el) * Math.cos(a), dy = Math.sin(el), dz = Math.cos(el) * Math.sin(a);
                    double sp = R / type.tau * rng.jitter(1, 0.08);
                    star(g, bx, by, bz, dx * sp, dy * sp, dz * sp, L * rng.jitter(1, 0.08), c1, null, 2f,
                            (float) (baseHead * rng.jitter(1, 0.1)), (float) inten, 0f, rng, extraFlags | GLITTER);
                }
                close(g);
            }
            case CROSSETTE -> crossette(rng, count, R, L, c1, c2, baseHead, inten, extraFlags);
            case HORSETAIL -> {
                Group g = group(tBreak, type.tau, windHeavy, type.fall, type.trail, type.trailIntensity, type.sparkFall, 0.2f, baseHead);
                double[] d = new double[3];
                for (int i = 0; i < count; i++) {
                    cone(rng, 0, 1, 0, Math.toRadians(40), d);
                    double sp = R / type.tau * rng.jitter(0.8, 0.15);
                    star(g, bx, by, bz, d[0] * sp, d[1] * sp, d[2] * sp, L * rng.jitter(1, 0.1), pick(rng, c1, c2), cue.change, 0.6f,
                            (float) (baseHead * rng.jitter(1, 0.1)), (float) inten, 1f, rng, extraFlags);
                }
                close(g);
            }
            case SALUTE -> {
                Group g = group(tBreak, type.tau, windHeavy, type.fall, type.trail, type.trailIntensity, 0, 0f, baseHead);
                sphere(rng, g, count, R * 2.2 / type.tau, 0.2, 0.08, L, 0.3, FwColor.named("silver"), null, null, 0, inten, 1f);
            }
            case SHAPE -> shape(rng, site, R, L, c1, c2, cue.change, baseHead, inten, extraFlags);
            case COMET, FAN -> {
                int k = type == ShellType.COMET ? 1 : (cue.count > 0 ? cue.count : type.count);
                double spread = Double.isNaN(cue.spread) ? 70 : cue.spread;
                Group g = group(tBreak, 1.4, 0.3, 14 * 1.4, type.trail, type.trailIntensity, type.sparkFall, 0f, baseHead);
                for (int i = 0; i < k; i++) {
                    double lean = k == 1 ? 0 : -spread / 2 + spread * i / (k - 1);
                    double[] d = leanDir(site, cue.tilt, cue.azimuth, lean);
                    double vy = solveRise(g, h, d[1]);
                    double sp = vy / Math.max(0.2, d[1]);
                    double apex = apexTime(g, vy);
                    star(g, mx, my, mz, d[0] * sp, d[1] * sp, d[2] * sp, apex * 0.97, pick(rng, c1, c2), cue.change, 2f,
                            baseHead, (float) inten, 0f, rng, extraFlags | GLITTER);
                }
                close(g);
            }
            case MINE -> {
                Group g = group(tBreak, type.tau, windHeavy, type.fall, type.trail, type.trailIntensity, type.sparkFall, 0.25f, baseHead);
                double[] d = new double[3];
                double vyTop = solveRise(g, h, 1.0);
                double[] up = leanDir(site, cue.tilt, cue.azimuth, 0);
                for (int i = 0; i < count; i++) {
                    cone(rng, up[0], up[1], up[2], Math.toRadians(18), d);
                    double sp = vyTop * rng.range(0.6, 1.02) / Math.max(0.3, d[1]);
                    star(g, mx, my, mz, d[0] * sp, d[1] * sp, d[2] * sp, L * rng.jitter(1, 0.15), pick(rng, c1, c2), cue.change, 0.6f,
                            (float) (baseHead * rng.jitter(1, 0.1)), (float) inten, 1f, rng, extraFlags);
                }
                close(g);
            }
        }

        // 섬광·빛
        double sizeK = Math.sqrt(Math.max(4, R) / 32.0);
        flashI = (float) ((salute ? 7.0 : type.ground ? 0.6 : 2.2) * sizeK * cue.intensity);
        flashSize = (float) (salute ? R * 3.0 : type.ground ? 3.0 : R * 0.32);
        glowI = (float) (type.ground ? 0.35 : 0.85 * type.brightness * Math.pow(Math.max(8, count) / 100.0, 0.3) * cue.intensity);

        // 연기
        buildSmoke(rng, R);

        // 경계·끝
        float maxLife = 0;
        for (Group g : groups) maxLife = (float) Math.max(maxLife, (g.t0 - tBreak) + g.maxLife + g.trail);
        tVisualEnd = tBreak + maxLife + 0.9;
        double smokeEnd = tLaunch;
        for (int i = 0; i < puffs; i++) smokeEnd = Math.max(smokeEnd, sT0[i] + sLife[i]);
        tEnd = Math.max(tVisualEnd, smokeEnd);
        if (aerial) {
            cx = bx;
            cy = by - R * 0.3;
            cz = bz;
            boundR = R * 1.7 + 25;
            liftX = (mx + bx) * 0.5;
            liftY = (my + by) * 0.5;
            liftZ = (mz + bz) * 0.5;
            liftR = 0.5 * Math.sqrt((bx - mx) * (bx - mx) + (by - my) * (by - my) + (bz - mz) * (bz - mz)) + 15;
        } else {
            cx = mx;
            cy = my + h * 0.5;
            cz = mz;
            boundR = h * 0.8 + 20;
            liftX = cx;
            liftY = cy;
            liftZ = cz;
            liftR = boundR;
        }

        events = buildEvents(rng, glitter);
    }

    // ------------------------------------------------------------------ 별 무리 만들기

    private Group group(double t0, double tau, double windFactor, double fall, double trail, double trailI, double sparkFall, float warm, float head) {
        Group g = new Group();
        g.t0 = t0;
        g.tau = Math.max(0.05, tau);
        g.vix = windX * windFactor;
        g.viy = -fall;
        g.viz = windZ * windFactor;
        g.trail = (float) trail;
        g.trailI = (float) trailI;
        g.sparkFall = (float) sparkFall;
        g.warm = warm;
        g.head = head;
        g.from = n;
        g.to = n;
        groups.add(g);
        return g;
    }

    private void close(Group g) {
        g.to = n;
        float ml = 0;
        for (int i = g.from; i < g.to; i++) ml = Math.max(ml, life[i] + ((flags[i] & CRACKLE) != 0 ? 0.6f : 0f));
        g.maxLife = ml;
    }

    private void grow() {
        if (n < life.length) return;
        int cap = life.length * 2;
        p0 = java.util.Arrays.copyOf(p0, cap * 3);
        v0 = java.util.Arrays.copyOf(v0, cap * 3);
        colA = java.util.Arrays.copyOf(colA, cap * 3);
        colB = java.util.Arrays.copyOf(colB, cap * 3);
        life = java.util.Arrays.copyOf(life, cap);
        changeAt = java.util.Arrays.copyOf(changeAt, cap);
        size = java.util.Arrays.copyOf(size, cap);
        bright = java.util.Arrays.copyOf(bright, cap);
        rank = java.util.Arrays.copyOf(rank, cap);
        phase = java.util.Arrays.copyOf(phase, cap);
        flags = java.util.Arrays.copyOf(flags, cap);
    }

    /** rankScale: 0 = 세밀도를 낮춰도 절대 빼지 않는 별(글자·야자 가지), 1 = 보통. */
    private void star(Group g, double x, double y, double z, double vx, double vy, double vz, double lifeS, float[] a, float[] change,
                      float changeFrac, float head, float brightness, float rankScale, FwRandom rng, int fl) {
        grow();
        int i = n++;
        p0[i * 3] = x;
        p0[i * 3 + 1] = y;
        p0[i * 3 + 2] = z;
        v0[i * 3] = (float) vx;
        v0[i * 3 + 1] = (float) vy;
        v0[i * 3 + 2] = (float) vz;
        life[i] = (float) Math.max(0.05, lifeS);
        colA[i * 3] = a[0];
        colA[i * 3 + 1] = a[1];
        colA[i * 3 + 2] = a[2];
        float[] bcol = change != null ? change : a;
        colB[i * 3] = bcol[0];
        colB[i * 3 + 1] = bcol[1];
        colB[i * 3 + 2] = bcol[2];
        changeAt[i] = change != null ? (float) (changeFrac * rng.jitter(1, 0.04)) : 2f;
        size[i] = head;
        bright[i] = brightness;
        rank[i] = (float) (rng.next() * rankScale);
        phase[i] = (float) rng.next();
        flags[i] = fl;
        g.to = n;
    }

    private static float[] pick(FwRandom rng, float[] c1, float[] c2) {
        return c2 != null && rng.next() < 0.5 ? c2 : c1;
    }

    /** 고르게 퍼진 구(피보나치 나선) + 작은 흔들림. 실제 잘 만든 포탄처럼 빈틈 없이 둥글다. */
    private void sphere(FwRandom rng, Group g, int count, double speed, double speedJit, double dirJit, double L, double lifeJit,
                        float[] c1, float[] c2, float[] change, int fl, double inten, float rankScale) {
        double golden = Math.PI * (3.0 - Math.sqrt(5.0));
        double rot = rng.next() * Math.PI * 2;
        // 포탄마다 축을 돌려 매번 다른 무늬
        double ax = rng.range(-1, 1), ay = rng.range(-1, 1), az = rng.range(-1, 1);
        double al = Math.sqrt(ax * ax + ay * ay + az * az) + 1e-9;
        ax /= al;
        ay /= al;
        az /= al;
        double ang = rng.next() * Math.PI;
        double cs = Math.cos(ang), sn = Math.sin(ang);
        for (int i = 0; i < count; i++) {
            double yy = 1 - (i + 0.5) * 2.0 / count;
            double r = Math.sqrt(Math.max(0, 1 - yy * yy));
            double th = rot + golden * i;
            double x = Math.cos(th) * r, z = Math.sin(th) * r, y = yy;
            // 로드리게스 회전
            double dot = ax * x + ay * y + az * z;
            double rx = x * cs + (ay * z - az * y) * sn + ax * dot * (1 - cs);
            double ry = y * cs + (az * x - ax * z) * sn + ay * dot * (1 - cs);
            double rz = z * cs + (ax * y - ay * x) * sn + az * dot * (1 - cs);
            rx += rng.gauss() * dirJit;
            ry += rng.gauss() * dirJit;
            rz += rng.gauss() * dirJit;
            double l = Math.sqrt(rx * rx + ry * ry + rz * rz) + 1e-9;
            double sp = speed * rng.jitter(1, speedJit) / l;
            star(g, bx, by, bz, rx * sp, ry * sp, rz * sp, L * rng.jitter(1, lifeJit), pick(rng, c1, c2), change, 0.55f,
                    (float) (g.head * rng.jitter(1, 0.12)), (float) inten, rankScale, rng, fl);
        }
        close(g);
    }

    private void pistil(FwRandom rng, float[] color, int count, double R, double L, float head, double inten, int fl) {
        Group g = group(tBreak, 0.5, 0.5, 4.0, 0.1, 0.4, 0, 0f, head * 0.85f);
        sphere(rng, g, Math.max(16, count * 3 / 10), R * 0.42 / 0.5, 0.05, 0.03, L * 0.8, 0.1, color, null, null, fl, inten * 1.1, 1f);
    }

    /** 고리: 관객 정면 평면을 angle 만큼 눕히고 yawJit 만큼 돌린 평면 위의 원. */
    private void ring(FwRandom rng, Site site, Group g, int count, double R, double angleDeg, double yawJitDeg, double L,
                      float[] c1, float[] c2, float[] change, int fl, double inten, float rankScale) {
        double a = Math.toRadians(angleDeg), yj = Math.toRadians(yawJitDeg);
        // 평면의 두 축: u = 오른쪽(돌림 포함), w = 위쪽을 먼 쪽으로 a 만큼 눕힌 것
        double[] u = new double[3], w = new double[3];
        site.dirToWorld(Math.cos(yj), 0, Math.sin(yj), u);
        site.dirToWorld(-Math.sin(yj) * Math.sin(a), Math.cos(a), Math.cos(yj) * Math.sin(a), w);
        double phase0 = rng.next() * Math.PI * 2;
        for (int i = 0; i < count; i++) {
            double th = phase0 + i * Math.PI * 2 / count + rng.range(-0.02, 0.02);
            double dx = Math.cos(th) * u[0] + Math.sin(th) * w[0];
            double dy = Math.cos(th) * u[1] + Math.sin(th) * w[1];
            double dz = Math.cos(th) * u[2] + Math.sin(th) * w[2];
            double sp = R / g.tau * rng.jitter(1, 0.025);
            star(g, bx, by, bz, dx * sp, dy * sp, dz * sp, L * rng.jitter(1, 0.08), pick(rng, c1, c2), change, 0.55f,
                    (float) (g.head * rng.jitter(1, 0.08)), (float) inten, rankScale, rng, fl);
        }
        close(g);
    }

    private void crossette(FwRandom rng, int count, double R, double L, float[] c1, float[] c2, float baseHead, double inten, int fl) {
        ShellType t = ShellType.CROSSETTE;
        Group g = group(tBreak, t.tau, 0.55, t.fall, t.trail, t.trailIntensity, t.sparkFall, 0.2f, baseHead);
        sphere(rng, g, count, R * 0.6 / t.tau, 0.05, 0.05, L, 0.0, c1, null, null, fl | SPLIT, inten, 0.2f);
        // 모두 같은 순간에 네 갈래로 갈라진다
        double ts = L;
        Group kids = group(tBreak + ts, 0.55, 0.6, 5.0, t.trail, t.trailIntensity, t.sparkFall, 0.2f, baseHead * 0.85f);
        double Ap = g.A(ts), Cp = ts - Ap, ex = Math.exp(-ts / g.tau);
        for (int i = g.from; i < g.to; i++) {
            life[i] = (float) ts;
            double px = p0[i * 3] + v0[i * 3] * Ap + g.vix * Cp;
            double py = p0[i * 3 + 1] + v0[i * 3 + 1] * Ap + g.viy * Cp;
            double pz = p0[i * 3 + 2] + v0[i * 3 + 2] * Ap + g.viz * Cp;
            double vx = g.vix + (v0[i * 3] - g.vix) * ex;
            double vy = g.viy + (v0[i * 3 + 1] - g.viy) * ex;
            double vz = g.viz + (v0[i * 3 + 2] - g.viz) * ex;
            // 진행 방향에 수직인 두 축
            double l = Math.sqrt(vx * vx + vy * vy + vz * vz) + 1e-9;
            double fx = vx / l, fy = vy / l, fz = vz / l;
            double ux, uy, uz;
            if (Math.abs(fy) < 0.9) { ux = -fz; uy = 0; uz = fx; } else { ux = 1; uy = 0; uz = 0; }
            double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
            ux /= ul; uy /= ul; uz /= ul;
            double wx = fy * uz - fz * uy, wy = fz * ux - fx * uz, wz = fx * uy - fy * ux;
            double rot = rng.next() * Math.PI * 2;
            double ksp = R * 0.5 / 0.55;
            for (int k = 0; k < 4; k++) {
                double a = rot + k * Math.PI / 2;
                double dx = Math.cos(a) * ux + Math.sin(a) * wx, dy = Math.cos(a) * uy + Math.sin(a) * wy, dz = Math.cos(a) * uz + Math.sin(a) * wz;
                star(kids, px, py, pz, vx * 0.3 + dx * ksp, vy * 0.3 + dy * ksp, vz * 0.3 + dz * ksp, L * 1.25 * rng.jitter(1, 0.08),
                        c2 != null ? c2 : c1, null, 2f, (float) (kids.head * rng.jitter(1, 0.08)), (float) inten, 0.6f, rng, fl & ~SPLIT);
            }
        }
        close(g);
        close(kids);
    }

    private void shape(FwRandom rng, Site site, double R, double L, float[] c1, float[] c2, float[] change, float head, double inten, int fl) {
        List<double[]> pts = new ArrayList<>();
        double scale;
        FwDots dots = cue.dots;
        float[][] dotColor = null;
        float[] dotBright = null;
        if (dots != null) {
            double[] f = dots.frame();
            scale = 2 * R / f[2];
            if (dots.rgb != null) {
                dotColor = new float[dots.n][];
                dotBright = new float[dots.n];
            }
            for (int i = 0; i < dots.n; i++) {
                pts.add(new double[]{dots.x[i] - f[0], dots.y[i] - f[1]});
                if (dotColor != null) {
                    int c = dots.rgb[i];
                    float r = ((c >> 16) & 255) / 255f, gg = ((c >> 8) & 255) / 255f, b = (c & 255) / 255f;
                    float m = Math.max(r, Math.max(gg, b));
                    // 색(빛깔)과 밝기를 나눈다: 엔진의 색은 가장 센 채널이 1
                    dotColor[i] = m <= 0.001f ? new float[]{1, 1, 1} : new float[]{r / m, gg / m, b / m};
                    dotBright[i] = 0.5f + 0.5f * m;
                }
            }
            // 점이 촘촘하면 별 머리를 줄인다 (점끼리 뭉쳐 덩어리로 보이지 않게)
            head = (float) (head * Math.max(0.55, Math.min(1.0, scale / 2.6)));
        } else if (cue.text != null) {
            pts = FwFont.points(cue.text);
            scale = 2 * R / FwFont.width(cue.text);
        } else {
            String s = cue.shape == null ? "heart" : cue.shape;
            int k = cue.count > 0 ? cue.count : 64;
            switch (s) {
                case "star" -> {
                    for (int i = 0; i < 10; i++) {
                        double a0 = Math.PI / 2 + i * Math.PI / 5, a1 = Math.PI / 2 + (i + 1) * Math.PI / 5;
                        double r0 = i % 2 == 0 ? 1 : 0.42, r1 = i % 2 == 0 ? 0.42 : 1;
                        int seg = k / 10;
                        for (int j = 0; j < seg; j++) {
                            double f = j / (double) seg;
                            pts.add(new double[]{(1 - f) * r0 * Math.cos(a0) + f * r1 * Math.cos(a1), (1 - f) * r0 * Math.sin(a0) + f * r1 * Math.sin(a1)});
                        }
                    }
                }
                case "smile" -> {
                    for (int i = 0; i < k * 6 / 10; i++) {
                        double a = i * Math.PI * 2 / (k * 6 / 10);
                        pts.add(new double[]{Math.cos(a), Math.sin(a)});
                    }
                    pts.add(new double[]{-0.35, 0.3});
                    pts.add(new double[]{0.35, 0.3});
                    pts.add(new double[]{-0.35, 0.4});
                    pts.add(new double[]{0.35, 0.4});
                    for (int i = 0; i <= 10; i++) {
                        double a = Math.PI * (1.15 + 0.7 * i / 10.0);
                        pts.add(new double[]{0.55 * Math.cos(a), 0.55 * Math.sin(a) + 0.05});
                    }
                }
                case "ring", "circle" -> {
                    for (int i = 0; i < k; i++) {
                        double a = i * Math.PI * 2 / k;
                        pts.add(new double[]{Math.cos(a), Math.sin(a)});
                    }
                }
                default -> { // heart
                    for (int i = 0; i < k; i++) {
                        double a = i * Math.PI * 2 / k;
                        double x = 16 * Math.pow(Math.sin(a), 3);
                        double y = 13 * Math.cos(a) - 5 * Math.cos(2 * a) - 2 * Math.cos(3 * a) - Math.cos(4 * a);
                        pts.add(new double[]{x / 17.0, (y + 3) / 17.0});
                    }
                }
            }
            scale = R;
        }
        double roll = Math.toRadians(Double.isNaN(cue.angle) ? 0 : cue.angle);
        double cr = Math.cos(roll), sr = Math.sin(roll);
        Group g = group(tBreak, ShellType.SHAPE.tau, 0.5, ShellType.SHAPE.fall, ShellType.SHAPE.trail, ShellType.SHAPE.trailIntensity, 0, 0f, head);
        double[] d = new double[3];
        for (int i = 0; i < pts.size(); i++) {
            double[] p = pts.get(i);
            double x = (p[0] * cr - p[1] * sr) * scale, y = (p[0] * sr + p[1] * cr) * scale;
            double depth = rng.gauss() * R * 0.015;
            site.dirToWorld(x, y, depth, d);
            double tau = g.tau;
            float[] col = dotColor != null ? dotColor[i] : pick(rng, c1, c2);
            float bright = (float) (dotBright != null ? inten * dotBright[i] : inten);
            star(g, bx, by, bz, d[0] / tau, d[1] / tau, d[2] / tau, L * rng.jitter(1, 0.05), col, dotColor != null ? null : change, 0.72f,
                    (float) (head * rng.jitter(1, 0.06)), bright, 0f, rng, fl);
        }
        close(g);
    }

    /** 위쪽(0,1,0)을 cue 의 tilt/azimuth 로 기울이고, 다시 관객이 보는 좌우로 lean 만큼 기울인 방향. */
    private double[] leanDir(Site site, double tiltDeg, double azDeg, double leanDeg) {
        double t = Math.toRadians(tiltDeg), a = Math.toRadians(azDeg), l = Math.toRadians(leanDeg);
        double right = Math.sin(t) * Math.cos(a), far = Math.sin(t) * Math.sin(a), up = Math.cos(t);
        // 좌우 기울임 (먼 쪽 축을 중심으로 회전)
        double r2 = right * Math.cos(l) + up * Math.sin(l);
        double u2 = -right * Math.sin(l) + up * Math.cos(l);
        double[] out = new double[3];
        site.dirToWorld(r2, u2, far, out);
        double len = Math.sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]);
        out[0] /= len;
        out[1] /= len;
        out[2] /= len;
        return out;
    }

    private static void cone(FwRandom rng, double ax, double ay, double az, double half, double[] out) {
        double cosMax = Math.cos(half);
        double z = cosMax + (1 - cosMax) * rng.next();
        double phi = rng.next() * Math.PI * 2;
        double r = Math.sqrt(Math.max(0, 1 - z * z));
        // 축 (ax, ay, az) 기준 직교 기저
        double ux, uy, uz;
        if (Math.abs(ay) < 0.9) { ux = az; uy = 0; uz = -ax; } else { ux = 1; uy = 0; uz = 0; }
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        double wx = ay * uz - az * uy, wy = az * ux - ax * uz, wz = ax * uy - ay * ux;
        out[0] = ax * z + (ux * Math.cos(phi) + wx * Math.sin(phi)) * r;
        out[1] = ay * z + (uy * Math.cos(phi) + wy * Math.sin(phi)) * r;
        out[2] = az * z + (uz * Math.cos(phi) + wz * Math.sin(phi)) * r;
    }

    /** 공기 저항이 있을 때 높이 h 까지 오르는 처음 세로 속도 (이분법). */
    static double solveRise(Group g, double h, double dirY) {
        double lo = 0, hi = 400;
        for (int it = 0; it < 50; it++) {
            double mid = (lo + hi) / 2;
            if (maxRise(g, mid) < h) lo = mid; else hi = mid;
        }
        return (lo + hi) / 2;
    }

    static double maxRise(Group g, double vy) {
        double te = apexTime(g, vy);
        double A = g.A(te);
        return vy * A + g.viy * (te - A);
    }

    static double apexTime(Group g, double vy) {
        if (g.viy >= 0 || vy <= 0) return 0;
        return g.tau * Math.log((vy - g.viy) / -g.viy);
    }

    private void buildSmoke(FwRandom rng, double R) {
        if (aerial) {
            int nb = (int) Math.max(6, Math.min(26, R * 0.55));
            if (salute) nb = 5;
            double[] d = new double[3];
            for (int i = 0; i < nb; i++) {
                rng.unitSphere(d);
                double r = R * (i == 0 ? 0 : rng.range(0.35, 0.7));
                if (salute) r = rng.range(0, 3);
                puff(bx + d[0] * r, by + d[1] * r * 0.8, bz + d[2] * r, tBreak + rng.range(0.1, 0.5),
                        salute ? 3.5 : R * 0.15, salute ? 1.8 : R * 0.085, rng.range(26, 42), salute ? 0.2 : 0.085, salute ? 0.5f : 0.15f,
                        windX * 0.85, 0.22, windZ * 0.85, rng);
            }
            // 오른 길에 남은 가는 연기
            for (int i = 0; i < 3; i++) {
                double f = 0.15 + i * 0.28;
                double e = 1 - (1 - f) * (1 - f);
                puff(mx + (bx - mx) * e, my + (by - my) * e, mz + (bz - mz) * e, tLaunch + liftSec * f, 1.0, 0.9, rng.range(9, 14), 0.06, 0f,
                        windX * 0.9, 0.15, windZ * 0.9, rng);
            }
        }
        // 발사통 연기
        int nm = aerial ? 2 : 4;
        for (int i = 0; i < nm; i++) {
            puff(mx + rng.range(-1, 1), my + 1.0 + i * 1.2, mz + rng.range(-1, 1), tLaunch + i * 0.12, 1.4, 1.5, rng.range(10, 16),
                    aerial ? 0.18 : 0.13, 0.45f, windX * 0.8, 0.35, windZ * 0.8, rng);
        }
    }

    private void puff(double x, double y, double z, double t0, double r0, double grow, double lifeS, double alpha, float shade,
                      double dx, double dy, double dz, FwRandom rng) {
        if (puffs >= sR0.length) {
            int cap = sR0.length * 2;
            sp = java.util.Arrays.copyOf(sp, cap * 3);
            sv = java.util.Arrays.copyOf(sv, cap * 3);
            sR0 = java.util.Arrays.copyOf(sR0, cap);
            sGrow = java.util.Arrays.copyOf(sGrow, cap);
            sT0 = java.util.Arrays.copyOf(sT0, cap);
            sLife = java.util.Arrays.copyOf(sLife, cap);
            sAlpha = java.util.Arrays.copyOf(sAlpha, cap);
            sShade = java.util.Arrays.copyOf(sShade, cap);
            sRank = java.util.Arrays.copyOf(sRank, cap);
        }
        int i = puffs++;
        sp[i * 3] = x;
        sp[i * 3 + 1] = y;
        sp[i * 3 + 2] = z;
        sv[i * 3] = (float) (dx * rng.jitter(1, 0.15));
        sv[i * 3 + 1] = (float) (dy * rng.jitter(1, 0.3));
        sv[i * 3 + 2] = (float) (dz * rng.jitter(1, 0.15));
        sR0[i] = (float) r0;
        sGrow[i] = (float) grow;
        sT0[i] = (float) t0;
        sLife[i] = (float) lifeS;
        sAlpha[i] = (float) alpha;
        sShade[i] = shade;
        sRank[i] = i == 0 ? 0f : (float) rng.next();
    }

    private List<FwEvent> buildEvents(FwRandom rng, boolean glitter) {
        List<FwEvent> ev = new ArrayList<>();
        ShellType t = cue.type;
        double R = radius;
        float big = (float) Math.min(1.6, 0.55 + R / 55.0);
        float low = (float) Math.max(0.6, Math.min(1.3, 1.25 - R / 160.0));
        if (aerial) {
            ev.add(new FwEvent(tLaunch, FwEvent.Kind.LIFT, mx, my + 1, mz, 0.85f, (float) rng.range(0.9, 1.1)));
            if (cue.whistle) ev.add(new FwEvent(tLaunch + 0.08, FwEvent.Kind.WHISTLE, mx, my + 6, mz, 0.7f, (float) rng.range(0.92, 1.08)));
            if (salute) {
                ev.add(new FwEvent(tBreak, FwEvent.Kind.SALUTE, bx, by, bz, 1.0f, (float) rng.range(0.92, 1.05)));
            } else {
                ev.add(new FwEvent(tBreak, FwEvent.Kind.BURST, bx, by, bz, big, (float) (low * rng.range(0.94, 1.06))));
            }
        } else {
            ev.add(new FwEvent(tBreak, FwEvent.Kind.COMET, mx, my + 1, mz, 0.8f, (float) rng.range(0.9, 1.1)));
        }
        if (glitter || t == ShellType.WILLOW || t == ShellType.KAMURO || t == ShellType.BROCADE) {
            double at = aerial ? tBreak + 0.35 : tBreak + 0.2;
            ev.add(new FwEvent(at, FwEvent.Kind.HISS, bx, aerial ? by - R * 0.3 : my + cue.height() * 0.6, bz, 0.55f * big, (float) rng.range(0.9, 1.1)));
        }
        boolean crackles = cue.crackle || t == ShellType.CRACKLE;
        if (crackles && n > 0) {
            double mean = 0;
            for (int i = 0; i < n; i++) mean += life[i];
            mean /= n;
            ev.add(new FwEvent(tBreak + mean + 0.05, FwEvent.Kind.CRACKLE, bx, by - 3, bz, 0.75f * big, (float) rng.range(0.92, 1.08)));
        }
        if (t == ShellType.CROSSETTE) {
            ev.add(new FwEvent(tBreak + cue.burnSeconds(), FwEvent.Kind.CRACKLE, bx, by, bz, 0.45f, 1.35f));
        }
        ev.sort((a, b) -> Double.compare(a.time(), b.time()));
        return Collections.unmodifiableList(ev);
    }

    // ------------------------------------------------------------------ 그리기 (프레임마다)

    public boolean started(double t) {
        return t >= tLaunch;
    }

    /** 하늘에서 터지는 포탄인지 (땅에서 쏘는 혜성·부채가 아니면). */
    public boolean aerial() {
        return aerial;
    }

    /** 터지는 자리(세계 좌표)와 별이 퍼지는 반지름. */
    public double burstX() {
        return bx;
    }

    public double burstY() {
        return by;
    }

    public double burstZ() {
        return bz;
    }

    public float burstRadius() {
        return radius;
    }

    /** 주 색 (r, g, b). */
    public float[] color() {
        return mainColor.clone();
    }

    /** 시각 t 에 오르는 포탄 머리의 자리 (오르기 전이면 발사통, 지나면 터지는 곳). */
    public void liftPos(double t, double[] out) {
        double u = Math.max(0, Math.min(1, (t - tLaunch) / liftSec));
        double e = 1 - (1 - u) * (1 - u);
        out[0] = mx + (bx - mx) * e;
        out[1] = my + (by - my) * e;
        out[2] = mz + (bz - mz) * e;
    }

    /** 아직 오르는 중인지 (그리는 것이 {@link #liftR} 구 안에 있다). */
    public boolean lifting(double t) {
        return aerial && t < tBreak;
    }

    /** 빛나는 것(오르는 포탄, 섬광, 별, 꼬리, 반짝이, 타닥). */
    public void collect(double t, FwSink s, FwLod lod) {
        if (t < tLaunch || t > tVisualEnd) return;
        if (aerial && t < tBreak) collectLift(t, s, lod);
        if (t >= tBreak) {
            collectBreak(t, s);
            collectStars(t, s, lod);
        }
    }

    /** 빛만 (그리지 않을 때도 땅·연기를 비추도록). */
    public void collectLight(double t, FwSink s) {
        if (t < tLaunch || t > tVisualEnd) return;
        if (aerial && t < tBreak) {
            double u = (t - tLaunch) / liftSec;
            double e = 1 - (1 - u) * (1 - u);
            s.light(mx + (bx - mx) * e, my + (by - my) * e, mz + (bz - mz) * e, 1f, 0.75f, 0.45f, 0.25f * liftHead, 30f);
        } else if (t >= tBreak) {
            lightAt(t - tBreak, s);
        }
    }

    private void collectLift(double t, FwSink s, FwLod lod) {
        double u = (t - tLaunch) / liftSec;
        double e = 1 - (1 - u) * (1 - u);
        double hx = mx + (bx - mx) * e, hy = my + (by - my) * e, hz = mz + (bz - mz) * e;
        float fl = 0.85f + 0.3f * FwRandom.hash01(seed, (long) (t * 30));
        s.glow(hx, hy, hz, 1f, 0.72f, 0.42f, liftHead * fl, 0.5f + liftHead * 0.25f);
        s.light(hx, hy, hz, 1f, 0.75f, 0.45f, 0.25f * liftHead, 30f);
        // 꼬리: 조금 전 자리들
        int segs = Math.max(1, Math.min(4, lod.trailSegments));
        double back = 0.32 / liftSec;
        double px = hx, py = hy, pz = hz;
        float pi = liftTail * 0.9f;
        for (int k = 1; k <= segs; k++) {
            double uk = Math.max(0, u - back * k / segs);
            double ek = 1 - (1 - uk) * (1 - uk);
            double qx = mx + (bx - mx) * ek, qy = my + (by - my) * ek, qz = mz + (bz - mz) * ek;
            float qi = liftTail * 0.9f * (1f - k / (float) segs);
            s.streak(px, py, pz, qx, qy, qz, 1f, 0.6f, 0.25f, pi, qi, 0.22f);
            px = qx;
            py = qy;
            pz = qz;
            pi = qi;
        }
        // 흩날리는 불티
        double dt = 0.025, sparkLife = liftTail > 0.6f ? 0.75 : 0.45;
        int j1 = (int) Math.floor((t - tLaunch) / dt);
        int j0 = Math.max(0, (int) Math.ceil((t - tLaunch - sparkLife) / dt));
        for (int j = j0; j <= j1; j++) {
            if (FwRandom.hash01(seed ^ 0x51ED, j) >= lod.liftSparks) continue;
            double ej = tLaunch + j * dt;
            double age = t - ej;
            if (age < 0 || age >= sparkLife) continue;
            double uj = (ej - tLaunch) / liftSec;
            double fj = 1 - (1 - uj) * (1 - uj);
            double vfac = 2 * (1 - uj) / liftSec;   // 경로 속도 비율
            float r1 = FwRandom.hash01(seed, j * 3L), r2 = FwRandom.hash01(seed, j * 3L + 1), r3 = FwRandom.hash01(seed, j * 3L + 2);
            double x = mx + (bx - mx) * fj + (bx - mx) * vfac * 0.1 * age + (r1 - 0.5) * 3 * age + windX * age;
            double y = my + (by - my) * fj + (by - my) * vfac * 0.1 * age - 4.5 * age * age + (r2 - 0.5) * 2 * age;
            double z = mz + (bz - mz) * fj + (bz - mz) * vfac * 0.1 * age + (r3 - 0.5) * 3 * age + windZ * age;
            float k = (float) Math.pow(1 - age / sparkLife, 1.5);
            float tw = FwRandom.hash01(seed + j, (long) (t * 24)) > 0.3f ? 1f : 0.3f;
            s.glow(x, y, z, 1f, 0.6f, 0.25f, liftTail * 0.9f * k * tw, 0.22f);
        }
    }

    private void lightAt(double e, FwSink s) {
        float f = flash(e);
        float g = starGlow(e);
        if (f + g < 0.01f) return;
        float wf = f / (f + g + 1e-6f);
        float r = mainColor[0] + (FLASH[0] - mainColor[0]) * wf;
        float gg = mainColor[1] + (FLASH[1] - mainColor[1]) * wf;
        float b = mainColor[2] + (FLASH[2] - mainColor[2]) * wf;
        s.light(bx, by, bz, r, gg, b, f * 0.6f + g, radius * 3.5f + 20f);
    }

    private float flash(double e) {
        if (e < 0) return 0;
        double tauF = salute ? 0.09 : 0.05;
        return e > 0.5 ? 0f : (float) (flashI * Math.exp(-e / tauF));
    }

    private float starGlow(double e) {
        double L = cue.burnSeconds();
        if (cue.type == ShellType.CROSSETTE) L *= 2.2;
        if (L <= 1e-6 || e < 0 || e > L * 1.15) return 0;   // 탈 시간이 없는 것(혜성 등)은 0/0 이 되지 않게
        double ramp = Math.min(1, e / 0.12);
        double fade = e < L * 0.75 ? 1 : Math.max(0, 1 - (e - L * 0.75) / (L * 0.4));
        return (float) (glowI * ramp * fade);
    }

    private void collectBreak(double t, FwSink s) {
        double e = t - tBreak;
        float f = flash(e);
        if (f > 0.02f) {
            float sz = (float) (flashSize * (0.7 + Math.min(1.0, e * 6)));
            s.glow(bx, by, bz, FLASH[0], FLASH[1], FLASH[2], Math.min(4f, f), sz);
        }
        if (salute && e < 0.1) s.skyFlash(bx, by, bz, Math.min(1f, flashI / 7f));
        float g = starGlow(e);
        // 공기와 연기가 빛을 받아 번지는 큰 무리(헤이즈)
        float haze = f * 0.05f + g * 0.04f;
        if (haze > 0.004f && aerial) {
            float wf = f / (f + g + 1e-6f);
            s.glow(bx, by - radius * 0.1, bz,
                    mainColor[0] + (1 - mainColor[0]) * wf * 0.5f, mainColor[1] + (1 - mainColor[1]) * wf * 0.5f, mainColor[2] + (1 - mainColor[2]) * wf * 0.5f,
                    haze, radius * 2.4f);
        }
        lightAt(e, s);
    }

    private void collectStars(double t, FwSink s, FwLod lod) {
        float comp = lod.compensation();
        float[] col = new float[3];
        for (Group g : groups) {
            double e = t - g.t0;
            if (e < 0 || e > g.maxLife + g.trail + 0.1) continue;
            int segs = g.trail <= 0.02f ? 0 : Math.max(1, Math.min(Math.min(11, lod.trailSegments), Math.round(g.trail / 0.12f)));
            double dt = segs == 0 ? 0 : g.trail / segs;
            for (int k = 0; k <= segs; k++) g.at(e - k * dt, k);
            for (int i = g.from; i < g.to; i++) {
                if (!lod.keep(rank[i])) continue;
                float L = life[i];
                int fl = flags[i];
                double tailAfter = Math.max(g.trail, (fl & CRACKLE) != 0 ? 0.6 : 0.0);
                if (e > L + tailAfter) continue;
                int i3 = i * 3;
                double ox = p0[i3], oy = p0[i3 + 1], oz = p0[i3 + 2];
                float vx = v0[i3], vy = v0[i3 + 1], vz = v0[i3 + 2];
                float x = (float) (e / L);
                // 색 (바뀌는 별)
                float ca = changeAt[i];
                if (ca < 1.5f) {
                    float m = smooth(ca - 0.05f, ca + 0.05f, Math.min(1f, x));
                    col[0] = colA[i3] + (colB[i3] - colA[i3]) * m;
                    col[1] = colA[i3 + 1] + (colB[i3 + 1] - colA[i3 + 1]) * m;
                    col[2] = colA[i3 + 2] + (colB[i3 + 2] - colA[i3 + 2]) * m;
                } else {
                    col[0] = colA[i3];
                    col[1] = colA[i3 + 1];
                    col[2] = colA[i3 + 2];
                }
                float base = bright[i] * comp;
                boolean alive = e <= L;
                // 색 온도: 켜지는 순간 흰빛 → 고유색 → 다 탈 무렵 불씨색
                if (lod.temperature) {
                    float hot = (float) Math.exp(-e / 0.09) * 0.85f;
                    float cool = smooth(0.7f, 1.02f, x) * 0.8f;
                    for (int c = 0; c < 3; c++) {
                        float v = col[c] + (1f - col[c]) * hot;
                        col[c] = v + (EMBER[c] - v) * cool;
                    }
                }
                double hx = ox + vx * g.a[0] + g.vix * g.c[0];
                double hy = oy + vy * g.a[0] + g.viy * g.c[0];
                double hz = oz + vz * g.a[0] + g.viz * g.c[0];
                if (alive) {
                    float in = base * headCurve(e, x, phase[i], fl);
                    if (in > 0.003f) s.glow(hx, hy, hz, col[0], col[1], col[2], in, size[i]);
                }
                // 꼬리
                if (segs > 0 && g.trailI > 0) {
                    float tr = col[0] + (SPARK_GOLD[0] - col[0]) * g.warm;
                    float tg = col[1] + (SPARK_GOLD[1] - col[1]) * g.warm;
                    float tb = col[2] + (SPARK_GOLD[2] - col[2]) * g.warm;
                    double px = 0, py = 0, pz = 0;
                    float pin = 0;
                    boolean have = false;
                    float steady = base * g.trailI * (alive ? 1f : 0.85f);
                    for (int k = 0; k <= segs; k++) {
                        double raw = e - k * dt;
                        double sk = Math.max(0, raw);   // 0 보다 앞이면 터진 자리 (g.at 도 0 으로 묶는다)
                        double age = e - sk;
                        if (sk > L) {                   // 별이 다 탄 뒤라 불티가 없던 구간
                            have = false;
                            continue;
                        }
                        double qx = ox + vx * g.a[k] + g.vix * g.c[k];
                        double qy = oy + vy * g.a[k] + g.viy * g.c[k] - 0.5 * g.sparkFall * age * age;
                        double qz = oz + vz * g.a[k] + g.viz * g.c[k];
                        float fade = (float) Math.pow(Math.max(0, 1 - age / g.trail), 1.6);
                        float qin = steady * fade * (k == 0 ? 0.9f : 1f) * Math.min(1f, (float) sk / 0.08f + 0.2f);
                        if (have && lod.temperature) {
                            // 꼬리 마디는 흘린 지 오래될수록 붉은 불씨로 식는다
                            float cool = (float) Math.min(1, Math.max(0, age - dt * 0.5) / Math.max(0.05, g.trail)) * 0.75f;
                            s.streak(px, py, pz, qx, qy, qz, tr + (EMBER[0] - tr) * cool, tg + (EMBER[1] - tg) * cool,
                                    tb + (EMBER[2] - tb) * cool, pin, qin, size[i] * 0.34f);
                        } else if (have) {
                            s.streak(px, py, pz, qx, qy, qz, tr, tg, tb, pin, qin, size[i] * 0.34f);
                        }
                        px = qx;
                        py = qy;
                        pz = qz;
                        pin = qin;
                        have = true;
                        if (raw <= 0) break;            // 터진 자리까지 왔다
                    }
                }
                // 반짝이 불티
                if ((fl & GLITTER) != 0 && lod.glitter > 0) {
                    double gl = 0.55;
                    for (int j = 0; j < lod.glitter; j++) {
                        float h0 = FwRandom.hash01(seed + i, j);
                        double a = ((h0 + e / gl) % 1.0) * gl;
                        double sk = e - a;
                        if (sk < 0 || sk > L) continue;
                        double A = g.A(sk), C = sk - A;
                        float r1 = FwRandom.hash01(seed + i * 7L, j * 3L + 1) - 0.5f, r2 = FwRandom.hash01(seed + i * 7L, j * 3L + 2) - 0.5f;
                        double qx = ox + vx * A + g.vix * C + r1 * 1.4 * a;
                        double qy = oy + vy * A + g.viy * C - 0.5 * 3.5 * a * a;
                        double qz = oz + vz * A + g.viz * C + r2 * 1.4 * a;
                        long cycle = (long) Math.floor(h0 * 977 + e / gl);
                        float tw = FwRandom.hash01(seed + i * 13L + j, (long) (t * 22)) > 0.35f ? 1f : 0.12f;
                        float in = base * 1.5f * (float) Math.exp(-a * 5.0) * tw * (FwRandom.hash01(cycle, i) > 0.15f ? 1f : 0f);
                        if (in > 0.01f) s.glow(qx, qy, qz, WARM_WHITE[0], WARM_WHITE[1], WARM_WHITE[2], in, size[i] * 0.42f);
                    }
                }
                // 타닥 (다 탄 별이 작게 여러 번 터진다)
                if (!alive && (fl & CRACKLE) != 0 && lod.crackle > 0) {
                    double A = g.A(L), C = L - A;
                    double ex = ox + vx * A + g.vix * C, ey = oy + vy * A + g.viy * C, ez = oz + vz * A + g.viz * C;
                    for (int j = 0; j < lod.crackle; j++) {
                        double tp = L + FwRandom.hash01(seed + i * 31L, j) * 0.5;
                        double de = e - tp;
                        if (de < 0 || de > 0.07) continue;
                        float r1 = FwRandom.hash01(seed + i * 17L, j * 3L) - 0.5f, r2 = FwRandom.hash01(seed + i * 17L, j * 3L + 1) - 0.5f, r3 = FwRandom.hash01(seed + i * 17L, j * 3L + 2) - 0.5f;
                        s.glow(ex + r1 * 3.2, ey + r2 * 3.2 - de * 4, ez + r3 * 3.2, 1f, 0.93f, 0.78f, 2.6f * (float) (1 - de / 0.07) * comp, size[i] * 0.75f);
                    }
                }
                // 십자 분열 순간의 작은 섬광
                if ((fl & SPLIT) != 0 && e > L && e < L + 0.09) {
                    double A = g.A(L), C = L - A;
                    s.glow(ox + vx * A + g.vix * C, oy + vy * A + g.viy * C, oz + vz * A + g.viz * C,
                            1f, 0.95f, 0.85f, 2.2f * (float) (1 - (e - L) / 0.09), size[i] * 1.3f);
                }
            }
        }
    }

    /** 별 머리 밝기: 점화 순간 번쩍 → 고르게 타다 일렁임 → 끝에서 사그라짐. */
    private float headCurve(double e, float x, float ph, int fl) {
        float ign = e < 0.05 ? (float) (e / 0.05) * 1.6f : 1f + 0.6f * (float) Math.exp(-(e - 0.05) / 0.05);
        float burn = x < 0.78f ? 1f - x * 0.18f : (float) Math.pow(Math.max(0, 1 - (x - 0.78f) / 0.22f), 1.3) * 0.86f;
        float flick = 0.86f + 0.14f * FwRandom.hash01((long) (ph * 1_000_000), (long) (e * 14));
        float v = ign * burn * flick;
        if ((fl & STROBE) != 0) {
            double c = (ph + e * 11.0) % 1.0;
            v *= c < 0.32 ? 1.7f : 0.04f;
        }
        return v;
    }

    private static float smooth(float a, float b, float x) {
        float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    /** 연기. 빛과 따로 그린다(반투명이라 먼저 그려야 한다). */
    public void collectSmoke(double t, FwSink s, FwLod lod) {
        if (lod.smoke <= 0 || t < tLaunch) return;
        for (int i = 0; i < puffs; i++) {
            if (sRank[i] >= lod.smoke) continue;
            double age = t - sT0[i];
            if (age < 0 || age > sLife[i]) continue;
            double x = sp[i * 3] + sv[i * 3] * age;
            double y = sp[i * 3 + 1] + sv[i * 3 + 1] * age;
            double z = sp[i * 3 + 2] + sv[i * 3 + 2] * age;
            float r = (float) (sR0[i] + (sGrow[i] * Math.sqrt(age) + 0.25 * age) * lod.smokeGrow);
            float a = (float) (sAlpha[i] * Math.min(1, age / 0.7) * Math.pow(1 - age / sLife[i], lod.smokeFade));
            float shade = (float) (sShade[i] * Math.exp(-age / 0.35));
            if (a > 0.002f) s.smoke(x, y, z, r, a, shade, i * 7 + (int) (seed & 0xFF));
        }
    }

    public int starCount() {
        return n;
    }

    public int puffCount() {
        return puffs;
    }

    /** 시험용: 별 i 의 시각 e(터진 뒤 초) 위치. */
    double[] starPos(int i, double e) {
        for (Group g : groups) {
            if (i >= g.from && i < g.to) {
                double ee = e - (g.t0 - tBreak);
                double A = g.A(ee), C = Math.max(0, ee) - A;
                return new double[]{p0[i * 3] + v0[i * 3] * A + g.vix * C, p0[i * 3 + 1] + v0[i * 3 + 1] * A + g.viy * C, p0[i * 3 + 2] + v0[i * 3 + 2] * A + g.viz * C};
            }
        }
        return null;
    }
}
