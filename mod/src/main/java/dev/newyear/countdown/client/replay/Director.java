package dev.newyear.countdown.client.replay;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * 감독: 기록된 구간을 여러 장면으로 나누고, 장면마다 카메라 자리를 고른다.
 *
 * <ul>
 * <li>장면 길이는 불꽃이 잦을수록 짧다 (2.6 ~ 7초).</li>
 * <li>장면을 바꾸는 때는 큰 불꽃이 터지기 0.35초 전을 고른다: 새 장면이 터지는 순간으로 열린다.</li>
 * <li>장면마다 아홉 종류 카메라를 여러 개 만들어 보고, 그 동안 화면 안에 들어오는 불꽃(크기·밝기·자리), 사람, 스파클러를
 *     점수로 매긴다. 카메라가 블록 속이거나 보려는 것이 가려지면 버리고, 같은 종류가 이어지면 깎는다.</li>
 * <li>대부분 바로 자르고, 불꽃이 뜸한 곳에서는 가끔 0.9초 동안 겹쳐 바꾼다. 처음은 어둠에서 밝아지고 끝은 어두워진다.</li>
 * </ul>
 */
final class Director {
    /** 영상의 장면 목록. */
    static final class Plan {
        final List<Shot> shots = new ArrayList<>();
        /** 장면마다 앞 장면에서 겹쳐 넘어오는 시간 (0 = 바로 자름). */
        final List<Double> dissolve = new ArrayList<>();
        final double t0, t1;
        double fadeIn = 1.0, fadeOut = 2.0;

        Plan(double t0, double t1) {
            this.t0 = t0;
            this.t1 = t1;
        }

        /** 시각 t 에 그릴 장면: [주 장면, 섞을 장면(-1 = 없음)], w[0] = 섞을 장면의 몫. */
        int[] at(double t, double[] w) {
            int i = 0;
            while (i + 1 < shots.size() && t >= shots.get(i + 1).start) i++;
            w[0] = 0;
            if (i + 1 < shots.size()) {
                double d = dissolve.get(i + 1), b = shots.get(i + 1).start;
                if (d > 0 && t > b - d / 2) {
                    w[0] = (t - (b - d / 2)) / d;
                    return new int[]{i, i + 1};
                }
            }
            if (i > 0) {
                double d = dissolve.get(i), b = shots.get(i).start;
                if (d > 0 && t < b + d / 2) {
                    w[0] = 1 - (t - (b - d / 2)) / d;
                    return new int[]{i, i - 1};
                }
            }
            return new int[]{i, -1};
        }

        /** 처음·끝 어둠 (0..1). */
        float fade(double t) {
            double a = Math.min(1, Math.max(0, (t - t0) / fadeIn));
            double b = Math.min(1, Math.max(0, (t1 - t) / fadeOut));
            double k = Math.min(a, b);
            return (float) (k * k * (3 - 2 * k));
        }
    }

    record Burst(double t, double x, double y, double z, double r, double w, ReplayScene.ShellAt s) {}

    private final ReplayScene scene;
    private final ClientLevel level;
    private final Random rng;
    private final double aspect, frameY;
    private final List<Burst> bursts = new ArrayList<>();
    private boolean hasSite;
    private double sx, sy, sz;
    private final double maxDist;
    private final double[] me = new double[4], tmp = new double[6], tmp2 = new double[4];
    /** 나 위주: 내 꼭두각시 (없으면 null 이고 보통 감독과 같다). */
    private final ReplayScene.Puppet self;

    private Director(ReplayScene scene, ClientLevel level, long seed, double aspect, boolean letterbox, double maxDist, boolean focusMe) {
        this.scene = scene;
        this.self = focusMe ? scene.mePuppet() : null;
        this.level = level;
        this.rng = new Random(seed);
        this.aspect = aspect;
        this.frameY = letterbox ? aspect / 2.39 : 1.0;
        this.maxDist = maxDist;
        for (ReplayScene.ShellAt s : scene.shells) {
            if (!s.shell().aerial() || s.burst() > s.cut()) continue;
            double r = s.shell().burstRadius();
            bursts.add(new Burst(s.burst(), s.shell().burstX(), s.shell().burstY(), s.shell().burstZ(), r, 0.5 + r / 25.0, s));
        }
        if (!scene.shows.isEmpty()) {
            var site = scene.shows.get(scene.shows.size() - 1).site();
            hasSite = true;
            sx = site.x();
            sy = site.y();
            sz = site.z();
        }
    }

