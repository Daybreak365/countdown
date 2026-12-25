package dev.newyear.countdown.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.DartsBlockEntity;
import dev.newyear.countdown.casino.DartsRules;
import dev.newyear.countdown.casino.DartsTable;
import dev.newyear.countdown.casino.MatchTableEntity;
import dev.newyear.countdown.casino.PoolPackets;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/** 다트 클라이언트: 꾹 눌러 겨누고 놓아 던지기, 겨누는 동안 다가가 보이는 화면, 1인칭 손, 화면 표시. */
public final class DartsClient {
    private static final String K = "casino.newyearcountdown.darts.", M = "casino.newyearcountdown.match.";
    /** 이만큼도 안 누르고 떼면 던지지 않는다 (잘못 누른 것). */
    private static final double SHORT = 4;
    private static final double ZOOM = 0.52;

    private static BlockPos aiming;
    /** 겨누기 시작한 때. 고리가 빨리 바뀌므로 틱보다 잘게 잰다. */
    private static long aimNanos;
    /** 방금 놓은 자리 {x, y, 고리 반지름}: 왜 빗나갔는지 보이게 잠깐 남는다. */
    private static double[] left;
    private static BlockPos leftAt;
    private static long leftNanos = System.nanoTime() - 10_000_000_000L;
    private static long seed;
    private static boolean held;
    private static double zoom = 1;
    private static long zoomNanos;
    private static boolean turning;

