package dev.newyear.countdown.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.omikuji.OmikujiBlockEntity;
import dev.newyear.countdown.omikuji.OmikujiPackets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * 종이가 가득 든 상자를 뒤적여 한 장을 고르는 화면.
 * 꾹 누른 채 끌면 종이가 밀리고, 끌지 않고 누르면 그 종이를 집어 든다. 집은 종이는 펼치거나 도로 넣을 수 있다.
 * 펼치면 서버가 그 종이에 적혀 있던 운세를 보내 주고 {@link OmikujiResultScreen} 으로 넘어간다.
 */
public class OmikujiPickScreen extends Screen {
    private static final Identifier TRAY = texture("tray"), RIM = texture("tray_rim"), SLIPS = texture("slips");
    private static final int SHEET_W = 88, SHEET_H = 288, SLIP_PX_W = 88, SLIP_PX_H = 36, LOOKS = 8;
    /** 이만큼 움직이면 누른 것이 아니라 뒤적인 것이다 (GUI 단위). */
    private static final double DRAG = 3;
    private static final float LIFT_SECONDS = 0.28f, HELD_SCALE = 3f;
    private static final long NO_ANSWER_MS = 4000;

    private final BlockPos pos;
    private final OmikujiHeap heap;
    private float scale = 1f, ox, oy;
    private boolean pressed, rummaging;
    private double pressX, pressY, lastX, lastY;
    private long lastMove, lastRustle, lastFrame;
    private OmikujiHeap.Slip held;
    private long heldAt;
    private boolean opening, left;
    private long openingAt;
    private Button open, back;

    public OmikujiPickScreen(BlockPos pos, int layout, int count) {
        super(Component.translatable("omikuji.newyearcountdown.pick.title"));
        this.pos = pos;
        this.heap = new OmikujiHeap(layout, count);
    }

    private static Identifier texture(String name) {
        return ModReg.id("textures/gui/omikuji/" + name + ".png");
    }

    @Override
    protected void init() {
        scale = Math.min((width - 16) / OmikujiHeap.W, (height - 60) / OmikujiHeap.H);
        ox = (width - OmikujiHeap.W * scale) / 2f;
        oy = 26 + (height - 60 - OmikujiHeap.H * scale) / 2f;
        open = addRenderableWidget(Button.builder(Component.translatable("omikuji.newyearcountdown.pick.open"), b -> unfold())
                .bounds(width / 2 - 104, height - 26, 100, 20).build());
        back = addRenderableWidget(Button.builder(Component.translatable("omikuji.newyearcountdown.pick.back"), b -> putBack())
                .bounds(width / 2 + 4, height - 26, 100, 20).build());
        updateButtons();
    }