    static Plan plan(ReplayScene scene, ClientLevel level, double t0, double t1, long seed, double aspect, boolean letterbox, double maxDist) {
        return plan(scene, level, t0, t1, seed, aspect, letterbox, maxDist, false);
    }

    static Plan plan(ReplayScene scene, ClientLevel level, double t0, double t1, long seed, double aspect, boolean letterbox, double maxDist, boolean focusMe) {
        return new Director(scene, level, seed, aspect, letterbox, maxDist, focusMe).run(t0, t1);
    }

    // ------------------------------------------------------------------ 장면 나누기

    private double density(double t) {
        int c = 0;
        for (Burst b : bursts) if (Math.abs(b.t - t) < 3) c++;
        return c / 6.0;
    }

    private Plan run(double t0, double t1) {
        Plan plan = new Plan(t0, t1);
        double t = t0;
        Shot.Kind prev = null;
        List<Shot.Kind> recent = new ArrayList<>();
        while (t < t1 - 0.4) {
            boolean first = plan.shots.isEmpty();
            double dens = density(t + 2);
            double len = Math.max(2.6, Math.min(7.0, 6.2 - 1.3 * dens)) * (first ? 1.35 : 1.0);
            double lo = t + 0.75 * len, hi = t + 1.25 * len;
            double end;
            boolean onBurst = false;
            if (t1 - hi < 1.5) {   // 남는 꼬리가 너무 짧으면 이 장면으로 끝까지
                end = t1;
            } else {
                end = t + len;
                double best = 0;
                for (Burst b : bursts) {
                    double c = b.t - 0.35;
                    if (c >= lo && c <= hi && b.w > best) {
                        best = b.w;
                        end = c;
                        onBurst = true;
                    }
                }
            }
            boolean last = end >= t1;
            Shot s = pick(t, end, prev, recent, first, last);
            plan.shots.add(s);
            double d = 0;
            if (!first && !onBurst && dens < 0.5 && rng.nextDouble() < 0.35) d = 0.9;
            plan.dissolve.add(d);
            prev = s.kind;
            recent.add(s.kind);
            if (recent.size() > 3) recent.remove(0);
            t = end;
        }
        if (plan.shots.isEmpty()) {
            plan.shots.add(pick(t0, t1, null, recent, true, true));
            plan.dissolve.add(0.0);
        }
        plan.fadeOut = Math.min(2.0, (t1 - t0) * 0.15);
        plan.fadeIn = Math.min(1.0, (t1 - t0) * 0.1);
        return plan;
    }

    /**
     * 볼 곳을 아래로 내려 잡는다: 과녁(c)이 화면 가운데에서 위로 (보이는 반높이 × k) 만큼에 오게.
     * 높이 뜬 불꽃을 바로 보면 땅이 화면 밖으로 나가므로, 지평선을 화면 아래쪽에 남기려고.
     */
    private void aimLow(double[] cam, double[] c, double fov, double k, double[] out) {
        double dx = c[0] - cam[0], dy = c[1] - cam[1], dz = c[2] - cam[2];
        double hd = Math.max(1, Math.sqrt(dx * dx + dz * dz));
        double half = Math.atan(Math.tan(Math.toRadians(fov) / 2) * frameY);
        double e = Math.atan2(dy, hd) - half * k;
        e = Math.max(e, Math.atan2(dy, hd) * 0.25);   // 낮은 불꽃이면 덜 내린다
        out[0] = cam[0] + dx;
        out[1] = cam[1] + Math.tan(e) * hd;
        out[2] = cam[2] + dz;
    }

    // ------------------------------------------------------------------ 장면 고르기

