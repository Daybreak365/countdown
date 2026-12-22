package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.decor.DecorEntity;
import dev.newyear.countdown.decor.DecorExtent;
import net.minecraft.world.phys.Vec3;

/**
 * 복층 홀용 대형 샹들리에 (지름 11~15칸). 천장 판 → 굵은 사슬 → 왕관 → 팔 → 층층의 고리와 크리스털이 모두 맞닿아 이어진다.
 * 매달림 길이(Length)는 사슬까지, 몸통 높이(Body)는 그 아래 장식의 높이다. 멀리서는 알 하나하나 대신 띠로 그린다.
 */
final class GrandChandelier {
    private static final int SOLID = DecorMesh.SOLID, GLASS = DecorMesh.GLASS;
    private static final String METAL = "mat/gold";

    private final DecorEntity be;
    private final DecorMesh m;
    private final Chandeliers c;
    private final boolean far;
    private final int rgb;
    private final float bright;

    GrandChandelier(DecorEntity be, DecorMesh m, Chandeliers c) {
        this.be = be;
        this.m = m;
        this.c = c;
        far = DecorGpu.far(be);
        rgb = be.color("Color");
        bright = be.number("Bright") / 100f;
    }

    /** 가까이(near)와 멀리(far) 두 벌. 경계에서 오락가락하지 않게 6칸 여유를 둔다. */
    static String key(DecorEntity be, Vec3 eye, String was) {
        double d = Math.sqrt(be.getBlockPos().distToCenterSqr(eye.x, eye.y + be.number("Length") / 16.0, eye.z)), at = 30 + be.number("Size");
        return d > ("far".equals(was) ? at - 6 : at) ? "far" : "near";
    }

    void build(float top, float y) {
        m.range = 224;
        float r = Math.max(7, be.number("Size")) / 2f - 0.15f, h = (float) DecorExtent.grandBody(be.data()), bottom = y - h;
        int tiers = be.number("Tiers");
        Frame up = Frame.block(net.minecraft.core.Direction.UP).at(0.5f, 0.5f, 0);   // 판 가운데 = 블록 가운데, 앞 = 위
        // 천장 장미 받침과 굵은 사슬
        m.lathe(SOLID, up, new float[][]{{0, top - 0.42f}, {0.14f, top - 0.4f}, {0.2f, top - 0.3f}, {0.42f, top - 0.24f}, {0.5f, top - 0.14f}, {0.85f, top - 0.1f}, {0.9f, top - 0.001f}}, 20, METAL, -1, 0);
        float crown = y - 0.2f;
        chain(0.5f, 0.5f, top - 0.38f, crown + 0.02f, 2.1f);
        // 기둥: 왕관에서 맨 아래 물방울까지 한 줄로
        float[][] col = {{0.03f, 0}, {0.2f, 0.02f}, {0.34f, 0.05f}, {0.22f, 0.09f}, {0.12f, 0.13f}, {0.12f, 0.2f}, {0.26f, 0.25f}, {0.3f, 0.29f}, {0.13f, 0.36f}, {0.1f, 0.5f}, {0.24f, 0.56f}, {0.1f, 0.63f}, {0.09f, 0.74f}, {0.2f, 0.8f}, {0.05f, 0.88f}};
        float[][] p = new float[col.length][];
        for (int i = 0; i < col.length; i++) p[col.length - 1 - i] = new float[]{col[i][0] * (0.8f + r * 0.06f), crown - col[i][1] * (h - 0.2f)};
        m.lathe(SOLID, up, p, 14, METAL, -1, 0);
        c.crystal(0.5f, bottom + h * 0.13f, 0.5f, 0.2f, h * 0.13f, 1);
        float crownR = r * 0.17f + 0.2f, crownY = crown - 0.06f * h;
        ring(crownR, crownY, 0.05f, 0.09f);
        float[] rr = tiers == 2 ? new float[]{r, r * 0.56f} : new float[]{r, r * 0.68f, r * 0.38f}, yy = tiers == 2 ? new float[]{0.3f, 0.6f} : new float[]{0.27f, 0.5f, 0.71f};
        for (int t = 0; t < tiers; t++) tier(t, rr[t], y - yy[t] * h, t == 0 ? crownR : rr[t - 1] * 0.72f, t == 0 ? crownY : y - yy[t - 1] * h, h * (t == tiers - 1 ? 0.17f : 0.15f), h);
        if (be.flag("SideChains")) for (int i = 0; i < 4; i++) {
            // 보조 사슬: 바깥 고리 바로 위 천장에서 곧게 내려온다
            double a = Math.PI / 4 + Math.PI / 2 * i;
            float x = c.cx(a, r - 0.08f), z = c.cz(a, r - 0.08f), at = y - yy[0] * h + 0.16f;
            m.lathe(SOLID, up.at(x - 0.5f, -(z - 0.5f), 0), new float[][]{{0, top - 0.12f}, {0.08f, top - 0.1f}, {0.2f, top - 0.04f}, {0.22f, top - 0.001f}}, 10, METAL, -1, 0);
            chain(x, z, top - 0.1f, at - 0.02f, 1.2f);
        }
        m.glow(0.5f, y - 0.4f * h, 0.5f, r * 1.1f, rgb, bright * 0.2f, DecorMesh.GLOWING);
    }

