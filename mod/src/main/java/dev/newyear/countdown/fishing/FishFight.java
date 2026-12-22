package dev.newyear.countdown.fishing;

/**
 * 물고기와 줄다리기 한 판 (서버·클라이언트·테스트 공용, 마인크래프트에 기대지 않는다).
 *
 * <p>규칙은 하나다: 줄을 알맞게 팽팽하게(초록, {@link #LOW} ~ {@link #HIGH}) 둔다.
 * <ul>
 * <li>잠잠할 때는 클릭 한 번이 당기기 한 번이다. 당기면 줄이 확 팽팽해졌다가 풀린다. 초록일 때 이어서 당기면 박자(combo)가 붙어 더 끌려온다.
 * 너무 빨리 당기면 줄이 붉어져 끊어지고, 너무 늦으면 느슨해져 바늘이 빠진다. 힘센 물고기는 가끔 머리를 털어({@link #shook}) 박자를 깬다.
 * <li>왼쪽·오른쪽으로 달아나거나 깊이 파고들면 시점이 그쪽으로 끌려간다({@link #drag}). 마우스로 버틸수록 줄이 팽팽하고 물고기가 빨리 지친다.
 * 그냥 끌려가면 줄이 풀리고 바늘이 빠지며, 힘센 놈에게 끝까지 버티면 끊어지므로 조금 내주어야 한다.
 * <li>뛰어오르면 바늘을 털려는 것이라 당기면 안 된다. 떨어진 직후에 당기면 크게 끌려온다.
 * </ul>
 *
 * <p>같은 씨앗과 같은 입력이면 언제나 같은 결과다: 낚는 사람의 화면이 먼저 계산해 지연 없이 보여 주고, 입력을 서버로 보내면 서버가 똑같이
 * 다시 계산해 결과를 정한다. 그래서 셈은 float 사칙연산과 정수 난수만 쓴다.
 */
public final class FishFight {
    public enum Result { GOING, LANDED, SNAPPED, UNHOOKED, SPOOLED }

    /** 물고기의 움직임: 잠잠함, 왼쪽·오른쪽으로 달아남, 깊이 파고듦, 뛰어오름. */
    public enum Move { CALM, LEFT, RIGHT, DIVE, JUMP }

    /** 이번 틱에 당긴 결과: 안 당김, 헛당김(줄이 느슨함), 제대로, 너무 셈, 받아채기(뛰어올랐다 떨어진 직후), 바늘이 들썩(공중에서 당김). */
    public enum Heave { NONE, WEAK, GOOD, HARD, CATCH, TORN }

    /** 이보다 줄이 많이 풀리면 놓친다 (처음 거리 1). */
    public static final float SPOOL = 1.5f;
    /** 줄이 알맞게 팽팽한 범위, 이보다 낮으면 바늘이 빠지고 1 을 넘으면 끊어진다. */
    public static final float LOW = 0.34f, HIGH = 0.70f, SLACK = 0.12f;
    /** 달아나기 전에 몸을 트는 틱, 뛰어오른 뒤 받아챌 수 있는 틱. */
    public static final int WARN = 6, BOON = 10;
    /** 이만큼(도) 끌려가면 버티는 힘이 없다. */
    public static final float GIVE = 26;
    /** 느슨한 채로, 붉은 채로 버티는 틱. 붉은 것을 보고(사람은 0.25초쯤) 손을 뗄 수 있어야 하므로 0.4초를 준다. */
    static final int SLACK_MAX = 22, RED_MAX = 8;
    private static final int COMBO = 5;

    private final float power;
    /** 지구력: 클수록 천천히 지친다. */
    private final float heart;
    private long rng;

    /** 남은 거리 (1 에서 시작해 0 이면 낚는다), 줄 팽팽함, 물고기 기운 (1 → 0). */
    private float dist = 1, tension = 0.5f, stamina;
    private Move move = Move.CALM;
    /** 움직이기까지 남은 예고 틱 (0 이면 이미 움직이는 중), 이 움직임의 남은 틱과 전체 틱. */
    private int warn, left, span;
    private int boon, combo, ticks;
    private float red, slack, side, resist = 1;
    private boolean lastDash, shook;
    private Heave heave = Heave.NONE;
    private Result result = Result.GOING;