    /** 구간의 상황: 관중 가운데, 하늘 쪽 방향, 볼 곳, 가장 큰 불꽃, 사람들. */
    private final class Ctx {
        double ts, te;
        final double[] a = new double[3], dir = new double[3], perp = new double[3], c = new double[3];
        Burst big;
        final List<Burst> in = new ArrayList<>();
        List<ReplayScene.Puppet> people;
        final List<ReplayScene.Puppet> sparklers = new ArrayList<>();
        ReplayScene.ShellAt rising;
    }

    private Ctx context(double ts, double te) {
        Ctx x = new Ctx();
        x.ts = ts;
        x.te = te;
        double mid = (ts + te) / 2;
        scene.me(mid, me);
        x.people = scene.playersAt(mid);
        double ax = 0, ay = 0, az = 0;
        int n = 0;
        for (ReplayScene.Puppet p : x.people) {
            scene.where(p, mid, tmp2);
            if (sq(tmp2[0] - me[0]) + sq(tmp2[2] - me[2]) > 40 * 40) continue;
            ax += tmp2[0];
            ay += tmp2[1];
            az += tmp2[2];
            n++;
            if (scene.holdsSparkler(p, ts + 0.5) && scene.holdsSparkler(p, te - 0.5)) x.sparklers.add(p);
        }
        if (n == 0 || self != null) {
            // 나 위주면 관중 가운데 대신 내 자리를 중심으로 카메라를 둔다
            x.a[0] = me[0];
            x.a[1] = me[1];
            x.a[2] = me[2];
        } else {
            x.a[0] = ax / n;
            x.a[1] = ay / n;
            x.a[2] = az / n;
        }
        double dx, dz;
        if (hasSite && sq(sx - x.a[0]) + sq(sz - x.a[2]) > 4) {
            dx = sx - x.a[0];
            dz = sz - x.a[2];
        } else {
            double yaw = Math.toRadians(me[3]);
            dx = -Math.sin(yaw);
            dz = Math.cos(yaw);
        }
        double l = Math.sqrt(dx * dx + dz * dz);
        x.dir[0] = dx / l;
        x.dir[2] = dz / l;
        x.perp[0] = -x.dir[2];
        x.perp[2] = x.dir[0];
        double cw = 0, cx = 0, cy = 0, cz = 0;
        for (Burst b : bursts) {
            if (b.t < ts - 1.0 || b.t > te) continue;
            x.in.add(b);
            cx += b.x * b.w;
            cy += b.y * b.w;
            cz += b.z * b.w;
            cw += b.w;
            if (x.big == null || b.w > x.big.w) x.big = b;
        }
        if (cw > 0) {
            x.c[0] = cx / cw;
            x.c[1] = cy / cw;
            x.c[2] = cz / cw;
        } else if (hasSite) {
            x.c[0] = sx;
            x.c[1] = sy + 60;
            x.c[2] = sz;
        } else {
            x.c[0] = x.a[0] + x.dir[0] * 25;
            x.c[1] = x.a[1] + 8;
            x.c[2] = x.a[2] + x.dir[2] * 25;
        }
        for (ReplayScene.ShellAt s : scene.shells) {
            if (!s.shell().aerial() || s.burst() > s.cut()) continue;
            double tl = s.launch(), tb = s.burst();
            if (tl >= ts - 0.3 && tl <= ts + 1.2 && tb >= ts + 0.8 && tb <= te - 0.3) {
                if (x.rising == null || s.shell().burstRadius() > x.rising.shell().burstRadius()) x.rising = s;
            }
        }
        return x;
    }

