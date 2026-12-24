package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.jjan.JjanCatalog;
import dev.newyear.countdown.jjan.JjanPackets;
import dev.newyear.countdown.jjan.JjanRules;
import dev.newyear.countdown.jjan.JjanSession;
import dev.newyear.countdown.jjan.JjanTableEntity;
import dev.newyear.countdown.jjan.JjanTables;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * 짠 자리 화면 (웹 원작 #hud). 배경은 비워 두어 짠 시점({@link JjanCamera})이 그대로 보이고 마우스 커서가 나온다.
 * 잔을 꾹 누른 채 끌면 잔이 들려 커서를 따라오고, 놓으면 제자리로 돌아간다 (어디를 눌러도 잔을 잡는다: 원작처럼 잡은 자리와의 거리는 기억해 둔다).
 * 안주 접시를 누르면 한 입(남의 접시면 뺏어 먹기). 오른쪽 버튼으로 끌면 잠깐 둘러보고, 놓으면 돌아온다.
 * 아래 버튼 줄: 술 바꾸기 · 안주 · 마시기(가운데, 톡 누르면 한 모금, 꾹 누르면 차오르다 원샷) · 채우기.
 * 위: 왼쪽 일어나기·둘러보기·내 모습 숨기기/보이기, 오른쪽 짠 횟수와 취기 칸(해피아워면 그 아래 남은 시간). 많이 취하면 화면 가장자리가 붉게 어른거린다.
 * 키: Esc 게임 메뉴, 채팅·명령 키는 채팅, 웅크리기 키(Shift)는 일어나기, Enter·Space 는 마시기(꾹 = 원샷).
 */
public class JjanTableScreen extends Screen {
    // 원작 색 (style.css :root)
    static final int NIGHT = 0xFF1D140E, PAPER = 0xFFF4E7D0, PAPER2 = 0xFFEAD6B3, PAPER3 = 0xFFDCC39B, INK = 0xFF3B2A1F, INK_SOFT = 0xFF7A604A;
    static final int AMBER = 0xFFE9A54C, AMBER_DEEP = 0xFFC47A30, GLOW = 0xFFFFD99A;

    /** 누를 수 있는 칸. */
    private final class Button {
        int x, y, w, h;
        final String[] icon;
        Component label;
        final BooleanSupplier enabled;
        final Runnable action;
        final boolean warm;

        Button(String[] icon, Component label, boolean warm, BooleanSupplier enabled, Runnable action) {
            this.icon = icon;
            this.label = label;
            this.warm = warm;
            this.enabled = enabled;
            this.action = action;
        }

        boolean over(double mx, double my) {
            return JjanUi.inside(mx, my, x, y, w, h);
        }
    }

    private final List<Button> buttons = new ArrayList<>();
    private Button pick, anju, sip, refill, leave, lookBtn, selfBtn, lookDone;
    private boolean anjuOpen;
    private int trayX, trayY, trayW, trayH;
    /** 마시기를 누르기 시작한 시각 (0 = 안 누름), 원샷이 이미 나갔는지. */
    private long sipDown;
    private boolean shotFired;
    /** 오른쪽 버튼으로 둘러보는 중, 둘러보기 모드에서 왼쪽으로 끄는 중 (움직였는지). */
    private boolean peekDrag, lookDrag, lookMoved;
    private double lookStartX, lookStartY;
    private long openedNanos, bumpNanos, shotFlash;
    private int lastClinks = -1;
    private static boolean everGrabbed;
    /** HUD 배율과 그 배율로 본 화면 크기 (버튼 자리는 이 좌표로 잡는다). */
    private float ui = 1f;
    private int vw, vh;

    public JjanTableScreen() {
        super(Component.translatable("jjan.newyearcountdown.table_screen"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("jjan.newyearcountdown.hud2." + key, args);
    }

    private static JjanPackets.SeatSnap snap() {
        JjanClient.Seated me = JjanClient.mine();
        return me == null ? null : me.snap();
    }

    private static boolean ordered() {
        JjanPackets.SeatSnap s = snap();
        return s != null && s.glass() >= 0;
    }

    private static boolean idle() {
        JjanPackets.SeatSnap s = snap();
        return s != null && s.glass() >= 0 && s.action() == JjanSession.IDLE;
    }

    private static boolean canSip() {
        return idle() && snap().fill() > JjanRules.EMPTY;
    }

    @Override
    protected void init() {
        // 원작처럼 아래 버튼 줄이 화면 높이의 15% 쯤: GUI 배율이 커서 화면이 작으면 그만큼 줄여 그린다
        ui = Mth.clamp(height / 460f, 0.5f, 1f);
        vw = Math.round(width / ui);
        vh = Math.round(height / ui);
        if (openedNanos == 0) openedNanos = System.nanoTime();
        buttons.clear();
        pick = new Button(JjanIcons.BOTTLE, t("pick"), false, () -> !ordered() || idle(), () -> JjanClient.send(JjanPackets.SELECT, 0));
        anju = new Button(JjanIcons.ANJU, t("anju"), false, JjanTableScreen::ordered, () -> anjuOpen = !anjuOpen);
        sip = new Button(JjanIcons.SIP, t("sip"), true, JjanTableScreen::canSip, null);
        refill = new Button(JjanIcons.REFILL, t("refill"), false, () -> idle() && snap().fill() <= JjanRules.REFILL_FULL, () -> JjanClient.send(JjanPackets.REFILL, 0));
        // 아래 버튼 줄 (마시기가 한가운데, 조금 크다)
        int bw = 48, bh = 40, big = 62, bigH = 46, gap = 4;
        int total = bw * 3 + big + gap * 3, x = (vw - total) / 2, by = vh - 6;
        for (Button b : new Button[]{pick, anju, sip, refill}) {
            boolean isSip = b == sip;
            b.w = isSip ? big : bw;
            b.h = isSip ? bigH : bh;
            b.x = x;
            b.y = by - b.h;
            x += b.w + gap;
            buttons.add(b);
        }
        // 위 왼쪽: 일어나기, 둘러보기
        leave = new Button(null, t("leave"), false, () -> true, () -> JjanClient.send(JjanPackets.LEAVE, 0));
        leave.x = 6; leave.y = 6; leave.w = font.width(leave.label) + 12; leave.h = 16;
        lookBtn = new Button(JjanIcons.EYE, t("look"), false, () -> true, () -> JjanCamera.setLook(!JjanCamera.lookMode()));
        lookBtn.x = leave.x + leave.w + 4; lookBtn.y = 6; lookBtn.w = font.width(lookBtn.label) + 26; lookBtn.h = 16;
        // 내 모습 숨기기/보이기: 짠 시점에서 앉은 내 몸을 그릴지 (JjanSelf). 개인 설정에 남는다
        selfBtn = new Button(null, selfLabel(), false, () -> true, this::toggleSelf);
        selfBtn.x = lookBtn.x + lookBtn.w + 4; selfBtn.y = 6; selfBtn.w = font.width(selfBtn.label) + 12; selfBtn.h = 16;
        lookDone = new Button(null, t("look_done"), true, () -> true, () -> JjanCamera.setLook(false));
        lookDone.w = font.width(lookDone.label) + 12; lookDone.h = 16;
        // 안주 쟁반: 버튼 줄 위
        int n = JjanCatalog.get().anju().size(), cols = Math.min(7, Math.max(1, n));
        trayW = cols * 22 + 8;
        trayH = ((n + cols - 1) / cols) * 22 + 20;
        trayX = (vw - trayW) / 2;
        trayY = vh - 6 - bigH - 8 - trayH;
    }

    // ------------------------------------------------------------------ 입력

    private static Component selfLabel() {
        return t(ClientConfig.get().jjanShowSelf ? "self_hide" : "self_show");
    }

    private void toggleSelf() {
        ClientConfig.get().jjanShowSelf = !ClientConfig.get().jjanShowSelf;
        ClientConfig.save();
        selfBtn.label = selfLabel();
        selfBtn.w = font.width(selfBtn.label) + 12;
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    private Button buttonAt(double mx, double my) {
        for (Button b : buttons) if (b.over(mx, my)) return b;
        if (leave.over(mx, my)) return leave;
        if (lookBtn.over(mx, my)) return lookBtn;
        if (selfBtn.over(mx, my)) return selfBtn;
        if (JjanCamera.lookMode() && lookDone.over(mx, my)) return lookDone;
        return null;
    }

    private int anjuAt(double mx, double my) {
        int n = JjanCatalog.get().anju().size(), cols = Math.min(7, Math.max(1, n));
        double lx = mx - trayX - 4, ly = my - trayY - 16;
        if (lx < 0 || ly < 0) return -1;
        int c = (int) (lx / 22), r = (int) (ly / 22);
        int i = r * cols + c;
        return c < cols && i < n && lx - c * 22 < 21 && ly - r * 22 < 21 ? i : -1;
    }

    /** 커서 아래 안주 접시의 자리 (-1 = 없음). 원작처럼 접시를 눌러 먹는다. */
    private static int plateAt(double mx, double my) {
        Minecraft mc = Minecraft.getInstance();
        JjanClient.Seated me = JjanClient.mine();
        if (me == null || mc.level == null || !(mc.level.getBlockEntity(me.pos()) instanceof JjanTableEntity be) || be.clientSnap == null) return -1;
        double[] p = JjanClient.onPlane(be, mx, my, 0.06);
        if (p == null) return -1;
        JjanCatalog cat = JjanCatalog.get();
        JjanTables.Def def = be.def();
        int best = -1;
        double bestD = JjanAnjuFx.PICK_RADIUS * JjanAnjuFx.PICK_RADIUS;
        for (JjanPackets.SeatSnap s : be.clientSnap.seats()) {
            if (JjanAnjuFx.of(cat, s) == null || s.anju() <= 0 || s.seat() < 0 || s.seat() >= def.seats.size()) continue;
            double[] at = def.anju(s.seat());
            double d = (at[0] - p[0]) * (at[0] - p[0]) + (at[1] - p[1]) * (at[1] - p[1]);
            if (d < bestD) { bestD = d; best = s.seat(); }
        }
        return best;
    }

    /** 커서 아래 같이 마실 수 있는 사발(스콜피온 볼)의 자리 (-1 = 없음). 내 사발은 빼고, 빈 사발도 뺀다. */
    private static int bowlAt(double mx, double my) {
        Minecraft mc = Minecraft.getInstance();
        JjanClient.Seated me = JjanClient.mine();
        if (me == null || mc.level == null || !(mc.level.getBlockEntity(me.pos()) instanceof JjanTableEntity be) || be.clientSnap == null) return -1;
        double[] p = JjanClient.onPlane(be, mx, my, 0.12);
        if (p == null) return -1;
        JjanCatalog cat = JjanCatalog.get();
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (JjanPackets.SeatSnap s : be.clientSnap.seats()) {
            if (s.seat() == me.snap().seat() || s.fill() <= JjanRules.EMPTY) continue;
            JjanCatalog.Look look = JjanFx.look(cat, s);
            JjanCatalog.Glass g = JjanClient.glassOf(s);
            if (look == null || g == null || !look.is("share")) continue;
            double[] at = JjanClient.glassAt(be, s);
            double reach = (g.rimR() + 1.5) * JjanRules.GLASS_SCALE;
            double d = (at[0] - p[0]) * (at[0] - p[0]) + (at[2] - p[1]) * (at[2] - p[1]);
            if (d < reach * reach && d < bestD) { bestD = d; best = s.seat(); }
        }
        return best;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int button = event.button();
        if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            peekDrag = true;
            return true;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double ux = mx / ui, uy = my / ui;   // HUD 좌표
        if (anjuOpen) {
            int a = anjuAt(ux, uy);
            if (a >= 0) {
                click();
                JjanClient.send(JjanPackets.ANJU, a);
                anjuOpen = false;
                return true;
            }
            if (!JjanUi.inside(ux, uy, trayX, trayY, trayW, trayH) && buttonAt(ux, uy) != anju) {
                anjuOpen = false;
                return true;
            }
        }
        Button b = buttonAt(ux, uy);
        if (b != null) {
            if (!b.enabled.getAsBoolean()) return true;
            click();
            if (b == sip) {
                sipDown = System.nanoTime();
                shotFired = false;
            } else {
                b.action.run();
            }
            return true;
        }
        if (JjanCamera.lookMode()) {
            lookDrag = true;
            lookMoved = false;
            lookStartX = mx;
            lookStartY = my;
            return true;
        }
        if (dev.newyear.countdown.client.cigar.CigarClient.click(JjanCamera.ray(mx, my))) return true;
        if (tap(mx, my)) return true;
        int bowl = bowlAt(mx, my);
        if (bowl >= 0) {
            JjanClient.send(JjanPackets.SHARE, bowl);
            return true;
        }
        if (JjanClient.grab(mx, my)) {
            everGrabbed = true;
            return true;
        }
        return true;
    }

    /** 누른 자리에 안주 접시가 있으면 한 입 (남의 접시면 뺏어 먹기). */
    private static boolean tap(double mx, double my) {
        int plate = plateAt(mx, my);
        if (plate < 0) return false;
        JjanClient.send(JjanPackets.EAT, plate);
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (peekDrag && event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            JjanCamera.drag(dx * guiScale(), dy * guiScale(), true);
            return true;
        }
        if (lookDrag && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (Math.hypot(event.x() - lookStartX, event.y() - lookStartY) > 3) lookMoved = true;
            JjanCamera.drag(dx * guiScale(), dy * guiScale(), false);
            return true;
        }
        JjanClient.moveCursor(event.x(), event.y());
        return true;
    }

    private static double guiScale() {
        return Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            peekDrag = false;
            JjanCamera.endPeek();
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (lookDrag) {
                lookDrag = false;
                if (!lookMoved) tap(event.x(), event.y());
            }
            JjanClient.release();
            releaseSip();
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        JjanCamera.zoom(sy);
        return true;
    }

    /** 마시기를 놓았다: 원샷이 아직 안 나갔으면 한 모금. */
    private void releaseSip() {
        if (sipDown == 0) return;
        if (!shotFired && canSip()) JjanClient.send(JjanPackets.SIP, 0);
        sipDown = 0;
    }

    private float sipHold() {
        return sipDown == 0 ? 0f : (float) Math.min(1.0, (System.nanoTime() - sipDown) / 1e9 / JjanRules.HOLD_FOR_SHOT);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        Minecraft mc = Minecraft.getInstance();
        int key = event.key();
        if (key == InputConstants.KEY_ESCAPE) {
            if (anjuOpen) { anjuOpen = false; return true; }
            if (JjanCamera.lookMode()) { JjanCamera.setLook(false); return true; }
            // 게임 메뉴는 화면이 없을 때만 열린다: 짠 화면을 잠깐 닫고 연다 (메뉴를 닫으면 짠 화면이 다시 열린다)
            mc.gui.setScreen(null);
            mc.pauseGame(false);
            return true;
        }
        if (mc.options.keyChat.matches(event)) {
            mc.gui.openChatScreen(ChatComponent.ChatMethod.MESSAGE);
            return true;
        }
        if (mc.options.keyCommand.matches(event)) {
            mc.gui.openChatScreen(ChatComponent.ChatMethod.COMMAND);
            return true;
        }
        if (dev.newyear.countdown.client.cigar.CigarClient.screenKey(event, true)) return true;
        if (mc.options.keyShift.matches(event)) {
            JjanClient.send(JjanPackets.LEAVE, 0);
            return true;
        }
        if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_SPACE || key == InputConstants.KEY_NUMPADENTER) && sipDown == 0 && canSip()) {
            sipDown = System.nanoTime();
            shotFired = false;
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (dev.newyear.countdown.client.cigar.CigarClient.screenKey(event, false)) return true;
        int key = event.key();
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_SPACE || key == InputConstants.KEY_NUMPADENTER) {
            releaseSip();
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public void tick() {
        super.tick();
        if (!JjanClient.seated()) {
            Minecraft.getInstance().gui.setScreen(null);
            return;
        }
        // 꾹 누르고 있으면 원샷 (원작: 0.85초)
        if (sipDown != 0 && !shotFired && sipHold() >= 1f) {
            shotFired = true;
            shotFlash = System.nanoTime();
            if (canSip()) JjanClient.send(JjanPackets.SHOT, 0);
        }
        if (sipDown != 0 && !canSip() && !shotFired) sipDown = 0;
    }

    @Override
    public void removed() {
        JjanClient.release();
        JjanCamera.endPeek();
        super.removed();
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        // 비워 둔다: 짠 시점이 그대로 보인다
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int rawX, int rawY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        float level = mc.player == null ? 0f : JjanClient.intox(mc.player.getUUID());
        drunkEdges(ctx, level);
        super.extractRenderState(ctx, rawX, rawY, delta);
        JjanPackets.SeatSnap s = snap();
        long now = System.nanoTime();
        // 안주 접시는 화면 좌표 그대로 (월드 광선), 버튼은 HUD 배율 좌표로
        int plate = JjanCamera.lookMode() || JjanClient.holding() ? -1 : plateAt(rawX, rawY);
        int bowl = plate >= 0 || JjanCamera.lookMode() || JjanClient.holding() ? -1 : bowlAt(rawX, rawY);
        int mouseX = Math.round(rawX / ui), mouseY = Math.round(rawY / ui);
        ctx.pose().pushMatrix();
        ctx.pose().scale(ui, ui);

        // 위: 새해 카운트다운 판이 같은 구석에 있으면 그 아래로 비켜 선다
        int topL = 6, topR = 10;
        int[] cd = CountdownHud.lastRect;
        if (cd != null && cd[1] < height / 3) {
            int bottom = Math.round((cd[1] + cd[3]) / ui) + 4;
            if (cd[0] < (selfBtn.x + selfBtn.w) * ui) topL = Math.max(topL, bottom);
            if (cd[0] + cd[2] > width - 90 * ui) topR = Math.max(topR, bottom);
        }
        leave.y = lookBtn.y = selfBtn.y = topL;

        // 오른쪽 위: 짠 횟수, 취기
        int clinks = s == null ? 0 : s.clinks();
        if (lastClinks >= 0 && clinks > lastClinks) bumpNanos = now;
        lastClinks = clinks;
        counter(ctx, vw - 10, topR, clinks, (now - bumpNanos) / 1e9f);
        tipsy(ctx, vw - 10, topR + 26, level);
        if (JjanClient.happy()) {
            Component badge = Component.translatable("jjan.newyearcountdown.happy.badge", JjanClient.happyClock());
            int w = font.width(badge) + 10;
            panel(ctx, vw - 10 - w, topR + 40, w, 15, INK);
            ctx.text(font, badge, vw - 5 - w, topR + 43, GLOW, false);
        }
        hunger(ctx, vw - 10, topR + (JjanClient.happy() ? 58 : 42));

        // 위 왼쪽
        smallButton(ctx, leave, mouseX, mouseY);
        smallButton(ctx, lookBtn, mouseX, mouseY);
        smallButton(ctx, selfBtn, mouseX, mouseY);
        if (JjanCamera.lookMode()) {
            Component a = t("look_help");
            int w = font.width(a) + lookDone.w + 22, x = (vw - w) / 2, y = topL + 24;
            panel(ctx, x, y, w, 22, 0xA81D140E);
            ctx.text(font, a, x + 8, y + 7, PAPER, false);
            lookDone.x = x + w - lookDone.w - 4;
            lookDone.y = y + 3;
            smallButton(ctx, lookDone, mouseX, mouseY);
        }

        // 안내 (원작 .hint): 처음 앉았을 때, 술이 없을 때, 안주 접시를 가리킬 때
        Component hint = null;
        float alpha = 1f;
        if (s != null && s.glass() < 0) {
            hint = t("hint_order");
        } else if (s != null && !everGrabbed && !JjanCamera.lookMode()) {
            alpha = Mth.clamp((14f - (now - openedNanos) / 1e9f) / 1.5f, 0f, 1f);
            if (alpha > 0.02f) hint = t("hint_drag");
        }
        if (plate >= 0 && s != null) {
            hint = t(plate == s.seat() ? "hint_eat" : "hint_steal");
            alpha = 1f;
        } else if (bowl >= 0 && s != null) {
            hint = t("hint_share");
            alpha = 1f;
        }
        if (hint != null && alpha > 0.02f) {
            int w = Math.min(vw - 32, font.width(hint) + 20), x = (vw - w) / 2, y = (int) (vh * 0.3f);
            int a = (int) (0xA8 * alpha) << 24;
            panel(ctx, x, y, w, 20, a | 0x1D140E);
            ctx.centeredText(font, hint, vw / 2, y + 6, ((int) (255 * alpha) << 24) | (PAPER & 0xFFFFFF));
        }

        // 아래: 버튼 줄
        for (Button b : buttons) actButton(ctx, b, mouseX, mouseY, now);
        if (anjuOpen) tray(ctx, mouseX, mouseY, s);
        ctx.pose().popMatrix();
    }

    private static final Identifier FOOD_EMPTY = Identifier.withDefaultNamespace("hud/food_empty"), FOOD_HALF = Identifier.withDefaultNamespace("hud/food_half"),
            FOOD_FULL = Identifier.withDefaultNamespace("hud/food_full");

    /** 배고픔: 이 화면에서는 바닐라 막대를 숨기므로, 안주와 술로 차는 것이 보이게 같은 그림으로 작게 보여 준다. */
    private void hunger(GuiGraphicsExtractor ctx, int right, int y) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null || !mc.gameMode.canHurtPlayer()) return;
        int food = mc.player.getFoodData().getFoodLevel();
        panel(ctx, right - 87, y, 87, 13, 0xA81D140E);
        for (int i = 0; i < 10; i++) {
            int x = right - 12 - i * 8;
            ctx.blitSprite(RenderPipelines.GUI_TEXTURED, FOOD_EMPTY, x, y + 2, 9, 9);
            if (i * 2 + 1 <= food) ctx.blitSprite(RenderPipelines.GUI_TEXTURED, i * 2 + 1 < food ? FOOD_FULL : FOOD_HALF, x, y + 2, 9, 9);
        }
    }

    /** 원작 .btn: 종이 판에 잉크 테두리, 아래쪽 그림자. 누르면 2픽셀 내려간다. warm 은 호박색. */
    private void paper(GuiGraphicsExtractor ctx, int x, int y, int w, int h, boolean warm, boolean on, boolean hover, boolean down) {
        if (down) y += 1;
        int face = !on ? PAPER3 : warm ? AMBER : hover ? 0xFFFFF4DC : PAPER;
        int shade = !on ? 0xFFC9AE86 : warm ? AMBER_DEEP : PAPER3;
        ctx.fill(x + 1, y, x + w - 1, y + h, INK);
        ctx.fill(x, y + 1, x + w, y + h - 1, INK);
        ctx.fill(x + 1, y + 1, x + w - 1, y + h - 1, face);
        if (!down) ctx.fill(x + 1, y + h - 3, x + w - 1, y + h - 1, shade);
    }

    private void panel(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int argb) {
        ctx.fill(x + 1, y, x + w - 1, y + h, argb);
        ctx.fill(x, y + 1, x + 1, y + h - 1, argb);
        ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
    }

    private void smallButton(GuiGraphicsExtractor ctx, Button b, int mx, int my) {
        boolean hover = b.over(mx, my);
        boolean pressed = b == lookBtn && JjanCamera.lookMode();
        paper(ctx, b.x, b.y, b.w, b.h, b.warm, !pressed || b.warm, hover, pressed);
        int tx = b.x + 6, ty = b.y + (b.h - 8) / 2 + (pressed ? 1 : 0);
        if (b.icon != null) {
            JjanIcons.draw(ctx, b.icon, b.x + 4, b.y + 2 + (pressed ? 1 : 0), 0.75f);
            tx = b.x + 20;
        }
        ctx.text(font, b.label, tx, ty, pressed ? INK_SOFT : INK, false);
    }

    /** 아래 큰 버튼 (원작 .btn.act): 픽셀 아이콘 + 이름. 마시기는 꾹 누르면 아래부터 차오른다. */
    private void actButton(GuiGraphicsExtractor ctx, Button b, int mx, int my, long now) {
        boolean on = b.enabled.getAsBoolean(), hover = on && b.over(mx, my);
        boolean down = b == sip && sipDown != 0;
        boolean isSip = b == sip;
        int y = b.y;
        if (isSip && now - shotFlash < 360_000_000L) y -= 2;   // 원샷: 꿀꺽 튄다
        paper(ctx, b.x, y, b.w, b.h, isSip && on, on, hover, down);
        int oy = down ? 1 : 0;
        if (isSip && down) {
            // 차오르는 줄무늬 (원작 .hold)
            float k = sipHold();
            int fh = Math.round((b.h - 2) * k), top = y + oy + b.h - 1 - fh;
            for (int yy = top; yy < y + oy + b.h - 1; yy++) {
                int stripe = ((y + oy + b.h - 1 - yy) / 3) % 2 == 0 ? 0xFFB9631F : 0xFFC8712A;
                ctx.fill(b.x + 1, yy, b.x + b.w - 1, yy + 1, stripe);
            }
            if (fh > 0) ctx.fill(b.x + 1, top, b.x + b.w - 1, top + 1, 0xFFFFF1D2);
        }
        float scale = isSip ? 1.25f : 1f;
        int iconSize = Math.round(16 * scale);
        JjanIcons.draw(ctx, b.icon, b.x + (b.w - iconSize) / 2, y + oy + 5, scale, on ? 1f : 0.45f);
        int ty = y + oy + 5 + iconSize + 3;
        ctx.centeredText(font, b.label, b.x + b.w / 2, ty, on ? INK : INK_SOFT);
        if (b == refill && on) {
            // 채우는 값: 비운 만큼 (버튼 위 모서리에 걸친 값표)
            JjanCatalog.Look look = JjanFx.look(JjanCatalog.get(), snap());
            int cost = look == null || look.is("tower") ? 0 : JjanRules.refillPrice(look.price(), snap().fill());
            if (cost > 0) {
                boolean free = JjanClient.happy();
                Component tag = free ? Component.translatable("jjan.newyearcountdown.happy.free") : Component.literal("\ue9a3" + CasinoChips.format(cost));
                int tw = font.width(tag) + 6, tx = b.x + b.w - tw + 3;
                panel(ctx, tx, y - 7, tw, 13, INK);
                ctx.text(font, tag, tx + 3, y - 5, free ? GLOW : 0xFFFFFFFF, false);
            }
        }
        if (isSip && b.h > 40) {
            Component tip = t("sip_tip");
            ctx.pose().pushMatrix();
            ctx.pose().translate(b.x + b.w / 2f, ty + 10);
            ctx.pose().scale(0.6f, 0.6f);
            ctx.centeredText(font, tip, 0, 0, on ? 0xFF6A4320 : INK_SOFT);
            ctx.pose().popMatrix();
        }
    }

    /** 원작 .counter: "짠" 작은 글자와 큰 숫자 (오르면 잠깐 커진다). 오른쪽 끝이 right. */
    private void counter(GuiGraphicsExtractor ctx, int right, int y, int clinks, float sinceBump) {
        String num = Integer.toString(clinks);
        float pop = sinceBump < 0.26f ? 1f + 0.35f * (float) Math.sin(Math.PI * Math.min(1f, sinceBump / 0.26f)) : 1f;
        int nw = font.width(num);
        // 숫자는 2배 크기, 오른쪽 끝을 맞추고 가운데를 축으로 톡 커진다
        float cx = right - nw, cy = y + 8;
        ctx.pose().pushMatrix();
        ctx.pose().translate(cx, cy);
        ctx.pose().scale(2f * pop, 2f * pop);
        ctx.text(font, num, -nw / 2, -4, GLOW, true);
        ctx.pose().popMatrix();
        Component label = t("counter");
        ctx.text(font, label, right - nw * 2 - 4 - font.width(label), y + 9, PAPER3, true);
    }

    /** 원작 .tipsy: 단계 이름과 다섯 칸. */
    private void tipsy(GuiGraphicsExtractor ctx, int right, int y, float level) {
        int stage = JjanRules.stage(level);
        int cells = Math.min(5, (int) Math.ceil(level / 0.2 - 0.001));
        int x = right - 5 * 7;
        for (int i = 0; i < 5; i++) {
            int cx = x + i * 7;
            ctx.fill(cx, y, cx + 6, y + 9, NIGHT);
            int fill = i >= cells ? 0xFF4A3A2C : stage >= 4 ? 0xFFD8413A : stage >= 3 ? 0xFFE0763A : AMBER;
            ctx.fill(cx + 1, y + 1, cx + 5, y + 8, fill);
        }
        Component name = JjanClient.stageName(level);
        ctx.text(font, name, x - 5 - font.width(name) + 1, y + 1 + 1, NIGHT, false);
        ctx.text(font, name, x - 5 - font.width(name), y + 1, stage >= 3 ? 0xFFFFB08A : PAPER3, false);
    }

    /** 안주 쟁반: 14 가지를 마인크래프트 음식 아이콘으로. 가리키면 톡 커지고, 지금 접시에 놓인 것은 테두리로 표시한다. */
    private void tray(GuiGraphicsExtractor ctx, int mx, int my, JjanPackets.SeatSnap s) {
        List<JjanCatalog.Anju> all = JjanCatalog.get().anju();
        int cols = Math.min(7, Math.max(1, all.size()));
        paper(ctx, trayX, trayY, trayW, trayH, false, true, false, false);
        int hover = anjuAt(mx, my), current = s == null ? -1 : s.anjuId();
        int shown = hover >= 0 ? hover : current;
        Component head = shown >= 0 && shown < all.size() ? Component.literal(all.get(shown).name()) : t("anju_head");
        ctx.text(font, head, trayX + 6, trayY + 5, INK, false);
        for (int i = 0; i < all.size(); i++) {
            int x = trayX + 4 + (i % cols) * 22, y = trayY + 16 + (i / cols) * 22;
            boolean sel = i == current, hov = i == hover;
            ctx.fill(x, y, x + 21, y + 21, hov ? 0xFFFFF4DC : sel ? PAPER2 : PAPER);
            float k = hov ? 1.125f : 1f, half = 8f * k;
            if (!JjanFoodIcons.draw(ctx, all.get(i).id(), x + 10.5f - half, y + 10.5f - half, k)) {
                JjanUi.anjuIcon(ctx, all.get(i), x + 10.5f, y + 10.5f, 19f);   // 그림이 없는 새 안주
            }
            ctx.outline(x, y, 21, 21, sel ? INK : hov ? AMBER_DEEP : PAPER3);
        }
    }

    /** 취하면 화면 가장자리가 붉게 어른거린다 (원작 .drunk-fx). */
    private void drunkEdges(GuiGraphicsExtractor ctx, float level) {
        float k = Mth.clamp((level - 0.3f) / 0.9f, 0f, 1f) * (JjanClient.reduced ? 0.5f : 1f);
        if (k <= 0.01f) return;
        float pulse = 0.85f + 0.15f * (float) Math.sin(System.nanoTime() / 1e9 * Math.PI * 2 / 5);
        int band = Math.max(24, Math.min(width, height) / 4);
        int steps = 12;
        for (int i = 0; i < steps; i++) {
            float u = 1f - i / (float) steps;
            int a = (int) (200 * k * pulse * u * u);
            if (a <= 0) continue;
            int col = (a << 24) | 0x60101E;
            int d0 = i * band / steps, d1 = (i + 1) * band / steps;
            ctx.fill(0, d0, width, d1, col);
            ctx.fill(0, height - d1, width, height - d0, col);
            ctx.fill(d0, d1, d1, height - d1, col);
            ctx.fill(width - d1, d1, width - d0, height - d1, col);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    static Font font(Minecraft mc) {
        return mc.font;
    }
}
