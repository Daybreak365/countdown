package dev.newyear.countdown.client.cigar;

import java.util.Arrays;
import java.util.SplittableRandom;

/**
 * 시가 하나의 연소. 축(1mm) × 둘레(24) × 겹(래퍼·바인더·속잎 3) 격자에서 열전도·산소·수분·연료·숯을 푼다.
 * 타는 앞선은 옆 칸이 달궈져 불이 옮겨 붙는 것으로 저절로 나아가고, 잎의 밀도와 중력·바람 때문에 고르지 않게 탄다.
 * 서버가 정한 '얼마나 탔는지'와는 반응 빠르기를 조금씩 맞춰 어긋나지 않게 한다.
 */
final class Burn {
    static final int NT = 24, NR = 3;
    final int nx;
    final float length;
    final float[] t, fuel, water, coal;
    private final float[] dens, tmp;
    /** 붙어 있는 재의 끝 (mm). 재가 떨어지면 앞선 가까이로 온다. */
    float end;
    float front;
    /** 지금 나오는 연기(0~)와 달아오른 정도(0~1). */
    float smoke, glow;
    /** 둘레마다 앞선 자리, 타는 빠르기 보정, 씨앗이 정한 어긋남(mm). */
    final float[] edge = new float[NT];
    private final float[] gain = new float[NT], bias = new float[NT];
    private float acc;
    private boolean started;

    Burn(float length, float density, long seed) {
        this.length = length;
        nx = (int) Math.ceil(length) + 1;
        int n = nx * NT * NR;
        t = new float[n];
        fuel = new float[n];
        water = new float[n];
        coal = new float[n];
        dens = new float[n];
        tmp = new float[n];
        SplittableRandom r = new SplittableRandom(seed);
        double[] p = new double[18];
        for (int i = 0; i < p.length; i++) p[i] = r.nextDouble() * Math.PI * 2;
        for (int k = 0; k < NR; k++) for (int a = 0; a < NT; a++) for (int x = 0; x < nx; x++) {
            double th = a * 2 * Math.PI / NT, d = 0;
            d += 0.11 * Math.sin(x * 0.09 + p[k]) * Math.cos(th + p[3 + k]) + 0.09 * Math.sin(x * 0.21 + p[6 + k] + 2 * th) + 0.06 * Math.sin(x * 0.47 + 3 * th + p[9 + k]);
            d += (r.nextDouble() - 0.5) * 0.22;
            int i = i(x, a, k);
            dens[i] = (float) (density * (1 + d));
            t[i] = 20;
            fuel[i] = 1;
            water[i] = 1;
        }
        for (int a = 0; a < NT; a++) {
            double th = a * 2 * Math.PI / NT;
            edge[a] = length;
            gain[a] = 1;
            bias[a] = (float) (0.95 * Math.sin(th + p[12]) + 0.55 * Math.sin(2 * th + p[13]) + 0.4 * Math.sin(3 * th + p[14]) + 0.25 * Math.sin(5 * th + p[15]));
        }
        end = front = length;
    }

    /** 지금 모습을 그대로 베낀다. */
    Burn(Burn o) {
        nx = o.nx;
        length = o.length;
        t = o.t.clone();
        fuel = o.fuel.clone();
        water = o.water.clone();
        coal = o.coal.clone();
        end = o.end;
        front = o.front;
        smoke = o.smoke;
        glow = o.glow;
        System.arraycopy(o.edge, 0, edge, 0, NT);
        dens = o.dens;
        tmp = o.tmp;
        started = o.started;
    }

    private int i(int x, int a, int k) {
        return (k * NT + a) * nx + x;
    }

    boolean burning() {
        return glow > 0.03f;
    }

