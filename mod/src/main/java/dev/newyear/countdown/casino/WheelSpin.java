package dev.newyear.countdown.casino;

/**
 * 돌림판 휠의 움직임 (서버·클라이언트 공용, 순수 계산). 결과 칸과 칸 안에서 멈출 자리(offset)는 서버가 스핀을 시작할 때 정하고,
 * 클라이언트는 (스핀 시작 시각, 출발 각도, 결과 칸, offset) 만으로 같은 궤적을 그린다: 휠은 반드시 결과 칸이 바늘 아래 오도록 멈춘다.
 *
 * 모든 돌림판(WheelGame)이 같이 쓴다: 칸 수 n 만 다르고(일반 42, 복불복 20) 칸 폭은 SEG = τ/n.
 * 각도는 앞에서 볼 때 시계 방향(+) 라디안이다. 휠 그림의 칸 i 는 휠 기준으로 위(12시)에서 시계 방향 i·SEG 를 중심으로 SEG 폭을 차지하고,
 * 휠이 θ 만큼 돌면 바늘(12시) 아래에는 휠 기준 −θ 자리가 온다. 칸 경계마다 못이 박혀 있어 바늘을 튕긴다.
 * 감속은 θ(t) = 출발 + 이동량·(1 − (1 − t/SETTLE)³): 처음엔 빠르다가 마지막 두 초 동안 칸 몇 개를 느릿느릿 넘긴다.
 */
public final class WheelSpin {
    private WheelSpin() {}

    public static final double TAU = Math.PI * 2;
    /** 스핀 전체 길이(틱). 이 시각에 결과를 정산한다 (휠은 SETTLE 에 서고, 남은 시간은 바늘이 가라앉는 여유). */
    public static final int SPIN_TICKS = 140;
    /** 휠이 멈추는 시각(초). */
    public static final double SETTLE = 6.4;
    /** 한 번 돌 때 최소 이동량: 2.5 바퀴 (여기에 결과 칸까지 한 바퀴 미만을 더한다). */
    public static final double NOMINAL = TAU * 2.5;
    /** 바늘이 결과 칸 가운데에서 벗어나 멈출 수 있는 정도 (칸 폭 비율, ±). 경계(못)에 바짝 붙어 멈추지는 않는다. */
    public static final double MAX_OFFSET = 0.38;
    /** 바늘 끝이 다가오는 못에 닿기 시작하는 거리 (칸 폭 비율). */
    public static final double CONTACT = 0.35;
    /** 바늘이 못에 밀려 가장 많이 기우는 각도 (라디안, 약 24도). */
    public static final double TILT = 0.42;

    /** 칸 n 개짜리 휠에서 칸 하나의 각도. */
    public static double seg(int n) {
        return TAU / n;
    }

    /** 결과 칸이 바늘 아래(칸 안 위치 offset, 칸 폭 비율)에 오는 휠 각도 [0, τ). */
    public static double restAngle(int segment, double offset, int n) {
        return wrap(-(segment + offset) * seg(n));
    }

    /** 스핀 한 번의 이동량: from 에서 출발해 target 에서 멈추도록, NOMINAL 에 한 바퀴 미만을 더한다. */
    public static double travel(double from, double target) {
        double adjust = (target - from - NOMINAL) % TAU;
        if (adjust < 0) adjust += TAU;
        return NOMINAL + adjust;
    }

    /** 스핀 시작 후 sec 초의 휠 각도. 멈춘 뒤에는 from + travel 에 머문다 (target 과 τ 의 정수배만큼 차이). */
    public static double angle(double from, double target, double sec) {
        if (sec <= 0) return from;
        double travel = travel(from, target);
        if (sec >= SETTLE) return from + travel;
        double k = 1 - sec / SETTLE;
        return from + travel * (1 - k * k * k);
    }

    /** 휠의 각속도 (라디안/초). 소리 크기·높이 맞추기용. */
    public static double speed(double from, double target, double sec) {
        if (sec <= 0 || sec >= SETTLE) return 0;
        double k = 1 - sec / SETTLE;
        return travel(from, target) * 3 * k * k / SETTLE;
    }

    /** 휠 각도 θ 일 때 바늘 아래 칸. */
    public static int segmentAt(double angle, int n) {
        double a = wrap(-angle);
        return (int) Math.floor(a / seg(n) + 0.5) % n;
    }

    /**
     * 휠 앞면의 한 점(휠 중심에서 오른쪽 dx, 위쪽 dy, 앞에서 볼 때)이 휠 각도 θ 에서 어느 칸 위인지.
     * 점의 방향(12시에서 시계 방향)에서 휠이 돈 만큼을 빼면 휠 기준 각도가 된다.
     */
    public static int segmentAtPoint(double dx, double dy, double angle, int n) {
        double a = wrap(Math.atan2(dx, dy) - angle);
        return (int) Math.floor(a / seg(n) + 0.5) % n;
    }

    /** 휠 칸 i 의 가운데가 휠 각도 θ 에서 가리키는 방향 (12시에서 시계 방향, 라디안). */
    public static double segmentDirection(int segment, double angle, int n) {
        return segment * seg(n) + angle;
    }

    /** 휠이 θ 까지 돌았을 때 바늘을 지난 못의 누적 개수. 휠이 못 하나만큼 돌 때마다 1 늘어난다. */
    public static long pegCount(double angle, int n) {
        return (long) Math.floor(angle / seg(n) + 0.5);
    }

    /**
     * 바늘 기울기 (라디안, + = 휠이 도는 쪽). u 는 마지막으로 지난 못에서 다음 못까지 얼마나 왔는지(0 ~ 1).
     * 다음 못이 CONTACT 안으로 다가오면 바늘이 밀려 기울고, 못이 빠져나가는 순간 튕겨 돌아오며 반대쪽으로 조금 넘어갔다 선다.
     */
    public static double pointerTilt(double angle, int n) {
        double x = angle / seg(n) + 0.5;
        double u = x - Math.floor(x);
        if (u >= 1 - CONTACT) return TILT * (u - (1 - CONTACT)) / CONTACT;
        if (u < 0.3) return TILT * Math.exp(-u / 0.07) * Math.cos(u * Math.PI / 0.09) * (1 - u / 0.3);
        return 0;
    }

    public static double wrap(double a) {
        double r = a % TAU;
        return r < 0 ? r + TAU : r;
    }
}