    private DartsClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.DARTS.type, DartsRenderer::new);
        HudElementRegistry.addLast(ModReg.id("darts"), DartsClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> TableHover.of(Casino.DARTS) == null);
        ClientTickEvents.START_CLIENT_TICK.register(DartsClient::tick);
    }

    // ------------------------------------------------------------------ 겨누기

    /** 지금 내가 던질 차례이고 선 뒤에서 다트판을 보고 있는 기계 (아니면 null). */
    static DartsBlockEntity mine() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.player.isSpectator()) return null;
        DartsBlockEntity be = MatchTables.of(mc.player.getUUID(), DartsBlockEntity.class);
        return be != null && be.phase == DartsBlockEntity.THROW && be.myTurn(mc.player.getUUID()) && DartsTable.behindLine(be.local(mc.player.position())) ? be : null;
    }

    private static double[] looking(DartsBlockEntity be) {
        LocalPlayer p = Minecraft.getInstance().player;
        float pt = MatchTables.partial();
        Vec3 eye = p.getEyePosition(pt), l = be.local(eye), d = be.local(eye.add(p.getViewVector(pt))).subtract(l);
        double[] t = DartsTable.target(l, d);
        return t == null || Math.abs(t[0]) > 1.3 || t[1] < -1.1 || t[1] > 1.2 ? null : t;
    }

    /** 단추(아래쪽)를 보고 있으면 던지기가 아니라 단추를 누르는 것이다. */
    private static boolean onButton(DartsBlockEntity be) {
        TableHover<DartsBlockEntity> h = TableHover.of(Casino.DARTS);
        return h != null && h.be() == be && DartsTable.zone(h.at().x, h.at().y, h.at().z) != DartsTable.BOARD;
    }

    /** 다트가 클릭을 가져가는지: 던질 수 있는 동안의 좌·우클릭은 겨누기다. */
    public static boolean captures() {
        if (aiming != null) return true;
        DartsBlockEntity be = mine();
        return be != null && looking(be) != null && !onButton(be);
    }

    public static boolean isAiming() {
        return aiming != null;
    }

    static boolean aimingAt(DartsBlockEntity be) {
        return aiming != null && be.getBlockPos().equals(aiming);
    }

    static double heldFor() {
        return (System.nanoTime() - aimNanos) / 5e7;
    }

    /** 방금 놓은 자리 {x, y, 고리 반지름, 지난 틱} (사라졌으면 null). */
    static double[] thrown(DartsBlockEntity be) {
        double age = (System.nanoTime() - leftNanos) / 5e7;
        return left == null || age > 22 || !be.getBlockPos().equals(leftAt) ? null : new double[]{left[0], left[1], left[2], age};
    }

    /** 지금 조준점 (손 떨림을 더한 것). */
    static double[] point(DartsBlockEntity be) {
        double[] t = looking(be), s = DartsRules.sway(heldFor(), seed);
        return t == null ? null : new double[]{t[0] + s[0], t[1] + s[1]};
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            aiming = null;
            return;
        }
        boolean down = down(mc), sneak = false;
        // 누른 순간만: '웅크리기: 전환' 설정이면 눌린 채로 남아 있다. 볼링·포켓볼을 하는 동안은 그쪽이 SHIFT 로 나가므로 건드리지 않는다
        while (!MatchSession.isActive() && mc.options.keyShift.consumeClick()) sneak = true;
        DartsBlockEntity be = mine();
        if (aiming != null) {
            if (be == null || !be.getBlockPos().equals(aiming) || looking(be) == null || sneak || mc.gui.screen() != null) {
                cancel(mc);
            } else if (!down) release(mc, be);
        } else if (down && !held && be != null && looking(be) != null && !onButton(be) && mc.level.getGameTime() >= be.throwAt + DartsBlockEntity.NEXT) {
            aiming = be.getBlockPos().immutable();
            aimNanos = System.nanoTime();
            seed = mc.level.getRandom().nextLong();
            ClientPlayNetworking.send(new PoolPackets.DartAimC2S(aiming, true));
        } else if (down && !held && be != null && looking(be) != null) return;   // 다음 다트를 쥐는 중: 누르고 있으면 쥐는 대로 겨눈다
        held = down;
    }

    private static boolean down(Minecraft mc) {
        return (mc.options.keyUse.isDown() || mc.options.keyAttack.isDown()) && mc.gui.screen() == null;
    }

    /** 매 프레임: 버튼을 놓은 순간의 고리로 던진다. */
    private static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (aiming == null || mc.player == null || mc.level == null || mc.gui.screen() != null || down(mc)) return;
        DartsBlockEntity be = mine();
        if (be != null && be.getBlockPos().equals(aiming)) release(mc, be);
    }

    private static void release(Minecraft mc, DartsBlockEntity be) {
        double[] at = point(be);
        double t = heldFor();
        if (t < SHORT || at == null) {
            cancel(mc);
            return;
        }
        ClientPlayNetworking.send(new PoolPackets.DartThrowC2S(aiming, (float) at[0], (float) at[1], (float) t));
        left = new double[]{at[0], at[1], DartsRules.spread(t)};
        leftAt = aiming;
        leftNanos = System.nanoTime();
        aiming = null;
    }

    private static void cancel(Minecraft mc) {
        ClientPlayNetworking.send(new PoolPackets.DartAimC2S(aiming, false));
        aiming = null;
        held = true;
    }

    // ------------------------------------------------------------------ 화면

    /** 시야각에 곱하는 배수: 겨누는 동안 다트판으로 다가간다. */
    public static float zoom() {
        frame();
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - zoomNanos) / 1e9);
        zoomNanos = now;
        // 다트가 꽂힐 때까지는 물러나지 않는다
        zoom += ((aiming != null || now - leftNanos < 700_000_000L ? ZOOM : 1) - zoom) * (1 - Math.exp(-dt * 11));
        if (aiming == null && zoom > 0.999) zoom = 1;
        return (float) zoom;
    }

    /** 다가가 보는 만큼 마우스도 느려진다. 처리했으면 true. */
    public static boolean turn(net.minecraft.world.entity.Entity e, double dx, double dy) {
        if (turning || zoom >= 0.999) return false;
        turning = true;
        try {
            e.turn(dx * zoom * 0.8, dy * zoom * 0.8);
        } finally {
            turning = false;
        }
        return true;
    }

    /** 1인칭 손: 다트를 쥔 오른손을 직접 그린다. 그렸으면 true. */
    public static boolean drawHand(PoseStack m, SubmitNodeCollector collector, AvatarRenderState st) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        DartsBlockEntity be = p == null ? null : MatchTables.of(p.getUUID(), DartsBlockEntity.class);
        if (be == null || !DartPose.ready(be, p) || st == null || st.skin == null) return false;
        double time = MatchTables.time(), k = DartPose.drawn(be, time), t = time - be.throwAt, out = DartPose.thrown(be, time);
        if (t >= 0 && t < DartPose.SNAP) k = 1 - out;
        double[] ready = {0.50, -0.46, -0.74}, drawn = {0.40, -0.36, -0.58}, thrown = {0.26, -0.24, -1.02}, o = new double[3];
        for (int i = 0; i < 3; i++) {
            double base = ready[i] + (drawn[i] - ready[i]) * k;
            o[i] = base + (thrown[i] - base) * out;
        }
        o[1] += Math.sin(time * 0.09) * 0.004;
        int light = LightCoordsUtil.getLightCoords(mc.level, p.blockPosition().above());
        m.pushPose();
        m.translate(o[0], o[1], o[2]);
        m.pushPose();
        m.rotate(Axis.XP.rotationDegrees((float) (14 * k - 34 * out)));
        m.rotate(Axis.YP.rotationDegrees(45));
        m.translate(-1, 3.6, 3.5);
        m.rotate(Axis.ZP.rotationDegrees(120));
        m.rotate(Axis.XP.rotationDegrees(200));
        m.rotate(Axis.YP.rotationDegrees(-135));
        m.translate(5.6, 0, 0);
        if (mc.getEntityRenderDispatcher().getRenderer(p) instanceof AvatarRenderer<?> r)
            r.renderRightHand(m, collector, light, st.skin.body().texturePath(), p.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE));
        m.popPose();
        if (DartPose.loaded(be, time)) {
            GeoBuffers b = new GeoBuffers();
            m.pushPose();
            m.translate(-0.20, 0.17 + 0.03 * k, -0.24);
            m.rotate(Axis.YP.rotationDegrees(180 + 4));
            m.rotate(Axis.XP.rotationDegrees((float) (-7 - 5 * k)));
            m.scale(0.95f, 0.95f, 0.95f);
            DartsRenderer.dart(b, m, light, 0);
            m.popPose();
            b.flush(collector);
        }
        m.popPose();
        return true;
    }

    // ------------------------------------------------------------------ 글

    /** 맞힌 곳의 이름 (T20 · D16 · 불). */
    static Component name(int base, int mult) {
        if (base == 0) return Component.translatable(K + "miss");
        if (base == 25) return Component.translatable(K + (mult == 2 ? "bullseye" : "bull"));
        return Component.literal((mult == 3 ? "T" : mult == 2 ? "D" : "") + base);
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null || MatchSession.isActive()) return;
        DartsBlockEntity my = MatchTables.of(mc.player.getUUID(), DartsBlockEntity.class);
        if (my != null && my.playing() && my.local(mc.player.position()).length() < 9) {
            CasinoHud.corner(ctx, "darts", CasinoBank.chipValue(mc.player));
            playing(ctx, mc, my);
            return;
        }
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof DartsBlockEntity be)) return;
        CasinoHud.corner(ctx, "darts", CasinoBank.chipValue(mc.player));
        TableHover<DartsBlockEntity> h = TableHover.of(Casino.DARTS);
        if (h == null || h.be() != be) return;
        Component hint = button(be, mc, DartsTable.zone(h.at().x, h.at().y, h.at().z));
        if (hint != null) PinballClient.lowHint(ctx, mc.font, hint);
    }

    private static Component button(DartsBlockEntity be, Minecraft mc, int zone) {
        boolean in = be.seat(mc.player.getUUID()) != null, play = be.playing();
        return switch (zone) {
            case DartsTable.TRAY -> Component.translatable("casino.newyearcountdown.hud.tray");
            case DartsTable.RULES -> Component.translatable(M + "hint.rules");
            case DartsTable.MINUS -> play ? null : Component.translatable(M + "hint.minus");
            case DartsTable.PLUS -> play ? null : Component.translatable(M + "hint.plus");
            case DartsTable.MODE -> play ? null : Component.translatable(K + "hint.mode." + be.mode);
            case DartsTable.JOIN -> play ? in ? Component.translatable(M + "quit_hint") : null : Component.translatable(M + (in ? "hint.leave" : "hint.join"));
            case DartsTable.START -> play ? null : be.seats.size() - (in ? 1 : 0) == 0 ? Component.translatable(K + "hint.solo") : Component.translatable(M + "hint.start");
            default -> null;
        };
    }

    private static void playing(GuiGraphicsExtractor ctx, Minecraft mc, DartsBlockEntity be) {
        var font = mc.font;
        int cx = ctx.guiWidth() / 2;
        MatchTableEntity.Seat a = be.active();
        if (a == null) return;
        boolean mine = be.myTurn(mc.player.getUUID());
        // 위: 지금 던지는 사람의 점수와 이번 차례의 다트 셋
        Component line = Component.translatable(K + "hud.score", mine ? Component.translatable(K + "me") : a.name, be.scores[be.turn], be.round + 1, DartsRules.rounds(be.mode));
        int hw = Math.max(74, font.width(line) / 2 + 8);
        ctx.fill(cx - hw, 8, cx + hw, 36, 0xE0101418);
        ctx.centeredText(font, line, cx, 12, 0xFFFFE9A8);
        for (int i = 0; i < DartsRules.DARTS; i++) {
            int x = cx + (i - 1) * 48;
            Component t = i < be.darts.size() ? name(be.darts.get(i).base(), be.darts.get(i).mult()) : Component.literal("·");
            ctx.centeredText(font, t, x, 24, i < be.darts.size() ? 0xFFFFFFFF : 0xFF6F7C89);
        }
        TableHover<DartsBlockEntity> h = TableHover.of(Casino.DARTS);
        Component hint = h != null && h.be() == be ? button(be, mc, DartsTable.zone(h.at().x, h.at().y, h.at().z)) : null;
        if (hint == null && be.phase == DartsBlockEntity.SHOW) hint = be.bust ? Component.translatable(K + "bust") : Component.translatable(K + "sum", be.turnPoints());
        if (hint == null && !mine) hint = Component.translatable(M + "turn_of", a.name);
        if (hint == null && be.phase == DartsBlockEntity.THROW) {
            double t = heldFor();
            hint = aiming != null ? Component.translatable(K + (t < DartsRules.HOLD ? "hint.release" : "hint.tired"))
                    : mine() == null ? Component.translatable(K + "line") : Component.translatable(K + "hint.throw");
        }
        if (hint == null) return;
        MutableComponent c = hint.copy();
        if (aiming == null) {
            PinballClient.lowHint(ctx, font, c);
            return;
        }
        int w = font.width(c) / 2 + 5, y = ctx.guiHeight() - 82;
        ctx.fill(cx - w, y - 4, cx + w, y + 12, 0xA0101418);
        double t = heldFor();
        ctx.centeredText(font, c, cx, y, t < DartsRules.HOLD ? 0xFFE6ECF2 : 0xFFFF8A65);
    }
}
