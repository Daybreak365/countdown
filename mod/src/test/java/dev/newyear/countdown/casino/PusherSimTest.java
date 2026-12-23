package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** 칩 밀어내기: 칩은 생기거나 사라지지 않고, 어느 컴퓨터에서나 똑같이 움직인다. */
class PusherSimTest {
    /** n 닢을 gap 틱마다 넣는다. {앞으로 떨어진 것, 옆으로 빠진 것, 가장 많이 한꺼번에 떨어진 수}. */
    private static int[] play(PusherSim s, Random r, int n, int gap, double spread) {
        int[] c = new int[3], now = new int[1];
        long t = s.tick;
        for (int i = 0; i < n; i++) {
            assertTrue(s.drop(t + PusherSim.DROP_TICKS, (float) ((r.nextDouble() * 2 - 1) * spread), 0));
            for (int k = 0; k < gap; k++) {
                now[0] = 0;
                s.advance(++t, (kind, x, z, y, won) -> {
                    c[won ? 0 : 1]++;
                    if (won) now[0]++;
                });
                c[2] = Math.max(c[2], now[0]);
            }
        }
        return c;
    }

    @Test
    void chipsAreNeverMadeOrLost() {
        PusherSim s = new PusherSim();
        PusherSim.fill(s, new Random(3));
        int start = s.n;
        assertTrue(start > 120 && start < PusherSim.MAX - 20, "처음 더미 " + start);
        int[] c = play(s, new Random(4), 600, 8, 0.3);
        assertEquals(start + 600, s.n + s.queued + c[0] + c[1]);
        for (int i = 0; i < s.n; i++) {
            assertTrue(Float.isFinite(s.x[i]) && Float.isFinite(s.z[i]));
            assertTrue(s.layer[i] >= 0 && s.layer[i] < PusherSim.LAYERS);
            assertTrue(Math.abs(s.x[i]) <= PusherSim.W + 0.05f);
        }
    }

    /** 어디로 넣어도 옆 틈으로 빠지는 칩이 있어, 넣은 만큼 다 떨어지지는 않는다. 그래도 절반은 훌쩍 넘게 떨어진다. */
    @Test
    void everyAimLosesSomeChips() {
        for (double spread : new double[]{0.0, 0.1, 0.32}) {
            PusherSim s = new PusherSim();
            PusherSim.fill(s, new Random(8));
            play(s, new Random(1), 200, 8, spread);
            int[] c = play(s, new Random(2), 1200, 8, spread);
            double back = c[0] / 1200.0;
            assertTrue(back > 0.6 && back < 0.93, "폭 " + spread + " → " + back);
            assertTrue(c[2] >= 3, "한꺼번에 떨어지는 재미");
        }
    }

    /** 스냅샷에서 이어 돌린 쪽과 처음부터 돌린 쪽, 한 번에 건너뛴 쪽이 모두 같다. */
    @Test
    void copiesStayIdentical() {
        PusherSim a = new PusherSim();
        PusherSim.fill(a, new Random(5));
        play(a, new Random(6), 40, 8, 0.3);
        PusherSim b = new PusherSim(), c = new PusherSim();
        b.copy(a);
        c.copy(a);
        for (PusherSim s : new PusherSim[]{a, b, c}) s.drop(a.tick + 8, 0.1f, 1);
        long end = a.tick + 700;
        for (long t = a.tick + 1; t <= end; t++) a.advance(t, (k, x, z, y, w) -> {});
        for (long t = b.tick + 3; t < end; t += 3) b.advance(t, (k, x, z, y, w) -> {});
        b.advance(end, (k, x, z, y, w) -> {});
        c.advance(end, (k, x, z, y, w) -> {});
        for (PusherSim s : new PusherSim[]{b, c}) {
            assertEquals(a.n, s.n);
            assertEquals(a.tick, s.tick);
            assertArrayEquals(Arrays.copyOf(a.x, a.n), Arrays.copyOf(s.x, s.n));
            assertArrayEquals(Arrays.copyOf(a.z, a.n), Arrays.copyOf(s.z, s.n));
            assertArrayEquals(Arrays.copyOf(a.layer, a.n), Arrays.copyOf(s.layer, s.n));
        }
    }

    @Test
    void leftAloneItFallsAsleep() {
        PusherSim s = new PusherSim();
        PusherSim.fill(s, new Random(9));
        s.drop(s.tick + 8, 0, 0);
        assertFalse(s.asleep());
        s.advance(s.tick + 2000, (k, x, z, y, w) -> {});
        assertTrue(s.asleep());
        int n = s.n;
        long far = s.tick + 1_000_000;
        s.advance(far, (k, x, z, y, w) -> fail());
        assertEquals(far, s.tick);
        assertEquals(n, s.n);
    }
}
