package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.util.Mth;

/**
 * 화면에 펼쳐 든 운세 종이: 누르면 누른 자리가 커지고(다시 누르면 전체), 휠로 배율을 바꾸고, 끌어서 옮기고, 앞뒤로 뒤집는다.
 * 종이가 길어서 단추는 종이 아래가 아니라 오른쪽에 둔다.
 */
final class OmikujiPaperView {
    static final int BUTTON_W = 80;
    private static final FontDescription ICONS = new FontDescription.Resource(ModReg.id("icons"));
    private static final float FLIP_SECONDS = 0.35f;
    /** 가장 크게 볼 때 글자 한 점이 차지하는 화면 점 수. */
    private static final int MAX_ZOOM = 4;
    /** 이만큼 움직이면 누른 것이 아니라 끈 것이다 (GUI 단위). */
    private static final double DRAG = 3;

    /** 지금 배율과 종이 한가운데의 자리. */
    float scale = 1f, x, y;
    private int width, height;
    private float one = 1f, base = 1f, goal = 1f;
    /** 배율이 바뀌는 동안 화면의 (holdX, holdY) 에 머무르는 종이 위의 점. */
    private float holdX, holdY, holdU, holdV;
    private boolean pressed, dragged;
    private double pressX, pressY, lastX, lastY;
    private long lastFrame;
    private boolean back;
    private long flipNanos = Long.MIN_VALUE;

    /** 화면 크기가 정해질 때마다: 전체가 보이는 배율로 돌아간다. */
    void layout(int width, int height) {
        this.width = width;
        this.height = height;
        // 한글 글리프는 16픽셀이다. 글자 한 점이 화면 한 점보다 작아지면 획이 빠지므로 그보다 줄이지 않고, 모자라면 옮겨 본다.
        one = 2f / Minecraft.getInstance().getWindow().getGuiScale();
        base = one;
        for (float k = 1.5f; k <= MAX_ZOOM; k += 0.5f) if (OmikujiPaper.H * one * k <= height - 8) base = one * k;
        scale = goal = base;
        pressed = false;
        x = Math.min(width / 2f, width - BUTTON_W - 14 - OmikujiPaper.W * scale / 2f);
        y = 6 + OmikujiPaper.H * scale / 2f;
        keepInView();
        hold(x, y);
    }

    /** 단추 자리: 크게 봐도(두 배) 되도록 종이에 가리지 않는 곳. */
    int buttonX() {
        return Math.min(width - BUTTON_W - 8, Math.round(width / 2f + OmikujiPaper.W * bigger() / 2f) + 10);
    }

    // ------------------------------------------------------------------ 확대와 이동

    /** 한 번에 크게 볼 때의 배율. 글자가 깨끗하게 보이는 정수배로 맞춘다. */
    private float bigger() {
        return one * Math.min(MAX_ZOOM, Math.max(Math.round(base / one * 2), Math.round(base / one) + 1));
    }

    boolean zoomed() {
        return goal > base + 0.001f;
    }

    /** (mx, my) 를 붙잡은 채 크게 / 전체로. */
    void toggleZoom(double mx, double my) {
        hold(mx, my);
        goal = zoomed() ? base : bigger();
    }

    /** 단추로 누르면 글이 시작하는 오른쪽 위부터 크게 본다. */
    void toggleZoom() {
        toggleZoom(x + OmikujiPaper.W * scale / 2f, y - OmikujiPaper.H * scale / 2f);
    }

    boolean scroll(double mx, double my, double notches) {
        if (notches == 0) return false;
        float k = goal / one, next = notches > 0 ? (float) Math.floor(k + 1.001f) : (float) Math.ceil(k - 1.001f);
        hold(mx, my);
        goal = Mth.clamp(next * one, base, Math.max(base, MAX_ZOOM * one));
        return true;
    }

    private void hold(double mx, double my) {
        holdX = (float) mx;
        holdY = (float) my;
        holdU = (holdX - x) / scale;
        holdV = (holdY - y) / scale;
    }

    boolean press(double mx, double my) {
        if (!over(mx, my)) return false;
        pressed = true;
        dragged = false;
        pressX = lastX = mx;
        pressY = lastY = my;
        return true;
    }

    boolean drag(double mx, double my) {
        if (!pressed) return false;
        if (!dragged && Math.hypot(mx - pressX, my - pressY) < DRAG) return true;
        dragged = true;
        x += (float) (mx - lastX);
        y += (float) (my - lastY);
        lastX = mx;
        lastY = my;
        keepInView();
        hold(mx, my);
        return true;
    }

