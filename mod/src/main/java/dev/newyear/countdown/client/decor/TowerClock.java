package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.client.ClientCountdown;
import dev.newyear.countdown.decor.DecorBlock;
import dev.newyear.countdown.decor.DecorEntity;
import dev.newyear.countdown.decor.DecorField;
import dev.newyear.countdown.decor.NeonText;
import java.time.Instant;
import java.time.ZonedDateTime;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 벽에 붙는 큰 시계. 현실 시각을 서버 시계(ClientCountdown)와 서버 시간대로 가리킨다: 바늘 각도는 네트워크로 오지 않고 여기서 매 프레임 잰다.
 * 판·숫자·눈금·틀은 한 번 만들어 두고, 바늘과 파동만 행렬로 움직인다.
 */
final class TowerClock {
    private static final int SOLID = DecorMesh.SOLID;
    private static final long KEEP = DecorMesh.anim(DecorMesh.KEEP, 1, false, 0);
    private static final String[] ROMAN = {"XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI"};
    static final int PULSE = 300, TICKS = 60, NUMBER = 10, WAVE = 3, WORDS = 60;

    private final DecorEntity be;
    private final DecorMesh m;
    private final Frame f;
    private final float r, front, back;
    private final String style, metal;
    private final double left;
    private final int face, numeral, tick, hand, second;
    private final boolean event;

    private TowerClock(DecorEntity be, DecorMesh m, BlockState s) {
        this.be = be;
        this.m = m;
        r = be.number("Size") / 2f;
        front = be.number("Depth") / 16f;
        f = Frame.block(DecorBlock.facing(s)).at(0.5f, 0.5f, 0);
        style = be.string("Style");
        metal = metal(be.string("Frame"));
        back = be.number("Backlight") / 100f;
        event = be.flag("Event");
        left = event ? left(be) : 1e9;
        boolean astro = style.equals("astro");
        // 천문시계는 손대지 않은 색을 남색과 금색으로 본다
        face = color("FaceColor", astro ? 0x14204A : -1);
        numeral = color("NumeralColor", astro ? 0xF2CE72 : -1);
        tick = color("TickColor", astro ? 0xE8C46A : -1);
        hand = color("HandColor", astro ? 0xFFD98A : -1);
        second = color("SecondColor", astro ? 0xFFF3D0 : -1);
    }

    private int color(String key, int instead) {
        DecorField d = be.def().field(key);
        return instead >= 0 && be.string(key).equals(d.def()) ? instead : be.color(key);
    }

    static String metal(String name) {
        return switch (name) {
            case "gold" -> "mat/gold";
            case "copper" -> "mat/copper";
            case "oxidized" -> "mat/oxidized";
            case "black" -> "mat/black_iron";
            case "silver" -> "mat/silver";
            default -> "mat/brass";
        };
    }

    private static double left(DecorEntity be) {
        return ClientLights.left(be.group());
    }

    /** 다시 만들 때만 바뀌는 열쇠: 켜진 눈금 수, 가운데 숫자, 축하 글자. */
    static String key(DecorEntity be) {
        double t = be.flag("Event") ? left(be) : 1e9;
        if (t > TICKS || t <= -WORDS) return "clock";
        if (t > 0) return "t" + (int) Math.ceil(t);
        return t > -WAVE ? "wave" : "year" + DecorBoards.year();
    }

    static void build(DecorEntity be, DecorMesh m, BlockState s) {
        new TowerClock(be, m, s).build();
    }

    // ------------------------------------------------------------------

    private long lit(float glow) {
        return glow > 0 ? KEEP : 0;
    }

