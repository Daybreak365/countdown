package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.SeotdaBlockEntity;
import dev.newyear.countdown.casino.SeotdaPackets;
import dev.newyear.countdown.casino.SeotdaRules;
import dev.newyear.countdown.casino.SeotdaTable;
import java.util.HashMap;
import java.util.Map;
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

/** 섯다 클라이언트: 렌더러 등록, 내 패 받기, 조준점이 가리키는 곳, 화면 표시 (핫바 오른쪽에 내 패 두 장과 이름). */
public final class SeotdaClient {
    static final String K = "casino.newyearcountdown.seotda.";
    private static final int HINT = 0xFFFFFFFF, MUTED = 0xB0D0D6DE;
    private static final int[] NONE = {SeotdaRules.HIDDEN, SeotdaRules.HIDDEN};

    /** zone·a·b 는 SeotdaBlockEntity.zone 의 결과 그대로. */
    record Hover(SeotdaBlockEntity be, int zone, int a, int b) {}

    /** 테이블마다 내 패 {판 번호, 자리, 첫 장, 둘째 장}. */
    private static final Map<BlockPos, int[]> HANDS = new HashMap<>();

    private SeotdaClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.SEOTDA.type, SeotdaRenderer::new);
        HudElementRegistry.addLast(ModReg.id("seotda_table"), SeotdaClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> TableHover.of(Casino.SEOTDA) == null);
        ClientPlayNetworking.registerGlobalReceiver(SeotdaPackets.HandS2C.ID, (payload, ctx) -> {
            if (HANDS.size() > 16) HANDS.clear();
            HANDS.put(payload.pos().immutable(), new int[]{payload.deal(), payload.seat(), payload.c0(), payload.c1()});
        });
    }

    static Hover hover() {
        TableHover<SeotdaBlockEntity> h = TableHover.of(Casino.SEOTDA);
        if (h == null) return null;
        int[] z = h.be().zone(h.at());
        return new Hover(h.be(), z[0], z[1], z[2]);
    }

    static int mySeat(SeotdaBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? -1 : be.seatOf(mc.player.getUUID());
    }

    /** 자리 s 의 패 가운데 내가 볼 수 있는 것. */
    static int[] cards(SeotdaBlockEntity be, int s) {
        int[] c = be.seats[s].cards;
        if (c[0] >= 0 && c[1] >= 0 || s != mySeat(be) || !be.seats[s].playing) return c;
        int[] h = HANDS.get(be.getBlockPos());
        return h == null || h[0] != be.deal || h[1] != s ? NONE : new int[]{h[2], h[3]};
    }

    /** 버튼 글: 할 일과 드는 칩. */
    static Component buttonText(SeotdaBlockEntity be, int s, int action) {
        return switch (action) {
            case SeotdaBlockEntity.MINUS -> Component.literal("−");
            case SeotdaBlockEntity.PLUS -> Component.literal("+");
            case SeotdaBlockEntity.JOIN -> be.seats[s].ready ? Component.translatable(K + "btn.ready") : Component.translatable(K + "btn.join", CasinoChips.format(be.ante()));
            default -> action(action, be.cost(s, action));
        };
    }

    static Component action(int action, long cost) {
        Component t = Component.translatable(K + "act." + action);
        return cost > 0 ? t.copy().append(" " + CasinoChips.format(cost)) : t;
    }

    static Component status(SeotdaBlockEntity be, long now) {
        return switch (be.phase) {
            case SeotdaBlockEntity.OPEN -> be.count(false) == 0 ? Component.translatable(K + "status.idle")
                    : be.deadline >= 0 ? Component.translatable(K + "status.starting", FarkleClient.secs(be.deadline - now)) : Component.translatable(K + "status.ready", be.count(true), be.count(false));
            case SeotdaBlockEntity.DEAL -> Component.translatable(be.gusa && be.dealtFrom == 0 ? K + "status.rematch" : K + "status.deal");
            case SeotdaBlockEntity.BET -> {
                int t = be.deciding();
                yield t < 0 ? Component.empty() : t == mySeat(be) ? Component.translatable(K + "status.mine", FarkleClient.secs(be.turnEnd - now))
                        : Component.translatable(K + "status.turn", be.seats[t].name, FarkleClient.secs(be.turnEnd - now));
            }
            case SeotdaBlockEntity.REVEAL -> Component.translatable(K + "status.reveal");
            default -> result(be);
        };
    }

    private static Component result(SeotdaBlockEntity be) {
        if (be.seats[SeotdaTable.SNOW].won) return Component.translatable(K + "status.snow");
        String who = "";
        int n = 0;
        for (SeotdaBlockEntity.Seat s : be.seats) if (s.won && s.taken()) {
            who = s.name;
            n++;
        }
        return n == 1 ? Component.translatable(K + "status.won", who) : Component.translatable(K + "status.push");
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof SeotdaBlockEntity be)) return;
        CasinoHud.corner(ctx, "seotda", CasinoBank.chipValue(mc.player));
        int me = mySeat(be);
        if (me >= 0 && be.seats[me].playing) drawHand(ctx, mc.font, be, me);
        Hover h = hover();
        if (h == null || h.be() != be) return;
        Component hint = hint(be, h, me);
        boolean muted = (h.zone() == SeotdaBlockEntity.SEAT || h.zone() == SeotdaBlockEntity.BUTTON) && h.a() != me && be.seats[h.a()].taken();
        if (hint != null) ctx.centeredText(mc.font, hint, ctx.guiWidth() / 2, ctx.guiHeight() / 2 + 12, muted ? MUTED : HINT);
    }

    private static Component hint(SeotdaBlockEntity be, Hover h, int me) {
        switch (h.zone()) {
            case SeotdaBlockEntity.RACK -> {
                return Component.translatable("casino.newyearcountdown.hud.tray");
            }
            case SeotdaBlockEntity.SIGN, SeotdaBlockEntity.SNOWMAN -> {
                return Component.translatable("casino.newyearcountdown.farkle.hud.snowman");
            }
            case SeotdaBlockEntity.SEAT, SeotdaBlockEntity.BUTTON -> {
                SeotdaBlockEntity.Seat s = be.seats[h.a()];
                if (h.a() != me) return s.taken() ? Component.translatable("casino.newyearcountdown.farkle.hud.seat_of", s.name) : me < 0 ? Component.translatable(K + "hint.sit") : null;
                if (h.zone() == SeotdaBlockEntity.SEAT) return be.inGame() && s.playing ? null : Component.translatable(be.inGame() ? K + "hint.wait" : K + "hint.leave");
                return switch (h.b()) {
                    case SeotdaBlockEntity.MINUS -> Component.translatable(K + "hint.minus");
                    case SeotdaBlockEntity.PLUS -> Component.translatable(K + "hint.plus");
                    case SeotdaBlockEntity.JOIN -> Component.translatable(s.ready ? K + "hint.unready" : K + "hint.join", CasinoChips.format(be.ante()));
                    default -> Component.translatable(K + (be.solo ? "hint.solo." : "hint.act.") + h.b(), CasinoChips.format(be.cost(me, h.b())));
                };
            }
            default -> {
                return null;
            }
        }
    }

    /** 핫바 오른쪽: 내 패 두 장과 지금 이름. */
    private static void drawHand(GuiGraphicsExtractor ctx, Font font, SeotdaBlockEntity be, int me) {
        int[] c = cards(be, me);
        int w = 26, hgt = 39, gap = 4, x = Math.min(ctx.guiWidth() / 2 + 99, ctx.guiWidth() - 2 * w - gap - 6), y = ctx.guiHeight() - hgt - 5;
        long now = Minecraft.getInstance().level.getGameTime();
        boolean dead = !be.live(me);
        for (int k = 0; k < 2; k++) {
            int dx = x + k * (w + gap);
            if (k >= be.dealt || c[k] < 0 || now < be.cardAt(me, k) + SeotdaBlockEntity.FLY) {
                ctx.fill(dx, y, dx + w, y + hgt, 0x50000000);
                ctx.outline(dx, y, w, hgt, 0x70E8C46A);
                continue;
            }
            ctx.fill(dx - 1, y - 1, dx + w + 1, y + hgt + 1, 0xC0000000);
            int card = c[k];
            ctx.blit(RenderPipelines.GUI_TEXTURED, SeotdaRenderer.CARDS, dx, y, card % SeotdaRenderer.COLS * SeotdaRenderer.PX_W, card / SeotdaRenderer.COLS * SeotdaRenderer.PX_H, w, hgt,
                    SeotdaRenderer.PX_W, SeotdaRenderer.PX_H, SeotdaRenderer.COLS * SeotdaRenderer.PX_W, SeotdaRenderer.ROWS * SeotdaRenderer.PX_H);
            if (dead) ctx.fill(dx, y, dx + w, y + hgt, 0x90000000);
        }
        Component t = c[0] >= 0 && c[1] >= 0 && now >= be.cardAt(me, 1) + SeotdaBlockEntity.FLY ? SeotdaBlockEntity.handName(c[0], c[1])
                : c[0] >= 0 && now >= be.cardAt(me, 0) + SeotdaBlockEntity.FLY ? Component.translatable(K + "month", SeotdaRules.month(c[0])) : null;
        if (t != null) ctx.text(font, t, x, y - 12, dead ? MUTED : SeotdaRenderer.handColor(c), true);
    }
}
