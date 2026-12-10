package dev.newyear.countdown.fireworks;

/**
 * 불꽃 엔진 전용 결정적 난수 (SplitMix64).
 * 모든 클라이언트가 같은 시드에서 같은 불꽃을 만들어야 하므로 java.util.Random 이나 MC RandomSource 를 쓰지 않는다.
 */
public final class FwRandom {
    private static final long GOLDEN = 0x9E3779B97F4A7C15L;
    private long state;

    public FwRandom(long seed) {
        this.state = seed;
    }

    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** 두 값을 섞은 시드. */
    public static long seed(long a, long b) {
        return mix(a * GOLDEN + mix(b + 0x632BE59BD9B4E019L));
    }

    /** 상태 없이 (a, b) 에서 [0, 1) 값 하나. 프레임마다 같은 값이 필요한 반짝임·깜빡임에 쓴다. */
    public static float hash01(long a, long b) {
        return (seed(a, b) >>> 40) * 0x1.0p-24f;
    }

    public long nextLong() {
        state += GOLDEN;
        return mix(state);
    }

    /** [0, 1) */
    public double next() {
        return (nextLong() >>> 11) * 0x1.0p-53;
    }

    public double range(double a, double b) {
        return a + (b - a) * next();
    }

    /** a 를 중심으로 ±frac 비율만큼 흔든 값. */
    public double jitter(double a, double frac) {
        return a * (1.0 + (next() * 2.0 - 1.0) * frac);
    }

    public int nextInt(int bound) {
        return (int) Math.floor(next() * bound);
    }

    public double gauss() {
        double u = Math.max(1e-12, next());
        double v = next();
        return Math.sqrt(-2.0 * Math.log(u)) * Math.cos(2.0 * Math.PI * v);
    }

    /** 균일한 구면 위의 단위 벡터. */
    public void unitSphere(double[] out) {
        double z = next() * 2.0 - 1.0;
        double a = next() * Math.PI * 2.0;
        double r = Math.sqrt(Math.max(0.0, 1.0 - z * z));
        out[0] = r * Math.cos(a);
        out[1] = z;
        out[2] = r * Math.sin(a);
    }
}
