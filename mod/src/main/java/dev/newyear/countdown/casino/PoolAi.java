package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * 눈사람의 포켓볼 솜씨. 넣을 만한 공과 구멍을 골라 몇 가지를 미리 굴려 보고, 손이 조금 떨린 채로 친다.
 * 가까운 공은 곧잘 넣고 멀거나 얇은 공은 자주 놓친다.
 */
public final class PoolAi {
    private PoolAi() {}

    /** 손 떨림 (라디안, 표준편차). */
    static final double SHAKE = 0.009;

    /** 큐볼을 놓을 자리와 칠 것. */
    public record Plan(double x, double z, PoolSim.Shot shot) {}

    private record Try(double dx, double dz, double power, double score) {}

    public static Plan plan(double[] x0, double[] z0, boolean[] on, int group, boolean breaking, boolean inHand, Random rng) {
        double[] x = x0.clone(), z = z0.clone();
        if (breaking) {
            double at = (rng.nextDouble() - 0.5) * 0.3, dx = PoolSim.FOOT - PoolSim.HEAD, l = Math.sqrt(dx * dx + at * at);
            return new Plan(PoolSim.HEAD, at, new PoolSim.Shot(dx / l, -at / l, 0.90 + rng.nextDouble() * 0.1, 0, 0));
        }
        if (inHand) place(x, z, on, group, rng);
        List<Try> tries = tries(x, z, on, group);
        tries.sort(Comparator.comparingDouble(t -> -t.score));
        Try best = null;
        double value = -1e9;
        for (int i = 0; i < Math.min(5, tries.size()); i++) {
            Try t = tries.get(i);
            PoolSim.Run r = PoolSim.run(x, z, on, new PoolSim.Shot(t.dx, t.dz, t.power, 0, 0), false, null);
            PoolRules.Verdict v = PoolRules.judge(on, group, false, r);
            double s = t.score + (v.won() ? 9 : v.lost() ? -20 : v.foul() != PoolRules.CLEAN ? -4 : v.again() ? 3 : 0);
            if (s > value) {
                value = s;
                best = t;
            }
        }
        if (best == null) best = anything(x, z, on, group, rng);
        double a = rng.nextGaussian() * SHAKE, l = Math.sqrt(1 + a * a), dx = (best.dx - best.dz * a) / l, dz = (best.dz + best.dx * a) / l;
        return new Plan(x[0], z[0], new PoolSim.Shot(dx, dz, Math.max(0.12, Math.min(1, best.power * (1 + rng.nextGaussian() * 0.04))), 0, 0));
    }

    /** 공마다 구멍마다: 큐볼에서 맞힐 자리까지, 공에서 구멍까지 길이 비었으면 후보. */
    private static List<Try> tries(double[] x, double[] z, boolean[] on, int group) {
        List<Try> out = new ArrayList<>();
        for (int b = 1; b < PoolSim.BALLS; b++) {
            if (!on[b] || !PoolRules.legal(on, group, b)) continue;
            for (int k = 0; k < 6; k++) {
                double[] p = PoolSim.POCKETS[k];
                double ox = p[0] - x[b], oz = p[1] - z[b], ol = Math.sqrt(ox * ox + oz * oz);
                ox /= ol;
                oz /= ol;
                double gx = x[b] - ox * 2 * PoolSim.R, gz = z[b] - oz * 2 * PoolSim.R, dx = gx - x[0], dz = gz - z[0], dl = Math.sqrt(dx * dx + dz * dz);
                if (dl < 1e-6 || Math.abs(gx) > PoolSim.HX - PoolSim.R || Math.abs(gz) > PoolSim.HZ - PoolSim.R) continue;
                dx /= dl;
                dz /= dl;
                double cut = dx * ox + dz * oz;
                if (cut < 0.25) continue;
                // 가운데 구멍은 비스듬히 들어가지 않는다
                if (k % 3 == 1 && Math.abs(oz) < 0.55) continue;
                if (!PoolSim.clear(x, z, on, x[0], z[0], gx, gz, 0, b) || !PoolSim.clear(x, z, on, x[b], z[b], p[0] - ox * 0.05, p[1] - oz * 0.05, 0, b)) continue;
                double power = Math.min(0.75, 0.16 + (0.13 * ol + 0.10 * dl) / Math.max(0.35, cut));
                out.add(new Try(dx, dz, power, cut * 2.2 - ol * 0.9 - dl * 0.5));
            }
        }
        return out;
    }

    private static void place(double[] x, double[] z, boolean[] on, int group, Random rng) {
        double bx = PoolSim.HEAD, bz = 0, best = -1e9;
        for (int i = 0; i < 160; i++) {
            double px = (rng.nextDouble() * 2 - 1) * (PoolSim.HX - 0.05), pz = (rng.nextDouble() * 2 - 1) * (PoolSim.HZ - 0.05);
            if (!PoolSim.canPlace(x, z, on, px, pz, false)) continue;
            x[0] = px;
            z[0] = pz;
            double s = -5;
            for (Try t : tries(x, z, on, group)) s = Math.max(s, t.score);
            if (s > best) {
                best = s;
                bx = px;
                bz = pz;
            }
        }
        x[0] = bx;
        z[0] = bz;
    }

    /** 넣을 공이 없으면: 곧장 맞힐 수 있는 제 공, 그것도 없으면 여러 방향을 굴려 보고 반칙이 아닌 것. */
    private static Try anything(double[] x, double[] z, boolean[] on, int group, Random rng) {
        double turn = rng.nextDouble();
        Try any = null;
        for (int i = 0; i < 72; i++) {
            double a = (i + turn) * Math.PI / 36, dx = Math.cos(a), dz = Math.sin(a);
            PoolSim.Aim m = PoolSim.aim(x, z, on, dx, dz);
            if (m.ball() >= 0 && PoolRules.legal(on, group, m.ball())) return new Try(dx, dz, 0.35, 0);
        }
        for (int i = 0; i < 24; i++) {
            double a = (i + turn) * Math.PI / 12, dx = Math.cos(a), dz = Math.sin(a);
            Try t = new Try(dx, dz, 0.45, 0);
            if (any == null) any = t;
            PoolSim.Run r = PoolSim.run(x, z, on, new PoolSim.Shot(dx, dz, t.power, 0, 0), false, null);
            PoolRules.Verdict v = PoolRules.judge(on, group, false, r);
            if (v.foul() == PoolRules.CLEAN && !v.lost()) return t;
        }
        return any;
    }
}