    private Shot pick(double ts, double te, Shot.Kind prev, List<Shot.Kind> recent, boolean first, boolean last) {
        Ctx x = context(ts, te);
        boolean fireworks = !x.in.isEmpty();
        Shot best = null;
        double bestScore = -1;
        for (Shot.Kind k : Shot.Kind.values()) {
            double prior = switch (k) {
                case WIDE -> 1.0;
                case LOW -> 0.85;
                case SKY_ORBIT -> 1.0;
                case RISE -> 0.55;
                case OTS -> 0.8;
                case PORTRAIT -> x.sparklers.isEmpty() ? (fireworks ? 0.25 : 1.0) : 1.5;
                case TRACK -> 0.95;
                case TOP -> 0.35;
                case SITE -> 0.6;
            };
            if (first) prior *= k == Shot.Kind.RISE ? 2.5 : k == Shot.Kind.WIDE ? 1.8 : 1.0;
            if (last) prior *= k == Shot.Kind.WIDE ? 1.5 : k == Shot.Kind.RISE || k == Shot.Kind.TOP ? 1.2 : 1.0;
            if (self != null) {
                // 나 위주: 나를 주인공으로 잡는 장면을 늘리고, 하늘만 보는 장면을 줄인다
                prior *= switch (k) {
                    case OTS -> 1.7;
                    case PORTRAIT -> x.sparklers.contains(self) ? 1.4 : 3.2;
                    case LOW -> 1.4;
                    case WIDE, RISE -> 1.0;
                    case SKY_ORBIT, TRACK -> 0.55;
                    case TOP -> 0.7;
                    case SITE -> 0.45;
                };
            }
            if (k == prev) prior *= 0.3;
            else if (recent.contains(k)) prior *= 0.7;
            for (int tries = 0; tries < 3; tries++) {
                Shot s = make(k, x);
                if (s == null) break;
                double sc = score(s, x);
                if (sc < 0) continue;
                sc = (sc + 0.3) * prior * (0.85 + 0.3 * rng.nextDouble());
                if (sc > bestScore) {
                    bestScore = sc;
                    best = s;
                }
            }
        }
        if (best == null) {
            // 어디에도 둘 곳이 없으면: 기록한 내 눈에서 하늘 쪽
            best = new Shot(Shot.Kind.WIDE, ts, te, rng);
            scene.me(ts, me);
            set(best.p0, me[0], me[1] + 1.7, me[2]);
            set(best.p1, me[0], me[1] + 1.7, me[2]);
            copy(x.c, best.l0);
            copy(x.c, best.l1);
        }
        return best;
    }

