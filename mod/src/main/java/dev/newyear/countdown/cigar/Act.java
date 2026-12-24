package dev.newyear.countdown.cigar;

/**
 * 시가를 피우는 사람이 하고 있는 동작. 서버는 무엇을 언제 시작했는지만 정하고, 몸짓은 클라이언트가 시작 시각에서 셈한다.
 * 동작 안의 시각(초)은 서버가 상태를 바꾸는 때와 클라이언트가 소리·접촉을 맞추는 때로 함께 쓴다.
 */
public enum Act {
    NONE(0), EQUIP(0.7f), TAKE(5.2f), TWIRL(2.4f), CUT(3.4f), LIGHT(9.2f), CHECK(1.7f),
    /** 손에 들고 쉰다. */
    IDLE(0),
    /** 입으로 가져가 빤다 (놓을 때까지). */
    DRAW(0), EXHALE(3.6f),
    TO_MOUTH(1.1f), MOUTH(0), MOUTH_DRAW(0), MOUTH_EXHALE(2.6f), FROM_MOUTH(0.9f),
    TAP(1.5f), TAP_TRAY(2.2f), INSPECT(3.6f), BAND(4.0f), TO_TRAY(1.8f), FROM_TRAY(1.6f), STUB(3.4f), STOW(1.0f), THROW(1.2f);

    /** 길이(초). 0 이면 끝이 정해지지 않은 동작. */
    public final float len;

    Act(float len) {
        this.len = len;
    }

    private static final Act[] ALL = values();

    public static Act of(int i) {
        return ALL[Math.clamp(i, 0, ALL.length - 1)];
    }

    public int ticks() {
        return Math.round(len * 20);
    }

    /** 동작 안에서 일이 벌어지는 때 (초). */
    public static final float TAKE_OUT = 2.7f, CUT_AT = 1.55f, FLAME_ON = 1.15f, FLAME_OFF = 7.4f, FLAME_AT_FOOT = 1.75f,
            LIPS = 0.62f, TAP_HIT = 0.72f, TRAY_HIT = 1.0f, BAND_OFF = 2.7f, SET_DOWN = 1.15f, PICK = 0.75f, STUB_AT = 1.0f, THROW_AT = 0.55f;

    /** 시가가 입에 물려 있고 손이 비는 동작. */
    public boolean mouth() {
        return this == MOUTH || this == MOUTH_DRAW || this == MOUTH_EXHALE;
    }

    public boolean busy() {
        return len > 0 && this != EXHALE && this != MOUTH_EXHALE && this != EQUIP;
    }

    /** 내뿜는 연기의 길이 (초): 머금은 시간에 따라. */
    public static float exhale(float held) {
        return 0.7f + 2.1f * Math.min(1, held / 3.2f);
    }
}
