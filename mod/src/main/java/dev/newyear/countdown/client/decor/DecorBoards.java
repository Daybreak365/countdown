package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.client.ClientCountdown;
import dev.newyear.countdown.decor.DecorEntity;
import dev.newyear.countdown.decor.DecorPackets;
import dev.newyear.countdown.decor.NeonText;
import java.time.Instant;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 카운트다운 전광판과 잭팟 전광판. 시각은 모드의 카운트다운(ClientCountdown), 금액은 슬롯머신 공용 잭팟을 그대로 읽는다.
 * 보이는 글자가 바뀔 때만 모양을 다시 만든다.
 */
final class DecorBoards {
    private static final int SOLID = DecorMesh.SOLID;

    private DecorBoards() {}

    // ------------------------------------------------------------------ 카운트다운

    private static int year() {
        // 목표 시각 바로 뒤의 해: 2026-12-31 밤을 목표로 적었어도 새해로 읽는다
        return Instant.ofEpochMilli(ClientCountdown.targetMs() + 3_600_000).atZone(ClientCountdown.zone()).getYear();
    }

    /** 남은 초 (올림). 0 이하면 새해. */
    private static long left() {
        return Math.ceilDiv(ClientCountdown.targetMs() - ClientCountdown.now(), 1000);
    }

    static String countdownKey() {
        long s = left();
        return year() + ":" + (s > 0 ? s : "new" + (ClientCountdown.now() / 4000 % 2));
    }

    static void countdown(DecorEntity be, DecorMesh m, BlockState s) {
        float w = be.number("Width"), h = be.number("Height");
        boolean led = be.string("Style").equals("led");
        DecorVisuals.Board b = panel(be, m, s, w, h, led);
        face(be, m, b.front(), w, h, led);
        if (be.flag("DoubleSided")) face(be, m, b.back(), w, h, led);
    }

