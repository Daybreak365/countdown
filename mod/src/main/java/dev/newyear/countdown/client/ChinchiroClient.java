package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.ChinchiroBlockEntity;
import dev.newyear.countdown.casino.ChinchiroRules;
import dev.newyear.countdown.casino.ChinchiroTable;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 친치로 클라이언트: 렌더러 등록, 조준점이 가리키는 곳, 화면 표시.
 * 오른쪽 위: 내가 건 칩, 진행, 가진 칩, 사람마다 나온 눈. 핫바 오른쪽: 방금 던진 주사위 셋. 조준점 아래: 조작 안내 한 줄.
 */
public final class ChinchiroClient {
    private static final String K = "casino.newyearcountdown.chinchiro.";
    private static final int HINT = 0xFFFFFFFF, MUTED = 0xB0D0D6DE;

    /** zone·a·b 는 ChinchiroBlockEntity.zone 의 결과 그대로. */
    public record Hover(BlockPos pos, int zone, int a, int b) {}

    private ChinchiroClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.CHINCHIRO.type, ChinchiroRenderer::new);
        HudElementRegistry.addLast(ModReg.id("chinchiro_table"), ChinchiroClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> hover() == null);
    }

    static boolean isMine(ChinchiroBlockEntity be, int s) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && s >= 0 && s < ChinchiroTable.SEATS && mc.player.getUUID().equals(be.seats[s].player);
    }

    static int mySeat(ChinchiroBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? -1 : be.seatOf(mc.player.getUUID());
    }

    public static Hover hover() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        ChinchiroBlockEntity be = Casino.CHINCHIRO.tableAt(mc.level, hit.getBlockPos());
        if (be == null) return null;
        int[] z = be.zone(be.local(hit.getLocation()));
        return new Hover(be.getBlockPos(), z[0], z[1], z[2]);
    }

    /** 진행 한 줄 (눈사람 위 글과 화면 오른쪽 위가 같이 쓴다). */
    static Component status(ChinchiroBlockEntity be, long now) {
        if (be.phase == ChinchiroBlockEntity.OPEN) {
            int n = be.children();
            if (n == 0) return Component.translatable(be.parent == ChinchiroTable.SNOW ? K + "status.idle" : K + "status.no_children");
            return be.deadline < 0 ? Component.translatable(n == 1 ? K + "status.alone" : K + "status.ready", be.readyCount(), n)
                    : Component.translatable(K + "status.starting", FarkleClient.secs(be.deadline - now), be.readyCount(), n);
        }
        if (be.phase == ChinchiroBlockEntity.RESULT) {
            ChinchiroRules.Hand h = be.seats[be.parent].hand;
            return h == null ? Component.empty() : Component.translatable(K + "status.result", be.nameOf(be.parent), ChinchiroBlockEntity.handName(h));
        }
        if (be.turn < 0) return Component.empty();
        boolean mine = isMine(be, be.turn);
        if (be.phase != ChinchiroBlockEntity.WAIT || be.deciding() < 0) return Component.translatable(mine ? K + "status.mine" : K + "status.turn", be.nameOf(be.turn));
        long secs = FarkleClient.secs(be.turnEnd - now);
        return mine ? Component.translatable(K + "status.my_turn", secs) : Component.translatable(K + "status.turn_secs", be.nameOf(be.turn), secs);
    }

    /** 사발 위의 글: 방금 나온 눈, 던지기 전에는 몇 번째 던지기인지 (없으면 null). */
    static Component bowlText(ChinchiroBlockEntity be) {
        if (!be.inGame() || be.turn < 0) return null;
        return switch (be.phase) {
            case ChinchiroBlockEntity.WAIT, ChinchiroBlockEntity.SHAKE -> Component.translatable(K + "label.throw", be.seats[be.turn].throwsDone + 1, ChinchiroRules.THROWS);
            case ChinchiroBlockEntity.LANDED -> be.seats[be.turn].hand == null ? Component.translatable(K + "label.again")
                    : ChinchiroBlockEntity.handName(be.seats[be.turn].hand);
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
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof ChinchiroBlockEntity be)) return;
        Hover h = hover();
        Font font = mc.font;
        long now = mc.level.getGameTime();
        int me = mySeat(be);
        boolean myTurn = me >= 0 && be.deciding() == me;

        int y = 22;
        long mine = me < 0 ? 0 : be.seats[me].paid;
        right(ctx, font, me >= 0 && me == be.parent ? Component.translatable(K + "hud.game_parent") : mine > 0 ? Component.translatable(K + "hud.game_stake", CasinoChips.format(mine))
                : Component.translatable(K + "hud.game"), y, 0xFFCFC4F2);
        right(ctx, font, status(be, now), y += 11, myTurn ? 0xFFFFD54F : 0xFFFFFFFF);
        right(ctx, font, Component.translatable("casino.newyearcountdown.farkle.hud.money", CasinoChips.format(CasinoBank.chipValue(mc.player))), y += 11, 0xFFFFE9A8);
        if (be.inGame()) {
            // 부모가 맨 위, 그 아래 자식들이 차례대로
            y += 3;
            for (int i = -1; i < ChinchiroTable.SEATS; i++) {
                int s = i < 0 ? be.parent : i;
                ChinchiroBlockEntity.Seat seat = be.seats[s];
                if (i == be.parent || !seat.playing) continue;
                Component hand = seat.hand == null ? Component.literal("…") : ChinchiroBlockEntity.handName(seat.hand);
                right(ctx, font, Component.translatable(s == be.parent ? K + "hud.parent" : s == be.turn ? K + "hud.row_turn" : K + "hud.row", be.nameOf(s), hand), y += 11,
                        s == me ? 0xFFFFD54F : s == be.turn ? 0xFFFFFFFF : 0xFFB8BECC);
            }
        }
        drawDice(ctx, font, be);

        int cx = ctx.guiWidth() / 2, cy = ctx.guiHeight() / 2 + 12;
        if (myTurn && be.phase == ChinchiroBlockEntity.SHAKE) {
            ctx.centeredText(font, Component.translatable(K + "hint.release"), cx, cy, 0xFFFFD54F);
            return;
        }
        Component hint = h == null ? null : hint(mc, be, h, me, myTurn);
        if (hint == null) {
            if (myTurn) ctx.centeredText(font, Component.translatable(K + "hint.throw"), cx, cy, 0xFFFFD54F);
            return;
        }
        boolean muted = h.zone() == ChinchiroBlockEntity.SEAT && be.seats[h.a()].taken() && h.a() != me || h.zone() == ChinchiroBlockEntity.BUTTON && h.a() != me;
        ctx.centeredText(font, hint, cx, cy, muted ? MUTED : HINT);
    }

    private static Component hint(Minecraft mc, ChinchiroBlockEntity be, Hover h, int me, boolean myTurn) {
        switch (h.zone()) {
            case ChinchiroBlockEntity.SEAT -> {
                return seatHint(be, h.a(), me, Casino.tierOf(mc.player.getMainHandItem()));
            }
            case ChinchiroBlockEntity.BUTTON -> {
                if (h.a() != me) return Component.translatable("casino.newyearcountdown.farkle.hud.seat_of", be.nameOf(h.a()));
                ChinchiroBlockEntity.Seat seat = be.seats[me];
                return switch (h.b()) {
                    case ChinchiroBlockEntity.READY -> seat.ready ? Component.translatable(K + "tip.done")
                            : seat.paid > 0 ? Component.translatable(K + "tip.ready", CasinoChips.format(seat.paid))
                            : seat.last > 0 ? Component.translatable(K + "tip.again", CasinoChips.format(seat.last)) : Component.translatable(K + "need_chip");
                    case ChinchiroBlockEntity.PARENT -> Component.translatable(K + "tip.parent");
                    case ChinchiroBlockEntity.QUIT -> Component.translatable(K + "tip.quit");
                    default -> throwHint(be);
                };
            }
            case ChinchiroBlockEntity.BOWL -> {
                if (be.phase == ChinchiroBlockEntity.OPEN) return me < 0 ? Component.translatable(K + "hint.seat") : null;
                return myTurn ? throwHint(be) : null;
            }
            case ChinchiroBlockEntity.RACK -> {
                return Component.translatable("casino.newyearcountdown.hud.tray");
            }
            case ChinchiroBlockEntity.SIGN, ChinchiroBlockEntity.SNOWMAN -> {
                return Component.translatable("casino.newyearcountdown.farkle.hud.snowman");
            }
            default -> {
                return null;
            }
        }
    }

    private static Component seatHint(ChinchiroBlockEntity be, int s, int me, int tier) {
        ChinchiroBlockEntity.Seat seat = be.seats[s];
        String chip = tier < 0 ? "" : CasinoChips.format(CasinoChips.VALUES[tier]);
        if (s == me) {
            if (be.inGame()) return null;
            if (me == be.parent) return Component.translatable(K + "hud.mine_parent");
            if (seat.paid > 0) return Component.translatable(tier >= 0 ? K + "hud.mine_more" : K + "hud.mine", CasinoChips.format(seat.paid), chip);
            return Component.translatable(tier >= 0 ? K + "hud.mine_first" : K + "hud.mine_unpaid", chip);
        }
        if (seat.taken()) return Component.translatable("casino.newyearcountdown.farkle.hud.seat_of", seat.name);
        if (me >= 0) return null;
        if (be.inGame()) return Component.translatable(K + "hint.wait");
        return tier >= 0 ? Component.translatable(K + "hud.sit", chip) : Component.translatable(K + "hud.sit_chip");
    }

    private static Component throwHint(ChinchiroBlockEntity be) {
        return Component.translatable(K + "tip.throw", be.seats[Math.max(0, be.turn)].throwsDone + 1, ChinchiroRules.THROWS);
    }

    /** 핫바 오른쪽: 방금 던진 주사위 셋과 눈의 이름 (비스듬히 보면 사발 안이 잘 안 읽힌다). */
    private static void drawDice(GuiGraphicsExtractor ctx, Font font, ChinchiroBlockEntity be) {
        if (!be.inGame() || be.phase == ChinchiroBlockEntity.RESULT || be.turn < 0) return;
        boolean landed = be.phase == ChinchiroBlockEntity.LANDED;
        int w = ctx.guiWidth(), left = w / 2 + 91 + 8, gap = 4, size = Mth.clamp((w - 6 - left - 2 * gap) / 3, 12, 24);
        int x = Math.max(left, w - 6 - 3 * size - 2 * gap), y = ctx.guiHeight() - size - 4;
        ChinchiroRules.Hand hand = ChinchiroRules.hand(be.dice, be.out >= 0);
        for (int i = 0; i < ChinchiroRules.DICE; i++) {
            int dx = x + i * (size + gap);
            if (landed) FarkleClient.die(ctx, dx, y, size, be.dice[i], 0, hand.special() ? 0xFFFFD54F : 0xC0000000, i == be.out);
            else {
                ctx.fill(dx, y, dx + size, y + size, 0x50000000);
                ctx.outline(dx, y, size, size, 0x70E8C46A);
            }
        }
        int nth = be.seats[be.turn].throwsDone + (be.phase == ChinchiroBlockEntity.ROLL ? 0 : 1);
        Component t = landed ? ChinchiroBlockEntity.handName(hand) : Component.translatable(K + "label.throw", Math.min(ChinchiroRules.THROWS, nth), ChinchiroRules.THROWS);
        ctx.text(font, t, x + 3 * size + 2 * gap - font.width(t), y - 12, landed ? ChinchiroRenderer.handColor(hand) : 0xFFFFE9A8, true);
    }
}
