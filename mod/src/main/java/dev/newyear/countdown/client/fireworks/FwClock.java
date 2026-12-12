package dev.newyear.countdown.client.fireworks;

import dev.newyear.countdown.client.ClientCountdown;

/**
 * 불꽃·스파클러가 쓰는 시계. 평소에는 서버에 맞춘 시계이고, 영상으로 내보내는 동안에는 되돌려 보는 장면의 시각이다
 * (그때는 실제 시간과 상관없이 한 프레임에 정해진 만큼만 흐른다).
 */
public final class FwClock {
    private FwClock() {}

    private static boolean replay;
    private static long replayMs;
    private static double replayFrac;

    /** 지금 시각(ms). */
    public static long nowMs() {
        return replay ? replayMs : ClientCountdown.now();
    }

    /** 지금 시각(초, ms 보다 잘게). */
    public static double nowSec() {
        return replay ? replayMs / 1000.0 + replayFrac : ClientCountdown.now() / 1000.0;
    }

    public static boolean replaying() {
        return replay;
    }

    /** 되돌려 보는 시각을 정한다(초 단위 소수까지). */
    public static void setReplay(double epochSec) {
        replay = true;
        replayMs = (long) Math.floor(epochSec * 1000.0);
        replayFrac = epochSec - replayMs / 1000.0;
    }

    public static void endReplay() {
        replay = false;
    }
}
