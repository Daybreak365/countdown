package dev.newyear.countdown.fireworks;

/**
 * 소리 사건. time 은 그 일이 일어난 쇼 시각이고, 듣는 사람에게는 거리 / 음속 만큼 늦게 도착한다.
 * volume 은 가까이서 들을 때 기준(거리 감쇠는 클라이언트가 한다), size 는 불꽃 반지름(클수록 낮고 무거운 소리).
 */
public record FwEvent(double time, Kind kind, double x, double y, double z, float volume, float pitch) {
    public enum Kind {
        /** 발사통에서 쿵 하고 쏘아 올리는 소리. */
        LIFT,
        /** 휘파람처럼 오르는 소리. */
        WHISTLE,
        /** 공중에서 터지는 소리. */
        BURST,
        /** 섬광탄의 굉음. */
        SALUTE,
        /** 타닥타닥 작은 폭음. */
        CRACKLE,
        /** 버들·가무로 불티가 지글거리는 소리. */
        HISS,
        /** 지상에서 혜성·부채를 쏘는 쉭 소리. */
        COMET
    }

    /** 음속 (블록 = 미터). */
    public static final double SPEED_OF_SOUND = 343.0;
}
