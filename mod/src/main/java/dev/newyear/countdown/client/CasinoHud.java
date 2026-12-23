package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.CasinoChips;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.HitResult;

/**
 * 카지노 화면 표시(오른쪽 위 게임 이름·칩 줄)는 한 번에 테이블 하나만 그린다: 조준점이 가리키는 테이블, 없으면 9블록 안 가장 가까운 테이블.
 * 룰렛·돌림판·블랙잭·포커·바카라·다이사이·크랩스·파클·친치로·슬롯머신이 가까이 모여 있어도 글이 겹치지 않는다. 렌더러가 매 프레임 seen 으로 거리를 알려 준다.
 */
final class CasinoHud {
    private static final String CHIP = "\uE9A3";

    private static BlockPos nearPos;
    private static double nearDist;
    private static long nearNanos;
    private static HitResult lastHit;
    private static BlockPos lastHover;

    private CasinoHud() {}

    /** 렌더러가 매 프레임 알려 주는 테이블과 거리 (게임 종류와 상관없이 가장 가까운 것을 기억한다). */
    static void seen(BlockPos pos, double dist) {
        long now = System.nanoTime();
        if (nearPos == null || now - nearNanos > 150_000_000L || dist < nearDist || pos.equals(nearPos)) {
            nearPos = pos;
            nearDist = dist;
            nearNanos = now;
        }
    }

    /** 조준점이 가리키는 카지노 테이블 (없으면 null). 조준이 바뀔 때만 다시 찾는다. */
    private static BlockPos hovered() {
        HitResult hit = Minecraft.getInstance().hitResult;
        if (hit != lastHit) {
            lastHit = hit;
            RouletteClient.Hover r = RouletteClient.hover();
            WheelClient.Hover w = r == null ? WheelClient.hover() : null;
            BlackjackClient.Hover b = r == null && w == null ? BlackjackClient.hover() : null;
            PokerClient.Hover p = r == null && w == null && b == null ? PokerClient.hover() : null;
            SlotClient.Hover s = r == null && w == null && b == null && p == null ? SlotClient.hover() : null;
            LotteryClient.Hover t = r == null && w == null && b == null && p == null && s == null ? LotteryClient.hover() : null;
            FarkleClient.Hover f = r == null && w == null && b == null && p == null && s == null && t == null ? FarkleClient.hover() : null;
            ZoneTableClient.Hover c = r == null && w == null && b == null && p == null && s == null && t == null && f == null ? ZoneTableClient.hover() : null;
            ChinchiroClient.Hover d = r == null && w == null && b == null && p == null && s == null && t == null && f == null && c == null ? ChinchiroClient.hover() : null;
            lastHover = r != null ? r.pos() : w != null ? w.pos() : b != null ? b.pos() : p != null ? p.pos() : s != null ? s.pos()
                    : t != null ? t.pos() : f != null ? f.pos() : c != null ? c.pos() : d != null ? d.pos() : TableHover.pos();
        }
        return lastHover;
    }

    /** 화면 표시를 그릴 테이블 (없으면 null). 각 게임의 HUD 는 이 자리가 자기 테이블일 때만 그린다. */
    static BlockPos target() {
        BlockPos h = hovered();
        if (h != null) return h;
        return nearPos != null && System.nanoTime() - nearNanos < 300_000_000L && nearDist < 9 ? nearPos : null;
    }

    /** 오른쪽 위에는 게임 이름과 칩 아이콘 + 내 칩, 이 두 줄만. 진행과 점수는 테이블의 전광판이 보여 준다. */
    static void corner(GuiGraphicsExtractor ctx, String game, long chips) {
        Font font = Minecraft.getInstance().font;
        Component name = Component.translatable("casino.newyearcountdown.name." + game);
        ctx.text(font, name, ctx.guiWidth() - 8 - font.width(name), 22, 0xFFFFFFFF, true);
        int x = ctx.guiWidth() - 8 - font.width(CasinoChips.format(chips));
        ctx.text(font, CasinoChips.format(chips), x, 34, 0xFFFFE9A8, true);
        ctx.text(font, CHIP, x - 3 - font.width(CHIP), 34, 0xFFFFFFFF, false);   // 흰색이어야 아이콘이 제 색으로 보인다
    }
}
