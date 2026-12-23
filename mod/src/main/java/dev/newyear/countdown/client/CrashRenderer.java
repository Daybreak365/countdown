package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.CasinoStyle;
import dev.newyear.countdown.casino.CrashBlockEntity;
import dev.newyear.countdown.casino.CrashFlight;
import dev.newyear.countdown.casino.CrashRules;
import dev.newyear.countdown.casino.CrashTable;
import dev.newyear.countdown.casino.ZoneTableEntity;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 불꽃 크래시 렌더러: 둥근 몸통과 유리 돔, 불꽃 빛에 밝아지는 작은 항구 마을, 오르는 폭죽, 난간의 칩, 사방에서 읽히는 배수 전광판과 지난 결과판.
 * 불꽃 자체는 CrashFx 가 하늘 불꽃과 같은 엔진으로 그린다.
 */
public class CrashRenderer extends CasinoTableRenderer<CrashBlockEntity> {
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> {
        parts(p, CrashTable.PARTS);
        ribs(p);
    }));
    private static final GeoBuffers.Part VILLAGE = new GeoBuffers.Part(p -> parts(p, CrashTable.VILLAGE)), LIGHTS = new GeoBuffers.Part(p -> parts(p, CrashTable.LIGHTS));
    private static final GeoBuffers.Part ROCKET = new GeoBuffers.Part(CrashRenderer::rocket);
    private static final int COLD = 0xFF9FB4CC, GREEN = 0xFF7FE3A0, GOLD = 0xFFFFD54F, PINK = 0xFFFF8FC8, RED = 0xFFFF6B5E, LOSS = 0xFFFF9E6B;

    public CrashRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        BellModel.Painter p = new BellModel.Painter(buffers, m, FULL_BRIGHT, argb);
        parts(p, CrashTable.PARTS);
        ribs(p);
    }

    /** 배수의 색: 1배 아래 주황, 낮음 하늘빛, 2배부터 초록, 10배부터 금, 50배부터 분홍. */
    static int color(int cents) {
        if (cents < 100) return LOSS;
        return switch (CrashRules.tier(cents)) {
            case 0 -> COLD;
            case 1 -> GREEN;
            case 2 -> GOLD;
            default -> PINK;
        };
    }

    static Component times(int cents) {
        return Component.translatable("casino.newyearcountdown.crash.times", CrashRules.format(cents));
    }

    // ------------------------------------------------------------------ 모양

    /** 돔을 잡아 주는 금 살 열둘과 벽이 천장으로 바뀌는 곳의 띠. */
    private static void ribs(BellModel.Painter p) {
        p.use(RouletteRenderer.tex("jjan_metal"), CasinoStyle.GOLD);
        PoseStack m = p.m;
        double r = CrashTable.GLASS_R, y0 = CrashTable.TOP + 0.02, y1 = CrashTable.WALL_Y;
        for (int k = 0; k < 12; k++) {
            m.pushPose();
            m.rotate(Axis.YP.rotationDegrees(15 + k * 30));
            p.box(-0.009f, (float) y0, (float) r - 0.012f, 0.009f, (float) y1, (float) r + 0.006f);
            int n = 9;
            for (int i = 0; i < n; i++) {
                double a0 = capAngle(i / (double) n), a1 = capAngle((i + 1) / (double) n);
                double z0 = r * Math.cos(a0), h0 = y1 + CrashTable.CAP_H * Math.sin(a0), z1 = r * Math.cos(a1), h1 = y1 + CrashTable.CAP_H * Math.sin(a1);
                m.pushPose();
                m.translate(0, h0, z0);
                m.rotate(Axis.XP.rotation((float) Math.atan2(z1 - z0, h1 - h0)));
                p.box(-0.009f, 0, -0.012f, 0.009f, (float) Math.hypot(z1 - z0, h1 - h0) + 0.004f, 0.006f);
                m.popPose();
            }
            // 살 사이를 잇는 가로 띠
            float half = (float) (r * Math.tan(Math.PI / 24)) + 0.002f;
            for (int s = 0; s < 2; s++) {
                m.pushPose();
                m.rotate(Axis.YP.rotationDegrees(s * 15));
                p.box(-half, (float) y1 - 0.012f, (float) r - 0.010f, half, (float) y1 + 0.012f, (float) r + 0.010f);
                m.popPose();
            }
            m.popPose();
        }
    }

    /** 돔 천장의 옆모습 (0 = 벽 끝, 1 = 금 고리). */
    private static double capAngle(double u) {
        return u * Math.asin((CrashTable.RING_Y - CrashTable.WALL_Y) / CrashTable.CAP_H);
    }

    /** 붉은 종이로 만 폭죽 (원점 = 바닥 가운데). */
    private static void rocket(BellModel.Painter p) {
        p.use(RouletteRenderer.tex("jjan_fabric"), 0xFFC8313A);
        p.box(-0.02f, 0, -0.02f, 0.02f, 0.085f, 0.02f);
        p.use(RouletteRenderer.tex("jjan_metal"), CasinoStyle.GOLD);
        p.box(-0.022f, 0.012f, -0.022f, 0.022f, 0.02f, 0.022f);
        p.box(-0.022f, 0.066f, -0.022f, 0.022f, 0.074f, 0.022f);
        p.box(-0.014f, 0.085f, -0.014f, 0.014f, 0.1f, 0.014f);
        p.box(-0.007f, 0.1f, -0.007f, 0.007f, 0.116f, 0.007f);
        p.use(RouletteRenderer.tex("jjan_wood"), 0xFFC9A26B);
        p.box(0.021f, -0.1f, -0.004f, 0.028f, 0.05f, 0.004f);
    }

    /** 유리: 깊이를 쓰지 않아 속의 불꽃을 가리지 않는다. 비스듬히 보이는 면일수록 진하고, 한쪽에 긴 빛 자국이 있다. */
    private static void glass(Frame f) {
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityTranslucentEmissive(WHITE));
        PoseStack.Pose e = f.m().last();
        int n = 36, caps = 6;
        double r = CrashTable.GLASS_R;
        float day = 0.35f + 0.65f * Math.max(f.light() & 0xFFFF, f.light() >>> 16 & 0xFFFF) / 240f;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n, am = (a0 + a1) / 2, nx = Math.sin(am), nz = Math.cos(am);
            double vx = f.cam().x - nx * r, vz = f.cam().z - nz * r, vl = Math.max(1e-3, Math.hypot(vx, vz));
            double face = Math.abs((nx * vx + nz * vz) / vl), rim = Math.pow(1 - face, 2.2);
            boolean front = nx * vx + nz * vz > 0;
            int streak = front && (i % 9 == 2 || i % 9 == 4) ? 16 : 0;
            int alpha = (int) ((7 + 58 * rim + streak) * day), argb = alpha << 24 | 0xD6ECFF;
            float s0 = (float) Math.sin(a0), c0 = (float) Math.cos(a0), s1 = (float) Math.sin(a1), c1 = (float) Math.cos(a1);
            float y0 = (float) CrashTable.TOP + 0.03f, y1 = (float) CrashTable.WALL_Y, rr = (float) r;
            PusherRenderer.quad(vc, e, s0 * rr, y0, c0 * rr, s1 * rr, y0, c1 * rr, s1 * rr, y1, c1 * rr, s0 * rr, y1, c0 * rr, argb);
            for (int k = 0; k < caps; k++) {
                double b0 = capAngle(k / (double) caps), b1 = capAngle((k + 1) / (double) caps);
                float r0 = (float) (r * Math.cos(b0)), r1 = (float) (r * Math.cos(b1)), h0 = y1 + (float) (CrashTable.CAP_H * Math.sin(b0)), h1 = y1 + (float) (CrashTable.CAP_H * Math.sin(b1));
                PusherRenderer.quad(vc, e, s0 * r0, h0, c0 * r0, s1 * r0, h0, c1 * r0, s1 * r1, h1, c1 * r1, s0 * r1, h1, c0 * r1, argb);
            }
        }
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    void draw(CrashBlockEntity be, Frame f) {
        f.buffers().mesh(STATIC.get(), f.m(), f.light());
        VILLAGE.draw(f.buffers(), f.m(), villageLight(be, f));
        LIGHTS.draw(f.buffers(), f.m(), FULL_BRIGHT);
        CrashFx.of(be).seen(f.dist());
        drawRocket(be, f);
        glass(f);
        drawSign(be, f);
        if (f.dist() < 32) drawBets(be, f);
        if (f.dist() < 24) for (int k = 0; k < 4; k++) drawPanel(be, f, k);
        if (f.dist() < 14) drawLabels(be, f);
    }

    /** 돔 속에는 언제나 은은한 불이 켜져 있고, 불꽃이 터지면 확 밝아졌다 사그라든다. */
    private static int villageLight(CrashBlockEntity be, Frame f) {
        double lamp = 7;
        if (be.phase == CrashBlockEntity.BURST) lamp += 8 * Math.exp(-(f.time() - be.burstAt) / (CrashRules.tier(be.lastCents) == 3 ? 60 : 16));
        else if (be.phase == CrashBlockEntity.FLY) for (int t : be.outs.values()) {
            double e = f.time() - be.flyAt - t;
            if (e >= 0) lamp = Math.max(lamp, 7 + 5 * Math.exp(-e / 10));
        }
        int block = Math.max(f.light() & 0xFFFF, (int) (Math.min(15, lamp) * 16));
        return f.light() & 0xFFFF0000 | block;
    }

    private static void drawRocket(CrashBlockEntity be, Frame f) {
        if (be.phase == CrashBlockEntity.BURST) return;
        double t = be.phase == CrashBlockEntity.FLY ? be.flown(f.time()) : 0;
        double[] at = CrashFlight.rocket(be.turns, be.seed, t), was = CrashFlight.rocket(be.turns, be.seed, t - 1.5);
        PoseStack m = f.m();
        m.pushPose();
        m.translate(at[0], at[1] - 0.045, at[2]);
        // 나는 쪽으로 머리를 돌린다 (거의 멈춰 있으면 위)
        if (t > 0) m.rotate(new org.joml.Quaternionf().rotationTo(new org.joml.Vector3f(0, 1, 0), new org.joml.Vector3f((float) (at[0] - was[0]), (float) (at[1] - was[1] + 0.02), (float) (at[2] - was[2])).normalize()));
        m.rotate(Axis.YP.rotation((float) (t * 0.06)));
        ROCKET.draw(f.buffers(), m, FULL_BRIGHT);
        m.popPose();
    }

    /** 네 면 가운데 카메라를 보는 면에만 쓴다. */
    private void drawSign(CrashBlockEntity be, Frame f) {
        Component big;
        int color;
        if (be.phase == CrashBlockEntity.FLY) {
            int cents = be.cents(be.flown(f.time())), turn = CrashClient.fresh(be, f.time());
            big = times(cents);
            color = color(cents);
            if (turn != 0) {
                big = Component.literal(turn < 0 ? "▼ " : "▲ ").append(big);
                color = (int) f.time() / 3 % 2 == 0 ? 0xFFFFFFFF : turn < 0 ? RED : GOLD;
            }
            if (f.time() < be.flyAt) {
                big = Component.translatable("casino.newyearcountdown.crash.sign.go");
                color = GOLD;
            }
        } else if (be.phase == CrashBlockEntity.BURST) {
            big = times(be.lastCents);
            color = be.top ? GOLD : RED;
            if (f.time() - be.burstAt < 24 && (int) (f.time() - be.burstAt) / 4 % 2 == 1) color = 0xFFFFFFFF;
        } else if (be.deadline >= 0) {
            big = Component.translatable("casino.newyearcountdown.crash.sign.wait", FarkleClient.secs(be.deadline - (long) f.time()));
            color = 0xFFFFFFFF;
        } else {
            big = Component.translatable("casino.newyearcountdown.name.crash");
            color = GOLD;
        }
        double y = (CrashTable.SIGN_Y0 + CrashTable.SIGN_Y1) / 2, room = CrashTable.SIGN * 2 - 0.14;
        for (int k = 0; k < 4; k++) if (facing(f, k, CrashTable.SIGN)) {
            f.m().pushPose();
            f.m().rotate(Axis.YP.rotationDegrees(k * 90));
            float scale = 0.034f;
            upright(f, big.copy().withStyle(ChatFormatting.BOLD), 0, y + 4 * scale, CrashTable.SIGN - 0.028, scale, color, 0, room);
            f.m().popPose();
        }
    }

    private static boolean facing(Frame f, int k, double at) {
        double[] n = {k == 1 ? 1 : k == 3 ? -1 : 0, k == 0 ? 1 : k == 2 ? -1 : 0};
        return f.cam().x * n[0] + f.cam().z * n[1] > at;
    }

    /** 지난 결과: 최근 여섯 판의 배수(왼쪽이 최근)와, 아래에 진행 한 줄. */
    private void drawPanel(CrashBlockEntity be, Frame f, int k) {
        if (!facing(f, k, CrashTable.PANEL_Z)) return;
        PoseStack m = f.m();
        m.pushPose();
        m.rotate(Axis.YP.rotationDegrees(k * 90));
        double z = CrashTable.PANEL_Z + 0.002, w = CrashTable.PANEL, y1 = CrashTable.PANEL_Y1;
        upright(f, Component.translatable("casino.newyearcountdown.crash.board.last"), -w + 0.04, y1 - 0.035, z, 0.0062f, 0xFF9FB0C2, -1, 0.5);
        int n = Math.min(6, be.history.size());
        for (int i = 0; i < n; i++) {
            int cents = be.history.get(be.history.size() - 1 - i);
            double x = -w + 0.04 + (i % 3) * 0.395, y = y1 - 0.115 - (i / 3) * 0.115;
            BlackjackRenderer.box(f.solid(), m, x, y - 0.088, z - 0.002, x + 0.37, y + 0.012, z, i == 0 ? 0xFF2B3A50 : 0xFF1E2732, FULL_BRIGHT);
            upright(f, times(cents), x + 0.185, y - 0.012, z + 0.002, 0.0075f, color(cents), 0, 0.33);
        }
        if (n == 0) upright(f, Component.translatable("casino.newyearcountdown.crash.board.empty"), 0, y1 - 0.17, z, 0.0085f, 0xFF9FB0C2, 0, 2 * w - 0.1);
        upright(f, CrashClient.status(be, (long) f.time()), 0, CrashTable.PANEL_Y0 + 0.088, z, 0.0078f, 0xFFFFE9A8, 0, 2 * w - 0.08);
        m.popPose();
    }

    private static void drawBets(CrashBlockEntity be, Frame f) {
        PoseStack m = f.m();
        m.pushPose();
        m.translate(0, CrashTable.TOP - dev.newyear.countdown.casino.BlackjackTable.TOP, 0);
        for (ZoneTableEntity.Bet b : be.bets) {
            int[] order = RouletteRenderer.stackOrder(b.chips, 14);
            int owner = 0xFF000000 | RouletteRenderer.ownerColor(b.player), alpha = 255;
            if (b.back >= 0) {
                // 받은 칩은 받는 순간, 잃은 칩은 터진 뒤에 옅어지며 사라진다
                Integer out = be.outs.get(b.player);
                double e = f.time() - (out != null ? be.flyAt + out : be.burstAt) - (out != null ? 0 : 12);
                alpha = (int) (255 * (1 - Mth.clamp(e / 14, 0, 1)));
                if (alpha <= 0) continue;
            }
            double[] lift = null;
            double drop = f.time() - b.at;
            if (drop >= 0 && drop < 5 && order.length > 0) {
                lift = new double[order.length];
                lift[order.length - 1] = Math.pow(1 - drop / 5.0, 2) * 0.35;
            }
            BlackjackRenderer.stack(alpha < 255 ? f.glow() : f.solid(), m, b.x, b.z, order, lift, owner, f.light(), alpha);
        }
        m.popPose();
    }

    /** 칩 위의 글: 건 금액 → 날아가는 동안에는 지금 받을 칩 → 받았으면 내린 배수와 받은 칩. */
    private void drawLabels(CrashBlockEntity be, Frame f) {
        int cents = be.phase == CrashBlockEntity.FLY ? be.cents(be.flown(f.time())) : 50;
        for (ZoneTableEntity.Bet b : be.bets) {
            double y = CrashTable.TOP + 0.09 + Math.min(14, RouletteRenderer.stackOrder(b.chips, 14).length) * RouletteRenderer.CT * 0.78;
            Integer out = be.outs.get(b.player);
            int owner = 0xFF000000 | RouletteRenderer.ownerColor(b.player);
            if (out != null) {
                label(f, times(be.cents(out)), b.x, y + 0.13, b.z, 0.009f, color(be.cents(out)));
                label(f, Component.literal("+" + CasinoChips.format(b.back)), b.x, y + 0.04, b.z, 0.007f, GOLD);
            } else if (b.back < 0) label(f, Component.literal(CasinoChips.format(CrashRules.returned(b.value(), cents))), b.x, y, b.z, 0.006f, owner);
        }
    }
}
