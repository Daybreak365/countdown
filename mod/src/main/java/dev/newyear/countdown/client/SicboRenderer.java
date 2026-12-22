package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.SicboBlockEntity;
import dev.newyear.countdown.casino.SicboRules;
import dev.newyear.countdown.casino.SicboTable;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/**
 * 다이사이 테이블 렌더러: 반달 테이블(SicboTable.PARTS)과 칸이 가득한 펠트, 눈사람이 들고 흔들었다가 뚜껑을 여는 주사위 통, 그 속의 주사위 셋,
 * 칸마다 사람들의 칩 더미, 버튼, 지난 결과를 세로로 늘어놓는 전광판.
 */
public class SicboRenderer extends ZoneTableRenderer<SicboBlockEntity> {
    static final Identifier FELT = ModReg.id("textures/entity/casino/sicbo_felt.png");
    static final int SMALL = 0xFF5B9BF0, BIG = 0xFFF0626C, TRIPLE = 0xFF5CC98A, OTHER = 0xFFE3BFD8;

    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, SicboTable.PARTS)));
    private static final GeoBuffers.Part SNOW_HEAD = new GeoBuffers.Part(p -> parts(p, SicboTable.HEAD));
    private static final GeoBuffers.Part TRAY = new GeoBuffers.Part(p -> parts(p, SicboTable.TRAY)), LID = new GeoBuffers.Part(p -> parts(p, SicboTable.LID));

    public SicboRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx, SicboTable.TOP, 0, BlackjackTable.RACK_Z1);
    }

    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        ghost(buffers, m, argb, SicboTable.PARTS, SicboTable.HEAD);
    }

    /** 칸의 글자색 (화면 표시와 전광판). */
    static int ink(int zone) {
        return zone == SicboRules.SMALL ? SMALL : zone == SicboRules.BIG ? BIG : zone == SicboRules.ANY ? TRIPLE : OTHER;
    }

    @Override
    void draw(SicboBlockEntity be, Frame f) {
        f.buffers().mesh(STATIC.get(), f.m(), f.light());
        RouletteRenderer.quadUp(f.buffers().getBuffer(RenderTypes.entityCutout(FELT)), f.m().last(), (float) BlackjackTable.FX0, (float) BlackjackTable.FZ0,
                (float) BlackjackTable.FX1, (float) BlackjackTable.FZ1, (float) SicboTable.TOP + 0.0005f, 0, 0, 1, 1, 0xFFFFFFFF, f.light());
        double[] cup = cup(be, f.time()), lid = lid(be, f.time(), cup);
        drawSnowman(be, f, cup, lid);
        drawCup(be, f, cup, lid);
        if (f.dist() < 48) {
            ZoneTableClient.Hover h = ZoneTableClient.hover(dev.newyear.countdown.casino.Casino.SICBO, be.getBlockPos());
            drawZones(be, f, h);
            double clear = be.phase == SicboBlockEntity.RESULT ? (f.time() - (be.phaseEnd - SicboBlockEntity.CLEAR_TICKS)) / SicboBlockEntity.CLEAR_TICKS : 0;
            drawBets(be, f, f.time() - be.settledAt, clear);
            drawButtons(be, f, h);
        }
        if (f.dist() < 24) {
            drawFeltText(f);
            drawBoard(be, f);
        }
        if (f.dist() < 16) {
            drawBetLabels(be, f);
            boolean result = be.phase == SicboBlockEntity.RESULT;
            label(f, SicboClient.status(be, (long) f.time()), SicboTable.SNOW_X, BlackjackTable.HAT_TOP + 0.22, SicboTable.SNOW_Z, result ? 0.018f : 0.015f,
                    result ? 0xFFFFD54F : be.phase == SicboBlockEntity.OPEN ? 0xFFFFE9A8 : 0xFFFFFFFF);
        }
    }

    // ------------------------------------------------------------------ 주사위 통

    /** 통 바닥의 자리와 기운 각 {x, y, z, 기울기}: 흔들 때 눈사람 앞으로 들려 올라간다. */
    private static double[] cup(SicboBlockEntity be, double time) {
        double x = SicboTable.CUP_X, y = SicboTable.TOP, z = SicboTable.CUP_Z, tilt = 0;
        if (be.phase == SicboBlockEntity.SHAKE) {
            double e = time - (be.phaseEnd - SicboBlockEntity.SHAKE_TICKS), n = SicboBlockEntity.SHAKE_TICKS;
            double up = FarkleRenderer.smooth(e / 6) * (1 - FarkleRenderer.smooth((e - n + 7) / 6));
            double w = Mth.clamp((e - 5) / 3, 0, 1) * Mth.clamp((n - 7 - e) / 3, 0, 1);
            y += 0.3 * up + 0.045 * w * Math.abs(Math.sin(e * 1.25));
            z -= 0.3 * up;
            x += 0.035 * w * Math.sin(e * 1.25);
            tilt = 0.13 * w * Math.sin(e * 1.25);
        }
        return new double[]{x, y, z, tilt};
    }

    /** 뚜껑 바닥의 자리와 기운 각: 열 때 옆으로 비켜 들었다가, 칩을 치울 때 다시 덮는다. */
    private static double[] lid(SicboBlockEntity be, double time, double[] cup) {
        double open = 0;
        if (be.phase == SicboBlockEntity.LIFT) open = FarkleRenderer.smooth((time - (be.phaseEnd - SicboBlockEntity.LIFT_TICKS) - 2) / 10);
        else if (be.phase == SicboBlockEntity.RESULT) open = 1 - FarkleRenderer.smooth((time - (be.phaseEnd - SicboBlockEntity.CLEAR_TICKS)) / (SicboBlockEntity.CLEAR_TICKS - 1.0));
        double[] a = SicboTable.LID_AWAY;
        double base = cup[1] + SicboTable.TRAY_H;
        // 먼저 똑바로 들고, 그다음 옆으로 비킨다
        double side = FarkleRenderer.smooth((open - 0.35) / 0.65), up = FarkleRenderer.smooth(open / 0.7);
        return new double[]{Mth.lerp(side, cup[0], a[0]), Mth.lerp(up, base, a[1]), Mth.lerp(side, cup[2], a[2]), cup[3] - 0.28 * side, open};
    }

    private static void drawCup(SicboBlockEntity be, Frame f, double[] cup, double[] lid) {
        PoseStack m = f.m();
        BellModel.Painter p = new BellModel.Painter(f.buffers(), m, f.light(), 0);
        m.pushPose();
        m.translate(cup[0], cup[1], cup[2]);
        m.rotate(Axis.ZP.rotation((float) cup[3]));
        TRAY.draw(p);
        m.popPose();
        m.pushPose();
        // 흔들 때는 받침과 한 몸으로 기운다
        double up = lid[4] > 0 ? 0 : SicboTable.TRAY_H;
        m.translate(lid[0], lid[1] - up, lid[2]);
        m.rotate(Axis.ZP.rotation((float) lid[3]));
        m.translate(0, up, 0);
        LID.draw(p);
        m.popPose();
        if (lid[4] <= 0 || be.phase != SicboBlockEntity.LIFT && be.phase != SicboBlockEntity.RESULT) return;
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityCutout(FarkleRenderer.DICE));
        for (int i = 0; i < SicboRules.DICE; i++) {
            double[] d = SicboTable.DIE_AT[i];
            float yaw = (be.seed >> i * 6 & 63) / 64f * Mth.HALF_PI - Mth.HALF_PI / 2;
            Quaternionf q = new Quaternionf().rotateY(yaw).mul(FarkleRenderer.FACE_UP[be.dice[i]]);
            FarkleRenderer.die(vc, m, SicboTable.CUP_X + d[0], SicboTable.TOP + SicboTable.TRAY_H + SicboTable.DIE / 2 + 0.0005, SicboTable.CUP_Z + d[1], q, 0, 0xFFFFFFFF, (float) SicboTable.DIE, f.light());
        }
    }

    private static void drawSnowman(SicboBlockEntity be, Frame f, double[] cup, double[] lid) {
        double sx = BlackjackTable.SHOULDER_X, sy = BlackjackTable.SHOULDER_Y, sz = SicboTable.SNOW_Z + 0.02, time = f.time();
        double[] look = be.phase == SicboBlockEntity.OPEN ? idleLook(f, SicboTable.SNOW_X, SicboTable.SNOW_Z) : new double[]{SicboTable.CUP_X, SicboTable.CUP_Z};
        boolean triple = be.phase == SicboBlockEntity.RESULT && SicboRules.triple(be.dice);
        snowHead(be, f, SNOW_HEAD, SicboTable.SNOW_X, SicboTable.SNOW_Z, look, 0, triple ? Math.abs(Math.sin(time * 0.35)) * 0.03 : 0);
        double[] left = {0.72, -0.5, 0.48}, right = {-0.72, -0.5, 0.48};
        if (be.phase == SicboBlockEntity.SHAKE) {
            double e = time - (be.phaseEnd - SicboBlockEntity.SHAKE_TICKS), hold = Mth.clamp(e / 3, 0, 1) * Mth.clamp((be.phaseEnd - time) / 3, 0, 1);
            left = BlackjackRenderer.lerp3(left, BlackjackRenderer.dir(sx, sy, sz, cup[0] + 0.19, cup[1] + 0.1, cup[2]), hold);
            right = BlackjackRenderer.lerp3(right, BlackjackRenderer.dir(-sx, sy, sz, cup[0] - 0.19, cup[1] + 0.1, cup[2]), hold);
        } else if (be.phase == SicboBlockEntity.LIFT || lid[4] > 0) {
            double hold = be.phase == SicboBlockEntity.LIFT ? Mth.clamp((time - (be.phaseEnd - SicboBlockEntity.LIFT_TICKS)) / 3, 0, 1) : 1;
            left = BlackjackRenderer.lerp3(left, BlackjackRenderer.dir(sx, sy, sz, lid[0], lid[1] + SicboTable.LID_H + 0.05, lid[2]), hold);
        }
        BlackjackRenderer.arm(f.buffers(), f.m(), sx, sy, sz, left, f.light());
        BlackjackRenderer.arm(f.buffers(), f.m(), -sx, sy, sz, right, f.light());
    }

    // ------------------------------------------------------------------ 칸·버튼·글

    private static void fill(Frame f, int zone, int argb) {
        double y0 = SicboTable.TOP + 0.0010, y1 = y0 + 0.0003;
        double[] r = SicboTable.rect(zone);
        VertexConsumer vc = f.glow();
        int n = zone < SicboRules.ANY ? 30 : zone >= SicboRules.TOTAL ? 6 : 1;
        for (int i = 0; i < n; i++) {
            double x0 = Mth.lerp(i / (double) n, r[0], r[2]), x1 = Mth.lerp((i + 1) / (double) n, r[0], r[2]), z1 = r[3];
            // 금 줄 타원을 넘지 않게 자른다
            while (z1 > r[1] && SicboTable.edge((x0 + x1) / 2, z1) > SicboTable.ZONE_E) z1 -= 1.0 / 128;
            if (z1 > r[1]) BlackjackRenderer.box(vc, f.m(), x0, y0, r[1], x1, y1, z1, argb, FULL_BRIGHT);
        }
    }

    private static void drawZones(SicboBlockEntity be, Frame f, ZoneTableClient.Hover h) {
        if (be.phase == SicboBlockEntity.RESULT) {
            for (int z = 0; z < SicboRules.ZONES; z++) if (SicboRules.returned(z, 10, be.dice) > 10) fill(f, z, shine(f, true));
        } else if (h != null && be.phase == SicboBlockEntity.OPEN && h.zone() == SicboBlockEntity.ZONE) fill(f, h.a(), shine(f, false));
    }

    private void drawButtons(SicboBlockEntity be, Frame f, ZoneTableClient.Hover h) {
        if (be.phase != SicboBlockEntity.OPEN) return;
        int hot = h == null ? -1 : h.zone() == SicboBlockEntity.BUTTON ? h.a() : h.zone() == SicboBlockEntity.CUP ? 0 : -1;
        boolean staked = ZoneTableClient.stake(be) > 0, voted = ZoneTableClient.voted(be);
        int n = be.bettors().size();
        String k = "casino.newyearcountdown.sicbo.btn.";
        button(f, SicboTable.BTN_X[0], SicboTable.TOP, SicboTable.BTN_Z, 0, SicboTable.BTN_W, SicboTable.BTN_D,
                n > 1 ? Component.translatable(k + "shake_n", be.voted(), n) : Component.translatable(k + "shake"), 0xFF2F8A55, 0xFFFFFFFF, hot == 0, !staked || voted, staked);
        if (ZoneTableClient.again(be) > 0 && !staked) button(f, SicboTable.BTN_X[1], SicboTable.TOP, SicboTable.BTN_Z, 0, SicboTable.BTN_W, SicboTable.BTN_D,
                Component.translatable(ZoneTableClient.K + "btn.again"), 0xFF3A6EB2, 0xFFFFFFFF, hot == 1, false, false);
    }

    /** 숫자와 주사위는 펠트 그림에 있고, 말만 글로 쓴다. */
    private void drawFeltText(Frame f) {
        double y = SicboTable.TOP + 0.0014;
        for (int s = -1; s <= 1; s += 2)
            flat(f, Component.translatable("casino.newyearcountdown.sicbo.felt." + (s < 0 ? "small" : "big")).withStyle(ChatFormatting.BOLD), s * 1.42, y, -0.18, 0, 0.0165f, 0xFFFFFFFF, 0.6, 1.35f);
        flat(f, Component.empty().append(Component.translatable("casino.newyearcountdown.sicbo.zone.any").withStyle(ChatFormatting.BOLD)).append(Component.literal("  "))
                .append(Component.literal(SicboRules.mult(SicboRules.tenths(SicboRules.ANY))).withColor(GOLD & 0xFFFFFF)), 0, y, 0.148, 0, 0.0088f, 0xFFFFFFFF, 0.8, 1.4f);
    }

    /** 전광판: 최근 여덟 판의 눈·합·소/대/트리플 (오른쪽이 최근), 맨 아래 진행. */
    private void drawBoard(SicboBlockEntity be, Frame f) {
        double x0 = SicboTable.BOARD_X0, y1 = SicboTable.BOARD_Y1, z = SicboTable.BOARD_Z + 0.0014, right = SicboTable.BOARD_X1 - 0.055;
        line(f, Component.translatable("block.newyearcountdown.sicbo_table.short").withStyle(ChatFormatting.BOLD), x0 + 0.055, y1 - 0.09, z, 0.0098f, GOLD, -1, 0.8);
        line(f, Component.translatable("casino.newyearcountdown.sicbo.board.last"), right, y1 - 0.09, z, 0.0072f, 0xFF9FB0C2, 1, 0.7);
        rect(f, x0 + 0.055, y1 - 0.158, right, y1 - 0.154, z, 0xFFB8913A);
        int n = Math.min(8, be.history.size());
        double step = 0.217;
        for (int i = 0; i < n; i++) {
            int[] d = SicboRules.dice(be.history.get(be.history.size() - n + i));
            double x = x0 + 0.062 + i * step, mid = x + 0.1;
            if (i == n - 1 && f.time() - be.settledAt < 60 && Math.sin(f.time() * 0.5) < 0) continue;
            for (int k = 0; k < 3; k++) if (d[k] >= 1 && d[k] <= 6) dieFace(f, mid - 0.043, y1 - 0.268 - k * 0.096, 0.086, z, d[k], 0);
            int sum = SicboRules.sum(d);
            boolean t = SicboRules.triple(d);
            line(f, Component.literal(Integer.toString(sum)).withStyle(ChatFormatting.BOLD), mid, y1 - 0.525, z, 0.0098f, i == n - 1 ? 0xFFFFD54F : 0xFFFFFFFF, 0, 0.2);
            rect(f, x + 0.012, y1 - 0.655, x + 0.188, y1 - 0.578, z, t ? SicboTable.GREEN : sum <= 10 ? SicboTable.BLUE : SicboTable.RED);
            line(f, Component.translatable("casino.newyearcountdown.sicbo.board." + (t ? "triple" : sum <= 10 ? "small" : "big")), mid, y1 - 0.616, z, 0.0066f, 0xFFFFFFFF, 0, 0.165);
        }
        if (n == 0) line(f, Component.translatable("casino.newyearcountdown.sicbo.board.empty"), (x0 + SicboTable.BOARD_X1) / 2, y1 - 0.42, z, 0.0075f, 0xFF9FB0C2, 0, 1.6);
        boolean result = be.phase == SicboBlockEntity.RESULT;
        rect(f, x0 + 0.055, y1 - 0.85, right, y1 - 0.70, z, result ? 0xFFB8913A : be.phase == SicboBlockEntity.OPEN ? SicboTable.GREEN : SicboTable.RED);
        line(f, SicboClient.status(be, (long) f.time()), (x0 + SicboTable.BOARD_X1) / 2, y1 - 0.775, z, 0.0092f, result ? 0xFF2A1A10 : 0xFFFFFFFF, 0, 1.6);
    }
}
