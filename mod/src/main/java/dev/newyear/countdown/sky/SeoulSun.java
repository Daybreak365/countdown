package dev.newyear.countdown.sky;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 서울의 실제 해 뜨는 시각·남중·해 지는 시각을 계산해 마인크래프트 시각(틱)으로 옮긴다. 인터넷 없이 날짜만으로 계산하고 오차는 1~2분이다.
 * <p>
 * 해가 지평선에 걸리는 순간을 맞춘다: 실제 일몰 = 게임의 해 중심이 지평선을 지나는 {@link #SUNSET}. 그 사이는 고르게 나눈다.
 * 겨울 낮이 짧은 만큼 게임의 낮도 짧다.
 */
public final class SeoulSun {
    static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final double LAT = Math.toRadians(37.5665), LON = 126.978;
    private static final double DAY_MS = 86_400_000.0;
    /** 게임의 해(OVERWORLD_DAY 의 SUN_ANGLE)가 90도·270도가 되는 틱. 해돋이는 다음 날 0틱보다 조금 앞이다. */
    static final int SUNRISE = 23218 - 24000, NOON = 6000, SUNSET = 12782, MIDNIGHT = 18000;

    private SeoulSun() {}

    /** 그날의 해 (에포크 밀리초). */
    public record Day(long rise, long noon, long set) {}

    /** ticks: 날짜까지 이어지는 게임 시각 (24000 으로 나눈 나머지가 하루 안의 시각). perTick: 서버 1틱(50ms)에 흐르는 양. */
    public record Sky(double ticks, double perTick) {
        public long timeOfDay() {
            return Math.floorMod((long) Math.floor(ticks), 24000L);
        }
    }

    public static Day day(LocalDate date) {
        // 표준 일출 방정식. n = 2000-01-01 12:00 UTC 부터의 날수
        double n = date.toEpochDay() - 10957 - LON / 360 + 0.0008;
        double m = Math.toRadians((357.5291 + 0.98560028 * n) % 360);
        double c = 1.9148 * Math.sin(m) + 0.02 * Math.sin(2 * m) + 0.0003 * Math.sin(3 * m);
        double l = Math.toRadians((Math.toDegrees(m) + c + 180 + 102.9372) % 360);
        double transit = n + 0.0053 * Math.sin(m) - 0.0069 * Math.sin(2 * l);
        double sinD = Math.sin(l) * Math.sin(Math.toRadians(23.4397)), cosD = Math.cos(Math.asin(sinD));
        // -0.833도: 대기 굴절과 해의 반지름을 넣은 일출·일몰의 기준
        double half = Math.acos((Math.sin(Math.toRadians(-0.833)) - Math.sin(LAT) * sinD) / (Math.cos(LAT) * cosD)) / (2 * Math.PI);
        return new Day(ms(transit - half), ms(transit), ms(transit + half));
    }

    private static long ms(double n) {
        return Math.round((n + 10957.5) * DAY_MS);
    }

    public static Sky at(long now) {
        LocalDate today = LocalDate.ofInstant(Instant.ofEpochMilli(now), KST);
        long fromMs = 0, fromTick = 0;
        for (int i = -1; i <= 1; i++) {
            Day d = day(today.plusDays(i)), next = day(today.plusDays(i + 1));
            long base = today.plusDays(i).toEpochDay() * 24000L;
            long[] at = {d.rise, d.noon, d.set, (d.set + next.rise) / 2};
            long[] tick = {base + SUNRISE, base + NOON, base + SUNSET, base + MIDNIGHT};
            for (int k = 0; k < 4; k++) {
                if (now < at[k] && fromMs != 0) {
                    double perMs = (tick[k] - fromTick) / (double) (at[k] - fromMs);
                    return new Sky(fromTick + (now - fromMs) * perMs, perMs * 50);
                }
                fromMs = at[k];
                fromTick = tick[k];
            }
        }
        throw new IllegalStateException("no sun for " + now);   // 앞뒤 하루씩 보므로 오지 않는다
    }
}
