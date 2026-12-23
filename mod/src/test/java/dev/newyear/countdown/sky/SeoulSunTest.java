package dev.newyear.countdown.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class SeoulSunTest {
    private static long at(LocalDate d, int h, int m) {
        return d.atTime(h, m).atZone(SeoulSun.KST).toInstant().toEpochMilli();
    }

    private static void near(LocalDate d, int h, int m, long ms) {
        assertEquals(0, (ms - at(d, h, m)) / 60_000.0, 3, d + " " + LocalTime.of(h, m));
    }

    /** 천문연이 발표하는 서울의 일출·일몰 (해마다 1분 안쪽으로 같다). */
    @Test
    void matchesPublishedTimes() {
        LocalDate newYear = LocalDate.of(2027, 1, 1), summer = LocalDate.of(2027, 6, 21);
        near(newYear, 7, 47, SeoulSun.day(newYear).rise());
        near(newYear, 17, 24, SeoulSun.day(newYear).set());
        near(summer, 5, 11, SeoulSun.day(summer).rise());
        near(summer, 19, 57, SeoulSun.day(summer).set());
    }

    @Test
    void sunTouchesTheHorizonAtTheRealMoment() {
        SeoulSun.Day d = SeoulSun.day(LocalDate.of(2026, 12, 31));
        assertEquals(SeoulSun.SUNSET, SeoulSun.at(d.set()).timeOfDay(), 1);
        assertEquals(24000 + SeoulSun.SUNRISE, SeoulSun.at(d.rise()).timeOfDay(), 1);
        assertEquals(SeoulSun.NOON, SeoulSun.at(d.noon()).timeOfDay(), 1);
        // 자정 불꽃은 깊은 밤이라 하늘을 따로 돌리지 않는다 (FireworksServer 15000~21000)
        long midnight = SeoulSun.at(at(LocalDate.of(2027, 1, 1), 0, 0)).timeOfDay();
        assertTrue(midnight > 17000 && midnight < 18000, "" + midnight);
    }

    /** 일 년 내내 거꾸로 가거나 튀지 않고, 알려 주는 빠르기가 실제로 흐르는 양과 같다. */
    @Test
    void alwaysFlowsSmoothly() {
        long t = at(LocalDate.of(2026, 12, 1), 0, 0), end = at(LocalDate.of(2027, 12, 5), 0, 0);
        double prev = SeoulSun.at(t).ticks();
        for (; t < end; ) {
            double rate = SeoulSun.at(t).perTick();
            t += 60_000;
            double cur = SeoulSun.at(t).ticks();
            assertTrue(cur > prev && cur - prev < 40, "jump at " + t);
            assertTrue(Math.abs(cur - prev - rate * 1200) < 12, "rate at " + t);
            prev = cur;
        }
    }

    @Test
    void nearestKeepsTheDayCount() {
        assertEquals(48100, RealTimeSky.nearest(47900, 100));
        assertEquals(47900, RealTimeSky.nearest(48100, 23900));
        assertEquals(18000, RealTimeSky.nearest(10, 18000));
        assertEquals(500, RealTimeSky.nearest(500, 500));
    }
}
