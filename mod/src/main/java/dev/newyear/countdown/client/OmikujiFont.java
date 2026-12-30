package dev.newyear.countdown.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * {@link OmikujiCanvas} 의 글자. 화면 없이 게임의 글꼴 파일을 바로 읽는다: 영문·숫자는 8점 글꼴, 나머지는 유니폰트.
 * 한 스레드에서만 쓴다.
 */
final class OmikujiFont {
    /** 점 글자 하나. rows 의 가장 왼쪽 점이 1<<(w-1), dot 은 점 하나의 크기 (단위). 게임과 같은 폭이다. */
    record Glyph(int[] rows, int w, float dot, int advance) {}

    private static final Glyph SPACE = new Glyph(new int[0], 0, 1, 4);
    private final OmikujiCanvas.Image ascii;
    private final Map<Integer, Glyph> glyphs = new HashMap<>(), thin = new HashMap<>();
    /** 유니폰트의 줄 그대로: 글자 → 16진수. */
    private final Map<Integer, String> unifont = new HashMap<>(1 << 17);

    OmikujiFont() throws IOException {
        var files = Minecraft.getInstance().getResourceManager();
        ascii = OmikujiCanvas.Image.load(Identifier.withDefaultNamespace("textures/font/ascii.png"));
        try (ZipInputStream zip = new ZipInputStream(files.open(Identifier.withDefaultNamespace("font/unifont.zip")))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if (!e.getName().endsWith(".hex")) continue;
                BufferedReader r = new BufferedReader(new InputStreamReader(zip, StandardCharsets.US_ASCII));
                for (String l; (l = r.readLine()) != null; ) {
                    int colon = l.indexOf(':');
                    if (colon > 0) unifont.put(Integer.parseInt(l, 0, colon, 16), l.substring(colon + 1));
                }
            }
        }
    }

    // ------------------------------------------------------------------ 게임 글꼴

    int width(String s) {
        return s.codePoints().map(c -> glyph(c).advance).sum();
    }

    Glyph glyph(int c) {
        return c == ' ' ? SPACE : glyphs.computeIfAbsent(c, k -> k > 32 && k < 127 ? ascii(k) : unifont(k, unifont.get(k)));
    }

    private Glyph ascii(int c) {
        int cell = ascii.w() / 16, x0 = c % 16 * cell, y0 = c / 16 * cell, w = 0;
        for (int y = 0; y < cell; y++) for (int x = w; x < cell; x++) if (ascii.px()[(y0 + y) * ascii.w() + x0 + x] >>> 24 != 0) w = x + 1;
        int[] rows = new int[cell];
        for (int y = 0; y < cell; y++) for (int x = 0; x < w; x++) rows[y] = rows[y] << 1 | (ascii.px()[(y0 + y) * ascii.w() + x0 + x] >>> 24 != 0 ? 1 : 0);
        return new Glyph(rows, w, 8f / cell, (int) (0.5f + w * 8f / cell) + 1);
    }

    /** 16줄. 한글과 한자는 빈칸까지 정해진 폭으로, 나머지는 켜진 점의 폭으로 (게임의 font/include/unifont.json). */
    static Glyph unifont(int c, String hex) {
        if (hex == null) return SPACE;
        int digits = hex.length() / 16, w = digits * 4, all = 0;
        int[] rows = new int[16];
        for (int i = 0; i < 16; i++) all |= rows[i] = Integer.parseUnsignedInt(hex, i * digits, (i + 1) * digits, 16);
        int left = 0, right = w - 1;
        if (c >= 0xAC00 && c <= 0xD7AF) {
            left = 1;
            right = 15;
        } else if (c >= 0x3001 && c <= 0x30FF || c >= 0x3130 && c <= 0x318F || c >= 0x3200 && c <= 0x9FFF || c >= 0x1100 && c <= 0x11FF
                || c >= 0xA960 && c <= 0xA97F || c >= 0xD7B0 && c <= 0xD7FF || c >= 0xF900 && c <= 0xFAFF || c >= 0xFF01 && c <= 0xFF5E) {
            right = 15;
        } else if (all != 0) {
            left = Integer.numberOfLeadingZeros(all) - (32 - w);
            right = w - 1 - Integer.numberOfTrailingZeros(all);
        }
        for (int i = 0; i < 16; i++) rows[i] = right < w ? rows[i] >>> (w - 1 - right) : rows[i] << (right - w + 1);
        return new Glyph(rows, right - left + 1, 0.5f, (right - left + 1) / 2 + 1);
    }

    // ------------------------------------------------------------------ 닉네임

    /** 종이의 한글과 같은 획: 영문과 숫자도 8점 글꼴이 아니라 유니폰트로 쓴다. */
    Glyph thin(int c) {
        return c == ' ' ? SPACE : thin.computeIfAbsent(c, k -> unifont(k, unifont.get(k)));
    }

    int thinWidth(String s) {
        return s.codePoints().map(c -> thin(c).advance).sum();
    }

    /** 세로쓰기에서 바로 서는 글자인가. 영문과 숫자는 옆으로 눕힌다. */
    static boolean upright(int c) {
        return c >= 0x1100;
    }

    /** 세로쓰기에서 차지하는 길이. */
    int tall(int c) {
        return upright(c) ? 9 : thin(c).advance;
    }

    /** 길이가 room 을 넘지 않게 나눈 세로줄들. */
    List<String> columns(String s, float room) {
        List<String> out = new ArrayList<>();
        StringBuilder column = new StringBuilder();
        float used = 0;
        for (int c : s.codePoints().toArray()) {
            if (used + tall(c) > room && !column.isEmpty()) {
                out.add(column.toString().strip());
                column.setLength(0);
                used = 0;
            }
            if (c == ' ' && column.isEmpty()) continue;
            column.appendCodePoint(c);
            used += tall(c);
        }
        if (!column.isEmpty()) out.add(column.toString().strip());
        return out;
    }
}
