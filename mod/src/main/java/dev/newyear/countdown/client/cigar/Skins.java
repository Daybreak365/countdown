package dev.newyear.countdown.client.cigar;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** 플레이어 스킨에서 살갗 색과 소매가 시작하는 자리를 읽는다. */
final class Skins {
    /** 살갗 색(선형 rgb), 소매가 시작하는 자리 (손목에서 팔 길이의 몫 0~1, 1 이면 맨팔). */
    record Look(Identifier skin, float r, float g, float b, float sleeve) {}

    private static final Map<Identifier, Look> ALL = new HashMap<>();

    static void clear() {
        ALL.clear();
    }

    static Look of(AbstractClientPlayer p) {
        Identifier id = p.getSkin().body().texturePath();
        Look l = ALL.get(id);
        if (l != null) return l;
        NativeImage im = null;
        boolean own = false;
        try {
            var t = Minecraft.getInstance().getTextureManager().getTexture(id);
            if (t instanceof DynamicTexture d) im = d.getPixels();
            else {
                im = NativeImage.read(Minecraft.getInstance().getResourceManager().open(id));
                own = true;
            }
        } catch (Exception e) {
            // 아직 내려받는 중이면 다음에 다시 본다
            return new Look(id, 0.52f, 0.30f, 0.20f, 0.2f);
        }
        if (im == null || im.getHeight() < 64) return new Look(id, 0.52f, 0.30f, 0.20f, 0.2f);
        int s = im.getWidth() / 64;
        // 손등(팔 맨 아래 두 줄)의 가운데 색
        float[] hand = avg(im, 44, 30, 48, 32, s), face = avg(im, 10, 12, 14, 14, s);
        float[] c = skinLike(hand) ? hand : skinLike(face) ? face : hand;
        // 손목에서 위로 올라가며 살갗과 다른 색이 처음 나오는 줄
        int row = 12;
        for (int y = 0; y < 12; y++) {
            float[] q = avg(im, 44, 31 - y, 48, 32 - y, s);
            if (Math.abs(q[0] - hand[0]) + Math.abs(q[1] - hand[1]) + Math.abs(q[2] - hand[2]) > 0.22f) {
                row = y;
                break;
            }
        }
        if (own) im.close();
        float[] q = new float[3];
        for (int i = 0; i < 3; i++) q[i] = (float) Math.pow(c[i], 2.2);
        // 스킨의 살색은 만화처럼 짙다: 밝기는 두고 채도를 실제 살갗 쪽으로 낮춘다
        float y = q[0] * 0.3f + q[1] * 0.6f + q[2] * 0.1f;
        if (skinLike(c)) for (int i = 0; i < 3; i++) q[i] = q[i] * 0.22f + y * new float[]{1.32f, 0.92f, 0.74f}[i] * 0.78f;
        l = new Look(id, q[0], q[1], q[2], row / 12f);
        ALL.put(id, l);
        return l;
    }

    private static boolean skinLike(float[] c) {
        return c[0] > c[2] && c[0] > 0.18f && c[0] - c[2] > 0.04f;
    }

    private static float[] avg(NativeImage im, int x0, int y0, int x1, int y1, int s) {
        double r = 0, g = 0, b = 0;
        int n = 0;
        for (int y = y0 * s; y < y1 * s; y++) for (int x = x0 * s; x < x1 * s; x++) {
            int v = im.getPixel(x, y);
            r += (v >> 16 & 255) / 255.0;
            g += (v >> 8 & 255) / 255.0;
            b += (v & 255) / 255.0;
            n++;
        }
        return new float[]{(float) (r / n), (float) (g / n), (float) (b / n)};
    }
}
