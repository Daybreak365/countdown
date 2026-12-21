package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.TableKind;
import dev.newyear.countdown.casino.ZoneTableEntity;
import java.util.UUID;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 같은 칸에 함께 거는 테이블(바카라·다이사이·크랩스)의 화면 표시가 함께 쓰는 것: 조준점이 가리키는 곳, 내가 건 칩,
 * 오른쪽 위의 줄들, 칸·시작·지난 판 버튼의 안내 글.
 */
final class ZoneTableClient {
    static final String K = "casino.newyearcountdown.zone.";
    static final int HINT = 0xFFFFFFFF, ACT = 0xFFFFD54F;

    /** zone·a 는 ZoneTableEntity.zone 의 결과 그대로. */
    record Hover(BlockPos pos, int zone, int a) {}

    private ZoneTableClient() {}

    static UUID me() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? new UUID(0, 0) : mc.player.getUUID();
    }

    static long stake(ZoneTableEntity be) {
        return be.stakeOf(me());
    }

    static long again(ZoneTableEntity be) {
        return be.againValue(me());
    }

    static boolean voted(ZoneTableEntity be) {
        return be.votes.contains(me());
    }

    static <T extends ZoneTableEntity> Hover hover(TableKind<T> kind) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        T be = kind.tableAt(mc.level, hit.getBlockPos());
        if (be == null) return null;
        int[] z = be.zone(be.local(hit.getLocation()));
        return new Hover(be.getBlockPos(), z[0], z[1]);
    }

    /** 세 테이블 가운데 조준점이 가리키는 것. */
    static Hover hover() {
        Hover h = hover(Casino.BACCARAT);
        if (h == null) h = hover(Casino.SICBO);
        return h != null ? h : hover(Casino.CRAPS);
    }

    /** 이 테이블을 가리키는 때만 (아니면 null). */
    static Hover hover(TableKind<? extends ZoneTableEntity> kind, BlockPos pos) {
        Hover h = hover(kind);
        return h != null && h.pos.equals(pos) ? h : null;
    }

    private static void right(GuiGraphicsExtractor ctx, Font font, Component t, int y, int color) {
        ctx.text(font, t, ctx.guiWidth() - 8 - font.width(t), y, color, true);
    }

    /** 오른쪽 위: 게임과 건 칩, 진행, 가진 칩, 칸마다 내가 건 칩. */
    static void corner(GuiGraphicsExtractor ctx, ZoneTableEntity be, Component game, Component status, boolean mine, IntUnaryOperator color) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        long stake = stake(be);
        int y = 22;
        right(ctx, font, stake > 0 ? Component.translatable(K + "hud.game_stake", game, CasinoChips.format(stake)) : game, y, 0xFFCFC4F2);
        right(ctx, font, status, y += 11, mine ? ACT : 0xFFFFFFFF);
        right(ctx, font, Component.translatable("casino.newyearcountdown.farkle.hud.money", CasinoChips.format(CasinoBank.chipValue(mc.player))), y += 11, 0xFFFFE9A8);
        y += 3;
        int rows = 0;
        for (ZoneTableEntity.Bet b : be.bets) {
            if (!b.player.equals(me()) || ++rows > 12) continue;
            boolean won = be.settled() && b.back > b.value(), lost = be.settled() && b.back == 0;
            right(ctx, font, Component.translatable(K + "hud.row", be.zoneName(b.zone), CasinoChips.format(b.value())), y += 11, won ? ACT : lost ? 0xFF8A8F98 : color.applyAsInt(b.zone));
        }
    }

    /** 칸을 가리킬 때의 안내 (걸 수 없는 때면 null). */
    static Component zoneHint(ZoneTableEntity be, int zone) {
        if (!be.open()) return null;
        long mine = be.stakeOf(me(), zone);
        if (!be.canBet(zone)) return mine > 0 ? Component.translatable(K + "locked") : Component.translatable(K + "shut", be.zoneName(zone));
        int tier = Casino.tierOf(Minecraft.getInstance().player.getMainHandItem());
        String mult = be.mult(zone);
        Component name = mult.isEmpty() ? be.zoneName(zone) : Component.translatable(K + "hud.named", be.zoneName(zone), mult);
        if (tier < 0) return mine > 0 ? Component.translatable(K + "hud.take", name, CasinoChips.format(mine)) : Component.translatable(K + "hud.look", name);
        return Component.translatable(mine > 0 ? K + "hud.bet_more" : K + "hud.bet", name, CasinoChips.format(CasinoChips.VALUES[tier]));
    }

    /** 시작 버튼 (tip = 아직 안 눌렀을 때의 안내). */
    static Component voteHint(ZoneTableEntity be, String tip) {
        return Component.translatable(stake(be) == 0 ? K + "bet_first" : voted(be) ? K + "tip.voted" : tip);
    }

    static Component againHint(ZoneTableEntity be) {
        long again = again(be);
        return again > 0 && stake(be) == 0 ? Component.translatable(K + "tip.again", CasinoChips.format(again)) : null;
    }
}