    /** 끌지 않고 뗐으면 누른 것이다: 그 자리를 크게 본다. */
    boolean release(double mx, double my) {
        if (!pressed) return false;
        pressed = false;
        if (!dragged) toggleZoom(mx, my);
        return true;
    }

    private void step() {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0 : Math.min(0.05f, (now - lastFrame) / 1.0e9f);
        lastFrame = now;
        if (scale == goal) return;
        scale = Mth.lerp(1 - (float) Math.exp(-16 * dt), scale, goal);
        if (Math.abs(scale - goal) < goal * 0.004f) scale = goal;
        x = holdX - holdU * scale;
        y = holdY - holdV * scale;
        keepInView();
    }

    /** 화면에 다 들어가는 쪽은 가운데에, 넘치는 쪽은 종이 끝이 화면 안쪽으로 들어오지 않게. */
    private void keepInView() {
        float w = OmikujiPaper.W * scale / 2f, h = OmikujiPaper.H * scale / 2f, right = buttonX() - 6;
        if (w * 2 <= right - 4) x = Math.min(width / 2f, right - w);
        else x = Mth.clamp(x, right - w, 4 + w);
        if (h * 2 <= height) y = height / 2f;
        else y = Mth.clamp(y, height - 6 - h, 6 + h);
    }

    boolean over(double mx, double my) {
        return Math.abs(mx - x) < OmikujiPaper.W * scale / 2f && Math.abs(my - y) < OmikujiPaper.H * scale / 2f;
    }

    // ------------------------------------------------------------------ 앞뒤

    void flip() {
        back = !back;
        flipNanos = System.nanoTime();
    }

    boolean back() {
        return back;
    }

    /** 새 종이를 들 때: 앞면, 맨 위부터. 보던 배율은 그대로 둔다. */
    void reset() {
        back = false;
        flipNanos = Long.MIN_VALUE;
        y = 6 + OmikujiPaper.H * scale / 2f;
        keepInView();
        hold(x, y);
    }

    // ------------------------------------------------------------------ 그리기

    /** 누르면 보일 면의 아이콘과 이름. */
    Component flipLabel() {
        return Component.empty().append(Component.literal(back ? "\uE000" : "\uE001").withStyle(s -> s.withFont(ICONS))).append(" ")
                .append(Component.translatable(back ? "omikuji.newyearcountdown.ui.front" : "omikuji.newyearcountdown.ui.back"));
    }

    Component zoomLabel() {
        return Component.translatable(zoomed() ? "omikuji.newyearcountdown.ui.whole" : "omikuji.newyearcountdown.ui.zoom");
    }

    /** 조작 안내 두 줄. bottom 은 아랫줄의 아래쪽. */
    void hints(GuiGraphicsExtractor ctx, Font font, int bottom) {
        note(ctx, font, Component.translatable("omikuji.newyearcountdown.ui.hint_zoom"), bottom - 20, 0xFFD8D0C0);
        note(ctx, font, Component.translatable("omikuji.newyearcountdown.ui.hint_move"), bottom - 9, 0xFFD8D0C0);
    }

    /** 단추 줄에 적는 한 줄. 크게 본 종이와 겹쳐도 읽히게 바탕을 깐다. */
    void note(GuiGraphicsExtractor ctx, Font font, Component text, int y, int color) {
        int left = buttonX();
        ctx.fill(left - 3, y - 2, left + Math.max(BUTTON_W, font.width(text)) + 3, y + 9, 0xD0201C1A);
        ctx.text(font, text, left, y, color);
    }

    /** @param unroll 위에서 아래로 펼쳐진 정도 0~1 */
    void draw(GuiGraphicsExtractor ctx, Font font, OmikujiBook.Entry e, int extraNo, float alpha, float unroll) {
        step();
        float t = flipNanos == Long.MIN_VALUE ? 1f : Mth.clamp((System.nanoTime() - flipNanos) / 1.0e9f / FLIP_SECONDS, 0f, 1f);
        boolean showBack = t < 0.5f ? !back : back;
        float turn = Math.max(0.02f, Math.abs(Mth.cos(t * Mth.PI))), sy = scale * (0.06f + 0.94f * unroll);
        ctx.pose().pushMatrix();
        ctx.pose().translate(x, y - OmikujiPaper.H * (scale - sy) / 2f);
        ctx.pose().scale(scale * turn, sy);
        if (showBack) OmikujiPaper.drawBack(ctx, font, e, alpha, extraNo);
        else OmikujiPaper.draw(ctx, font, e, alpha, extraNo);
        ctx.pose().popMatrix();
    }
}