    private Shot make(Shot.Kind k, Ctx x) {
        Shot s = new Shot(k, x.ts, x.te, rng);
        double side = rng.nextBoolean() ? 1 : -1;
        double[] a = x.a, d = x.dir, p = x.perp;
        switch (k) {
            case WIDE -> {
                // 멀찍이 물러나 높이 서서, 불꽃은 화면 위 1/3 에, 땅과 지평선(과 사람들)은 아래에 (풍경 속의 불꽃)
                double back = r(25, 45), up = r(6, 14), lat = r(4, 12);
                set(s.p0, a[0] - d[0] * back + p[0] * side * lat, a[1] + up, a[2] - d[2] * back + p[2] * side * lat);
                double push = r(3, 6);
                set(s.p1, s.p0[0] + d[0] * push, s.p0[1] + 0.6, s.p0[2] + d[2] * push);
                s.fov0 = 76;
                s.fov1 = 72;
                aimLow(s.p0, x.c, s.fov0, 0.5, s.l0);
                aimLow(s.p1, x.c, s.fov1, 0.38, s.l1);
                s.shake = 1;
            }
            case LOW -> {
                ReplayScene.Puppet who = anyone(x);
                double[] q = new double[4];
                if (who != null) scene.where(who, x.ts, q);
                else copy3(a, q);
                set(s.p0, q[0] + p[0] * side * r(1.6, 2.4) - d[0] * r(0.6, 1.4), q[1] + 0.35, q[2] + p[2] * side * r(1.6, 2.4) - d[2] * r(0.6, 1.4));
                double slide = r(1.0, 1.6);
                set(s.p1, s.p0[0] - p[0] * side * slide, s.p0[1], s.p0[2] - p[2] * side * slide);
                copy(x.c, s.l0);
                copy(x.c, s.l1);
                s.fov0 = s.fov1 = 62;
                s.shake = 0.8;
            }
            case SKY_ORBIT -> {
                if (x.big == null) return null;
                Burst b = x.big;
                s.orbit = true;
                s.cx = b.x;
                s.cz = b.z;
                s.radius = b.r * 2.4 + r(16, 24);
                s.height = b.y + r(-4, 10);
                s.a0 = Math.atan2(a[2] - b.z, a[0] - b.x) + Math.toRadians(r(20, 60)) * side;
                s.w = Math.toRadians(r(6, 10)) * (rng.nextBoolean() ? 1 : -1);
                set(s.l0, b.x * 0.7 + x.c[0] * 0.3, b.y * 0.7 + x.c[1] * 0.3, b.z * 0.7 + x.c[2] * 0.3);
                s.fov0 = s.fov1 = 58;
            }
            case RISE -> {
                set(s.p0, a[0] - d[0] * 4.5 + p[0] * side * 2, a[1] + 1.8, a[2] - d[2] * 4.5 + p[2] * side * 2);
                double back = r(15, 20), lat = r(4, 7);
                set(s.p1, a[0] - d[0] * back + p[0] * side * lat, a[1] + r(18, 26), a[2] - d[2] * back + p[2] * side * lat);
                set(s.l0, a[0] + d[0] * 18, a[1] + 6, a[2] + d[2] * 18);
                copy(x.c, s.l1);
                s.fov0 = s.fov1 = 72;
            }
            case OTS -> {
                ReplayScene.Puppet who = anyone(x);
                if (who == null) return null;
                s.subject = who;
                scene.where(who, x.ts, tmp2);
                double ex = tmp2[0], ey = tmp2[1] + 1.62, ez = tmp2[2];
                double vx = x.c[0] - ex, vy = x.c[1] - ey, vz = x.c[2] - ez;
                double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
                vx /= vl;
                vy /= vl;
                vz /= vl;
                double hx = -vz, hz = vx, hl = Math.max(1e-6, Math.sqrt(hx * hx + hz * hz));
                hx /= hl;
                hz /= hl;
                set(s.rel0, -vx * 1.25 + hx * side * 0.42, 1.62 - vy * 1.25 + 0.12, -vz * 1.25 + hz * side * 0.42);
                set(s.rel1, s.rel0[0] + hx * side * 0.25, s.rel0[1], s.rel0[2] + hz * side * 0.25);
                copy(x.c, s.l0);
                s.fov0 = s.fov1 = 55;
                s.shake = 0.8;
            }
            case PORTRAIT -> {
                ReplayScene.Puppet who = self != null && x.people.contains(self) && rng.nextDouble() < 0.85 ? self
                        : !x.sparklers.isEmpty() ? x.sparklers.get(rng.nextInt(x.sparklers.size())) : anyone(x);
                if (who == null) return null;
                s.subject = who;
                scene.where(who, x.ts, tmp2);
                double yaw = Math.toRadians(tmp2[3]);
                double fx = -Math.sin(yaw), fz = Math.cos(yaw), qx = -fz, qz = fx;
                // 얼굴이 위 1/3 쯤, 스파클러 든 손까지 들어오게 (시네마 띠가 있어도 머리가 잘리지 않게)
                double dist = r(2.3, 2.8), lat = r(0.6, 0.9);
                set(s.rel0, fx * dist + qx * side * lat, 1.5, fz * dist + qz * side * lat);
                set(s.rel1, s.rel0[0] - qx * side * 0.8, 1.45, s.rel0[2] - qz * side * 0.8);
                set(s.look, fx * 0.35, 1.45, fz * 0.35);
                s.fov0 = s.fov1 = 50;
                s.shake = 0.6;
            }
            case TRACK -> {
                if (x.rising == null) return null;
                double[] m = new double[3];
                x.rising.shell().liftPos(x.rising.shell().tLaunch, m);
                double lat = r(16, 24), back = r(4, 8);
                set(s.p0, m[0] + p[0] * side * lat - d[0] * back, m[1] + 1.6, m[2] + p[2] * side * lat - d[2] * back);
                set(s.p1, s.p0[0], s.p0[1] + 0.6, s.p0[2]);
                s.follow = x.rising;
                s.fov0 = s.fov1 = 60;
                s.shake = 0.7;
            }
            case TOP -> {
                double h = r(30, 40), back = r(6, 10);
                set(s.p0, a[0] - d[0] * back + p[0] * side * 3, a[1] + h, a[2] - d[2] * back + p[2] * side * 3);
                set(s.p1, s.p0[0] - p[0] * side * 6, s.p0[1], s.p0[2] - p[2] * side * 6);
                set(s.l0, a[0] + d[0] * 8, a[1], a[2] + d[2] * 8);
                set(s.l1, a[0] + d[0] * 10, a[1], a[2] + d[2] * 10);
                s.fov0 = s.fov1 = 62;
            }
            case SITE -> {
                if (!hasSite || x.in.isEmpty()) return null;
                double lat = r(8, 14), back = r(2, 5);
                set(s.p0, sx + p[0] * side * lat - d[0] * back, sy + 1.6, sz + p[2] * side * lat - d[2] * back);
                set(s.p1, s.p0[0] - p[0] * side * 2, s.p0[1] + 1.5, s.p0[2] - p[2] * side * 2);
                copy(x.c, s.l0);
                copy(x.c, s.l1);
                s.fov0 = s.fov1 = 82;
                s.shake = 0.5;
            }
        }
        return s;
    }

