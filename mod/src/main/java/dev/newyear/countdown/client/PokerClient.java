package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.PokerBlockEntity;
import dev.newyear.countdown.casino.PokerLayout;
import dev.newyear.countdown.casino.PokerPackets;
import dev.newyear.countdown.casino.PokerRules;
import dev.newyear.countdown.casino.PokerTable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 포커 클라이언트: 렌더러·규칙 화면 등록, 내 개인 카드 받기(HoleS2C), 금액 창 열기(AskS2C), 조준점이 가리키는 곳(자리·버튼·칩 받침·규칙판·눈사람),
 * 화면 표시. 오른쪽 위: 게임 종류·블라인드, 진행, 내 칩·팟. 핫바 오른쪽: 공용 카드 다섯 자리와 내 카드 두 장, 지금 족보. 조준점 아래: 조작 안내 한 줄 (아이콘 글리프).
 */
public final class PokerClient {
    public static final int NONE = 0, SEAT = 1, BUTTON = 2, RACK = 3, SIGN = 4, SNOWMAN = 5, FELT = 6, DECK = 7;

    public record Hover(BlockPos pos, int zone, int seat, int action) {}

    /** 테이블마다 내 개인 카드 {판 번호, 자리, 카드 0, 카드 1}. */
    private static final Map<BlockPos, int[]> HOLE = new HashMap<>();


