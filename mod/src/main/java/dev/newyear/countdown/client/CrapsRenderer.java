package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CrapsBlockEntity;
import dev.newyear.countdown.casino.CrapsRules;
import dev.newyear.countdown.casino.CrapsTable;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/**
 * 크랩스 테이블 렌더러: 벽을 두른 긴 테이블(CrapsTable.PARTS)과 펠트, 던지는 곳에서 날아가 펠트에 튀고 벽을 때리고 되돌아오는 얼음 주사위 둘,
 * 포인트 표시(ON), 칸마다 사람들의 칩 더미, 포인트와 지난 굴림을 보여 주는 전광판, 뒤에서 지켜보는 눈사람.
 */
public class CrapsRenderer extends ZoneTableRenderer<CrapsBlockEntity> {
    static final Identifier FELT = ModReg.id("textures/entity/casino/craps_felt.png");
    static final int PASS = 0xFF7DB4FF, DONT = 0xFFF0626C, FIELD = 0xFF5CC98A, NUMBER = 0xFFE8C46A;
    /** 던진 주사위의 시간표 (틱): 펠트에 처음 닿는 때, 벽을 때리는 때, 멈추는 때, 둘째 주사위가 늦는 만큼. tools/sounds/craps.py 와 같은 값. */
    static final double BOUNCE = 9, WALL = 14, STOP = 27, LAG = 1.2;

    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, CrapsTable.PARTS)));
    private static final GeoBuffers.Part SNOW_HEAD = new GeoBuffers.Part(p -> parts(p, CrapsTable.HEAD));

    public CrapsRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx, CrapsTable.TOP, CrapsTable.SNOW_X, CrapsTable.FZ0 + 0.1);
    }

    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        ghost(buffers, m, argb, CrapsTable.PARTS, CrapsTable.HEAD);
    }

    static int ink(int zone) {
        return zone == CrapsRules.PASS ? PASS : zone == CrapsRules.DONT ? DONT : zone == CrapsRules.FIELD ? FIELD : NUMBER;
    }

    @Override
    void draw(CrapsBlockEntity be, Frame f) {
        f.buffers().mesh(STATIC.get(), f.m(), f.light());
        RouletteRenderer.quadUp(f.buffers().getBuffer(RenderTypes.entityCutout(FELT)), f.m().last(), (float) CrapsTable.FX0, (float) CrapsTable.FZ0,
                (float) CrapsTable.FX1, (float) CrapsTable.FZ1, (float) CrapsTable.TOP + 0.0005f, 0, 0, 1, 1, 0xFFFFFFFF, f.light());
        drawSnowman(be, f);
        if (f.dist() < 48) {
            ZoneTableClient.Hover h = ZoneTableClient.hover(Casino.CRAPS, be.getBlockPos());
            drawZones(be, f, h);
            drawPuck(be, f);
            double clear = be.phase == CrapsBlockEntity.RESULT ? (f.time() - (be.phaseEnd - CrapsBlockEntity.CLEAR_TICKS)) / CrapsBlockEntity.CLEAR_TICKS : 0;
            drawBets(be, f, f.time() - be.settledAt, clear);
            drawDice(be, f);
            if (be.open() && ZoneTableClient.again(be) > 0 && ZoneTableClient.stake(be) == 0)
                button(f, CrapsTable.MAT_X, CrapsTable.TOP, CrapsTable.BTN_Z, 0, CrapsTable.BTN_W, CrapsTable.BTN_D, Component.translatable(ZoneTableClient.K + "btn.again"),
                        0xFF3A6EB2, 0xFFFFFFFF, h != null && h.zone() == CrapsBlockEntity.AGAIN, false, false);
        }
        if (f.dist() < 24) {
            drawFeltText(f);
            drawBoard(be, f);
        }
        if (f.dist() < 16) {
            drawBetLabels(be, f);
            boolean result = be.phase == CrapsBlockEntity.RESULT;
            label(f, CrapsClient.status(be, (long) f.time()), CrapsTable.SNOW_X, BlackjackTable.HAT_TOP + 0.22, CrapsTable.SNOW_Z, result ? 0.018f : 0.015f,
                    result ? 0xFFFFD54F : be.phase == CrapsBlockEntity.OPEN ? 0xFFFFE9A8 : 0xFFFFFFFF);
        }
    }

    // ------------------------------------------------------------------ 눈사람

    private static void drawSnowman(CrapsBlockEntity be, Frame f) {
        double time = f.time(), sy = BlackjackTable.SHOULDER_Y, sz = CrapsTable.SNOW_Z + 0.02, sx = BlackjackTable.SHOULDER_X;
        double[] look;
        if (be.phase == CrapsBlockEntity.OPEN) look = idleLook(f, CrapsTable.SNOW_X, CrapsTable.SNOW_Z);
        else if (be.phase == CrapsBlockEntity.SHAKE) look = new double[]{CrapsTable.MAT_X, 0};
        else {
            double[] p = path(be, 0, time - be.rollAt);
            look = new double[]{p[0], p[2]};
        }
        boolean made = be.phase == CrapsBlockEntity.RESULT && be.lastPoint > 0 && be.sum() == be.lastPoint, out = be.phase == CrapsBlockEntity.RESULT && CrapsRules.sevenOut(be.lastPoint, be.sum());
        snowHead(be, f, SNOW_HEAD, CrapsTable.SNOW_X, CrapsTable.SNOW_Z, look, out ? Math.sin(time * 0.9) * 0.25 : 0, made ? Math.abs(Math.sin(time * 0.35)) * 0.03 : 0);
        double[] left = {0.72, -0.5, 0.48}, right = {-0.72, -0.5, 0.48};
        if (be.phase == CrapsBlockEntity.RESULT) {
            // 멈춘 주사위를 가리킨다
            double u = time - be.settledAt, hold = Mth.clamp(u / 4, 0, 1) * Mth.clamp((26 - u) / 6, 0, 1);
            left = BlackjackRenderer.lerp3(left, BlackjackRenderer.dir(CrapsTable.SNOW_X + sx, sy, sz, be.spots[0][0], CrapsTable.TOP + 0.1, be.spots[0][1]), hold);
        }
        BlackjackRenderer.arm(f.buffers(), f.m(), CrapsTable.SNOW_X + sx, sy, sz, left, f.light());
        BlackjackRenderer.arm(f.buffers(), f.m(), CrapsTable.SNOW_X - sx, sy, sz, right, f.light());
    }

    // ------------------------------------------------------------------ 주사위

    /** 던진 지 e 틱 된 주사위 i 의 {x, 바닥에서 뜬 높이, z, 구른 각, 남은 헛도는 정도 0 ~ 1}. */
    private static double[] path(CrapsBlockEntity be, int i, double e) {
        e -= i * LAG;
        double[] spot = be.spots[i];
        double x0 = CrapsTable.FIST[0], z0 = CrapsTable.FIST[2] + (i == 0 ? -0.07 : 0.07), xb = 1.05 + i * 0.12, wall = CrapsTable.WALL_X, zw = Mth.lerp(0.72, z0, spot[1]);
        double turn = Math.PI / 2 / CrapsTable.DIE, back = Math.max(0.05, wall - spot[0]);
        if (e < WALL) {
            // 벽에서의 각에서 거꾸로 센다: 앞으로(+x) 구르면 각이 준다
            double u = Mth.clamp(e / WALL, 0, 1), x, y;
            if (e < BOUNCE) {
                double v = Mth.clamp(e / BOUNCE, 0, 1), high = CrapsTable.FIST[1] - CrapsTable.TOP;
                x = Mth.lerp(v, x0, xb);
                y = high * (1 - v * v) + (0.12 + 0.3 * be.power) * 4 * v * (1 - v);
            } else {
                double v = (e - BOUNCE) / (WALL - BOUNCE);
                x = Mth.lerp(v, xb, wall);
                y = 0.1 * 4 * v * (1 - v) * (1 - 0.35 * v) + 0.045 * v;
            }
            return new double[]{x, y, Mth.lerp(u, z0, zw), -tip(back * turn / (Math.PI / 2)) + (1 - u) * (2.5 + i * 0.7) * Math.PI, 1};
        }
        double r = Mth.clamp((e - WALL) / (STOP - WALL), 0, 1), gone = 1 - FarkleRenderer.sq(1 - r), left = back * (1 - gone);
        double y = r < 0.3 ? 0.045 * (1 - r / 0.3) + 0.05 * 4 * (r / 0.3) * (1 - r / 0.3) : r < 0.55 ? 0.022 * 4 * ((r - 0.3) / 0.25) * (1 - (r - 0.3) / 0.25) : 0;
        return new double[]{spot[0] + left, y, Mth.lerp(gone, zw, spot[1]), -tip(left / CrapsTable.DIE), FarkleRenderer.sq(1 - r)};
    }

    /** 남은 거리(주사위 변의 배수)만큼 구를 각: 한 면씩 넘어가고, 면이 닿을 때마다 잠깐 머문다. */
    private static double tip(double sides) {
        double whole = Math.floor(sides);
        return (whole + FarkleRenderer.smooth(sides - whole)) * Math.PI / 2;
    }

    private static void drawDice(CrapsBlockEntity be, Frame f) {
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityCutout(FarkleRenderer.DICE));
        double time = f.time(), size = CrapsTable.DIE;
        for (int i = 0; i < CrapsRules.DICE; i++) {
            double[] rest = CrapsTable.REST[i], spot = be.spots[i];
            Quaternionf q;
            double x, y, z;
            if (be.phase == CrapsBlockEntity.SHAKE) {
                double e = time - be.shakeAt, up = FarkleRenderer.smooth(e / 4), w = time * 1.5 + i * 2.1;
                x = Mth.lerp(up, rest[0], CrapsTable.FIST[0] + Math.sin(w) * 0.05);
                z = Mth.lerp(up, rest[1], CrapsTable.FIST[2] + (i == 0 ? -0.07 : 0.07) + Math.cos(w * 0.8) * 0.02);
                q = new Quaternionf().rotateXYZ((float) (up * w * 0.9), (float) rest[2], (float) (up * w * 0.7)).mul(FarkleRenderer.FACE_UP[be.dice[i]]);
                y = CrapsTable.TOP + FarkleRenderer.rest(q, size) + up * (CrapsTable.FIST[1] - CrapsTable.TOP - size / 2 + Math.abs(Math.sin(w)) * 0.06);
            } else if (be.phase == CrapsBlockEntity.ROLL || be.phase == CrapsBlockEntity.RESULT) {
                double[] p = path(be, i, time - be.rollAt);
                x = p[0];
                z = p[2];
                q = new Quaternionf().rotateZ((float) p[3]).rotateY((float) (settle(spot[2]) + p[4] * (i == 0 ? 1.8 : -2.3))).mul(FarkleRenderer.FACE_UP[be.dice[i]]);
                y = CrapsTable.TOP + FarkleRenderer.rest(q, size) + p[1];
            } else {
                // 다음 굴림을 위해 던지는 곳으로 미끄러져 돌아간다
                double u = Mth.clamp((time - be.openedAt) / 12, 0, 1), s = FarkleRenderer.smooth(u);
                x = Mth.lerp(s, spot[0], rest[0]);
                z = Mth.lerp(s, spot[1], rest[1]);
                q = new Quaternionf().rotateY((float) Mth.lerp(s, settle(spot[2]), rest[2])).mul(FarkleRenderer.FACE_UP[be.dice[i]]);
                y = CrapsTable.TOP + size / 2 + Math.sin(Math.PI * u) * 0.22;
            }
            shadow(f, x, CrapsTable.TOP, z, size, 1 - Math.min(0.85, (y - CrapsTable.TOP - size / 2) * 3));
            FarkleRenderer.die(vc, f.m(), x, y + 0.0008, z, q, 1, 0xFFFFFFFF, (float) size, f.light());
        }
        if (be.open() && ZoneTableClient.me().equals(be.shooter) && be.grace((long) time) <= 0) {
            // 내가 던질 차례: 던지는 곳이 숨 쉰다
            BlackjackRenderer.box(f.glow(), f.m(), CrapsTable.MAT_X0, CrapsTable.TOP + 0.0010, -0.2, CrapsTable.MAT_X1, CrapsTable.TOP + 0.0013, 0.2, shine(f, true), FULL_BRIGHT);
        }
    }

    /** 멈춘 주사위가 도는 각: 아무 쪽이나 보면 어지러우니 반듯한 데서 조금만 튼다. */
    private static double settle(double yaw) {
        return (yaw / (Math.PI * 2) - 0.5) * 1.2;
    }

    // ------------------------------------------------------------------ 칸·포인트·글

    private static void fill(Frame f, double[] r, int argb) {
        BlackjackRenderer.box(f.glow(), f.m(), r[0], CrapsTable.TOP + 0.0010, r[1], r[2], CrapsTable.TOP + 0.0013, r[3], argb, FULL_BRIGHT);
    }

    private static void fillZone(Frame f, int zone, int argb) {
        fill(f, CrapsTable.rect(zone), argb);
        if (zone == CrapsRules.PASS) fill(f, new double[]{CrapsTable.PASS_ARM[0], CrapsTable.PASS_ARM[1], CrapsTable.PASS_ARM[2], CrapsTable.rect(zone)[1]}, argb);
    }

    private static void drawZones(CrapsBlockEntity be, Frame f, ZoneTableClient.Hover h) {
        if (be.phase == CrapsBlockEntity.RESULT) {
            for (int z = 0; z < CrapsRules.ZONES; z++) if (CrapsRules.returned(z, 100, be.lastPoint, be.sum()) > 100) fillZone(f, z, shine(f, true));
        } else if (h != null && h.zone() == CrapsBlockEntity.ZONE && be.canBet(h.a())) fillZone(f, h.a(), shine(f, false));
    }

    /** 둥근 표시: 포인트가 정해지면 그 숫자 칸으로 옮겨 가 하얀 ON 이 되고, 없으면 던지는 곳 위에서 검은 OFF. */
    private void drawPuck(CrapsBlockEntity be, Frame f) {
        double[] a = CrapsTable.puck(be.lastPoint), b = CrapsTable.puck(be.point);
        double u = be.phase == CrapsBlockEntity.RESULT ? Mth.clamp((f.time() - be.settledAt - 6) / 12, 0, 1) : 1, s = FarkleRenderer.smooth(u);
        double x = Mth.lerp(s, a[0], b[0]), z = Mth.lerp(s, a[1], b[1]), y = CrapsTable.TOP + 0.001 + Math.sin(Math.PI * u) * (a[0] == b[0] ? 0 : 0.16);
        boolean on = (u < 0.5 ? be.lastPoint : be.point) > 0;
        int rim = on ? 0xFF2A1A10 : 0xFF6E7F92, face = on ? 0xFFF4EFE3 : 0xFF181C24;
        disc(f, x, y, z, 0.07, 0.016, rim);
        disc(f, x, y + 0.004, z, 0.058, 0.016, face);
        flat(f, Component.literal(on ? "ON" : "OFF").withStyle(ChatFormatting.BOLD), x, y + 0.0212, z, 0, 0.0066f, on ? 0xFF2A1A10 : 0xFF9FB0C2, 0.1, 1.2f);
    }

    private static void disc(Frame f, double x, double y, double z, double r, double h, int argb) {
        double[][] rows = {{1.0, 0.38}, {0.82, 0.68}, {0.55, 0.88}, {0.3, 1.0}};
        for (int i = 0; i < rows.length; i++) {
            // 겹치는 윗면끼리 번쩍이지 않게 한 겹씩 아주 조금 낮춘다
            double a = rows[i][0] * r, b = rows[i][1] * r;
            BlackjackRenderer.box(f.solid(), f.m(), x - a, y, z - b, x + a, y + h - i * 0.0003, z + b, argb, f.light());
        }
    }

    private void drawFeltText(Frame f) {
        String k = "casino.newyearcountdown.craps.";
        double y = CrapsTable.TOP + 0.0014;
        flat(f, Component.translatable(k + "zone.field").withStyle(ChatFormatting.BOLD), -1.24, y, -0.03, 0, 0.0125f, GOLD, 0.42, 1.3f);
        flat(f, Component.translatable(k + "zone.dont").withStyle(ChatFormatting.BOLD), -1.2, y, 0.3575, 0, 0.0125f, 0xFFFFFFFF, 0.5, 1.3f);
        flat(f, Component.translatable(k + "felt.dont"), 1.05, y, 0.3575, 0, 0.0075f, 0xFFE8C9C4, 0.8, 1.4f);
        flat(f, Component.translatable(k + "zone.pass").withStyle(ChatFormatting.BOLD), -1.22, y, 0.705, 0, 0.0165f, GOLD, 0.48, 1.3f);
        flat(f, Component.translatable(k + "felt.pass"), 0.3, y, 0.582, 0, 0.0072f, 0xFFCFE0F5, 1.8, 1.4f);
        flat(f, Component.translatable(k + "felt.mat"), CrapsTable.MAT_X, y, 0.29, 0, 0.0088f, 0xFF9FB6DA, 0.36, 1.5f);
    }

    /** 전광판: 던지는 사람, 포인트 줄, 지난 여섯 굴림, 맨 아래 진행. */
    private void drawBoard(CrapsBlockEntity be, Frame f) {
        String k = "casino.newyearcountdown.craps.board.";
        double x0 = CrapsTable.BOARD_X0 + 0.055, x1 = CrapsTable.BOARD_X1 - 0.055, y1 = CrapsTable.BOARD_Y1, z = CrapsTable.BOARD_Z + 0.0014;
        line(f, Component.translatable("block.newyearcountdown.craps_table.short").withStyle(ChatFormatting.BOLD), x0, y1 - 0.09, z, 0.0098f, GOLD, -1, 0.7);
        if (be.shooter != null) line(f, Component.translatable(k + "shooter", be.shooterName), x1, y1 - 0.09, z, 0.0072f, 0xFFDDE7F1, 1, 1.05);
        rect(f, x0, y1 - 0.158, x1, y1 - 0.154, z, 0xFFB8913A);
        line(f, Component.translatable(k + "point"), x0, y1 - 0.30, z, 0.0082f, 0xFFDDE7F1, -1, 0.33);
        for (int i = 0; i < CrapsRules.NUMBERS.length; i++) {
            double x = x0 + 0.365 + i * 0.23;
            boolean on = CrapsRules.NUMBERS[i] == be.point;
            rect(f, x, y1 - 0.385, x + 0.2, y1 - 0.215, z, on ? GOLD : 0xFF232D3A);
            line(f, Component.literal(Integer.toString(CrapsRules.NUMBERS[i])).withStyle(ChatFormatting.BOLD), x + 0.1, y1 - 0.30, z, 0.0125f, on ? 0xFF2A1A10 : 0xFF6E7F92, 0, 0.18);
        }
        line(f, Component.translatable(k + "last"), x0, y1 - 0.53, z, 0.0082f, 0xFFDDE7F1, -1, 0.33);
        int n = Math.min(6, be.history.size());
        for (int i = 0; i < n; i++) {
            int[] d = CrapsRules.dice(be.history.get(be.history.size() - n + i));
            if (d[0] < 1 || d[0] > 6 || d[1] < 1 || d[1] > 6) continue;
            if (i == n - 1 && f.time() - be.settledAt < 40 && Math.sin(f.time() * 0.5) < 0) continue;
            double x = x0 + 0.365 + i * 0.23;
            for (int j = 0; j < 2; j++) dieFace(f, x + 0.006 + j * 0.098, y1 - 0.54, 0.09, z, d[j], 1);
            line(f, Component.literal(Integer.toString(d[0] + d[1])).withStyle(ChatFormatting.BOLD), x + 0.1, y1 - 0.605, z, 0.0088f, i == n - 1 ? 0xFFFFD54F : 0xFF9FB0C2, 0, 0.18);
        }
        boolean result = be.phase == CrapsBlockEntity.RESULT;
        rect(f, x0, y1 - 0.85, x1, y1 - 0.70, z, result ? 0xFFB8913A : be.phase != CrapsBlockEntity.OPEN ? CrapsTable.RED : be.point > 0 ? CrapsTable.BLUE : CrapsTable.GREEN);
        line(f, CrapsClient.status(be, (long) f.time()), (x0 + x1) / 2, y1 - 0.775, z, 0.0092f, result ? 0xFF2A1A10 : 0xFFFFFFFF, 0, 1.6);
    }
}
