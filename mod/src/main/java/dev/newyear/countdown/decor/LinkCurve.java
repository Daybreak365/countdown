package dev.newyear.countdown.decor;

/** 두 점 사이에 늘어진 줄의 모양 (포물선). 전구 간격과 처짐 계산도 여기서 한다. Minecraft 에 기대지 않는다. */
public final class LinkCurve {
    public final double ax, ay, az, bx, by, bz, sag;
    /** 줄 길이 (칸). */
    public final double length;

    /** sagPercent = 가운데가 처지는 깊이가 수평 거리의 몇 %인지 (0 이면 팽팽). 수직 줄은 처지지 않는다. */
    public LinkCurve(double ax, double ay, double az, double bx, double by, double bz, int sagPercent) {
        this.ax = ax;
        this.ay = ay;
        this.az = az;
        this.bx = bx;
        this.by = by;
        this.bz = bz;
        this.sag = Math.hypot(bx - ax, bz - az) * sagPercent / 100.0;
        double len = 0;
        double[] p = at(0);
        for (int i = 1; i <= 32; i++) {
            double[] q = at(i / 32.0);
            len += dist(p, q);
            p = q;
        }
        this.length = len;
    }

    public double[] at(double t) {
        return new double[]{ax + (bx - ax) * t, ay + (by - ay) * t - 4 * sag * t * (1 - t), az + (bz - az) * t};
    }

    /** 줄을 몇 도막으로 나눠 그릴지: 길고 많이 처질수록 잘게. */
    public int segments() {
        return Math.max(2, Math.min(48, (int) Math.ceil(length * (sag > 0.05 ? 1.25 : 0.25))));
    }

    /** 전구가 달리는 곳 (0~1). 양 끝에서 반 간격씩 떨어져 고르게 나눈다. spacing = 1/16 칸. */
    public double[] bulbs(int spacing) {
        int n = Math.max(1, (int) Math.round(length * 16 / Math.max(2, spacing)));
        double[] out = new double[n];
        // 길이를 기준으로 고르게: 작은 도막을 따라가며 자리를 찾는다
        int steps = Math.max(64, n * 4);
        double walked = 0, want = length / n / 2;
        double[] p = at(0);
        int k = 0;
        for (int i = 1; i <= steps && k < n; i++) {
            double[] q = at((double) i / steps);
            double d = dist(p, q);
            while (k < n && walked + d >= want) {
                out[k++] = (i - 1 + (d == 0 ? 0 : (want - walked) / d)) / steps;
                want += length / n;
            }
            walked += d;
            p = q;
        }
        while (k < n) out[k++] = 1 - 0.5 / n;
        return out;
    }

    private static double dist(double[] a, double[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }
}
