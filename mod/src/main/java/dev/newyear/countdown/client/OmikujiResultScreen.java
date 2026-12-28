package dev.newyear.countdown.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 뽑은 운세를 보여 주는 화면. 종이가 펼쳐지고, 종이나 단추를 누르면 뒷면(신의 가르침)으로 뒤집힌다. "받기" 를 누르거나 화면을 닫으면
 * 종이가 화면 아래 인벤토리(핫바) 쪽으로 빨려 들어간다. 다시 보려면 인벤토리의 오미쿠지 칸을 누른다.
 */
public class OmikujiResultScreen extends Screen {
    private final OmikujiBook.Entry entry;
    private final int extraNo; // 0 = 첫 뽑기, 1.. = 추가 뽑기 회차
    private final long openNanos = System.nanoTime();
    private final OmikujiPaperView view = new OmikujiPaperView();
    private boolean collected;
    private Button flip;

    public OmikujiResultScreen(OmikujiBook.Entry entry, int extraNo) {
        super(Component.translatable("omikuji.newyearcountdown.ui.title"));
        this.entry = entry;
        this.extraNo = extraNo;
    }

    @Override
    protected void init() {
        view.layout(width, height);
        int x = view.buttonX(), w = OmikujiPaperView.BUTTON_W;
        flip = addRenderableWidget(Button.builder(flipLabel(view), b -> flip()).bounds(x, height - 54, w, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("omikuji.newyearcountdown.ui.collect"), b -> onClose())
                .bounds(x, height - 30, w, 20).build());
    }

    static Component flipLabel(OmikujiPaperView view) {
        return Component.translatable(view.back() ? "omikuji.newyearcountdown.ui.front" : "omikuji.newyearcountdown.ui.back");
    }

    private void flip() {
        view.flip();
        flip.setMessage(flipLabel(view));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !view.over(event.x(), event.y())) return false;
        flip();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        return view.scroll(dy) || super.mouseScrolled(mouseX, mouseY, dx, dy);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        float t = Mth.clamp((System.nanoTime() - openNanos) / 1.0e9f / 0.45f, 0f, 1f);
        float ease = 1f - (1f - t) * (1f - t) * (1f - t);
        view.draw(ctx, font, entry, extraNo, 0.4f + 0.6f * ease, ease);
        if (view.scrolls()) ctx.text(font, Component.translatable("omikuji.newyearcountdown.ui.scroll"), view.buttonX(), height - 68, 0xFFBFB6A6);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        if (!collected) {
            collected = true;
            OmikujiHud.startFlight(entry, extraNo, view.cx, view.cy(), view.scale);
        }
        super.onClose();
    }
}
