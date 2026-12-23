package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.BowlBlockEntity;
import dev.newyear.countdown.casino.BowlPackets;
import dev.newyear.countdown.casino.BowlRules;
import dev.newyear.countdown.casino.BowlSim;
import dev.newyear.countdown.casino.BowlTable;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.MatchTableEntity;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** 볼링 클라이언트: 렌더러 등록, 공을 잡는 때, 공과 핀 소리, 점수표와 놓는 때를 보여 주는 화면. */
public final class BowlClient {
    private static final String K = "casino.newyearcountdown.bowl.", M = "casino.newyearcountdown.match.";
    /** 스스로 공을 잡게 한 판 (한 번만: 나간 사람을 다시 끌어오지 않는다). */
    private static BlockPos joined;
    private static boolean wasUse;

    private BowlClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.BOWL.type, BowlRenderer::new);
        HudElementRegistry.addLast(ModReg.id("bowl"), BowlClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> !BowlSession.viewing() && TableHover.of(Casino.BOWL) == null);
        ClientTickEvents.START_CLIENT_TICK.register(BowlClient::tick);
        ClientTickEvents.END_CLIENT_TICK.register(BowlSession::follow);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> {
            BowlSession.clear();
            BowlPose.clear();
            joined = null;
        }));
        ClientPlayNetworking.registerGlobalReceiver(BowlPackets.AimS2C.ID, (a, ctx) -> {
            if (ctx.client().level == null || !(ctx.client().level.getBlockEntity(a.pos()) instanceof BowlBlockEntity be) || be.phase != BowlBlockEntity.AIM) return;
            be.aimX = a.x();
            be.aimSlope = a.slope();
            be.aimSpin = a.spin();
            be.stance = a.stance();
            be.runAt = a.runAt();
        });
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        if (BowlSession.isActive()) {
            BowlSession.tick(mc);
            return;
        }
        BowlBlockEntity be = MatchTables.of(mc.player.getUUID(), BowlBlockEntity.class);
        if (be == null || !be.playing()) {
            joined = null;
            return;
        }
        if (mc.player.distanceToSqr(be.world(0, 0, 0)) > 36 || mc.gui.screen() != null || mc.player.isPassenger()) return;
        if (!be.getBlockPos().equals(joined)) {
            joined = be.getBlockPos().immutable();
            BowlSession.start(be);
            return;
        }
        TableHover<BowlBlockEntity> h = TableHover.of(Casino.BOWL);
        if (h != null && h.be() == be && BowlTable.zone(h.at().x, h.at().y, h.at().z) == BowlTable.LANE && mc.options.keyUse.isDown() && !wasUse) BowlSession.start(be);
        wasUse = mc.options.keyUse.isDown();
    }

    // ------------------------------------------------------------------ 소리

    /** 굴러가는 동안 지나간 부딪침의 소리 (그리는 쪽에서 부른다). land = 공이 레인에 닿는 틱. */
    static void sounds(BowlBlockEntity be, BowlSim sim, double t, double land) {
        Minecraft mc = Minecraft.getInstance();
        if (be.heard == 0 && t >= land) {
            be.heard = 1;
            if (t < land + 8) {
                play(mc, be, sim.x[0], sim.z[0], Casino.BOWL_DROP, 0.55f + (float) Math.min(0.45, land * 0.06), 1f);
                play(mc, be, sim.x[0], Math.max(-4, sim.z[0]), Casino.BOWL_ROLL, 0.8f, 1f);
            }
        }
        if (be.heard == 0) return;
        int n = 0;
        for (; be.heard - 1 < sim.hits.size() && sim.hits.get(be.heard - 1).at() <= t; be.heard++) {
            BowlSim.Hit h = sim.hits.get(be.heard - 1);
            if (t - h.at() > 8) continue;   // 안 보이는 동안 지나간 것
            float v = (float) Math.min(1, 0.12 + h.force() * 0.22);
            switch (h.kind()) {
                case BowlSim.GUTTER_IN -> play(mc, be, h.x(), h.z(), Casino.BOWL_GUTTER, 0.9f, 1f);
                case BowlSim.PIT_IN -> play(mc, be, h.x(), h.z(), Casino.BOWL_PIT, 0.7f, 1f);
                case BowlSim.BALL_PIN -> {
                    // 첫 부딪침이 가장 크다: 핀이 많이 서 있을수록 우르르
                    boolean firstHit = true;
                    for (int i = 0; i < be.heard - 1; i++) firstHit &= sim.hits.get(i).kind() != BowlSim.BALL_PIN;
                    int up = Integer.bitCount(be.last.pins());
                    if (firstHit) play(mc, be, h.x(), h.z(), Casino.BOWL_CRASH, up > 5 ? 1f : 0.35f + 0.1f * up, up > 5 ? 1f : 1.12f);
                    else if (++n <= 4) play(mc, be, h.x(), h.z(), Casino.BOWL_PIN, v, 0.86f + 0.12f * (float) Math.random());
                }
                default -> {
                    if (++n <= 4 && h.force() > 0.6) play(mc, be, h.x(), h.z(), Casino.BOWL_PIN, v * (h.kind() == BowlSim.PIN_FLOOR ? 0.55f : 0.9f), (h.kind() == BowlSim.PIN_FLOOR ? 0.72f : 0.95f) + 0.2f * (float) Math.random());
                }
            }
        }
    }

    private static void play(Minecraft mc, BowlBlockEntity be, double x, double z, SoundEvent s, float volume, float pitch) {
        Vec3 p = be.world(x, BowlTable.LANE_Y + 0.2, z + BowlTable.FOUL);
        mc.level.playLocalSound(p.x, p.y, p.z, s, SoundSource.BLOCKS, volume, pitch, false);
    }

    // ------------------------------------------------------------------ 화면

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        BowlBlockEntity playing = BowlSession.table();
        if (playing != null) {
            CasinoHud.corner(ctx, "bowl", CasinoBank.chipValue(mc.player));
            session(ctx, mc, playing);
            return;
        }
        BlockPos pos = CasinoHud.target();
        if (MatchSession.isActive() || pos == null || !(mc.level.getBlockEntity(pos) instanceof BowlBlockEntity be)) return;
        CasinoHud.corner(ctx, "bowl", CasinoBank.chipValue(mc.player));
        TableHover<BowlBlockEntity> h = TableHover.of(Casino.BOWL);
        if (h == null || h.be() != be) return;
        boolean in = be.seat(mc.player.getUUID()) != null, play = be.playing();
        Component hint = switch (BowlTable.zone(h.at().x, h.at().y, h.at().z)) {
            case BowlTable.TRAY -> Component.translatable("casino.newyearcountdown.hud.tray");
            case BowlTable.RULES -> Component.translatable(M + "hint.rules");
            case BowlTable.MINUS -> play ? null : Component.translatable(M + "hint.minus");
            case BowlTable.PLUS -> play ? null : Component.translatable(M + "hint.plus");
            case BowlTable.MODE -> play ? null : Component.translatable(K + "hint.mode." + be.mode);
            case BowlTable.JOIN -> play ? in ? Component.translatable(M + "quit_hint") : null : Component.translatable(M + (in ? "hint.leave" : "hint.join"));
            case BowlTable.START -> play ? null : be.seats.size() - (in ? 1 : 0) == 0 ? Component.translatable(K + "hint.solo") : Component.translatable(M + "hint.start");
            default -> play && in ? Component.translatable(K + "hint.lane") : null;
        };
        if (hint != null) PinballClient.lowHint(ctx, mc.font, hint);
    }

    private static void session(GuiGraphicsExtractor ctx, Minecraft mc, BowlBlockEntity be) {
        Font font = mc.font;
        int h = ctx.guiHeight(), cx = ctx.guiWidth() / 2;
        if (be.phase == MatchTableEntity.OPEN || be.seats.isEmpty()) return;
        int low = sheet(ctx, font, be, cx) + 12;
        double time = MatchTables.time();
        if (be.phase == MatchTableEntity.OVER) {
            MatchTableEntity.Seat me = be.seat(mc.player.getUUID());
            if (me == null) return;
            if (be.solo()) MatchHud.banner(ctx, font, Component.translatable(K + "result", be.score(0)), cx, h / 3, 0xFFFFD54F);
            else MatchHud.banner(ctx, font, Component.translatable(M + (me.won ? "you_won" : "you_lost")), cx, h / 3, me.won ? 0xFFFFD54F : 0xFFC9D2DA);
            return;
        }
        if (be.phase == BowlBlockEntity.CLEAR && time - be.clearAt < BowlSession.STAY + 4 && BowlRenderer.result(be) != null) {
            big(ctx, font, BowlRenderer.result(be), cx, Math.max(low + 14, h / 4), time - be.clearAt, BowlRenderer.resultColor(be));
            return;
        }
        double rolled = BowlSession.rolled(be);
        if (rolled >= 0 && rolled < 26 && be.phase != BowlBlockEntity.CLEAR) {
            // 놓은 때가 어땠는지
            int k = BowlRules.timing(BowlSession.off());
            MatchHud.banner(ctx, font, Component.translatable(K + "timing." + k), cx, h - 74, k == 0 ? 0xFF9BE7B4 : Math.abs(k) == 1 ? 0xFFFFD54F : 0xFFFF8A65);
            gauge(ctx, cx, h - 46, BowlRules.RELEASE + BowlSession.off());
            return;
        }
        if (be.phase != BowlBlockEntity.AIM) return;
        if (!be.myTurn(mc.player.getUUID())) {
            if (be.active() != null) MatchHud.hint(ctx, font, h - 24, Component.translatable(K + "their_turn", be.active().name), Component.translatable(K + "keys.stand"));
            return;
        }
        long left = (be.until - mc.level.getGameTime() + 19) / 20;
        if (left <= 15) ctx.centeredText(font, Component.translatable(K + "time", Math.max(0, left)), cx, low, 0xFFFF8A65);
        gauge(ctx, cx, h - 46, BowlSession.running() ? BowlSession.elapsed() : -1);
        deck(ctx, be, cx - 128, h - 42);
        spin(ctx, font, be, cx + 128, h - 42);
        Component oil = Component.translatable(K + "oil." + be.oil);
        int ow = font.width(oil) / 2 + 5, ox = Math.min(cx + 128, ctx.guiWidth() - ow - 4);
        ctx.fill(ox - ow, h - 74, ox + ow, h - 61, 0xB0101418);
        ctx.centeredText(font, oil, ox, h - 71, 0xFF9FE4FF);
        if (BowlSession.running()) MatchHud.hint(ctx, font, h - 24, Component.translatable(K + (BowlSession.elapsed() < BowlRules.SHORT ? "keys.hold" : "keys.release")), Component.translatable(K + "keys.cancel"));
        else MatchHud.hint(ctx, font, h - 24, Component.translatable(K + "keys.aim"), Component.translatable(K + "keys.move"), Component.translatable(K + "keys.spin"), Component.translatable(K + "keys.roll"), Component.translatable(K + "keys.stand"));
    }

    /** 크게 튀어나오는 결과 글. */
    private static void big(GuiGraphicsExtractor ctx, Font font, Component t, int cx, int y, double age, int color) {
        float s = (float) (2.4 * (1 + 0.5 * Math.exp(-age / 1.8)));
        int a = (int) (255 * Math.min(1, (BowlSession.STAY + 4 - age) / 8));
        if (a < 8) return;
        t = t.copy().withStyle(ChatFormatting.BOLD);
        int hw = (int) (font.width(t) * 2.4 / 2) + 14;
        ctx.fill(cx - hw, y - 16, cx + hw, y + 16, a * 0x90 / 255 << 24 | 0x101418);
        ctx.fill(cx - hw, y + 15, cx + hw, y + 16, a << 24 | color & 0xFFFFFF);
        ctx.pose().pushMatrix();
        ctx.pose().translate(cx, y);
        ctx.pose().scale(s, s);
        ctx.centeredText(font, t, 0, -4, a << 24 | color & 0xFFFFFF);
        ctx.pose().popMatrix();
    }

    /** 놓는 때: 흰 바늘이 초록 칸에 들어왔을 때 놓는다. e = 걸어 나간 틱 (-1 = 아직). */
    private static void gauge(GuiGraphicsExtractor ctx, int cx, int y, double e) {
        int w = 180, x0 = cx - w / 2;
        double k = w / BowlRules.LAST;
        ctx.fill(x0 - 2, y - 2, x0 + w + 2, y + 10, 0xC0101418);
        ctx.fill(x0, y, x0 + w, y + 8, 0xFF243040);
        ctx.fill(x0, y, x0 + (int) (BowlRules.SHORT * k), y + 8, 0xFF1A232F);
        zone(ctx, x0, y, k, BowlRules.GOOD, 0xFFD9A62E);
        zone(ctx, x0, y, k, BowlRules.PERFECT, 0xFF4FC96B);
        if (e < 0) return;
        int x = x0 + (int) Math.round(Math.min(e, BowlRules.LAST) * k);
        ctx.fill(x - 2, y - 5, x + 2, y + 13, 0xFF101418);
        ctx.fill(x - 1, y - 4, x + 1, y + 12, 0xFFFFFFFF);
    }

    private static void zone(GuiGraphicsExtractor ctx, int x0, int y, double k, double half, int color) {
        ctx.fill(x0 + (int) Math.round((BowlRules.RELEASE - half) * k), y, x0 + (int) Math.round((BowlRules.RELEASE + half) * k), y + 8, color);
    }

    /** 남은 핀: 위에서 본 세모. */
    private static void deck(GuiGraphicsExtractor ctx, BowlBlockEntity be, int cx, int cy) {
        ctx.fill(cx - 20, cy - 16, cx + 20, cy + 14, 0xB0101418);
        for (int i = 0, row = 0; row < 4; row++) for (int c = 0; c <= row; c++, i++) {
            int x = cx + c * 9 - row * 9 / 2, y = cy + 9 - row * 7;
            boolean on = (be.pins >> i & 1) != 0;
            ctx.fill(x - 2, y - 2, x + 2, y + 2, on ? 0xFFF9F6EE : 0xFF3A4654);
            if (on) ctx.fill(x - 1, y - 1, x + 1, y + 1, 0xFFD32F3C);
        }
    }

    /** 회전: 가운데면 곧게, 양 끝이면 많이 휜다. */
    private static void spin(GuiGraphicsExtractor ctx, Font font, BowlBlockEntity be, int cx, int cy) {
        ctx.fill(cx - 32, cy - 16, cx + 32, cy + 14, 0xB0101418);
        Component t = Component.translatable(K + (be.aimSpin == 0 ? "spin.none" : be.aimSpin < 0 ? "spin.left" : "spin.right"));
        ctx.centeredText(font, t, cx, cy - 12, be.aimSpin == 0 ? 0xFFB8C2CC : 0xFF9FE4FF);
        ctx.fill(cx - 25, cy + 4, cx + 25, cy + 7, 0xFF2B3A4C);
        int x = cx + (int) Math.round(be.aimSpin * 25);
        ctx.fill(Math.min(cx, x), cy + 4, Math.max(cx, x), cy + 7, 0xFF2FA8E8);
        ctx.fill(cx, cy + 2, cx + 1, cy + 9, 0xFF9FB0C2);
        ctx.fill(x - 1, cy + 1, x + 2, cy + 10, 0xFFFFFFFF);
    }

    /** 점수표: 지금 던지는 사람의 프레임과 그 아래 다른 사람들의 점수. 아랫변의 y 를 돌려준다. */
    private static int sheet(GuiGraphicsExtractor ctx, Font font, BowlBlockEntity be, int cx) {
        // 왼쪽 위의 카운트다운, 오른쪽 위의 칩과 겹치지 않게: 자리가 모자라면 그 아래로
        int n = be.frames(), who = Math.min(be.turn, be.seats.size() - 1);
        if (be.phase == MatchTableEntity.OVER) for (int i = 0; i < be.seats.size(); i++) if (be.seats.get(i).id.equals(Minecraft.getInstance().player.getUUID())) who = i;
        int name = 78, total = 30, cell = n == 5 ? 26 : 20, extra = 8, w = name + n * cell + extra + total, y = 8;
        if (w / 2 > ctx.guiWidth() / 2 - 136) y = 48;
        int x0 = cx - w / 2, h = 27;
        ctx.fill(x0, y, x0 + w, y + h, 0xC0101418);
        MatchTableEntity.Seat s = be.seats.get(who);
        ctx.fill(x0 + 5, y + 9, x0 + 12, y + 16, BowlRenderer.COLOR[who][0]);
        ctx.text(font, font.plainSubstrByWidth(s.name, name - 18), x0 + 16, y + 9, 0xFFFFE9A8, true);
        int[] r = be.rolls[who];
        BowlRules.Frame[] frames = BowlRules.frames(r, be.count[who], n);
        int now = be.playing() ? BowlRules.current(r, be.count[who], n) : -1;
        for (int i = 0; i < n; i++) {
            int x = x0 + name + i * cell, cw = cell + (i == n - 1 ? extra : 0);
            ctx.fill(x, y + 1, x + 1, y + h - 1, 0xFF3A4654);
            if (i == now) ctx.fill(x + 1, y + 1, x + cw, y + h - 1, 0x60E8C46A);
            int slots = i == n - 1 ? 3 : 2;
            for (int k = 0; k < slots; k++) {
                String m = BowlRules.mark(r, frames[i], k);
                if (m.isEmpty()) continue;
                // 스트라이크는 오른쪽 칸에 적는다
                int at = "X".equals(m) && slots == 2 ? 1 : k;
                ctx.centeredText(font, Component.literal(m), x + cw * (2 * at + 1) / (2 * slots), y + 4, "X".equals(m) || "/".equals(m) ? 0xFFFFD54F : 0xFFFFFFFF);
            }
            if (frames[i].total() >= 0) ctx.centeredText(font, Component.literal(String.valueOf(frames[i].total())), x + cw / 2, y + 15, 0xFFB8D8EC);
        }
        int tx = x0 + w - total;
        ctx.fill(tx, y + 1, tx + 1, y + h - 1, 0xFF3A4654);
        ctx.centeredText(font, Component.literal(String.valueOf(be.score(who))).withStyle(ChatFormatting.BOLD), tx + total / 2, y + 9, 0xFFFFFFFF);
        if (be.seats.size() < 2) return y + h;
        MutableComponent line = Component.empty();
        for (int i = 0; i < be.seats.size(); i++) {
            if (i == who) continue;
            if (!line.getSiblings().isEmpty()) line.append("§8  ·  ");
            line.append(Component.literal(be.seats.get(i).name + " ").withStyle(be.seats.get(i).out ? ChatFormatting.DARK_GRAY : ChatFormatting.GRAY)).append(Component.literal(String.valueOf(be.score(i))).withStyle(ChatFormatting.WHITE));
        }
        if (be.pot() > 0) line.append("§8  ·  ").append(Component.translatable(M + "pot", CasinoChips.format(be.pot())).withStyle(st -> st.withColor(0xFFE9A8)));
        int hw = Math.min(w / 2, font.width(line) / 2 + 6);
        ctx.fill(cx - hw, y + h + 1, cx + hw, y + h + 14, 0xA0101418);
        ctx.centeredText(font, line, cx, y + h + 4, 0xFFFFFFFF);
        return y + h + 14;
    }
}
