package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.FarkleBlockEntity;
import dev.newyear.countdown.casino.FarkleLayout;
import dev.newyear.countdown.casino.FarkleRules;
import dev.newyear.countdown.casino.FarkleTable;
import java.util.Locale;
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
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 파클 클라이언트: 렌더러 등록, 조준점이 가리키는 곳(주사위·버튼·컵·판·자리·점수판 …), 화면 표시.
 * 오른쪽 위: 목표·판돈, 진행, 가진 칩, 사람마다 점수. 핫바 오른쪽: 이번 차례 주사위 여섯과 모은 점수. 조준점 아래: 조작 안내 한 줄 (아이콘 글리프).
 */
public final class FarkleClient {
    private static final String K = "casino.newyearcountdown.farkle.";
    private static final int HINT = 0xFFFFFFFF, MUTED = 0xB0D0D6DE;

    /** zone·a·b 는 FarkleBlockEntity.zone 의 결과 그대로. */
    public record Hover(BlockPos pos, int zone, int a, int b) {}

    private FarkleClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.FARKLE_BE, FarkleRenderer::new);
        HudElementRegistry.addLast(ModReg.id("farkle_table"), FarkleClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> hover() == null);
    }

    static boolean isMine(FarkleBlockEntity be, int s) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && s >= 0 && s < FarkleTable.SEATS && mc.player.getUUID().equals(be.seats[s].player);
    }

    static int mySeat(FarkleBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? -1 : be.seatOf(mc.player.getUUID());
    }

    public static Hover hover() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        FarkleBlockEntity be = FarkleLayout.tableAt(mc.level, hit.getBlockPos());
        if (be == null) return null;
        int[] z = be.zone(be.local(mc.player.getEyePosition()), be.local(hit.getLocation()));
        return new Hover(be.getBlockPos(), z[0], z[1], z[2]);
    }

    static long secs(long ticks) {
        return Math.max(0, (ticks + 19) / 20);
    }

    /** 진행 한 줄 (눈사람 위 글과 화면 오른쪽 위가 같이 쓴다). */
    static Component status(FarkleBlockEntity be, long now) {
        switch (be.phase) {
            case FarkleBlockEntity.OPEN -> {
                int n = be.seated(), ready = 0;
                for (FarkleBlockEntity.Seat s : be.seats) if (s.ready) ready++;
                if (n == 0) return Component.translatable(K + "status.idle");
                if (n == 1) return Component.translatable(K + "status.alone");
                return be.deadline < 0 ? Component.translatable(K + "status.ready", ready, n) : Component.translatable(K + "status.starting", secs(be.deadline - now), ready, n);
            }
            case FarkleBlockEntity.RESULT -> {
                int best = -1, tie = 0;
                for (int i = 0; i < be.seats.length; i++) {
                    if (!be.seats[i].playing) continue;
                    if (best < 0 || be.seats[i].total > be.seats[best].total) {
                        best = i;
                        tie = 1;
                    } else if (be.seats[i].total == be.seats[best].total) tie++;
                }
                if (best < 0) return Component.empty();
                if (tie > 1) return Component.translatable(K + "status.tie", CasinoChips.format(be.seats[best].total));
                return Component.translatable(K + "status.won", be.nameOf(best), CasinoChips.format(be.seats[best].total));
            }
            default -> {
                if (be.turn < 0) return Component.empty();
                boolean mine = isMine(be, be.turn), last = be.reached >= 0;
                if (be.deciding() < 0) return Component.translatable(mine ? K + "status.mine" : K + "status.turn", be.nameOf(be.turn));
                String key = (mine ? "status.my_turn" : "status.turn_secs") + (last ? "_last" : "");
                return mine ? Component.translatable(K + key, secs(be.turnEnd - now)) : Component.translatable(K + key, be.nameOf(be.turn), secs(be.turnEnd - now));
            }
        }
    }

    /** 판 위에 뜨는 이번 차례 점수 (없으면 null). */
    static Component turnText(FarkleBlockEntity be) {
        int picked = be.pickedScore();
        return switch (be.phase) {
            case FarkleBlockEntity.ROLLING -> be.hot ? Component.translatable(K + "label.hot", CasinoChips.format(be.turnPts))
                    : be.turnPts > 0 ? Component.literal(CasinoChips.format(be.turnPts)) : null;
            case FarkleBlockEntity.CHOOSE -> be.turnPts > 0 && picked > 0 ? Component.literal(CasinoChips.format(be.turnPts) + " + " + CasinoChips.format(picked))
                    : be.turnPts + picked > 0 ? Component.literal(CasinoChips.format(be.turnPts + picked)) : null;
            case FarkleBlockEntity.FARKLE -> be.turnPts > 0 ? Component.translatable(K + "label.farkle_lost", CasinoChips.format(be.turnPts)) : Component.translatable(K + "label.farkle");
            case FarkleBlockEntity.BANKED -> Component.literal("+" + CasinoChips.format(be.turnPts));
            default -> null;
        };
    }

    private static void right(GuiGraphicsExtractor ctx, Font font, Component t, int y, int color) {
        ctx.text(font, t, ctx.guiWidth() - 8 - font.width(t), y, color, true);
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof FarkleBlockEntity be)) return;
        Hover h = hover();
        Font font = mc.font;
        long now = mc.level.getGameTime();
        int me = mySeat(be);
        boolean myTurn = me >= 0 && be.deciding() == me;

        // 오른쪽 위: 목표·판돈, 진행, 가진 칩, 사람마다 점수
        int y = 22;
        right(ctx, font, be.stake > 0 ? Component.translatable(K + "hud.game_stake", CasinoChips.format(be.targetScore()), CasinoChips.format(be.stake))
                : Component.translatable(K + "hud.game", CasinoChips.format(be.targetScore())), y, 0xFFCFC4F2);
        right(ctx, font, status(be, now), y += 11, myTurn ? 0xFFFFD54F : 0xFFFFFFFF);
        right(ctx, font, Component.translatable(K + "hud.money", CasinoChips.format(CasinoBank.chipValue(mc.player))), y += 11, 0xFFFFE9A8);
        if (be.inGame()) {
            y += 3;
            for (int s = 0; s < be.seats.length; s++) {
                FarkleBlockEntity.Seat seat = be.seats[s];
                if (!seat.playing) continue;
                right(ctx, font, Component.translatable(s == be.turn ? K + "hud.score_turn" : K + "hud.score", be.nameOf(s), CasinoChips.format(seat.total)), y += 11,
                        s == me ? 0xFFFFD54F : s == be.turn ? 0xFFFFFFFF : 0xFFB8BECC);
            }
        }
        drawDice(ctx, font, be);

        // 조준점 아래: 조작 안내 한 줄
        int cx = ctx.guiWidth() / 2, cy = ctx.guiHeight() / 2 + 12;
        Component hint = h == null ? null : hint(mc, be, h, me, myTurn);
        if (hint == null) {
            if (myTurn) ctx.centeredText(font, Component.translatable(be.phase == FarkleBlockEntity.WAIT ? K + "hint.throw" : K + "hint.pick"), cx, cy, 0xFFFFD54F);
            return;
        }
        boolean muted = h.zone() == FarkleBlockEntity.SEAT && be.seats[h.a()].taken() && h.a() != me || h.zone() == FarkleBlockEntity.BUTTON && h.a() != me;
        ctx.centeredText(font, hint, cx, cy, muted ? MUTED : HINT);
    }

    private static Component hint(Minecraft mc, FarkleBlockEntity be, Hover h, int me, boolean myTurn) {
        switch (h.zone()) {
            case FarkleBlockEntity.SEAT -> {
                FarkleBlockEntity.Seat seat = be.seats[h.a()];
                boolean chip = Casino.tierOf(mc.player.getMainHandItem()) >= 0;
                if (h.a() == me) {
                    if (be.inGame()) return be.phase == FarkleBlockEntity.RESULT || !seat.playing ? null : Component.translatable(K + "hud.quit");
                    return Component.translatable(be.seated() == 1 && chip ? K + "hud.mine_more" : seat.paid > 0 ? K + "hud.mine" : K + "hud.mine_unpaid", CasinoChips.format(seat.paid));
                }
                if (seat.taken()) return Component.translatable(K + "hud.seat_of", seat.name);
                if (be.inGame()) return Component.translatable(K + "hint.wait");
                if (me >= 0) return null;
                if (be.seated() > 0) return Component.translatable(K + "hud.join", CasinoChips.format(be.stake));
                return Component.translatable(chip ? K + "hud.sit" : K + "hud.sit_chip", chip ? CasinoChips.format(CasinoChips.VALUES[Casino.tierOf(mc.player.getMainHandItem())]) : "");
            }
            case FarkleBlockEntity.BUTTON -> {
                if (h.a() != me) return Component.translatable(K + "not_yours", be.nameOf(h.a()));
                return switch (h.b()) {
                    case FarkleBlockEntity.READY -> be.seats[me].ready ? Component.translatable(K + "tip.done")
                            : Component.translatable(be.seats[me].paid > 0 ? K + "tip.ready" : K + "tip.again", CasinoChips.format(be.stake));
                    case FarkleBlockEntity.SOLO -> Component.translatable(K + "tip.solo", CasinoChips.format(be.stake), CasinoChips.format(FarkleRules.soloReturn(be.stake)));
                    case FarkleBlockEntity.ROLL -> be.phase == FarkleBlockEntity.CHOOSE && be.pickedScore() == 0 ? Component.translatable(K + "hint.pick") : rollHint(be);
                    default -> be.pickedScore() == 0 ? Component.translatable(K + "hint.pick")
                            : Component.translatable(K + "tip.bank", CasinoChips.format(be.turnPts + be.pickedScore()), CasinoChips.format(be.seats[me].total + be.turnPts + be.pickedScore()));
                };
            }
            case FarkleBlockEntity.DIE -> {
                if (!myTurn) return null;
                if (be.state[h.a()] == FarkleBlockEntity.PICKED) return Component.translatable(K + "hud.die_back");
                return Component.translatable((be.usable() >> h.a() & 1) != 0 ? K + "hud.die" : K + "no_score", be.face[h.a()]);
            }
            case FarkleBlockEntity.CUP -> {
                return myTurn && h.a() == me ? be.phase == FarkleBlockEntity.CHOOSE && be.pickedScore() == 0 ? Component.translatable(K + "hint.pick") : rollHint(be) : null;
            }
            case FarkleBlockEntity.TRAY -> {
                if (be.phase == FarkleBlockEntity.OPEN && me < 0) return Component.translatable(K + "hint.seat");
                return myTurn ? be.phase == FarkleBlockEntity.WAIT ? rollHint(be) : Component.translatable(K + "hud.tray") : null;
            }
            case FarkleBlockEntity.RACK -> {
                return Component.translatable("casino.newyearcountdown.hud.tray");
            }
            case FarkleBlockEntity.SIGN -> {
                return Component.translatable(be.inGame() ? K + "target.locked" : K + "hud.sign");
            }
            case FarkleBlockEntity.SNOWMAN -> {
                return Component.translatable(K + "hud.snowman");
            }
            default -> {
                return null;
            }
        }
    }

    /** "굴리기 — 주사위 n개 · 파클 확률 p%". */
    private static Component rollHint(FarkleBlockEntity be) {
        int n = be.nextDice();
        double p = FarkleRules.farkleChance(n) * 100;
        return Component.translatable(be.phase == FarkleBlockEntity.CHOOSE && be.free() == 0 ? K + "tip.roll_hot" : K + "tip.roll", n, String.format(Locale.ROOT, p < 10 ? "%.1f" : "%.0f", p));
    }

    /** 핫바 오른쪽: 이번 차례 주사위 여섯 (골라 둔 것 먼저, 이번에 고른 것은 금 테)과 모은 점수. 비스듬히 보면 윗면이 잘 안 읽혀서 화면에도 그린다. */
    private static void drawDice(GuiGraphicsExtractor ctx, Font font, FarkleBlockEntity be) {
        boolean landed = be.phase == FarkleBlockEntity.CHOOSE || be.phase == FarkleBlockEntity.FARKLE || be.phase == FarkleBlockEntity.BANKED;
        if (!landed && be.phase != FarkleBlockEntity.ROLLING) return;
        int w = ctx.guiWidth(), left = w / 2 + 91 + 8, gap = 4;
        int size = Mth.clamp((w - 6 - left - 5 * gap) / 6, 12, 20);
        int x = Math.max(left, w - 6 - 6 * size - 5 * gap), y = ctx.guiHeight() - size - 4;
        int row = be.turn == FarkleTable.SNOW ? 1 : 0, usable = be.usable();
        boolean valid = be.pickedScore() > 0;
        int at = 0;
        for (int i : be.kept) {
            if (!landed && be.state[i] == FarkleBlockEntity.FREE) continue;
            boolean picked = be.state[i] == FarkleBlockEntity.PICKED;
            die(ctx, x + at++ * (size + gap), y, size, be.face[i], row, picked ? valid ? 0xFFFFD54F : 0xFFFF5A5A : 0xFF8A7340, be.phase == FarkleBlockEntity.FARKLE);
        }
        for (int i = 0; i < FarkleRules.DICE; i++) {
            if (be.state[i] != FarkleBlockEntity.FREE) continue;
            int dx = x + at++ * (size + gap);
            if (landed) die(ctx, dx, y, size, be.face[i], row, 0xC0000000, be.phase == FarkleBlockEntity.FARKLE || be.phase == FarkleBlockEntity.CHOOSE && (usable >> i & 1) == 0);
            else {
                ctx.fill(dx, y, dx + size, y + size, 0x50000000);
                ctx.outline(dx, y, size, size, 0x70E8C46A);
            }
        }
        Component t = turnText(be);
        if (t != null) ctx.text(font, t, x, y - 12, be.phase == FarkleBlockEntity.FARKLE ? 0xFFFF7A6E : 0xFFFFE9A8, true);
    }

    private static void die(GuiGraphicsExtractor ctx, int x, int y, int size, int face, int row, int frame, boolean dim) {
        int b = frame == 0xC0000000 ? 1 : 2;
        ctx.fill(x - b, y - b, x + size + b, y + size + b, frame);
        ctx.blit(RenderPipelines.GUI_TEXTURED, FarkleRenderer.DICE, x, y, (face - 1) * FarkleRenderer.DIE_PX, row * FarkleRenderer.DIE_PX, size, size,
                FarkleRenderer.DIE_PX, FarkleRenderer.DIE_PX, FarkleRenderer.DICE_W, FarkleRenderer.DICE_H);
        if (dim) ctx.fill(x, y, x + size, y + size, 0x90000000);
    }
}
