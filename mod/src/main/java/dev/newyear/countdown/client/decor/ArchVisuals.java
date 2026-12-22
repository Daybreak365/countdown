package dev.newyear.countdown.client.decor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.decor.DecorBlock;
import dev.newyear.countdown.decor.DecorEntity;
import dev.newyear.countdown.decor.DecorFill;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** 건축 장식 가운데 크기가 자유로운 것: 아치 창·아치 문·첨탑·유리 천장 무늬·분수·거울·조각상. */
final class ArchVisuals {
    private static final int SOLID = DecorMesh.SOLID, GLASS = DecorMesh.GLASS;

    private ArchVisuals() {}

    static void build(DecorEntity be, DecorMesh m, BlockState s) {
        switch (be.def().id) {
            case "arched_window" -> window(be, m, s);
            case "arched_doorway" -> doorway(be, m, s);
            case "roof_spire" -> spire(be, m, s);
            case "luminous_skylight" -> skylight(be, m, s);
            case "fountain" -> fountain(be, m);
            case "mirror" -> mirror(be, m, s);
            case "decorative_statue" -> statue(be, m, s);
            default -> {}
        }
    }

    // ------------------------------------------------------------------ 아치

    /** 오른쪽 끝에서 왼쪽 끝으로 가는 아치 곡선. hw = 반폭, rise = 솟은 높이. */
    static float[][] arch(String kind, float cx, float y, float hw, float rise, int n) {
        float[][] p = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            double t = (double) i / n;
            switch (kind) {
                case "gothic" -> {
                    // 맞은편 끝을 중심으로 하는 두 호가 꼭대기에서 만난다
                    double k = t <= 0.5 ? t * 2 : (1 - t) * 2, a = Math.PI / 3 * k;
                    float x = (float) (2 * Math.cos(a) - 1) * hw;
                    p[i] = new float[]{cx + (t <= 0.5 ? x : -x), y + (float) (Math.sin(a) / Math.sin(Math.PI / 3)) * rise};
                }
                case "segmental" -> {
                    double r = (hw * hw + rise * rise) / (2 * rise), a = Math.asin(hw / r), q = Math.PI / 2 - a + 2 * a * t;
                    p[i] = new float[]{cx + (float) (Math.cos(q) * r), y + (float) (Math.sin(q) * r - (r - rise))};
                }
                default -> p[i] = new float[]{cx + (float) Math.cos(Math.PI * t) * hw, y + (float) Math.sin(Math.PI * t) * rise};
            }
        }
        return p;
    }

    /** 꺾은선을 바깥(위)으로 d 만큼 민다. */
    static float[][] offset(float[][] p, float d) {
        float[][] o = new float[p.length][];
        for (int i = 0; i < p.length; i++) {
            float[] a = p[Math.max(0, i - 1)], b = p[Math.min(p.length - 1, i + 1)];
            float dx = b[0] - a[0], dy = b[1] - a[1], l = (float) Math.hypot(dx, dy);
            o[i] = i == 0 ? new float[]{p[i][0] + d, p[i][1]} : i == p.length - 1 ? new float[]{p[i][0] - d, p[i][1]} : new float[]{p[i][0] + dy / l * d, p[i][1] - dx / l * d};
        }
        return o;
    }

    /** 아치 앞뒤에 문설주를 붙인 꺾은선: 오른쪽 아래 → 아치 → 왼쪽 아래. */
    private static float[][] withJambs(float[][] a, float y) {
        float[][] p = new float[a.length + 2][];
        p[0] = new float[]{a[0][0], y};
        System.arraycopy(a, 0, p, 1, a.length);
        p[p.length - 1] = new float[]{a[a.length - 1][0], y};
        return p;
    }

    private static String stone(String name) {
        return switch (name) {
            case "walnut" -> "wall/walnut_panel";
            case "marble" -> "wall/white_marble";
            case "brick" -> "wall/brick";
            case "black_stone" -> "wall/black_stone";
            case "brass" -> "mat/brass";
            case "black" -> "mat/black_iron";
            case "sandstone" -> "wall/sandstone";
            default -> "wall/limestone";
        };
    }

    // ------------------------------------------------------------------ 창

    private static final int[] STAINED = {0xB03048, 0x2F62B8, 0xD89A2C, 0x2C8A5A, 0x7A3FA0, 0xE8D8A0};

    private static void window(DecorEntity be, DecorMesh m, BlockState s) {
        int w = be.number("Width"), n = be.number("Count");
        Frame b = Frame.block(DecorBlock.facing(s));
        int x0 = DecorFill.left(w * n);
        for (int i = 0; i < n; i++) pane(be, m, b.at(x0 + i * w, 0, 0), w, be.number("Height"));
        m.range = Math.max(160, be.number("Height") * 24);
        if (be.flag("Sill")) {
            String tex = be.string("Frame").equals("walnut") ? "mat/walnut" : stone(be.string("Frame"));
            m.block(b, tex, x0 - 0.12f, -0.04f, 0.32f, x0 + w * n + 0.12f, 0.07f, 0.9f, -1, 0);
            m.block(b, tex, x0 - 0.04f, -0.13f, 0.34f, x0 + w * n + 0.04f, -0.04f, 0.8f, -1, 0);
        }
    }

    private static void pane(DecorEntity be, DecorMesh m, Frame f, float w, float h) {
        String kind = be.string("Arch"), metal = be.string("Frame"), tex = stone(metal), glass = be.string("Glass");
        boolean thin = metal.equals("brass") || metal.equals("black");
        float t = thin ? 0.1f : 0.17f, hw = w / 2, rise = Math.min(kind.equals("gothic") ? hw * 1.45f : kind.equals("segmental") ? hw * 0.36f + 0.12f : hw, h - 0.35f), spring = h - rise;
        int n = Math.max(12, Math.round(w * 5)) / 2 * 2;
        float[][] out = arch(kind, hw, spring, hw, rise, n), in = offset(out, -t);
        // 위 모서리의 벽 (아치와 네모 사이)
        for (int i = 0; i < n; i++) {
            float[] a = out[i], c = out[i + 1];
            if (h - a[1] < 1e-3f && h - c[1] < 1e-3f) continue;
            m.face(SOLID, f, tex, -1, 0, a[0], a[1], 0.66f, a[0], h, 0.66f, c[0], h, 0.66f, c[0], c[1], 0.66f);
            m.face(SOLID, f, tex, -1, 0, c[0], c[1], 0.34f, c[0], h, 0.34f, a[0], h, 0.34f, a[0], a[1], 0.34f);
        }
        m.face(SOLID, f, tex, -1, 0, 0, h, 0.66f, w, h, 0.66f, w, h, 0.34f, 0, h, 0.34f);
        // 테두리
        m.band(SOLID, f, thin ? tex : tex, withJambs(in, 0), withJambs(out, 0), 0.32f, 0.72f, -1, 0);
        m.band(SOLID, f, tex, withJambs(offset(out, -t * 1.6f), 0), withJambs(offset(out, -t * 0.9f), 0), 0.41f, 0.61f, -1, 0);
        m.block(f, tex, t * 0.9f, 0.0f, 0.4f, w - t * 0.9f, t * 0.9f, 0.62f, -1, 0);
        if (be.flag("Hood")) {
            // 눈썹돌: 창 바로 위를 따라 앞으로 나온다. 옆 창과 겹치지 않게 제 폭 안에서만
            float[][] lo = offset(out, -0.02f), hi = offset(out, 0.13f);
            for (float[][] p : new float[][][]{lo, hi}) for (float[] q : p) q[0] = Math.clamp(q[0], 0, w);
            m.band(SOLID, f, tex, lo, hi, 0.6f, 0.84f, -1, 0);
            float key = 0.09f + w * 0.02f;
            m.prism(SOLID, f, tex, new float[]{hw - key * 0.75f, h - 0.16f, hw + key * 0.75f, h - 0.16f, hw + key * 1.2f, h + 0.26f, hw - key * 1.2f, h + 0.26f}, 0.6f, 0.92f, -1, 0, true);
        }
        // 유리
        float glow = be.number("Glow") / 100f;
        int lamp = be.color("GlowColor");
        long a = glow > 0 ? DecorMesh.GLOWING : 0;
        float g = t * 1.55f, gx0 = g, gx1 = w - g;
        float[][] edge = offset(out, -g);
        boolean stained = glass.equals("stained");
        int tint = switch (glass) {
            case "frosted" -> 0xC8E8F0F4;
            case "amber" -> 0x9CE09A30;
            case "blue" -> 0x9C2F62B8;
            case "red" -> 0x9CB03040;
            case "green" -> 0x9C2C8A5A;
            default -> 0x38C8DCE8;
        };
        if (glow > 0) tint = (int) Math.min(235, (tint >>> 24) + glow * 150) << 24 | DecorVisuals.mix(DecorVisuals.mix(tint & 0xFFFFFF, lamp, glass.equals("clear") || glass.equals("frosted") ? 0.85f : 0.25f), 0, 0.35f * (1 - glow));
        int rows = Math.max(1, Math.round(spring / 0.5f)), cols = Math.max(1, Math.round((gx1 - gx0) / 0.5f));
        if (stained) {
            for (int y = 0; y < rows; y++) for (int x = 0; x < cols; x++) {
                float ax = gx0 + (gx1 - gx0) * x / cols, bx = gx0 + (gx1 - gx0) * (x + 1) / cols, ay = 0.1f + (spring - 0.1f) * y / rows, by = 0.1f + (spring - 0.1f) * (y + 1) / rows;
                m.face(GLASS, f, "mat/white", stain((x * 7 + y * 13 + x * y * 5) * 31 >> 2, glow, lamp), a, ax, ay, 0.5f, bx, ay, 0.5f, bx, by, 0.5f, ax, by, 0.5f);
            }
        } else m.face(GLASS, f, "mat/white", tint, a, gx0, 0.1f, 0.5f, gx1, 0.1f, 0.5f, gx1, spring, 0.5f, gx0, spring, 0.5f);
        for (int i = 0; i < n / 2; i++) {
            float[] p = edge[i], q = edge[i + 1], r = edge[n - i - 1], l = edge[n - i];
            if (stained) {
                // 부챗살로 나눈 조각
                for (int k = 0; k < 2; k++) {
                    float[] c = k == 0 ? p : r, d = k == 0 ? q : l;
                    m.face(GLASS, f, "mat/white", stain((k == 0 ? i : n - 1 - i) / 2 + 1, glow, lamp), a, hw, spring, 0.5f, c[0], c[1], 0.5f, d[0], d[1], 0.5f, hw, spring, 0.5f);
                }
            } else m.face(GLASS, f, "mat/white", tint, a, l[0], l[1], 0.5f, p[0], p[1], 0.5f, q[0], q[1], 0.5f, r[0], r[1], 0.5f);
        }
        if (glow > 0) m.glowLine(f, hw, h * 0.25f, hw, h * 0.7f, 0.75f, w * 0.75f, lamp, glow * 0.3f, a);
        // 창살: 유리 안쪽에서만 (곡선에 닿으면 자른다)
        Inside inside = (x, y) -> {
            if (x < gx0 || x > gx1 || y < 0.05f) return false;
            if (y <= spring) return true;
            for (int i = 0; i < n; i++) if (x <= edge[i][0] && x >= edge[i + 1][0]) {
                float k = (edge[i][0] - x) / Math.max(1e-5f, edge[i][0] - edge[i + 1][0]);
                return y <= edge[i][1] + (edge[i + 1][1] - edge[i][1]) * k;
            }
            return false;
        };
        String bars = thin ? tex : metal.equals("walnut") ? "mat/walnut" : "mat/black_iron";
        switch (be.string("Lattice")) {
            case "cross" -> {
                clip(m, f, bars, inside, hw, 0, hw, h, 0.055f);
                clip(m, f, bars, inside, 0, spring, w, spring, 0.05f);
            }
            case "grid" -> {
                int nx = Math.max(2, Math.round(w / 0.6f)), ny = Math.max(2, Math.round(h / 0.7f));
                for (int i = 1; i < nx; i++) clip(m, f, bars, inside, w * i / nx, 0, w * i / nx, h, 0.045f);
                for (int i = 1; i < ny; i++) clip(m, f, bars, inside, 0, h * i / ny, w, h * i / ny, 0.04f);
            }
            case "diamond" -> {
                for (float c = -h; c < w; c += 0.5f) clip(m, f, bars, inside, c, 0, c + h, h, 0.032f);
                for (float c = 0; c < w + h; c += 0.5f) clip(m, f, bars, inside, c, 0, c - h, h, 0.028f);
            }
            default -> {}
        }
    }

    private static int stain(int i, float glow, int lamp) {
        int c = STAINED[Math.floorMod(i, STAINED.length)];
        return (int) Math.min(230, 150 + glow * 80) << 24 | (glow > 0 ? DecorVisuals.mix(DecorVisuals.mix(c, lamp, 0.15f), 0, 0.3f * (1 - glow)) : c);
    }

    private interface Inside {
        boolean test(float x, float y);
    }

    /** 선분에서 안쪽인 부분만 창살로. 굵기의 반을 달리해 겹친 살이 깜빡이지 않는다. */
    private static void clip(DecorMesh m, Frame f, String tex, Inside in, float ax, float ay, float bx, float by, float w) {
        int n = 160, from = -1, to = -1;
        for (int i = 0; i <= n; i++) if (in.test(ax + (bx - ax) * i / n, ay + (by - ay) * i / n)) {
            if (from < 0) from = i;
            to = i;
        }
        if (to <= from) return;
        float a = Math.max(0, from - 0.8f) / n, b = Math.min(n, to + 0.8f) / n;
        for (int side = 0; side < 2; side++) {
            float x0 = ax + (bx - ax) * a, y0 = ay + (by - ay) * a, x1 = ax + (bx - ax) * b, y1 = ay + (by - ay) * b;
            if (side == 0) m.bar(SOLID, f, tex, x0, y0, x1, y1, w, 0.5f, 0.5f + w * 0.9f, -1, 0);
            else m.bar(SOLID, f, tex, x1, y1, x0, y0, w, 0.5f - w * 0.9f, 0.5f, -1, 0);
        }
        if (true) {
            // 뒤에서 보는 면
            float dx = bx - ax, dy = by - ay, l = (float) Math.hypot(dx, dy), nx = -dy / l * w / 2, ny = dx / l * w / 2, z = 0.5f - w * 0.9f;
            float x0 = ax + dx * a, y0 = ay + dy * a, x1 = ax + dx * b, y1 = ay + dy * b;
            m.face(SOLID, f, tex, -1, 0, x0 + nx, y0 + ny, z, x1 + nx, y1 + ny, z, x1 - nx, y1 - ny, z, x0 - nx, y0 - ny, z);
        }
    }

    // ------------------------------------------------------------------ 문

    private static void doorway(DecorEntity be, DecorMesh m, BlockState s) {
        float w = be.number("Width"), h = be.number("Height"), e = be.number("Band") / 16f, d = be.number("Depth") / 2f, z0 = 0.5f - d - 0.07f, z1 = 0.5f + d + 0.07f;
        String kind = be.string("Arch"), tex = stone(be.string("Material"));
        boolean gold = be.flag("Gold"), lintel = kind.equals("lintel"), joints = !tex.equals("wall/brick") && !tex.equals("wall/walnut_panel");
        Frame f = Frame.block(DecorBlock.facing(s)).at(DecorFill.left((int) w), 0, 0);
        m.range = Math.max(160, h * 24);
        float hw = w / 2, rise = lintel ? 0 : Math.min(kind.equals("gothic") ? hw * 1.5f : hw, h - 1), spring = h - rise;
        int stones = Math.max(7, Math.round(w * 1.6f)) | 1, per = 3, n = stones * per;
        if (lintel) {
            // 곧은 인방: 가운데로 모이는 쐐기돌
            for (int i = 0; i < stones; i++) {
                float a = -e + (w + 2 * e) * i / stones, b = -e + (w + 2 * e) * (i + 1) / stones, k = 0.18f * e, u = joints && i % 2 == 1 ? 0.025f : 0;
                float la = a + (hw - a) / (hw + e) * k, lb = b + (hw - b) / (hw + e) * k;
                m.prism(SOLID, f, tex, new float[]{i == 0 ? a : la, h, i == stones - 1 ? b : lb, h, b, h + e, a, h + e}, z0 - u, z1 + u, -1, 0, true);
            }
            m.block(f, tex, -e - 0.1f, h + e, z0 - 0.08f, w + e + 0.1f, h + e + 0.12f, z1 + 0.1f, -1, 0);
        } else {
            float[][] in = arch(kind, hw, spring, hw, rise, n), out = offset(in, e);
            for (int i = 0; i < stones; i++) {
                float u = joints && i % 2 == 1 ? 0.025f : 0;
                float[][] a = java.util.Arrays.copyOfRange(in, i * per, i * per + per + 1), c = java.util.Arrays.copyOfRange(out, i * per, i * per + per + 1);
                m.band(SOLID, f, tex, a, c, z0 - u, z1 + u, -1, 0);
                if (u > 0) for (int k = 0; k <= per; k += per) {   // 튀어나온 돌의 옆면
                    m.face(SOLID, f, tex, -1, 0, a[k][0], a[k][1], z1, a[k][0], a[k][1], z1 + u, c[k][0], c[k][1], z1 + u, c[k][0], c[k][1], z1);
                    m.face(SOLID, f, tex, -1, 0, a[k][0], a[k][1], z0, a[k][0], a[k][1], z0 - u, c[k][0], c[k][1], z0 - u, c[k][0], c[k][1], z0);
                }
            }
            float[][] o1 = offset(in, e + 0.1f);
            m.band(SOLID, f, tex, out, o1, z0 - 0.03f, z1 + 0.05f, -1, 0);
            if (gold) {
                float[][] g0 = offset(in, e + 0.02f), g1 = offset(in, e + 0.08f);
                m.band(SOLID, f, "mat/gold", g0, g1, z1 + 0.02f, z1 + 0.09f, -1, 0);
                m.band(SOLID, f, "mat/gold", g0, g1, z0 - 0.07f, z0, -1, 0);
            }
        }
        if (be.flag("Keystone")) {
            float k = 0.14f + w * 0.02f, lo = h - 0.1f, hi = h + e + (lintel ? 0.2f : 0.24f);
            m.prism(SOLID, f, tex, new float[]{hw - k * 0.72f, lo, hw + k * 0.72f, lo, hw + k * 1.3f, hi, hw - k * 1.3f, hi}, z0 - 0.13f, z1 + 0.14f, -1, 0, true);
            if (gold) for (int side = 0; side < 2; side++) {
                Frame g = side == 0 ? f.at(hw, (lo + hi) / 2, z1 + 0.14f) : f.at(hw, (lo + hi) / 2, z0 - 0.13f).back();
                m.prism(SOLID, g, "mat/gold", new float[]{0, -(hi - lo) * 0.3f, k * 0.5f, 0, 0, (hi - lo) * 0.3f, -k * 0.5f, 0}, 0, 0.035f, -1, 0, false);
            }
        }
        // 기둥: 받침, 몸, 기둥머리. 아치가 그 위에 얹힌다
        for (int side = 0; side < 2; side++) {
            float x0 = side == 0 ? -e : w, x1 = x0 + e, cap = Math.min(0.32f, e * 0.42f), out = 0.06f;
            m.block(f, tex, x0, 0.2f, z0, x1, spring - cap, z1, -1, 0);
            m.block(f, tex, x0 - (side == 0 ? out : 0), 0, z0 - out, x1 + (side == 0 ? 0 : out), 0.26f, z1 + out, -1, 0);
            m.block(f, gold ? "mat/gold" : tex, x0 - (side == 0 ? out * 0.6f : 0), 0.26f, z0 - out * 0.6f, x1 + (side == 0 ? 0 : out * 0.6f), 0.32f, z1 + out * 0.6f, -1, 0);
            for (int k = 0; k < 3; k++) {
                float q = 0.03f + k * 0.03f, ya = spring - cap + cap * k / 3;
                m.block(f, gold && k == 0 ? "mat/gold" : tex, x0 - (side == 0 ? q : 0), ya, z0 - q, x1 + (side == 0 ? 0 : q), ya + cap / 3, z1 + q, -1, 0);
            }
        }
        if (be.flag("Lit")) {
            // 간접조명: 통로 안쪽 면 앞뒤 모서리의 빛줄
            int rgb = be.color("GlowColor"), c = DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.4f));
            float[][] path = withJambs(lintel ? new float[][]{{w, h}, {hw, h}, {0, h}} : arch(kind, hw, spring, hw, rise, n), 0.33f), inner = new float[path.length][];
            for (int i = 0; i < path.length; i++) {
                float[] a = path[Math.max(0, i - 1)], b = path[Math.min(path.length - 1, i + 1)];
                float dx = b[0] - a[0], dy = b[1] - a[1], l = (float) Math.hypot(dx, dy);
                inner[i] = new float[]{path[i][0] - dy / l * 0.03f, path[i][1] + dx / l * 0.03f};
            }
            for (float z : new float[]{z1 - 0.16f, z0 + 0.1f}) m.band(SOLID, f, "mat/white", inner, path, z, z + 0.06f, c, DecorMesh.GLOWING);
            for (int i = 0; i + 1 < path.length; i += 1) {
                float len = (float) Math.hypot(path[i + 1][0] - path[i][0], path[i + 1][1] - path[i][1]);
                if (len > 0.05f) m.glowLine(f, path[i][0], path[i][1], path[i + 1][0], path[i + 1][1], z1 + 0.02f, 0.45f, rgb, len > 1 ? 0.4f : 0.22f, DecorMesh.GLOWING);
            }
        }
    }

    // ------------------------------------------------------------------ 첨탑

    static float[][] ball(float r, float y) {
        int n = 8;
        float[][] p = new float[n + 1][];
        for (int i = 0; i <= n; i++) p[i] = new float[]{(float) Math.sin(Math.PI * i / n) * r, y - (float) Math.cos(Math.PI * i / n) * r};
        return p;
    }

    private static Frame up() {
        return Frame.block(Direction.UP).at(0.5f, 0.5f, 0);
    }

    private static void spire(DecorEntity be, DecorMesh m, BlockState s) {
        Frame u = up();
        String t = TowerClock.metal(be.string("Metal"));
        float h = be.number("Height"), k = 0.5f + be.number("Thick") * 0.17f, glow = be.number("Glow") / 100f;
        int rgb = be.color("GlowColor");
        double turn = -(DecorBlock.turns(DecorBlock.facing(s)) * Math.PI / 2 + be.number("Turn") * Math.PI / 8);
        Frame f = Frame.block(Direction.NORTH).at(0.5f, 0, 0.5f).yaw(turn);
        m.range = Math.max(160, h * 30);
        int n = 14;
        m.lathe(SOLID, u, new float[][]{{0.3f * k, 0}, {0.3f * k, 0.06f}, {0.2f * k, 0.12f}, {0.13f * k, 0.22f}, {0.16f * k, 0.28f}, {0.07f * k, 0.34f}}, n, t, -1, 0);
        float y;
        switch (be.string("Style")) {
            case "orbs" -> {
                m.lathe(SOLID, u, new float[][]{{0.045f * k, 0.3f}, {0.03f * k, h}}, 8, t, -1, 0);
                float r = Math.min(0.24f * k, h * 0.13f);
                y = 0.34f + r;
                while (y + r < h - 0.18f && r > 0.03f) {
                    orb(m, u, t, r, y, glow, rgb);
                    m.lathe(SOLID, u, new float[][]{{r * 0.45f, y + r * 0.92f}, {r * 0.55f, y + r * 1.05f}, {r * 0.2f, y + r * 1.2f}}, n, t, -1, 0);
                    y += r * 1.2f + r * 0.86f;
                    r *= 0.8f;
                }
                m.lathe(SOLID, u, new float[][]{{0.05f * k, h - 0.24f}, {0, h}}, 8, t, -1, 0);
            }
            case "spear" -> {
                float b = Math.min(0.75f, h * 0.4f), y0 = h - b;
                m.lathe(SOLID, u, new float[][]{{0.05f * k, 0.3f}, {0.04f * k, y0}}, 8, t, -1, 0);
                orb(m, u, t, 0.1f * k, y0 - 0.08f, glow, rgb);
                blade(m, f.at(0, y0, 0), t, b, b * 0.27f, 0.055f * k);
                for (int side = -1; side <= 1; side += 2) m.bar(SOLID, f.at(0, 0, -0.02f * k), t, 0, y0 + 0.03f, side * b * 0.34f, y0 + b * 0.16f, 0.045f * k, 0, 0.04f * k, -1, 0);
            }
            case "vane" -> {
                m.lathe(SOLID, u, new float[][]{{0.045f * k, 0.3f}, {0.026f * k, h}}, 8, t, -1, 0);
                y = Math.max(0.5f, h * 0.42f);
                orb(m, u, t, 0.11f * k, y, glow, rgb);
                // 방위 팔은 늘 동서남북을 가리킨다
                Frame w = Frame.block(Direction.SOUTH).at(0.5f, y + 0.16f, 0.5f);
                for (int i = 0; i < 4; i++) {
                    Frame a = w.yaw(Math.PI / 2 * i);
                    m.block(a, t, 0, -0.013f, -0.013f, 0.42f, 0.013f, 0.013f, -1, 0);
                    m.star(SOLID, a.at(0.45f, 0, 0), t, 4, 0.055f, 0.022f, 0.02f, 0, -1, 0);
                }
                Frame v = f.at(0, h * 0.8f, 0);
                m.block(v, t, -0.62f, -0.016f, -0.016f, 0.7f, 0.016f, 0.016f, -1, 0);
                m.prism(SOLID, v.at(0, 0, -0.012f), t, new float[]{0.66f, -0.11f, 0.92f, 0, 0.66f, 0.11f}, 0, 0.024f, -1, 0, true);
                m.prism(SOLID, v.at(0, 0, -0.012f), t, new float[]{-0.78f, -0.13f, -0.52f, 0, -0.78f, 0.13f, -0.68f, 0}, 0, 0.024f, -1, 0, true);
                rooster(m, v.at(0, 0.02f, -0.014f), t, Math.min(0.5f, h * 0.2f));
            }
            case "star" -> {
                float r = Math.min(0.42f, h * 0.24f) * (0.7f + 0.1f * be.number("Thick"));
                m.lathe(SOLID, u, new float[][]{{0.05f * k, 0.3f}, {0.028f * k, h - r * 1.8f}}, 8, t, -1, 0);
                m.star(SOLID, f.at(0, h - r, 0), glow > 0 ? "mat/white" : t, 5, r, r * 0.42f, r * 0.24f, 0, glow > 0 ? DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.3f)) : -1, glow > 0 ? DecorMesh.GLOWING : 0);
                if (glow > 0) m.glow(0.5f, h - r, 0.5f, r * 2.4f, rgb, glow * 0.6f, DecorMesh.GLOWING);
                orb(m, u, t, 0.08f * k, h - r * 1.95f, 0, rgb);
            }
            default -> {
                float r = 0.17f * k;
                m.lathe(SOLID, u, new float[][]{{0.08f * k, 0.32f}, {r, 0.4f}, {r * 0.62f, 0.36f + h * 0.18f}, {r * 0.3f, h * 0.62f}, {0.012f, h - 0.05f}, {0, h}}, 8, t, -1, 0);
                orb(m, u, t, 0.13f * k, 0.36f + h * 0.17f, glow, rgb);
                if (h > 2) orb(m, u, t, 0.075f * k, h * 0.6f, glow, rgb);
            }
        }
    }

    private static void orb(DecorMesh m, Frame u, String tex, float r, float y, float glow, int rgb) {
        long a = glow > 0 ? DecorMesh.GLOWING : 0;
        m.lathe(SOLID, u, ball(r, y), 14, glow > 0 ? "mat/glass_bulb" : tex, glow > 0 ? DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.4f)) : -1, a);
        if (glow > 0) m.glow(0.5f, y, 0.5f, r * 2.6f + 0.1f, rgb, glow * 0.6f, a);
    }

    private static void blade(DecorMesh m, Frame f, String t, float h, float w, float d) {
        float[][] p = {{0.02f, 0}, {w * 0.6f, h * 0.18f}, {w, h * 0.4f}, {w * 0.5f, h * 0.74f}, {0, h}};
        for (int i = 0; i + 1 < p.length; i++) for (int k = -1; k <= 1; k += 2) {
            float x0 = p[i][0], y0 = p[i][1], x1 = p[i + 1][0], y1 = p[i + 1][1];
            m.face(SOLID, f, t, -1, 0, 0, y0, d * k, x0 * k, y0, 0, x1 * k, y1, 0, 0, y1, d * k);
            m.face(SOLID, f, t, -1, 0, 0, y1, d * k, -x1 * k, y1, 0, -x0 * k, y0, 0, 0, y0, d * k);
        }
    }

    /** 풍향계의 수탉. */
    private static void rooster(DecorMesh m, Frame f, String t, float s) {
        float[][] parts = {
                {-0.05f, 0, 0.05f, 0, 0.05f, 0.25f, -0.05f, 0.25f},
                {-0.34f, 0.34f, -0.05f, 0.2f, 0.2f, 0.24f, 0.32f, 0.46f, 0.1f, 0.62f, -0.22f, 0.52f},
                {0.12f, 0.5f, 0.32f, 0.42f, 0.36f, 0.86f, 0.2f, 0.9f},
                {0.33f, 0.72f, 0.52f, 0.76f, 0.34f, 0.84f},
                {0.16f, 0.88f, 0.36f, 0.86f, 0.32f, 1.02f, 0.22f, 1.04f},
                {-0.28f, 0.4f, -0.16f, 0.54f, -0.4f, 0.98f, -0.62f, 0.9f, -0.6f, 0.62f}};
        for (int i = 0; i < parts.length; i++) {
            float[] p = new float[parts[i].length];
            for (int k = 0; k < p.length; k++) p[k] = parts[i][k] * s;
            m.prism(SOLID, f, t, p, -i * 0.001f, 0.028f + i * 0.001f, -1, 0, true);
        }
    }

    // ------------------------------------------------------------------ 유리 천장의 큰 무늬

    private static void skylight(DecorEntity be, DecorMesh m, BlockState s) {
        String kind = be.string("Pattern"), t = be.string("Metal").equals("black") ? "mat/black_iron" : "mat/" + be.string("Metal");
        if (kind.equals("none")) return;
        float w = be.number("Width") / 2f, h = be.number("Length") / 2f, y = 0.72f, z = 0.045f;
        Frame f = Frame.block(Direction.DOWN).at(0.5f, 0.5f, 1 - y);
        if (DecorBlock.facing(s).getAxis() == Direction.Axis.X) f = f.spin(Math.PI / 2);
        m.range = 200;
        float in = 0.62f;
        // 바깥 틀
        for (float k : new float[]{0.06f, 0.5f}) {
            float x = w - k, q = h - k, b = k < 0.1f ? 0.1f : 0.045f;
            m.bar(SOLID, f, t, -x, -q, x, -q, b, 0, z, -1, 0);
            m.bar(SOLID, f, t, x, q, -x, q, b, 0, z, -1, 0);
            m.bar(SOLID, f, t, -x, q, -x, -q, b, 0, z * 1.05f, -1, 0);
            m.bar(SOLID, f, t, x, -q, x, q, b, 0, z * 1.05f, -1, 0);
        }
        float ew = w - 0.5f, eh = h - 0.5f;
        switch (kind) {
            case "rings" -> {
                for (int i = 1; i <= Math.max(2, Math.round(Math.min(w, h) / 1.4f)); i++) {
                    float k = i / (float) Math.max(2, Math.round(Math.min(w, h) / 1.4f));
                    ellipse(m, f, t, ew * k, eh * k, 0.07f, z);
                }
                for (int i = 0; i < 16; i++) ray(m, f, t, Math.PI * 2 * i / 16, in, 1, ew, eh, true, 0.04f, z * 0.9f);
            }
            case "deco_fan" -> {
                // 네 모서리에서 펼쳐지는 부채와 가운데 마름모
                for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) {
                    float r = Math.min(ew, eh) * 0.85f;
                    for (int i = 0; i <= 5; i++) {
                        double a = Math.PI / 2 * i / 5;
                        m.bar(SOLID, f, t, sx * ew, sy * eh, sx * (ew - (float) Math.cos(a) * r), sy * (eh - (float) Math.sin(a) * r), 0.045f, 0, z * 0.9f, -1, 0);
                    }
                    for (float k : new float[]{0.45f, 0.72f, 1}) for (int i = 0; i < 10; i++) {
                        double a = Math.PI / 2 * i / 10, b = Math.PI / 2 * (i + 1) / 10;
                        m.bar(SOLID, f, t, sx * (ew - (float) Math.cos(a) * r * k), sy * (eh - (float) Math.sin(a) * r * k), sx * (ew - (float) Math.cos(b) * r * k), sy * (eh - (float) Math.sin(b) * r * k), 0.06f, 0, z, -1, 0);
                    }
                }
                for (float k : new float[]{0.55f, 0.8f}) {
                    float[][] p = {{0, -eh * k}, {ew * k, 0}, {0, eh * k}, {-ew * k, 0}};
                    for (int i = 0; i < 4; i++) m.bar(SOLID, f, t, p[i][0], p[i][1], p[(i + 1) % 4][0], p[(i + 1) % 4][1], 0.07f, 0, z * 1.1f, -1, 0);
                }
            }
            default -> {
                int n = 24;
                for (int i = 0; i < n; i++) ray(m, f, t, Math.PI * 2 * i / n, in, 1, ew, eh, false, i % 2 == 0 ? 0.07f : 0.035f, i % 2 == 0 ? z : z * 0.85f);
                ellipse(m, f, t, Math.min(ew, eh) * 0.5f, Math.min(ew, eh) * 0.5f, 0.07f, z * 1.1f);
            }
        }
        ellipse(m, f, t, in + 0.1f, in + 0.1f, 0.12f, z * 1.25f);
    }

    private static void ellipse(DecorMesh m, Frame f, String t, float a, float b, float w, float z) {
        int n = Math.max(24, Math.round((a + b) * 4));
        float[][] in = new float[n + 1][], out = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float c = (float) Math.cos(Math.PI * 2 * i / n), s = (float) Math.sin(Math.PI * 2 * i / n);
            in[i] = new float[]{c * (a - w / 2), s * (b - w / 2)};
            out[i] = new float[]{c * (a + w / 2), s * (b + w / 2)};
        }
        m.band(SOLID, f, t, in, out, 0, z, -1, 0);
    }

    private static void ray(DecorMesh m, Frame f, String t, double a, float from, float to, float w, float h, boolean round, float b, float z) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a), k = round ? 1 / (float) Math.sqrt(c * c / (w * w) + s * s / (h * h)) : Math.min(Math.abs(c) < 1e-4f ? 1e9f : w / Math.abs(c), Math.abs(s) < 1e-4f ? 1e9f : h / Math.abs(s));
        m.bar(SOLID, f, t, c * from, s * from, c * k * to, s * k * to, b, 0, z, -1, 0);
    }

    // ------------------------------------------------------------------ 분수

    private static void fountain(DecorEntity be, DecorMesh m) {
        Frame u = up();
        String style = be.string("Style"), t = be.string("Material").equals("brass") ? "mat/brass" : stone(be.string("Material"));
        float r = be.number("Size") / 2f - 0.05f, jet = be.number("Jet"), glow = be.number("Glow") / 100f;
        int flow = be.number("Flow"), rgb = be.color("GlowColor"), n = 32;
        boolean ice = be.flag("Frozen");
        m.range = Math.max(160, jet * 30);
        // 수반: 받침 턱, 배 부른 옆면, 두툼한 테
        m.lathe(SOLID, u, new float[][]{{r - 0.12f, 0}, {r - 0.12f, 0.12f}, {r - 0.2f, 0.2f}, {r - 0.14f, 0.48f}, {r, 0.55f}, {r, 0.66f}, {r - 0.06f, 0.69f}, {r - 0.3f, 0.69f}, {r - 0.34f, 0.62f}, {r - 0.34f, 0.2f}, {0, 0.2f}}, n, t, -1, 0);
        float water = 0.56f;
        int dark = m.light;
        if (glow > 0.2f && !ice) m.light = 0xF000F0;   // 수중 조명이 켜진 물은 밤에도 밝다
        surface(m, u, r - 0.33f, water, ice, glow, rgb, n);
        Water w = new Water(m, ice, glow, rgb, flow);
        if (style.equals("two_tier") || style.equals("three_tier")) {
            int tiers = style.equals("two_tier") ? 1 : 2;
            float top = Math.max(1.6f, jet * 0.72f), y0 = water, q = r * 0.56f;
            float[] at = new float[tiers], rr = new float[tiers];
            for (int i = 0; i < tiers; i++) {
                at[i] = tiers == 1 ? top * 0.72f : top * (i == 0 ? 0.5f : 0.85f);
                rr[i] = tiers == 1 ? q : i == 0 ? q : q * 0.55f;
            }
            float prev = r - 0.45f, prevY = water;
            int bright = m.light;
            for (int i = 0; i < tiers; i++) {
                float y = at[i], b = rr[i], stem = 0.12f + r * 0.03f;
                m.light = dark;
                m.lathe(SOLID, u, new float[][]{{stem * 1.7f, y0 - 0.1f}, {stem * 1.6f, y0 + 0.08f}, {stem, y0 + 0.2f}, {stem * 0.8f, (y0 + y) / 2 - 0.05f}, {stem * 1.35f, (y0 + y) / 2 + 0.05f}, {stem * 0.8f, (y0 + y) / 2 + 0.15f}, {stem * 1.1f, y - 0.22f}}, 14, t, -1, 0);
                m.lathe(SOLID, u, new float[][]{{stem, y - 0.24f}, {b * 0.55f, y - 0.2f}, {b * 0.9f, y - 0.05f}, {b, y + 0.06f}, {b, y + 0.12f}, {b - 0.08f, y + 0.12f}, {b - 0.14f, y + 0.02f}, {0, y - 0.04f}}, n, t, -1, 0);
                m.light = bright;
                surface(m, u, b - 0.09f, y + 0.09f, ice, glow, rgb, n);
                w.curtain(u, b + 0.01f, y + 0.1f, Math.min(prev - 0.1f, b + 0.22f), prevY + 0.01f);
                prev = b;
                prevY = y + 0.09f;
                y0 = y;
            }
            m.lathe(SOLID, u, new float[][]{{0.1f, y0 - 0.02f}, {0.07f, y0 + 0.2f}, {0.12f, y0 + 0.28f}, {0.05f, y0 + 0.36f}}, 12, t, -1, 0);
            float h = Math.max(0.4f, jet - y0 - 0.36f), b = rr[tiers - 1] * 0.7f;
            w.fall(0.5f, y0 + 0.34f, 0.5f, b, y0 + 0.09f, Math.min(1.2f, h * 0.6f), 8, 0.045f);
            w.spout(0.5f, y0 + 0.34f, 0.5f, h * 0.7f, 0.07f);
        } else {
            float base = style.equals("round_basin") ? 0.95f : 0.68f;
            m.lathe(SOLID, u, new float[][]{{0.34f, 0.2f}, {0.32f, 0.5f}, {0.2f, base - 0.16f}, {0.26f, base - 0.08f}, {0.26f, base}, {0.09f, base + 0.02f}, {0.07f, base + 0.09f}}, 16, t, -1, 0);
            switch (style) {
                case "vertical_jet" -> {
                    w.spout(0.5f, base + 0.05f, 0.5f, jet - base, 0.13f);
                    int k = Math.max(6, Math.round(r * 3));
                    for (int i = 0; i < k; i++) {
                        double a = Math.PI * 2 * i / k;
                        float x = 0.5f + (float) Math.cos(a) * r * 0.58f, z = 0.5f + (float) Math.sin(a) * r * 0.58f;
                        nozzle(m, x, z, water);
                        w.spout(x, water + 0.08f, z, Math.max(0.5f, (jet - base) * 0.42f), 0.05f);
                    }
                }
                case "parabola" -> {
                    // 테 안쪽을 따라 놓인 노즐에서 가운데로 넘어가는 포물선
                    int k = Math.max(8, Math.round(r * 4));
                    for (int i = 0; i < k; i++) {
                        double a = Math.PI * 2 * i / k;
                        float c = (float) Math.cos(a), s = (float) Math.sin(a), far = r - 0.55f;
                        nozzle(m, 0.5f + c * far, 0.5f + s * far, water);
                        w.arc(0.5f + c * far, water + 0.08f, 0.5f + s * far, 0.5f + c * 0.32f, base * 0.9f, 0.5f + s * 0.32f, jet, 0.045f);
                    }
                    w.spout(0.5f, base + 0.05f, 0.5f, Math.max(0.5f, (jet - base) * 0.6f), 0.08f);
                }
                default -> {
                    w.spout(0.5f, base + 0.05f, 0.5f, jet - base, 0.08f);
                    w.fall(0.5f, base + 0.05f, 0.5f, r * 0.6f, water, (jet - base) * 0.72f, Math.max(8, Math.round(r * 4)), 0.05f);
                }
            }
        }
        if (glow > 0) {
            int k = Math.max(6, Math.round(r * 3));
            for (int i = 0; i < k; i++) {
                double a = Math.PI * 2 * (i + 0.5) / k;
                float x = 0.5f + (float) Math.cos(a) * (r - 0.5f), z = 0.5f + (float) Math.sin(a) * (r - 0.5f);
                long q = DecorMesh.anim(DecorMesh.STEADY, 1, false, i);
                m.rod(SOLID, "mat/white", x, 0.3f, z, x, 0.4f, z, 0.08f, 0.08f, 8, DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.4f)), q, true);
                m.glow(x, water + 0.05f, z, 0.55f, rgb, glow * 0.45f, q);
            }
            m.glow(0.5f, water + jet * 0.35f, 0.5f, jet * 0.45f + 0.5f, rgb, glow * 0.22f, DecorMesh.GLOWING);
        }
    }

    private static void nozzle(DecorMesh m, float x, float z, float y) {
        m.rod(SOLID, "mat/brass", x, y - 0.1f, z, x, y + 0.09f, z, 0.06f, 0.035f, 8, -1, 0, true);
    }

    private static void surface(DecorMesh m, Frame u, float r, float y, boolean ice, float glow, int rgb, int n) {
        if (ice) m.lathe(SOLID, u, new float[][]{{r, y}, {0, y}}, n, "mat/ice", -1, 0);
        else m.lathe(GLASS, u, new float[][]{{r, y}, {r * 0.5f, y}, {0, y}}, n, "mat/white", glow > 0 ? 0xB0000000 | DecorVisuals.mix(0x5E8FC0, rgb, 0.35f * glow) : 0xB04F86B8, DecorMesh.anim(DecorMesh.STREAM, 2, false, 3));
    }

    /** 물줄기: 흐르는 반투명 대롱. 조명을 켜면 그 색으로 빛나고, 얼리면 멈춘 얼음 기둥이 된다. */
    private record Water(DecorMesh m, boolean ice, float glow, int rgb, int flow) {
        private long anim(int i) {
            return ice ? 0 : DecorMesh.anim(DecorMesh.STREAM, Math.max(1, flow + 1), false, i);
        }

        private int layer() {
            return ice ? SOLID : GLASS;
        }

        private String tex() {
            return ice ? "mat/clear_ice" : "mat/white";
        }

        private int color() {
            return ice ? 0xFFFFFFFF : glow > 0 ? 0xA8000000 | DecorVisuals.mix(0xDDF0FF, rgb, 0.45f * glow) : 0x9CDDEEFA;
        }

        private float size(float r) {
            return r * (0.4f + flow * 0.1f);
        }

        private boolean off() {
            return flow == 0 && !ice;
        }

        /** 곧게 솟았다가 부서져 내리는 줄기. */
        void spout(float x, float y, float z, float h, float r) {
            if (off()) return;
            r = size(r);
            int n = Math.max(4, Math.round(h * 3));
            for (int i = 0; i < n; i++) {
                float a = i / (float) n, b = (i + 1f) / n;
                m.rod(layer(), tex(), x, y + h * a, z, x, y + h * b, z, r * (1 + a * 0.5f), i == n - 1 ? r * 0.2f : r * (1 + b * 0.5f), 7, color(), anim(63 - i % 60), ice);
            }
            // 꼭대기에서 되떨어지는 물
            for (int k = 0; k < 6; k++) {
                double t = Math.PI * 2 * k / 6;
                float d = r * 2.2f + h * 0.05f;
                path(x, y + h * 0.93f, z, x + (float) Math.cos(t) * d, y + h * 0.35f, z + (float) Math.sin(t) * d, y + h * 1.0f, r * 0.42f, 5, k * 7);
            }
        }

        /** 가운데에서 둥글게 퍼지는 포물선들. */
        void fall(float x, float y, float z, float reach, float to, float up, int count, float r) {
            for (int i = 0; i < count; i++) {
                double a = Math.PI * 2 * i / count;
                arc(x, y, z, x + (float) Math.cos(a) * reach, to, z + (float) Math.sin(a) * reach, y + up, r);
            }
        }

        void arc(float ax, float ay, float az, float bx, float by, float bz, float peak, float r) {
            if (!off()) path(ax, ay, az, bx, by, bz, Math.max(peak, Math.max(ay, by) + 0.1f), size(r), Math.max(8, Math.round((peak - Math.min(ay, by)) * 4)), 0);
        }

        /** 꼭대기 높이가 peak 인 던진 물체의 길. */
        private void path(float ax, float ay, float az, float bx, float by, float bz, float peak, float r, int n, int seed) {
            double t1 = Math.sqrt(peak - ay), t2 = Math.sqrt(peak - by), all = t1 + t2;
            float px = ax, py = ay, pz = az;
            for (int i = 1; i <= n; i++) {
                double t = all * i / n, q = i / (double) n;
                float x = (float) (ax + (bx - ax) * q), y = (float) (peak - (t - t1) * (t - t1)), z = (float) (az + (bz - az) * q);
                m.rod(layer(), tex(), px, py, pz, x, y, z, r * (float) (1 + 0.5 * (i - 1) / n), r * (float) (1 + 0.5 * q), 5, color(), anim(i + seed), false);
                px = x;
                py = y;
                pz = z;
            }
        }

        /** 윗수반 테에서 아래로 떨어지는 둥근 물막. */
        void curtain(Frame u, float r0, float y0, float r1, float y1) {
            if (off()) return;
            int n = 6, sides = 32;
            float[][] p = new float[n + 1][];
            for (int i = 0; i <= n; i++) {
                float t = i / (float) n;
                p[n - i] = new float[]{r0 + (r1 - r0) * (float) Math.sqrt(t), y0 + 0.02f - (y0 - y1 + 0.02f) * t * t};
            }
            for (int k = 0; k < n; k++) {
                float[][] seg = {p[k], p[k + 1]};
                int c = color();
                m.lathe(layer(), u, seg, sides, tex(), ice ? c : c & 0xFFFFFF | (int) ((c >>> 24) * (0.35f + 0.09f * flow)) << 24, anim(n - k));
            }
            if (ice) for (int i = 0; i < 24; i++) {
                double a = Math.PI * 2 * i / 24;
                m.gem(SOLID, "mat/clear_ice", 0.5f + (float) Math.cos(a) * (r0 + 0.03f), y0 + 0.02f, 0.5f + (float) Math.sin(a) * (r0 + 0.03f), 0.05f, Math.min(y0 - y1, 0.35f + (i * 7 % 5) * 0.12f), 0.15f, -1, 0);
            }
        }
    }

    // ------------------------------------------------------------------ 거울

    private static void mirror(DecorEntity be, DecorMesh m, BlockState s) {
        float w = be.number("Width"), h = be.number("Height");
        String shape = be.string("Outline"), frame = be.string("Frame");
        boolean rect = shape.equals("rect"), jl = be.flag("JoinLeft") && rect, jr = be.flag("JoinRight") && rect, none = frame.equals("none");
        Frame f = Frame.block(DecorBlock.facing(s)).at(0.5f - w / 2, 0.5f - h / 2, 0);
        float t = none ? 0.02f : 0.07f + 0.012f * Math.min(w, h);
        long a = DecorMesh.anim(DecorMesh.MIRROR, 1, false, be.number("Shine"));
        int c = be.string("Glass").equals("smoke") ? 0xFF6E655E : 0xFFF2F6FA;
        // 테두리 곡선 (오른쪽 아래에서 반시계)
        List<float[]> edge = new ArrayList<>();
        if (shape.equals("oval")) for (int i = 0; i <= 48; i++) edge.add(new float[]{w / 2 + (float) Math.cos(Math.PI * 2 * i / 48) * w / 2, h / 2 + (float) Math.sin(Math.PI * 2 * i / 48) * h / 2});
        else if (shape.equals("arch")) {
            float rise = Math.min(w / 2, h * 0.7f);
            edge.add(new float[]{w, 0});
            edge.addAll(List.of(arch("round", w / 2, h - rise, w / 2, rise, 24)));
            edge.add(new float[]{0, 0});
            edge.add(new float[]{w, 0});
        }
        java.util.function.DoubleUnaryOperator half = y -> {
            if (shape.equals("oval")) return w / 2 * Math.sqrt(Math.max(0, 1 - Math.pow(y / h * 2 - 1, 2)));
            float rise = Math.min(w / 2, h * 0.7f);
            return shape.equals("arch") && y > h - rise ? w / 2 * Math.sqrt(Math.max(0, 1 - Math.pow((y - h + rise) / rise, 2))) : w / 2;
        };
        // 유리: 하이라이트가 매끄럽게 흐르도록 1/4칸 격자
        int ny = Math.round(h * (rect ? 3 : 8)), nx = Math.round(w * 3);
        for (int y = 0; y < ny; y++) {
            float y0 = h * y / ny, y1 = h * (y + 1) / ny;
            double h0 = half.applyAsDouble(y0), h1 = half.applyAsDouble(y1);
            for (int x = 0; x < nx; x++) {
                float u0 = 2f * x / nx - 1, u1 = 2f * (x + 1) / nx - 1;
                m.face(SOLID, f, "mat/white", c, a, w / 2 + (float) h0 * u0, y0, 0.07f, w / 2 + (float) h0 * u1, y0, 0.07f, w / 2 + (float) h1 * u1, y1, 0.07f, w / 2 + (float) h1 * u0, y1, 0.07f);
            }
        }
        String tex = switch (frame) { case "metal" -> "mat/chrome"; case "black" -> "mat/black"; case "deco" -> "mat/brass"; default -> "mat/gold"; };
        if (none) {
            // 무테: 옆면과 비스듬히 깎은 밝은 가장자리
            if (rect) {
                if (!jl) m.block(f, "mat/crystal", 0, 0, 0, 0.03f, h, 0.075f, 0xFFDDE8EE, 0);
                if (!jr) m.block(f, "mat/crystal", w - 0.03f, 0, 0, w, h, 0.075f, 0xFFDDE8EE, 0);
                m.block(f, "mat/crystal", 0.03f, 0, 0, w - 0.03f, 0.03f, 0.075f, 0xFFDDE8EE, 0);
                m.block(f, "mat/crystal", 0.03f, h - 0.03f, 0, w - 0.03f, h, 0.075f, 0xFFDDE8EE, 0);
            } else m.band(SOLID, f, "mat/crystal", inset(edge, w, h, 0.03f), edge.toArray(float[][]::new), 0, 0.075f, 0xFFDDE8EE, 0);
            return;
        }
        if (!rect) {
            m.band(SOLID, f, tex, inset(edge, w, h, t), edge.toArray(float[][]::new), 0, 0.13f, -1, 0);
            m.band(SOLID, f, tex, inset(edge, w, h, t * 1.35f), inset(edge, w, h, t * 0.95f), 0, 0.1f, -1, 0);
        } else {
            float x0 = jl ? 0 : t, x1 = jr ? w : w - t;
            for (int k = 0; k < 2; k++) {
                float d = k == 0 ? 0 : t, e = k == 0 ? t : t * 1.4f, z = k == 0 ? 0.13f : 0.1f;
                m.block(f, tex, jl ? 0 : d, d, 0, jr ? w : w - d, e, z, -1, 0);
                m.block(f, tex, jl ? 0 : d, h - e, 0, jr ? w : w - d, h - d, z, -1, 0);
                if (!jl) m.block(f, tex, d, e, 0, e, h - e, z, -1, 0);
                if (!jr) m.block(f, tex, w - e, e, 0, w - d, h - e, z, -1, 0);
            }
            if (frame.equals("deco")) for (int sx = 0; sx < 2; sx++) for (int sy = 0; sy < 2; sy++) {
                // 아르데코: 이어지지 않는 모서리마다 계단식 부채
                if (sx == 0 ? jl : jr) continue;
                for (int k = 0; k < 3; k++) {
                    float q = 0.16f + 0.1f * k, z = 0.17f - k * 0.02f, ax = sx == 0 ? 0 : w - q, ay = sy == 0 ? 0 : h - q * 0.6f;
                    m.block(f, k == 1 ? "mat/black" : tex, ax, ay, 0, ax + q, ay + q * 0.6f, z, -1, 0);
                }
            }
        }
        if (frame.equals("gold")) {
            // 고전풍 관머리 장식
            Frame g = f.at(w / 2, h - t * 0.4f, 0.1f);
            float q = 0.13f + 0.03f * Math.min(w, h);
            m.star(SOLID, g, tex, 8, q, q * 0.6f, 0.07f, 0, -1, 0);
            for (int k = -1; k <= 1; k += 2) for (int i = 1; i <= 3; i++) m.lathe(SOLID, g.at(k * q * (0.75f + 0.62f * i), -i * i * 0.008f, 0), new float[][]{{q * (0.42f - i * 0.08f), 0}, {q * (0.3f - i * 0.06f), 0.055f}, {0, 0.06f}}, 10, tex, -1, 0);
        }
    }

    private static float[][] inset(List<float[]> e, float w, float h, float d) {
        float[][] p = new float[e.size()][];
        for (int i = 0; i < p.length; i++) {
            float[] q = e.get(i);
            p[i] = new float[]{w / 2 + (q[0] - w / 2) * (1 - 2 * d / w), h / 2 + (q[1] - h / 2) * (1 - 2 * d / h)};
        }
        return p;
    }

    // ------------------------------------------------------------------ 조각상

    private record Shape(String[] tex, float w, float d, float[] quads) {}

    private static final Map<String, Shape> SHAPES = new HashMap<>();

    static void forgetShapes() {
        SHAPES.clear();
    }

    private static Shape shape(String kind) {
        return SHAPES.computeIfAbsent(kind, k -> {
            try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(ModReg.id("decor_shapes/" + k + ".json"))) {
                JsonObject o = JsonParser.parseReader(in).getAsJsonObject();
                JsonArray t = o.getAsJsonArray("tex"), s = o.getAsJsonArray("size"), q = o.getAsJsonArray("quads");
                String[] tex = new String[t.size()];
                for (int i = 0; i < tex.length; i++) tex[i] = t.get(i).getAsString();
                float[] v = new float[q.size()];
                for (int i = 0; i < v.length; i++) v[i] = q.get(i).getAsFloat();
                return new Shape(tex, s.get(0).getAsFloat(), s.get(2).getAsFloat(), v);
            } catch (java.io.IOException | RuntimeException e) {
                NewYearCountdown.LOGGER.error("[꾸미기] 조각상 모양을 읽지 못했습니다: {}", k, e);
                return new Shape(new String[]{"$m"}, 1, 1, new float[0]);
            }
        });
    }

    private static String material(String name) {
        return switch (name) {
            case "silver" -> "mat/silver";
            case "bronze" -> "mat/bronze";
            case "oxidized_bronze" -> "mat/oxidized_bronze";
            case "white_marble" -> "wall/ivory_marble";
            case "black_marble" -> "wall/black_marble";
            case "limestone" -> "wall/limestone";
            case "ice" -> "mat/clear_ice";
            case "walnut" -> "wall/walnut_panel";
            case "brass" -> "mat/brass";
            case "black" -> "mat/black";
            default -> "mat/gold";
        };
    }

    /** 꺼진 등불의 유리. */
    private static final int DARK = 0xFF6A6459;

    private static void statue(DecorEntity be, DecorMesh m, BlockState s) {
        Shape q = shape(be.string("Kind"));
        float h = be.number("Tall") / 2f, p = (float) DecorFill.pedestal(be.data());
        String body = material(be.string("Material")), accent = be.string("Accent").equals("same") ? body : material(be.string("Accent"));
        double turn = Integer.parseInt(DecorBlock.get(s, "turn")) * Math.PI / 8;
        boolean flip = DecorBlock.get(s, "flip").equals("true");
        Frame b = Frame.block(DecorBlock.facing(s)).at(0.5f, 0, 0.5f).yaw(-turn), f = b.at(0, p, 0);
        m.range = Math.max(160, h * 40);
        // 옆 칸의 빛을 받게: 큰 조각상의 밑동이 채움 칸 속이어도 어두워지지 않는다
        double[] lamp = DecorFill.lantern(be.string("Kind"));
        float shine = lamp == null ? 0 : be.number("LanternGlow") / 100f;
        int warm = be.color("LanternColor"), pane = shine > 0 ? DecorVisuals.argb(DecorVisuals.mix(warm, 0xFFFFFF, 0.15f + 0.4f * shine)) : DARK;
        if (shine > 0) {
            float x = (float) lamp[0] * h * (flip ? -1 : 1), y = (float) lamp[1] * h, z = (float) lamp[2] * h;
            m.glow(f.px(x, y, z), f.py(x, y, z), f.pz(x, y, z), 0.16f * h, warm, shine * 0.75f, DecorMesh.GLOWING);
            m.glow(f.px(x, y, z), f.py(x, y, z), f.pz(x, y, z), 0.42f * h, warm, shine * 0.26f, DecorMesh.GLOWING);
        }
        float[] v = q.quads, c = new float[12];
        for (int i = 0; i + 21 <= v.length; i += 21) {
            for (int k = 0; k < 4; k++) {
                int j = flip ? 3 - k : k;
                c[k * 3] = v[i + 1 + j * 3] * h * (flip ? -1 : 1);
                c[k * 3 + 1] = v[i + 2 + j * 3] * h;
                c[k * 3 + 2] = v[i + 3 + j * 3] * h;
            }
            String t = q.tex[(int) v[i]];
            if (t.equals("$l")) m.face(SOLID, f, "mat/white", pane, pane == DARK ? 0 : DecorMesh.GLOWING, c);
            else m.face(SOLID, f, t.equals("$a") ? accent : body, -1, 0, c);
        }
        float glow = be.number("Glow") / 100f;
        int rgb = be.color("GlowColor");
        if (p <= 0) {
            if (glow > 0) m.glow(0.5f, 0.12f, 0.5f, 0.6f + h * 0.3f, rgb, glow * 0.4f, DecorMesh.GLOWING);
            return;
        }
        // 받침대: 굽 → 몸 → 갓돌
        String base = material(be.string("Base"));
        float x = q.w * h * 0.5f, z = q.d * h * 0.5f, wide = Math.min(x, z * 1.4f + 0.2f) + 0.06f, deep = z + 0.06f, o = Math.min(0.1f, p * 0.3f);
        m.block(b, base, -wide - o, 0, -deep - o, wide + o, p * 0.24f, deep + o, -1, 0);
        m.block(b, base, -wide, p * 0.24f, -deep, wide, p * 0.8f, deep, -1, 0);
        m.block(b, base, -wide - o * 0.7f, p * 0.8f, -deep - o * 0.7f, wide + o * 0.7f, p, deep + o * 0.7f, -1, 0);
        float g = p * 0.045f;
        for (float y : new float[]{p * 0.24f, p * 0.8f - g}) m.block(b, "mat/gold", -wide - o * 0.25f, y, -deep - o * 0.25f, wide + o * 0.25f, y + g, deep + o * 0.25f, -1, 0);
        String words = be.string("Engraving").strip();
        if (!words.isEmpty()) {
            // 받침 앞면에 새긴 글자: 어두운 그늘 위에 금색. 받침 몸통(갓돌과 굽 사이)에 맞춘다
            Frame q0 = b.at(0, p * 0.52f, deep);
            float size = p * 0.4f, max = wide * 1.7f;
            DecorVisuals.paint(m, q0, words, size * 0.035f, -size * 0.035f, size, max, 0.004f, 0xFF2A1C08, 0);
            DecorVisuals.paint(m, q0, words, 0, 0, size, max, 0.009f, 0xFFF0C25A, 0);
        }
        if (glow > 0) {
            int lit = DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.4f));
            for (int i = 0; i < 4; i++) {
                float cx = (i % 2 == 0 ? -1 : 1) * (wide + o * 0.3f), cz = (i < 2 ? -1 : 1) * (deep + o * 0.3f);
                m.block(b.at(cx, p, cz), "mat/white", -0.05f, 0, -0.05f, 0.05f, 0.035f, 0.05f, lit, DecorMesh.GLOWING);
                Frame l = b.at(cx, p + 0.1f, cz);
                m.glow(l.ox(), l.oy(), l.oz(), 0.4f + h * 0.08f, rgb, glow * 0.6f, DecorMesh.GLOWING);
            }
            m.glow(b.ox(), p + h * 0.4f, b.oz(), h * 0.75f, rgb, glow * 0.16f, DecorMesh.GLOWING);
        }
    }
}
