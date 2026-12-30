package dev.newyear.countdown.jjan;

/**
 * 짠: 원본과 같아야 하는 수치 규칙(잔량, 음주량, 취기, 짠 강도). Minecraft 와 무관한 순수 계산이라 단위 테스트로 검증한다.
 * 취기는 게임 속 숫자이며 실제 혈중알코올농도와 관계없다.
 */
public final class JjanRules {
    /** 한 모금은 최초 제공량의 34%. */
    public static final double SIP = 0.34;
    /** 이 값보다 적게 남으면 빈 잔. */
    public static final double EMPTY = 0.02;
    /** 이 값보다 많이 남아 있으면 리필 불가(원본 UI). */
    public static final double REFILL_FULL = 0.97;

    /** 채우는 값: 비운 만큼만 낸다 (반올림, 공짜가 아닌 술은 적어도 칩 하나). */
    public static int refillPrice(int price, double fill) {
        if (price <= 0) return 0;
        return (int) Math.max(1, Math.round(price * Math.max(0, Math.min(1, 1 - fill))));
    }

    public static final double INTOX_MAX = 1.6;
    public static final double INTOX_PER_ML = 1.0 / 60.0;
    public static final double INTOX_DECAY_PER_SEC = 0.0035;
    public static final double DISPLAY_UP_PER_SEC = 0.06;
    public static final double DISPLAY_DOWN_PER_SEC = 0.12;

    /**
     * 웹 원작의 cm → 블록. 탁자 배치를 옮긴 비율과 같다 (원탁 반지름 68cm → 1.85블록, 잔 자리 48cm → 1.3블록).
     * 잔 물리·짠 판정·카메라의 원작 상수는 모두 이 값을 곱해 쓴다. 그래서 같은 마우스 움직임이 원작과 같은 세기의 짠이 된다.
     */
    public static final double CM = 0.027;

    /** 잔을 들면 잔 몸통 가운데(contactMid)가 상판 위 이 높이에 온다 (원작 LIFT 30cm). 모든 잔이 같은 높이라 서로 닿는다. */
    public static final double LIFT = 30 * CM;
    /** 짠이 되는 최소 접근 속도 (원작 CLINK_MIN_SPEED 10cm/s). */
    public static final double CLINK_MIN_SPEED = 10 * CM;
    /** 잔에서 멀리 눌렀을 때는 이만큼만 떨어진 채로 따라온다 (원작 GRAB_REACH 48cm). */
    public static final double GRAB_REACH = 48 * CM;
    /** 한 번 짠 하면 이만큼 떨어졌다가 다시 와야 또 소리가 난다 (원작 REARM 2cm). */
    public static final double SOUND_REARM_GAP = 2 * CM;
    /** 짠 횟수는 이만큼 떨어졌다 다시 부딪혀야 하나 더 센다 (원작 COUNT_REARM 6cm). */
    public static final double COUNT_REARM_GAP = 6 * CM;
    /** 같은 잔 쌍의 소리 간격(초, 원작 140ms)과 횟수 간격(원작 650ms). 서버는 틱으로 쓴다. */
    public static final double SOUND_GAP_SECONDS = 0.14, COUNT_GAP_SECONDS = 0.65;
    public static final int SOUND_COOLDOWN = 3;
    public static final int COUNT_COOLDOWN = 13;

    /** 연출 시간 (원본 초 → 틱, 올림). */
    public static final double SIP_SECONDS = 1.55;

    /** 원샷으로 이어지는 마시기 버튼 누름 시간(초). */
    public static final double HOLD_FOR_SHOT = 0.85;

    private JjanRules() {}

    /** 한 모금이 남은 양을 모두 비우는 잔인지: 술의 shot 속성, 소주잔, 샷잔. */
    public static boolean sipEmpties(boolean drinkShot, String glassId) {
        return drinkShot || "soju".equals(glassId) || "shot".equals(glassId);
    }

    /** 한 모금 뒤 남은 양. */
    public static double afterSip(double before, boolean empties) {
        return empties ? 0 : Math.max(0, before - SIP);
    }

    public static boolean isEmpty(double fill) {
        return fill < EMPTY;
    }

