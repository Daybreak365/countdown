package dev.newyear.countdown.jjan;

import java.util.ArrayList;
import java.util.List;

/**
 * 짠 샴페인 타워의 시간표와 모양 (모드 전용, Minecraft 와 무관한 순수 계산). 테이블 위에 쿠프 잔을 네모 피라미드로
 * 쌓고(위에서부터 1 · 4 · 9 · 16 잔) 꼭대기에 샴페인을 부으면, 넘친 술이 층마다 아래 잔들로 흘러내린다.
 * 다 차면 둘러앉은 사람마다 탑 위층부터 한 잔씩 집어 가듯 잔이 들려 자기 자리로 오고, 남은 탑은 사라진다.
 * 서버는 주문한 사람과 그때 손이 빈 모든 자리를 같은 시각에 "준비 중"으로 두고, 클라이언트는 이 시간표로 탑·병·잔을 그린다.
 * 층 수와 놓는 자리, 잔 크기는 테이블마다 다르다 ({@link #place}): 사람이 많으면 한 층 더, 가운데가 비어 있거나 좁으면 옮기거나 작게.
 */
public final class JjanTower {
    /** 전체 길이(초). */
    public static final double SECONDS = 9.6;
    /** 층 수 (위에서부터 0층). n 층에는 한 변에 n+1 잔, 모두 (n+1)² 잔. 앉은 사람이 많으면 한 층 더 쌓는다. */
    public static final int MIN_LEVELS = 3, MAX_LEVELS = 4;
    /** 탑 잔 크기: 앉은 자리 잔의 이 배 (자리가 좁으면 MIN_SCALE 까지 작게). */
    public static final double SCALE = 0.72, MIN_SCALE = 0.45;
    /** 병: 나타남, 코르크 펑, 기울여 붓기 시작·끝, 치움. */
    public static final double BOTTLE_IN = 0.7, CORK = 1.35, POUR0 = 1.8, POUR1 = 6.6, BOTTLE_OUT = 7.2;
    /** 층마다 차는 시간 {시작, 끝} (층 수별): 위층이 다 차 갈 무렵 넘쳐 아래층이 차기 시작한다. */
    private static final double[][][] FILL = {
            {{1.9, 3.1}, {2.9, 4.7}, {4.5, 6.6}},
            {{1.9, 2.9}, {2.7, 3.9}, {3.7, 5.1}, {4.9, 6.6}},
    };
    /** 나눠 주기: 병을 다 치운 뒤 첫 잔이 들리는 시각, 잔 하나가 자리까지 오는 시간, 남은 탑이 사라지기 시작하는 시각. */
    public static final double SERVE0 = 7.0, CARRY = 1.1, FADE0 = 8.4;
    /** 잔이 차례로 들리는 간격(초): 사람이 많으면 좁혀서 마지막 잔도 FADE0 전에 들린다. */
    private static final double STAGGER = 0.22, STAGGER_SPAN = 1.2;
    /** 탑 아래층 가장자리가 앉은 자리 잔 가운데·테이블 가장자리와 떨어지는 거리(블록). */
    private static final double SEAT_CLEAR = 0.2, EDGE_CLEAR = 0.02;

    private JjanTower() {}

    public static double smooth(double t) {
        t = t < 0 ? 0 : t > 1 ? 1 : t;
        return t * t * (3 - 2 * t);
    }

    /** 서버가 "준비 중"으로 두는 틱 수. */
    public static int ticks() {
        return (int) Math.ceil(SECONDS * 20 - 1e-6);
    }

    /** level 층의 잔 수. */
    public static int count(int level) {
        return (level + 1) * (level + 1);
    }

    /** levels 층 탑의 잔 수. */
    public static int glasses(int levels) {
        int n = 0;
        for (int lv = 0; lv < levels; lv++) n += count(lv);
        return n;
    }

    /** 앉을 수 있는 사람 모두에게 한 잔씩 돌아가는 가장 낮은 탑. */
    public static int levelsFor(int capacity) {
        int levels = MIN_LEVELS;
        while (levels < MAX_LEVELS && glasses(levels) < capacity) levels++;
        return levels;
    }

    private static double[] window(int levels, int level) {
        double[][] f = FILL[Math.max(0, Math.min(FILL.length - 1, levels - MIN_LEVELS))];
        return f[Math.max(0, Math.min(f.length - 1, level))];
    }

