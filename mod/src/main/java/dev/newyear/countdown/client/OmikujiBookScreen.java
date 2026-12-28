package dev.newyear.countdown.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** 받아 둔 오미쿠지를 다시 보는 보관함. 맨 왼쪽이 첫 뽑기이고 오른쪽으로 넘길수록 나중에 뽑은 종이. */
public class OmikujiBookScreen extends Screen {
    private int index;
    private final OmikujiPaperView view = new OmikujiPaperView();
    private final long openNanos = System.nanoTime();
    private long pageNanos = System.nanoTime();
    private Button prev, next, flip, zoom;

    public OmikujiBookScreen() {
        super(Component.translatable("omikuji.newyearcountdown.ui.book"));
    }

    @Override
    protected void init() {
        view.layout(width, height);
        int x = view.buttonX(), w = OmikujiPaperView.BUTTON_W;
        prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> go(-1)).bounds(x, height - 102, w / 2 - 2, 20).build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), b -> go(1)).bounds(x + w / 2 + 2, height - 102, w / 2 - 2, 20).build());
        flip = addRenderableWidget(Button.builder(view.flipLabel(), b -> flip()).bounds(x, height - 78, w, 20).build());
        zoom = addRenderableWidget(Button.builder(view.zoomLabel(), b -> zoom()).bounds(x, height - 54, w, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("omikuji.newyearcountdown.ui.close"), b -> onClose())
                .bounds(x, height - 30, w, 20).build());
        updateArrows();
    }

    /** 더 넘길 수 없는 쪽 화살표는 비활성화. */
    private void updateArrows() {
        int n = OmikujiBook.size();
        if (prev != null) prev.active = index > 0;
        if (next != null) next.active = index < n - 1;
    }

    private void go(int delta) {
        int n = OmikujiBook.size();
        if (n == 0) return;
        int target = Mth.clamp(index + delta, 0, n - 1);
        if (target != index) {
            index = target;
            pageNanos = System.nanoTime();
            view.reset();
            flip.setMessage(view.flipLabel());
        }
        updateArrows();
    }

    private void flip() {
        view.flip();
        flip.setMessage(view.flipLabel());
    }

    private void zoom() {
        view.toggleZoom();
        zoom.setMessage(view.zoomLabel());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        return event.button() == InputConstants.MOUSE_BUTTON_LEFT && view.press(event.x(), event.y());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return view.drag(event.x(), event.y()) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !view.release(event.x(), event.y())) return super.mouseReleased(event);
        zoom.setMessage(view.zoomLabel());
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        if (!view.scroll(mouseX, mouseY, dy)) return super.mouseScrolled(mouseX, mouseY, dx, dy);
        zoom.setMessage(view.zoomLabel());
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        if (keyCode == InputConstants.KEY_LEFT) { go(-1); return true; }
        if (keyCode == InputConstants.KEY_RIGHT) { go(1); return true; }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        int n = OmikujiBook.size();
        if (n > 0) drawPaper(ctx, n);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    private void drawPaper(GuiGraphicsExtractor ctx, int n) {
        float t = Mth.clamp((System.nanoTime() - Math.max(openNanos, pageNanos)) / 1.0e9f / 0.25f, 0f, 1f);
        float ease = 1f - (1f - t) * (1f - t);
        ctx.pose().pushMatrix();
        ctx.pose().translate(0, (1f - ease) * 14f);
        view.draw(ctx, font, OmikujiBook.display(index), OmikujiBook.extraNo(index), 0.3f + 0.7f * ease, 1f);
        ctx.pose().popMatrix();
        Component label = index == 0 ? Component.translatable("omikuji.newyearcountdown.ui.main")
                : Component.translatable("omikuji.newyearcountdown.ui.extra_page", index, n - 1);
        view.note(ctx, font, label, height - 114, index == 0 ? 0xFFF3D98A : 0xFFBFD3DA);
        view.hints(ctx, font, height - 122);
    }
}