    private void build() {
        m.range = Math.max(160, Math.min(288, r * 40));
        float z = front * 0.6f, rim = r * 0.1f + 0.05f, in = r - rim;
        // 몸통과 판
        m.lathe(SOLID, f, new float[][]{{r - 0.02f, 0}, {r - 0.02f, front * 0.7f}}, 48, metal, -1, 0);
        int lit = DecorVisuals.mix(DecorVisuals.mix(0, face, 0.35f + 0.65f * back), DecorVisuals.mix(face, be.color("BackColor"), 0.55f), back * 0.6f);
        // 숫자를 세거나 축하 글자가 뜨는 동안에는 판을 밤빛으로 낮춰 멀리서도 글자만 또렷하게
        boolean night = left > 0 && left <= NUMBER || left <= -WAVE && left > -WORDS;
        m.lathe(SOLID, f, new float[][]{{in + 0.02f, z}, {0, z}}, 48, "mat/white", DecorVisuals.argb(night ? 0x141B33 : back > 0 ? lit : face), night ? KEEP : lit(back));
        frames(z, rim, in);
        boolean words = left <= -WAVE && left > -WORDS;
        if (style.equals("astro") && !night) sky(z, in);
        if (!words) numerals(z, in);
        ticks(z, in);
        if (back > 0) m.glowLine(f, -r * 0.35f, 0, r * 0.35f, 0, front + 0.05f, r * 1.25f, be.color("BackColor"), back * 0.16f, DecorMesh.GLOWING);
        if (words) words(z, in);
        else hands(z, in);
        if (left > 0 && left <= NUMBER) number(z);
        if (event) show(in);
    }

    /** 겹겹의 틀: 바깥 틀 → 눈금 안쪽 고리 → 숫자 안쪽 고리. */
    private void frames(float z, float rim, float in) {
        float h = front;
        m.lathe(SOLID, f, new float[][]{{r - 0.02f, 0}, {r, h * 0.35f}, {r, h * 0.75f}, {r - rim * 0.25f, h}, {r - rim * 0.6f, h}, {r - rim * 0.75f, h * 0.88f}, {in, h * 0.8f}, {in, z}}, 48, metal, -1, 0);
        int rings = be.number("Rings");
        float w = 0.018f * r + 0.015f;
        if (rings >= 2) ring(in * 0.845f, w, z, 0.03f + r * 0.006f);
        if (rings >= 3) ring(in * 0.52f, w * 0.8f, z, 0.03f + r * 0.004f);
    }

    private void ring(float radius, float w, float z, float h) {
        m.lathe(SOLID, f, new float[][]{{radius + w, z}, {radius + w * 0.6f, z + h}, {radius - w * 0.6f, z + h}, {radius - w, z}}, 48, metal, -1, 0);
    }

    // ------------------------------------------------------------------ 숫자와 눈금

    private void numerals(float z, float in) {
        float at = in * 0.68f, size = in * 0.24f;
        boolean night = left > 0 && left <= NUMBER;
        int c = DecorVisuals.argb(night ? 0x5A4A2C : numeral);
        long a = night ? KEEP : lit(back);
        for (int i = 0; i < 12; i++) {
            double t = Math.PI * 2 * i / 12;
            float x = (float) Math.sin(t) * at, y = (float) Math.cos(t) * at;
            switch (style) {
                case "arabic" -> text(f.at(x, y, z), String.valueOf(i == 0 ? 12 : i), size * 0.95f, size * 1.5f, size * 0.15f, c, a);
                case "modern_dial" -> {
                    // 두툼한 막대. 네 방향은 두 줄
                    Frame g = f.at(x, y, z).spin(-t);
                    float h = size * 0.62f, w = size * 0.13f;
                    if (i % 3 == 0) for (float dx : new float[]{-w * 1.1f, w * 1.1f}) m.prism(SOLID, g, "mat/white", new float[]{dx - w * 0.7f, -h, dx + w * 0.7f, -h, dx + w * 0.7f, h, dx - w * 0.7f, h}, 0, 0.07f + r * 0.008f, c, a, false);
                    else m.prism(SOLID, g, "mat/white", new float[]{-w * 0.7f, -h * 0.35f, w * 0.7f, -h * 0.35f, w, h, -w, h}, 0, 0.06f + r * 0.008f, c, a, false);
                }
                default -> roman(f.at(x, y, z).spin(-t), ROMAN[i], size * (style.equals("astro") ? 0.72f : 0.95f), c, a);
            }
        }
    }

