package dev.newyear.countdown.decor;

/**
 * 카운트다운 조명의 한순간. 목표까지 남은 초만 넣으면 그때의 색과 밝기가 나온다: 저장하는 진행 상태가 없으므로
 * 도중에 들어온 사람도, 청크를 다시 부른 뒤에도 모두 같은 장면을 본다.
 * <p>
 * 차례 (t = 목표까지 남은 초)
 * <pre>
 *   t > start        원래 모습 (normal 을 정했으면 그 색)
 *   start → 60       3초에 걸쳐 축제 색으로
 *   60 → 15          부드러운 맥동
 *   15 → 0           sequence 면 껐다가 차례대로 켜진다. 10초 전부터 매초 한 번 강조한다
 *                    겹치면 순차 점등이 먼저다: 아직 켜질 차례가 아닌 조명은 강조하지 않고 어둡게 둔다
 *   0 → end          금빛과 흰빛이 함께. 끝 3초 동안 원래 모습으로
 *   그 뒤             원래 모습 (restore=false 면 축제 색으로 남는다)
 * </pre>
 *
 * @param a       전구 번호가 짝수인 것의 색
 * @param b       홀수인 것의 색
 * @param mix     원래 색을 덮는 정도 (0 = 원래 모습)
 * @param level   밝기 배율
 * @param sparkle 전구마다 제각각 반짝이는 정도
 */
public record LightShow(int a, int b, float mix, float level, float sparkle, boolean rainbow) {
    public static final LightShow NONE = new LightShow(0xFFFFFF, 0xFFFFFF, 0, 1, 0, false);
    public static final int GOLD = 0xFFC94A, WHITE = 0xFFF8EA;
    /** 순차 점등이 시작되는 때와 매초 강조가 시작되는 때. */
    public static final int SEQUENCE = 15, ACCENT = 10;

    private static float smooth(double x) {
        double t = Math.clamp(x, 0, 1);
        return (float) (t * t * (3 - 2 * t));
    }

    /** 이 순번의 조명이 켜지는 때 (목표까지 남은 초). 늦어도 목표 0.5초 전에는 모두 켜진다. */
    public static double lights(LightGroup g, int order) {
        return Math.max(0.5, SEQUENCE - g.delay() / 10.0 - order * g.step() / 10.0);
    }

    /** @param effects 2 = 모두, 1 = 깜빡임·맥동을 줄임, 0 = 색만 바꾸고 밝기는 그대로 */
    public static LightShow at(LightGroup g, double t, int order, int effects) {
        LightShow rest = g.normal() < 0 ? NONE : new LightShow(g.normal(), g.normal(), 1, 1, 0, false);
        if (!g.on()) return NONE;
        if (t > g.start() || t <= -g.end() && g.restore()) return rest;
        int[] c = g.colors();
        boolean rainbow = g.preset().equals("rainbow");
        float power = g.strength() / 100f * (effects == 2 ? 1 : effects == 1 ? 0.35f : 0);
        if (t <= -g.end()) return new LightShow(c[0], c[1], 1, 1, 0, rainbow);
        if (t > 0) {
            float mix = smooth((g.start() - t) / 3), level = 1;
            if (t <= 60 && t > SEQUENCE) level = 1 - 0.45f * power * (float) (0.5 - 0.5 * Math.cos((60 - t) * (0.6 + 0.3 * g.speed())));
            if (t <= SEQUENCE) {
                double on = g.sequence() ? lights(g, order) : 99;
                if (t > on) level = effects == 0 ? 0.3f : 0.1f;                       // 아직 차례가 아니다
                else {
                    if (on < 99) level = 0.1f + 0.9f * smooth((on - t) / 0.4);
                    if (t <= ACCENT) level *= 1 + power * (float) (0.5 * Math.exp(-5 * (Math.ceil(t) - t)) - 0.25);
                }
            }
            return new LightShow(c[0], c[1], mix, level, 0, rainbow);
        }
        double after = -t, left = g.end() - after;
        float back = g.restore() ? smooth(left / 3) : 1;
        float level = 1 + 0.6f * power * (float) Math.exp(-after * 0.9);
        if (g.restore() && g.normal() >= 0 && back < 1) return new LightShow(blend(g.normal(), GOLD, back), blend(g.normal(), WHITE, back), 1, level, 0.6f * power * back, false);
        return new LightShow(back < 1 || g.restore() ? GOLD : blend(c[0], GOLD, smooth(left / 3)), back < 1 || g.restore() ? WHITE : blend(c[1], WHITE, smooth(left / 3)), back, level, 0.6f * power * smooth(left / 3), false);
    }

    static int blend(int a, int b, float t) {
        int r = 0;
        for (int s = 0; s <= 16; s += 8) r |= Math.round((a >> s & 255) * (1 - t) + (b >> s & 255) * t) << s;
        return r;
    }
}