    /** 장면 점수 (음수 = 쓸 수 없음). */
    private double score(Shot s, Ctx x) {
        if (intoPeople(s, x)) return -1;
        final int K = 6;
        double sum = 0;
        double[] c = tmp;
        double[] q = new double[4];
        for (int i = 0; i < K; i++) {
            double t = x.ts + (x.te - x.ts) * (i + 0.5) / K;
            s.pose(t, scene, c);
            if (!free(c[0], c[1], c[2])) return -1;
            scene.me(t, me);
            if (sq(c[0] - me[0]) + sq(c[2] - me[2]) > maxDist * maxDist) return -1;
            double yaw = Math.toRadians(c[3]), pitch = Math.toRadians(c[4]);
            double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
            double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
            double ux = -rz * fy, uy = rz * fx - rx * fz, uz = rx * fy;   // 오른쪽 × 앞 (오른쪽의 y 는 0)
            double tv = Math.tan(Math.toRadians(c[5]) / 2), th = tv * aspect;
            for (Burst b : x.in) {
                if (t < b.t || t > b.t + 2.8) continue;
                double dx = b.x - c[0], dy = b.y - c[1], dz = b.z - c[2];
                double z = dx * fx + dy * fy + dz * fz;
                if (z < 2) continue;
                double px = (dx * rx + dz * rz) / z / th, py = (dx * ux + dy * uy + dz * uz) / z / tv;
                if (Math.abs(px) > 0.95 || Math.abs(py) > frameY * 0.92) continue;
                double size = b.r / z / tv;
                double sz = size < 0.08 ? size / 0.08 : size > 0.9 ? Math.max(0.2, 1.6 - size) : 1;
                double center = 1 - 0.3 * (px * px + py * py);
                sum += b.w * sz * center * Math.exp(-(t - b.t) / 1.5);
            }
            if (self != null && s.subject != self) {
                // 내가 화면에 (가리지 않고, 너무 작지 않게) 들어오면 더한다
                scene.where(self, t, q);
                double hx = q[0] - c[0], hy = q[1] + 1.2 - c[1], hz = q[2] - c[2];
                double z = hx * fx + hy * fy + hz * fz;
                if (z > 1.0 && z < 45) {
                    double px = (hx * rx + hz * rz) / z / th, py = (hx * ux + hy * uy + hz * uz) / z / tv;
                    if (Math.abs(px) < 0.9 && Math.abs(py) < frameY * 0.9 && (i % 2 == 1 || clear(c[0], c[1], c[2], q[0], q[1] + 1.2, q[2]))) {
                        sum += 0.7 * Math.min(1, 12 / z);
                    }
                }
            }
            if (s.subject != null) {
                scene.where(s.subject, t, q);
                double hx = q[0] - c[0], hy = q[1] + 1.3 - c[1], hz = q[2] - c[2];
                double z = hx * fx + hy * fy + hz * fz;
                if (s.kind == Shot.Kind.PORTRAIT || s.kind == Shot.Kind.LOW) {
                    if (z < 0.5) return -1;
                    double px = (hx * rx + hz * rz) / z / th, py = (hx * ux + hy * uy + hz * uz) / z / tv;
                    if (Math.abs(px) > 0.85 || Math.abs(py) > frameY * 0.85) return -1;
                    if (!clear(c[0], c[1], c[2], q[0], q[1] + 1.3, q[2])) return -1;
                    sum += s.kind == Shot.Kind.PORTRAIT && x.sparklers.contains(s.subject) ? 1.6 : 0.6;
                    if (self != null && s.subject == self) sum += 0.8;
                }
            }
        }
        // 보려는 곳이 산·건물에 가리면 깎는다
        s.pose((x.ts + x.te) / 2, scene, c);
        double lx = x.c[0], ly = x.c[1], lz = x.c[2];
        if (s.subject != null && s.kind != Shot.Kind.OTS) {
            scene.where(s.subject, (x.ts + x.te) / 2, q);
            lx = q[0];
            ly = q[1] + 1.3;
            lz = q[2];
        }
        double mult = clear(c[0], c[1], c[2], lx, ly, lz) ? 1 : 0.25;
        return sum / K * mult;
    }

