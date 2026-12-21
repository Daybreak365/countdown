package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.newyear.countdown.casino.ChinchiroRules.Hand;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ChinchiroRulesTest {
    static Hand hand(int a, int b, int c) {
        return ChinchiroRules.hand(new int[]{a, b, c}, false);
    }

    @Test
    void hands() {
        assertEquals(ChinchiroRules.PINZORO, hand(1, 1, 1).type());
        assertEquals(new Hand(ChinchiroRules.ZOROME, 4), hand(4, 4, 4));
        assertEquals(ChinchiroRules.SHIGORO, hand(6, 4, 5).type());
        assertEquals(ChinchiroRules.HIFUMI, hand(3, 1, 2).type());
        assertEquals(new Hand(ChinchiroRules.POINT, 6), hand(2, 6, 2));
        assertEquals(new Hand(ChinchiroRules.POINT, 1), hand(5, 5, 1));
        assertEquals(ChinchiroRules.NONE, hand(1, 2, 6).type());
        assertEquals(ChinchiroRules.OUT, ChinchiroRules.hand(new int[]{1, 1, 1}, true).type(), "쇼벤은 눈이 좋아도 꽝");
        assertTrue(ChinchiroRules.hand(new int[]{1, 1, 1}, true).ends());
    }

    @Test
    void comparing() {
        Hand pin = hand(1, 1, 1), zoro = hand(2, 2, 2), six = hand(6, 6, 6), shi = hand(4, 5, 6), e6 = hand(3, 3, 6), e1 = hand(3, 3, 1), none = hand(1, 2, 6), hi = hand(1, 2, 3);
        Hand out = ChinchiroRules.hand(new int[]{1, 2, 3}, true);
        Hand[] order = {pin, six, zoro, shi, e6, e1, none, hi};
        for (int i = 0; i < order.length; i++) for (int j = i + 1; j < order.length; j++) {
            assertTrue(ChinchiroRules.compare(order[i], order[j]) > 0, i + " > " + j);
            assertTrue(ChinchiroRules.compare(order[j], order[i]) < 0, j + " < " + i);
            assertEquals(ChinchiroRules.compare(order[i], order[j]), -ChinchiroRules.compare(order[j], order[i]), "주고받는 배수가 같다");
        }
        assertEquals(5, ChinchiroRules.compare(pin, six));
        assertEquals(3, ChinchiroRules.compare(zoro, shi));
        assertEquals(2, ChinchiroRules.compare(shi, e6));
        assertEquals(1, ChinchiroRules.compare(e6, e1));
        assertEquals(-2, ChinchiroRules.compare(hi, e1), "히후미는 두 배로 진다");
        assertEquals(2, ChinchiroRules.compare(none, hi));
        assertEquals(-3, ChinchiroRules.compare(hi, zoro), "더 큰 쪽 배수 하나만");
        assertEquals(0, ChinchiroRules.compare(e6, hand(1, 1, 6)));
        assertEquals(0, ChinchiroRules.compare(hi, hi));
        assertEquals(-1, ChinchiroRules.compare(none, none), "둘 다 눈이 없으면 부모 승");
        assertEquals(-1, ChinchiroRules.compare(out, none));
    }

    @Test
    void money() {
        assertEquals(95, ChinchiroRules.gain(100, 1, true));
        assertEquals(500, ChinchiroRules.gain(100, 5, false));
        assertEquals(19, ChinchiroRules.gain(20, 1, true));
        assertEquals(5, ChinchiroRules.cover(100, 5000));
        assertEquals(3, ChinchiroRules.cover(100, 399));
        assertEquals(1, ChinchiroRules.cover(100, 100));
        assertEquals(0, ChinchiroRules.cover(100, 99));
    }

    /** 세 번까지 던졌을 때 나오는 눈의 정확한 확률. */
    static Map<Hand, Double> odds() {
        Map<Hand, Double> d = new HashMap<>();
        double alive = 1;
        for (int t = 0; t < ChinchiroRules.THROWS; t++) {
            d.merge(new Hand(ChinchiroRules.OUT, 0), alive * ChinchiroRules.OUT_CHANCE, Double::sum);
            double p = alive * (1 - ChinchiroRules.OUT_CHANCE) / 216, none = 0;
            for (int k = 0; k < 216; k++) {
                Hand h = hand(k % 6 + 1, k / 6 % 6 + 1, k / 36 + 1);
                if (h.type() == ChinchiroRules.NONE) none += p;
                else d.merge(h, p, Double::sum);
            }
            alive = none;
        }
        d.merge(new Hand(ChinchiroRules.NONE, 0), alive, Double::sum);
        return d;
    }

    /** 눈사람을 상대로 한 기대 반환이 90 ~ 97% 사이다. 배수 한도(가진 칩)를 줄여도 이득이 되지 않는다. */
    @Test
    void returnRate() {
        Map<Hand, Double> d = odds();
        assertEquals(1, d.values().stream().mapToDouble(v -> v).sum(), 1e-9);
        for (int cover = 1; cover <= ChinchiroRules.MAX_MULT; cover++) {
            double ev = 0, friend = 0;
            for (var c : d.entrySet()) for (var p : d.entrySet()) {
                int m = ChinchiroRules.compare(c.getKey(), p.getKey()), eff = Integer.signum(m) * Math.min(Math.abs(m), cover);
                double w = c.getValue() * p.getValue();
                ev += w * (m > 0 ? ChinchiroRules.gain(1000, eff, true) / 1000.0 : eff);
                friend += w * eff;
            }
            assertTrue(1 + ev > 0.92 && 1 + ev < 0.97, "한도 " + cover + " 배: " + (1 + ev));
            assertEquals(0.98, 1 + friend, 0.004, "사람 부모와는 거의 비슷하게");
        }
    }

    @Test
    void layout() {
        Random rng = new Random(3);
        for (int n = 0; n < 3000; n++) {
            int out = n % 4 - 1, seat = n % ChinchiroTable.ALL;
            double[][] s = ChinchiroTable.spots(rng.nextLong(), seat, out);
            for (int i = 0; i < 3; i++) {
                double r = Math.hypot(s[i][0], s[i][1]);
                if (i == out) assertTrue(r > ChinchiroTable.BOWL_R + 0.08 && r < ChinchiroTable.SEAT_R - 0.1);
                else assertTrue(r + ChinchiroTable.DIE * 0.72 < ChinchiroTable.BOWL_IN + 0.012, "바닥에 평평하게 놓인다");
                for (int j = 0; j < i; j++) assertTrue(Math.hypot(s[i][0] - s[j][0], s[i][1] - s[j][1]) > ChinchiroTable.DIE * 1.36, "주사위가 겹친다");
            }
        }
        // 자리의 버튼·칩·나온 눈이 이웃 자리와 섞이지 않는다
        for (int s = 0; s < ChinchiroTable.SEATS; s++) {
            for (int k = 0; k < 2; k++) {
                double[] b = ChinchiroTable.buttonPos(s, k, 2);
                for (int o = 0; o < ChinchiroTable.SEATS; o++) assertEquals(o == s ? k : -1, ChinchiroTable.buttonAt(o, 2, b[0], ChinchiroTable.TOP, b[1]));
            }
            double[] p = ChinchiroTable.stake(s);
            assertEquals(s, ChinchiroTable.seatAt(p[0], ChinchiroTable.TOP, p[1]));
        }
        assertTrue(ChinchiroTable.bowlY(0) < ChinchiroTable.bowlY(0.3) && ChinchiroTable.bowlY(0.4) <= ChinchiroTable.TOP + ChinchiroTable.BOWL_H + 1e-9);
        assertTrue(ChinchiroTable.PARTS.stream().noneMatch(p -> p.y0() > ChinchiroTable.TOP + 0.005 && p.y1() < ChinchiroTable.TOP + 0.017 && Math.hypot(p.x0(), p.z0()) > 0.6 && Math.hypot(p.x0(), p.z0()) < 0.8),
                "파클의 금 테가 남지 않았다");
    }
}