    private static DecorVisuals.Board panel(DecorEntity be, DecorMesh m, BlockState s, float w, float h, boolean led) {
        String metal = DecorVisuals.metal(be.string("Frame"));
        DecorVisuals.Board b = DecorVisuals.board(be, m, s, w, h, 0.18f, metal);
        for (Frame f : be.flag("DoubleSided") ? new Frame[]{b.front(), b.back()} : new Frame[]{b.front()}) {
            // 칸마다 한 장씩: 꺼진 점이 고르게 보인다
            if (led) for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) m.plate(SOLID, f, "mat/led_off", x, y, x + 1, y + 1, 0, -1, 0);
        }
        m.box(SOLID, b.front(), "mat/black", 0, 0, -0.179f, w, h, led ? -0.001f : 0, -1, 0);
        DecorVisuals.rim(m, b, metal, 0.12f, 0.06f);
        return b;
    }

    private static void face(DecorEntity be, DecorMesh m, Frame f, float w, float h, boolean led) {
        long left = left();
        int main = be.color("Color"), sub = be.color("SubColor");
        String title = Component.translatable("decor.newyearcountdown.countdown.title", String.valueOf(year())).getString();
        long blink = DecorMesh.anim(DecorMesh.BREATHE, 6, false, 0), still = DecorMesh.GLOWING, rainbow = DecorMesh.anim(DecorMesh.STEADY, 5, true, 0);
        if (left <= 0) {
            boolean words = ClientCountdown.now() / 4000 % 2 == 0;
            if (led) {
                led(m, f, w, h, words ? new String[]{"HAPPY", "NEW YEAR"} : new String[]{String.valueOf(year())}, new int[]{sub, main}, true, rainbow);
            } else {
                neon(m, f, "HAPPY NEW YEAR", w / 2, h * 0.76f, h * 0.2f, w * 0.9f, sub, still, true);
                neon(m, f, "{firework} " + year() + " {firework}", w / 2, h * 0.36f, h * 0.42f, w * 0.88f, main, rainbow, true);
            }
            return;
        }
        if (left <= 10) {
            if (led) led(m, f, w, h, new String[]{String.valueOf(left)}, new int[]{main}, false, blink);
            else segments(m, f, String.valueOf(left), w / 2, h / 2, h * 0.8f, w * 0.8f, main, blink, false);
            return;
        }
        long d = left / 86400, hh = left / 3600 % 24, mm = left / 60 % 60, ss = left % 60;
        if (led) {
            String time = String.format(Locale.ROOT, "%02d:%02d:%02d", hh, mm, ss), days = Component.translatable("decor.newyearcountdown.countdown.days", d).getString();
            if (PixelFont.width(title) > w * 16 - 6) title = String.valueOf(year());   // 좁은 판
            boolean wide = d > 0 && PixelFont.width(title + " " + days) <= w * 16 - 6;
            led(m, f, w, h, wide ? new String[]{title + " " + days, time} : d > 0 ? w / h >= 1.8f ? new String[]{title, days + " " + time} : new String[]{title, days, time} : new String[]{title, time}, new int[]{sub, main, main}, false, still);
            return;
        }
        // 디지털 시계: 묶음마다 이름표
        DecorVisuals.paint(m, f, title, w / 2, h * 0.86f, h * 0.17f, w * 0.8f, 0.01f, DecorVisuals.argb(sub), still);
        m.glowLine(f, w * 0.35f, h * 0.86f, w * 0.65f, h * 0.86f, 0.03f, h * 0.18f, sub, 0.18f, still);
        String text = (d > 0 ? String.format(Locale.ROOT, "%02d ", d) : "") + String.format(Locale.ROOT, "%02d:%02d:%02d", hh, mm, ss);
        float[][] at = segments(m, f, text, w / 2, h * 0.47f, h * 0.44f, w * 0.92f, main, still, true);
        String[] names = d > 0 ? new String[]{"day", "hour", "minute", "second"} : new String[]{"hour", "minute", "second"};
        for (int i = 0; i < names.length && i < at.length; i++) {
            DecorVisuals.paint(m, f, Component.translatable("decor.newyearcountdown.countdown." + names[i]).getString(), at[i][0], h * 0.12f, h * 0.13f, at[i][1], 0.01f, DecorVisuals.argb(sub), still);
        }
    }

    /** LED 점판: 한 칸에 16×16점. 줄마다 점 배율을 정수로 키워 판을 채운다. */
    private static void led(DecorMesh m, Frame f, float w, float h, String[] lines, int[] colors, boolean rainbow, long anim) {
        int cols = Math.round(w * 16), rows = Math.round(h * 16), n = lines.length;
        int[] sx = new int[n], sy = new int[n], from = new int[n], tall = new int[n];
        for (int i = 0; i < n; i++) {   // 숫자만 있는 줄은 한글 줄보다 낮다: 실제로 켜지는 줄만 센다
            int[] r = {16, -1};
            PixelFont.runs(lines[i], (x, y, len) -> {
                r[0] = Math.min(r[0], y);
                r[1] = Math.max(r[1], y);
            });
            from[i] = Math.min(r[0], 15);
            tall[i] = Math.max(1, r[1] - r[0] + 1);
        }
        // 마지막 줄(시각)을 되도록 크게, 윗줄은 그다음으로 크게
        int used = 0;
        search:
        for (int big = 12; big >= 1; big--) for (int small = n == 1 ? 1 : rainbow ? big : Math.max(1, big - 1); small >= 1; small--) {
            used = 0;
            boolean fits = true;
            for (int i = 0; i < n; i++) {
                sx[i] = i == n - 1 ? big : small;
                sy[i] = sx[i];
                used += tall[i] * sy[i];
                fits &= PixelFont.width(lines[i]) * sx[i] <= cols - 6;
            }
            if (fits && used + 3 * (n + 1) <= rows) break search;
        }
        while (used + tall[n - 1] + 3 * (n + 1) <= rows && sy[n - 1] * 2 < sx[n - 1] * 3) {   // 남는 높이로 조금 길쭉하게
            sy[n - 1]++;
            used += tall[n - 1];
        }
        float gap = Math.max(0, (rows - used) / (n + 1f)), top = rows - gap, p = 1 / 16f, r = 0.42f * p;
        for (int i = 0; i < n; i++) {
            int x0 = (cols - PixelFont.width(lines[i]) * sx[i]) / 2, y0 = Math.round(top), skip = from[i], ax = sx[i], ay = sy[i], c = colors[Math.min(i, colors.length - 1)];
            PixelFont.runs(lines[i], (x, y, len) -> {
                int gy = y - skip;
                for (int dx = 0; dx < len * ax; dx++) for (int dy = 0; dy < ay; dy++) {
                    float cx = (x0 + x * ax + dx + 0.5f) * p, cy = (y0 - gy * ay - dy - 0.5f) * p;
                    if (cx < 0 || cx > w || cy < 0 || cy > h) continue;
                    m.plate(SOLID, f, "mat/white", cx - r, cy - r, cx + r, cy + r, 0.006f, DecorVisuals.argb(DecorVisuals.mix(c, 0xFFFFFF, 0.15f)), anim);
                }
                m.glowLine(f, (x0 + x * ax) * p, (y0 - gy * ay - ay / 2f) * p, (x0 + (x + len) * ax) * p, (y0 - gy * ay - ay / 2f) * p, 0.02f, (ay * 0.5f + 1.2f) * p, c, 0.2f, anim);
            });
            top -= sy[i] * tall[i] + gap;
        }
    }

    /** 획으로 쓴 네온 한 줄. (x, y) = 가운데. */
    private static void neon(DecorMesh m, Frame f, String text, float x, float y, float size, float max, int rgb, long anim, boolean glow) {
        NeonText.Line l = NeonText.line(text, PixelFont::glyph);
        if (l.width() <= 0) return;
        float s = Math.min(size, max / l.width()), x0 = x - l.width() * s / 2, y0 = y - s / 2, r = s * 0.045f + 0.008f;
        for (NeonText.Stroke k : l.strokes()) {
            int c = k.rgb() < 0 ? rgb : k.rgb();
            float ax = x0 + k.x0() * s, ay = y0 + k.y0() * s, bx = x0 + k.x1() * s, by = y0 + k.y1() * s;
            m.tube(f, ax, ay, bx, by, r + 0.02f, r, DecorVisuals.argb(DecorVisuals.mix(c, 0xFFFFFF, 0.45f)), anim);
            if (glow) m.glowLine(f, ax, ay, bx, by, 0.03f, r * 3 + s * 0.14f, c, 0.32f, anim);
        }
    }

    private static final int[] SEG = {0b1110111, 0b0100100, 0b1011101, 0b1101101, 0b0101110, 0b1101011, 0b1111011, 0b0100101, 0b1111111, 0b1101111};

    /** 일곱 칸 숫자. 결과: 묶음(공백·쌍점으로 나뉜)마다 {가운데 x, 폭}. */
    private static float[][] segments(DecorMesh m, Frame f, String text, float cx, float cy, float size, float max, int rgb, long anim, boolean ghosts) {
        float width = 0;
        for (char c : text.toCharArray()) width += adv(c);
        width -= 0.14f;
        float s = Math.min(size, max / width), x = cx - width * s / 2, y = cy - s / 2, t = 0.1f * s, dw = 0.56f * s, start = x;
        java.util.List<float[]> groups = new java.util.ArrayList<>();
        int lit = DecorVisuals.argb(DecorVisuals.mix(rgb, 0xFFFFFF, 0.3f)), off = DecorVisuals.argb(DecorVisuals.mix(rgb, 0x101014, 0.88f));
        for (char c : (text + " ").toCharArray()) {
            if (c == ' ' || c == ':') {
                groups.add(new float[]{(start + x - 0.14f * s) / 2, x - 0.14f * s - start});
                if (c == ':') for (float dy : new float[]{0.28f, 0.66f}) {
                    m.box(SOLID, f, "mat/white", x + 0.04f * s, y + dy * s, 0, x + 0.13f * s, y + (dy + 0.09f) * s, 0.025f, lit, anim);
                    m.glowLine(f, x + 0.085f * s, y + (dy + 0.045f) * s, x + 0.085f * s, y + (dy + 0.045f) * s, 0.03f, 0.16f * s, rgb, 0.4f, anim);
                }
                x += adv(c) * s;
                start = x;
                continue;
            }
            if (c == ',') {
                m.box(SOLID, f, "mat/white", x + 0.02f * s, y - 0.1f * s, 0, x + 0.1f * s, y + 0.07f * s, 0.025f, lit, anim);
                x += adv(c) * s;
                continue;
            }
            int bits = SEG[c - '0'];
            float h = s, mid = s / 2, g = 0.012f * s;
            // 위, 왼쪽 위, 오른쪽 위, 가운데, 왼쪽 아래, 오른쪽 아래, 아래
            float[][] bar = {{t * 0.6f, h - t, dw - t * 0.6f, h}, {0, mid + g, t, h - t * 0.6f}, {dw - t, mid + g, dw, h - t * 0.6f}, {t * 0.8f, mid - t / 2, dw - t * 0.8f, mid + t / 2},
                    {0, t * 0.6f, t, mid - g}, {dw - t, t * 0.6f, dw, mid - g}, {t * 0.6f, 0, dw - t * 0.6f, t}};
            for (int i = 0; i < 7; i++) {
                boolean on = (bits >> i & 1) != 0;
                if (!on && !ghosts) continue;
                float[] q = bar[i];
                m.box(SOLID, f, "mat/white", x + q[0], y + q[1], 0, x + q[2], y + q[3], on ? 0.03f : 0.008f, on ? lit : off, on ? anim : 0);
                if (on) {
                    boolean flat = q[2] - q[0] > q[3] - q[1];
                    float my = y + (q[1] + q[3]) / 2, mx = x + (q[0] + q[2]) / 2;
                    m.glowLine(f, flat ? x + q[0] : mx, flat ? my : y + q[1], flat ? x + q[2] : mx, flat ? my : y + q[3], 0.035f, t * 1.7f, rgb, 0.3f, anim);
                }
            }
            x += adv(c) * s;
        }
        return groups.toArray(new float[0][]);
    }

    private static float adv(char c) {
        return c == ':' ? 0.3f : c == ' ' ? 0.36f : c == ',' ? 0.22f : 0.7f;
    }

    // ------------------------------------------------------------------ 잭팟

    private static DecorPackets.JackpotS2C jackpot = new DecorPackets.JackpotS2C(0, "", 0, 0);
    private static double shown = -1;
    private static long shownAt;
    /** 당첨 뒤 축하하는 시간. */
    private static final long PARTY_MS = 20_000;

    static void onJackpot(DecorPackets.JackpotS2C p) {
        jackpot = p;
        if (shown < 0) shown = p.pool();
    }

    static void clear() {
        jackpot = new DecorPackets.JackpotS2C(0, "", 0, 0);
        shown = -1;
    }

    private static boolean party() {
        return !jackpot.winner().isEmpty() && Math.abs(ClientCountdown.now() - jackpot.wonAt()) < PARTY_MS;
    }

    /** 화면에 보이는 금액: 새 값으로 차르륵 올라간다 (줄 때는 바로). */
    static String jackpotKey() {
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - shownAt) / 1e9), gap = jackpot.pool() - shown;
        if (dt > 0.03) {
            shownAt = now;
            shown = Math.abs(gap) < 1 || gap < 0 ? jackpot.pool() : shown + Math.max(1, gap * Math.min(1, dt * 5));
        }
        return Math.round(Math.floor(shown)) + ":" + party() + ":" + jackpot.wonAt();
    }

    static void jackpot(DecorEntity be, DecorMesh m, BlockState s) {
        float w = be.number("Width"), h = be.number("Height");
        DecorVisuals.Board b = panel(be, m, s, w, h, false);
        for (Frame f : be.flag("DoubleSided") ? new Frame[]{b.front(), b.back()} : new Frame[]{b.front()}) {
            boolean party = party();
            int main = be.color("Color"), sub = be.color("SubColor");
            long still = DecorMesh.GLOWING, flash = DecorMesh.anim(DecorMesh.BLINK, 7, false, 0), rainbow = DecorMesh.anim(DecorMesh.STEADY, 7, true, 0);
            neon(m, f, "{seven} JACKPOT {seven}", w / 2, h * 0.79f, h * 0.24f, w * 0.86f, main, party ? rainbow : still, true);
            String amount = String.format(Locale.ROOT, "%,d", (long) Math.max(0, Math.floor(shown)));
            segments(m, f, party ? String.format(Locale.ROOT, "%,d", jackpot.amount()) : amount, w / 2, h * 0.44f, h * 0.3f, w * 0.84f, sub, party ? flash : still, false);
            String last = jackpot.winner().isEmpty() ? Component.translatable("decor.newyearcountdown.jackpot.none").getString()
                    : Component.translatable(party ? "decor.newyearcountdown.jackpot.now" : "decor.newyearcountdown.jackpot.last", jackpot.winner(), String.format(Locale.ROOT, "%,d", jackpot.amount())).getString();
            DecorVisuals.paint(m, f, last, w / 2, h * 0.15f, h * 0.12f, w * 0.88f, 0.012f, DecorVisuals.argb(party ? 0xFFF2C0 : 0xE8DCC0), still);
            if (be.flag("Bulbs")) bulbs(m, f, w, h, party);
        }
    }

    /** 둘레를 따라 도는 전구. */
    private static void bulbs(DecorMesh m, Frame f, float w, float h, boolean party) {
        float pad = 0.13f, step = 0.3f;
        int nx = Math.round((w - pad * 2) / step), ny = Math.round((h - pad * 2) / step), k = 0, total = (nx + ny) * 2 / 3 * 3;
        for (int i = 0; i < (nx + ny) * 2; i++) {
            float x, y;
            if (i < nx) { x = pad + (w - pad * 2) * i / nx; y = h - pad; }
            else if (i < nx + ny) { x = w - pad; y = h - pad - (h - pad * 2) * (i - nx) / ny; }
            else if (i < nx * 2 + ny) { x = w - pad - (w - pad * 2) * (i - nx - ny) / nx; y = pad; }
            else { x = pad; y = pad + (h - pad * 2) * (i - nx * 2 - ny) / ny; }
            long a = DecorMesh.anim(party ? DecorMesh.TWINKLE : DecorMesh.CHASE, party ? 7 : 3, false, Math.min(k++, total));
            m.box(SOLID, f, "mat/gold", x - 0.05f, y - 0.05f, 0, x + 0.05f, y + 0.05f, 0.03f, -1, 0);
            m.box(SOLID, f, "mat/glass_bulb", x - 0.035f, y - 0.035f, 0.03f, x + 0.035f, y + 0.035f, 0.1f, 0xFFFFE9B8, a);
            m.glow(f.px(x, y, 0.08f), f.py(x, y, 0.08f), f.pz(x, y, 0.08f), 0.2f, 0xFFC860, 0.45f, a);
        }
    }
}