    /** t 초에 level 층 잔들이 찬 정도 0..1. */
    public static double levelFill(int levels, int level, double t) {
        double[] f = window(levels, level);
        return smooth((t - f[0]) / (f[1] - f[0]));
    }

    /** t 초에 level 층에서 아래층으로 술이 넘쳐흐르는 중인지 (아래층이 차는 동안). */
    public static boolean overflowing(int levels, int level, double t) {
        if (level < 0 || level >= levels - 1) return false;
        double[] below = window(levels, level + 1);
        return t > below[0] && t < below[1];
    }

    /** 병에서 꼭대기 잔으로 따르는 중인지. */
    public static boolean pouring(double t) {
        return t > POUR0 && t < POUR1;
    }

    /** n 명이 받을 때 k 번째(0..n-1) 잔이 탑에서 들리는 시각. */
    public static double depart(int k, int n) {
        double gap = n <= 1 ? 0 : Math.min(STAGGER, STAGGER_SPAN / (n - 1));
        return SERVE0 + Math.max(0, k) * gap;
    }

    /** k 번째 잔이 자리에 내려앉는 시각. 그때부터 그 자리에 가득 찬 잔이 보인다. */
    public static double arrive(int k, int n) {
        return depart(k, n) + CARRY;
    }

    /** t 초에 k 번째 잔이 오는 정도 0..1 (0 = 아직 탑 위, 1 = 자리에 놓임). */
    public static double carry(int k, int n, double t) {
        double u = (t - depart(k, n)) / CARRY;
        return u < 0 ? 0 : u > 1 ? 1 : u;
    }

    /** level 층 잔의 크기 0..1: 아래층부터 차례로 쌓여 나타나고, 다 나눠 준 뒤 모두 작아지며 사라진다. */
    public static double appear(int levels, int level, double t) {
        double start = (levels - 1 - level) * 0.18;
        double in = smooth((t - start) / 0.35);
        double out = 1 - smooth((t - FADE0 - level * 0.08) / 0.7);
        return in * out;
    }

    /** 병의 크기 0..1. */
    public static double bottle(double t) {
        return smooth((t - BOTTLE_IN) / 0.3) * (1 - smooth((t - BOTTLE_OUT) / 0.35));
    }

    /** 병이 기운 정도 0..1 (따르는 동안 기울어 있다). */
    public static double tilt(double t) {
        return smooth((t - (POUR0 - 0.4)) / 0.4) * (1 - smooth((t - POUR1) / 0.4));
    }

    /**
     * level 층 i 번째 잔의 자리 {x, z} (잔 간격 pitch 를 이미 곱한 값). 한 변 n = level+1 잔이 pitch 간격으로 놓여,
     * 위층 잔은 아래층 네 잔이 만나는 곳 위에 얹힌다.
     */
    public static double[] spot(int level, int i, double pitch) {
        int n = level + 1;
        int ix = i % n, iz = i / n;
        return new double[]{(ix - (n - 1) / 2.0) * pitch, (iz - (n - 1) / 2.0) * pitch};
    }

