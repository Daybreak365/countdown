package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.decor.NeonText;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** 게임에 들어 있는 유니폰트를 한 번 읽어 간판 글자의 점 자료로 쓴다. 다 읽기 전에는 한글이 비어 있다가 곧 채워진다. */
final class PixelFont {
    private static volatile Int2ObjectOpenHashMap<NeonText.Bitmap> glyphs;
    private static boolean loading;

    private PixelFont() {}

    static NeonText.Bitmap glyph(int c) {
        if (glyphs == null) {
            load();
            return null;
        }
        return glyphs.get(c);
    }

    private static void load() {
        if (loading) return;
        loading = true;
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture.supplyAsync(() -> {
            Int2ObjectOpenHashMap<NeonText.Bitmap> out = new Int2ObjectOpenHashMap<>(16384);
            try (ZipInputStream zip = new ZipInputStream(mc.getResourceManager().open(Identifier.withDefaultNamespace("font/unifont.zip")))) {
                for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                    if (!e.getName().endsWith(".hex")) continue;
                    BufferedReader r = new BufferedReader(new InputStreamReader(zip, StandardCharsets.US_ASCII));
                    for (String l; (l = r.readLine()) != null; ) {
                        int colon = l.indexOf(':');
                        if (colon < 0) continue;
                        int c = Integer.parseInt(l, 0, colon, 16);
                        // 간판에 쓸 만한 글자만: 라틴·기호·한자·한글
                        if (c > 0xFFFF || c >= 0xE000 && c < 0xF900 || c > 0x0500 && c < 0x1100) continue;
                        int digits = (l.length() - colon - 1) / 16;
                        if (digits != 2 && digits != 4) continue;
                        int[] rows = new int[16];
                        int all = 0;
                        for (int i = 0; i < 16; i++) {
                            rows[i] = Integer.parseInt(l, colon + 1 + i * digits, colon + 1 + (i + 1) * digits, 16);
                            all |= rows[i];
                        }
                        if (all == 0) continue;
                        // 양옆 빈칸은 잘라 낸다
                        int w = digits * 4, right = Integer.numberOfTrailingZeros(all), left = w - 32 + Integer.numberOfLeadingZeros(all);
                        for (int i = 0; i < 16; i++) rows[i] >>= right;
                        out.put(c, new NeonText.Bitmap(rows, w - left - right));
                    }
                }
            } catch (Exception e) {
                NewYearCountdown.LOGGER.error("[꾸미기] 간판 글꼴을 읽지 못했습니다", e);
            }
            return out;
        }).thenAcceptAsync(m -> {
            glyphs = m;
            DecorGpu.rebuildAll();
        }, mc);
    }

    /** 점 글꼴로 쓴 한 줄의 폭 (점). */
    static int width(String s) {
        int w = 0;
        for (int c : s.codePoints().toArray()) w += advance(c);
        return Math.max(0, w - 1);
    }

    private static int advance(int c) {
        NeonText.Bitmap b = c == ' ' ? null : glyph(c);
        return b == null ? 4 : c >= '0' && c <= '9' ? 7 : b.width() + (c > 0x2000 ? 2 : 1);
    }

    interface Run {
        void at(int x, int y, int length);
    }

    /** 점들을 가로 토막으로: x 는 왼쪽부터, y 는 위에서부터 (0~15). */
    static void runs(String s, Run out) {
        int x0 = 0;
        for (int c : s.codePoints().toArray()) {
            NeonText.Bitmap b = c == ' ' ? null : glyph(c);
            if (b != null) {
                int pad = c >= '0' && c <= '9' ? (6 - b.width()) / 2 : 0;
                for (int y = 0; y < 16; y++) for (int x = 0; x < b.width(); x++) {
                    if ((b.rows()[y] >> (b.width() - 1 - x) & 1) == 0) continue;
                    int n = 1;
                    while (x + n < b.width() && (b.rows()[y] >> (b.width() - 1 - x - n) & 1) != 0) n++;
                    out.at(x0 + pad + x, y, n);
                    x += n;
                }
            }
            x0 += advance(c);
        }
    }
}