    /** 로마 숫자: 굵은 획과 가는 획, 위아래 받침(세리프). 바닥이 시계 가운데를 본다. */
    private void roman(Frame g, String s, float h, int c, long a) {
        float total = 0, gap = h * 0.07f;
        for (char ch : s.toCharArray()) total += width(ch) * h + gap;
        float x = -(total - gap) / 2, y0 = -h / 2, y1 = h / 2, thick = h * 0.17f, thin = h * 0.075f, d = 0.045f + r * 0.006f, k = h * 0.075f;
        for (char ch : s.toCharArray()) {
            float w = width(ch) * h;
            switch (ch) {
                case 'I' -> {
                    m.bar(SOLID, g, "mat/white", x + w / 2, y0 + k, x + w / 2, y1 - k, thick, 0, d, c, a);
                    serif(g, x, x + w, y0, y1, k, d, c, a);
                }
                case 'V' -> {
                    m.bar(SOLID, g, "mat/white", x + thick * 0.6f, y1 - k, x + w / 2, y0, thick, 0, d, c, a);
                    m.bar(SOLID, g, "mat/white", x + w - thin, y1 - k, x + w / 2, y0, thin, 0, d * 0.93f, c, a);
                    m.block(g, "mat/white", x - thin * 0.3f, y1 - k, 0, x + thick * 1.35f, y1, d * 1.03f, c, a);
                    m.block(g, "mat/white", x + w - thin * 2.2f, y1 - k, 0, x + w + thin * 0.4f, y1, d * 1.03f, c, a);
                }
                default -> {
                    m.bar(SOLID, g, "mat/white", x + thick * 0.6f, y1 - k, x + w - thick * 0.6f, y0 + k, thick, 0, d, c, a);
                    m.bar(SOLID, g, "mat/white", x + w - thin, y1 - k, x + thin, y0 + k, thin, 0, d * 0.93f, c, a);
                    for (float y : new float[]{y0, y1 - k}) {
                        m.block(g, "mat/white", x - thin * 0.2f, y, 0, x + thick * 1.25f, y + k, d * 1.03f, c, a);
                        m.block(g, "mat/white", x + w - thick * 1.25f, y, 0, x + w + thin * 0.2f, y + k, d * 1.03f, c, a);
                    }
                }
            }
            x += w + gap;
        }
    }

    private void serif(Frame g, float x0, float x1, float y0, float y1, float k, float d, int c, long a) {
        m.block(g, "mat/white", x0, y0, 0, x1, y0 + k, d * 1.03f, c, a);
        m.block(g, "mat/white", x0, y1 - k, 0, x1, y1, d * 1.03f, c, a);
    }

    private static float width(char c) {
        return c == 'I' ? 0.27f : 0.62f;
    }

    /** 획으로 쓴 글자를 네모 막대로: (0,0) 이 가운데. */
    private void text(Frame g, String s, float h, float max, float w, int c, long a) {
        NeonText.Line l = NeonText.line(s, PixelFont::glyph);
        float k = Math.min(h, max / Math.max(0.1f, l.width())), x = -l.width() * k / 2;
        w *= k / h;
        int i = 0;
        for (NeonText.Stroke q : l.strokes()) {
            // 획 끝을 반 굵기만큼 늘여 모서리를 메우고, 겹치는 획은 높이를 조금 달리한다
            float ax = x + q.x0() * k, ay = (q.y0() - 0.5f) * k, bx = x + q.x1() * k, by = (q.y1() - 0.5f) * k, n = (float) Math.hypot(bx - ax, by - ay);
            if (n < 1e-4f) continue;
            float ex = (bx - ax) / n * w * 0.45f, ey = (by - ay) / n * w * 0.45f;
            m.bar(SOLID, g, "mat/white", ax - ex, ay - ey, bx + ex, by + ey, w, 0, 0.05f + r * 0.007f + (i++ % 5) * 0.0025f, c, a);
        }
    }

