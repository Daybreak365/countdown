package dev.newyear.countdown.casino;

/**
 * 룰렛 휠·공의 움직임 (서버·클라이언트 공용, 순수 계산). 결과는 서버가 스핀을 시작할 때 정하고,
 * 클라이언트는 (스핀 시작 시각, 이전 칸, 결과) 만으로 같은 궤적을 그린다: 공은 반드시 결과 칸에 멈춘다.
 *
 * 각도는 위에서 볼 때 반시계(+) 방향 라디안. 회전판(로터)은 + 방향으로 돌고, 공은 반대(−)로 굴린다.
 * 공의 각도는 로터 기준 상대각 φ 로 계산한다: φ(t) = φ끝 + A·(1 − t/T정착)³.
 * A 는 처음 상대 속도가 약 2.8 바퀴/초가 되도록 잡고, φ(0) 이 이전 칸(공이 놓여 있던 곳)과 같아지게 조금 늘린다.
 * 그래서 공은 이전 칸에서 떠올라 트랙을 돌다가 미끄러져 내려와 몇 번 튄 뒤 결과 칸에 들어간다.
 */
public final class RouletteSpin {
    private RouletteSpin() {}

    public static final double TAU = Math.PI * 2;
    /** 스핀 전체 길이(틱). 이 시각에 결과를 정산한다. */
    public static final int SPIN_TICKS = 150;
    /** 시간표(초). */
    public static final double RISE = 0.35, DROP = 4.6, LAND = 5.6, SETTLE = 7.2;
    /** 튀기: 첫 번 길이(초)·높이(블록), 다음마다 줄어드는 비율. */
    public static final double BOUNCE_LEN = 0.40, BOUNCE_K = 0.72, BOUNCE_H = 0.07, BOUNCE_HK = 0.5;
    public static final int BOUNCES = 6;

    /** 로터가 평소 도는 속도 (라디안/틱): 0.04 바퀴/초. */
    public static final double IDLE = TAU * 0.04 / 20.0;
    /** 스핀 한 번에 로터가 더 도는 양 (라디안). 처음 0.56 바퀴/초로 돌다가 스핀이 끝날 때 평소 속도로 돌아온다. */
    public static final double ROTOR_EXTRA = TAU * 1.6;
    /** 공이 처음 로터에 대해 도는 속도 (바퀴/초). */
    public static final double BALL_REL_SPEED = 2.8;

    /** 칸 i 의 로터 기준 각도. */
    public static double pocketAngle(int pocket) {
        return pocket * TAU / RouletteRules.POCKETS;
    }

    /** 스핀 시작 후 dt 틱일 때 로터가 평소보다 더 돈 양. 스핀이 끝나면 ROTOR_EXTRA 로 고정. */
    public static double rotorExtra(double dt) {
        if (dt <= 0) return 0;
        if (dt >= SPIN_TICKS) return ROTOR_EXTRA;
        double k = 1 - dt / SPIN_TICKS;
        return ROTOR_EXTRA * (1 - k * k * k);
    }

    /** 로터 각도: base(지난 스핀들이 더 돈 양의 합) + 평소 회전 + 이번 스핀이 더 돈 양. */
    public static double rotor(double base, double time, double spinStart) {
        return base + IDLE * time + rotorExtra(time - spinStart);
    }

    /** 이번 스핀의 A (공이 로터에 대해 돌 총량): 이전 칸에서 출발해 결과 칸에 멈추도록 맞춘다. */
    public static double travel(int fromNumber, int toNumber) {
        double nominal = BALL_REL_SPEED * TAU * SETTLE / 3.0;
        double from = pocketAngle(RouletteRules.pocketOf(Math.max(0, fromNumber)));
        double to = pocketAngle(RouletteRules.pocketOf(toNumber));
        double adjust = (from - to - nominal) % TAU;
        if (adjust < 0) adjust += TAU;
        return nominal + adjust;
    }

    /** 로터 기준 공의 상대각. sec = 스핀 시작 후 흐른 초. */
    public static double ballRelative(double sec, int fromNumber, int toNumber) {
        double end = pocketAngle(RouletteRules.pocketOf(toNumber));
        if (sec >= SETTLE) return end;
        if (sec <= 0) return pocketAngle(RouletteRules.pocketOf(Math.max(0, fromNumber)));
        double k = 1 - sec / SETTLE;
        return end + travel(fromNumber, toNumber) * k * k * k;
    }

    /**
     * 공의 반지름 위치 (0 = 칸 안, 1 = 바깥 트랙). 떠올라 트랙에 오르고, DROP 부터 미끄러져 내려와 LAND 에 칸에 닿은 뒤
     * 튀는 동안 칸 사이를 조금씩 넘나든다.
     */
    public static double ballRadius(double sec) {
        if (sec <= 0 || sec >= SETTLE) return 0;
        if (sec < RISE) return ease(sec / RISE);
        if (sec < DROP) return 1;
        if (sec < LAND) {
            double u = (sec - DROP) / (LAND - DROP);
            return 1 - u * u * (3 - 2 * u);
        }
        double h = hop(sec);
        return Math.min(0.35, h / BOUNCE_H * 0.25);
    }

    /** 튀는 높이 (블록). LAND 이후 BOUNCES 번, 점점 낮고 짧게. */
    public static double hop(double sec) {
        double t = sec - LAND;
        if (t < 0) return 0;
        double len = BOUNCE_LEN, h = BOUNCE_H;
        for (int i = 0; i < BOUNCES; i++) {
            if (t < len) {
                double x = t / len;
                return h * 4 * x * (1 - x);
            }
            t -= len;
            len *= BOUNCE_K;
            h *= BOUNCE_HK;
        }
        return 0;
    }

    /** i 번째로 튄 공이 바닥에 닿는 시각(초) — 소리 맞추기용. i = 0 은 처음 칸에 닿는 LAND. */
    public static double bounceTime(int i) {
        double t = LAND, len = BOUNCE_LEN;
        for (int k = 0; k < i; k++) {
            t += len;
            len *= BOUNCE_K;
        }
        return t;
    }

    private static double ease(double u) {
        u = Math.max(0, Math.min(1, u));
        return u * u * (3 - 2 * u);
    }
}
