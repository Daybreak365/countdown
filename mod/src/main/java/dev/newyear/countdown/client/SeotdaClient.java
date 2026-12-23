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

/** 섯다 클라이언트: 렌더러 등록, 내 패 받기, 조준점이 가리키는 곳, 화면 표시 (핫바 오른쪽에 내 패 세 장과 이름). */
public final class SeotdaClient {
    static final String K = "casino.newyearcountdown.seotda.";
    private static final int HINT = 0xFFFFFFFF, MUTED = 0xB0D0D6DE;
    private static final int[] NONE = {SeotdaRules.HIDDEN, SeotdaRules.HIDDEN, SeotdaRules.HIDDEN};

    /** zone·a·b 는 SeotdaBlockEntity.zone 의 결과 그대로. */
    record Hover(SeotdaBlockEntity be, int zone, int a, int b) {}

    /** 테이블마다 내 패 {판 번호, 자리, 패 세 장, 공개한 장, 고른 두 장}. */
    private static final Map<BlockPos, int[]> HANDS = new HashMap<>();

    private SeotdaClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.SEOTDA.type, SeotdaRenderer::new);
        HudElementRegistry.addLast(ModReg.id("seotda_table"), SeotdaClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> TableHover.of(Casino.SEOTDA) == null);
        ClientPlayNetworking.registerGlobalReceiver(SeotdaPackets.HandS2C.ID, (payload, ctx) -> {
            if (HANDS.size() > 16) HANDS.clear();
            HANDS.put(payload.pos().immutable(), ints(payload));
        });
    }

    private static int[] ints(SeotdaPackets.HandS2C p) {
        int[] h = p.unpack();
        return new int[]{p.deal(), p.seat(), h[0], h[1], h[2], h[3], h[4]};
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
        if (s != mySeat(be) || !be.seats[s].playing) return be.seats[s].cards;
        int[] h = mine(be, s);
        return h == null ? NONE : new int[]{h[2], h[3], h[4]};
    }

    private static int[] mine(SeotdaBlockEntity be, int s) {
        int[] h = HANDS.get(be.getBlockPos());
        return h == null || h[0] != be.deal || h[1] != s ? null : h;
    }

    /** 자리 s 가 공개한 장 (내가 알 수 없으면 -1). */
    static int shown(SeotdaBlockEntity be, int s) {
        int[] h = s == mySeat(be) ? mine(be, s) : null;
        return h != null ? h[5] : be.seats[s].shown;
    }

    /**
     * 자리 s 의 겨루는 두 장 (PAIRS 의 번호). 내 것은 고르는 동안 조준한 버튼의 두 장, 아직 안 골랐으면 끗이 가장 높은 두 장이다.
     * 두 장만 받았으면 그 둘, 내가 알 수 없으면 -1.
     */
    static int pick(SeotdaBlockEntity be, int s) {
        int[] c = cards(be, s);
        if (be.seats[s].pick >= 0) return be.seats[s].pick;
        if (c[0] < 0 || c[1] < 0) return -1;
        if (be.dealt < SeotdaRules.HAND || c[2] < 0 || !settled(be, s)) return 0;
        if (s != mySeat(be)) return -1;
        int[] h = mine(be, s);
        if (h != null && h[6] >= 0) return h[6];
        Hover at = be.phase == SeotdaBlockEntity.PICK ? hover() : null;
        return at != null && at.be() == be && at.zone() == SeotdaBlockEntity.BUTTON && at.a() == s && at.b() >= SeotdaBlockEntity.PICK_PAIR ? at.b() - SeotdaBlockEntity.PICK_PAIR : SeotdaRules.best(c);
    }

    /** 셋째 장까지 놓여 뒤집혔는지. */
    private static boolean settled(SeotdaBlockEntity be, int s) {
        return be.dealt == SeotdaRules.HAND && Minecraft.getInstance().level.getGameTime() >= be.cardAt(s, 2) + SeotdaBlockEntity.FLY + 4;
    }

    /** 자리 s 의 k 번째 장이 쓰지 않는 남은 한 장인지. */
    static boolean spare(SeotdaBlockEntity be, int s, int pick, int k) {
        return pick >= 0 && settled(be, s) && !SeotdaRenderer.used(pick, k);
    }

    /** 내 패에서 끗이 가장 높은 고르기 (패를 아직 모르면 -1). */
    static int bestOf(SeotdaBlockEntity be, int s) {
        int[] c = cards(be, s);
        return c[0] < 0 || c[1] < 0 || c[2] < 0 ? -1 : SeotdaRules.best(c);
    }

    /** 자리 s 의 겨루는 두 장, 모르면 null. */
    static int[] hand(SeotdaBlockEntity be, int s) {
        int p = pick(be, s);
        if (p < 0) return null;
        int[] h = SeotdaRules.pair(cards(be, s), p);
        return h[0] < 0 || h[1] < 0 ? null : h;
    }

    /** 고르는 버튼의 글: "4월 공개", "구땡". 내 패를 아직 모르면 빈 글. */
    private static Component choice(SeotdaBlockEntity be, int s, int action) {
        int[] c = cards(be, s);
        if (action < SeotdaBlockEntity.PICK_PAIR) {
            int card = c[action - SeotdaBlockEntity.SHOW_CARD];
            return card < 0 ? Component.empty() : Component.translatable(K + "btn.show", SeotdaRules.month(card));
        }
        int[] h = SeotdaRules.pair(c, action - SeotdaBlockEntity.PICK_PAIR);
        return h[0] < 0 || h[1] < 0 ? Component.empty() : SeotdaBlockEntity.handName(h[0], h[1]);
    }

    /** 버튼 글: 할 일과 드는 칩. */
    static Component buttonText(SeotdaBlockEntity be, int s, int action) {
        return switch (action) {
            case SeotdaBlockEntity.MINUS -> Component.literal("−");
            case SeotdaBlockEntity.PLUS -> Component.literal("+");
            case SeotdaBlockEntity.JOIN -> be.seats[s].ready ? Component.translatable(K + "btn.ready") : Component.translatable(K + "btn.join", CasinoChips.format(be.ante()));
            default -> action >= SeotdaBlockEntity.SHOW_CARD ? choice(be, s, action) : action(action, be.cost(s, action));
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
            case SeotdaBlockEntity.SHOW, SeotdaBlockEntity.PICK -> {
                int me = mySeat(be);
                boolean mine = me >= 0 && be.live(me) && !be.seats[me].chosen;
                yield Component.translatable(K + (!mine ? "status.waiting" : be.phase == SeotdaBlockEntity.SHOW ? "status.show" : "status.pick"), FarkleClient.secs(be.phaseEnd - now));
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
                if (h.zone() == SeotdaBlockEntity.SEAT) return Component.translatable(K + (!be.inGame() ? "hint.leave" : !s.playing ? "hint.wait" : s.leaving ? "hint.stay" : "hint.leave_after"));
                if (h.b() >= SeotdaBlockEntity.PICK_PAIR) {
                    int[] c = cards(be, me), p = SeotdaRules.PAIRS[h.b() - SeotdaBlockEntity.PICK_PAIR];
                    return c[p[0]] < 0 || c[p[1]] < 0 ? null : Component.translatable(K + "hint.pick", SeotdaRules.month(c[p[0]]), SeotdaRules.month(c[p[1]]), choice(be, me, h.b()));
                }
                if (h.b() >= SeotdaBlockEntity.SHOW_CARD) {
                    int card = cards(be, me)[h.b() - SeotdaBlockEntity.SHOW_CARD];
                    return card < 0 ? null : Component.translatable(K + "hint.show", SeotdaRules.month(card));
                }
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

    /** 핫바 오른쪽: 내 패 세 장과 지금 이름. 쓰지 않는 장은 어둡고, 공개한 장은 금 테를 두른다. */
    private static void drawHand(GuiGraphicsExtractor ctx, Font font, SeotdaBlockEntity be, int me) {
        int[] c = cards(be, me);
        int w = 24, hgt = 36, gap = 3, x = Math.min(ctx.guiWidth() / 2 + 99, ctx.guiWidth() - 3 * w - 2 * gap - 6), y = ctx.guiHeight() - hgt - 5;
        long now = Minecraft.getInstance().level.getGameTime();
        boolean dead = !be.live(me);
        int pick = pick(be, me), shown = shown(be, me);
        for (int k = 0; k < SeotdaRules.HAND; k++) {
            int dx = x + k * (w + gap);
            if (k >= be.dealt || c[k] < 0 || now < be.cardAt(me, k) + SeotdaBlockEntity.FLY) {
                ctx.fill(dx, y, dx + w, y + hgt, 0x50000000);
                ctx.outline(dx, y, w, hgt, 0x70E8C46A);
                continue;
            }
            ctx.fill(dx - 1, y - 1, dx + w + 1, y + hgt + 1, k == shown ? 0xFFE8C46A : 0xC0000000);
            int card = c[k];
            ctx.blit(RenderPipelines.GUI_TEXTURED, SeotdaRenderer.CARDS, dx, y, card % SeotdaRenderer.COLS * SeotdaRenderer.PX_W, card / SeotdaRenderer.COLS * SeotdaRenderer.PX_H, w, hgt,
                    SeotdaRenderer.PX_W, SeotdaRenderer.PX_H, SeotdaRenderer.COLS * SeotdaRenderer.PX_W, SeotdaRenderer.ROWS * SeotdaRenderer.PX_H);
            if (dead || spare(be, me, pick, k)) ctx.fill(dx, y, dx + w, y + hgt, 0x90000000);
        }
        int[] h = now >= be.cardAt(me, 1) + SeotdaBlockEntity.FLY ? hand(be, me) : null;
        if (h != null) ctx.text(font, SeotdaBlockEntity.handName(h[0], h[1]), x, y - 12, dead ? MUTED : SeotdaRenderer.handColor(h), true);
    }
}
