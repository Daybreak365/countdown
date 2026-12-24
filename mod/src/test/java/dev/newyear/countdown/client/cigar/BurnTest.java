package dev.newyear.countdown.client.cigar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.newyear.countdown.cigar.Vitola;
import org.junit.jupiter.api.Test;

class BurnTest {
    private static void sane(Burn b) {
        for (float v : b.t) assertTrue(v >= 19.9f && v <= 1150.1f, "온도 " + v);
        for (float v : b.fuel) assertTrue(v >= -1e-3f && v <= 1.001f, "연료 " + v);
        for (float v : b.coal) assertTrue(v >= 0 && v <= 1.001f, "숯 " + v);
        assertTrue(Float.isFinite(b.smoke) && Float.isFinite(b.glow) && Float.isFinite(b.front));
    }

    /** 여덟 종류를 여러 씨앗으로 끝까지 태워도 터지지 않고, 서버가 아는 자리를 따라간다. */
    @Test
    void followsTheServerForEveryVitola() {
        for (Vitola v : Vitola.values()) for (long seed = 1; seed <= 3; seed++) {
            Burn b = new Burn(v.length, v.density, seed * 7919);
            float target = v.length - 1;
            b.jump(target, v.length, true);
            assertTrue(b.burning(), v + " 불이 붙지 않았다");
            float worst = 0;
            for (int s = 0; s < 20 * 60 * 4; s++) {
                boolean draw = s % 500 < 60;
                target = Math.max(v.stub(), target - (draw ? 0.012f : 0.0035f));
                b.advance(0.05f, draw ? 0.9f : 0, 0, 0, 0.1f, target, true);
                if (s > 400) worst = Math.max(worst, Math.abs(b.front - target));
            }
            sane(b);
            assertTrue(b.burning(), v + " 저절로 꺼졌다");
            assertTrue(worst < 5, v + " 어긋남 " + worst);
        }
    }

    @Test
    void drawingGlowsAndWaterKills() {
        Burn b = new Burn(124, 1.08f, 42);
        b.jump(110, 118, true);
        for (int i = 0; i < 200; i++) b.advance(0.05f, 0, 0, 0, 0, 110, true);
        float rest = b.glow, smoke = b.smoke;
        for (int i = 0; i < 50; i++) b.advance(0.05f, 1, 0, 0, 0, 110, true);
        assertTrue(b.glow > rest, "빨아도 더 달아오르지 않는다");
        assertTrue(b.smoke > smoke);
        b.douse();
        for (int i = 0; i < 200; i++) b.advance(0.05f, 0, 0, 0, 0, 110, false);
        assertFalse(b.burning());
        sane(b);
    }

    @Test
    void sameSeedSameCigar() {
        Burn a = new Burn(150, 1, 9), b = new Burn(150, 1, 9), c = new Burn(150, 1, 10);
        for (Burn x : new Burn[]{a, b, c}) {
            x.jump(140, 150, true);
            for (int i = 0; i < 300; i++) x.advance(0.05f, 0.5f, 0, 0, 0, 138, true);
        }
        for (int i = 0; i < Burn.NT; i++) assertEquals(a.edge[i], b.edge[i]);
        float d = 0;
        for (int i = 0; i < Burn.NT; i++) d += Math.abs(a.edge[i] - c.edge[i]);
        assertTrue(d > 0.5f, "씨앗이 달라도 똑같이 탄다");
    }

    @Test
    void ashDropsToTheFrontOnly() {
        Burn b = new Burn(124, 1, 3);
        b.jump(90, 118, true);
        b.drop(20);
        assertEquals(b.front, b.end, 1e-3f);
    }

    /** 재떨이에 가만히 둔 시가도 서버가 끌 때까지는 계속 타며 연기를 낸다. */
    @Test
    void smouldersWhileResting() {
        for (Vitola v : Vitola.values()) {
            Burn b = new Burn(v.length, v.density, 31 + v.ordinal());
            float target = v.length - 7;
            b.jump(target, v.length, true);
            for (int s = 0; s < 20 * 200; s++) {
                target -= v.burnRate * 0.030f * 3 / 20;
                b.advance(0.05f, 0, 0, 1.57f, 0.1f, target, true);
                if (s > 100 && s % 200 == 0) assertTrue(b.burning() && b.smoke > 0.5f, v + " " + s / 20 + "초: 연기 " + b.smoke + " 불씨 " + b.glow);
            }
        }
    }
}