    private void ticks(float z, float in) {
        int on = left > 0 && left <= TICKS ? TICKS - (int) Math.ceil(left) + 1 : left <= 0 && left > -WORDS ? 60 : 0;
        for (int i = 0; i < 60; i++) {
            Frame g = f.spin(-Math.PI * 2 * i / 60).at(0, in * 0.925f, z);
            boolean big = i % 5 == 0, now = i < on;
            float h = in * (big ? 0.05f : 0.032f), w = in * (big ? 0.022f : 0.0085f) + 0.008f, d = 0.03f + r * 0.004f;
            int c = DecorVisuals.argb(now ? 0xFFE9A8 : tick);
            long a = now ? KEEP : lit(back);
            if (style.equals("astro") && big) m.star(SOLID, g, "mat/white", 4, h * 1.35f, h * 0.45f, d * 1.4f, 0, c, a);
            else if (style.equals("arabic") && !big) m.prism(SOLID, g, "mat/white", new float[]{0, -w * 1.7f, w * 1.7f, 0, 0, w * 1.7f, -w * 1.7f, 0}, 0, d, c, a, false);
            else m.prism(SOLID, g, "mat/white", new float[]{-w, -h, w, -h, w, h, -w, h}, 0, d, c, a, false);
            if (now) m.glow(g.px(0, 0, d + 0.05f), g.py(0, 0, d + 0.05f), g.pz(0, 0, d + 0.05f), 0.12f + in * 0.07f, 0xFFC94A, 0.75f, a);
        }
    }

    // ------------------------------------------------------------------ 천문시계의 하늘

    private void sky(float z, float in) {
        long a = lit(back);
        int gold = DecorVisuals.argb(numeral);
        for (float k : new float[]{0.44f, 0.32f, 0.2f}) m.lathe(SOLID, f, new float[][]{{in * k + 0.012f * r, z}, {in * k + 0.008f * r, z + 0.02f}, {in * k - 0.008f * r, z + 0.02f}, {in * k - 0.012f * r, z}}, 40, "mat/white", gold, a);
        // 별자리: 자리는 늘 같다
        float[][] stars = new float[26][];
        for (int i = 0; i < stars.length; i++) {
            double t = i * 2.39996, q = 0.13 + 0.4 * Math.sqrt((i * 0.618034) % 1);
            stars[i] = new float[]{(float) Math.sin(t) * in * (float) q, (float) Math.cos(t) * in * (float) q, in * (0.012f + 0.014f * ((i * 7 % 5) / 4f))};
            m.star(SOLID, f.at(stars[i][0], stars[i][1], z), "mat/white", i % 3 == 0 ? 5 : 4, stars[i][2] * 1.7f, stars[i][2] * 0.6f, 0.025f, i, DecorVisuals.argb(i % 4 == 0 ? 0xFFFFFF : 0xFFE6A8), back > 0 ? DecorMesh.anim(DecorMesh.TWINKLE, 2, false, i) : 0);
        }
        for (int i = 0; i < 25; i++) if (i % 6 < 3) m.bar(SOLID, f, "mat/white", stars[i][0], stars[i][1], stars[i + 1][0], stars[i + 1][1], 0.006f * r, z, z + 0.006f, 0xFF6E7FB8, a);
        // 달과 해
        moon(f.at(-in * 0.26f, in * 0.02f, z), in * 0.1f, a);
        Frame sun = f.at(in * 0.26f, in * 0.02f, z);
        m.star(SOLID, sun, "mat/white", 12, in * 0.115f, in * 0.07f, 0.035f, 0, gold, a);
        m.lathe(SOLID, sun, new float[][]{{in * 0.062f, 0.02f}, {in * 0.05f, 0.05f}, {0, 0.06f}}, 16, "mat/white", 0xFFFFE9A8, a);
    }

    private void moon(Frame g, float q, long a) {
        int n = 14;
        for (int i = 0; i < n; i++) {
            double t0 = -Math.PI / 2 + Math.PI * i / n, t1 = -Math.PI / 2 + Math.PI * (i + 1) / n;
            float x0 = -(float) Math.cos(t0) * q, y0 = (float) Math.sin(t0) * q, x1 = -(float) Math.cos(t1) * q, y1 = (float) Math.sin(t1) * q, k = 0.35f;
            m.face(SOLID, g, "mat/white", 0xFFF4F0DC, a, x0 * k, y0, 0.035f, x1 * k, y1, 0.035f, x1, y1, 0.03f, x0, y0, 0.03f);
            m.face(SOLID, g, "mat/white", 0xFFCFC8A8, a, x0, y0, 0.03f, x1, y1, 0.03f, x1, y1, 0, x0, y0, 0);
        }
    }

