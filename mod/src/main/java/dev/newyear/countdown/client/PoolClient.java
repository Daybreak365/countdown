package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.MatchTableEntity;
import dev.newyear.countdown.casino.PoolBlockEntity;
import dev.newyear.countdown.casino.PoolPackets;
import dev.newyear.countdown.casino.PoolRules;
import dev.newyear.countdown.casino.PoolSim;
import dev.newyear.countdown.casino.PoolTable;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** 포켓볼 클라이언트: 렌더러 등록, 큐를 잡는 때, 공 소리, 겨누는 동안의 화면 표시. */
public final class PoolClient {
    private static final String K = "casino.newyearcountdown.pool.", M = "casino.newyearcountdown.match.";
    private static final Identifier BALLS = ModReg.id("textures/entity/casino/pool_balls.png");
    /** 스스로 큐를 잡게 한 판 (한 번만: 일어선 사람을 다시 앉히지 않는다). */
    private static BlockPos joined;
    private static boolean wasPlaying;

    private PoolClient() {}

    public static void init() {
        MatchTables.init();
        BlockEntityRenderers.register(Casino.POOL.type, PoolRenderer::new);
        HudElementRegistry.addLast(ModReg.id("pool"), PoolClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> !PoolSession.viewing() && TableHover.of(Casino.POOL) == null);
        ClientTickEvents.START_CLIENT_TICK.register(PoolClient::tick);
        ClientTickEvents.END_CLIENT_TICK.register(PoolSession::follow);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> {
            MatchTables.clear();
            PoolSession.clear();
            PoolPose.clear();
            joined = null;
        }));
        ClientPlayNetworking.registerGlobalReceiver(PoolPackets.AimS2C.ID, (payload, ctx) -> {
            PoolPackets.AimC2S a = payload.aim();
            if (ctx.client().level == null || !(ctx.client().level.getBlockEntity(a.pos()) instanceof PoolBlockEntity be) || be.phase != PoolBlockEntity.AIM) return;
            be.aimX = a.dx();
            be.aimZ = a.dz();
            be.x[0] = a.cueX();
            be.z[0] = a.cueZ();
            be.pull = a.pull();
            be.side = a.side();
            be.top = a.top();
            be.stance = a.stance();
        });
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        if (PoolSession.isActive()) {
            PoolSession.tick(mc);
            return;
        }
        // 판이 시작되면 저절로 큐를 잡고, 일어섰다면 당구대를 눌러 다시 잡는다
        PoolBlockEntity be = MatchTables.of(mc.player.getUUID(), PoolBlockEntity.class);
        if (be == null || !be.playing()) {
            joined = null;
            return;
        }
        boolean near = mc.player.distanceToSqr(be.world(0, 0, PoolTable.CZ)) < 36 && mc.gui.screen() == null && !mc.player.isPassenger();
        if (!near) return;
        if (!be.getBlockPos().equals(joined)) {
            joined = be.getBlockPos().immutable();
            PoolSession.start(be);
            return;
        }
        TableHover<PoolBlockEntity> h = TableHover.of(Casino.POOL);
        if (h != null && h.be() == be && PoolTable.zone(h.at().x, h.at().y, h.at().z) == PoolTable.NONE && mc.options.keyUse.isDown() && !wasPlaying) PoolSession.start(be);
        wasPlaying = mc.options.keyUse.isDown();
    }

    // ------------------------------------------------------------------ 소리

    /** 굴러가는 동안 지나간 부딪침의 소리 (그리는 쪽에서 부른다). at = 지금 기록 번호. */
    static void sounds(PoolBlockEntity be, PoolSim.Run run, double at) {
        Minecraft mc = Minecraft.getInstance();
        if (at < 0) return;
        if (be.heardAt != be.shotAt) {
            be.heardAt = be.shotAt;
            be.heard = 0;
            if (at < 6 * PoolSim.PER_TICK) play(mc, be, be.x[0], be.z[0], Casino.POOL_CUE, 0.35f + 0.65f * (float) be.shot.power(), 1.08f - 0.16f * (float) be.shot.power());
        }
        int n = 0;
        for (; be.heard < run.hits.size() && run.hits.get(be.heard).at() <= at; be.heard++) {
            PoolSim.Hit h = run.hits.get(be.heard);
            if (at - h.at() > 6 * PoolSim.PER_TICK || h.kind() != PoolSim.POCKET && (h.speed() < 0.03 || ++n > 5)) continue;   // 안 보이는 동안 지나간 것, 한꺼번에 너무 많은 것
            double x = run.px(h.a(), h.at()), z = run.pz(h.a(), h.at());
            float v = (float) Math.min(1, 0.10 + h.speed() * 0.42);
            switch (h.kind()) {
                case PoolSim.BALL_HIT -> play(mc, be, x, z, Casino.POOL_BALL, v, 0.94f + 0.12f * (float) Math.random() + (h.speed() < 0.3 ? 0.06f : 0));
                case PoolSim.RAIL_HIT -> play(mc, be, x, z, Casino.POOL_RAIL, v * 0.75f, 0.9f + 0.2f * (float) Math.random());
                default -> play(mc, be, x, z, Casino.POOL_POCKET, 0.85f, h.a() == 0 ? 0.82f : 1f);
            }
        }
    }

    private static void play(Minecraft mc, PoolBlockEntity be, double x, double z, SoundEvent s, float volume, float pitch) {
        Vec3 p = be.world(x, PoolTable.TOP, z + PoolTable.CZ);
        mc.level.playLocalSound(p.x, p.y, p.z, s, SoundSource.BLOCKS, volume, pitch, false);
    }

    // ------------------------------------------------------------------ 화면

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        PoolBlockEntity playing = PoolSession.table();
        if (playing != null) {
            CasinoHud.corner(ctx, "pool", CasinoBank.chipValue(mc.player));
            session(ctx, mc, playing);
            return;
        }
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof PoolBlockEntity be)) return;
        CasinoHud.corner(ctx, "pool", CasinoBank.chipValue(mc.player));
        TableHover<PoolBlockEntity> h = TableHover.of(Casino.POOL);
        if (h == null || h.be() != be) return;
        boolean in = be.seat(mc.player.getUUID()) != null, play = be.playing();
        Component hint = switch (PoolTable.zone(h.at().x, h.at().y, h.at().z)) {
            case PoolTable.TRAY -> Component.translatable("casino.newyearcountdown.hud.tray");
            case PoolTable.RULES -> Component.translatable(M + "hint.rules");
            case PoolTable.MINUS -> play ? null : Component.translatable(M + "hint.minus");
            case PoolTable.PLUS -> play ? null : Component.translatable(M + "hint.plus");
            case PoolTable.JOIN -> play ? in ? Component.translatable(M + "quit_hint") : null : Component.translatable(M + (in ? "hint.leave" : "hint.join"));
            case PoolTable.START -> play ? null : be.seats.size() - (in ? 1 : 0) == 0 ? Component.translatable(K + "hint.solo") : Component.translatable(M + "hint.start");
            default -> play && in ? Component.translatable(K + "hint.cue") : null;
        };
        if (hint != null) PinballClient.lowHint(ctx, mc.font, hint);
    }

    private static void session(GuiGraphicsExtractor ctx, Minecraft mc, PoolBlockEntity be) {
        Font font = mc.font;
        int w = ctx.guiWidth(), h = ctx.guiHeight(), cx = w / 2;
        if (be.phase == MatchTableEntity.OPEN || be.seats.size() < 2) return;
        score(ctx, font, be, cx);
        if (be.phase == MatchTableEntity.OVER) {
            MatchTableEntity.Seat me = be.seat(mc.player.getUUID());
            if (me != null) banner(ctx, font, Component.translatable(M + (me.won ? "you_won" : "you_lost")), cx, h / 3, me.won ? 0xFFFFD54F : 0xFFC9D2DA);
            return;
        }
        boolean mine = be.myTurn(mc.player.getUUID()) && be.phase == PoolBlockEntity.AIM;
        if (!mine) {
            if (be.phase == PoolBlockEntity.AIM && be.active() != null) hint(ctx, font, h - 24, Component.translatable(K + "their_turn", be.active().snowman() ? Component.translatable(K + "snowman") : be.active().name), Component.translatable(K + "keys.stand"));
            return;
        }
        long left = (be.until - mc.level.getGameTime() + 19) / 20;
        if (left <= 15) ctx.centeredText(font, Component.translatable(K + "time", Math.max(0, left)), cx, 40, 0xFFFF8A65);
        if (PoolSession.mode() == PoolSession.Mode.PLACE) {
            banner(ctx, font, Component.translatable(K + (be.breaking ? "place_break" : "place")), cx, 56, 0xFF9BE7B4);
            hint(ctx, font, h - 24, Component.translatable(K + "keys.place"), Component.translatable(K + "keys.stand"));
            return;
        }
        if (PoolSession.mode() == PoolSession.Mode.WATCH) return;
        power(ctx, font, cx, h - 46);
        tip(ctx, cx + 126, h - 42);
        if (PoolSession.pulling()) hint(ctx, font, h - 24, Component.translatable(K + (PoolSession.pull() < 0.04 ? "keys.pull" : "keys.release")), Component.translatable(K + "keys.cancel"));
        else {
            MutableComponent[] keys = {Component.translatable(K + "keys.shoot"), Component.translatable(K + "keys.fine"), Component.translatable(K + "keys.tip"),
                    Component.translatable(K + (PoolSession.mode() == PoolSession.Mode.TOP ? "keys.back" : "keys.top")), be.inHand ? Component.translatable(K + "keys.move") : null, Component.translatable(K + "keys.stand")};
            hint(ctx, font, h - 24, keys);
        }
    }

    /** 가운데 맞춘 안내 한 줄. 좁은 화면이면 두 줄로 나눈다. */
    private static void hint(GuiGraphicsExtractor ctx, Font font, int y, Component... parts) {
        java.util.List<MutableComponent> lines = new java.util.ArrayList<>();
        int room = ctx.guiWidth() - 24;
        for (Component p : parts) {
            if (p == null) continue;
            MutableComponent last = lines.isEmpty() ? null : lines.get(lines.size() - 1), joined = last == null ? null : last.copy().append("§8  ·  §r").append(p);
            if (joined == null || font.width(joined) > room) lines.add(p.copy());
            else lines.set(lines.size() - 1, joined);
        }
        y -= (lines.size() - 1) * 6;
        for (Component l : lines) {
            int hw = font.width(l) / 2 + 6, x = ctx.guiWidth() / 2;
            ctx.fill(x - hw, y - 3, x + hw, y + 11, 0xA0101418);
            ctx.centeredText(font, l, x, y, 0xFFE6ECF2);
            y += 14;
        }
    }

    private static void banner(GuiGraphicsExtractor ctx, Font font, Component t, int x, int y, int color) {
        int hw = font.width(t) / 2 + 10;
        ctx.fill(x - hw, y - 6, x + hw, y + 14, 0xB0101418);
        ctx.fill(x - hw, y + 13, x + hw, y + 14, color);
        ctx.centeredText(font, t, x, y, color);
    }

    /** 힘: 당긴 만큼 차오르는 막대. */
    private static void power(GuiGraphicsExtractor ctx, Font font, int cx, int y) {
        int w = 200, x0 = cx - w / 2;
        double p = PoolSession.pull();
        ctx.fill(x0 - 2, y - 2, x0 + w + 2, y + 10, 0xC0101418);
        ctx.fill(x0, y, x0 + w, y + 8, 0xFF243040);
        for (int i = 0; i < 40; i++) if (i < p * 40) ctx.fill(x0 + i * 5, y, x0 + i * 5 + 4, y + 8, BlackjackRenderer.mix(0xFF4FC96B, i < 20 ? 0xFFFFD54F : 0xFFFF5A3C, i < 20 ? i / 20.0 : 0.3 + (i - 20) / 28.0));
        for (int i = 1; i < 4; i++) ctx.fill(x0 + w * i / 4 - 1, y - 2, x0 + w * i / 4, y, 0xFF9FB0C2);
        Component t = Component.translatable(K + "power", Math.round(p * 100));
        if (PoolSession.pulling()) ctx.centeredText(font, t, cx, y - 14, 0xFFFFFFFF);
    }

    /** 당점: 큐볼을 뒤에서 본 모습과 칠 자리. */
    private static void tip(GuiGraphicsExtractor ctx, int cx, int cy) {
        int r = 13;
        for (int y = -r; y <= r; y++) {
            int hw = (int) Math.round(Math.sqrt(r * r - y * y + 0.5));
            ctx.fill(cx - hw - 1, cy + y, cx + hw + 1, cy + y + 1, 0xFF101418);
            if (Math.abs(y) < r) ctx.fill(cx - hw + 1, cy + y, cx + hw - 1, cy + y + 1, 0xFFF4F1E8);
        }
        ctx.fill(cx - 1, cy - r + 2, cx, cy + r - 1, 0x30000000);
        ctx.fill(cx - r + 2, cy - 1, cx + r - 1, cy, 0x30000000);
        int x = cx + (int) Math.round(PoolSession.side() * r * 0.6), y = cy - (int) Math.round(PoolSession.top() * r * 0.6);
        ctx.fill(x - 2, y - 3, x + 2, y + 3, 0xFFD7263A);
        ctx.fill(x - 3, y - 2, x + 3, y + 2, 0xFFD7263A);
    }

    /** 위: 두 사람의 이름과 남은 공. 지금 차례인 쪽이 밝다. */
    private static void score(GuiGraphicsExtractor ctx, Font font, PoolBlockEntity be, int cx) {
        // 왼쪽 위의 카운트다운, 오른쪽 위의 칩과 겹치지 않게: 자리가 모자라면 그 아래로
        int half = Math.min(150, ctx.guiWidth() / 2 - 136), y = 8;
        if (half < 100) {
            half = Math.min(150, ctx.guiWidth() / 2 - 8);
            y = 48;
        }
        ctx.fill(cx - half, y, cx + half, y + 26, 0xB0101418);
        if (be.pot() > 0) ctx.centeredText(font, Component.translatable(M + "pot", dev.newyear.countdown.casino.CasinoChips.format(be.pot())), cx, y + 29, 0xFFFFE9A8);
        for (int i = 0; i < 2; i++) {
            MatchTableEntity.Seat s = be.seats.get(i);
            boolean on = i == be.turn && be.playing();
            int x0 = i == 0 ? cx - half : cx + 1, x1 = i == 0 ? cx - 1 : cx + half;
            if (on) ctx.fill(x0, y + 24, x1, y + 26, 0xFFE8C46A);
            Component name = s.snowman() ? Component.translatable(K + "snowman") : Component.literal(s.name);
            int nx = i == 0 ? x0 + 6 : x1 - 6 - font.width(name);
            ctx.text(font, name, nx, y + 3, on ? 0xFFFFE9A8 : 0xFFB8C2CC, true);
            int g = be.group[i];
            if (g == PoolRules.OPEN) {
                Component t = Component.translatable(K + "open");
                ctx.text(font, t, i == 0 ? x0 + 6 : x1 - 6 - font.width(t), y + 14, 0xFF7F8C99, false);
                continue;
            }
            int k = 0;
            boolean eight = PoolRules.left(be.on, g) == 0;
            for (int b = 1; b < PoolSim.BALLS; b++) {
                if (eight ? b != PoolSim.EIGHT : PoolRules.group(b) != g) continue;
                int bx = i == 0 ? x0 + 6 + k * 11 : x1 - 16 - k * 11;
                icon(ctx, b, bx, y + 13, be.on[b]);
                k++;
            }
        }
    }

    /** 공 그림 하나 (10px). 들어간 공은 흐리게. */
    private static void icon(GuiGraphicsExtractor ctx, int ball, int x, int y, boolean on) {
        int cell = 64, u = ball % 4 * cell + 16, v = ball / 4 * cell / 2;
        int[] hw = {3, 4, 5, 5, 5, 5, 5, 5, 4, 3};
        for (int r = 0; r < 10; r++) ctx.blit(RenderPipelines.GUI_TEXTURED, BALLS, x + 5 - hw[r], y + r, u + 16 + (5 - hw[r]) * 3.2f - 16, v + r * 3.2f, hw[r] * 2, 1, (int) (hw[r] * 6.4f), 3, 256, 128, on ? 0xFFFFFFFF : 0x30FFFFFF);
    }
}