    public static int sipTicks() {
        return (int) Math.ceil(SIP_SECONDS * 20);
    }

    /** 원샷 연출: 1.55 + 남은 양(초). */
    public static int chugTicks(double before) {
        return (int) Math.ceil((SIP_SECONDS + before) * 20);
    }

    /** 마신 양(ml)과 그 안의 알코올(ml, 게임 수치). */
    public static double consumedMl(double before, double after, int capacityMl) {
        return Math.max(0, before - after) * capacityMl;
    }

    public static double alcoholMl(double consumedMl, double abv) {
        return consumedMl * abv / 100.0;
    }

    /** 마신 알코올만큼 취기 목표를 올린다 (최대 1.6). */
    public static double addIntox(double target, double alcoholMl) {
        return Math.min(INTOX_MAX, target + alcoholMl * INTOX_PER_ML);
    }

    /** 꿀물·헛개수·숙취해소 음료: 한 잔을 다 마시면 relief 만큼, 덜 마시면 마신 비율만큼 취기 목표가 내려간다 (0 아래로는 안 간다). */
    public static double relieve(double target, double relief, double drankFraction) {
        if (!(relief > 0) || !(drankFraction > 0)) return target;
        return Math.max(0, target - relief * Math.min(1, drankFraction));
    }

    /** 앉은뱅이술(한산소곡주): 한 잔을 다 마실 때마다 일어날 수 없는 시간(초), 그리고 쌓일 수 있는 최대. */
    public static final double LEGS_PER_GLASS = 14, LEGS_MAX = 40;

    /** 앉은뱅이술을 마신 뒤 "다리가 풀린" 채 남은 시간(초): 지금 남은 시간에 마신 비율만큼 더한다. */
    public static double legsAfter(double secondsLeft, double drankFraction) {
        double add = LEGS_PER_GLASS * Math.max(0, Math.min(1, drankFraction));
        return Math.min(LEGS_MAX, Math.max(0, secondsLeft) + add);
    }

    /** 샷 룰렛: 여섯 잔 중 한 잔 꼴로 걸린다. roll 은 0..ROULETTE_ODDS-1 의 고른 수. */
    public static final int ROULETTE_ODDS = 6;

    public static boolean rouletteHit(int roll) {
        return Math.floorMod(roll, ROULETTE_ODDS) == 0;
    }

    /** 같이 마시는 사발(스콜피온 볼)에 빨대를 꽂아 한 번 빨아들이는 양 (최초 제공량 대비). */
    public static final double SHARE_SIP = 0.18;

    /** 시간이 지나 깬다. 시계가 뒤로 가면(음수) 적용하지 않는다. */
    public static double decay(double target, double elapsedSeconds) {
        if (!(elapsedSeconds > 0)) return target;
        return Math.max(0, target - INTOX_DECAY_PER_SEC * elapsedSeconds);
    }

    /** 표시 값은 목표를 향해 오를 때 초당 0.06, 내릴 때 초당 0.12 움직인다. */
    public static double approachDisplayed(double displayed, double target, double seconds) {
        if (displayed < target) return Math.min(target, displayed + DISPLAY_UP_PER_SEC * seconds);
        return Math.max(target, displayed - DISPLAY_DOWN_PER_SEC * seconds);
    }

    /** 단계가 시작되는 취기 (표시값): 말짱 0, 기분 좋음 0.1, 알딸딸 0.3, 어질어질 0.55, 만취 0.8. */
    public static final double[] STAGE_FLOOR = {0, 0.1, 0.3, 0.55, 0.8};

    /** 취기 단계 0 말짱, 1 기분 좋음, 2 알딸딸, 3 어질어질, 4 만취. */
    public static int stage(double displayed) {
        int s = 0;
        while (s + 1 < STAGE_FLOOR.length && displayed >= STAGE_FLOOR[s + 1]) s++;
        return s;
    }

    /** 만취에서 더 마실 때 쓰러질 확률의 세기: 소주 한 잔(약 8.5ml)에 약 19%, 40도 술 45ml 에 약 36%. */
    static final double BLACKOUT_RISK = 1.5;