    public FishFight(long seed, float power, boolean perfect) {
        this.rng = seed;
        this.power = power;
        this.stamina = perfect ? 0.8f : 1f;
        this.heart = 26f + 150f * power * power;
        this.lastDash = power < 0.5f;
        if (power < 0.4f) calm();
        else stir(false);
    }

    private int next(int bound) {
        rng += 0x9E3779B97F4A7C15L;
        long z = rng;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= z >>> 31;
        return (int) Long.remainderUnsigned(z, bound);
    }

    private void calm() {
        move = Move.CALM;
        warn = 0;
        span = left = (int) ((24 + next(20) + (1 - stamina) * 18) * (1.2f - 0.4f * power));
    }

    /** 다음 움직임을 예고한다. */
    private void stir(boolean jump) {
        int d = next(100);
        if (power >= 0.5f && jump && dist > 0.3f && d < 24) move = Move.JUMP;
        else if (power >= 0.4f && d < 44) move = Move.DIVE;
        else move = (d & 1) == 0 ? Move.LEFT : Move.RIGHT;
        warn = WARN;
        combo = 0;
        span = left = move == Move.JUMP ? 15 : 13 + (int) ((6 + next(18)) * (0.4f + 0.9f * power) * (0.5f + 0.5f * stamina));
    }

    private float vigor() {
        return 0.6f + 0.4f * stamina;
    }

    /** 달아나는 동안의 울컥거림 (0.75 ~ 1.25, 8틱마다 한 번). */
    private float jerk() {
        int k = (span - left) & 7;
        return 0.75f + 0.5f * (k < 4 ? k / 3f : (7 - k) / 3f);
    }

    /** 지금 시점을 끌고 가는 빠르기(도/틱). o = 이미 그쪽으로 끌려간 각도. 끌리지 않는 때는 0. */
    public float drag(float o) {
        if (warn > 0 || move == Move.CALM || move == Move.JUMP) return 0;
        float ease = 1 - Math.max(0, o) / (GIVE * 1.35f);
        return ease <= 0 ? 0 : (1.3f + 5.2f * power * vigor()) * jerk() * ease;
    }

    /** 물고기 쪽으로 끌려간 각도 (yaw 오른쪽 +, pitch 아래쪽 +, 도). */
    public float along(float yaw, float pitch) {
        return switch (move) {
            case LEFT -> -yaw;
            case RIGHT -> yaw;
            case DIVE -> pitch;
            default -> 0;
        };
    }

    /**
     * 한 틱.
     *
     * @param pull  이번 틱에 클릭했는지
     * @param yaw   물고기가 움직이기 시작할 때보다 오른쪽으로 돌아간 각도(도)
     * @param pitch 그때보다 아래로 숙인 각도(도)
     */
    public Result tick(boolean pull, int yaw, int pitch) {
        if (result != Result.GOING) return result;
        ticks++;
        heave = Heave.NONE;
        shook = false;
        boolean running = warn == 0 && move != Move.CALM && move != Move.JUMP, air = airborne();
        float vigor = vigor();

        if (running) {
            resist = Math.max(0, Math.min(1.6f, 1 - along(yaw, pitch) / GIVE));
            float target = (0.20f + 0.70f * power) * vigor * jerk() * (0.20f + 0.96f * resist);
            tension += (target - tension) * 0.25f;
            dist += power * vigor * 0.013f * (1.6f - resist);
            stamina -= (0.2f + 1.5f * resist) / heart;
            if (resist < 0.2f) slack += 1.6f;   // 끌려가기만 하면 바늘이 헐거워진다
        } else {
            resist = 1;
            tension += ((air ? 0.24f : 0.04f) - tension) * 0.078f;
            if (move == Move.CALM && ticks > 12 && next(1000) < (int) (52 * power * vigor)) {
                shook = true;
                tension += 0.22f + 0.13f * power;
            }
        }

        if (pull) pull(running, air);
        if (stamina < 0) stamina = 0;
        if (boon > 0) boon--;

        float to = running ? move == Move.LEFT ? -1 : move == Move.RIGHT ? 1 : 0 : 0;
        side += (to - side) * (running ? 0.08f : 0.04f);

        if (tension > 1f) red += 1f;
        else red = Math.max(0, red - 0.5f);
        if (tension < SLACK) slack += 1f;
        else slack = Math.max(0, slack - 0.5f);

        if (red > RED_MAX) return result = Result.SNAPPED;
        if (slack > SLACK_MAX) return result = Result.UNHOOKED;
        if (dist >= SPOOL) return result = Result.SPOOLED;
        if (dist <= 0) {
            dist = 0;
            return result = Result.LANDED;
        }
        // 발 앞에서 마지막 저항
        if (!lastDash && move == Move.CALM && dist < 0.22f && stamina > 0.15f) {
            lastDash = true;
            stir(false);
            return result;
        }
        if (warn > 0) {
            warn--;
        } else if (--left <= 0) {
            if (move == Move.CALM) stir(true);
            else {
                if (move == Move.JUMP) boon = BOON;
                calm();
            }
        }
        return result;
    }

