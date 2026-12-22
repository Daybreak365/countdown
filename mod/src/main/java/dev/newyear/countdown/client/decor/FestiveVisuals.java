package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.client.ClientCountdown;
import dev.newyear.countdown.client.fireworks.FireworksClient;
import dev.newyear.countdown.decor.DecorBlock;
import dev.newyear.countdown.decor.DecorEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 축제 장식: 트리 별·커튼 전구·눈송이·대형 리본·발코니 드레이프·서치라이트. */
final class FestiveVisuals {
    private static final int SOLID = DecorMesh.SOLID;

    private FestiveVisuals() {}

    static void build(DecorEntity be, DecorMesh m, BlockState s) {
        switch (be.def().id) {
            case "tree_topper" -> topper(be, m, s);
            case "curtain_lights" -> curtain(be, m, s);
            case "snowflake_light" -> snowflake(be, m, s);
            case "giant_bow" -> bow(be, m, s);
            case "balcony_swag" -> swag(be, m, s);
            case "searchlight" -> searchlight(be, m, s);
            default -> {}
        }
    }

    /** 자리마다 늘 같은 0~1. */
    private static float hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }

    // ------------------------------------------------------------------ 트리 별

    private static void topper(DecorEntity be, DecorMesh m, BlockState s) {
        float n = be.number("Size"), r = n / 2, bright = be.number("Bright") / 100f;
        int rgb = switch (be.string("Finish")) { case "silver" -> 0xDCE6F2; case "white" -> 0xFFFBF0; case "custom" -> be.color("Color"); default -> 0xFFC23A; };
        double turn = -(DecorBlock.turns(DecorBlock.facing(s)) * Math.PI / 2 + be.number("Turn") * Math.PI / 8);
        long a = DecorMesh.anim(DecorVisuals.mode(be.string("Mode")), be.number("Speed"), false, 0);
        int c = DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.18f));
        String style = be.string("Style");
        boolean beth = style.equals("bethlehem");
        Frame f = Frame.block(Direction.NORTH).at(0.5f, beth ? n * 0.62f : r, 0.5f).yaw(turn);
        m.range = Math.max(160, n * 40);
        float t = r * 0.3f;
        switch (style) {
            case "star6" -> m.star(SOLID, f, "mat/white", 6, r, r * 0.52f, t, 0, c, a);
            case "star8" -> {
                m.star(SOLID, f, "mat/white", 8, r, r * 0.55f, t * 0.9f, 0, c, a);
                m.star(SOLID, f, "mat/white", 4, r * 0.99f, r * 0.3f, t * 1.15f, 0, DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.45f)), a);
            }
            case "bethlehem" -> {
                // 아래로 길게 빛줄기를 끄는 네 갈래 별
                float up = n * 0.38f, down = n * 0.62f, w = n * 0.27f, k = n * 0.055f;
                float[][] p = {{0, up}, {k, k}, {w, 0}, {k, -k}, {0, -down}, {-k, -k}, {-w, 0}, {-k, k}};
                for (int i = 0; i < 8; i++) {
                    float[] q = p[(i + 1) % 8], o = p[i];
                    int d = i % 2 == 0 ? c : DecorMesh.dark(c, 0.72f);
                    m.face(SOLID, f, "mat/white", d, a, 0, 0, k * 1.4f, q[0], q[1], 0, o[0], o[1], 0, 0, 0, k * 1.4f);
                    m.face(SOLID, f, "mat/white", d, a, 0, 0, -k * 1.4f, o[0], o[1], 0, q[0], q[1], 0, 0, 0, -k * 1.4f);
                }
                m.star(SOLID, f, "mat/white", 4, n * 0.15f, n * 0.04f, k, Math.PI / 4, c, a);
                // 옆에서 봐도 별이 보이게 직각으로 하나 더
                m.star(SOLID, f.yaw(Math.PI / 2), "mat/white", 4, w * 0.7f, k, k, 0, DecorMesh.dark(c, 0.85f), a);
            }
            default -> m.star(SOLID, f, "mat/white", 5, r, r * 0.42f, t, 0, c, a);
        }
        // 나무 끝에 꽂는 통
        float low = beth ? 0 : r - r * 0.62f, q = 0.05f + n * 0.02f;
        if (!beth) m.lathe(SOLID, Frame.block(Direction.UP).at(0.5f, 0.5f, 0), new float[][]{{q * 1.5f, 0}, {q, low * 0.4f}, {q * 0.6f, low + 0.1f}}, 10, be.string("Finish").equals("silver") ? "mat/silver" : "mat/gold", -1, 0);
        if (bright > 0) {
            m.glow(f.ox(), f.oy(), f.oz(), r * 1.5f, rgb, bright * 0.5f, a);
            m.glow(f.ox(), f.oy(), f.oz(), r * 0.7f, DecorVisuals.mix(rgb, 0xFFFFFF, 0.4f), bright * 0.35f, a);
        }
    }

    // ------------------------------------------------------------------ 커튼 전구

    private static final int[] RAINBOW = {0xFF4A3D, 0xFF9A3A, 0xFFE24A, 0x4BE07A, 0x4AA8FF, 0xB46CFF};

    private static void curtain(DecorEntity be, DecorMesh m, BlockState s) {
        float w = be.number("Width"), len = be.number("Length"), gap = be.number("Spacing") / 16f, bright = be.number("Bright") / 100f;
        boolean odd = be.flag("Irregular");
        int wire = switch (be.string("Wire")) { case "white" -> 0xFFE4E0D8; case "green" -> 0xFF1E3A24; case "gold" -> 0xFFB8913A; default -> 0xFF16161A; };
        String tint = be.string("Tint");
        int mode = switch (be.string("Mode")) { case "twinkle" -> DecorMesh.TWINKLE; case "flow" -> DecorMesh.FLOW; case "snowfall" -> DecorMesh.SNOWFALL; case "wave" -> DecorMesh.RIPPLE; default -> DecorMesh.STEADY; };
        int speed = be.number("Speed"), n = Math.max(1, Math.round(w / gap));
        gap = w / n;   // 폭에 꼭 맞춰 나눠, 옆에 이어 놓아도 간격이 고르고 겹치지 않는다
        Frame f = Frame.block(DecorBlock.facing(s)).at(0.5f - w / 2, 0, DecorBlock.get(s, "mount").equals("wall") ? 0.1f : 0.5f);
        float top = 0.94f;
        m.bar(SOLID, f, "mat/white", 0, top, w, top, 0.045f, -0.022f, 0.022f, wire, 0);
        m.face(SOLID, f, "mat/white", wire, 0, w, top - 0.022f, -0.022f, 0, top - 0.022f, -0.022f, 0, top + 0.022f, -0.022f, w, top + 0.022f, -0.022f);
        for (int i = 0; i <= Math.round(w); i++) {
            float x = Math.clamp(i, 0.04f, w - 0.04f);
            m.block(f, "mat/chrome", x - 0.02f, top, -0.02f, x + 0.02f, 1, 0.02f, -1, 0);
        }
        BlockPos p = be.getBlockPos();
        for (int i = 0; i < n; i++) {
            int seed = p.getX() * 31 + p.getZ() * 17 + i;
            float x = (i + 0.5f) * gap, l = odd ? len * (0.55f + 0.45f * hash(seed, 3)) : len, step = 0.36f, z = odd ? (hash(seed, 7) - 0.5f) * 0.08f : 0;
            m.rod(SOLID, "mat/white", f.px(x, top - l, z), f.py(x, top - l, z), f.pz(x, top - l, z), f.px(x, top, z), f.py(x, top, z), f.pz(x, top, z), 0.008f, 0.008f, 3, wire, 0, false);
            int bulbs = Math.max(1, (int) (l / step));
            for (int k = 0; k < bulbs; k++) {
                float y = top - (k + 0.7f) * step + (odd ? (hash(seed, k + 11) - 0.5f) * 0.12f : 0);
                int rgb = switch (tint) { case "gold" -> 0xFFB52E; case "blue" -> 0x6FB4FF; case "rainbow" -> RAINBOW[Math.floorMod(i + k, RAINBOW.length)]; case "custom" -> be.color("Color"); default -> 0xFFD694; };
                long a = DecorMesh.anim(mode, speed, false, mode == DecorMesh.TWINKLE ? i * 64 + k : (i & 511) * 64 + Math.min(63, k));
                Frame g = f.at(x, y, z);
                m.box(SOLID, g, "mat/glass_bulb", -0.026f, -0.045f, -0.026f, 0.026f, 0.03f, 0.026f, DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.45f)), a);
                m.glow(g.ox(), g.oy(), g.oz(), 0.2f, rgb, bright * 0.7f, a);
            }
        }
    }

    // ------------------------------------------------------------------ 눈송이

    /** 한 가지(위쪽)의 선분들: 반지름 1. 여섯 번 돌려 쓴다. */
    private static float[][] flake(String design) {
        return switch (design) {
            case "fern" -> new float[][]{{0, 0, 0, 1}, {0, 0.3f, 0.16f, 0.42f}, {0, 0.44f, 0.21f, 0.6f}, {0, 0.58f, 0.2f, 0.74f}, {0, 0.72f, 0.15f, 0.84f}, {0, 0.85f, 0.09f, 0.93f}};
            case "crystal_flake" -> new float[][]{{0, 0, 0, 0.98f}, {0, 0.36f, 0.2078f, 0.36f}, {0, 0.62f, 0.12f, 0.8f}, {0.12f, 0.8f, 0, 0.98f}};
            case "lace" -> new float[][]{{0, 0.16f, 0, 1}, {0, 0.5f, 0.17f, 0.3f}, {0.17f, 0.3f, 0, 0.16f}, {0, 0.58f, 0.24f, 0.66f}, {0, 0.78f, 0.13f, 0.88f}, {0.24f, 0.66f, 0.29f, 0.5f}};
            case "arrow" -> new float[][]{{0, 0, 0, 0.94f}, {0, 0.98f, 0.17f, 0.8f}, {0, 0.76f, 0.2f, 0.56f}, {0, 0.5f, 0.13f, 0.36f}};
            case "bloom" -> new float[][]{{0, 0, 0.14f, 0.34f}, {0.14f, 0.34f, 0.12f, 0.62f}, {0.12f, 0.62f, 0, 0.84f}, {0, 0.84f, 0, 1}, {0, 0.3f, 0, 0.62f}, {0, 0.92f, 0.08f, 1}};
            default -> new float[][]{{0, 0, 0, 1}, {0, 0.42f, 0.2f, 0.62f}, {0, 0.68f, 0.17f, 0.85f}};
        };
    }

    private static void snowflake(DecorEntity be, DecorMesh m, BlockState s) {
        float n = be.number("Size"), r = n / 2, bright = be.number("Bright") / 100f, t = 0.018f + n * 0.007f;
        int rgb = be.color("Color"), spin = be.number("Spin");
        boolean wall = DecorBlock.get(s, "mount").equals("wall");
        float drop = wall ? 0 : be.number("Drop") / 16f, cy = wall ? 0.5f : 1 - drop - r;
        Frame f = Frame.block(DecorBlock.facing(s)).at(0.5f, cy, wall ? 0.14f + t : 0.5f);
        m.range = Math.max(160, n * 40);
        if (wall) for (int i = 0; i < 3; i++) {
            // 벽과 이어 주는 짧은 받침
            Frame g = f.spin(Math.PI * 2 * i / 3).at(0, spin > 0 ? 0 : r * 0.3f, 0);
            m.rod(SOLID, "mat/chrome", g.px(0, 0, -0.14f - t), g.py(0, 0, -0.14f - t), g.pz(0, 0, -0.14f - t), g.ox(), g.oy(), g.oz(), 0.02f, 0.02f, 5, -1, 0, false);
            if (spin > 0) break;
        }
        else if (drop > 0 || true) {
            m.rod(SOLID, "mat/chrome", 0.5f, cy + r, 0.5f, 0.5f, 1, 0.5f, 0.012f, 0.012f, 4, -1, 0, false);
            m.rod(SOLID, "mat/chrome", 0.5f, 0.95f, 0.5f, 0.5f, 1, 0.5f, 0.09f, 0.09f, 10, -1, 0, true);
        }
        DecorMesh q = m;
        Frame g = f;
        if (spin > 0) {
            Matrix4f at = f.matrix();
            double rate = spin * Math.PI * 2 / 60;
            q = m.part(r + 0.2f + Math.abs(cy - 0.5f), (v, look) -> {
                float a = (float) (ClientCountdown.now() % 86_400_000 / 1000.0 * rate % (Math.PI * 2));
                v.mul(at);
                if (wall) v.rotateZ(a);
                else v.rotateY(a);
                return true;
            });
            g = Frame.WORLD;
        }
        long[] a = new long[6];
        int mode = DecorVisuals.mode(be.string("Mode")), c = DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.55f));
        float[][] arm = flake(be.string("Design"));
        for (int k = 0; k < 6; k++) {
            Frame h = g.spin(Math.PI / 3 * k);
            a[k] = DecorMesh.anim(mode, be.number("Speed"), false, mode == DecorMesh.TWINKLE ? k * 5 : 0);
            int at = 0;
            for (float[] l : arm) for (int side = l[0] == 0 && l[2] == 0 ? 1 : 0; side < 2; side++) {
                if (mode == DecorMesh.TWINKLE) a[k] = DecorMesh.anim(mode, be.number("Speed"), false, k * 13 + at++);
                float x = side == 0 ? -1 : 1, thick = l[0] == 0 && l[2] == 0 ? t : t * 0.75f, len = r - t;
                float ax = l[0] * x * len, ay = l[1] * len, bx = l[2] * x * len, by = l[3] * len;
                q.tube(h, ax, ay, bx, by, 0, thick, c, a[k]);
                if (bright > 0) q.glowLine(h, ax, ay, bx, by, 0, thick * 2.5f + n * 0.03f, rgb, bright * 0.42f, a[k]);
            }
        }
        if (bright > 0) m.glow(f.ox(), f.oy(), f.oz(), r * 1.1f, rgb, bright * 0.16f, a[0]);
    }

    // ------------------------------------------------------------------ 리본

    private static String fabric(String hue, String fabric) {
        boolean satin = fabric.equals("satin");
        return "mat/" + (satin ? "satin_" : "velvet_") + switch (hue) {
            case "green" -> satin ? "green" : "emerald";
            case "white" -> satin ? "white" : "cream";
            default -> hue;
        };
    }

    private static void bow(DecorEntity be, DecorMesh m, BlockState s) {
        float n = be.number("Size");
        Frame f = Frame.block(DecorBlock.facing(s)).at(0.5f, 0.5f, 0.02f);
        m.range = Math.max(160, n * 40);
        ribbon(m, f, n, fabric(be.string("Hue"), be.string("Fabric")), be.flag("Trim") ? "mat/gold" : null, 0.62f);
        if (be.flag("Bell")) bell(m, f.at(0, -n * 0.1f, n * 0.15f), n * 0.115f);
    }

    /** 큰 리본: 앞뒤로 접힌 두 고리, 주름 잡힌 매듭, 끝이 갈라진 두 갈래 천. n = 전체 폭. */
    private static void ribbon(DecorMesh m, Frame f, float n, String tex, String trim, float tail) {
        float l = n * 0.49f, h = n * 0.155f, d = n * 0.085f;
        int nu = 20, nv = 6;
        for (int side = -1; side <= 1; side += 2) {
            // 고리: 매듭에서 나가 앞면으로 돌아 뒷면으로 돌아온다
            float[][][] g = new float[nu + 1][nv + 1][];
            for (int i = 0; i <= nu; i++) {
                double t = (double) i / nu, a = Math.PI * 2 * t;
                float x = side * l * (float) (0.5 - 0.5 * Math.cos(a)), z = d * 1.15f + d * (float) Math.sin(a), k = (float) Math.sin(Math.PI * t);
                float half = h * (0.38f + 0.72f * (float) Math.pow(k, 0.8)), cy = h * 0.28f * k;
                for (int j = 0; j <= nv; j++) {
                    float v = 2f * j / nv - 1, pleat = (float) Math.cos(v * Math.PI * 2.5) * d * 0.16f * (1 - k * 0.75f);
                    g[i][side < 0 ? nv - j : j] = new float[]{x, cy + half * v, z + pleat + (1 - v * v) * d * 0.18f * k};
                }
            }
            m.cloth(SOLID, f, tex, g, -1);
            if (trim != null) edges(m, f, g, trim, n * 0.02f, true, false);
            // 늘어진 천
            int nt = 12;
            float len = n * tail, w = n * 0.105f;
            float[][][] q = new float[nt + 1][nv + 1][];
            for (int i = 0; i <= nt; i++) {
                float t = i / (float) nt, cx = side * (n * 0.03f + n * 0.24f * t + n * 0.02f * (float) Math.sin(t * 6)), y = -len * t, ww = w * (0.45f + 0.65f * t);
                for (int j = 0; j <= nv; j++) {
                    float v = 2f * j / nv - 1, notch = i == nt ? (1 - Math.abs(v)) * w * 0.9f : 0;
                    q[i][side < 0 ? j : nv - j] = new float[]{cx - v * ww * side * -1 * side, y + notch - Math.abs(v) * 0.02f * n * t, n * 0.02f + d * 0.42f * (1 + (float) Math.sin(t * 7 + v * 1.4f)) * (0.35f + t * 0.65f)};
                }
            }
            m.cloth(SOLID, f, tex, q, -1);
            if (trim != null) edges(m, f, q, trim, n * 0.02f, true, true);
        }
        // 매듭
        float kw = n * 0.085f, kh = n * 0.1f;
        float[][][] k = new float[9][nv + 1][];
        for (int i = 0; i <= 8; i++) {
            double a = Math.PI * i / 8;
            for (int j = 0; j <= nv; j++) {
                float v = 2f * j / nv - 1;
                k[8 - i][nv - j] = new float[]{(float) Math.cos(a) * kw * (1 - 0.18f * (1 - v * v)), kh * v, d * 1.1f + (float) Math.sin(a) * d * 1.25f + (float) Math.cos(v * 9 + a * 2) * d * 0.07f};
            }
        }
        m.cloth(SOLID, f, tex, k, -1);
        m.block(f, tex, -kw * 0.9f, -kh * 0.95f, 0, kw * 0.9f, kh * 0.95f, d * 1.1f, -1, 0);
    }

    /** 천의 두 가장자리(와 끝)를 따라가는 금실 테. */
    private static void edges(DecorMesh m, Frame f, float[][][] g, String tex, float w, boolean sides, boolean end) {
        int nv = g[0].length - 1;
        if (sides) for (int i = 0; i + 1 < g.length; i++) for (int j = 0; j <= nv; j += nv) line(m, f, g[i][j], g[i + 1][j], tex, w * 0.5f);
        if (end) for (int j = 0; j < nv; j++) line(m, f, g[g.length - 1][j], g[g.length - 1][j + 1], tex, w * 0.5f);
    }

    private static void line(DecorMesh m, Frame f, float[] a, float[] b, String tex, float r) {
        m.rod(SOLID, tex, f.px(a[0], a[1], a[2]), f.py(a[0], a[1], a[2]), f.pz(a[0], a[1], a[2]), f.px(b[0], b[1], b[2]), f.py(b[0], b[1], b[2]), f.pz(b[0], b[1], b[2]), r, r, 4, -1, 0, false);
    }

    private static void bell(DecorMesh m, Frame f, float r) {
        Frame u = new Frame(f.ox(), f.oy(), f.oz(), new Vector3f(1, 0, 0), new Vector3f(0, 0, -1), new Vector3f(0, 1, 0));
        m.lathe(SOLID, u, new float[][]{{0, -r * 1.02f}, {r * 0.92f, -r * 1.05f}, {r, -r * 1.15f}, {r * 1.02f, -r}, {r * 0.72f, -r * 0.55f}, {r * 0.55f, r * 0.1f}, {r * 0.42f, r * 0.42f}, {r * 0.14f, r * 0.58f}, {r * 0.1f, r * 0.8f}, {0, r * 0.82f}}, 16, "mat/gold", -1, 0);
        m.lathe(SOLID, u, ArchVisuals.ball(r * 0.24f, -r * 1.2f), 10, "mat/brass", -1, 0);
    }

    // ------------------------------------------------------------------ 발코니 드레이프

    private static void swag(DecorEntity be, DecorMesh m, BlockState s) {
        float w = be.number("Width"), sag = be.number("Sag") / 16f, top = 0.86f;
        String tex = "mat/velvet_" + be.string("Hue");
        Frame f = Frame.block(DecorBlock.facing(s)).at(0.5f - w / 2, 0, 0.03f);
        int nu = Math.round(w * 5), nv = 10;
        // 주름은 양 끝 매듭으로 모이고 가운데에서 가장 넓게 펼쳐진다
        float[][][] g = new float[nu + 1][nv + 1][];
        for (int i = 0; i <= nu; i++) {
            float u = i / (float) nu, c = 4 * u * (1 - u), wide = (float) Math.pow(c, 0.7);
            float y0 = top - sag * 0.42f * c, y1 = y0 - 0.13f - wide * (0.2f + sag * 0.62f);
            for (int j = 0; j <= nv; j++) {
                float v = j / (float) nv;
                float fold = (float) (0.5 + 0.5 * Math.cos(v * Math.PI * 5 + 0.6)) * (0.03f + 0.075f * wide);
                g[i][nv - j] = new float[]{w * u, y0 + (y1 - y0) * v, 0.02f + fold + 0.05f * wide * (float) Math.sin(Math.PI * v)};
            }
        }
        // 행 = 가로 → cloth 는 (행, 열) 순서로 앞을 보게 뒤집어 준다
        float[][][] t = new float[nv + 1][nu + 1][];
        for (int i = 0; i <= nu; i++) for (int j = 0; j <= nv; j++) t[nv - j][i] = g[i][j];
        m.cloth(SOLID, f, tex, t, -1);
        for (int i = 0; i < nu; i++) {
            float[] a = g[i][0], b = g[i + 1][0];
            if (be.flag("Trim")) {
                line(m, f, a, b, "mat/gold", 0.022f);
                line(m, f, g[i][nv], g[i + 1][nv], "mat/gold", 0.016f);
            }
            if (be.flag("Fringe")) for (int k = 0; k < 2; k++) {
                // 술: 한 칸에 여러 올로 잘라 내려뜨린 금사
                float x0 = a[0] + (b[0] - a[0]) * (k + 0.12f) / 2, x1 = a[0] + (b[0] - a[0]) * (k + 0.88f) / 2, y0 = a[1] + (b[1] - a[1]) * k / 2, y1 = a[1] + (b[1] - a[1]) * (k + 1) / 2, z = (a[2] + b[2]) / 2;
                m.face(SOLID, f, "mat/satin_gold", -1, 0, x0, y0 - 0.12f, z, x1, y1 - 0.12f, z, x1, y1, z, x0, y0, z);
            }
        }
        if (be.flag("EndLeft")) knot(m, f.at(0, top - 0.05f, 0), tex, be.flag("Trim"), sag);
        if (be.flag("EndRight")) knot(m, f.at(w, top - 0.05f, 0), tex, be.flag("Trim"), sag);
        if (be.flag("Bow")) ribbon(m, f.at(w / 2, top - sag * 0.42f - 0.02f, 0.13f), Math.min(1.25f, 0.7f + w * 0.06f), tex, be.flag("Trim") ? "mat/gold" : null, 0.62f);
    }

    /** 끝 매듭: 둥근 장미 매듭과 겹겹이 늘어진 짧은 천, 금술. */
    private static void knot(DecorMesh m, Frame f, String tex, boolean gold, float sag) {
        float len = 0.55f + sag * 0.35f;
        for (int k = 0; k < 2; k++) {
            float w = 0.15f - k * 0.04f, l = len * (k == 0 ? 1 : 0.72f), z = 0.03f + k * 0.05f;
            float[][][] g = new float[7][7][];
            for (int i = 0; i <= 6; i++) for (int j = 0; j <= 6; j++) {
                float t = i / 6f, v = 2f * j / 6 - 1;
                g[i][j] = new float[]{v * w * (0.5f + 0.75f * t), -l * t - (i == 6 ? (1 - Math.abs(v)) * -0.09f : 0), z + 0.03f * (1 + (float) Math.cos(v * Math.PI * 2.5)) * (0.4f + t)};
            }
            m.cloth(SOLID, f, tex, g, -1);
            if (gold) edges(m, f, g, "mat/gold", 0.026f, false, true);
        }
        m.lathe(SOLID, f, new float[][]{{0.13f, 0}, {0.15f, 0.06f}, {0.13f, 0.13f}, {0.08f, 0.15f}, {0.07f, 0.13f}, {0.03f, 0.17f}, {0, 0.17f}}, 12, tex, -1, 0);
        if (gold) m.lathe(SOLID, f.at(0, 0, 0.16f), new float[][]{{0.035f, 0}, {0.03f, 0.02f}, {0, 0.03f}}, 10, "mat/gold", -1, 0);
    }

    // ------------------------------------------------------------------ 서치라이트

    /** 광선이 막히는 자리: 틱마다 한 번만 잰다. */
    private static final class Cut {
        long tick = -1;
        float cut = 1;
    }

    /** 지금 방향 {방위(북에서 시계 방향, 라디안), 올려본 각}. 서버 시각으로 재므로 모두 같은 하늘을 본다. */
    static double[] aim(DecorEntity be, BlockState s) {
        double yaw = Math.toRadians(DecorBlock.turns(DecorBlock.facing(s)) * 90 + be.number("Yaw")), tilt = Math.toRadians(be.number("Tilt"));
        double t = ClientCountdown.now() % 86_400_000 / 1000.0 * (0.12 + 0.13 * be.number("Speed")), half = Math.toRadians(be.number("Range")) / 2, phase = be.number("Phase") / 100.0;
        if (ClientLights.effects() == 0) t = 0;
        return switch (be.string("Motion")) {
            case "sweep" -> new double[]{yaw + half * Math.sin(t + phase * Math.PI * 2), tilt};
            case "rotate" -> new double[]{yaw + t * 0.6 + phase * Math.PI * 2, tilt};
            // 둘을 위상 0 과 50 으로 짝지으면 가운데에서 엇갈린다
            case "cross" -> new double[]{yaw + half * Math.sin(t) * (phase < 0.5 ? 1 : -1), Math.min(Math.PI / 2, tilt + Math.toRadians(8) * Math.cos(t * 2))};
            default -> new double[]{yaw, tilt};
        };
    }

    private static final float PIVOT = 0.95f;

    private static void searchlight(DecorEntity be, DecorMesh m, BlockState s) {
        Frame u = Frame.block(Direction.UP).at(0.5f, 0.5f, 0);
        m.lathe(SOLID, u, new float[][]{{0.44f, 0}, {0.44f, 0.08f}, {0.36f, 0.13f}, {0.34f, 0.24f}, {0.27f, 0.28f}, {0, 0.28f}}, 18, "mat/black_iron", -1, 0);
        m.lathe(SOLID, u, new float[][]{{0.352f, 0.15f}, {0.352f, 0.19f}}, 18, "mat/brass", -1, 0);
        float len = be.number("Length"), bright = be.number("Bright") / 100f;
        double angle = Math.toRadians(be.number("Beam")) / 2;
        int rgb = be.color("Color");
        m.range = 288;
        // 받침 팔: 좌우로만 돈다
        DecorMesh yoke = m.part(1.2f, (q, look) -> {
            q.translate(0.5f, 0, 0.5f).rotateY((float) -aim(be, s)[0]);
            return true;
        });
        Frame w = Frame.WORLD;
        yoke.block(w, "mat/iron", -0.33f, 0.28f, -0.09f, 0.33f, 0.36f, 0.09f, -1, 0);
        for (int k = -1; k <= 1; k += 2) {
            yoke.block(w, "mat/iron", k < 0 ? -0.4f : 0.33f, 0.28f, -0.09f, k < 0 ? -0.33f : 0.4f, PIVOT + 0.1f, 0.09f, -1, 0);
            yoke.rod(SOLID, "mat/brass", k * 0.3f, PIVOT, 0, k * 0.44f, PIVOT, 0, 0.07f, 0.07f, 10, -1, 0, true);
        }
        // 몸통과 광선: 위아래로도 기운다. 모델의 앞은 북쪽(-z)
        Cut cut = new Cut();
        Vec3 from = Vec3.atLowerCornerOf(be.getBlockPos()).add(0.5, PIVOT, 0.5);
        DecorMesh head = m.part(len + 1.5f, (q, look) -> {
            double[] a = aim(be, s);
            q.translate(0.5f, PIVOT, 0.5f).rotateY((float) -a[0]).rotateX((float) a[1]);
            var mc = Minecraft.getInstance();
            if (mc.level != null && cut.tick != mc.level.getGameTime()) {
                cut.tick = mc.level.getGameTime();
                Vec3 d = new Vec3(Math.sin(a[0]) * Math.cos(a[1]), Math.sin(a[1]), -Math.cos(a[0]) * Math.cos(a[1]));
                HitResult h = mc.level.clip(new ClipContext(from.add(d.scale(0.6)), from.add(d.scale(len)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
                cut.cut = h.getType() == HitResult.Type.MISS ? 1.3f : (float) Math.min(1, (h.getLocation().distanceTo(from) + 0.15) / len);
            }
            look.cut = cut.cut;
            look.dim = FireworksClient.active() ? 0.45f : 1;   // 불꽃이 주인공일 때는 물러난다
            return true;
        });
        Frame z = Frame.block(Direction.NORTH);
        Frame body = new Frame(0, 0, 0, z.right(), z.up(), z.out());
        head.lathe(SOLID, body, new float[][]{{0, -0.34f}, {0.14f, -0.32f}, {0.24f, -0.22f}, {0.28f, -0.05f}, {0.28f, 0.34f}, {0.31f, 0.35f}, {0.31f, 0.42f}, {0.27f, 0.42f}, {0.25f, 0.33f}}, 18, "mat/black_iron", -1, 0);
        for (int i = 0; i < 4; i++) head.lathe(SOLID, body, new float[][]{{0.285f, -0.02f + i * 0.08f}, {0.3f, 0.0f + i * 0.08f}, {0.285f, 0.02f + i * 0.08f}}, 18, "mat/iron", -1, 0);
        head.lathe(SOLID, body, new float[][]{{0.26f, 0.36f}, {0.18f, 0.385f}, {0, 0.395f}}, 18, "mat/white", DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.6f)), DecorMesh.GLOWING);
        head.glow(0, 0, -0.5f, 0.9f, rgb, Math.min(1, bright + 0.25f), DecorMesh.GLOWING);
        if (bright > 0) head.beam(0, 0, -0.42f, 0, 0, -1, len, 0.27f, 0.27f + (float) Math.tan(angle) * len, rgb, bright);
    }
}
