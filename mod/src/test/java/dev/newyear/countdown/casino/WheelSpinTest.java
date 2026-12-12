package dev.newyear.countdown.casino;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 돌림판 휠 궤적 (복주머니 42칸·복불복 20칸 둘 다): 어디서 출발해도 결과 칸이 바늘 아래에서 멈추고, 한 방향으로만 돌며,
 * 스핀 사이에 끊기지 않는다.
 */
class WheelSpinTest {
    private static final int[] SIZES = {WheelGame.FORTUNE.segments, WheelGame.LUCK_LOW.segments, WheelGame.LUCK_HIGH.segments};

    @Test
    void wheelStopsWithTheResultUnderThePointer() {
        for (int n : SIZES) {
            double[] froms = {0, 1.234, WheelSpin.restAngle(17 % n, 0.3, n), WheelSpin.restAngle(n - 1, -0.38, n), 6.2};
            for (double from : froms) {
                for (int seg = 0; seg < n; seg++) {
                    for (double off : new double[]{-WheelSpin.MAX_OFFSET, -0.2, 0, 0.11, WheelSpin.MAX_OFFSET}) {
                        double target = WheelSpin.restAngle(seg, off, n);
                        assertEquals(seg, WheelSpin.segmentAt(target, n));
                        double end = WheelSpin.angle(from, target, WheelSpin.SETTLE);
                        assertEquals(seg, WheelSpin.segmentAt(end, n), n + "칸, from " + from + " → " + seg);
                        assertEquals(0, wrapDiff(end, target), 1e-9);
                        assertEquals(end, WheelSpin.angle(from, target, WheelSpin.SETTLE + 5), 1e-12);
                        double travel = WheelSpin.travel(from, target);
                        assertTrue(travel >= WheelSpin.NOMINAL && travel < WheelSpin.NOMINAL + WheelSpin.TAU);
                        // 앞으로만 돈다
                        double prev = WheelSpin.angle(from, target, 0);
                        assertEquals(from, prev, 1e-12);
                        for (double t = 0.05; t <= WheelSpin.SETTLE + 0.01; t += 0.05) {
                            double a = WheelSpin.angle(from, target, t);
                            assertTrue(a >= prev - 1e-12);
                            prev = a;
                        }
                    }
                }
            }
        }
        assertTrue(WheelSpin.SPIN_TICKS / 20.0 > WheelSpin.SETTLE, "휠이 선 뒤에 정산한다");
    }

    @Test
    void pointerNeverRestsOnAPeg() {
        // 결과 칸 안 어디에 서도 바늘과 칸 경계(못) 사이가 칸 폭의 10% 넘게 떨어져 있다
        for (int n : SIZES) {
            for (int seg = 0; seg < n; seg++) {
                for (double off = -WheelSpin.MAX_OFFSET; off <= WheelSpin.MAX_OFFSET + 1e-9; off += 0.01) {
                    double a = WheelSpin.restAngle(seg, off, n);
                    double x = a / WheelSpin.seg(n) + 0.5;
                    double u = x - Math.floor(x);
                    assertTrue(u > 0.1 && u < 0.9, n + "칸 seg " + seg + " off " + off);
                }
            }
        }
    }

    @Test
    void pegCountGoesUpOnePerPeg() {
        for (int n : SIZES) {
            double from = WheelSpin.restAngle(5, 0.2, n), target = WheelSpin.restAngle(n - 3, -0.1, n);
            long start = WheelSpin.pegCount(WheelSpin.angle(from, target, 0), n);
            long end = WheelSpin.pegCount(WheelSpin.angle(from, target, WheelSpin.SETTLE), n);
            long expect = Math.round(WheelSpin.travel(from, target) / WheelSpin.seg(n));
            assertTrue(Math.abs((end - start) - expect) <= 1, n + "칸");
        }
    }

    @Test
    void pointerTiltIsBoundedAndSpeedEndsAtZero() {
        for (int n : SIZES) {
            for (double a = -10; a < 10; a += 0.001) {
                double t = WheelSpin.pointerTilt(a, n);
                assertTrue(Math.abs(t) <= WheelSpin.TILT + 1e-12);
            }
        }
        double from = 0.4, target = WheelSpin.restAngle(12, 0, 42);
        assertTrue(WheelSpin.speed(from, target, 0.01) > WheelSpin.speed(from, target, 3));
        assertEquals(0, WheelSpin.speed(from, target, WheelSpin.SETTLE), 1e-12);
        // 처음 속도는 초당 1~2 바퀴 사이
        double rev = WheelSpin.speed(from, target, 1e-6) / WheelSpin.TAU;
        assertTrue(rev > 1.0 && rev < 2.0, "rev/s " + rev);
    }

    @Test
    void consecutiveSpinsAreContinuous() {
        // WheelBlockEntity.startSpin 과 같은 순서: 다음 스핀은 지난 결과의 멈춘 각도에서 출발한다
        for (int n : SIZES) {
            double from = 0;
            int[] results = {3, 3, n - 2, 0, 11};
            double[] offs = {0.1, -0.3, 0.38, 0, -0.2};
            for (int i = 0; i < results.length; i++) {
                double target = WheelSpin.restAngle(results[i], offs[i], n);
                double end = WheelSpin.angle(from, target, WheelSpin.SETTLE);
                double next = WheelSpin.restAngle(results[i], offs[i], n);
                assertEquals(0, wrapDiff(end, next), 1e-9, n + "칸 스핀 " + i);
                from = next;
            }
        }
    }

    private static double wrapDiff(double a, double b) {
        double d = (a - b) % WheelSpin.TAU;
        if (d > Math.PI) d -= WheelSpin.TAU;
        if (d < -Math.PI) d += WheelSpin.TAU;
        return d;
    }

    @Test
    void pointOnFaceMapsToSegment() {
        for (int n : SIZES) {
            double seg = WheelSpin.seg(n);
            for (int target = 0; target < n; target += 3) {
                double angle = WheelSpin.restAngle((target * 7 + 5) % n, 0.2, n);
                // 칸 target 의 가운데가 지금 가리키는 방향의 한 점
                double dir = WheelSpin.segmentDirection(target, angle, n);
                double r = 0.6;
                assertEquals(target, WheelSpin.segmentAtPoint(Math.sin(dir) * r, Math.cos(dir) * r, angle, n));
                // 칸 경계 바로 안쪽도 같은 칸
                double near = dir + seg * 0.45;
                assertEquals(target, WheelSpin.segmentAtPoint(Math.sin(near) * r, Math.cos(near) * r, angle, n));
            }
            // 바늘(12시) 아래 칸은 segmentAt 과 같다
            double angle = WheelSpin.restAngle(n / 3, -0.3, n);
            assertEquals(WheelSpin.segmentAt(angle, n), WheelSpin.segmentAtPoint(0, 0.8, angle, n));
        }
    }
}