    private void pull(boolean running, boolean air) {
        float kick = 0.27f + 0.19f * power, step = 0.128f * (1f - 0.56f * power);
        if (air) {
            heave = Heave.TORN;
            slack += 12;
            tension += 0.45f;
            combo = 0;
        } else if (running) {
            heave = Heave.HARD;
            tension += 0.50f + 0.35f * power;
            dist -= step * 0.2f;
        } else if (boon > 0) {
            heave = Heave.CATCH;
            boon = 0;
            combo = Math.min(COMBO, combo + 2);
            dist -= step * 2.2f;
            tension += kick * 0.8f;
            stamina -= 4f / heart;
        } else if (tension < LOW) {
            heave = Heave.WEAK;
            combo = 0;
            dist -= step * 0.45f;
            tension += kick;
        } else if (tension <= HIGH) {
            heave = Heave.GOOD;
            dist -= step * (1 + 0.08f * combo);
            combo = Math.min(COMBO, combo + 1);
            tension += kick;
            stamina -= 1.6f / heart;
        } else {
            heave = Heave.HARD;
            combo = 0;
            dist -= step * 0.7f;
            tension += kick;
        }
    }

    // ------------------------------------------------------------------ 보여 줄 값

    public Result result() {
        return result;
    }

    public int ticks() {
        return ticks;
    }

    public float dist() {
        return dist;
    }

    public float tension() {
        return tension;
    }

    public float stamina() {
        return stamina;
    }

    public float power() {
        return power;
    }

    public Move move() {
        return move;
    }

    /** 곧 움직이려고 몸을 트는 중인지. */
    public boolean warning() {
        return warn > 0;
    }

    /** 시점을 끌고 달아나는 중인지. */
    public boolean running() {
        return warn == 0 && move != Move.CALM && move != Move.JUMP;
    }

    public boolean airborne() {
        return warn == 0 && move == Move.JUMP;
    }

    /** 뛰어오른 진행 0 ~ 1. 물속이면 -1. */
    public float leap() {
        return airborne() ? 1 - left / (float) span : -1;
    }

    /** 지금 당기면 크게 끌려오는 때인지. */
    public boolean ripe() {
        return boon > 0;
    }

    public int combo() {
        return combo;
    }

    /** 이번 틱에 머리를 털었는지. */
    public boolean shook() {
        return shook;
    }

    public Heave heave() {
        return heave;
    }

    /** 버티는 정도 (0 놓아줌, 1 제자리, 1.6 반대로 젖힘). */
    public float resist() {
        return resist;
    }

    /** 옆으로 벗어난 정도 -1 ~ 1. */
    public float side() {
        return side;
    }

    /** 줄이 끊어지기까지 (0 멀쩡, 1 끊어짐). */
    public float strain() {
        return Math.min(1f, red / RED_MAX);
    }

    /** 바늘이 빠지기까지 (0 멀쩡, 1 빠짐). */
    public float looseness() {
        return Math.min(1f, slack / SLACK_MAX);
    }
}