    /**
     * 카메라가 사람에게 너무 붙는 때가 있는지: 1.1칸 안 (어깨 너머 장면의 주인공만 0.75칸).
     * 사람은 걸어 다니므로 장면 내내 0.1초마다 본다.
     */
    private boolean intoPeople(Shot s, Ctx x) {
        double[] c = new double[6], q = new double[4];
        int n = Math.max(8, (int) Math.ceil((x.te - x.ts) / 0.1));
        for (int i = 0; i <= n; i++) {
            double t = x.ts + (x.te - x.ts) * i / n;
            s.pose(t, scene, c);
            for (ReplayScene.Puppet p : x.people) {
                scene.where(p, t, q);
                if (c[1] < q[1] - 0.4 || c[1] > q[1] + 2.2) continue;
                double r = s.kind == Shot.Kind.OTS && p == s.subject ? 0.75 : 1.1;
                if (sq(c[0] - q[0]) + sq(c[2] - q[2]) < r * r) return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ 도우미

    private ReplayScene.Puppet anyone(Ctx x) {
        if (x.people.isEmpty()) return null;
        if (self != null && x.people.contains(self) && rng.nextDouble() < 0.85) return self;
        return x.people.get(rng.nextInt(x.people.size()));
    }

    /** 카메라가 블록·물 속이 아닌지 (가장자리 0.3 까지). */
    private boolean free(double x, double y, double z) {
        for (int i = 0; i < 5; i++) {
            double ox = i == 1 ? 0.3 : i == 2 ? -0.3 : 0, oz = i == 3 ? 0.3 : i == 4 ? -0.3 : 0;
            BlockPos bp = BlockPos.containing(x + ox, y, z + oz);
            if (bp.getY() >= level.getMaxY()) continue;
            if (bp.getY() < level.getMinY() || !level.isLoaded(bp)) return false;
            BlockState st = level.getBlockState(bp);
            if (!st.getCollisionShape(level, bp).isEmpty() || !st.getFluidState().isEmpty()) return false;
        }
        return true;
    }

    /** 두 점 사이에 블록이 없는지 (160블록까지만 본다). */
    private boolean clear(double ax, double ay, double az, double bx, double by, double bz) {
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l > 160) {
            double k = 160 / l;
            bx = ax + dx * k;
            by = ay + dy * k;
            bz = az + dz * k;
        }
        var hit = level.clip(new ClipContext(new Vec3(ax, ay, az), new Vec3(bx, by, bz), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS;
    }

    private double r(double lo, double hi) {
        return lo + (hi - lo) * rng.nextDouble();
    }

    private static double sq(double v) {
        return v * v;
    }

    private static void set(double[] o, double x, double y, double z) {
        o[0] = x;
        o[1] = y;
        o[2] = z;
    }

    private static void copy(double[] from, double[] to) {
        to[0] = from[0];
        to[1] = from[1];
        to[2] = from[2];
    }

    private static void copy3(double[] from, double[] to) {
        copy(from, to);
    }
}
