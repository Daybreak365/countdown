package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.BlackjackBlockEntity;
import dev.newyear.countdown.casino.BlackjackLayout;
import dev.newyear.countdown.casino.BlackjackRules;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 블랙잭 클라이언트: 렌더러·규칙 화면 등록, 조준점이 가리키는 자리(베팅 동그라미·버튼·칩 받침·안내판·눈사람, 테두리 대신 렌더러가 강조),
 * 화면 표시. 오른쪽 위: 가까운 테이블의 진행·내 칩·최근 딜러 결과. 조준점 아래: 조작 안내 한 줄 (마우스·SHIFT 는 아이콘 글리프).
 */
public final class BlackjackClient {
    public static final int NONE = 0, SEAT = 1, BUTTON = 2, RACK = 3, SIGN = 4, SNOWMAN = 5, FELT = 6, SHOE = 7;

    /** 조준점이 가리키는 테이블과 자리. SEAT 면 seat 가 자리 번호, BUTTON 이면 seat 와 action. */
    public record Hover(BlockPos pos, int zone, int seat, int action) {}

    private static BlockPos nearPos;
    private static double nearDist;
    private static long nearNanos;

    private BlackjackClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.BLACKJACK_BE, BlackjackRenderer::new);
        MenuScreens.register(Casino.BLACKJACK_MENU, BlackjackRulesScreen::new);
        HudElementRegistry.addLast(ModReg.id("blackjack_table"), BlackjackClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> hover() == null);
    }

    public static Hover hover() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        BlackjackBlockEntity be = BlackjackLayout.tableAt(mc.level, hit.getBlockPos());
        if (be == null) return null;
        Vec3 l = be.local(hit.getLocation());
        BlockPos pos = be.getBlockPos();
        int[] b = be.buttonAt(l);
        if (b != null) return new Hover(pos, BUTTON, b[0], b[1]);
        if (BlackjackTable.onRack(l.x, l.y, l.z)) return new Hover(pos, RACK, -1, -1);
        if (BlackjackTable.onSign(l.x, l.y, l.z)) return new Hover(pos, SIGN, -1, -1);
        if (BlackjackTable.onShoe(l.x, l.y, l.z)) return new Hover(pos, SHOE, -1, -1);
        if (BlackjackTable.onSnowman(l.x, l.y, l.z)) return new Hover(pos, SNOWMAN, -1, -1);
        int s = BlackjackTable.seatAt(l.x, l.y, l.z);
        if (s >= 0) return new Hover(pos, SEAT, s, -1);
        return new Hover(pos, BlackjackTable.onFelt(l.x, l.z) ? FELT : NONE, -1, -1);
    }

    static boolean isMine(BlackjackBlockEntity.Seat s) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && s.taken() && s.player.equals(mc.player.getUUID());
    }

    /** 딜을 누른 사람 수 (자리에 앉은 사람 중). */
    static int readyCount(BlackjackBlockEntity be) {
        int n = 0;
        for (UUID id : be.players()) if (be.ready.contains(id)) n++;
        return n;
    }

    /** 렌더러가 매 프레임 알려 주는 가까운 테이블. */
    static void seen(BlockPos pos, double dist) {
        long now = System.nanoTime();
        if (nearPos == null || now - nearNanos > 150_000_000L || dist < nearDist || pos.equals(nearPos)) {
            nearPos = pos;
            nearDist = dist;
            nearNanos = now;
        }
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        Hover h = hover();
        BlockPos pos = h != null ? h.pos() : (nearPos != null && System.nanoTime() - nearNanos < 300_000_000L && nearDist < 9 ? nearPos : null);
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof BlackjackBlockEntity be)) return;
        Font font = mc.font;
        int w = ctx.guiWidth(), hgt = ctx.guiHeight();
        long now = mc.level.getGameTime();
        UUID me = mc.player.getUUID();

        // 오른쪽 위: 진행 · 내 칩 · 최근 딜러 결과
        Component phase = switch (be.phase) {
            case BlackjackBlockEntity.SHUFFLE -> Component.translatable("casino.newyearcountdown.blackjack.status.shuffle");
            case BlackjackBlockEntity.DEALING -> Component.translatable("casino.newyearcountdown.blackjack.status.dealing");
            case BlackjackBlockEntity.INSURANCE -> Component.translatable("casino.newyearcountdown.blackjack.status.insurance", BlackjackRenderer.secs(be.phaseEnd - now));
            case BlackjackBlockEntity.PLAYING -> be.activeSeat >= 0 && me.equals(be.seats[be.activeSeat].player)
                    ? Component.translatable("casino.newyearcountdown.blackjack.hud.my_turn", BlackjackRenderer.secs(be.turnEnd - now))
                    : Component.translatable("casino.newyearcountdown.blackjack.status.turn", be.activeSeat >= 0 ? be.seats[be.activeSeat].name : "", BlackjackRenderer.secs(be.turnEnd - now));
            case BlackjackBlockEntity.DEALER -> Component.translatable("casino.newyearcountdown.blackjack.status.dealer");
            case BlackjackBlockEntity.RESULT -> Component.translatable("casino.newyearcountdown.hud.result",
                    be.history.isEmpty() ? Component.empty() : BlackjackBlockEntity.dealerText(be.history.get(0)));
            default -> be.anyTaken()
                    ? Component.translatable("casino.newyearcountdown.blackjack.status.betting", BlackjackRenderer.secs(be.deadline - now), readyCount(be), be.players().size())
                    : Component.translatable("casino.newyearcountdown.blackjack.status.idle");
        };
        int y = 22;
        boolean myTurn = be.phase == BlackjackBlockEntity.PLAYING && be.activeSeat >= 0 && me.equals(be.seats[be.activeSeat].player);
        ctx.text(font, phase, w - 8 - font.width(phase), y, myTurn ? 0xFFFFD54F : 0xFFFFFFFF, true);
        y += 11;
        Component money = Component.translatable("casino.newyearcountdown.hud.money", CasinoChips.format(CasinoBank.chipValue(mc.player)), CasinoChips.format(be.stakeOf(me)));
        ctx.text(font, money, w - 8 - font.width(money), y, 0xFFFFE9A8, true);
        y += 11;
        if (!be.history.isEmpty()) {
            int x = w - 8;
            int shown = Math.min(8, be.history.size());
            for (int i = shown - 1; i >= 0; i--) {
                int code = be.history.get(i);
                String t = code == BlackjackBlockEntity.DEALER_BJ ? "BJ" : code >= BlackjackBlockEntity.DEALER_BUST
                        ? Component.translatable("casino.newyearcountdown.blackjack.hud.bust").getString() : String.valueOf(code);
                int c = code == BlackjackBlockEntity.DEALER_BJ ? 0xFFFFD54F : code >= BlackjackBlockEntity.DEALER_BUST ? 0xFF7BE08A : 0xFFFF9A8A;
                x -= font.width(t);
                ctx.text(font, t, x, y, i == 0 ? c : (c & 0x00FFFFFF) | 0xB0000000, true);
                x -= 4;
            }
            Component last = Component.translatable("casino.newyearcountdown.blackjack.hud.history");
            ctx.text(font, last, x - font.width(last), y, 0xFF9AA7B8, true);
        }

        // 조준점 아래: 조작 안내 한 줄
        if (h == null) {
            if (myTurn) ctx.centeredText(font, Component.translatable("casino.newyearcountdown.blackjack.hint.turn"), w / 2, hgt / 2 + 12, 0xFFFFD54F);
            return;
        }
        int cy = hgt / 2 + 12;
        int tier = RouletteClient.heldTier();
        Component hint = null;
        int color = HINT;
        switch (h.zone()) {
            case SEAT -> {
                BlackjackBlockEntity.Seat seat = be.seats[h.seat()];
                if (be.phase != BlackjackBlockEntity.OPEN) {
                    hint = seat.taken() ? Component.translatable("casino.newyearcountdown.blackjack.hud.seat_of", seat.name, CasinoChips.format(seat.wagered))
                            : Component.translatable("casino.newyearcountdown.hud.locked");
                    color = MUTED;
                } else if (seat.taken() && !isMine(seat)) {
                    hint = Component.translatable("casino.newyearcountdown.blackjack.seat_taken", seat.name);
                    color = MUTED;
                } else if (tier < 0) hint = Component.translatable(seat.taken() ? "casino.newyearcountdown.blackjack.hud.mine_need_chip" : "casino.newyearcountdown.hud.need_chip");
                else hint = Component.translatable(seat.taken() ? "casino.newyearcountdown.blackjack.hud.bet_more" : "casino.newyearcountdown.blackjack.hud.bet",
                            Casino.chipName(tier), CasinoChips.format(CasinoChips.VALUES[tier]), CasinoChips.format(be.config.minBet()), CasinoChips.format(be.config.maxBet()));
            }
            case BUTTON -> {
                BlackjackBlockEntity.Seat seat = be.seats[h.seat()];
                if (!isMine(seat)) {
                    hint = Component.translatable("casino.newyearcountdown.blackjack.not_yours", seat.name);
                    color = MUTED;
                } else {
                    long cost = be.cost(h.seat(), h.action());
                    String key = "casino.newyearcountdown.blackjack.tip." + BlackjackBlockEntity.ACTION_IDS[h.action()];
                    hint = Component.translatable(key, CasinoChips.format(cost));
                    if (cost > CasinoBank.chipValue(mc.player)) {
                        hint = Component.translatable("casino.newyearcountdown.blackjack.cant_afford", CasinoChips.format(cost));
                        color = MUTED;
                    }
                }
            }
            case RACK -> hint = Component.translatable("casino.newyearcountdown.hud.tray");
            case SIGN -> hint = Component.translatable(mc.player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)
                    ? "casino.newyearcountdown.blackjack.hud.sign_admin" : "casino.newyearcountdown.blackjack.hud.sign");
            case SNOWMAN -> hint = Component.translatable("casino.newyearcountdown.blackjack.hud.snowman");
            case SHOE -> hint = Component.translatable("casino.newyearcountdown.blackjack.hud.shoe", be.shoeLeft, be.config.decks());
            case FELT -> {
                if (be.phase == BlackjackBlockEntity.OPEN) hint = Component.translatable("casino.newyearcountdown.blackjack.hint.circle");
                else if (myTurn) hint = Component.translatable("casino.newyearcountdown.blackjack.hint.turn");
            }
            default -> {
            }
        }
        if (hint != null) ctx.centeredText(font, hint, w / 2, cy, color);
    }

    /** 안내 글자색: 아이콘 글리프가 제 색으로 보이도록 흰색, 할 수 없는 동작은 옅게. */
    private static final int HINT = 0xFFFFFFFF, MUTED = 0xB0D0D6DE;

    /** 규칙 화면에서 쓰는: 지금 규칙의 기대 반환 글. */
    static String rtpText(BlackjackRules.Config c) {
        return String.format(java.util.Locale.ROOT, "%.1f", BlackjackRules.rtp(c));
    }
}
