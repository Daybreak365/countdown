package dev.newyear.countdown.jjan;

import java.util.UUID;

/**
 * 한 자리에 앉은 플레이어의 술자리 상태 (서버). 잔 위치는 테이블 로컬 좌표(블록), 잔 바닥 기준.
 * 좌석·세션·잔 위치·잔 동작·잔량을 서로 다른 값으로 둔다 (빈 잔을 든 상태가 가능하도록).
 * 잔 위치는 그 사람의 클라이언트가 원작 물리로 움직여 알려 온 값이고(영역 안으로만 받는다), 잔량·취기·횟수는 서버가 정한다.
 */
public final class JjanSession {
    // 세션 상태
    public static final int SELECTING = 0, ACTIVE = 1, LEAVING = 2, CLOSED = 3;
    // 잔 위치: 탁자에 놓임, 들고 있음
    public static final int RESTING = 0, RAISED = 1;
    // 잔 동작
    public static final int IDLE = 0, PREPARING = 1, SIPPING = 2, CHUGGING = 3, REFILLING = 4;

    final UUID player;
    final int seat;
    final long sessionId;
    int state = SELECTING;
    int actionId;

    // 주문 (ordered 가 false 면 아직 잔이 없다)
    boolean ordered;
    JjanCatalog.Drink drink;
    JjanCatalog.Variant variant;
    JjanCatalog.Glass glass;

    int pose = RESTING;
    int action = IDLE;
    long actionStart;
    int actionLen;

    double fill;        // 남은 비율 0..1 (확정값)
    double fillFrom;    // 연출 시작 때의 값
    double x, y, z;     // 잔 바닥 위치 (로컬)
    /** 마지막으로 들고 있던 틱 (놓은 직후의 짠을 받아 주려고). */
    long heldTick = Long.MIN_VALUE / 2;
    /** 이번 틱에 잔이 움직였다 (위치를 바로 퍼뜨린다). */
    boolean moved;

    int clinks;
    double consumedMl;
    /** 샷 룰렛: 이번 잔이 고량주인지 (주문·채우기 때마다 새로 정하고, 마셔 봐야 안다). */
    boolean rouletteHit;
    /** 같이 마시는 사발에 마지막으로 빨대를 꽂은 틱. */
    long lastShare = -100;
    int say = -1;

    // 안주 접시 (술과 함께 나온다): 남은 조각 수, 다 먹으면 다시 채워질 시각, 마지막으로 집어 간 자리와 그 시각
    int anjuLeft;
    int anjuChoice = -1;   // 직접 고른 안주 번호 (-1 = 술에 어울리는 것으로)
    long anjuRefill = -1;
    int anjuEater = -1;
    long anjuTick;
    long lastEat = -100;
    /** 마신 술의 배고픔 우수리 (1 이 모이면 채운다). */
    final double[] belly = new double[1];
    long sayTick;

    JjanSession(UUID player, int seat, long sessionId) {
        this.player = player;
        this.seat = seat;
        this.sessionId = sessionId;
    }

    boolean busy() {
        return action != IDLE;
    }

    /** 짠을 할 수 있는 상태: 잔이 있고, 아무 동작(만들기·마시기·채우기)도 하지 않는다. 빈 잔도 된다. */
    boolean canClink() {
        return state == ACTIVE && ordered && action == IDLE;
    }

    double radius() {
        return glass.contactR() * JjanRules.GLASS_SCALE;
    }

    double low() {
        return y + glass.contactLow() * JjanRules.GLASS_SCALE;
    }

    double high() {
        return y + glass.height() * JjanRules.GLASS_SCALE;
    }
}