    /**
     * 이번에 마신 술로 필름이 끊길 확률. 마시기 전에 이미 만취(displayed)여야 하고, 가만히 취해 있기만 하면 쓰러지지 않는다.
     * 마신 알코올에 따라 커지며, 같은 양이면 나눠 마시든 한 번에 마시든 확률이 같다.
     */
    public static double blackoutChance(double displayed, double alcoholMl) {
        if (stage(displayed) < 4 || !(alcoholMl > 0)) return 0;
        return 1 - Math.exp(-BLACKOUT_RISK * alcoholMl * INTOX_PER_ML);
    }

    public static final String[] STAGE_KEYS = {"sober", "good", "tipsy", "dizzy", "drunk"};

    /**
     * 지금 단계가 끝날 때까지 남은 초 (취기 상태 효과의 시간). 말짱이면 0.
     * 표시값이 다음 단계로 오르는 중이면 거기 닿을 때까지(초당 0.06), 목표가 이미 이 단계 아래면 표시값이 내려갈 때까지(초당 0.12),
     * 아니면 목표가 깨서(초당 0.0035) 이 단계 바닥에 닿을 때까지 (표시값은 그보다 훨씬 빨리 목표를 따라잡는다).
     */
    public static double stageSecondsLeft(double displayed, double target) {
        int s = stage(displayed);
        if (s == 0) return 0;
        double floor = STAGE_FLOOR[s];
        if (s + 1 < STAGE_FLOOR.length && target >= STAGE_FLOOR[s + 1]) return (STAGE_FLOOR[s + 1] - displayed) / DISPLAY_UP_PER_SEC;
        if (target < floor) return (displayed - floor) / DISPLAY_DOWN_PER_SEC;
        return (target - floor) / INTOX_DECAY_PER_SEC;
    }

    /** 짠 강도 0.05..1 (원작 strengthOf: (속도 − 6cm/s) / 170cm/s). 접근 속도는 블록/초. */
    public static double clinkStrength(double approachSpeed) {
        return Math.max(0.05, Math.min(1.0, (approachSpeed - CLINK_MIN_SPEED * 0.6) / (170 * CM)));
    }

    /** 원본 cm 복셀 → Minecraft 블록. 잔은 보기 좋게 실제보다 약 3배 크게 (1cm = 1/32 블록). */
    public static final double GLASS_SCALE = 1.0 / 32.0;

    /**
     * 취기 → 화면 어지러움(바닐라 멀미 세기 0..1). 말짱(0.1 미만)이면 0, 취할수록 커져 1.4 에서 최대.
     * 원본 drunkCamera 의 흔들림 곡선(취기^1.3)을 따른다. 대략 알딸딸 0.09~0.25, 어질어질 0.25~0.45, 만취 0.45~1.
     */
    public static double nausea(double displayed, boolean reduced) {
        double d = (Math.min(1.4, displayed) - 0.1) / 1.3;
        if (!(d > 0)) return 0;
        return Math.pow(d, 1.3) * (reduced ? 0.4 : 1.0);
    }

    /**
     * 취하면 잡은 잔이 손을 따라 비틀비틀 (원작 stepMe): 목표점에 더할 {x, z} (블록). time 은 초.
     * 흔들림 세기는 취기(최대 1.4)에 비례하고, 효과 줄이기를 켜면 0.4 배.
     */
    public static double[] heldWobble(double time, double intox, boolean reduced) {
        double w = Math.min(1.4, Math.max(0, intox)) * (reduced ? 0.4 : 1.0);
        if (w <= 0) return new double[]{0, 0};
        return new double[]{(Math.sin(time * 2.3) * 7 + Math.sin(time * 5.1) * 2) * w * CM, Math.cos(time * 1.7) * 5 * w * CM};
    }

    /** 취해서 흔들리는 화면의 세기 (원작 drunkCamera: 취기^1.3, 최대 1.4). */
    public static double swayWeight(double intox, boolean reduced) {
        return Math.pow(Math.min(1.4, Math.max(0, intox)), 1.3) * (reduced ? 0.4 : 1.0);
    }
}
