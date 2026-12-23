package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** 핀볼: 같은 씨앗이면 같은 공, 언제나 끝이 있고, 가장 잘 쏘는 사람도 오래 하면 잃는다. */
class PinballSimTest {
    @Test
    void sameSeedSameBall() {
        for (long s = 1; s < 40; s++) {
            PinballSim.Run a = PinballSim.run(s, 0.37f, 2), b = PinballSim.run(s, 0.37f, 2);
            assertArrayEquals(a.x(), b.x());
            assertArrayEquals(a.v(), b.v());
            assertEquals(a.hits(), b.hits());
            assertEquals(a.cents(), b.cents());
        }
    }

    @Test
    void everyBallStaysOnTheTableAndEnds() {
        for (int i = 0; i < 1200; i++) {
            PinballSim.Run r = PinballSim.run(i * 77L, i % 21 / 20f, i & 3);
            assertTrue(r.ticks() > 20 && r.ticks() <= PinballSim.MAX_TICKS);
            assertTrue(r.cents() >= 0 && r.cents() <= PinballSim.MAX_CENTS);
            int was = 0;
            for (PinballSim.Hit h : r.hits()) {
                assertTrue(h.at() <= r.end() && h.cents() >= was);
                was = h.cents();
            }
            assertEquals(r.cents(), was);
            for (int k = 0; k <= r.end(); k++) {
                float x = r.x()[k], v = r.v()[k];
                assertTrue(Math.abs(x) < PinballSim.HALF + 0.01f && v > -0.01f && v < PinballSim.TOP + 0.01f, i + " " + x + " " + v);
            }
        }
    }

    /** 약하게 쏘면 오른쪽 길, 세게 쏘면 왼쪽 길로 간다. */
    @Test
    void thePullChoosesTheLane() {
        float[] power = {0.85f, 0.55f, 0.28f, 0.04f};
        for (int lane = 0; lane < 4; lane++) {
            int right = 0;
            for (int i = 0; i < 200; i++) {
                for (PinballSim.Hit h : PinballSim.run(i * 31L + 5, power[lane], lane).hits()) if (h.kind() == PinballSim.SKILL) right++;
            }
            assertTrue(right > 110, "길 " + lane + " " + right);
        }
    }

    /** 씨앗을 고정한 만 판: 늘 불 켜진 길을 노리는 사람의 환급률 (잭팟은 따로 센다: 드물어서 표본이 흔들린다). */
    @Test
    void theBestAimStillLosesInTheLongRun() {
        float[] power = {0.82f, 0.55f, 0.28f, 0.04f};
        long plain = 0;
        int jackpots = 0, n = 10000;
        for (int i = 0; i < n; i++) {
            PinballSim.Run r = PinballSim.run(i * 1000003L, power[i & 3], i & 3);
            boolean jackpot = r.hits().stream().anyMatch(h -> h.kind() == PinballSim.JACKPOT);
            plain += r.cents() - (jackpot ? 2000 : 0);
            if (jackpot) jackpots++;
        }
        double base = plain / (100.0 * n);
        assertTrue(base > 0.75 && base < 0.90, "잭팟 빼고 " + base);
        assertTrue(jackpots > n / 500 && jackpots < n / 160, "잭팟 " + jackpots);
    }

    /** 공이 빠진 뒤 서버의 끝 신호가 늦게 와도 (지연) 마지막 자리를 그린다: 넘겨 읽어 게임이 꺼진 적이 있다. */
    @Test
    void positionsPastTheEndStayAtTheDrain() {
        PinballSim.Run run = PinballSim.run(5, 0.4f, 1);
        for (int late : new int[]{0, 1, 2, 400}) {
            assertEquals(run.x()[run.end()], run.px(run.end() + late));
            assertEquals(run.v()[run.end()], run.pv(run.end() + late));
        }
        assertEquals(run.x()[0], run.px(-3));
        assertEquals(run.x()[7], run.px(7));
    }
}