    /** 이미 front 까지 탄 시가로 만든다 (나중에 들어온 사람·재떨이에 놓인 시가). */
    void jump(float to, float ashEnd, boolean lit) {
        front = to;
        end = Math.max(to, ashEnd);
        for (int k = 0; k < NR; k++) for (int a = 0; a < NT; a++) {
            float wob = 0;
            for (int x = Math.max(0, (int) to - 6); x < Math.min(nx, (int) to + 6); x++) wob += (dens[i(x, a, k)] / dens[i(Math.min(nx - 1, (int) to), 0, k)] - 1) * 0.35f;
            for (int x = 0; x < nx; x++) {
                int i = i(x, a, k);
                float d = x - to - wob + (k - 1) * 0.6f;
                boolean fresh = to >= length - 0.5f;
                fuel[i] = fresh ? 1 : 1 - smooth(-1.2f, 2.2f, d);
                coal[i] = fresh ? 0 : smooth(-4.5f, -0.5f, d);
                water[i] = fresh ? 1 : 1 - smooth(-9, -4, d);
                t[i] = 20 + (lit ? 640 * (float) Math.exp(-(d - 0.4f) * (d - 0.4f) / (d < 0.4f ? 7 : 26)) : 0);
            }
        }
        Arrays.fill(edge, to);
        started = lit;
        if (lit) {
            for (int s = 0; s < 40; s++) step(0.05f, 0, 0, 0, 0, to, true);
            // 재가 거의 없는 갓 붙은 시가는 식어 버리기 쉽다: 붙을 때까지 라이터를 대듯 달군다
            for (int s = 0; s < 200 && glow < 0.06f; s++) {
                for (int a = 0; a < 4; a++) torch(0.05f, a * (float) Math.PI / 2, 1.2f, 1);
                step(0.05f, 0.4f, 0, 0, 0, to, true);
            }
        }
        front = to;
    }

