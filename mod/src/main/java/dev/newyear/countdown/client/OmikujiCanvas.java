package dev.newyear.countdown.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;

/**
 * 메모리 안의 그림판. 화면(GPU)을 쓰지 않아 게임 스레드 밖에서 그릴 수 있다.
 * 화면에 그릴 때와 같은 규칙이다: 점의 가운데가 도형 안이면 칠하고, 그림은 가장 가까운 점의 색을 쓴다.
 */
final class OmikujiCanvas implements OmikujiPaper.Pen {
    /** 왼쪽 위부터 argb. */
    record Image(int[] px, int w, int h) {
        static Image load(Identifier id) throws IOException {
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(id); NativeImage img = NativeImage.read(in)) {
                return of(img, 0, 0, img.getWidth(), img.getHeight());
            }
        }

        static Image of(NativeImage img, int x0, int y0, int w, int h) {
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = img.getPixel(x0 + x, y0 + y);
            return new Image(px, w, h);
        }
    }

    private interface Ink {
        /** 도형 안의 자리(0~1)의 색. */
        int at(float u, float v);
    }

    final int w, h;
    private final int[] px;
    private final OmikujiFont font;
    private final Matrix3x2fStack pose = new Matrix3x2fStack(16);
    private final Map<Identifier, Image> images = new HashMap<>();

    /** @param scale 단위당 픽셀 */
    OmikujiCanvas(OmikujiFont font, int w, int h, int scale) {
        this.font = font;
        this.w = w * scale;
        this.h = h * scale;
        px = new int[this.w * this.h];
        pose.scale(scale, scale);
    }

    void clear(int argb) {
        Arrays.fill(px, argb);
    }

    int pixel(int x, int y) {
        return px[y * w + x];
    }

    /** 한 줄을 점마다 3바이트로. */
    void row(int y, byte[] rgb) {
        for (int x = 0, i = y * w, o = 0; x < w; x++) {
            int c = px[i++];
            rgb[o++] = (byte) (c >> 16);
            rgb[o++] = (byte) (c >> 8);
            rgb[o++] = (byte) c;
        }
    }

    /** 한 줄에서 under 와 다른 점만. 같은 점은 clear 색으로 채운다. */
    void row(int y, byte[] rgb, OmikujiCanvas under, int clear) {
        for (int x = 0, i = y * w, o = 0; x < w; x++, i++) {
            int c = px[i] == under.px[i] ? clear : px[i];
            rgb[o++] = (byte) (c >> 16);
            rgb[o++] = (byte) (c >> 8);
            rgb[o++] = (byte) c;
        }
    }

    @Override
    public Matrix3x2fStack pose() {
        return pose;
    }

    @Override
    public int width(String s) {
        return font.width(s);
    }

    @Override
    public void fill(int x0, int y0, int x1, int y1, int argb) {
        shape(x0, y0, x1, y1, (u, v) -> argb);
    }

    @Override
    public void outline(int x, int y, int w, int h, int argb) {
        fill(x, y, x + w, y + 1, argb);
        fill(x, y + h - 1, x + w, y + h, argb);
        fill(x, y + 1, x + 1, y + h - 1, argb);
        fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
    }

    @Override
    public void image(Identifier id, int w, int h, int tint) {
        image(images.computeIfAbsent(id, k -> {
            try {
                return Image.load(k);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }), 0, 0, w, h, tint);
    }

    void image(Image img, float x, float y, float w, float h, int tint) {
        shape(x, y, x + w, y + h, (u, v) -> tint(img.px[Math.min(img.h - 1, (int) (v * img.h)) * img.w + Math.min(img.w - 1, (int) (u * img.w))], tint));
    }

    /** 게임 글꼴. */
    @Override
    public void text(String s, int x, int y, int argb) {
        glyphs(s, x, y, argb, false);
    }

    void shadowed(String s, float x, float y, int argb) {
        glyphs(s, x, y, argb & 0xFF000000 | (argb >> 2 & 0x3F3F3F), true);
        glyphs(s, x, y, argb, false);
    }

    private void glyphs(String s, float x, float y, int argb, boolean shadow) {
        for (int c : s.codePoints().toArray()) {
            OmikujiFont.Glyph g = font.glyph(c);
            float off = shadow ? g.dot() : 0;               // 그림자는 한 점만큼 비킨다
            glyph(g, x + off, y + off, argb);
            x += g.advance();
        }
    }

    private void glyph(OmikujiFont.Glyph g, float x, float y, int argb) {
        if (g.w() == 0) return;
        shape(x, y, x + g.w() * g.dot(), y + g.rows().length * g.dot(),
                (u, v) -> (g.rows()[Math.min(g.rows().length - 1, (int) (v * g.rows().length))] >> (g.w() - 1 - Math.min(g.w() - 1, (int) (u * g.w()))) & 1) != 0 ? argb : 0);
    }

    /** 닉네임 한 줄. (x, middle) 은 왼쪽 끝과 세로 가운데, room 보다 길면 글자의 점이 고르게 남는 크기로 줄인다. */
    void name(String s, float x, float middle, float room, int argb) {
        int dot = 5;                                        // 점 하나의 픽셀 수
        while (dot > 1 && font.thinWidth(s) * dot * 2 / pose.m00() > room) dot--;
        float k = dot * 2 / pose.m00();
        pose.pushMatrix();
        pose.translate(x, Math.round((middle - 4 * k) * pose.m00()) / pose.m00());
        pose.scale(k, k);
        float at = 0;
        for (int c : s.codePoints().toArray()) {
            OmikujiFont.Glyph g = font.thin(c);
            glyph(g, at + 0.5f, 0.5f, 0xFF0A0E1E);
            glyph(g, at, 0, argb);
            at += g.advance();
        }
        pose.popMatrix();
    }

    /** 닉네임을 굵게, 세로로: 한글은 바로 세우고 영문은 눕힌다. cx 는 가운데, y 는 위. 길면 작게, 그래도 길면 오른쪽부터 여러 줄로. */
    void nameDown(String s, float cx, float y, float wide, float tall, int argb) {
        float k = 2;
        List<String> columns = font.columns(s, tall / k);
        for (float next : new float[] {4 / 3f, 1, 2 / 3f}) {
            if (columns.size() == 1 || k < 2 && columns.size() * 10 * k <= wide) break;
            k = next;
            columns = font.columns(s, tall / k);
        }
        float x = cx + (columns.size() - 1) * 5 * k;
        for (String column : columns) {
            float at = y;
            for (int c : column.codePoints().toArray()) {
                boolean up = OmikujiFont.upright(c);
                pose.pushMatrix();
                pose.translate(snap(up ? x - 4 * k : x + 4 * k), snap(at));
                if (!up) pose.rotate((float) Math.PI / 2);
                pose.scale(k, k);
                glyph(font.thin(c), 0, 0, argb);
                glyph(font.thin(c), 0.5f, 0, argb);         // 한 점 비켜 한 번 더
                pose.popMatrix();
                at += font.tall(c) * k;
            }
            x -= 10 * k;
        }
    }

    /** 픽셀에 딱 맞는 자리로. */
    private float snap(float v) {
        return Math.round(v * pose.m00()) / pose.m00();
    }

    private void shape(float x0, float y0, float x1, float y1, Ink ink) {
        Vector2f a = pose.transformPosition(new Vector2f(x0, y0)), b = pose.transformPosition(new Vector2f(x1, y0));
        Vector2f c = pose.transformPosition(new Vector2f(x0, y1)), d = pose.transformPosition(new Vector2f(x1, y1));
        int left = Math.max(0, (int) Math.floor(Math.min(Math.min(a.x, b.x), Math.min(c.x, d.x))));
        int top = Math.max(0, (int) Math.floor(Math.min(Math.min(a.y, b.y), Math.min(c.y, d.y))));
        int right = Math.min(w, (int) Math.ceil(Math.max(Math.max(a.x, b.x), Math.max(c.x, d.x))));
        int bottom = Math.min(h, (int) Math.ceil(Math.max(Math.max(a.y, b.y), Math.max(c.y, d.y))));
        Matrix3x2f back = new Matrix3x2f(pose).invert();
        float sx = 1 / (x1 - x0), sy = 1 / (y1 - y0);
        for (int y = top; y < bottom; y++) for (int x = left; x < right; x++) {
            float px = x + 0.5f, py = y + 0.5f;
            float u = (back.m00 * px + back.m10 * py + back.m20 - x0) * sx, v = (back.m01 * px + back.m11 * py + back.m21 - y0) * sy;
            if (u >= 0 && v >= 0 && u < 1 && v < 1) blend(y * w + x, ink.at(u, v));
        }
    }

    private void blend(int i, int argb) {
        int a = argb >>> 24;
        if (a == 255) px[i] = argb;
        else if (a > 0) px[i] = mix(px[i], argb, a / 255f);
    }

    static int mix(int from, int to, float t) {
        int out = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = from >> shift & 255, b = to >> shift & 255;
            out = out << 8 | Math.round(a + (b - a) * t);
        }
        return out;
    }

    private static int tint(int argb, int tint) {
        if (tint == -1) return argb;
        int out = 0;
        for (int shift = 24; shift >= 0; shift -= 8) out = out << 8 | Math.round((argb >>> shift & 255) * (tint >>> shift & 255) / 255f);
        return out;
    }
}
