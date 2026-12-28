package dev.newyear.countdown.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/**
 * 화면에 펼쳐 든 운세 종이: 읽을 수 있는 크기, 화면보다 길면 위아래로 넘기기, 앞뒤로 뒤집기.
 * 종이가 길어서 단추는 종이 아래가 아니라 오른쪽에 둔다.
 */
final class OmikujiPaperView {
    static final int BUTTON_W = 80;
    private static final float FLIP_SECONDS = 0.35f;

    float scale = 1f, cx;
    private int height;
    private float overflow, scroll;
    private boolean back;
    private long flipNanos = Long.MIN_VALUE;

    /** 화면 크기가 정해질 때마다. */
    void layout(int width, int height) {
        this.height = height;
        // 한글 글리프는 16픽셀이다. 글자 한 점이 화면 한 점보다 작아지면 획이 빠지므로 그보다 줄이지 않고, 모자라면 넘겨 본다.
        float one = 2f / Minecraft.getInstance().getWindow().getGuiScale();
        scale = one;
        for (float k = 1.5f; k <= 4f; k += 0.5f) if (OmikujiPaper.H * one * k <= height - 8) scale = one * k;
        cx = Math.min(width / 2f, width - BUTTON_W - 14 - OmikujiPaper.W * scale / 2f);
        overflow = Math.max(0, OmikujiPaper.H * scale + 12 - height);
        scroll = Math.min(scroll, overflow);
    }

    int buttonX() {
        return Math.round(cx + OmikujiPaper.W * scale / 2f) + 10;
    }

    float cy() {
        return overflow > 0 ? 6 + OmikujiPaper.H * scale / 2f - scroll : height / 2f;
    }

    boolean scrolls() {
        return overflow > 0;
    }

    boolean scroll(double notches) {
        if (overflow <= 0) return false;
        scroll = Mth.clamp(scroll - (float) notches * 24, 0, overflow);
        return true;
    }

    boolean over(double mx, double my) {
        return Math.abs(mx - cx) < OmikujiPaper.W * scale / 2f && Math.abs(my - cy()) < OmikujiPaper.H * scale / 2f;
    }

    void flip() {
        back = !back;
        flipNanos = System.nanoTime();
    }

    boolean back() {
        return back;
    }

    /** 새 종이를 들 때: 앞면, 맨 위부터. */
    void reset() {
        back = false;
        flipNanos = Long.MIN_VALUE;
        scroll = 0;
    }

    /** @param unroll 위에서 아래로 펼쳐진 정도 0~1 */
    void draw(GuiGraphicsExtractor ctx, Font font, OmikujiBook.Entry e, int extraNo, float alpha, float unroll) {
        float t = flipNanos == Long.MIN_VALUE ? 1f : Mth.clamp((System.nanoTime() - flipNanos) / 1.0e9f / FLIP_SECONDS, 0f, 1f);
        boolean showBack = t < 0.5f ? !back : back;
        float turn = Math.max(0.02f, Math.abs(Mth.cos(t * Mth.PI))), sy = scale * (0.06f + 0.94f * unroll);
        ctx.pose().pushMatrix();
        ctx.pose().translate(cx, cy() - OmikujiPaper.H * (scale - sy) / 2f);
        ctx.pose().scale(scale * turn, sy);
        if (showBack) OmikujiPaper.drawBack(ctx, font, e, alpha, extraNo);
        else OmikujiPaper.draw(ctx, font, e, alpha, extraNo);
        ctx.pose().popMatrix();
    }
}
