package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.decor.DecorEntity;
import net.minecraft.core.Direction;

/**
 * 크리스털 샹들리에. 천장에 닿는 받침 → 사슬 → 틀 → 전구 → 유리 알이 층층이 이어진다. 크기(3~9칸)에 맞춰 팔과 줄의 수가 는다.
 * 원점은 블록 가운데, 위로 1 이 천장이다.
 */
final class Chandeliers {
    private static final int SOLID = DecorMesh.SOLID, GLASS = DecorMesh.GLASS;

    private final DecorMesh m;
    private final int rgb, size, speed = 2, mode;
    private final float bright, r;
    private int bulbs;

    private Chandeliers(DecorEntity be, DecorMesh m) {
        this.m = m;
        rgb = be.color("Color");
        size = be.number("Size");
        mode = DecorVisuals.mode(be.string("Mode"));
        bright = be.number("Bright") / 100f;
        r = size / 2f - 0.2f;
    }

    static void build(DecorEntity be, DecorMesh m) {
        Chandeliers c = new Chandeliers(be, m);
        float top = 1 + be.number("Raise") / 16f, y = 1 - be.number("Length") / 16f;
        String design = be.string("Design"), metal = design.equals("modern") ? "mat/chrome" : design.equals("vintage") ? "mat/brass" : "mat/gold";
        // 천장 받침과 사슬: 받침이 천장에 닿아 틈이 없다
        float k = 0.8f + c.size * 0.06f;
        c.disc(metal, top - 0.07f, 0.07f, 0.26f * k);
        c.disc(metal, top - 0.13f, 0.06f, 0.17f * k);
        c.disc(metal, top - 0.18f, 0.05f, 0.08f * k);
        if (design.equals("modern")) {
            c.modern(metal, top - 0.18f, y);
            return;
        }
        if (design.equals("grand")) {
            new GrandChandelier(be, m, c).build(top, y);
            return;
        }
        c.chain(metal, top - 0.18f, y - 0.12f);
        switch (design) {
            case "tiered" -> c.tiered(metal, y - 0.12f);
            case "art_deco" -> c.deco(metal, y - 0.12f);
            case "vintage" -> c.vintage(metal, y - 0.12f);
            default -> c.classic(metal, y - 0.12f);
        }
    }

    // ------------------------------------------------------------------ 조각들

    void disc(String tex, float y, float h, float radius) {
        m.rod(SOLID, tex, 0.5f, y, 0.5f, 0.5f, y + h, 0.5f, radius, radius, 12, -1, 0, true);
    }

    /** 고리 사슬: 납작한 고리가 번갈아 직각으로. */
    void chain(String tex, float top, float bottom) {
        float y = top;
        for (int i = 0; y > bottom + 0.02f; i++) {
            float h = Math.min(0.17f, y - bottom + 0.03f), w = 0.045f, t = 0.014f;
            Frame f = i % 2 == 0 ? Frame.block(Direction.SOUTH).at(0.5f, y - h, 0.5f) : Frame.block(Direction.EAST).at(0.5f, y - h, 0.5f);
            m.box(SOLID, f, tex, -w, 0, -t, -w + 0.026f, h, t, -1, 0);
            m.box(SOLID, f, tex, w - 0.026f, 0, -t, w, h, t, -1, 0);
            m.box(SOLID, f, tex, -w + 0.026f, 0, -t, w - 0.026f, 0.026f, t, -1, 0);
            m.box(SOLID, f, tex, -w + 0.026f, h - 0.026f, -t, w - 0.026f, h, t, -1, 0);
            y -= 0.125f;
        }
    }

    float cx(double a, float radius) {
        return 0.5f + (float) Math.cos(a) * radius;
    }

    float cz(double a, float radius) {
        return 0.5f + (float) Math.sin(a) * radius;
    }

    long lamp() {
        return DecorMesh.anim(mode, speed, false, bulbs++);
    }

    long glint(int i) {
        return DecorMesh.anim(DecorMesh.GLINT, 3, false, i * 7 + bulbs);
    }