    // ------------------------------------------------------------------ 바늘

    private void hands(float z, float in) {
        // 10초 전부터 바늘은 어두워지고 숫자가 주인공이 된다
        float dim = left > 0 && left <= NUMBER ? 0.22f : left <= 0 && left > -WAVE ? 0.5f : 1;
        long a = lit(back);
        int c = dim < 0.3f ? 0xFF2A2F45 : DecorMesh.dark(DecorVisuals.argb(hand), dim), s = DecorMesh.dark(DecorVisuals.argb(second), dim);
        float base = z + 0.09f + r * 0.012f, step = 0.03f + r * 0.004f;
        boolean smooth = be.flag("Smooth");
        DecorMesh hour = move(base, () -> angle(12 * 3600, false)), minute = move(base + step, () -> angle(3600, false));
        Frame w = Frame.WORLD;
        float d = step * 0.7f, u = in;
        switch (style) {
            case "arabic" -> {
                blade(hour, u * 0.47f, u * 0.05f, d, c, a);
                blade(minute, u * 0.76f, u * 0.036f, d, c, a);
            }
            case "modern_dial" -> {
                hour.prism(SOLID, w, "mat/white", new float[]{-u * 0.032f, -u * 0.1f, u * 0.032f, -u * 0.1f, u * 0.032f, u * 0.48f, -u * 0.032f, u * 0.48f}, 0, d, c, a, false);
                minute.prism(SOLID, w, "mat/white", new float[]{-u * 0.022f, -u * 0.13f, u * 0.022f, -u * 0.13f, u * 0.022f, u * 0.79f, -u * 0.022f, u * 0.79f}, 0, d, c, a, false);
            }
            case "astro" -> {
                hour.bar(SOLID, w, "mat/white", 0, -u * 0.12f, 0, u * 0.36f, u * 0.03f, 0, d, c, a);
                hour.star(SOLID, w.at(0, u * 0.42f, d * 0.4f), "mat/white", 8, u * 0.09f, u * 0.045f, d, 0, c, a);
                hour.star(SOLID, w.at(0, -u * 0.13f, d * 0.4f), "mat/white", 4, u * 0.05f, u * 0.02f, d, 0, c, a);
                minute.bar(SOLID, w, "mat/white", 0, -u * 0.14f, 0, u * 0.68f, u * 0.02f, 0, d, c, a);
                minute.star(SOLID, w.at(0, u * 0.72f, d * 0.4f), "mat/white", 5, u * 0.065f, u * 0.027f, d, 0, c, a);
                minute.lathe(SOLID, w.at(0, u * 0.3f, 0), new float[][]{{u * 0.045f, 0}, {u * 0.045f, d}, {u * 0.024f, d}, {u * 0.024f, 0}}, 16, "mat/white", c, a);
            }
            default -> {
                spade(hour, u * 0.48f, u * 0.028f, u * 0.075f, d, c, a);
                spade(minute, u * 0.78f, u * 0.02f, u * 0.05f, d, c, a);
            }
        }
        if (be.flag("Second")) {
            DecorMesh q = move(base + step * 2, () -> angle(60, !smooth));
            q.prism(SOLID, w, "mat/white", new float[]{-u * 0.009f, -u * 0.2f, u * 0.009f, -u * 0.2f, u * 0.0035f, u * 0.84f, -u * 0.0035f, u * 0.84f}, 0, d * 0.6f, s, a, false);
            q.lathe(SOLID, w.at(0, -u * 0.17f, 0), new float[][]{{u * 0.034f, 0}, {u * 0.034f, d * 0.7f}, {0, d * 0.7f}}, 14, "mat/white", s, a);
        }
        // 가운데 축: 바늘을 꿰는 봉과 둥근 마개
        float top = base + step * 3;
        m.lathe(SOLID, f, new float[][]{{in * 0.085f, z}, {in * 0.075f, z + 0.05f}, {in * 0.034f, z + 0.06f}, {in * 0.034f, top}, {in * 0.05f, top}, {in * 0.045f, top + in * 0.02f}, {in * 0.02f, top + in * 0.035f}, {0, top + in * 0.038f}}, 20, metal, -1, 0);
    }

