package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.CasinoStyle;
import dev.newyear.countdown.casino.MatchTableEntity;
import dev.newyear.countdown.casino.PoolBlockEntity;
import dev.newyear.countdown.casino.PoolRules;
import dev.newyear.countdown.casino.PoolSim;
import dev.newyear.countdown.casino.PoolTable;
import dev.newyear.countdown.casino.RouletteTable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** 포켓볼 렌더러: 당구대, 굴러가는 공 열여섯, 큐, 조준선, 난간의 단추, 상대하는 눈사람. */
public class PoolRenderer extends CasinoTableRenderer<PoolBlockEntity> {
    private static final Identifier BALLS = ModReg.id("textures/entity/casino/pool_balls.png");
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, PoolTable.PARTS)));
    private static final Supplier<GeoBuffers.Mesh> CUE = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(PoolRenderer::cueShape));
    private static final Supplier<GeoBuffers.Mesh> BODY = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> {
        List<RouletteTable.Part> l = new ArrayList<>();
        BlackjackTable.snowmanBody(l, 0, 0);
        parts(p, l);
    }));
    private static final Supplier<GeoBuffers.Mesh> HEAD = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, BlackjackTable.snowmanHead(0, 0))));
    private static final GeoBuffers.Mesh[] BALL = new GeoBuffers.Mesh[PoolSim.BALLS];
    /** 불빛 아래의 공과 천 (방이 어두워도 공은 또렷해야 한다). */
    private static final int LIT = 0xE000E0;
    private static final int GOLD = 0xFFE8C46A;
    private static final String K = "casino.newyearcountdown.pool.", M = "casino.newyearcountdown.match.";

    public PoolRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        parts(new BellModel.Painter(buffers, m, FULL_BRIGHT, argb), PoolTable.PARTS);
    }

    // ------------------------------------------------------------------ 모양

    /** 큐: 끝이 원점, 뒤가 +z. */
    private static void cueShape(BellModel.Painter p) {
        p.use(WHITE, 0xFFFFFFFF);
        double[][] seg = {{0, 0.010, 0.0065, 0xFF3F78B8}, {0.010, 0.032, 0.0068, 0xFFF4F1E6}, {0.032, 0.36, 0.0078, 0xFFE9CE9C}, {0.36, 0.70, 0.0094, 0xFFE2C28C},
                {0.70, 0.725, 0.0112, 0xFFE8C46A}, {0.725, 0.86, 0.0116, 0xFF6E1F2A}, {0.86, 0.875, 0.0122, 0xFFE8C46A}, {0.875, 1.12, 0.0126, 0xFF1B1E26}, {1.12, 1.135, 0.0132, 0xFFE8C46A},
                {1.135, 1.30, 0.0136, 0xFF6E1F2A}, {1.30, PoolPose.LENGTH, 0.0126, 0xFF14161C}};
        for (double[] s : seg) {
            double r = s[2], h = r * 0.62;
            // 여덟모로 보이게 상자 둘
            BlackjackRenderer.box(p.buffer(), p.m, -r, -h, s[0], r, h, s[1], (int) (long) s[3], p.light);
            BlackjackRenderer.box(p.buffer(), p.m, -h, -r, s[0], h, r, s[1], (int) (long) s[3], p.light);
        }
    }

    private static GeoBuffers.Mesh ball(int n) {
        if (BALL[n] == null) BALL[n] = GeoBuffers.Mesh.bake(p -> sphere(p, n));
        return BALL[n];
    }

    /** 공 하나: 그림(pool_balls.png)의 한 칸을 공 둘레에 감는다. 칸의 가운데가 +z 를 본다. */
    private static void sphere(BellModel.Painter p, int n) {
        p.use(BALLS, 0xFFFFFFFF);
        VertexConsumer vc = p.buffer();
        PoseStack.Pose e = p.m.last();
        int rows = 9, cols = 16;
        float u0 = (n % 4) / 4f, v0 = (n / 4) / 4f, r = (float) PoolSim.R;
        for (int i = 0; i < rows; i++) for (int j = 0; j < cols; j++) {
            float[][] q = new float[4][];
            for (int k = 0; k < 4; k++) {
                int ii = i + (k == 1 || k == 2 ? 1 : 0), jj = j + (k >= 2 ? 1 : 0);
                double la = Math.PI * ii / rows, lo = Math.PI * 2 * jj / cols - Math.PI;
                q[k] = new float[]{(float) (Math.sin(la) * Math.sin(lo)), (float) Math.cos(la), (float) (Math.sin(la) * Math.cos(lo)), u0 + 0.25f * jj / cols, v0 + 0.25f * ii / rows};
            }
            double la = Math.PI * (i + 0.5) / rows, lo = Math.PI * 2 * (j + 0.5) / cols - Math.PI;
            float nx = (float) (Math.sin(la) * Math.sin(lo)), ny = (float) Math.cos(la), nz = (float) (Math.sin(la) * Math.cos(lo));
            for (float[] v : q) vc.addVertex(e, v[0] * r, v[1] * r, v[2] * r).setColor(0xFFFFFFFF).setUv(v[3], v[4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(p.light).setNormal(e, nx, ny, nz);
        }
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    void draw(PoolBlockEntity be, Frame f) {
        PoseStack m = f.m();
        f.buffers().mesh(STATIC.get(), m, f.light());
        PoolPose.View view = PoolPose.view(be);
        if (f.dist() < 40) balls(be, f);
        if (view.snow != null) snowman(be, f, view);
        if (be.phase != MatchTableEntity.OPEN) for (int i = 0; i < be.seats.size(); i++) {
            if (be.seats.get(i).out || PoolSession.placing(be) && i == be.turn) continue;
            PoolPose.Cue c = PoolPose.cue(be, view, i, f.time());
            if (c != null) cue(f, c);
        }
        if (f.dist() > 24) return;
        if (PoolSession.aiming(be)) guide(be, f);
        if (PoolSession.placing(be)) hand(be, f);
        if (!PoolSession.at(be)) {
            buttons(be, f);
            sign(be, f);
        }
    }

    private void balls(PoolBlockEntity be, Frame f) {
        PoseStack m = f.m();
        boolean rolling = be.phase == PoolBlockEntity.ROLL;
        PoolSim.Run run = rolling ? be.run(true) : null;
        double at = rolling ? (f.time() - be.shotAt - PoolBlockEntity.STRIKE) * PoolSim.PER_TICK : 0;
        if (rolling) PoolClient.sounds(be, run, at);
        float[] turn = run != null && at > 0 ? run.turn(at) : be.turnNow;
        if (turn == null) turn = be.turnNow;
        for (int i = 0; i < PoolSim.BALLS; i++) {
            if (!be.on[i]) continue;
            double x = be.x[i], z = be.z[i], y = PoolSim.R;
            if (run != null && at > 0) {
                double sunk = run.sunkAt[i];
                if (sunk >= 0 && at >= sunk) {
                    // 구멍으로 떨어진다: 테 안쪽으로 미끄러지며 사라진다
                    double t = (at - sunk) / PoolSim.PER_TICK;
                    if (t > 4) continue;
                    double[] hole = PoolSim.POCKETS[run.sunkIn[i]];
                    double k = Math.min(1, t / 2.5);
                    x = run.px(i, sunk) + (hole[0] - run.px(i, sunk)) * k;
                    z = run.pz(i, sunk) + (hole[1] - run.pz(i, sunk)) * k;
                    y -= 0.012 * t * t;
                } else {
                    x = run.px(i, at);
                    z = run.pz(i, at);
                }
            }
            if (f.dist() < 14 && y > 0) disc(f, x + 0.004, z + 0.003, PoolSim.R * 0.92, 0.0007, 0x50061018);
            m.pushPose();
            m.translate(x, PoolTable.TOP + y, PoolTable.CZ + z);
            m.rotate(new Quaternionf(turn[i * 4], turn[i * 4 + 1], turn[i * 4 + 2], turn[i * 4 + 3]));
            f.buffers().mesh(ball(i), m, LIT);
            m.popPose();
        }
    }

    private static void cue(Frame f, PoolPose.Cue c) {
        PoseStack m = f.m();
        m.pushPose();
        m.translate(c.x(), c.y(), c.z());
        m.rotate(Axis.YP.rotation((float) Math.atan2(c.dx(), c.dz())));
        m.rotate(Axis.XP.rotation((float) -Math.asin(Math.max(-1, Math.min(1, c.dy())))));
        f.buffers().mesh(CUE.get(), m, Math.max(f.light(), 0xA000A0));
        m.popPose();
    }

    private void snowman(PoolBlockEntity be, Frame f, PoolPose.View v) {
        PoseStack m = f.m();
        double k = MatchTables.smooth(v.lean[1]), hop = Math.abs(Math.sin(v.hop)) * 0.12;
        double back = 0.10 * k;   // 숙일 때 배가 난간에 닿지 않게
        double sx = v.snow[0] - Math.sin(v.snowYaw) * back, sz = PoolTable.CZ + v.snow[1] - Math.cos(v.snowYaw) * back;
        m.pushPose();
        m.translate(sx, hop, sz);
        m.rotate(Axis.YP.rotation((float) v.snowYaw));
        m.rotate(Axis.XP.rotation((float) (0.34 * k)));
        f.buffers().mesh(BODY.get(), m, f.light());
        m.pushPose();
        m.translate(0, BlackjackTable.NECK_Y, 0);
        m.rotate(Axis.XP.rotation((float) (-0.12 * k)));
        m.translate(0, -BlackjackTable.NECK_Y, 0);
        f.buffers().mesh(HEAD.get(), m, f.light());
        m.popPose();
        m.popPose();
        // 나뭇가지 팔 둘: 어깨에서 큐까지
        PoolPose.Cue c = PoolPose.cue(be, v, 1, f.time());
        if (c == null) return;
        double sy = Math.sin(v.snowYaw), cy = Math.cos(v.snowYaw), lean = 0.34 * k, up = Math.cos(lean) * BlackjackTable.SHOULDER_Y + hop, fwd = Math.sin(lean) * BlackjackTable.SHOULDER_Y;
        for (int s = -1; s <= 1; s += 2) {
            Vec3 a = new Vec3(sx + sy * fwd + cy * s * BlackjackTable.SHOULDER_X, up, sz + cy * fwd - sy * s * BlackjackTable.SHOULDER_X), b;
            if (s < 0) b = c.at(0.42 * (1 - k) + 0.86 * k);
            else {
                Vec3 idle = new Vec3(sx + cy * 0.50 + sy * 0.16, 0.78 + hop + Math.sin(f.time() / 20) * 0.01, sz - sy * 0.50 + cy * 0.16), bridge = c.at(0.20).add(0, -0.012, 0);
                b = idle.lerp(bridge, k);
            }
            branch(f, a, b);
        }
    }

    private static void branch(Frame f, Vec3 a, Vec3 b) {
        PoseStack m = f.m();
        Vec3 d = b.subtract(a);
        double l = d.length();
        m.pushPose();
        m.translate(a.x, a.y, a.z);
        m.rotate(Axis.YP.rotation((float) Math.atan2(d.x, d.z)));
        m.rotate(Axis.XP.rotation((float) -Math.asin(d.y / l)));
        BlackjackRenderer.box(f.solid(), m, -0.014, -0.014, 0, 0.014, 0.014, l, 0xFF5A3B22, f.light());
        BlackjackRenderer.box(f.solid(), m, -0.030, -0.010, l * 0.72, -0.010, 0.010, l * 0.72 + 0.07, 0xFF5A3B22, f.light());
        BlackjackRenderer.box(f.solid(), m, -0.022, -0.022, l - 0.045, 0.022, 0.022, l + 0.012, 0xFF9C2430, f.light());   // 털장갑
        m.popPose();
    }

    // ------------------------------------------------------------------ 조준

    private static void line(Frame f, double x0, double z0, double x1, double z1, double w, double y, int color) {
        PoseStack m = f.m();
        double l = Math.hypot(x1 - x0, z1 - z0);
        if (l < 1e-4) return;
        m.pushPose();
        m.translate(x0, PoolTable.TOP + y, PoolTable.CZ + z0);
        m.rotate(Axis.YP.rotation((float) Math.atan2(x1 - x0, z1 - z0)));
        float h = (float) w, e = (float) l;
        quad(f.glow(), m.last(), -h, 0, 0, -h, 0, e, h, 0, e, h, 0, 0, color);
        m.popPose();
    }

    private static void ring(Frame f, double x, double z, double r, double w, double y, int color) {
        int n = 20;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n, b = Math.PI * 2 * (i + 1) / n;
            line(f, x + Math.cos(a) * r, z + Math.sin(a) * r, x + Math.cos(b) * r, z + Math.sin(b) * r, w, y, color);
        }
    }

    private static void disc(Frame f, double x, double z, double r, double y, int color) {
        PoseStack.Pose e = f.m().last();
        VertexConsumer vc = f.glow();
        float yy = (float) (PoolTable.TOP + y), cx = (float) x, cz = (float) (PoolTable.CZ + z);
        int n = 10;
        for (int i = 0; i < n; i += 2) {
            float[] p = new float[6];
            for (int k = 0; k < 3; k++) {
                double a = Math.PI * 2 * (i + k) / n;
                p[k * 2] = cx + (float) (Math.cos(a) * r);
                p[k * 2 + 1] = cz + (float) (Math.sin(a) * r);
            }
            quad(vc, e, cx, yy, cz, p[4], yy, p[5], p[2], yy, p[3], p[0], yy, p[1], color);
        }
    }

    /** 큐볼이 갈 길, 닿을 자리의 고리, 맞은 공이 갈 짧은 줄. 칠 수 없는 공이면 붉게. */
    private void guide(PoolBlockEntity be, Frame f) {
        for (int b = 1; b < PoolSim.BALLS; b++) if (be.on[b] && !be.breaking && PoolRules.legal(be.on, be.activeGroup(), b)) ring(f, be.x[b], be.z[b], PoolSim.R * 1.28, 0.0022, 0.0012, 0xA0FFE9A8);
        double x = be.x[0], z = be.z[0];
        PoolSim.Aim a = PoolSim.aim(be.x, be.z, be.on, be.aimX, be.aimZ);
        boolean bad = a.ball() > 0 && !be.breaking && !PoolRules.legal(be.on, be.activeGroup(), a.ball());
        int color = bad ? 0xFF6B5E : 0xFFFFFF;
        double sx = x + be.aimX * PoolSim.R * 1.25, sz = z + be.aimZ * PoolSim.R * 1.25;
        if ((a.x() - sx) * be.aimX + (a.z() - sz) * be.aimZ > 0) line(f, sx, sz, a.x(), a.z(), 0.0024, 0.0022, 0xB0000000 | color);
        ring(f, a.x(), a.z(), PoolSim.R * 0.95, 0.0022, 0.0024, 0xD0000000 | color);
        if (a.ball() <= 0) return;
        double bx = be.x[a.ball()], bz = be.z[a.ball()], len = 0.10 + 0.34 * a.full();
        line(f, bx + a.ox() * PoolSim.R, bz + a.oz() * PoolSim.R, bx + a.ox() * (PoolSim.R + len), bz + a.oz() * (PoolSim.R + len), 0.0026, 0.0026, bad ? 0xC0FF6B5E : 0xE0FFD54F);
        double off = 0.16 * (1 - a.full());
        if (off > 0.01) line(f, a.x(), a.z(), a.x() + a.cx() * off, a.z() + a.cz() * off, 0.0020, 0.0024, 0x80000000 | color);
    }

    /** 큐볼을 놓을 자리. */
    private void hand(PoolBlockEntity be, Frame f) {
        double p = 0.004 * Math.sin(f.time() / 3.0);
        ring(f, be.x[0], be.z[0], PoolSim.R * 1.55 + p, 0.003, 0.0022, 0xF07FE3A1);
        ring(f, be.x[0], be.z[0], PoolSim.R * 2.3 + p, 0.0018, 0.0022, 0x807FE3A1);
        if (be.breaking) quad(f.glow(), f.m().last(), (float) -PoolSim.HX, (float) PoolTable.TOP + 0.0009f, (float) (PoolTable.CZ - PoolSim.HZ), (float) -PoolSim.HX, (float) PoolTable.TOP + 0.0009f, (float) (PoolTable.CZ + PoolSim.HZ),
                (float) PoolSim.HEAD, (float) PoolTable.TOP + 0.0009f, (float) (PoolTable.CZ + PoolSim.HZ), (float) PoolSim.HEAD, (float) PoolTable.TOP + 0.0009f, (float) (PoolTable.CZ - PoolSim.HZ), 0x207FE3A1);
    }

    // ------------------------------------------------------------------ 난간의 단추와 떠 있는 글

    private void buttons(PoolBlockEntity be, Frame f) {
        Minecraft mc = Minecraft.getInstance();
        boolean playing = be.playing(), in = mc.player != null && be.seat(mc.player.getUUID()) != null;
        TableHover<PoolBlockEntity> h = TableHover.of(Casino.POOL);
        for (int s = -1; s <= 1; s += 2) {
            double yaw = s > 0 ? 0 : Math.PI, z = PoolTable.CZ + s * PoolTable.BTN_Z, y = PoolTable.RAIL_TOP;
            int hot = h != null && h.be() == be && (h.at().z - PoolTable.CZ) * s > 0 ? PoolTable.zone(h.at().x, h.at().y, h.at().z) : 0;
            for (int b = 1; b < PoolTable.BUTTON.length; b++) {
                if (playing && (b == PoolTable.MINUS || b == PoolTable.PLUS || b == PoolTable.START || b == PoolTable.JOIN && !in)) continue;
                boolean off = b == PoolTable.MINUS && be.stakeLevel == 0 || b == PoolTable.PLUS && be.stakeLevel == MatchTableEntity.STAKES.length - 1;
                Component t = switch (b) {
                    case PoolTable.MINUS -> Component.literal("−");
                    case PoolTable.PLUS -> Component.literal("+");
                    case PoolTable.JOIN -> Component.translatable(M + (playing ? "quit" : in ? "leave" : "join"));
                    case PoolTable.START -> Component.translatable(M + "start");
                    case PoolTable.TRAY -> Component.translatable(M + "chips");
                    default -> Component.translatable(M + "rules");
                };
                int color = switch (b) {
                    case PoolTable.JOIN -> playing ? 0xFF8C3A3A : in ? 0xFF5F7488 : 0xFF2F7FB0;
                    case PoolTable.START -> 0xFF3B9A57;
                    case PoolTable.TRAY, PoolTable.RULES -> 0xFF46586C;
                    default -> GOLD;
                };
                button(f, PoolTable.BUTTON[b][0] * s, y, z, yaw, PoolTable.BUTTON[b][1], PoolTable.BTN_D, t.copy().withStyle(ChatFormatting.BOLD), color, b == PoolTable.MINUS || b == PoolTable.PLUS ? 0xFF2A1A10 : 0xFFFFFFFF,
                        hot == b, off, b == (in ? PoolTable.START : PoolTable.JOIN) && !playing);
            }
            Component stake = playing ? be.pot() > 0 ? Component.translatable(M + "pot", CasinoChips.format(be.pot())) : null
                    : be.stake() == 0 ? Component.translatable(M + "free") : Component.translatable(M + "stake", CasinoChips.format(be.stake()));
            if (stake != null) flat(f, stake.copy().withStyle(ChatFormatting.BOLD), PoolTable.STAKE_X * s, y + 0.002, z, yaw, 0.0058f, 0xFFFFE9A8, 0.27);
        }
    }

    /** 자리 i 의 이름과 무리, 남은 공. */
    static MutableComponent side(PoolBlockEntity be, int i) {
        MatchTableEntity.Seat s = be.seats.get(i);
        MutableComponent t = s.snowman() ? Component.translatable(K + "snowman") : Component.literal(s.name);
        if (be.phase == MatchTableEntity.OPEN || i > 1) return t;
        int g = be.group[i];
        if (g == PoolRules.OPEN) return t;
        int left = PoolRules.left(be.on, g);
        return t.append(" ").append(left == 0 ? Component.translatable(K + "on_eight") : Component.translatable(K + "left." + g, left));
    }

    private void sign(PoolBlockEntity be, Frame f) {
        if (f.dist() > 14) return;
        double y = 1.62, z = PoolTable.CZ;
        if (be.phase == MatchTableEntity.OPEN) {
            label(f, Component.translatable("casino.newyearcountdown.name.pool").withStyle(ChatFormatting.BOLD), 0, y + 0.16, z, 0.014f, GOLD);
            MutableComponent t = be.seats.isEmpty() ? Component.translatable(K + "idle") : be.seats.size() == 1 ? Component.translatable(K + "alone", be.seats.get(0).name)
                    : Component.translatable(M + "versus", be.seats.get(0).name, be.seats.get(1).name);
            label(f, t, 0, y, z, 0.010f, 0xFFFFFFFF);
            return;
        }
        if (be.phase == MatchTableEntity.OVER) {
            for (MatchTableEntity.Seat s : be.seats) if (s.won) label(f, Component.translatable(M + "winner", s.snowman() ? Component.translatable(K + "snowman") : s.name).withStyle(ChatFormatting.BOLD), 0, y + 0.08, z, 0.016f, GOLD);
            return;
        }
        for (int i = 0; i < be.seats.size(); i++) label(f, Component.literal(i == be.turn ? "▶ " : "").append(side(be, i)), 0, y + 0.13 - i * 0.12, z, 0.0105f, i == be.turn ? 0xFFFFE9A8 : 0xFFC9D2DA);
    }
}
