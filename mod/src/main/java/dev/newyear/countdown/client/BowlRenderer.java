package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.casino.BowlBlockEntity;
import dev.newyear.countdown.casino.BowlRules;
import dev.newyear.countdown.casino.BowlSim;
import dev.newyear.countdown.casino.BowlTable;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoStyle;
import dev.newyear.countdown.casino.MatchTableEntity;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import org.joml.Quaternionf;

/** 볼링 렌더러: 레인, 핀 열 개와 공, 쓸어 내고 다시 세우는 기계, 핀 위의 화면, 단추, 조준선. */
public class BowlRenderer extends CasinoTableRenderer<BowlBlockEntity> {
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, BowlTable.PARTS)));
    private static final Supplier<GeoBuffers.Mesh> PIN = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(BowlRenderer::pinShape));
    private static final Supplier<GeoBuffers.Mesh> SWEEP = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(BowlRenderer::sweepShape));
    private static final Supplier<GeoBuffers.Mesh> PLATE = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(BowlRenderer::plateShape));
    private static final GeoBuffers.Mesh[] BALL = new GeoBuffers.Mesh[4];
    /** 자리마다 공의 색 (바탕, 무늬). 점수판의 이름 옆에도 쓴다. */
    static final int[][] COLOR = {{0xFFC22A38, 0xFFF08A7A}, {0xFF2566C4, 0xFF8CC4F2}, {0xFF1F9159, 0xFF9BE3B0}, {0xFF7C42B8, 0xFFD0A6F0}};
    private static final int LIT = 0xE000E0, GOLD = 0xFFE8C46A;
    private static final String K = "casino.newyearcountdown.bowl.", M = "casino.newyearcountdown.match.";
    /** 기계가 핀을 쓸기 시작하는 자리, 핀을 들어 올리는 높이. */
    private static final double BAR = BowlSim.HEAD + 0.42, LIFT = 0.95;

    public BowlRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        parts(new BellModel.Painter(buffers, m, FULL_BRIGHT, argb), BowlTable.PARTS);
    }

    @Override
    boolean inView(BowlBlockEntity be, CameraRenderState camera) {
        return GeoBuffers.inView(camera, be.getBlockPos().relative(be.facing().getOpposite(), 6), 8);
    }

    // ------------------------------------------------------------------ 모양

    /** 진짜 핀의 옆모습 {바닥에서 높이, 반지름}. */
    private static final double[][] PROFILE = {{0, 0.0258}, {0.008, 0.0290}, {0.019, 0.0359}, {0.057, 0.0497}, {0.086, 0.0578}, {0.114, 0.0605}, {0.149, 0.0565}, {0.184, 0.0450}, {0.219, 0.0325}, {0.232, 0.0275},
            {0.241, 0.0250}, {0.254, 0.0229}, {0.264, 0.0229}, {0.274, 0.0236}, {0.298, 0.0278}, {0.325, 0.0318}, {0.345, 0.0322}, {0.362, 0.0275}, {0.374, 0.0175}, {0.381, 0}};

    private static void pinShape(BellModel.Painter p) {
        p.use(WHITE, 0xFFFFFFFF);
        VertexConsumer vc = p.buffer();
        PoseStack.Pose e = p.m.last();
        int cols = 14;
        for (int i = 0; i + 1 < PROFILE.length; i++) {
            double[] a = PROFILE[i], b = PROFILE[i + 1];
            boolean stripe = a[0] == 0.232 || a[0] == 0.264;
            for (int j = 0; j < cols; j++) {
                double u = Math.PI * 2 * j / cols, w = Math.PI * 2 * (j + 1) / cols, c = (u + w) / 2, slope = (a[1] - b[1]) / (b[0] - a[0]), l = Math.sqrt(1 + slope * slope);
                float nx = (float) (Math.cos(c) / l), ny = (float) (slope / l), nz = (float) (Math.sin(c) / l);
                double[][] q = {{a[0], a[1], w}, {b[0], b[1], w}, {b[0], b[1], u}, {a[0], a[1], u}};
                for (double[] v : q) vertex(vc, e, v[1] * Math.cos(v[2]), v[0] - BowlSim.COM, v[1] * Math.sin(v[2]), stripe ? 0xFFD32F3C : 0xFFF9F6EE, p.light, nx, ny, nz);
            }
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose e, double x, double y, double z, int color, int light, float nx, float ny, float nz) {
        vc.addVertex(e, (float) x, (float) y, (float) z).setColor(color).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, nx, ny, nz);
    }

    static GeoBuffers.Mesh ball(int n) {
        if (BALL[n] == null) BALL[n] = GeoBuffers.Mesh.bake(p -> ballShape(p, COLOR[n]));
        return BALL[n];
    }

    /** 공: 물결무늬와 손가락 구멍 셋이 있어 구르는 것이 보인다. */
    private static void ballShape(BellModel.Painter p, int[] color) {
        p.use(WHITE, 0xFFFFFFFF);
        VertexConsumer vc = p.buffer();
        PoseStack.Pose e = p.m.last();
        int rows = 16, cols = 26;
        double r = BowlSim.R;
        for (int i = 0; i < rows; i++) for (int j = 0; j < cols; j++) {
            double la = Math.PI * (i + 0.5) / rows, lo = Math.PI * 2 * (j + 0.5) / cols;
            double nx = Math.sin(la) * Math.cos(lo), ny = Math.cos(la), nz = Math.sin(la) * Math.sin(lo);
            double wave = Math.sin(nx * 4.1 + Math.sin(nz * 3.3 + ny * 2) * 1.7) + Math.sin(ny * 5.2 + nz * 3.7 + Math.sin(nx * 4) * 1.3);
            int c = BlackjackRenderer.mix(color[0], color[1], wave > 1.05 ? 0.75 : wave > 0.55 ? 0.30 : 0);
            for (int k = 3; k >= 0; k--) {
                double a = Math.PI * (i + (k == 1 || k == 2 ? 1 : 0)) / rows, b = Math.PI * 2 * (j + (k >= 2 ? 1 : 0)) / cols;
                vertex(vc, e, Math.sin(a) * Math.cos(b) * r, Math.cos(a) * r, Math.sin(a) * Math.sin(b) * r, c, p.light, (float) nx, (float) ny, (float) nz);
            }
        }
        double[][] holes = {{0.17, 0.95, -0.16, 0.0125}, {-0.17, 0.95, -0.16, 0.0125}, {0, 0.93, 0.34, 0.0155}};
        for (double[] h : holes) {
            double l = Math.sqrt(h[0] * h[0] + h[1] * h[1] + h[2] * h[2]), nx = h[0] / l, ny = h[1] / l, nz = h[2] / l, tl = Math.sqrt(nx * nx + ny * ny), tx = ny / tl, ty = -nx / tl;
            double bx = ny * 0 - nz * ty, by = nz * tx, bz = nx * ty - ny * tx, d = r * 1.004;
            for (int s = 0; s < 8; s += 2) {
                for (int k = 3; k >= 0; k--) {
                    double a = Math.PI * 2 * (s + (k == 0 ? 0 : k - 1)) / 8, o = k == 0 ? 0 : h[3], c = Math.cos(a) * o, q = Math.sin(a) * o;
                    vertex(vc, e, nx * d + tx * c + bx * q, ny * d + ty * c + by * q, nz * d + bz * q, 0xFF12141A, p.light, (float) nx, (float) ny, (float) nz);
                }
            }
        }
    }

    /** 핀을 쓸어 내는 막대 (바닥 가운데가 원점, 앞이 +z). */
    private static void sweepShape(BellModel.Painter p) {
        p.use(WHITE, 0xFFFFFFFF);
        double w = BowlSim.WALL - 0.02;
        VertexConsumer vc = p.buffer();
        BlackjackRenderer.box(vc, p.m, -w, 0.012, -0.02, w, 0.17, 0.02, 0xFF25303D, p.light);
        BlackjackRenderer.box(vc, p.m, -w, 0.17, -0.024, w, 0.185, 0.024, GOLD, p.light);
        for (int i = -4; i <= 4; i++) {
            double x = i * 0.15;
            BlackjackRenderer.box(vc, p.m, x - 0.006, 0.05, 0.02, x + 0.006, 0.135, 0.0215, 0xFFBFE6F7, p.light);
            BlackjackRenderer.box(vc, p.m, x - 0.036, 0.087, 0.02, x + 0.036, 0.098, 0.0215, 0xFFBFE6F7, p.light);
        }
        for (int s = -1; s <= 1; s += 2) BlackjackRenderer.box(vc, p.m, s < 0 ? -w : w - 0.03, 0.185, -0.012, s < 0 ? -w + 0.03 : w, 1.25, 0.012, 0xFF8A949E, p.light);
    }

    /** 핀을 쥐고 내리는 판 (아랫면이 원점, 핀 자리의 가운데). */
    private static void plateShape(BellModel.Painter p) {
        p.use(WHITE, 0xFFFFFFFF);
        VertexConsumer vc = p.buffer();
        BlackjackRenderer.box(vc, p.m, -0.62, 0.03, BowlSim.DECK_END + 0.02, 0.62, 0.09, BowlSim.HEAD + 0.12, 0xFF2B3644, p.light);
        BlackjackRenderer.box(vc, p.m, -0.62, 0.03, BowlSim.HEAD + 0.12, 0.62, 0.09, BowlSim.HEAD + 0.126, GOLD, p.light);
        for (double[] s : BowlSim.SPOT) BlackjackRenderer.box(vc, p.m, s[0] - 0.045, 0, s[1] - 0.045, s[0] + 0.045, 0.03, s[1] + 0.045, 0xFF8A949E, p.light);
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    void draw(BowlBlockEntity be, Frame f) {
        f.buffers().mesh(STATIC.get(), f.m(), f.light());
        BowlPose.View v = BowlPose.view(be);
        double t = BowlPose.rollTime(be, f.time());
        BowlSim sim = be.run();
        if (sim != null) {
            sim.advance(Math.max(0, t));
            if (be.phase == BowlBlockEntity.ROLL) BowlClient.sounds(be, sim, t, BowlPose.landing(v));
        }
        neon(be, f);
        if (be.playing() && f.dist() < 32) oil(be, f);
        if (f.dist() < 48) pins(be, f, sim);
        balls(be, f, v, sim, t);
        if (f.dist() > 40) return;
        screen(be, f);
        if (BowlSession.aiming(be) && !BowlSession.running()) guide(be, f);
        TableHover<BowlBlockEntity> h = TableHover.of(Casino.BOWL);
        panel(be, f, BowlTable.BUTTON, BowlTable.ROW, BowlTable.PANEL_X, BowlTable.PANEL_Z - 0.008, h != null && h.be() == be ? BowlTable.zone(h.at().x, h.at().y, h.at().z) : 0, Component.translatable(K + "mode." + be.mode));
    }

    /** 레인 양쪽의 빛 띠: 평소에는 얼음빛이 천천히 흐르고, 스트라이크면 금빛으로 달린다. */
    private void neon(BowlBlockEntity be, Frame f) {
        double y = 0.2605;
        double since = f.time() - be.clearAt;
        boolean party = be.phase == BowlBlockEntity.CLEAR && since < 44 && (be.knocked == BowlRules.PINS || be.spare);
        int n = f.dist() > 24 ? 6 : 14;
        double z0 = BowlTable.FOUL - 0.03, z1 = BowlTable.MASK_Z, step = (z1 - z0) / n;
        for (double[] s : BowlTable.NEON) for (int i = 0; i < n; i++) {
            double w = party ? 0.5 + 0.5 * Math.sin(i * 0.9 - since * 0.9) : 0.5 + 0.5 * Math.sin(i * 0.45 + f.time() / 18);
            int c = party ? BlackjackRenderer.mix(0xFFFF9E2C, 0xFFFFF0B0, w) : BlackjackRenderer.mix(0xFF2C86C8, 0xFF9FE4FF, w);
            BlackjackRenderer.box(f.solid(), f.m(), s[0], y, z0 + step * (i + 1), s[1], y + 0.012, z0 + step * i, c, FULL_BRIGHT);
        }
    }

    // ------------------------------------------------------------------ 핀

    private void pins(BowlBlockEntity be, Frame f, BowlSim sim) {
        PoseStack m = f.m();
        if (be.phase != BowlBlockEntity.ROLL && be.phase != BowlBlockEntity.CLEAR || sim == null) {
            for (int i = 0; i < BowlRules.PINS; i++) if ((be.pins >> i & 1) != 0) pin(f, be.px[i], BowlSim.COM, be.pz[i], null);
            return;
        }
        double t = be.phase == BowlBlockEntity.CLEAR ? f.time() - be.clearAt : 0;
        // 남은 핀을 들었다 놓는지, 열 개를 새로 내려놓는지
        int stay = sim.standing();
        boolean keep = be.phase == BowlBlockEntity.CLEAR && stay != 0 && stay == be.pins;
        double bar = BAR + (BowlSim.DECK_END - 0.10 - BAR) * MatchTables.smooth((t - 9) / 13) * (1 - MatchTables.smooth((t - 23) / 10));
        double pushed = t > 22 ? BowlSim.DECK_END - 0.10 : bar;
        double down = MatchTables.smooth(t / 8) * (1 - MatchTables.smooth((t - 33) / 7)), up = MatchTables.smooth(t / 8) * (1 - MatchTables.smooth((t - 38) / 16));
        for (int i = 0; i < BowlRules.PINS; i++) {
            int b = i + 1;
            if (!sim.on[b]) continue;
            if (keep && (stay >> i & 1) != 0) {
                pin(f, sim.x[b], BowlSim.COM + LIFT * up, sim.z[b], null);
                continue;
            }
            double y = sim.y[b], z = sim.z[b];
            if (t > 0) {
                if (t > 30 || z < BowlSim.DECK_END && t > 16) continue;
                if (t > 8 && z > pushed - 0.08) z = pushed - 0.08;
                if (z < BowlSim.DECK_END && sim.z[b] > BowlSim.DECK_END) y -= Math.min(0.4, (BowlSim.DECK_END - z) * 3);
            }
            pin(f, sim.x[b], y, z, sim.q[b]);
        }
        if (be.phase != BowlBlockEntity.CLEAR) return;
        if (!keep && t > 36) for (int i = 0; i < BowlRules.PINS; i++) if ((be.pins >> i & 1) != 0) pin(f, be.px[i], BowlSim.COM + LIFT * up, be.pz[i], null);
        if (keep || t > 36) {
            double plate = t < 8 || t > 54 ? 1.2 - 1.2 * (t < 8 ? MatchTables.smooth(t / 5) : 1 - MatchTables.smooth((t - 54) / 8)) : 0;
            m.pushPose();
            m.translate(0, BowlTable.LANE_Y + BowlSim.PIN_H - 0.03 + (t < 8 ? 0 : LIFT * up) + plate, BowlTable.FOUL);
            f.buffers().mesh(PLATE.get(), m, LIT);
            m.popPose();
        }
        if (down > 0.01) {
            m.pushPose();
            m.translate(0, BowlTable.LANE_Y + (1 - down) * 1.10, BowlTable.FOUL + bar);
            f.buffers().mesh(SWEEP.get(), m, LIT);
            m.popPose();
        }
    }

    private void pin(Frame f, double x, double y, double z, double[] q) {
        PoseStack m = f.m();
        // 그림자: 레인 위에 있을 때만
        if (f.dist() < 24 && y > 0 && y < 0.5 && z > BowlSim.DECK_END && Math.abs(x) < BowlSim.HALF) shadow(f, x, z, 0.055, 0x48201008);
        m.pushPose();
        m.translate(x, BowlTable.LANE_Y + y, BowlTable.FOUL + z);
        if (q != null) m.rotate(new Quaternionf((float) q[0], (float) q[1], (float) q[2], (float) q[3]));
        f.buffers().mesh(PIN.get(), m, LIT);
        m.popPose();
    }

    private void shadow(Frame f, double x, double z, double r, int color) {
        VertexConsumer vc = f.glow();
        float y = (float) BowlTable.LANE_Y + 0.0018f;
        double cz = BowlTable.FOUL + z;
        for (int i = 0; i < 12; i += 2) {
            double a = -Math.PI * 2 * i / 12, b = -Math.PI * 2 * (i + 1) / 12, c = -Math.PI * 2 * (i + 2) / 12;
            quad(vc, f.m().last(), (float) x, y, (float) cz, (float) (x + Math.cos(a) * r), y, (float) (cz + Math.sin(a) * r), (float) (x + Math.cos(b) * r), y, (float) (cz + Math.sin(b) * r),
                    (float) (x + Math.cos(c) * r), y, (float) (cz + Math.sin(c) * r), color);
        }
    }

    // ------------------------------------------------------------------ 공

    private void balls(BowlBlockEntity be, Frame f, BowlPose.View v, BowlSim sim, double t) {
        if (f.dist() > 40) return;
        boolean mine = be.phase == BowlBlockEntity.AIM && BowlSession.rolled(be) >= 0, rolling = mine || be.phase == BowlBlockEntity.ROLL;
        double since = be.phase == BowlBlockEntity.CLEAR ? f.time() - be.clearAt : 99;
        double[] held = BowlPose.held(be, v, f.time());
        for (int i = 0; i < 4; i++) {
            if (i == be.turn && (rolling || since < 12)) {
                double[] b = BowlPose.rolling(be);
                double[] q = sim == null ? null : sim.q[0];
                if (b[2] > BowlTable.FOUL + BowlSim.DECK_END && Math.abs(b[0]) < BowlSim.HALF) shadow(f, b[0], b[2] - BowlTable.FOUL, 0.085, 0x60201008);
                ball(f, i, b, q);
            } else if (i == v.who && held != null) ball(f, i, held, null);
            else {
                double[] r = BowlTable.rackBall(i);
                // 던진 공은 받침대 속에서 다시 올라온다
                if (i == be.turn && since < 46) {
                    if (since < 34) continue;
                    r[1] -= 0.24 * (1 - MatchTables.smooth((since - 34) / 10));
                }
                ball(f, i, r, null);
            }
        }
    }

    private void ball(Frame f, int n, double[] at, double[] q) {
        PoseStack m = f.m();
        m.pushPose();
        m.translate(at[0], at[1], at[2]);
        if (q != null) m.rotate(new Quaternionf((float) q[0], (float) q[1], (float) q[2], (float) q[3]));
        else m.rotate(Axis.XP.rotation(0.35f));
        f.buffers().mesh(ball(n), m, LIT);
        m.popPose();
    }

    // ------------------------------------------------------------------ 조준선

    /** 레인에 칠한 기름: 파울선부터 반들거리고, 끝에서 서서히 마른다. 여기를 지나야 공이 휜다. */
    private void oil(BowlBlockEntity be, Frame f) {
        double[] o = BowlSim.OIL[be.oil];
        VertexConsumer vc = f.glow();
        float y = (float) BowlTable.LANE_Y + 0.0016f, w = (float) BowlSim.HALF - 0.03f;
        int n = 8;
        for (int i = 0; i <= n; i++) {
            float z0 = (float) (BowlTable.FOUL + (i == 0 ? -0.05 : o[0] + (o[1] - o[0]) * (i - 1) / n)), z1 = (float) (BowlTable.FOUL + o[0] + (o[1] - o[0]) * i / n);
            quad(vc, f.m().last(), -w, y, z1, -w, y, z0, w, y, z0, w, y, z1, 0x78 * (n + 1 - i) / (n + 1) << 24 | 0x5FC4FF);
        }
    }

    /** 공이 갈 길: 레인의 화살표까지만 보여 준다. 그 뒤에 얼마나 휠지는 기름을 보고 읽어야 한다. */
    private void guide(BowlBlockEntity be, Frame f) {
        int n = 11;
        double to = -2.7;
        double[] x = BowlSim.path(be.aimX, be.aimSlope, be.aimSpin, be.oil, to, n);
        VertexConsumer vc = f.glow();
        float y = (float) BowlTable.LANE_Y + 0.004f;
        for (int i = 0; i < n; i++) {
            double k = (i + 0.5) / n, flow = 0.5 + 0.5 * Math.sin(i * 0.9 - f.time() * 0.35);
            if (Math.abs(x[i + 1]) > BowlSim.HALF) break;
            int a = (int) ((130 + 90 * flow) * (1 - k * k));
            double z0 = BowlTable.FOUL + to * i / n, z1 = BowlTable.FOUL + to * (i + 0.72) / n, x1 = x[i] + (x[i + 1] - x[i]) * 0.72, w = 0.016;
            quad(vc, f.m().last(), (float) (x1 - w), y, (float) z1, (float) (x[i] - w), y, (float) z0, (float) (x[i] + w), y, (float) z0, (float) (x1 + w), y, (float) z1, a << 24 | 0x2FA8E8);
        }
        // 공을 놓을 자리
        quad(vc, f.m().last(), (float) be.aimX - 0.10f, y, (float) BowlTable.FOUL - 0.03f, (float) be.aimX - 0.10f, y, (float) BowlTable.FOUL, (float) be.aimX + 0.10f, y, (float) BowlTable.FOUL,
                (float) be.aimX + 0.10f, y, (float) BowlTable.FOUL - 0.03f, 0xE0FFD54F);
    }

    // ------------------------------------------------------------------ 화면

    /** 이번 공의 결과를 알리는 글 (없으면 null). */
    static Component result(BowlBlockEntity be) {
        if (be.last == null) return null;
        if (be.knocked == BowlRules.PINS && be.last.pins() == BowlRules.ALL) {
            int s = BowlRules.streak(be.rolls[be.turn], be.count[be.turn], be.frames());
            return s <= 1 ? Component.translatable(K + "strike") : s == 2 ? Component.translatable(K + "double") : s == 3 ? Component.translatable(K + "turkey") : Component.translatable(K + "streak", s);
        }
        if (be.spare) return Component.translatable(K + "spare");
        return be.knocked == 0 ? Component.translatable(K + "miss") : Component.translatable(K + "pins", be.knocked);
    }

    static int resultColor(BowlBlockEntity be) {
        return be.knocked == BowlRules.PINS || be.spare ? 0xFFFFD54F : be.knocked == 0 ? 0xFFFF8A65 : 0xFFFFFFFF;
    }

    private void screen(BowlBlockEntity be, Frame f) {
        double z = BowlTable.MASK_Z + 0.026, top = BowlTable.SCREEN_Y1, l = -BowlTable.SCREEN_X + 0.08, r = BowlTable.SCREEN_X - 0.08, w = r - l;
        double since = f.time() - be.clearAt;
        if (be.phase == BowlBlockEntity.CLEAR && since < BowlSession.STAY + 8 && result(be) != null) {
            boolean big = be.knocked == BowlRules.PINS || be.spare;
            float pop = (float) (1 + 0.35 * Math.exp(-since / 2.5) * Math.cos(since * 0.9));
            if (big) for (int i = 0; i < 14; i++) {
                // 금빛 살이 퍼진다
                double a = Math.PI * 2 * i / 14 + since * 0.03, in = 0.30, out = 0.55 + 0.12 * Math.sin(since * 0.5 + i);
                double cx = 0, cy = (BowlTable.SCREEN_Y0 + top) / 2, c = Math.cos(a), s = Math.sin(a), q = 0.022;
                quad(f.glow(), f.m().last(), (float) (cx + c * in * 1.9 - s * q), (float) (cy + s * in + c * q), (float) z, (float) (cx + c * in * 1.9 + s * q), (float) (cy + s * in - c * q), (float) z,
                        (float) (cx + c * out * 1.9 + s * q), (float) (cy + s * out - c * q), (float) z, (float) (cx + c * out * 1.9 - s * q), (float) (cy + s * out + c * q), (float) z, 0x70FFC23C);
            }
            float s = (big ? 0.036f : 0.030f) * pop;
            upright(f, result(be).copy().withStyle(ChatFormatting.BOLD), 0, (BowlTable.SCREEN_Y0 + top) / 2 + 4.2 * s, z + 0.002, s, resultColor(be), 0, w * 1.02);
            return;
        }
        if (be.phase == MatchTableEntity.OPEN) {
            upright(f, Component.translatable("casino.newyearcountdown.name.bowl").withStyle(ChatFormatting.BOLD), 0, top - 0.12, z, 0.045f, GOLD, 0, w);
            if (be.seats.isEmpty()) {
                upright(f, Component.translatable(K + "idle"), 0, top - 0.72, z, 0.020f, 0xFFFFFFFF, 0, w);
                if (be.best[be.mode] > 0) upright(f, Component.translatable(K + "best", be.best[be.mode], be.bestName[be.mode]), 0, top - 1.10, z, 0.017f, 0xFF9FB0C2, 0, w);
            } else for (int i = 0; i < be.seats.size(); i++) seat(be, f, i, i % 2 == 0 ? l : 0.06, top - 0.70 - i / 2 * 0.30, z, 0.021f, 0xFFFFFFFF, w / 2 - 0.12);
            return;
        }
        boolean over = be.phase == MatchTableEntity.OVER;
        int n = be.seats.size();
        double h = Math.min(0.42, (top - BowlTable.SCREEN_Y0 - 0.34) / n);
        upright(f, over ? Component.translatable(K + "over") : Component.translatable(K + "frame", be.frame() + 1, be.frames()), l, top - 0.05, z, 0.0165f, GOLD, -1, w * 0.6);
        if (be.pot() > 0) upright(f, Component.translatable(M + "pot", dev.newyear.countdown.casino.CasinoChips.format(be.pot())), r, top - 0.05, z, 0.0165f, 0xFFFFE9A8, 1, w * 0.4);
        for (int i = 0; i < n; i++) {
            MatchTableEntity.Seat s = be.seats.get(i);
            boolean on = i == be.turn && !over;
            double y = top - 0.30 - i * h;
            float sc = (float) Math.min(0.026, h * 0.072);
            int color = s.out ? 0xFF55606C : over && s.won ? 0xFFFFD54F : on ? 0xFFFFE9A8 : 0xFFC9D2DA;
            if (on) BlackjackRenderer.box(f.solid(), f.m(), l - 0.04, y - sc * 9.6, z - 0.002, r + 0.04, y + sc * 1.8, z - 0.001, 0xFF2B3A4C, FULL_BRIGHT);
            seat(be, f, i, l, y, z, sc, color, w * 0.66);
            upright(f, Component.literal(String.valueOf(be.score(i))).withStyle(ChatFormatting.BOLD), r, y, z, sc, color, 1, w * 0.25);
        }
        if (over && n == 1 && be.best[be.mode] > 0) upright(f, Component.translatable(K + "best", be.best[be.mode], be.bestName[be.mode]), 0, BowlTable.SCREEN_Y0 + 0.40, z, 0.018f, 0xFFFFE9A8, 0, w);
        else if (over) for (MatchTableEntity.Seat s : be.seats) if (s.won && n < 4) upright(f, Component.translatable(M + "winner", s.name).withStyle(ChatFormatting.BOLD), 0, BowlTable.SCREEN_Y0 + 0.24, z, 0.020f, 0xFFFFD54F, 0, w);
    }

    /** 공 색 점과 이름. */
    private void seat(BowlBlockEntity be, Frame f, int i, double x, double y, double z, float s, int color, double room) {
        double d = s * 6;
        BlackjackRenderer.box(f.solid(), f.m(), x, y - s * 6.6, z, x + d, y - s * 0.6, z + 0.001, COLOR[i][0], FULL_BRIGHT);
        upright(f, Component.literal(be.seats.get(i).name), x + d + s * 3, y, z, s, color, -1, room - d - s * 3);
    }
}