    private void chain(float x, float z, float top, float bottom, float s) {
        if (far) {
            m.rod(SOLID, METAL, x, bottom, z, x, top, z, 0.03f * s, 0.03f * s, 4, -1, 0, false);
            return;
        }
        float y = top;
        for (int i = 0; y > bottom + 0.02f; i++) {
            float h = Math.min(0.17f * s, y - bottom + 0.03f), w = 0.045f * s, t = 0.014f * s, k = 0.026f * s;
            Frame f = Frame.block(i % 2 == 0 ? net.minecraft.core.Direction.SOUTH : net.minecraft.core.Direction.EAST);
            f = new Frame(x, y - h, z, f.right(), f.up(), f.out());
            m.box(SOLID, f, METAL, -w, 0, -t, -w + k, h, t, -1, 0);
            m.box(SOLID, f, METAL, w - k, 0, -t, w, h, t, -1, 0);
            m.box(SOLID, f, METAL, -w + k, 0, -t, w - k, k, t, -1, 0);
            m.box(SOLID, f, METAL, -w + k, h - k, -t, w - k, h, t, -1, 0);
            y -= 0.125f * s;
        }
    }

    private void ring(float r, float y, float w, float h) {
        m.ring(METAL, 0.5f, y, 0.5f, r, w, h, Math.max(20, Math.round(r * (far ? 6 : 11))), -1, 0);
    }

    /** 고리 하나: 안쪽 (fromR, fromY) 에서 팔로 이어지고, 초와 크리스털 술, 다음 층으로 흘러내리는 구슬 줄이 달린다. */
    private void tier(int t, float r, float y, float fromR, float fromY, float fringe, float h) {
        ring(r, y - 0.05f, 0.09f, 0.12f);
        ring(r + 0.05f, y + 0.07f, 0.12f, 0.03f);
        ring(r - 0.3f, y - 0.02f, 0.05f, 0.07f);
        int arms = Math.max(8, Math.round(r * 2.2f)), lamps = arms * 2;
        for (int i = 0; i < arms; i++) {
            double a = Math.PI * 2 * i / arms;
            // 가운데 기둥에서 고리까지 받치는 휘어진 팔
            c.arm(METAL, a, 0.05f, y + h * 0.05f, r - 0.05f, y, 0.22f, 0.035f);
            // 위(왕관이나 윗고리)에서 내려오는 구슬 줄
            if (far) m.rod(GLASS, "mat/crystal", c.cx(a, fromR), fromY, c.cz(a, fromR), c.cx(a, r), y + 0.1f, c.cz(a, r), 0.035f, 0.035f, 3, 0x90000000 | DecorVisuals.mix(0xF4FAFF, rgb, 0.25f), DecorMesh.GLOWING, false);
            else {
                c.strand(c.cx(a, fromR), fromY, c.cz(a, fromR), c.cx(a, r), y + 0.1f, c.cz(a, r), 0.16f + r * 0.02f, 0.055f, i * 31 + t);
                double b = Math.PI * 2 * (i + 1) / arms;
                c.strand(c.cx(a, r), y - 0.02f, c.cz(a, r), c.cx(b, r), y - 0.02f, c.cz(b, r), 0.3f, 0.045f, i * 17 + t);
            }
        }
        for (int i = 0; i < lamps; i++) {
            double a = Math.PI * 2 * (i + 0.5) / lamps;
            if (far) {
                float x = c.cx(a, r - 0.02f), z = c.cz(a, r - 0.02f);
                long q = c.lamp();
                m.rod(SOLID, "mat/white", x, y + 0.1f, z, x, y + 0.5f, z, 0.06f, 0.03f, 4, DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.55f)), q, true);
                m.glow(x, y + 0.42f, z, 0.75f, rgb, bright * 0.55f, q);
            } else c.candle(METAL, c.cx(a, r - 0.02f), y + 0.1f, c.cz(a, r - 0.02f), 1.7f);
        }
        for (int i = 0; i < lamps; i++) {
            double a = Math.PI * 2 * i / lamps;
            m.glow(c.cx(a, r - 0.15f), y - fringe * 0.55f, c.cz(a, r - 0.15f), 0.55f, rgb, bright * 0.2f, DecorMesh.anim(DecorMesh.GLINT, 3, false, i * 5 + t));
        }
        // 술: 바깥 고리와 안쪽 고리
        int tint = DecorVisuals.mix(0xF4FAFF, rgb, 0.42f);
        for (int k = 0; k < 2; k++) {
            float q = k == 0 ? r - 0.03f : r - 0.32f, len = fringe * (k == 0 ? 1 : 1.35f);
            int n = Math.round(q * 6.2832f / 0.17f);
            if (far) {
                Frame up = Frame.block(net.minecraft.core.Direction.UP).at(0.5f, 0.5f, 0);
                m.lathe(GLASS, up, new float[][]{{q - 0.02f, y - 0.05f - len * 0.95f}, {q, y - 0.05f}}, Math.max(24, n / 6), "mat/crystal", 0x9A000000 | tint, DecorMesh.anim(DecorMesh.GLINT, 3, false, t * 9 + k));
                continue;
            }
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n;
                m.gem(GLASS, "mat/crystal", c.cx(a, q), y - 0.04f, c.cz(a, q), 0.045f, len * (i % 3 == 0 ? 1 : i % 3 == 1 ? 0.8f : 0.9f), 0.86f, 0xB8000000 | tint, c.glint(i + t * 97 + k * 31));
            }
        }
    }
}