    private void updateButtons() {
        open.visible = back.visible = held != null && !opening;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ 고르기

    private void pickUp(OmikujiHeap.Slip s) {
        heap.take(s);
        held = s;
        heldAt = System.currentTimeMillis();
        rustle(1.35f, 0.9f);
        updateButtons();
    }

    private void putBack() {
        if (held == null || opening) return;
        heap.putBack(held);
        held = null;
        rustle(0.8f, 0.7f);
        updateButtons();
    }

    private void unfold() {
        if (held == null || opening) return;
        opening = true;
        openingAt = System.currentTimeMillis();
        ClientPlayNetworking.send(new OmikujiPackets.PickC2S(pos, held.index));
        rustle(0.65f, 1f);
        updateButtons();
    }

    /** 서버가 자리를 거뒀다 (너무 오래 골랐거나 뽑기대가 사라짐). 내가 종이를 골라서 끝난 것이면 결과를 기다린다. */
    void released(BlockPos where) {
        if (!where.equals(pos) || opening) return;
        giveUp();
    }

    private void giveUp() {
        left = true;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendOverlayMessage(Component.translatable("omikuji.newyearcountdown.pick.timeout"));
        onClose();
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(pos) instanceof OmikujiBlockEntity)) onClose();
        else if (opening && System.currentTimeMillis() - openingAt > NO_ANSWER_MS) giveUp();
    }

    @Override
    public void removed() {
        if (!opening && !left && Minecraft.getInstance().getConnection() != null) {
            left = true;
            ClientPlayNetworking.send(new OmikujiPackets.LeaveC2S(pos));
        }
        super.removed();
    }

    // ------------------------------------------------------------------ 입력

    private float ux(double mx) {
        return (float) (mx - ox) / scale;
    }

    private float uy(double my) {
        return (float) (my - oy) / scale;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (opening) return true;
        if (held != null) {
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && overHeld(event.x(), event.y())) unfold();
            else putBack();
            return true;
        }
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        pressed = true;
        rummaging = false;
        pressX = lastX = event.x();
        pressY = lastY = event.y();
        lastMove = System.nanoTime();
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!pressed) return super.mouseDragged(event, dx, dy);
        double mx = event.x(), my = event.y();
        if (!rummaging && Math.hypot(mx - pressX, my - pressY) < DRAG) return true;
        rummaging = true;
        long now = System.nanoTime();
        int moved = heap.stir(ux(mx), uy(my), (float) (mx - lastX) / scale, (float) (my - lastY) / scale, (now - lastMove) / 1.0e9f);
        lastX = mx;
        lastY = my;
        lastMove = now;
        long ms = System.currentTimeMillis();
        if (moved > 0 && ms - lastRustle > 130) {
            lastRustle = ms;
            rustle(0.9f + (float) Math.random() * 0.7f, 0.25f + Math.min(0.45f, moved / 60f));
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (pressed && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            boolean click = !rummaging;
            pressed = rummaging = false;       // 손을 뗐으니 다시 가리킨 종이가 들린다
            if (click) {
                OmikujiHeap.Slip s = heap.at(ux(event.x()), uy(event.y()));
                if (s != null) pickUp(s);
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (opening) return true;
        if (held != null && event.key() == InputConstants.KEY_ESCAPE) {
            putBack();
            return true;
        }
        return super.keyPressed(event);
    }

    private static void rustle(float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, pitch, volume));
    }

    // ------------------------------------------------------------------ 그리기

    private boolean overHeld(double mx, double my) {
        float k = heldScale();
        return Math.abs(mx - width / 2f) < OmikujiHeap.SLIP_W * k / 2 + 4 && Math.abs(my - heldY()) < OmikujiHeap.SLIP_H * k / 2 + 6;
    }

    private float heldScale() {
        return HELD_SCALE * scale;
    }

    private float heldY() {
        return oy + OmikujiHeap.H * scale / 2f;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        long ms = System.currentTimeMillis();
        heap.step(lastFrame == 0 ? 0 : Math.min(0.05f, (ms - lastFrame) / 1000f));
        lastFrame = ms;
        ctx.centeredText(font, title, width / 2, 8, 0xFFF3D98A);

        ctx.pose().pushMatrix();
        ctx.pose().translate(ox, oy);
        ctx.pose().scale(scale, scale);
        sheet(ctx, TRAY, 0xFFFFFFFF);
        OmikujiHeap.Slip over = held == null && !rummaging ? heap.at(ux(mouseX), uy(mouseY)) : null;
        for (OmikujiHeap.Slip s : heap.slips) slip(ctx, s, s.x, s.y, s.angle, 1f, s == over ? 0xFFFFE9A8 : 0xFFFFFFFF);
        // 가리킨 종이는 살짝 들려 어디까지가 한 장인지 보인다
        if (over != null) slip(ctx, over, over.x, over.y - 1.5f, over.angle, 1.08f, 0xB0FFF0C0);
        sheet(ctx, RIM, 0xFFFFFFFF);
        ctx.pose().popMatrix();

        if (held != null) drawHeld(ctx, ms);
        else ctx.centeredText(font, Component.translatable("omikuji.newyearcountdown.pick.hint"), width / 2, height - 20, 0xFFFFFFFF);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    private static void sheet(GuiGraphicsExtractor ctx, Identifier tex, int color) {
        int w = (int) OmikujiHeap.W, h = (int) OmikujiHeap.H;
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0, 0, w, h, w * 2, h * 2, w * 2, h * 2, color);
    }

    private static void slip(GuiGraphicsExtractor ctx, OmikujiHeap.Slip s, float x, float y, float angle, float k, int color) {
        ctx.pose().pushMatrix();
        ctx.pose().translate(x, y);
        ctx.pose().rotate(angle);
        ctx.pose().scale(k, k);
        ctx.blit(RenderPipelines.GUI_TEXTURED, SLIPS, -SLIP_PX_W / 4, -SLIP_PX_H / 4, 0, s.look % LOOKS * SLIP_PX_H,
                SLIP_PX_W / 2, SLIP_PX_H / 2, SLIP_PX_W, SLIP_PX_H, SHEET_W, SHEET_H, color);
        ctx.pose().popMatrix();
    }

    /** 집어 든 종이: 있던 자리에서 가운데로 떠오르고, 펼치기를 누르면 접힌 데가 벌어지며 세로로 늘어난다. */
    private void drawHeld(GuiGraphicsExtractor ctx, long ms) {
        float t = Mth.clamp((ms - heldAt) / 1000f / LIFT_SECONDS, 0f, 1f), e = 1 - (1 - t) * (1 - t);
        ctx.fill(0, 0, width, height, (int) (e * 0x90) << 24);
        float x = Mth.lerp(e, ox + held.x * scale, width / 2f), y = Mth.lerp(e, oy + held.y * scale, heldY());
        float turn = held.angle - (float) (Math.PI * 2 * Math.round(held.angle / (Math.PI * 2)));
        float angle = turn * (1 - e), k = Mth.lerp(e, scale, heldScale());
        float grow = 1f;
        if (opening) {
            float o = Mth.clamp((ms - openingAt) / 700f, 0f, 1f);
            grow = 1f + 2.2f * o * o;
            angle += 0.05f * (float) Math.sin(ms / 28.0) * (1 - o);
        } else {
            y += 1.5f * (float) Math.sin(ms / 420.0) * e;
        }
        ctx.pose().pushMatrix();
        ctx.pose().translate(x, y);
        ctx.pose().rotate(angle);
        ctx.pose().scale(k, k * grow);
        slip(ctx, held, 0, 0, 0, 1f, 0xFFFFFFFF);
        ctx.pose().popMatrix();
        ctx.centeredText(font, Component.translatable("omikuji.newyearcountdown.pick." + (opening ? "opening" : "held")),
                width / 2, (int) (heldY() - OmikujiHeap.SLIP_H * heldScale() * 0.5f * grow) - 16, 0xFFFFF1C8);
    }
}