    private interface Angle {
        double now();
    }

    /** 시계판에 놓여 가운데를 축으로 도는 부분. */
    private DecorMesh move(float z, Angle angle) {
        org.joml.Matrix4f at = f.at(0, 0, z).matrix();
        return m.part(r, (q, look) -> {
            q.mul(at).rotateZ((float) -angle.now());
            return true;
        });
    }

    /** period 초에 한 바퀴 도는 바늘의 각도 (12시에서 시계 방향). tick 이면 1초마다 톡 넘어간다. */
    private static double angle(int period, boolean tick) {
        ZonedDateTime t = Instant.ofEpochMilli(ClientCountdown.now()).atZone(ClientCountdown.zone());
        double s = t.toLocalTime().toNanoOfDay() / 1e9;
        if (tick) {
            double w = s - Math.floor(s);
            s = Math.floor(s) - (w < 0.09 ? 1 - w / 0.09 : 0);
        }
        return Math.PI * 2 * (s % period) / period;
    }

    private void blade(DecorMesh h, float len, float w, float d, int c, long a) {
        // 가운데 능선이 솟은 칼 모양
        float[][] p = {{0, -len * 0.24f}, {w * 0.55f, -len * 0.2f}, {w * 0.4f, 0}, {w, len * 0.62f}, {0, len}};
        for (int i = 0; i + 1 < p.length; i++) for (int k = -1; k <= 1; k += 2) {
            float x0 = p[i][0] * k, y0 = p[i][1], x1 = p[i + 1][0] * k, y1 = p[i + 1][1];
            if (k > 0) h.face(SOLID, Frame.WORLD, "mat/white", c, a, 0, y0, d, x0, y0, d * 0.4f, x1, y1, d * 0.4f, 0, y1, d);
            else h.face(SOLID, Frame.WORLD, "mat/white", a == 0 ? c : DecorMesh.dark(c, 0.8f), a, 0, y0, d, 0, y1, d, x1, y1, d * 0.4f, x0, y0, d * 0.4f);
            h.face(SOLID, Frame.WORLD, "mat/white", DecorMesh.dark(c, 0.7f), a, x0, y0, 0, x1, y1, 0, x1, y1, d * 0.4f, x0, y0, d * 0.4f);
        }
    }

    private void spade(DecorMesh h, float len, float w, float q, float d, int c, long a) {
        Frame o = Frame.WORLD;
        h.prism(SOLID, o, "mat/white", new float[]{-w, -len * 0.22f, w, -len * 0.22f, w * 0.62f, len * 0.68f, -w * 0.62f, len * 0.68f}, 0, d, c, a, false);
        h.lathe(SOLID, o.at(0, -len * 0.25f, 0), new float[][]{{w * 1.7f, 0}, {w * 1.7f, d}, {0, d}}, 14, "mat/white", c, a);
        // 스페이드: 두 볼과 뾰족한 끝
        h.prism(SOLID, o, "mat/white", new float[]{0, len * 0.64f, q * 0.8f, len * 0.7f, q, len * 0.77f, q * 0.62f, len * 0.86f, 0, len, -q * 0.62f, len * 0.86f, -q, len * 0.77f, -q * 0.8f, len * 0.7f}, 0, d * 1.05f, c, a, false);
    }

    // ------------------------------------------------------------------ 연출

