package dev.newyear.countdown.casino;

import java.util.List;
import java.util.function.BiPredicate;

/** 칸 안에서 새 칩 더미가 놓일 자리 찾기 (순수 계산). */
final class ChipSpots {
    private ChipSpots() {}

    /** 칩 더미의 반지름(고리 포함)과, 더미끼리 떨어지는 거리. */
    static final double STACK_R = 0.058, STACK_GAP = 0.122;

    /**
     * (x, z) 를 눌러 놓는 새 칩 더미의 자리: 네 변이 inside 안에 드는 곳 가운데 다른 더미와 겹치지 않는 가장 가까운 곳.
     * 꽉 찼으면 다른 더미와 가장 멀리 떨어진 곳. area = 살펴볼 범위 {x0, z0, x1, z1}.
     */
    static double[] freeSpot(BiPredicate<Double, Double> inside, double[] area, double x, double z, List<double[]> taken) {
        double[] best = null, far = null;
        double bd = 1e9, fd = -1;
        int nx = Math.max(1, (int) Math.ceil((area[2] - area[0]) / 0.02)), nz = Math.max(1, (int) Math.ceil((area[3] - area[1]) / 0.02));
        for (int i = 0; i <= nx; i++) for (int j = 0; j <= nz; j++) {
            double px = area[0] + (area[2] - area[0]) * i / nx, pz = area[1] + (area[3] - area[1]) * j / nz;
            if (!inside.test(px - STACK_R, pz) || !inside.test(px + STACK_R, pz) || !inside.test(px, pz - STACK_R) || !inside.test(px, pz + STACK_R)) continue;
            double near = 1e9, d = Math.hypot(px - x, pz - z);
            for (double[] t : taken) near = Math.min(near, Math.hypot(t[0] - px, t[1] - pz));
            if (near >= STACK_GAP && d < bd) {
                bd = d;
                best = new double[]{px, pz};
            }
            if (near > fd) {
                fd = near;
                far = new double[]{px, pz};
            }
        }
        return best != null ? best : far != null ? far : new double[]{(area[0] + area[2]) / 2, (area[1] + area[3]) / 2};
    }
}