    private PokerClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.POKER_BE, PokerRenderer::new);
        MenuScreens.register(Casino.POKER_MENU, PokerRulesScreen::new);
        HudElementRegistry.addLast(ModReg.id("poker_table"), PokerClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> hover() == null);
        ClientPlayNetworking.registerGlobalReceiver(PokerPackets.HoleS2C.ID, (payload, ctx) -> {
            if (HOLE.size() > 16) HOLE.clear();
            HOLE.put(payload.pos().immutable(), new int[]{payload.hand(), payload.seat(), payload.c0(), payload.c1()});
        });
        ClientPlayNetworking.registerGlobalReceiver(PokerPackets.AskS2C.ID, (payload, ctx) -> {
            Minecraft mc = ctx.client();
            if (mc.level != null && mc.level.getBlockEntity(payload.pos()) instanceof PokerBlockEntity) {
                mc.gui.setScreen(new PokerAmountScreen(payload.pos(), payload.mode(), payload.seat(), payload.values()));
            }
        });
    }

    /** 이 테이블에서 이번 판에 받은 내 카드 (자리 s, 모르면 null). 자리에 앉은 사람이 나여야 한다. */
    public static int[] myHole(PokerBlockEntity be, int s) {
        int[] h = HOLE.get(be.getBlockPos());
        if (h == null || h[0] != be.handNo || h[1] != s || !isMine(be.seats[s])) return null;
        return new int[]{h[2], h[3]};
    }

    static boolean isMine(PokerBlockEntity.Seat s) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && s.taken() && s.player.equals(mc.player.getUUID());
    }

    static int mySeat(PokerBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? -1 : be.seatOf(mc.player.getUUID());
    }

    /** 자리 s 의 카드 (공개됐으면 그대로, 내 자리면 받은 카드, 아니면 HIDDEN). */
    static int card(PokerBlockEntity be, int s, int k) {
        PokerBlockEntity.Seat seat = be.seats[s];
        if (seat.hole[k] >= 0) return seat.hole[k];
        int[] mine = myHole(be, s);
        return mine != null ? mine[k] : PokerRules.HIDDEN;
    }

    public static Hover hover() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        PokerBlockEntity be = PokerLayout.tableAt(mc.level, hit.getBlockPos());
        if (be == null) return null;
        Vec3 l = be.local(hit.getLocation());
        BlockPos pos = be.getBlockPos();
        int[] b = be.buttonAt(l);
        if (b != null) return new Hover(pos, BUTTON, b[0], b[1]);
        if (PokerTable.onRack(l.x, l.y, l.z)) return new Hover(pos, RACK, -1, -1);
        if (PokerTable.onSign(l.x, l.y, l.z)) return new Hover(pos, SIGN, -1, -1);
        if (PokerTable.onDeck(l.x, l.y, l.z)) return new Hover(pos, DECK, -1, -1);
        if (PokerTable.onSnowman(l.x, l.y, l.z)) return new Hover(pos, SNOWMAN, -1, -1);
        int s = PokerTable.seatAt(l.x, l.y, l.z);
        if (s >= 0) return new Hover(pos, SEAT, s, -1);
        return new Hover(pos, PokerTable.onFelt(l.x, l.z) ? FELT : NONE, -1, -1);
    }


    static long secs(long ticks) {
        return Math.max(0, (ticks + 19) / 20);
    }

    /** 홀덤을 시작하려고 "딜" 을 누른 사람 수 (앉은 사람 중). */
    static int readyCount(PokerBlockEntity be) {
        int n = 0;
        for (PokerBlockEntity.Seat s : be.seats) if (s.taken() && be.ready.contains(s.player)) n++;
        return n;
    }

    /** 진행 한 줄 (눈사람 위 글과 화면 오른쪽 위가 같이 쓴다). */
    static Component status(PokerBlockEntity be, long now) {
        Minecraft mc = Minecraft.getInstance();
        UUID me = mc.player == null ? null : mc.player.getUUID();
        String k = "casino.newyearcountdown.poker.status.";
        return switch (be.phase) {
            case PokerBlockEntity.SHUFFLE -> Component.translatable(k + "shuffle");
            case PokerBlockEntity.DEALING -> Component.translatable(k + "dealing");
            case PokerBlockEntity.BETTING -> {
                int s = be.activeSeat();
                if (s < 0) yield Component.empty();
                yield me != null && me.equals(be.seats[s].player) ? Component.translatable(k + "my_turn", secs(be.turnEnd - now))
                        : Component.translatable(k + "turn", be.seats[s].name, secs(be.turnEnd - now));
            }
            case PokerBlockEntity.STREET -> {
                boolean runout = be.bet != null && be.bet.toAct < 0;
                String street = be.board.size() < 3 ? "street.flop" : be.board.size() < 4 ? "street.turn" : "street.river";
                yield Component.translatable(runout ? k + "runout" : k + street);
            }
            case PokerBlockEntity.C_DECIDE -> {
                PokerBlockEntity.Seat s = be.seats[Math.max(0, be.casinoSeat)];
                yield me != null && me.equals(s.player) ? Component.translatable(k + "c_my_decide", secs(be.turnEnd - now))
                        : Component.translatable(k + "c_decide", s.name, secs(be.turnEnd - now));
            }
            case PokerBlockEntity.C_RUNOUT -> Component.translatable(be.dealerShown ? k + "c_reveal" : k + "c_runout");
            case PokerBlockEntity.RESULT -> resultLine(be);
            default -> {
                int n = be.seatedCount();
                if (n == 0) yield Component.translatable(k + "idle");
                if (n == 1) yield Component.translatable(be.config.casino() ? k + "alone" : k + "alone_wait");
                yield be.deadline < 0 ? Component.translatable(k + "waiting")
                        : Component.translatable(k + "starting", secs(be.deadline - now), readyCount(be), n);
            }
        };
    }

    /** 결과 줄: 홀덤은 가장 많이 받은 사람과 족보, 카지노 홀덤은 결과. */
    static Component resultLine(PokerBlockEntity be) {
        if (be.mode == PokerBlockEntity.CASINO && be.casinoSeat >= 0) {
            PokerBlockEntity.Seat s = be.seats[be.casinoSeat];
            long net = s.won - s.wagered;
            if (s.won < 0) return Component.empty();
            String key = net > 0 ? "win" : net == 0 ? "push" : "lose";
            return Component.translatable("casino.newyearcountdown.poker.status.c_" + key, CasinoChips.format(Math.abs(net)));
        }
        int best = -1;
        long bestWon = 0;
        for (int i = 0; i < be.seats.length; i++) {
            PokerBlockEntity.Seat s = be.seats[i];
            if (s.inHand && s.won > bestWon) {
                best = i;
                bestWon = s.won;
            }
        }
        if (best < 0) return Component.empty();
        PokerBlockEntity.Seat s = be.seats[best];
        return s.score >= 0 && s.shown ? Component.translatable("casino.newyearcountdown.poker.status.won_with", s.name, PokerBlockEntity.handName(s.score), CasinoChips.format(bestWon))
                : Component.translatable("casino.newyearcountdown.poker.status.won", s.name, CasinoChips.format(bestWon));
    }

    /** 내 카드와 공용 카드로 본 지금 족보 이름 (카드가 없으면 null). */
    static Component myHandName(PokerBlockEntity be, int s) {
        int[] h = myHole(be, s);
        if (h == null || h[0] < 0) return null;
        List<Integer> all = new ArrayList<>();
        for (int c : h) if (c >= 0) all.add(c);
        for (int i = 0; i < be.board.size(); i++) if (i < be.boardT.size() && Minecraft.getInstance().level.getGameTime() >= be.boardT.get(i) + PokerBlockEntity.FLY) all.add(be.board.get(i));
        int score = PokerRules.partialScore(all);
        return score < 0 ? null : PokerBlockEntity.handName(score);
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        Hover h = hover();
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof PokerBlockEntity be)) return;
        Font font = mc.font;
        int w = ctx.guiWidth(), hgt = ctx.guiHeight();
        long now = mc.level.getGameTime();
        int mine = mySeat(be);
        int active = be.activeSeat();
        boolean myTurn = mine >= 0 && active == mine;

        // 오른쪽 위: 게임 · 진행 · 내 칩 · 팟
        int y = 22;
        Component game = be.mode == PokerBlockEntity.CASINO && be.inHand()
                ? Component.translatable("casino.newyearcountdown.poker.hud.casino", CasinoChips.format(be.seats[Math.max(0, be.casinoSeat)].ante))
                : Component.translatable("casino.newyearcountdown.poker.hud.holdem", CasinoChips.format(be.config.sb()), CasinoChips.format(be.config.bb()));
        ctx.text(font, game, w - 8 - font.width(game), y, 0xFFB8E0E8, true);
        y += 11;
        Component phase = status(be, now);
        ctx.text(font, phase, w - 8 - font.width(phase), y, myTurn ? 0xFFFFD54F : 0xFFFFFFFF, true);
        y += 11;
        Component money = mine >= 0
                ? Component.translatable("casino.newyearcountdown.poker.hud.money_seated", CasinoChips.format(be.seats[mine].stack), CasinoChips.format(CasinoBank.chipValue(mc.player)))
                : Component.translatable("casino.newyearcountdown.poker.hud.money", CasinoChips.format(CasinoBank.chipValue(mc.player)));
        ctx.text(font, money, w - 8 - font.width(money), y, 0xFFFFE9A8, true);
        y += 11;
        long pot = be.pot();
        if (be.bet != null && be.phase != PokerBlockEntity.RESULT) {
            long onTable = 0;
            for (long b : be.bet.bet) onTable += b;
            Component potLine = Component.translatable("casino.newyearcountdown.poker.hud.pot", CasinoChips.format(pot + onTable));
            ctx.text(font, potLine, w - 8 - font.width(potLine), y, 0xFFE8C46A, true);
            if (myTurn && be.bet.toCall(mine) > 0) {
                y += 11;
                Component call = Component.translatable("casino.newyearcountdown.poker.hud.to_call", CasinoChips.format(be.bet.toCall(mine)));
                ctx.text(font, call, w - 8 - font.width(call), y, 0xFFFFD54F, true);
            }
        }

        // 핫바 오른쪽: 위 줄은 공용 카드 다섯 자리(아직 안 나온 자리는 빈 칸), 아래 줄은 내 카드 두 장과 지금 족보.
        // 판이 끝나면 이긴 다섯 장에 금 테를 두른다. 자리에 없거나 이번 판에 빠졌으면 공용 카드만.
        if (be.inHand()) drawCards(ctx, font, be, mine, w, hgt, now);

        // 조준점 아래: 조작 안내 한 줄
        int cy = hgt / 2 + 12;
        if (h == null) {
            if (myTurn) ctx.centeredText(font, Component.translatable("casino.newyearcountdown.poker.hint.turn"), w / 2, cy, 0xFFFFD54F);
            return;
        }
        Component hint = null;
        int color = HINT;
        String k = "casino.newyearcountdown.poker.";
        switch (h.zone()) {
            case SEAT -> {
                PokerBlockEntity.Seat seat = be.seats[h.seat()];
                if (!seat.taken()) {
                    long have = CasinoBank.chipValue(mc.player);
                    if (mine >= 0) {
                        hint = Component.translatable(k + "already", mine + 1);
                        color = MUTED;
                    } else if (have < be.config.minBuyIn()) {
                        hint = Component.translatable(k + "need_buyin", CasinoChips.format(be.config.minBuyIn()), CasinoChips.format(have));
                        color = MUTED;
                    } else hint = Component.translatable(k + "hud.sit", CasinoChips.format(be.config.minBuyIn()), CasinoChips.format(be.config.maxBuyIn()));
                } else if (isMine(seat)) {
                    hint = seat.inHand && be.inHand() ? Component.translatable(k + "hud.leave_hand")
                            : Component.translatable(k + "hud.mine", CasinoChips.format(seat.stack));
                } else {
                    hint = Component.translatable(k + "hud.seat_of", seat.name, CasinoChips.format(seat.stack));
                    color = MUTED;
                }
            }
            case BUTTON -> {
                PokerBlockEntity.Seat seat = be.seats[h.seat()];
                if (!isMine(seat)) {
                    hint = Component.translatable(k + "not_yours", seat.name);
                    color = MUTED;
                } else {
                    long cost = be.cost(h.seat(), h.action());
                    hint = Component.translatable(k + "tip." + PokerBlockEntity.ACTION_IDS[h.action()], CasinoChips.format(cost),
                            CasinoChips.format(be.seats[h.seat()].ante));
                }
            }
            case RACK -> hint = Component.translatable("casino.newyearcountdown.hud.tray");
            case SIGN -> hint = Component.translatable(mc.player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)
                    ? k + "hud.sign_admin" : k + "hud.sign");
            case SNOWMAN -> hint = Component.translatable(k + "hud.snowman");
            case DECK -> {
                hint = Component.translatable(k + "hud.deck");
                color = MUTED;
            }
            case FELT -> {
                if (myTurn) hint = Component.translatable(k + "hint.turn");
                else if (mine < 0) hint = Component.translatable(k + "hint.seat");
            }
            default -> {
            }
        }
        if (hint != null) ctx.centeredText(font, hint, w / 2, cy, color);
    }

    /** 오른쪽 아래 카드 판: 공용 카드 줄 + 내 카드 줄. 화면이 좁으면 카드를 줄여 핫바와 겹치지 않게. */
    private static void drawCards(GuiGraphicsExtractor ctx, Font font, PokerBlockEntity be, int mine, int w, int hgt, long now) {
        int gap = 3;
        int left = w / 2 + 91 + 8, room = w - 6 - left;
        int cw = Mth.clamp((room - 4 * gap) / 5, 16, 26), ch = Math.round(cw * 1.38f);
        int rowW = 5 * cw + 4 * gap;
        int x0 = Math.max(left, w - 6 - rowW);
        int y0 = hgt - ch - 3;
        boolean settled = be.phase == PokerBlockEntity.RESULT && now - be.settledAt > 8;
        Set<Integer> win = settled ? PokerRenderer.winningFive(be) : Set.of();

        int[] hole = null;
        boolean folded = false;
        if (mine >= 0 && be.seats[mine].inHand) {
            hole = myHole(be, mine);
            folded = be.mode == PokerBlockEntity.HOLDEM ? be.bet != null && !be.bet.live[mine] : be.casinoFolded;
        }
        int boardY = hole != null ? y0 - ch - 7 : y0;
        for (int k = 0; k < 5; k++) {
            int x = x0 + k * (cw + gap);
            boolean out = k < be.board.size() && k < be.boardT.size() && now >= be.boardT.get(k) + PokerBlockEntity.FLY;
            if (out) drawCard(ctx, x, boardY, cw, ch, be.board.get(k), false, win.contains(be.board.get(k)));
            else {
                ctx.fill(x, boardY, x + cw, boardY + ch, 0x50000000);
                ctx.outline(x, boardY, cw, ch, 0x70E8C46A);
            }
        }
        if (hole == null) return;
        PokerBlockEntity.Seat seat = be.seats[mine];
        for (int k = 0; k < 2; k++) {
            if (k >= seat.holeN || now < seat.holeT[k] + PokerBlockEntity.FLY) continue;
            drawCard(ctx, x0 + k * (cw + gap), y0, cw, ch, hole[k], folded, win.contains(hole[k]));
        }
        Component name = folded ? Component.translatable("casino.newyearcountdown.poker.last.fold") : myHandName(be, mine);
        if (name == null) return;
        int nx = x0 + 2 * (cw + gap) + 3, ny = y0 + ch / 2 - 4;
        if (nx + font.width(name) > w - 2) {
            nx = x0;
            ny = boardY - 11;
        }
        ctx.text(font, name, nx, ny, folded ? 0xFFA0A8B0 : 0xFFFFE9A8, true);
    }

    static void drawCard(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int card, boolean dim) {
        drawCard(ctx, x, y, w, h, card, dim, false);
    }

    /** 카드 그림 한 장 (카드 묶음에서 잘라 w × h 로). 엎은 카드는 뒷면, dim 이면 어둡게. */
    static void drawCard(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int card, boolean dim, boolean lit) {
        int col = card < 0 ? 0 : card % 13, row = card < 0 ? 4 : card / 13;
        if (lit) ctx.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xFFE8C46A);
        else ctx.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xC0000000);
        ctx.blit(RenderPipelines.GUI_TEXTURED, BlackjackRenderer.CARDS, x, y, col * BlackjackRenderer.CELL_W, row * BlackjackRenderer.CELL_H, w, h,
                BlackjackRenderer.CELL_W, BlackjackRenderer.CARD_PX_H, BlackjackRenderer.ATLAS_W, BlackjackRenderer.ATLAS_H);
        if (dim) ctx.fill(x, y, x + w, y + h, 0x90000000);
    }

    private static final int HINT = 0xFFFFFFFF, MUTED = 0xB0D0D6DE;
}
