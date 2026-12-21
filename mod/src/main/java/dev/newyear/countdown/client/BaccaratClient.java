package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.BaccaratBlockEntity;
import dev.newyear.countdown.casino.BaccaratRules;
import dev.newyear.countdown.casino.BlackjackRules;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import java.util.List;
import java.util.UUID;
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
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 바카라 클라이언트: 렌더러 등록, 조준점이 가리키는 곳, 화면 표시.
 * 오른쪽 위: 이번 판에 건 칩, 진행, 가진 칩, 칸마다 내가 건 칩. 오른쪽 아래: 지금 쪼는 카드를 크게. 조준점 아래: 조작 안내 한 줄.
 */
public final class BaccaratClient {
    private static final String K = "casino.newyearcountdown.baccarat.";
    private static final int HINT = 0xFFFFFFFF, MUTED = 0xB0D0D6DE;

    /** zone·a 는 BaccaratBlockEntity.zone 의 결과 그대로. */
    public record Hover(BlockPos pos, int zone, int a) {}

    private BaccaratClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.BACCARAT.type, BaccaratRenderer::new);
        HudElementRegistry.addLast(ModReg.id("baccarat_table"), BaccaratClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> hover() == null);
    }

    static boolean isMe(UUID id) {
        return id != null && id.equals(me());
    }

    private static UUID me() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? new UUID(0, 0) : mc.player.getUUID();
    }

    static long myStake(BaccaratBlockEntity be) {
        return be.stakeOf(me());
    }

    static long myAgain(BaccaratBlockEntity be) {
        return be.againValue(me());
    }

    static boolean voted(BaccaratBlockEntity be) {
        return be.votes.contains(me());
    }

    public static Hover hover() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        BaccaratBlockEntity be = Casino.BACCARAT.tableAt(mc.level, hit.getBlockPos());
        if (be == null) return null;
        int[] z = be.zone(be.local(hit.getLocation()));
        return new Hover(be.getBlockPos(), z[0], z[1]);
    }

    /** 결과가 난 판에서 딴 칸인지. */
    static boolean won(BaccaratBlockEntity be, int zone) {
        return BaccaratRules.returned(zone, 2, be.cards[0], be.cards[1]) > 2;
    }

    /** 손 위에 뜨는 "플레이어 7" (아직 펼친 카드가 없으면 null). */
    static Component total(BaccaratBlockEntity be, int side, double time) {
        List<Integer> shown = be.shown(side, time);
        if (shown.isEmpty()) return null;
        return Component.translatable(shown.size() == 2 && BaccaratRules.natural(shown) ? K + "label.natural" : K + "label.total", BaccaratBlockEntity.zoneName(side), BaccaratRules.total(shown));
    }

    /** 진행 한 줄 (눈사람 위 글과 화면 오른쪽 위가 같이 쓴다). */
    static Component status(BaccaratBlockEntity be, long now) {
        return switch (be.phase) {
            case BaccaratBlockEntity.OPEN -> {
                int n = be.bettors().size();
                if (n == 0 || be.deadline < 0) yield Component.translatable(K + "status.idle");
                long secs = FarkleClient.secs(be.deadline - now);
                yield n == 1 ? Component.translatable(K + "status.betting", secs) : Component.translatable(K + "status.betting_n", secs, be.voted(), n);
            }
            case BaccaratBlockEntity.SHUFFLE -> Component.translatable(K + "status.shuffle");
            case BaccaratBlockEntity.DEAL -> Component.translatable(K + "no_more");
            case BaccaratBlockEntity.REVEAL -> {
                Component side = BaccaratBlockEntity.zoneName(be.turn);
                if (be.peeling() < 0) yield Component.translatable(K + "status.open", side);
                yield isMe(be.squeezer[be.turn]) ? Component.translatable(K + "status.my_squeeze", side) : Component.translatable(K + "status.squeeze", be.squeezerName[be.turn], side);
            }
            default -> Component.translatable(K + "result." + BaccaratRules.ZONE_IDS[BaccaratRules.winner(be.cards[0], be.cards[1])], BaccaratRules.total(be.cards[0]), BaccaratRules.total(be.cards[1]));
        };
    }

    /** 눈사람 위의 짧은 글: 끗수는 카드 위에 이미 있으니 이긴 쪽만, 쪼는 사람 화면에는 누구 카드인지만. */
    static Component shortStatus(BaccaratBlockEntity be, long now) {
        if (be.phase == BaccaratBlockEntity.RESULT) return Component.translatable(K + "win." + BaccaratRules.ZONE_IDS[BaccaratRules.winner(be.cards[0], be.cards[1])]);
        if (be.phase == BaccaratBlockEntity.REVEAL && isMe(be.squeezer[be.turn])) return Component.translatable(K + "status.open", BaccaratBlockEntity.zoneName(be.turn));
        return status(be, now);
    }

    private static void right(GuiGraphicsExtractor ctx, Font font, Component t, int y, int color) {
        ctx.text(font, t, ctx.guiWidth() - 8 - font.width(t), y, color, true);
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof BaccaratBlockEntity be)) return;
        Hover h = hover();
        Font font = mc.font;
        long now = mc.level.getGameTime();
        boolean mySqueeze = be.peeling() >= 0 && isMe(be.squeezer[be.turn]);
        long stake = myStake(be);

        int y = 22;
        right(ctx, font, stake > 0 ? Component.translatable(K + "hud.game_stake", CasinoChips.format(stake)) : Component.translatable(K + "hud.game"), y, 0xFFCFC4F2);
        right(ctx, font, status(be, now), y += 11, mySqueeze ? 0xFFFFD54F : 0xFFFFFFFF);
        right(ctx, font, Component.translatable("casino.newyearcountdown.farkle.hud.money", CasinoChips.format(CasinoBank.chipValue(mc.player))), y += 11, 0xFFFFE9A8);
        y += 3;
        for (int z = 0; z < BaccaratRules.ZONES && stake > 0; z++) {
            long v = be.stakeOf(mc.player.getUUID(), z);
            if (v <= 0) continue;
            boolean won = be.phase == BaccaratBlockEntity.RESULT && won(be, z);
            right(ctx, font, Component.translatable(K + "hud.row", BaccaratBlockEntity.zoneName(z), CasinoChips.format(v)), y += 11, won ? 0xFFFFD54F : BaccaratRenderer.SIDE_COLOR[z]);
        }
        drawSqueeze(ctx, font, be, now + tick.getGameTimeDeltaPartialTick(false));

        int cx = ctx.guiWidth() / 2, cy = ctx.guiHeight() / 2 + 12;
        Component hint = h == null ? null : hint(mc, be, h, mySqueeze, stake);
        if (hint != null) ctx.centeredText(font, hint, cx, cy, HINT);
        else if (mySqueeze) ctx.centeredText(font, Component.translatable(K + "hint.squeeze", BaccaratBlockEntity.zoneName(be.turn)), cx, cy, 0xFFFFD54F);
    }

    private static Component hint(Minecraft mc, BaccaratBlockEntity be, Hover h, boolean mySqueeze, long stake) {
        switch (h.zone()) {
            case BaccaratBlockEntity.ZONE -> {
                if (be.phase != BaccaratBlockEntity.OPEN) return null;
                int tier = Casino.tierOf(mc.player.getMainHandItem());
                long mine = be.stakeOf(mc.player.getUUID(), h.a());
                Component zone = BaccaratBlockEntity.zoneName(h.a());
                if (tier < 0) return Component.translatable(mine > 0 ? K + "hud.take" : K + "need_chip", zone, CasinoChips.format(mine));
                return Component.translatable(mine > 0 ? K + "hud.bet_more" : K + "hud.bet", zone, CasinoChips.format(CasinoChips.VALUES[tier]));
            }
            case BaccaratBlockEntity.HAND -> {
                return mySqueeze && h.a() == be.turn ? Component.translatable(K + "hud.squeeze") : null;
            }
            case BaccaratBlockEntity.BUTTON -> {
                if (h.a() == BaccaratBlockEntity.BTN_AGAIN) {
                    long again = myAgain(be);
                    return again > 0 && stake == 0 ? Component.translatable(K + "tip.again", CasinoChips.format(again)) : null;
                }
                return Component.translatable(stake == 0 ? K + "bet_first" : voted(be) ? K + "tip.voted" : K + "tip.deal");
            }
            case BaccaratBlockEntity.SHOE -> {
                return be.phase == BaccaratBlockEntity.OPEN && stake > 0 && !voted(be) ? Component.translatable(K + "tip.deal") : null;
            }
            case BaccaratBlockEntity.RACK -> {
                return Component.translatable("casino.newyearcountdown.hud.tray");
            }
            case BaccaratBlockEntity.SNOWMAN, BaccaratBlockEntity.BOARD -> {
                return Component.translatable("casino.newyearcountdown.farkle.hud.snowman");
            }
            default -> {
                return null;
            }
        }
    }

    // ------------------------------------------------------------------ 쪼는 카드를 크게

    /** 화면 오른쪽 아래: 지금 쪼는 카드. 가까운 끝에서 접혀 올라가며 앞면이 조금씩 보이고, 다 뒤집히면 잠깐 앞면을 보여 준다. */
    private static void drawSqueeze(GuiGraphicsExtractor ctx, Font font, BaccaratBlockEntity be, double time) {
        if (be.phase != BaccaratBlockEntity.REVEAL) return;
        int side = be.turn, k = be.peeling(), shown = -1;
        for (int i = 0; i < be.cards[side].size(); i++) {
            long t = be.openAt[side][i];
            if (t != BaccaratBlockEntity.NEVER && time - t < 13 && be.openFrom > 0) shown = i;
        }
        if (shown < 0 && (k < 0 || time < be.dealtAt[side][k] + BaccaratBlockEntity.FLY)) return;
        int i = shown >= 0 ? shown : k, card = be.cards[side].get(i);
        boolean wide = i == 2;
        int ch = ctx.guiHeight() < 260 ? 66 : ctx.guiHeight() < 420 ? 88 : 132, cw = ch * BlackjackRenderer.CELL_W / BlackjackRenderer.CARD_PX_H;
        int w = wide ? ch : cw, hh = wide ? cw : ch;
        Component title = Component.translatable(K + "hud.card", BaccaratBlockEntity.zoneName(side), i + 1);
        // 판의 너비는 세 장 모두 같게: 눕힌 카드와 제목 중 넓은 쪽
        int panel = Math.max(ch, font.width(title)) + 10, left = ctx.guiWidth() - 6 - panel, x = left + (panel - w) / 2, y = ctx.guiHeight() - 41 - hh;
        ctx.fill(left, y - 5, left + panel, y + hh + 16, 0xA0101820);
        ctx.outline(left, y - 5, panel, hh + 21, 0x80E8C46A);
        // 제목은 아래에: 접힌 카드는 위로 넘어온다
        ctx.text(font, title, x + w / 2 - font.width(title) / 2, y + hh + 5, BaccaratRenderer.SIDE_COLOR[side], true);
        ctx.pose().pushMatrix();
        ctx.pose().translate(x, y);
        if (wide) {
            // 눕힌 카드: 카드의 위쪽이 화면 왼쪽
            ctx.pose().translate(0, cw);
            ctx.pose().rotate((float) (-Math.PI / 2));
        }
        double c = Math.min(0.94, BaccaratRenderer.curl(BaccaratRenderer.peel(be, time)));
        if (shown >= 0) blit(ctx, BlackjackRenderer.CARDS, card, 0, 0, 0, 0, cw, ch, cw, ch);
        else if (wide) {
            // 왼쪽 변(가까운 끝)이 접혀 넘어간다: 접힌 자리부터 오른쪽 변의 무늬가 보인다
            int f = (int) Math.round(c * cw);
            blit(ctx, BlackjackRenderer.CARDS, BlackjackRules.HIDDEN, f, 0, f, 0, cw - f, ch, cw, ch);
            blit(ctx, BaccaratRenderer.SQUEEZE, card, f, 0, cw - f, 0, f, ch, cw, ch);
            if (f > 0) ctx.fill(f, 0, f + 1, ch, 0x60000000);
        } else {
            int f = (int) Math.round(c * ch);
            blit(ctx, BlackjackRenderer.CARDS, BlackjackRules.HIDDEN, 0, 0, 0, 0, cw, ch - f, cw, ch);
            blit(ctx, BaccaratRenderer.SQUEEZE, card, 0, ch - 2 * f, 0, 0, cw, f, cw, ch);
            if (f > 0) ctx.fill(0, ch - f - 1, cw, ch - f, 0x60000000);
        }
        ctx.pose().popMatrix();
    }

    /** 카드 그림(화면에서 cw × ch)의 (sx, sy) 부터 w × h 만큼을 (x, y) 에. */
    private static void blit(GuiGraphicsExtractor ctx, Identifier tex, int card, int x, int y, int sx, int sy, int w, int h, int cw, int ch) {
        if (w <= 0 || h <= 0) return;
        float[] uv = BlackjackRenderer.uv(card);
        int tw = BlackjackRenderer.ATLAS_W * cw / BlackjackRenderer.CELL_W, th = BlackjackRenderer.ATLAS_H * ch / BlackjackRenderer.CARD_PX_H;
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, uv[0] * tw + sx, uv[1] * th + sy, w, h, tw, th);
    }
}