    /** 반쯤 비치는 유리 알. 전구 색이 살짝 묻는다. */
    void crystal(float x, float top, float z, float radius, float h, int i) {
        m.gem(GLASS, "mat/crystal", x, top, z, radius, h, 0.35f, 0xC0000000 | DecorVisuals.mix(0xF4FAFF, rgb, 0.25f), glint(i));
    }

    /** 알을 꿴 줄: 두 점 사이에 처진다. */
    void strand(float ax, float ay, float az, float bx, float by, float bz, float sag, float bead, int seed) {
        float len = (float) Math.sqrt((ax - bx) * (ax - bx) + (ay - by) * (ay - by) + (az - bz) * (az - bz)) + sag;
        int n = Math.max(3, Math.round(len / (bead * 2.3f)));
        for (int i = 1; i < n; i++) {
            float t = (float) i / n;
            crystal(ax + (bx - ax) * t, ay + (by - ay) * t - 4 * sag * t * (1 - t) + bead, az + (bz - az) * t, bead * 0.8f, bead * 2, seed + i);
        }
    }

    /** 촛대 전구: 받침 접시, 흰 초, 불꽃 모양 유리. */
    void candle(String metal, float x, float y, float z, float s) {
        m.rod(SOLID, metal, x, y, z, x, y + 0.03f * s, z, 0.03f * s, 0.085f * s, 8, -1, 0, true);
        m.rod(SOLID, "mat/white", x, y + 0.03f * s, z, x, y + 0.17f * s, z, 0.028f * s, 0.028f * s, 6, 0xFFF4EBD8, 0, true);
        long a = lamp();
        m.gem(SOLID, "mat/glass_bulb", x, y + 0.33f * s, z, 0.04f * s, 0.16f * s, 0.62f, DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.55f)), a);
        m.glow(x, y + 0.24f * s, z, 0.42f * s, rgb, bright * 0.55f, a);
    }

    /** 휘어진 팔: 중심에서 아래로 처졌다가 끝에서 올라간다. */
    void arm(String metal, double a, float r0, float y0, float r1, float y1, float dip, float thick) {
        float px = cx(a, r0), py = y0, pz = cz(a, r0);
        int n = 7;
        for (int i = 1; i <= n; i++) {
            float t = (float) i / n, rr = r0 + (r1 - r0) * t, y = y0 + (y1 - y0) * t - dip * (float) Math.sin(Math.PI * Math.min(1, t * 1.15f));
            float x = cx(a, rr), z = cz(a, rr);
            m.rod(SOLID, metal, px, py, pz, x, y, z, thick, thick, 5, -1, 0, true);
            px = x;
            py = y;
            pz = z;
        }
    }

    // ------------------------------------------------------------------ 모양들

    /** 고급 금색 크리스털: 기둥, 두 층의 팔과 촛대, 위 왕관에서 팔 끝으로 흐르는 구슬 줄. */
    private void classic(String metal, float y) {
        float h = 0.75f + r * 0.42f, s = 0.9f + r * 0.16f;
        // 돌려 깎은 기둥
        float[][] turned = {{0, 0.05f}, {0.1f, 0.12f}, {0.2f, 0.06f}, {0.45f, 0.05f}, {0.55f, 0.13f}, {0.66f, 0.16f}, {0.78f, 0.09f}, {0.92f, 0.17f}, {1, 0.03f}};
        for (int i = 0; i + 1 < turned.length; i++) {
            m.rod(SOLID, metal, 0.5f, y - turned[i + 1][0] * h, 0.5f, 0.5f, y - turned[i][0] * h, 0.5f, turned[i + 1][1] * s, turned[i][1] * s, 10, -1, 0, false);
        }
        float crownR = 0.22f * s + r * 0.12f, crownY = y - 0.12f * h;
        m.ring(metal, 0.5f, crownY, 0.5f, crownR, 0.035f, 0.05f, 14, -1, 0);
        int arms = Math.max(6, Math.round(r * 4));
        tier(metal, arms, y - 0.78f * h, r, y - 0.62f * h, crownR, crownY, s, 0);
        if (size >= 5) tier(metal, Math.max(5, arms / 2), y - 0.45f * h, r * 0.56f, y - 0.26f * h, crownR, crownY, s * 0.9f, 0.5);
        if (size >= 8) tier(metal, arms, y - 0.95f * h, r * 0.7f, y - 0.95f * h, crownR, crownY, s, 0.5);
        // 아래로 모이는 크리스털 바구니와 큰 물방울
        int n = arms * 2;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            strand(cx(a, r * 0.42f), y - 0.8f * h, cz(a, r * 0.42f), cx(a, 0.06f), y - 1.22f * h, cz(a, 0.06f), 0.12f * s, 0.028f * s, i * 13);
        }
        m.ring(metal, 0.5f, y - 0.82f * h, 0.5f, r * 0.43f, 0.03f, 0.04f, n, -1, 0);
        crystal(0.5f, y - 1.2f * h, 0.5f, 0.1f * s, 0.3f * s, 3);
    }

    private void tier(String metal, int arms, float y0, float radius, float y1, float crownR, float crownY, float s, double turn) {
        for (int i = 0; i < arms; i++) {
            double a = Math.PI * 2 * (i + turn) / arms, b = Math.PI * 2 * (i + 1 + turn) / arms;
            arm(metal, a, 0.06f, y0, radius, y1, 0.16f * s, 0.02f * s);
            candle(metal, cx(a, radius), y1, cz(a, radius), s);
            strand(cx(a, crownR), crownY, cz(a, crownR), cx(a, radius), y1, cz(a, radius), 0.1f * s, 0.026f * s, i * 31);
            strand(cx(a, radius), y1, cz(a, radius), cx(b, radius), y1, cz(b, radius), 0.14f * s, 0.026f * s, i * 17 + 5);
            crystal(cx(a, radius), y1 - 0.01f, cz(a, radius), 0.035f * s, 0.17f * s, i * 3);
            crystal(cx(a, radius * 0.6f), y1 - 0.13f * s, cz(a, radius * 0.6f), 0.028f * s, 0.13f * s, i * 3 + 1);
        }
    }

    /** 층층이 내려오는 둥근 고리마다 크리스털 막대가 커튼처럼 달린다. */
    private void tiered(String metal, float y) {
        int tiers = size <= 3 ? 3 : size <= 6 ? 4 : 5;
        float drop = 0.3f + r * 0.1f;
        for (int t = 0; t < tiers; t++) {
            float rr = r * (1 - t / (float) tiers * 0.86f), yy = y - 0.12f - t * drop * 0.92f;
            int sides = Math.max(16, Math.round(rr * 18));
            m.ring(metal, 0.5f, yy, 0.5f, rr, 0.05f, 0.08f, sides, -1, 0);
            m.ring(metal, 0.5f, yy + 0.08f, 0.5f, rr + 0.02f, 0.03f, 0.02f, sides, -1, 0);
            // 매다는 줄
            for (int i = 0; i < 4 && t < 2; i++) {
                double a = Math.PI / 4 + Math.PI / 2 * i;
                float from = t == 0 ? 0.04f : r * 0.9f, fy = t == 0 ? y : y - 0.12f;
                m.rod(SOLID, metal, cx(a, from), fy, cz(a, from), cx(a, rr - 0.03f), yy + 0.06f, cz(a, rr - 0.03f), 0.012f, 0.012f, 4, -1, 0, false);
            }
            if (t >= 2) for (int i = 0; i < 4; i++) {
                double a = Math.PI / 4 * (i * 2 + t);
                m.rod(SOLID, metal, cx(a, rr + r * 0.86f / tiers), yy + drop * 0.92f, cz(a, rr + r * 0.86f / tiers), cx(a, rr - 0.03f), yy + 0.06f, cz(a, rr - 0.03f), 0.012f, 0.012f, 4, -1, 0, false);
            }
            int n = Math.max(12, Math.round(rr * 2 * 3.1416f / 0.115f));
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n;
                float h = drop * (i % 2 == 0 ? 0.98f : 0.84f);
                m.gem(GLASS, "mat/crystal", cx(a, rr - 0.02f), yy + 0.01f, cz(a, rr - 0.02f), 0.03f, h, 0.86f, 0xB0000000 | DecorVisuals.mix(0xF4FAFF, rgb, 0.3f), glint(i + t * 50));
            }
            int lamps = Math.max(4, Math.round(rr * 5));
            for (int i = 0; i < lamps; i++) {
                double a = Math.PI * 2 * i / lamps;
                float x = cx(a, rr * 0.78f), z = cz(a, rr * 0.78f);
                m.rod(SOLID, metal, cx(a, rr - 0.03f), yy + 0.04f, cz(a, rr - 0.03f), x, yy + 0.04f, z, 0.012f, 0.012f, 4, -1, 0, false);
                globe(x, yy - 0.05f, z, 0.055f, 0.5f);
            }
        }
        crystal(0.5f, y - 0.12f - (tiers - 1) * drop * 0.92f - drop * 0.6f, 0.5f, 0.12f, 0.36f, 9);
    }

    void globe(float x, float y, float z, float radius, float glow) {
        long a = lamp();
        int c = DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.5f));
        m.rod(SOLID, "mat/glass_bulb", x, y - radius, z, x, y - radius * 0.4f, z, radius * 0.5f, radius, 8, c, a, true);
        m.rod(SOLID, "mat/glass_bulb", x, y - radius * 0.4f, z, x, y + radius * 0.4f, z, radius, radius, 8, c, a, false);
        m.rod(SOLID, "mat/glass_bulb", x, y + radius * 0.4f, z, x, y + radius, z, radius, radius * 0.5f, 8, c, a, true);
        m.glow(x, y, z, radius * 3 + 0.3f, rgb, bright * glow, a);
    }

    /** 아르데코: 계단식 팔각 유리판과 금 살. */
    private void deco(String metal, float y) {
        int steps = size <= 3 ? 3 : 4;
        float band = 0.26f + r * 0.08f, yy = y - 0.05f;
        for (int t = 0; t < steps; t++) {
            float rr = r * (t == 0 ? 0.55f : 1 - (t - 1) * 0.3f), y1 = yy - band;
            if (t == 1) m.ring(metal, 0.5f, yy - 0.02f, 0.5f, rr + 0.03f, rr - r * 0.5f, 0.03f, 8, -1, 0);
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * 2 * i / 8, b = Math.PI * 2 * (i + 1) / 8;
                float ax = cx(a, rr), az = cz(a, rr), bx = cx(b, rr), bz = cz(b, rr);
                m.quad(SOLID, new float[]{ax, yy, az, ax, y1, az, bx, y1, bz, bx, yy, bz}, "mat/frosted", 0, 0, 1, 1,
                        DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.35f)), DecorMesh.anim(mode, speed, false, t));
                m.rod(SOLID, metal, ax, y1 - 0.05f, az, ax, yy + 0.05f, az, 0.03f, 0.03f, 4, -1, 0, true);
                for (int k = 1; k < 3 + size / 3; k++) {
                    float f = k / (3f + size / 3);
                    float x = ax + (bx - ax) * f, z = az + (bz - az) * f;
                    m.rod(SOLID, metal, x, y1, z, x, yy, z, 0.011f, 0.011f, 4, -1, 0, false);
                }
                crystal(ax, y1 - 0.05f, az, 0.04f, 0.2f, i + t * 9);
                m.glow((ax + bx) / 2, (yy + y1) / 2, (az + bz) / 2, band * 1.6f + rr * 0.2f, rgb, bright * 0.3f, DecorMesh.anim(mode, speed, false, t));
            }
            m.ring(metal, 0.5f, yy - 0.02f, 0.5f, rr + 0.025f, 0.05f, 0.05f, 8, -1, 0);
            m.ring(metal, 0.5f, y1 - 0.03f, 0.5f, rr + 0.025f, 0.05f, 0.05f, 8, -1, 0);
            yy = y1 - 0.04f;
        }
        m.rod(SOLID, metal, 0.5f, yy - 0.18f, 0.5f, 0.5f, y, 0.5f, 0.035f, 0.035f, 6, -1, 0, true);
        m.gem(SOLID, metal, 0.5f, yy + 0.02f, 0.5f, 0.1f, 0.32f, 0.3f, -1, 0);
    }

    /** 현대적인 원형: 서로 다른 높이로 매달린 얇은 빛 고리. */
    private void modern(String metal, float top, float y) {
        int rings = size <= 4 ? 2 : 3;
        for (int t = 0; t < rings; t++) {
            float rr = r * (1 - t * 0.28f), yy = y - 0.25f - t * (0.32f + r * 0.08f);
            float ox = t == 0 ? 0 : (t == 1 ? 0.12f : -0.1f) * r, oz = t == 0 ? 0 : (t == 1 ? -0.08f : 0.12f) * r;
            int sides = Math.max(24, Math.round(rr * 20));
            m.ring(metal, 0.5f + ox, yy, 0.5f + oz, rr, 0.06f, 0.09f, sides, -1, 0);
            long a = DecorMesh.anim(mode, speed, false, t);
            int c = DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.5f));
            m.ring("mat/white", 0.5f + ox, yy + 0.022f, 0.5f + oz, rr + 0.008f, 0.012f, 0.046f, sides, c, a);
            m.ring("mat/white", 0.5f + ox, yy - 0.012f, 0.5f + oz, rr - 0.012f, 0.036f, 0.014f, sides, c, a);
            int n = Math.max(12, Math.round(rr * 9));
            for (int i = 0; i < n; i++) {
                double g = Math.PI * 2 * i / n;
                m.glow(cx(g, rr) + ox, yy + 0.02f, cz(g, rr) + oz, 0.4f, rgb, bright * 0.3f, a);
            }
            for (int i = 0; i < 3; i++) {
                double g = Math.PI * 2 * i / 3 + t;
                m.rod(SOLID, "mat/chrome", 0.5f, top + 0.02f, 0.5f, cx(g, rr - 0.03f) + ox, yy + 0.09f, cz(g, rr - 0.03f) + oz, 0.006f, 0.006f, 4, -1, 0, false);
            }
            for (int i = 0; i < n; i++) crystal(cx(Math.PI * 2 * (i + 0.5) / n, rr - 0.03f) + ox, yy - 0.01f, cz(Math.PI * 2 * (i + 0.5) / n, rr - 0.03f) + oz, 0.022f, 0.12f, i + t * 40);
        }
    }

    /** 빈티지 황동: 굵은 고리와 유리 갓을 쓴 둥근 전구. */
    private void vintage(String metal, float y) {
        float yy = y - 0.35f - r * 0.12f;
        m.rod(SOLID, metal, 0.5f, yy - 0.2f, 0.5f, 0.5f, y, 0.5f, 0.045f, 0.045f, 8, -1, 0, true);
        m.gem(SOLID, metal, 0.5f, yy - 0.1f, 0.5f, 0.13f, 0.3f, 0.35f, -1, 0);
        int sides = Math.max(20, Math.round(r * 16)), n = Math.max(5, Math.round(r * 3));
        m.ring(metal, 0.5f, yy, 0.5f, r * 0.82f, 0.05f, 0.1f, sides, -1, 0);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            float x = cx(a, r * 0.9f), z = cz(a, r * 0.9f);
            m.rod(SOLID, metal, cx(a, 0.04f), y - 0.06f, cz(a, 0.04f), cx(a, r * 0.78f), yy + 0.08f, cz(a, r * 0.78f), 0.016f, 0.016f, 5, -1, 0, false);
            m.rod(SOLID, metal, cx(a, 0.04f), yy + 0.05f, cz(a, 0.04f), cx(a, r * 0.78f), yy + 0.05f, cz(a, r * 0.78f), 0.022f, 0.022f, 5, -1, 0, false);
            m.rod(SOLID, metal, cx(a, r * 0.8f), yy + 0.05f, cz(a, r * 0.8f), x, yy + 0.05f, z, 0.02f, 0.02f, 5, -1, 0, true);
            m.rod(SOLID, metal, x, yy - 0.06f, z, x, yy + 0.08f, z, 0.075f, 0.03f, 8, -1, 0, true);
            globe(x, yy - 0.16f, z, 0.085f, 0.6f);
            m.rod(GLASS, "mat/crystal", x, yy - 0.24f, z, x, yy - 0.06f, z, 0.17f, 0.08f, 10, 0x70FFF2D8, DecorMesh.GLOWING, false);
        }
    }
}