    /** 10 → 1. */
    private void number(float z) {
        int n = (int) Math.ceil(left);
        String s = String.valueOf(n);
        NeonText.Line l = NeonText.line(s, PixelFont::glyph);
        float h = Math.min(r * 1.05f, r * 1.2f / Math.max(0.5f, l.width())), w = h * 0.13f, y = z + 0.2f + r * 0.03f;
        Frame g = f.at(-l.width() * h / 2, -h / 2, 0);
        long a = KEEP;
        for (NeonText.Stroke q : l.strokes()) {
            m.tube(g, q.x0() * h, q.y0() * h, q.x1() * h, q.y1() * h, y, w / 2, 0xFFFFF2C4, a);
            m.glowLine(g, q.x0() * h, q.y0() * h, q.x1() * h, q.y1() * h, y - w * 0.3f, w * 2.2f, 0xFFB838, 0.55f, a);
        }
    }

    /** 목표 연도와 축하 글자. 작은 시계는 연도만. */
    private void words(float z, float in) {
        String year = String.valueOf(DecorBoards.year());
        float d = z + 0.12f;
        boolean small = r < 2.5f;
        line(year, 0, small ? 0 : -in * 0.02f, in * (small ? 0.62f : 0.5f), in * 1.42f, d, 0xFFD76A);
        if (small) return;
        line("HAPPY", 0, in * 0.5f, in * 0.2f, in * 1.0f, d, 0xFFF4DC);
        line("NEW YEAR", 0, -in * 0.5f, in * 0.2f, in * 1.1f, d, 0xFFF4DC);
    }

    private void line(String s, float x, float y, float h, float max, float z, int rgb) {
        NeonText.Line l = NeonText.line(s, PixelFont::glyph);
        float k = Math.min(h, max / l.width()), t = k * 0.055f + 0.012f;
        Frame g = f.at(x - l.width() * k / 2, y - k / 2, 0);
        for (NeonText.Stroke q : l.strokes()) {
            long a = KEEP;
            m.tube(g, q.x0() * k, q.y0() * k, q.x1() * k, q.y1() * k, z, t, DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.35f)), a);
            m.glowLine(g, q.x0() * k, q.y0() * k, q.x1() * k, q.y1() * k, z - t * 0.4f, t * 3 + k * 0.1f, rgb, 0.5f, a);
        }
    }

    /** 300초 전부터 맥동하는 금빛 테두리와, 목표 시각의 둥근 파동. 모양은 늘 만들어 두고 때가 되면 켠다. */
    private void show(float in) {
        int n = 48;
        org.joml.Matrix4f at = f.at(0, 0, front + 0.06f).matrix();
        DecorEntity e = be;
        DecorMesh rim = m.part(r * 1.2f, (q, look) -> {
            double t = left(e);
            if (t > PULSE || t <= -WORDS) return false;
            double ramp = t > 0 ? Math.min(1, (PULSE - t) / 60) : 1, calm = ClientLights.effects() == 2 ? 0.45 : ClientLights.effects() == 1 ? 0.15 : 0;
            look.dim = (float) (ramp * (1 - calm + calm * Math.cos((PULSE - t) * (t > TICKS ? 1.6 : Math.PI * 2))) * Math.min(1, (WORDS + t) / 3));
            q.mul(at);
            return true;
        });
        circle(rim, r - (r - in) * 0.45f, 0.1f + r * 0.07f, 0.5f, n);
        for (int k = 0; k < 3; k++) {
            int i = k;
            float reach = r * 1.6f;
            DecorMesh wave = m.part(reach, (q, look) -> {
                double t = -left(e) - i * 0.45;
                if (t <= 0 || t > 1.6 || ClientLights.effects() == 0) return false;
                look.dim = (float) Math.pow(1 - t / 1.6, 1.5);
                q.mul(at).scale((float) (0.1 + 1.5 * (1 - Math.pow(1 - t / 1.6, 2))) * r);
                return true;
            });
            circle(wave, 1, 0.09f, 0.8f, n);
        }
    }

    private static void circle(DecorMesh q, float radius, float glow, float strength, int n) {
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n, b = Math.PI * 2 * (i + 1) / n;
            q.glowLine(Frame.WORLD, (float) Math.cos(a) * radius, (float) Math.sin(a) * radius, (float) Math.cos(b) * radius, (float) Math.sin(b) * radius, 0, glow, 0xFFC24A, strength, KEEP);
        }
    }
}
