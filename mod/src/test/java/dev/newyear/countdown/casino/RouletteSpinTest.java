package dev.newyear.countdown.casino;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 휠·공 궤적: 공은 이전 칸에서 출발해 결과 칸에 멈추고, 로터는 스핀이 시작·끝날 때 끊기지 않는다. */
class RouletteSpinTest {
    private static double wrap(double a) {
        double r = a % RouletteSpin.TAU;
        if (r > Math.PI) r -= RouletteSpin.TAU;
        if (r < -Math.PI) r += RouletteSpin.TAU;
        return r;
    }

    @Test
    void ballLeavesThePreviousPocketAndStopsInTheResult() {
        for (int from = 0; from <= 36; from++) {
            for (int to = 0; to <= 36; to++) {
                double start = RouletteSpin.pocketAngle(RouletteRules.pocketOf(from));
                double end = RouletteSpin.pocketAngle(RouletteRules.pocketOf(to));
                assertEquals(0, wrap(RouletteSpin.ballRelative(1e-9, from, to) - start), 1e-6, from + "→" + to);
                assertEquals(end, RouletteSpin.ballRelative(RouletteSpin.SETTLE, from, to), 1e-12);
                assertEquals(end, RouletteSpin.ballRelative(RouletteSpin.SETTLE + 3, from, to), 1e-12);
                // 공은 로터에 대해 한 방향으로만 돈다 (뒤로 가지 않는다)
                double prev = RouletteSpin.ballRelative(0.001, from, to);
                for (double t = 0.05; t <= RouletteSpin.SETTLE; t += 0.05) {
                    double a = RouletteSpin.ballRelative(t, from, to);
                    assertTrue(a <= prev + 1e-12);
                    prev = a;
                }
                assertTrue(RouletteSpin.travel(from, to) > RouletteSpin.TAU * 5, "공이 충분히 돌아야 한다");
            }
        }
    }

    @Test
    void ballRadiusAndBounces() {
        for (double t = -1; t < 10; t += 0.01) {
            double r = RouletteSpin.ballRadius(t);
            assertTrue(r >= 0 && r <= 1, "t=" + t);
            assertTrue(RouletteSpin.hop(t) >= 0);
        }
        assertEquals(1, RouletteSpin.ballRadius((RouletteSpin.RISE + RouletteSpin.DROP) / 2), 1e-12);
        assertEquals(0, RouletteSpin.ballRadius(RouletteSpin.SETTLE + 0.01), 1e-12);
        assertEquals(0, RouletteSpin.hop(RouletteSpin.SETTLE + 0.01), 1e-12);
        // 마지막 튐까지 공이 칸에 앉은 뒤 서버가 결과를 낸다
        assertTrue(RouletteSpin.bounceTime(RouletteSpin.BOUNCES) <= RouletteSpin.SETTLE);
        assertTrue(RouletteSpin.SPIN_TICKS / 20.0 >= RouletteSpin.SETTLE);
        for (int i = 0; i < RouletteSpin.BOUNCES; i++) assertEquals(0, RouletteSpin.hop(RouletteSpin.bounceTime(i)), 1e-9);
    }

    @Test
    void rotorIsContinuousAcrossSpins() {
        // RouletteBlockEntity.startSpin 과 같은 순서로 base 를 넘긴다
        double base = 0.3;
        long spinStart = Long.MIN_VALUE / 4;
        long[] starts = {1000, 1400, 1405, 3000};
        for (long now : starts) {
            double before = RouletteSpin.rotor(base, now, spinStart);
            base = (base + RouletteSpin.rotorExtra(now - spinStart)) % RouletteSpin.TAU;
            spinStart = now;
            double after = RouletteSpin.rotor(base, now, spinStart);
            assertEquals(0, wrap(after - before), 1e-9, "스핀 시작 @" + now);
            // 스핀 중에는 앞으로만 돌고, 끝나면 평소 속도로 돌아온다
            double prev = after;
            for (int dt = 1; dt <= RouletteSpin.SPIN_TICKS + 40; dt++) {
                double a = RouletteSpin.rotor(base, now + dt, spinStart);
                assertTrue(a > prev);
                prev = a;
            }
            double late = RouletteSpin.rotor(base, now + RouletteSpin.SPIN_TICKS + 100, spinStart) - RouletteSpin.rotor(base, now + RouletteSpin.SPIN_TICKS + 99, spinStart);
            assertEquals(RouletteSpin.IDLE, late, 1e-9);
        }
    }
}
