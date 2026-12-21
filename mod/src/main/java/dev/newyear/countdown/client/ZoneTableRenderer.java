package dev.newyear.countdown.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.ZoneTableEntity;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 같은 칸에 함께 거는 테이블(바카라·다이사이·크랩스)의 렌더러가 함께 쓰는 것: 사람들의 칩 더미(얹기, 잃어 쓸려 가기, 딴 칩 받기)와 그 위의 금액,
 * 전광판에 그리는 네모와 주사위 그림.
 */
abstract class ZoneTableRenderer<T extends ZoneTableEntity> extends CasinoTableRenderer<T> {
    static final int GOLD = 0xFFE8C46A;
    /** 상판 높이와, 칩이 오가는 딜러의 칩 받침 {x, z}. */
    private final double top, rackX, rackZ;

    ZoneTableRenderer(BlockEntityRendererProvider.Context ctx, double top, double rackX, double rackZ) {
        super(ctx);
        this.top = top;
        this.rackX = rackX;
        this.rackZ = rackZ;
    }

    private static int[] order(long value) {
        return RouletteRenderer.stackOrder(CasinoChips.breakdown(value), 14);
    }

    /** since = 정산한 뒤 지난 틱, clear = 치우는 정도 (1 이면 끝난 칩은 없다). */
    void drawBets(T be, Frame f, double since, double clear) {
        PoseStack m = f.m();
        m.pushPose();
        m.translate(0, top - BlackjackTable.TOP, 0);
        for (ZoneTableEntity.Bet b : be.bets) {
            boolean done = be.settled() && b.back >= 0;
            if (done && !b.stay && clear >= 1) continue;
            int owner = 0xFF000000 | RouletteRenderer.ownerColor(b.player);
            int[] order = RouletteRenderer.stackOrder(b.chips, 14);
            long value = b.value();
            if (done && b.back == 0) {
                // 진 칩은 딜러의 칩 받침 쪽으로 쓸려 간다
                double u = Mth.clamp((since - 6) / 18.0, 0, 1);
                if (u >= 1) continue;
                double e = BlackjackRenderer.ease(u);
                int alpha = (int) (255 * (1 - u));
                BlackjackRenderer.stack(alpha < 255 ? f.glow() : f.solid(), m, Mth.lerp(e * 0.85, b.x, rackX), Mth.lerp(e * 0.85, b.z, rackZ), order, null, owner, f.light(), alpha);
                continue;
            }
            double[] lift = null;
            double drop = f.time() - b.at;
            if (drop >= 0 && drop < 5 && order.length > 0) {
                lift = new double[order.length];
                lift[order.length - 1] = Math.pow(1 - drop / 5.0, 2) * 0.35;
            }
            BlackjackRenderer.stack(f.solid(), m, b.x, b.z, order, lift, owner, f.light(), 255);
            if (done && b.back > value && since > 6 && clear < 1) {
                // 딴 칩: 딜러의 칩 받침에서 미끄러져 와 앞에 놓인다
                double u = BlackjackRenderer.ease((since - 6) / 14.0);
                BlackjackRenderer.stack(f.solid(), m, Mth.lerp(u, rackX, b.x + 0.03), Mth.lerp(u, rackZ, b.z + 0.1), order(b.back - value), null, 0, f.light(), 255);
            }
        }
        m.popPose();
    }

    void drawBetLabels(T be, Frame f) {
        if (f.dist() >= 11 || be.bets.size() > 16) return;
        for (ZoneTableEntity.Bet b : be.bets) {
            boolean done = be.settled() && b.back >= 0;
            if (done && b.back == 0) continue;
            double y = top + 0.075 + Math.min(14, RouletteRenderer.stackOrder(b.chips, 14).length) * RouletteRenderer.CT * 0.78;
            boolean won = done && b.back > b.value();
            label(f, Component.literal(won ? "+" + CasinoChips.format(b.back - b.value()) : CasinoChips.format(b.value())), b.x, y, b.z, won ? 0.0085f : 0.0065f,
                    won ? 0xFFFFD54F : 0xFF000000 | RouletteRenderer.ownerColor(b.player));
        }
    }

    /** 칸을 물들이는 빛: 조준한 칸 (alpha 36 ~ 66), 이긴 칸 (50 ~ 120). */
    static int shine(Frame f, boolean won) {
        double wave = 0.5 + 0.5 * Math.sin(f.time() / 4.0);
        return (int) (won ? 50 + 70 * wave : 36 + 30 * wave) << 24 | 0xFFE9A8;
    }

    // ------------------------------------------------------------------ 전광판

    static void rect(Frame f, double x0, double y0, double x1, double y1, double z, int argb) {
        BlackjackRenderer.box(f.solid(), f.m(), x0, y0, z - 0.0008, x1, y1, z - 0.0004, argb, FULL_BRIGHT);
    }

    /** 판에 납작하게 그린 주사위 (왼쪽 아래 (x, y)). row = 0 상아, 1 얼음. */
    static void dieFace(Frame f, double x, double y, double size, double z, int face, int row) {
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityCutout(FarkleRenderer.DICE));
        PoseStack.Pose e = f.m().last();
        float u0 = (face - 1) / 6f, u1 = face / 6f, v0 = row / 2f, v1 = (row + 1) / 2f, xa = (float) x, xb = (float) (x + size), ya = (float) y, yb = (float) (y + size), zz = (float) z;
        FarkleRenderer.corner(vc, e, xa, ya, zz, u0, v1, 0xFFFFFFFF, FULL_BRIGHT, 0, 0, 1);
        FarkleRenderer.corner(vc, e, xb, ya, zz, u1, v1, 0xFFFFFFFF, FULL_BRIGHT, 0, 0, 1);
        FarkleRenderer.corner(vc, e, xb, yb, zz, u1, v0, 0xFFFFFFFF, FULL_BRIGHT, 0, 0, 1);
        FarkleRenderer.corner(vc, e, xa, yb, zz, u0, v0, 0xFFFFFFFF, FULL_BRIGHT, 0, 0, 1);
    }

    /** 가운데 높이가 y 인 글 한 줄. */
    void line(Frame f, Component t, double x, double y, double z, float scale, int color, int align, double room) {
        upright(f, t, x, y + 4 * scale, z, scale, color, align, room);
    }

    /** 바닥에 놓인 주사위의 그림자. */
    static void shadow(Frame f, double x, double y, double z, double size, double strength) {
        if (strength > 0.05) BlackjackRenderer.box(f.glow(), f.m(), x - size * 0.56, y + 0.0016, z - size * 0.56, x + size * 0.56, y + 0.0018, z + size * 0.56, (int) (70 * strength) << 24, f.light());
    }
}
