package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.CasinoStyle;
import dev.newyear.countdown.casino.CrashRules;
import dev.newyear.countdown.casino.PinballBlockEntity;
import dev.newyear.countdown.casino.PinballSim;
import dev.newyear.countdown.casino.PinballTable;
import dev.newyear.countdown.casino.PokerTable;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** 핀볼 렌더러: 캐비닛, 비스듬한 놀이판과 그 위의 길·범퍼·과녁·플리퍼·공, 뒤 상자의 배수 화면. */
public class PinballRenderer extends CasinoTableRenderer<PinballBlockEntity> {
    private static final Identifier FIELD = ModReg.id("textures/entity/casino/pinball_field.png");
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, PinballTable.PARTS)));
    private static final Supplier<GeoBuffers.Mesh> RAILS = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, PinballTable.RAILS)));
    private static final Supplier<GeoBuffers.Mesh> BOARD = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(PinballRenderer::board));
    private static final int LIT = 0xE000E0, GOLD = 0xFFE8C46A, STEEL = 0xFFC9D2DA, RUBBER = 0xFFF1EFE8, RED = 0xFFD7263A, DARK = 0xFF10182A;
    private static final String K = "casino.newyearcountdown.pinball.";
    private static final double H = 0.045;

    public PinballRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    /** 놀이판 좌표로 들어간다 (x, 높이, -v). */
    private static void tilt(PoseStack m) {
        m.translate(0, PinballTable.FY, PinballTable.FZ);
        m.rotate(Axis.XP.rotation((float) PinballTable.SLOPE));
    }

    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        BellModel.Painter p = new BellModel.Painter(buffers, m, FULL_BRIGHT, argb);
        parts(p, PinballTable.PARTS);
        m.pushPose();
        tilt(m);
        parts(p, PinballTable.RAILS);
        m.popPose();
    }

    // ------------------------------------------------------------------ 움직이지 않는 것

    private static void line(BellModel.Painter p, double x0, double v0, double x1, double v1, double w, double y0, double y1, int color) {
        PoseStack m = p.m;
        m.pushPose();
        m.translate(x0, 0, -v0);
        m.rotate(Axis.YP.rotation((float) Math.atan2(v1 - v0, x1 - x0)));
        BlackjackRenderer.box(p.buffer(), m, -w * 0.6, y0, -w, Math.hypot(x1 - x0, v1 - v0) + w * 0.6, y1, w, color, p.light);
        m.popPose();
    }

    private static void disc(VertexConsumer vc, PoseStack m, double x, double v, double r, double y0, double y1, double step, int color, int light) {
        for (double[] q : PokerTable.eRows(r, r, 0, 0, step)) BlackjackRenderer.box(vc, m, x + q[0], y0, -v + q[1], x + q[2], y1, -v + q[3], color, light);
    }

    private static void board(BellModel.Painter p) {
        p.use(FIELD, 0xFFFFFFFF);
        RouletteRenderer.quadUp(p.buffer(), p.m.last(), -0.40f, -1.50f, 0.40f, 0.02f, 0, 0, 0, 1, 1, 0xFFFFFFFF, p.light);
        p.use(WHITE, 0xFFFFFFFF);
        VertexConsumer vc = p.buffer();
        // 천장 바깥의 두 모서리
        for (double v = PinballSim.ARCH + 0.02; v < PinballSim.TOP + 0.005; v += 0.02) {
            double half = Math.sqrt(Math.max(0, PinballSim.HALF * PinballSim.HALF - Math.pow(v + 0.01 - PinballSim.ARCH, 2)));
            for (int s = -1; s <= 1; s += 2) if (0.398 - half > 0.01)
                BlackjackRenderer.box(vc, p.m, Math.min(s * (half + 0.004), s * 0.398), 0, -v - 0.02, Math.max(s * (half + 0.004), s * 0.398), H - 0.004, -v, CasinoStyle.LEATHER_DARK, p.light);
        }
        for (PinballSim.Wall w : PinballSim.WALLS) {
            if (w.kind() == PinballSim.TARGET) continue;
            int color = w.kind() == PinballSim.SLING ? RUBBER : w.kind() >= 0 ? GOLD : switch (w.id()) {
                case 0 -> CasinoStyle.WALNUT_EDGE;
                case 1 -> GOLD;
                case 2 -> CasinoStyle.LEATHER_HI;
                case 3 -> CasinoStyle.BRASS;
                default -> RUBBER;
            };
            line(p, w.x0(), w.v0(), w.x1(), w.v1(), 0.006, 0, w.id() == 2 && w.kind() < 0 ? H - 0.008 : H, color);
        }
        // 고무 벽 속의 세모판
        for (int s = -1; s <= 1; s += 2) for (double v = 0.352; v < 0.462; v += 0.01) {
            double u = (v + 0.005 - 0.345) / 0.13, in = 0.135 + 0.070 * u + 0.008, out = v < 0.375 ? 0.135 + (v + 0.005 - 0.345) / 0.030 * 0.070 - 0.006 : 0.199;
            if (out - in < 0.004) continue;
            BlackjackRenderer.box(vc, p.m, PinballSim.CX + Math.min(s * in, s * out), 0, -v - 0.01, PinballSim.CX + Math.max(s * in, s * out), H - 0.010, -v, RED, p.light);
        }
        for (int i = 0; i < PinballSim.POSTS.size(); i++) {
            PinballSim.Post q = PinballSim.POSTS.get(i);
            double st = q.r() / 6;
            if (q.kind() != PinballSim.BUMPER) {
                disc(vc, p.m, q.x(), q.v(), q.r(), 0, H, st * 2, GOLD, p.light);
                continue;
            }
            disc(vc, p.m, q.x(), q.v(), q.r(), 0, 0.012, st, CasinoStyle.GOLD_DARK, p.light);
            disc(vc, p.m, q.x(), q.v(), q.r() * 0.72, 0.012, 0.040, st, RUBBER, p.light);
            disc(vc, p.m, q.x(), q.v(), q.r() * 0.94, 0.040, 0.056, st, PinballTable.BUMPER[i], p.light);
            disc(vc, p.m, q.x(), q.v(), q.r() * 0.55, 0.056, 0.064, st, CasinoStyle.SNOW, p.light);
        }
        // 잭팟 구멍: 금 테와 검은 속
        disc(vc, p.m, PinballSim.CX, PinballSim.HOLE_V, PinballSim.HOLE_R, 0, 0.003, 0.005, GOLD, p.light);
        disc(vc, p.m, PinballSim.CX, PinballSim.HOLE_V, PinballSim.HOLE_R - 0.007, 0.003, 0.0035, 0.004, 0xFF05070C, p.light);
        // 공이 빠지는 바닥
        BlackjackRenderer.box(vc, p.m, -0.384, 0.0006, -0.085, PinballSim.LANE - 0.006, 0.0012, 0.02, DARK, p.light);
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    void draw(PinballBlockEntity be, Frame f) {
        PoseStack m = f.m();
        f.buffers().mesh(STATIC.get(), m, f.light());
        boolean flying = be.phase == PinballBlockEntity.FLYING;
        // 끝난 뒤에도 마지막 판의 결과를 잠깐 보여 준다
        PinballSim.Run run = flying || f.time() - be.settledAt < 60 ? be.run() : null;
        double at = flying ? (f.time() - be.launchAt) * PinballSim.SAMPLES : run != null ? run.end() : 0;
        if (flying) PinballClient.sounds(be, at);
        m.pushPose();
        tilt(m);
        f.buffers().mesh(RAILS.get(), m, f.light());
        f.buffers().mesh(BOARD.get(), m, LIT);
        if (f.dist() < 32) field(be, f, run, at, flying);
        glass(f);
        m.popPose();
        if (f.dist() < 32) {
            screen(be, f, run, at, flying);
            front(be, f);
        }
    }

    private void field(PinballBlockEntity be, Frame f, PinballSim.Run run, double at, boolean flying) {
        PoseStack m = f.m();
        VertexConsumer vc = f.solid();
        int lanes = 0, targets = 0, first = -1;
        double[] flash = new double[3], flip = new double[2], sling = new double[2];
        java.util.Arrays.fill(flash, 99);
        java.util.Arrays.fill(flip, 99);
        java.util.Arrays.fill(sling, 99);
        List<PinballSim.Hit> hits = run == null ? List.of() : run.hits();
        for (PinballSim.Hit h : hits) {
            if (h.at() > at) break;
            double age = (at - h.at()) / PinballSim.SAMPLES;
            switch (h.kind()) {
                case PinballSim.LANE_HIT, PinballSim.SKILL -> {
                    lanes |= 1 << h.id();
                    first = Math.max(first, h.id());
                }
                case PinballSim.ALL_LANES -> lanes = 0;
                case PinballSim.TARGET -> targets |= 1 << h.id();
                case PinballSim.ALL_TARGETS -> targets = 0;
                case PinballSim.BUMPER -> flash[h.id()] = age;
                case PinballSim.SLING -> sling[h.id()] = age;
                case PinballSim.FLIP, PinballSim.MISS -> flip[h.id()] = age;
                default -> {
                }
            }
        }
        // 네 길의 숫자 2·0·2·7 (지나면 켜지고, 노릴 길은 깜박인다)
        for (int k = 0; k < 4; k++) {
            double x = PinballSim.CX + (k - 1.5) * PinballSim.LANE_W;
            boolean aim = be.phase != PinballBlockEntity.IDLE && first < 0 && k == be.lit, on = (lanes >> k & 1) != 0 || aim && (int) (f.time() / 4) % 2 == 0;
            BlackjackRenderer.box(vc, m, x - 0.036, 0.0008, -1.150, x + 0.036, 0.0022, -1.092, on ? aim ? 0xFFFF9A3C : GOLD : 0xFF1B2A4C, on ? FULL_BRIGHT : LIT);
            flat(f, Component.literal("2027".substring(k, k + 1)).withStyle(ChatFormatting.BOLD), x, 0.0032, -1.121, 0, 0.0056f, on ? 0xFF2A1A10 : 0xFF6F86B4, 0.07);
        }
        for (PinballSim.Wall w : PinballSim.WALLS) if (w.kind() == PinballSim.TARGET) {
            boolean on = (targets >> w.id() & 1) != 0;
            double in = w.x0() < 0 ? -1 : 1;
            BlackjackRenderer.box(vc, m, w.x0() - 0.006, 0, -w.v1(), w.x0() + 0.006, H - 0.004, -w.v0(), on ? 0xFFFFD54F : 0xFF3E8E7E, on ? FULL_BRIGHT : LIT);
            BlackjackRenderer.box(vc, m, w.x0() - in * 0.030 - 0.007, 0.0008, -w.v1() + 0.018, w.x0() - in * 0.030 + 0.007, 0.002, -w.v0() - 0.018, on ? 0xFFFFD54F : 0xFF2B4468, on ? FULL_BRIGHT : LIT);
        }
        for (int i = 0; i < 3; i++) if (flash[i] < 5) {
            PinballSim.Post q = PinballSim.POSTS.get(i);
            disc(vc, m, q.x(), q.v(), q.r() * 1.02, 0.036, 0.060, q.r() / 6, BlackjackRenderer.mix(0xFFFFFFFF, PinballTable.BUMPER[i], flash[i] / 5), FULL_BRIGHT);
            int a = (int) (110 * (1 - flash[i] / 5));
            double r = q.r() * (1.2 + 0.18 * flash[i]);
            disc(f.buffers().getBuffer(RenderTypes.entityTranslucentEmissive(WHITE)), m, q.x(), q.v(), r, 0.004, 0.0045, r / 8, a << 24 | PinballTable.BUMPER[i] & 0xFFFFFF, FULL_BRIGHT);
        }
        for (int s = 0; s < 2; s++) if (sling[s] < 3) {
            double x = PinballSim.CX + (s == 0 ? -1 : 1) * 0.168;
            BlackjackRenderer.box(vc, m, x - 0.012, H - 0.008, -0.43, x + 0.012, H + 0.003, -0.40, 0xFFFFF0B8, FULL_BRIGHT);
        }
        // 플리퍼: 친 뒤 두 틱 동안 올라가 있다가 내려온다
        for (int s = 0; s < 2; s++) {
            double e = flip[s], up = e < 0.8 ? e / 0.8 : e < 3 ? 1 : e < 5 ? 1 - (e - 3) / 2 : 0, dir = s == 0 ? 1 : -1;
            double a = PinballSim.REST + (PinballSim.UP - PinballSim.REST) * up;
            m.pushPose();
            m.translate(PinballSim.CX - dir * PinballSim.PIVOT, 0, -PinballSim.PIVOT_V);
            m.rotate(Axis.YP.rotation((float) (dir * a)));
            double len = PinballSim.FLIP_LEN;
            for (int k = 0; k < 4; k++) {
                double w = 0.017 - k * 0.0025, x0 = dir * (k == 0 ? -0.014 : len * k / 4), x1 = dir * len * (k + 1) / 4;
                BlackjackRenderer.box(vc, m, Math.min(x0, x1), 0.006, -w, Math.max(x0, x1), 0.038, w, RED, LIT);
                BlackjackRenderer.box(vc, m, Math.min(x0, x1), 0.038, -w + 0.005, Math.max(x0, x1), 0.041, w - 0.005, RUBBER, LIT);
            }
            m.popPose();
        }
        // 손잡이와 공
        double pull = be.phase == PinballBlockEntity.CHARGE ? PinballBlockEntity.power(f.time() - be.chargeAt) : 0, lx = (PinballSim.LANE + PinballSim.HALF) / 2;
        double rest = 0.16 - PinballSim.BALL, head = rest - pull * 0.075;
        BlackjackRenderer.box(vc, m, lx - 0.022, 0.004, -head, lx + 0.022, 0.040, -head + 0.014, STEEL, LIT);
        BlackjackRenderer.box(vc, m, lx - 0.007, 0.014, -head + 0.014, lx + 0.007, 0.028, 0.028, 0xFF8A949E, LIT);
        if (be.phase == PinballBlockEntity.CHARGE) {
            // 세기 눈금: 쏘는 길 옆 벽에 차오른다
            for (int k = 0; k < 16; k++) {
                boolean on = k < pull * 16 + 0.5;
                double v = 0.24 + k * 0.05;
                BlackjackRenderer.box(vc, m, lx - 0.024, 0.001, -v - 0.034, lx + 0.024, 0.003, -v, on ? BlackjackRenderer.mix(0xFF4FC96B, 0xFFFF5A3C, k / 15.0) : 0xFF1B2A4C, on ? FULL_BRIGHT : LIT);
            }
        }
        double x = lx, v = 0.16 - pull * 0.075;
        if (flying && at > 0) {
            int i = Math.min(run.end(), (int) at), j = Math.min(run.end(), i + 1);
            double u = Mth.clamp(at - i, 0, 1);
            x = Mth.lerp(u, run.x()[i], run.x()[j]);
            v = Mth.lerp(u, run.v()[i], run.v()[j]);
        }
        ball(vc, m, x, v);
        if (flying && at > 1) {
            // 지나온 자리의 옅은 빛: 빠른 공을 눈으로 따라가기 쉽게
            VertexConsumer glow = f.buffers().getBuffer(RenderTypes.entityTranslucentEmissive(WHITE));
            for (int k = 1; k <= 9; k++) {
                int i = (int) at - k;
                if (i < 0) break;
                double r = PinballSim.BALL * (1 - k * 0.08), y = 0.004 + (10 - k) * 0.0003;
                disc(glow, m, run.x()[i], run.v()[i], r, y, y + 0.0002, r / 3, (int) (90 * (1 - k / 10.0)) << 24 | 0xBFE6FF, FULL_BRIGHT);
            }
        }
        // 맞힌 자리에 떠오르는 배수
        for (int i = hits.size() - 1; i >= 0; i--) {
            PinballSim.Hit h = hits.get(i);
            double age = (at - h.at()) / PinballSim.SAMPLES;
            if (age < 0) continue;
            if (age > 34) break;
            int add = h.cents() - (i == 0 ? 0 : hits.get(i - 1).cents());
            boolean big = add >= 100;
            if (add <= 0 || age > (big ? 34 : 13)) continue;
            int a = (int) (255 * Math.min(1, ((big ? 34 : 13) - age) / 5));
            Component t = big ? Component.translatable(K + (h.kind() == PinballSim.JACKPOT ? "jackpot" : h.kind() == PinballSim.ALL_LANES ? "lanes" : "targets")).append(" +" + CrashRules.format(add)) : Component.literal("+" + CrashRules.format(add));
            double px = big ? PinballSim.CX : Mth.clamp(run.x()[h.at()], -0.3, 0.22), pv = big ? 0.56 : run.v()[h.at()] + 0.06 + age * 0.004;
            flat(f, t.copy().withStyle(ChatFormatting.BOLD), px, 0.075 + age * 0.0004, -pv, 0, big ? 0.0105f : 0.0050f, a << 24 | (big ? 0xFFE066 : 0xFFFFFF), 0.6);
        }
    }

    private static void ball(VertexConsumer vc, PoseStack m, double x, double v) {
        double r = PinballSim.BALL, a = r * 0.62, b = r * 0.86, y = r + 0.001, z = -v;
        BlackjackRenderer.box(vc, m, x - r, y - a, z - a, x + r, y + a, z + a, STEEL, FULL_BRIGHT);
        BlackjackRenderer.box(vc, m, x - a, y - a, z - r, x + a, y + a, z + r, STEEL, FULL_BRIGHT);
        BlackjackRenderer.box(vc, m, x - a, y - r, z - a, x + a, y + r, z + a, 0xFFF6FAFF, FULL_BRIGHT);
        BlackjackRenderer.box(vc, m, x - b, y - a * 0.7, z - b, x + b, y + a * 0.7, z + b, 0xFFB4BEC8, FULL_BRIGHT);
        BlackjackRenderer.box(vc, m, x - a * 0.75, y + r, z - a * 0.75, x - a * 0.1, y + r + 0.0015, z - a * 0.1, 0xFFFFFFFF, FULL_BRIGHT);
    }

    /** 뒤 상자: 이름, 지금 배수와 돌려받을 칩, 쉴 때는 판돈과 이 기계의 최고 기록. */
    private void screen(PinballBlockEntity be, Frame f, PinballSim.Run run, double at, boolean flying) {
        double z = PinballTable.BOX_Z + 0.012, y1 = PinballTable.SCREEN_Y1;
        upright(f, Component.translatable("casino.newyearcountdown.name.pinball").withStyle(ChatFormatting.BOLD), 0, PinballTable.BOX_Y1 - 0.13, z, 0.0165f, GOLD, 0, 0.7);
        if (run == null) {
            boolean mine = be.phase == PinballBlockEntity.CHARGE;
            upright(f, mine ? Component.literal(be.userName) : Component.translatable(K + "idle", CasinoChips.format(be.bet())).withStyle(ChatFormatting.BOLD), 0, y1 - 0.17, z, 0.018f, mine ? 0xFFFFFFFF : GOLD, 0, 0.72);
            if (be.best > 0) upright(f, Component.translatable(K + "best", CrashRules.format(be.best), be.bestName), 0, y1 - 0.44, z, 0.0085f, 0xFF9FB0C2, 0, 0.72);
            return;
        }
        int cents = 0;
        double age = 99;
        for (PinballSim.Hit h : run.hits()) {
            if (h.at() > at) break;
            if (h.cents() > cents) age = (at - h.at()) / PinballSim.SAMPLES;
            cents = h.cents();
        }
        boolean blink = !flying && (int) (f.time() / 5) % 2 == 0;
        int color = blink ? 0xFFFFFFFF : BlackjackRenderer.mix(0xFFFFFFFF, cents >= 1000 ? 0xFFFF7AD9 : cents >= 100 ? 0xFFFFD54F : 0xFF7FD4F0, Math.min(1, age / 6));
        float s = 0.036f * (1 + 0.10f * (float) Math.max(0, 1 - age / 5));
        upright(f, Component.translatable(K + "times", CrashRules.format(cents)).withStyle(ChatFormatting.BOLD), 0, y1 - 0.09, z, s, color, 0, 0.74);
        upright(f, Component.translatable(K + "back", CasinoChips.format(CrashRules.returned(be.stake > 0 ? be.stake : be.bet(), cents))), 0, y1 - 0.47, z, 0.012f, 0xFFFFE9A8, 0, 0.72);
    }

    /** 앞면: − 판돈 + 단추와 발사 손잡이. */
    private void front(PinballBlockEntity be, Frame f) {
        double z = PinballTable.FRONT, y0 = PinballTable.BTN_Y0, y1 = PinballTable.BTN_Y1;
        TableHover<PinballBlockEntity> h = TableHover.of(Casino.PINBALL);
        int hot = h != null && h.be() == be ? PinballTable.zone(h.at().x, h.at().y, h.at().z) : -1;
        VertexConsumer vc = f.solid();
        for (int k = 0; k < 2; k++) {
            double x = k == 0 ? PinballTable.MINUS_X : PinballTable.PLUS_X, w = PinballTable.BTN_HW;
            boolean off = be.phase != PinballBlockEntity.IDLE || (k == 0 ? be.betLevel == 0 : be.betLevel == PinballBlockEntity.BETS.length - 1), on = hot == (k == 0 ? PinballTable.MINUS : PinballTable.PLUS) && !off;
            BlackjackRenderer.box(vc, f.m(), x - w, y0, z + 0.010, x + w, y1, z + 0.024, off ? 0xFF4A5560 : on ? 0xFFFFDE93 : GOLD, off ? f.light() : LIT);
            upright(f, Component.literal(k == 0 ? "−" : "+").withStyle(ChatFormatting.BOLD), x, y1 - 0.016, z + 0.025, 0.011f, 0xFF2A1A10, 0, 0.1);
        }
        upright(f, Component.literal(CasinoChips.format(be.bet())).withStyle(ChatFormatting.BOLD), -0.12, y1 - 0.022, z + 0.0135, 0.010f, 0xFFFFE9A8, 0, 0.25);
        double pull = be.phase == PinballBlockEntity.CHARGE ? PinballBlockEntity.power(f.time() - be.chargeAt) : 0, x = PinballTable.PLUNGER_X, e = z + 0.055 + pull * 0.075;
        BlackjackRenderer.box(vc, f.m(), x - 0.010, 0.670, z + 0.02, x + 0.010, 0.690, e, 0xFF8A949E, f.light());
        BlackjackRenderer.box(vc, f.m(), x - 0.032, 0.648, e, x + 0.032, 0.712, e + 0.030, RED, f.light());
        BlackjackRenderer.box(vc, f.m(), x - 0.020, 0.660, e + 0.030, x + 0.020, 0.700, e + 0.036, 0xFFEF5A66, f.light());
    }

    private static void glass(Frame f) {
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityTranslucentEmissive(WHITE));
        PoseStack.Pose e = f.m().last();
        float h = (float) PinballTable.GLASS_H, z1 = 0.03f, z0 = -PinballSim.TOP;
        PusherRenderer.quad(vc, e, -0.397f, h, z1, 0.397f, h, z1, 0.397f, h, z0, -0.397f, h, z0, 0x08D6ECFF);
        for (int k = 0; k < 2; k++) {
            float x = -0.36f + k * 0.12f, t = k == 0 ? 0.06f : 0.02f;
            PusherRenderer.quad(vc, e, x, h + 0.001f, z1, x + t, h + 0.001f, z1, x + t + 0.34f, h + 0.001f, z0, x + 0.34f, h + 0.001f, z0, 0x0CFFFFFF);
        }
    }
}