    /**
     * 받는 사람마다 탑의 어느 잔을 집어 가는지 {층, 번호}: 위층부터 비우고(그래야 탑이 무너지지 않는다),
     * 같은 층에서는 받는 사람 쪽에 가장 가까운 잔. dirs[k] = 탑 가운데에서 k 번째 받는 자리 쪽 {x, z}.
     * 탑보다 사람이 많으면 남는 사람은 null (잔이 날아오지 않고 제때 자리에 나타난다).
     */
    public static int[][] assign(int levels, double[][] dirs) {
        int[][] out = new int[dirs.length][];
        boolean[][] used = new boolean[levels][];
        for (int lv = 0; lv < levels; lv++) used[lv] = new boolean[count(lv)];
        int lv = 0, left = count(0);
        for (int k = 0; k < dirs.length; k++) {
            while (left == 0 && ++lv < levels) left = count(lv);
            if (lv >= levels) break;
            int best = -1;
            double bestDot = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < count(lv); i++) {
                if (used[lv][i]) continue;
                double[] p = spot(lv, i, 1);
                double dot = p[0] * dirs[k][0] + p[1] * dirs[k][1];
                if (dot > bestDot + 1e-9) { bestDot = dot; best = i; }
            }
            used[lv][best] = true;
            left--;
            out[k] = new int[]{lv, best};
        }
        return out;
    }

    /** 탑을 놓는 자리 (테이블 로컬 {x, z}, 블록), 층 수, 잔 크기 (앉은 자리 잔의 몇 배). */
    public record Place(double x, double z, int levels, double scale) {}

    /** levels 층 탑 아래층 한 변의 반 (블록). pitch = 잔 간격(복셀). */
    public static double halfWidth(int levels, double pitch, double scale) {
        return levels * pitch / 2 * JjanRules.GLASS_SCALE * scale;
    }

    /**
     * 테이블에서 탑을 놓을 곳: 보통은 잔 자리들의 한가운데. 거기가 테이블 밖이거나(ㄷ자 탁자) 좁으면(바) 테이블 위에서
     * 탑이 들어가는 곳 중 한가운데에 가장 가까운 곳, 그런 곳이 없으면 가장 넉넉한 곳의 90% 는 되는 곳 중 한가운데에 가장 가까운 곳에
     * 그 자리에 맞게 크기를 줄여 놓는다.
     */
    public static Place place(JjanTables.Def def, double pitch) {
        int levels = levelsFor(def.capacity);
        double want = halfWidth(levels, pitch, SCALE);
        double cx = 0, cz = 0;
        for (JjanTables.Seat s : def.seats) {
            cx += s.homeX();
            cz += s.homeZ();
        }
        if (!def.seats.isEmpty()) {
            cx /= def.seats.size();
            cz /= def.seats.size();
        }
        double bx = cx, bz = cz, best = room(def, cx, cz);
        if (best < want) {
            // 테이블 위 점들 가운데 탑이 다 들어가는 곳, 없으면 가장 넉넉한 곳의 90% 는 되는 곳 중에서 한가운데에 가장 가까운 곳
            List<double[]> grid = new ArrayList<>();
            double max = -1;
            for (JjanTables.Shape sh : def.region) {
                double x0 = sh.circle() ? -sh.a() : sh.a(), x1 = sh.circle() ? sh.a() : sh.b();
                double z0 = sh.circle() ? -sh.a() : sh.c(), z1 = sh.circle() ? sh.a() : sh.d();
                for (double x = x0; x <= x1 + 1e-9; x += 0.025) {
                    for (double z = z0; z <= z1 + 1e-9; z += 0.025) {
                        double r = room(def, x, z);
                        if (r <= 0) continue;
                        grid.add(new double[]{x, z, r});
                        max = Math.max(max, r);
                    }
                }
            }
            double need = max >= want ? want : max * 0.9, nearest = Double.MAX_VALUE;
            for (double[] g : grid) {
                double d = Math.hypot(g[0] - cx, g[1] - cz);
                if (g[2] >= need - 1e-9 && d < nearest) {
                    nearest = d;
                    bx = g[0];
                    bz = g[1];
                    best = Math.min(g[2], want);
                }
            }
        }
        double scale = Math.max(MIN_SCALE, SCALE * Math.min(1, best / want));
        return new Place(bx, bz, levels, scale);
    }

    /**
     * (x, z) 에 놓는 네모 탑 아래층이 가질 수 있는 가장 큰 반 너비 (블록): 테이블 가장자리, 그리고 앉은 자리 잔들까지.
     * 테이블 밖이면 음수.
     */
    public static double room(JjanTables.Def def, double x, double z) {
        double edge = -1;
        for (JjanTables.Shape s : def.region) {
            if (!s.contains(x, z)) continue;
            // 동그란 탁자는 네모 탑의 모서리가 테두리 안에 들어와야 한다
            double e = s.circle() ? (s.a() - Math.hypot(x, z)) / Math.sqrt(2)
                    : Math.min(Math.min(x - s.a(), s.b() - x), Math.min(z - s.c(), s.d() - z));
            edge = Math.max(edge, e);
        }
        if (edge < 0) return -1;
        double r = edge - EDGE_CLEAR;
        for (JjanTables.Seat s : def.seats) r = Math.min(r, Math.max(Math.abs(s.homeX() - x), Math.abs(s.homeZ() - z)) - SEAT_CLEAR);
        return r;
    }
}