    private static float smooth(float a, float b, float x) {
        x = Math.clamp((x - a) / (b - a), 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** 라이터 불이 닿는다: 끝에서 depth mm 까지 둘레 각 ang 둘레를 w(라디안) 폭으로 달군다. */
    void torch(float dt, float ang, float w, float power) {
        int e = Math.min(nx - 1, Math.round(Math.min(end, front + 1.5f)));     // 짧게 남은 재 너머로도 불길이 감싸 닿는다
        for (int k = 0; k < NR; k++) for (int a = 0; a < NT; a++) {
            double da = Math.abs(Math.IEEEremainder(a * 2 * Math.PI / NT - ang, 2 * Math.PI));
            float q = (float) Math.exp(-da * da / (w * w)) * power * (k == 0 ? 1f : k == 1 ? 0.8f : 0.55f);
            for (int x = Math.max(0, e - 7); x <= e; x++) {
                int i = i(x, a, k);
                float want = 20 + 900 * q * (float) Math.exp(-(e - x) / 2.6);
                if (want > t[i]) t[i] += (want - t[i]) * (1 - (float) Math.exp(-dt * 3.0));
            }
        }
    }

    /** draw 빠는 세기 0~1, (wy, wz) 단면에서 본 바람·위쪽 방향, target 서버가 아는 앞선(mm), lit 불이 살아 있는지. */
    void advance(float dt, float draw, float up, float wx, float wind, float target, boolean lit) {
        acc = Math.min(acc + dt, 0.25f);
        while (acc >= 0.05f) {
            acc -= 0.05f;
            step(0.05f, draw, up, wx, wind, target, lit);
        }
    }

    private void step(float dt, float draw, float up, float windAng, float wind, float target, boolean lit) {
        // 앞선 둘레의 창만 푼다
        int x0 = Math.max(1, (int) front - 26), x1 = Math.min(nx - 1, Math.round(end));
        float sumR = 0, sumPy = 0, hot = 0;
        System.arraycopy(t, 0, tmp, 0, t.length);
        for (int k = 0; k < NR; k++) {
            float o2 = (k == 0 ? 0.95f + 0.75f * draw : k == 1 ? 0.62f + 1.35f * draw : 0.42f + 1.75f * draw) * (lit ? 1 : 0);
            float loss = (k == 0 ? 0.62f + 0.55f * draw : k == 1 ? 0.30f : 0.20f) * (1 + (k == 0 ? wind * 0.8f : 0));
            for (int a = 0; a < NT; a++) {
                double th = a * 2 * Math.PI / NT;
                float side = 1 + 0.10f * (float) Math.cos(th - up) + 0.25f * wind * (float) Math.cos(th - windAng);
                boolean a1 = started;
                // 깊이 오래 빨면 서버가 아는 자리까지 불이 빠르게 파고든다
                float push = lit ? 1 + 0.35f * Math.clamp(edge[a] - target - bias[a] - 0.8f, 0, 5) : 1;
                int al = i(0, (a + 1) % NT, k), ar = i(0, (a + NT - 1) % NT, k), me = i(0, a, k), in = k + 1 < NR ? i(0, a, k + 1) : me, out = k > 0 ? i(0, a, k - 1) : me;
                for (int x = x0; x <= x1; x++) {
                    int i = me + x;
                    float T = tmp[i];
                    float lap = push * (tmp[i - 1] - T + (x < x1 ? tmp[i + 1] - T : 0)) + 0.10f * (tmp[al + x] + tmp[ar + x] - 2 * T) + 0.30f * (tmp[in + x] - T) + 0.30f * (tmp[out + x] - T);
                    // 빨 때는 뜨거운 공기가 앞선 뒤의 잎으로 끌려 들어간다
                    float adv = draw * 0.9f * (x < x1 ? tmp[i + 1] - T : 0) * (k == 0 ? 0.25f : 1);
                    if (adv < 0) adv *= 0.3f;
                    float f = fuel[i], act = smooth(270, 470, T) * smooth(edge[a] - 4.2f + k * 0.8f - 2 * draw, edge[a] - 1.2f, x);     // 앞선보다 안쪽에는 산소가 닿지 않는다
                    float rate = 0.030f * gain[a] * f * act * o2 * side / dens[i];
                    rate = Math.min(rate, f / dt);
                    float evap = water[i] * smooth(70, 150, T) * 0.5f, py = (1 - coal[i]) * smooth(170, 360, T) * 0.55f;
                    float rad = T > 400 ? 0.55f * (T / 1000) * (T / 1000) * (T / 1000) : 0;
                    float dT = lap + adv + (640 * act * o2 * side + (lit && a1 && Math.abs(x - edge[a] - 0.5f) < 2.5f && T < 480 ? 900 : 0)) * Math.min(1, f * 3.5f) - (loss + rad) * (T - 20) - evap * 190;
                    t[i] = Math.clamp(T + dT * dt, 20, 1150);
                    fuel[i] = f - rate * dt;
                    water[i] -= evap * dt;
                    coal[i] = Math.min(1, coal[i] + py * dt);
                    sumR += rate;
                    sumPy += py;
                    if (T > 520) hot += (T - 520) / 400;
                }
            }
        }
        // 앞선: 둘레마다 겉잎이 절반 탄 자리
        float s = 0;
        for (int a = 0; a < NT; a++) {
            int x = Math.min(nx - 1, Math.round(end));
            while (x > 1 && fuel[i(x, a, 0)] < 0.5f) x--;
            float f0 = fuel[i(x, a, 0)], f1 = x + 1 < nx ? fuel[i(x + 1, a, 0)] : 0;
            edge[a] = Math.min(length, x + (f0 > f1 ? Math.clamp((f0 - 0.5f) / (f0 - f1), 0, 1) : 0));
            s += edge[a];
            // 서버가 아는 자리(+ 씨앗이 정한 삐뚤빼뚤함)보다 뒤처졌으면 더 잘 타고, 앞섰으면 덜 탄다
            gain[a] = Math.clamp(1 + 0.7f * (edge[a] - target - bias[a]), 0f, 6f);
        }
        started |= lit && hot > 25;
        front += (s / NT - front) * 0.2f;
        smoke += (sumR * 1.1f + sumPy * 0.5f - smoke) * 0.25f;
        glow += (Math.min(1, hot / 420) - glow) * 0.2f;
    }

    /** 재가 떨어졌다: 끝을 여기까지 줄인다. */
    void drop(float to) {
        end = Math.max(to, front);
    }

    /** 물에 닿았다. */
    void douse() {
        for (int i = 0; i < t.length; i++) {
            t[i] = Math.min(t[i], 60);
            if (fuel[i] < 0.98f) water[i] = 1;
        }
    }

    float surface(float s, float th) {
        int x = Math.clamp(Math.round(s), 0, nx - 1), a = Math.floorMod(Math.round(th * NT / (float) (2 * Math.PI)), NT);
        return t[i(x, a, 0)];
    }

    float core(float s) {
        int x = Math.clamp(Math.round(s), 0, nx - 1);
        float v = 0;
        for (int a = 0; a < NT; a++) v += t[i(x, a, 2)];
        return v / NT;
    }

    /** 셰이더가 읽을 그림: 가로 nx, 세로 2(NT+1). 겉 = 래퍼, 속 = 안쪽 두 겹의 평균. */
    void write(short[] out) {
        for (int c = 0; c < 2; c++) for (int a = 0; a <= NT; a++) for (int x = 0; x < nx; x++) {
            int o = ((c * (NT + 1) + a) * nx + x) * 4, i = i(x, a % NT, c == 0 ? 0 : 1), j = i(x, a % NT, 2);
            float T = c == 0 ? t[i] : (t[i] + t[j]) * 0.5f, f = c == 0 ? fuel[i] : (fuel[i] + fuel[j]) * 0.5f, ch = c == 0 ? coal[i] : (coal[i] + coal[j]) * 0.5f;
            out[o] = Float.floatToFloat16(T / 1000);
            out[o + 1] = Float.floatToFloat16(1 - f);
            out[o + 2] = Float.floatToFloat16(ch);
            out[o + 3] = 0;
        }
    }
}
