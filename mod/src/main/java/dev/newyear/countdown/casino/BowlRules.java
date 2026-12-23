package dev.newyear.countdown.casino;

/** 볼링의 점수와 던지는 솜씨 (서버·클라이언트 공용). 마지막 프레임은 10프레임처럼 스트라이크나 스페어면 세 번까지 던진다. */
public final class BowlRules {
    private BowlRules() {}

    public static final int PINS = 10, ALL = (1 << PINS) - 1;
    /** 고를 수 있는 프레임 수. */
    public static final int[] FRAMES = {5, 10};
    /** 한 사람이 한 판에 던질 수 있는 가장 많은 공. */
    public static final int MAX_ROLLS = 21;

    // ------------------------------------------------------------------ 점수

    /** 한 프레임: 첫 공의 번호, 던진 공 수, 끝났는지, 여기까지의 합 (-1 = 뒤의 공을 기다리는 중). */
    public record Frame(int first, int count, boolean done, int total) {}

    public static Frame[] frames(int[] r, int n, int frames) {
        Frame[] out = new Frame[frames];
        int i = 0, sum = 0;
        boolean known = true;
        for (int f = 0; f < frames; f++) {
            int left = Math.max(0, n - i), count, score = -1;
            boolean done;
            if (f < frames - 1) {
                boolean strike = left > 0 && r[i] == PINS;
                count = strike ? 1 : Math.min(2, left);
                done = strike || count == 2;
                if (strike) score = left > 2 ? PINS + r[i + 1] + r[i + 2] : -1;
                else if (done && r[i] + r[i + 1] == PINS) score = left > 2 ? PINS + r[i + 2] : -1;
                else if (done) score = r[i] + r[i + 1];
            } else {
                boolean bonus = left > 0 && r[i] == PINS || left > 1 && r[i] + r[i + 1] >= PINS;
                count = Math.min(bonus ? 3 : 2, left);
                done = count == (bonus ? 3 : 2);
                if (done) {
                    score = 0;
                    for (int k = 0; k < count; k++) score += r[i + k];
                }
            }
            known &= score >= 0;
            if (known) sum += score;
            out[f] = new Frame(i, count, done, known ? sum : -1);
            i += count;
        }
        return out;
    }

    /** 지금 던질 프레임 (다 던졌으면 frames). */
    public static int current(int[] r, int n, int frames) {
        Frame[] f = frames(r, n, frames);
        for (int i = 0; i < frames; i++) if (!f[i].done()) return i;
        return frames;
    }

    /** 지금까지 확실해진 점수에, 아직 기다리는 공은 넘어뜨린 핀만 더한 것. */
    public static int score(int[] r, int n, int frames) {
        int best = 0, pins = 0;
        for (Frame f : frames(r, n, frames)) {
            if (f.total() >= 0) {
                best = f.total();
                pins = 0;
            } else for (int k = 0; k < f.count(); k++) pins += r[f.first() + k];
        }
        return best + pins;
    }

    /** 다음 공을 던질 때 핀 열 개를 새로 세우는지 (아니면 남은 핀을 노린다). */
    public static boolean fresh(int[] r, int n, int frames) {
        for (int i = 0; i < frames; i++) {
            Frame f = frames(r, n, frames)[i];
            if (f.done()) continue;
            if (f.count() == 0) return true;
            int a = r[f.first()];
            if (f.count() == 1) return a == PINS;
            int b = r[f.first() + 1];
            return a == PINS ? b == PINS : a + b == PINS;
        }
        return true;
    }

    /** 점수판의 글자: k 번째 공. */
    public static String mark(int[] r, Frame f, int k) {
        if (k >= f.count()) return "";
        int v = r[f.first() + k];
        boolean open = k == 0 || k == 1 && r[f.first()] == PINS || k == 2 && (r[f.first() + 1] == PINS && r[f.first()] == PINS || r[f.first()] != PINS);
        if (v == PINS && open) return "X";
        if (!open && v + r[f.first() + k - 1] == PINS) return "/";
        return v == 0 ? "-" : String.valueOf(v);
    }

    /** 마지막 공까지 이어진 스트라이크 수. */
    public static int streak(int[] r, int n, int frames) {
        int s = 0;
        Frame[] f = frames(r, n, frames);
        for (int i = 0; i < frames && f[i].count() > 0; i++) for (int k = 0; k < f[i].count(); k++) s = "X".equals(mark(r, f[i], k)) ? s + 1 : 0;
        return s;
    }

    // ------------------------------------------------------------------ 던지기

    /** 버튼을 누른 뒤 걸어 나가 공이 발 옆을 지나는 (놓기 가장 좋은) 틱, 저절로 놓는 틱, 이보다 먼저 떼면 던지지 않고 제자리로. */
    public static final double RELEASE = 26, LAST = 31, SHORT = 17;
    /** 이만큼 어긋나도 정확한 것으로 치는 틱, 그 밖에서 한 틱 어긋날 때 빗나가는 기울기. */
    public static final double PERFECT = 1.3, GOOD = 2.8, DRIFT = 0.0080, MAX_DRIFT = 0.045;
    /** 아무리 잘 놓아도 남는 흔들림 (기울기), 공의 빠르기가 달라지는 비율. */
    public static final double JITTER = 0.0080, SPEED_JITTER = 0.02;
    /** 공을 놓을 수 있는 좌우 끝, 겨눌 수 있는 기울기. */
    public static final double SIDE = 0.40, SLOPE = 0.105;

    /** 놓은 때가 off 틱 어긋났을 때의 기울기: 이르면 오른쪽, 늦으면 왼쪽으로 빠진다. */
    public static double drift(double off) {
        double a = Math.abs(off) - PERFECT;
        return a <= 0 ? 0 : (off < 0 ? 1 : -1) * Math.min(MAX_DRIFT, a * DRIFT);
    }

    /** 놓은 때의 평: 0 정확, ±1 조금, ±2 많이 (음수 = 이르다). */
    public static int timing(double off) {
        double a = Math.abs(off);
        return a <= PERFECT ? 0 : (off < 0 ? -1 : 1) * (a <= GOOD ? 1 : 2);
    }
}
