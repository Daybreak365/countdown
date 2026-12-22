package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.ChinchiroBlockEntity;
import dev.newyear.countdown.casino.ChinchiroRules;
import dev.newyear.countdown.casino.ChinchiroTable;
import dev.newyear.countdown.casino.FarkleTable;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/**
 * 친치로 테이블 렌더러: 다다미를 깐 둥근 테이블과 청화 사발(ChinchiroTable.PARTS), 눈사람(자기 차례엔 주사위를 쥐고 흔든다),
 * 주사위 셋(손에서 흔들리다 사발 벽을 타고 돌며 멈추고, 쇼벤이면 튀어나간다), 자리마다 건 칩·나온 눈·버튼, 눈의 순서를 적은 판.
 */
public class ChinchiroRenderer extends CasinoTableRenderer<ChinchiroBlockEntity> {
    static final Identifier FELT = ModReg.id("textures/entity/casino/chinchiro_felt.png");
    private static final int GOLD = 0xFFE8C46A, LOST = 0xFF8C8794;
    /** 버튼 색 (동작 순서: 시작 부모 하기 부모 그만 던지기). */
    private static final int[] BUTTON = {0xFF2F8A55, 0xFF9A3440, 0xFF6F7680, 0xFFD2A33A};

    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, ChinchiroTable.PARTS)));
    private static final GeoBuffers.Part SNOW_HEAD = new GeoBuffers.Part(p -> parts(p, ChinchiroTable.HEAD));

    public ChinchiroRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        ghost(buffers, m, argb, ChinchiroTable.PARTS, ChinchiroTable.HEAD);
    }

    @Override
    void draw(ChinchiroBlockEntity be, Frame f) {
        f.buffers().mesh(STATIC.get(), f.m(), f.light());
        RouletteRenderer.quadUp(f.buffers().getBuffer(RenderTypes.entityCutout(FELT)), f.m().last(), (float) ChinchiroTable.F0, (float) ChinchiroTable.F0,
                (float) ChinchiroTable.F1, (float) ChinchiroTable.F1, (float) ChinchiroTable.TOP + 0.0005f, 0, 0, 1, 1, 0xFFFFFFFF, f.light());
        drawSnowman(be, f);
        if (f.dist() < 48) {
            ChinchiroClient.Hover h = ChinchiroClient.hover();
            if (h != null && !h.pos().equals(be.getBlockPos())) h = null;
            drawDice(be, f);
            drawSeats(be, f);
            drawButtons(be, f, h);
            if (h != null) drawHover(be, f, h);
        }
        if (f.dist() < 20) {
            drawSign(f);
            drawNames(be, f);
        }
        if (f.dist() < 16) drawLabels(be, f);
    }

    // ------------------------------------------------------------------ 눈사람

    private static void drawSnowman(ChinchiroBlockEntity be, Frame f) {
        double time = f.time(), sx = FarkleTable.SHOULDER_X, sy = FarkleTable.SHOULDER_Y, sz = ChinchiroTable.SNOW_Z + 0.02;
        boolean mine = be.inGame() && be.turn == ChinchiroTable.SNOW;
        double[] look;
        if (!be.inGame()) look = idleLook(f, ChinchiroTable.SNOW_X, ChinchiroTable.SNOW_Z);
        else if (mine || be.phase == ChinchiroBlockEntity.ROLL || be.phase == ChinchiroBlockEntity.LANDED || be.turn < 0) look = new double[]{0, 0};
        else look = ChinchiroTable.seatPoint(be.turn, 0, 0.4);
        ChinchiroRules.Hand hand = be.seats[ChinchiroTable.SNOW].hand;
        boolean shown = mine && be.phase == ChinchiroBlockEntity.LANDED && hand != null;
        double shake = shown && hand.rank() <= 0 ? Math.sin(time * 0.9) * 0.3 : 0, nod = shown && hand.special() ? Math.abs(Math.sin(time * 0.35)) * 0.03 : 0;
        snowHead(be, f, SNOW_HEAD, ChinchiroTable.SNOW_X, ChinchiroTable.SNOW_Z, look, shake, nod);

        double[] left = {0.72, -0.5, 0.48}, right = {-0.72, -0.5, 0.48};
        if (mine && (be.phase == ChinchiroBlockEntity.SHAKE || be.phase == ChinchiroBlockEntity.ROLL)) {
            // 두 팔을 모아 주사위를 쥐고 흔들다 놓는다
            double[] c = ChinchiroTable.fist(ChinchiroTable.SNOW);
            boolean shaking = be.phase == ChinchiroBlockEntity.SHAKE;
            double wob = shaking ? Math.sin((time - be.shakeAt) * 1.9) * 0.03 : 0;
            double back = shaking ? 1 - Mth.clamp((time - be.shakeAt) / 4, 0, 1) : Mth.clamp((time - be.rollAt - 3) / 7, 0, 1);
            left = BlackjackRenderer.lerp3(BlackjackRenderer.dir(sx, sy, sz, c[0] + 0.05, c[1] + wob, c[2]), left, back);
            right = BlackjackRenderer.lerp3(BlackjackRenderer.dir(-sx, sy, sz, c[0] - 0.05, c[1] + wob, c[2]), right, back);
        }
        BlackjackRenderer.arm(f.buffers(), f.m(), sx, sy, sz, left, f.light());
        BlackjackRenderer.arm(f.buffers(), f.m(), -sx, sy, sz, right, f.light());
    }

    // ------------------------------------------------------------------ 주사위

    private static Quaternionf face(int eye, double yaw) {
        return new Quaternionf().rotateY((float) yaw).mul(FarkleRenderer.FACE_UP[eye]);
    }

    private static void drawDice(ChinchiroBlockEntity be, Frame f) {
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityCutout(FarkleRenderer.DICE));
        double size = ChinchiroTable.DIE;
        double[][] spots = be.spots();
        for (int i = 0; i < ChinchiroRules.DICE; i++) {
            double[] p = spots[i];
            double floor = i == be.out ? ChinchiroTable.TOP + 0.0006 : ChinchiroTable.BOWL_Y + 0.0006;
            Quaternionf rest = face(be.dice[i], p[2]);
            if (be.phase == ChinchiroBlockEntity.SHAKE && be.turn >= 0) {
                // 사발에서 집어 손안에서 흔든다: 세 개가 서로 부딪히며 돈다
                double e = f.time() - be.shakeAt, s = FarkleRenderer.smooth(e / 4);
                double[] c = ChinchiroTable.fist(be.turn), j = shaken(i, e);
                double x = Mth.lerp(s, p[0], c[0] + j[0]), y = Mth.lerp(s, floor + size / 2, c[1] + j[1]) + Math.sin(Math.PI * s) * 0.05, z = Mth.lerp(s, p[1], c[2] + j[2]);
                Quaternionf q = new Quaternionf().rotateXYZ((float) (e * (0.9 + i * 0.23) * s), (float) (e * 0.7 * s), (float) (e * (0.6 - i * 0.31) * s)).mul(rest);
                FarkleRenderer.die(vc, f.m(), x, y, z, q, 0, 0xFFFFFFFF, (float) size, f.light());
                continue;
            }
            double u = be.phase == ChinchiroBlockEntity.ROLL ? (f.time() - be.rollAt - i * 0.45) / (ChinchiroBlockEntity.ROLL_TICKS - 3.5) : 1;
            if (u >= 1) {
                shadow(f, p[0], floor, p[1], 1);
                FarkleRenderer.die(vc, f.m(), p[0], floor + size / 2, p[1], rest, 0, 0xFFFFFFFF, (float) size, f.light());
            } else rolling(vc, f, be, i, Math.max(0, u), p, rest);
        }
    }

    /** 손안에서 흔들리는 자리. */
    private static double[] shaken(int i, double e) {
        double a = i * Math.PI * 2 / 3 + e * 0.35, w = Math.sin(e * 1.9 + i * 0.7);
        return new double[]{Math.sin(a) * 0.066 + w * 0.012, w * 0.042 + (i - 1) * 0.018, Math.cos(a) * 0.066 - w * 0.012};
    }

    /** 사발에 들어가는 자리(벽)의 반지름과, 들어갈 때까지의 시간. */
    private static final double ENTER_R = 0.32, ENTER = 0.15;

    /** 사발을 도는 주사위 i 의 {반지름, 각, 남은 길이} (v = 들어간 뒤 0 ~ 1). */
    private static double[] orbit(ChinchiroBlockEntity be, int i, double v, double[] spot) {
        double a0 = ChinchiroTable.yaw(be.thrower) + (i - 1) * 0.42, rr = Math.hypot(spot[0], spot[1]), ra = Math.atan2(spot[0], spot[1]);
        double way = (be.seed & 1) == 0 ? 1 : -1, end = a0 + way * (Math.PI * 4 + Mth.positiveModulo(way * (ra - a0), Math.PI * 2));
        double left = Math.pow(1 - v, 2.1), r = rr + (ENTER_R - rr) * Math.pow(1 - v, 1.25);
        return new double[]{r, end + (a0 - end) * left, Math.abs(end - a0) * left * (rr + r) / 2};
    }

    private static void rolling(VertexConsumer vc, Frame f, ChinchiroBlockEntity be, int i, double u, double[] p, Quaternionf rest) {
        double size = ChinchiroTable.DIE;
        // 튀어나가는 주사위는 한동안 함께 돌다가 벽을 넘는다 (돌던 끝은 사발 안의 자리로 친다)
        boolean out = i == be.out;
        double[] in = out ? new double[]{0.1 * Math.sin(i * 2.1), 0.1 * Math.cos(i * 2.1), p[2]} : p;
        if (u < ENTER) {
            double s = u / ENTER;
            double[] c = ChinchiroTable.fist(be.thrower), j = shaken(i, be.rollAt - be.shakeAt), o = orbit(be, i, 0, in);
            double y1 = ChinchiroTable.bowlY(o[0]) + size * 0.6;
            Quaternionf q = new Quaternionf().rotateXYZ((float) (s * 3 + i), (float) (s * 2), (float) (s * 1.6)).mul(rest);
            FarkleRenderer.die(vc, f.m(), Mth.lerp(s, c[0] + j[0], Math.sin(o[1]) * o[0]), Mth.lerp(s, c[1] + j[1], y1) + 0.28 * s * (1 - s) * (1 - s),
                    Mth.lerp(s, c[2] + j[2], Math.cos(o[1]) * o[0]), q, 0, 0xFFFFFFFF, (float) size, f.light());
            return;
        }
        double v = (u - ENTER) / (1 - ENTER), leave = 0.34;
        double[] o = orbit(be, i, out ? Math.min(v, leave) : v, in);
        double sin = Math.sin(o[1]), cos = Math.cos(o[1]), r = o[0];
        // 남은 길이만큼 굴러야 하니 면마다 잠깐씩 멈칫하며 구른다 (멈출 때 나온 눈이 위로 온다)
        double turns = o[2] / size, whole = Math.floor(turns), tip = (whole + FarkleRenderer.smooth(turns - whole)) * Math.PI / 2 * ((be.seed & 1) == 0 ? -1 : 1);
        double slope = (ChinchiroTable.bowlY(r + 0.01) - ChinchiroTable.bowlY(r - 0.01)) / 0.02, lean = Math.atan(Math.min(1.6, slope));
        Quaternionf q = new Quaternionf().rotateAxis((float) -lean, (float) cos, 0, (float) -sin).rotateAxis((float) tip, (float) sin, 0, (float) cos).rotateY((float) ((1 - v) * 2.2)).mul(rest);
        // 서로 부딪혀 튀는 만큼
        double hop = Math.max(0, Math.sin(v * 26 + i * 2.3)) * 0.028 * (1 - v) * (1 - v);
        double x = sin * r, z = cos * r, y = ChinchiroTable.bowlY(r) + FarkleRenderer.rest(q, size) * Math.cos(lean * 0.6) + hop + 0.0006;
        if (out && v > leave) {
            double s = Math.min(1, (v - leave) / 0.34), b = Math.max(0, (v - leave - 0.34) / (1 - leave - 0.34));
            double y1 = ChinchiroTable.TOP + size / 2 + 0.0006 + Math.abs(Math.sin(b * Math.PI * 2)) * 0.05 * (1 - b);
            q = new Quaternionf().rotateAxis((float) ((1 - FarkleRenderer.smooth((v - leave) / (1 - leave))) * 9), (float) cos, 0, (float) -sin).mul(rest);
            y = s < 1 ? Mth.lerp(s, y, y1) + 1.04 * s * (1 - s) : y1;
            x = Mth.lerp(s, x, p[0]);
            z = Mth.lerp(s, z, p[1]);
            if (s >= 1) shadow(f, x, ChinchiroTable.TOP + 0.0006, z, 0.7);
        } else if (r < ChinchiroTable.BOWL_IN - 0.05) shadow(f, x, ChinchiroTable.BOWL_Y + 0.0006, z, 0.8);
        FarkleRenderer.die(vc, f.m(), x, y, z, q, 0, 0xFFFFFFFF, (float) size, f.light());
    }

    private static void shadow(Frame f, double x, double y, double z, double k) {
        double h = ChinchiroTable.DIE * 0.58;
        BlackjackRenderer.box(f.glow(), f.m(), x - h, y, z - h, x + h, y + 0.0003, z + h, (int) (60 * k) << 24 | 0x101830, f.light());
    }

    // ------------------------------------------------------------------ 자리: 칩·나온 눈·부모 패

    private static int[] order(long value) {
        return RouletteRenderer.stackOrder(CasinoChips.breakdown(value), 14);
    }

    private void drawSeats(ChinchiroBlockEntity be, Frame f) {
        VertexConsumer dice = f.buffers().getBuffer(RenderTypes.entityCutout(FarkleRenderer.DICE));
        for (int s = 0; s < ChinchiroTable.ALL; s++) {
            if (s == be.parent) drawParent(s, f);
            else if (be.seats[s].paid > 0) drawStake(be, s, f);
            ChinchiroBlockEntity.Seat seat = be.seats[s];
            if (seat.hand == null) continue;
            // 나온 눈: 작은 주사위 셋이 자리 앞에 남는다
            boolean dead = seat.hand.rank() <= 0;
            double yaw = ChinchiroTable.yaw(s);
            double t = be.phase == ChinchiroBlockEntity.LANDED && be.turn == s ? Mth.clamp((f.time() - be.rollAt - ChinchiroBlockEntity.ROLL_TICKS) / 6, 0, 1) : 1;
            for (int k = 0; k < ChinchiroRules.DICE; k++) {
                double[] c = ChinchiroTable.shown(s, k);
                float size = (float) (ChinchiroTable.SHOW_DIE * (0.4 + 0.6 * t));
                FarkleRenderer.die(dice, f.m(), c[0], ChinchiroTable.TOP + size / 2 + 0.0008 + (1 - t) * (1 - t) * 0.22, c[1], face(seat.dice[k], yaw), 0, dead ? LOST : 0xFFFFFFFF, size, f.light());
                if (seat.hand.special()) FarkleRenderer.frame(f.glow(), f.m(), c[0], c[1], yaw, ChinchiroTable.SHOW_DIE, 0xE0FFD54F);
            }
        }
    }

    /** 부모 패: 붉은 옻칠에 금 테. */
    private void drawParent(int s, Frame f) {
        double[] c = ChinchiroTable.stake(s);
        double yaw = ChinchiroTable.yaw(s);
        PoseStack m = f.m();
        m.pushPose();
        m.translate(c[0], ChinchiroTable.TOP, c[1]);
        m.rotate(Axis.YP.rotation((float) yaw));
        BlackjackRenderer.box(f.solid(), m, -0.075, 0.0008, -0.052, 0.075, 0.009, 0.052, GOLD, f.light());
        BlackjackRenderer.box(f.solid(), m, -0.067, 0.009, -0.044, 0.067, 0.0125, 0.044, 0xFF8E2230, f.light());
        m.popPose();
        if (f.dist() < 20) flat(f, Component.translatable("casino.newyearcountdown.chinchiro.parent").withStyle(ChatFormatting.BOLD), c[0], ChinchiroTable.TOP + 0.0132, c[1], yaw, 0.0068f, 0xFFFFE9A8, 0.12);
    }

    /** 건 칩: 결과가 나면 잃은 칩은 부모에게 가고, 딴 칩은 부모에게서 와 옆에 놓인다. */
    private static void drawStake(ChinchiroBlockEntity be, int s, Frame f) {
        ChinchiroBlockEntity.Seat seat = be.seats[s];
        boolean result = be.phase == ChinchiroBlockEntity.RESULT, lost = result && seat.playing && seat.net < 0;
        double since = result ? f.time() - (be.phaseEnd - ChinchiroBlockEntity.RESULT_TICKS) : 0, go = BlackjackRenderer.ease((since - 10) / 16);
        double[] at = ChinchiroTable.stake(s), bank = ChinchiroTable.stake(be.parent);
        if (!lost || go < 1) {
            int[] o = order(lost ? -seat.net : seat.paid);
            double[] lift = null;
            double drop = f.time() - seat.paidAt, k = lost ? go : 0;
            if (drop >= 0 && drop < 6 && o.length > 0) {
                lift = new double[o.length];
                lift[o.length - 1] = Math.pow(1 - drop / 6.0, 2) * 0.25;
            }
            BlackjackRenderer.stack(f.solid(), f.m(), Mth.lerp(k, at[0], bank[0]), Mth.lerp(k, at[1], bank[1]), o, lift, 0xFF000000 | RouletteRenderer.ownerColor(seat.player), f.light(), 255);
        }
        if (result && seat.net > 0 && since > 10) {
            double[] to = ChinchiroTable.seatPoint(s, ChinchiroTable.STAKE_ALONG, ChinchiroTable.STAKE_OUT - 0.12);
            BlackjackRenderer.stack(f.solid(), f.m(), Mth.lerp(go, bank[0], to[0]), Mth.lerp(go, bank[1], to[1]), order(seat.net), null, 0, f.light(), 255);
        }
    }

    // ------------------------------------------------------------------ 버튼·강조

    static Component buttonText(ChinchiroBlockEntity be, int s, int action) {
        String k = "casino.newyearcountdown.chinchiro.btn.";
        ChinchiroBlockEntity.Seat seat = be.seats[s];
        return switch (action) {
            case ChinchiroBlockEntity.READY -> seat.ready ? Component.translatable(k + "done")
                    : seat.paid == 0 && seat.last > 0 ? Component.translatable(k + "again", CasinoChips.format(seat.last)) : Component.translatable(k + "ready");
            case ChinchiroBlockEntity.PARENT -> Component.translatable(k + "parent");
            case ChinchiroBlockEntity.QUIT -> Component.translatable(k + "quit");
            default -> Component.translatable(k + "throw");
        };
    }

    private void drawButtons(ChinchiroBlockEntity be, Frame f, ChinchiroClient.Hover h) {
        for (int s = 0; s < ChinchiroTable.SEATS; s++) {
            int[] b = be.buttons(s);
            boolean mine = ChinchiroClient.isMine(be, s);
            ChinchiroBlockEntity.Seat seat = be.seats[s];
            for (int k = 0; k < b.length; k++) {
                double[] c = ChinchiroTable.buttonPos(s, k, b.length);
                boolean hot = h != null && h.zone() == ChinchiroBlockEntity.BUTTON && h.a() == s && h.b() == b[k];
                boolean ready = b[k] == ChinchiroBlockEntity.READY, toss = b[k] == ChinchiroBlockEntity.THROW;
                boolean off = ready && (seat.ready || seat.paid == 0 && seat.last == 0) || toss && be.phase == ChinchiroBlockEntity.SHAKE;
                button(f, c[0], ChinchiroTable.TOP, c[1], ChinchiroTable.yaw(s), ChinchiroTable.BTN_W, ChinchiroTable.BTN_D, buttonText(be, s, b[k]),
                        mine ? BUTTON[b[k]] : BlackjackRenderer.mix(BUTTON[b[k]], 0xFF404448, 0.35), toss ? 0xFF2A1A08 : 0xFFFFFFFF, hot, off, mine && (ready || toss));
            }
        }
    }

    private static void drawHover(ChinchiroBlockEntity be, Frame f, ChinchiroClient.Hover h) {
        int a = (int) (90 + 80 * (0.5 + 0.5 * Math.sin(f.time() / 3.0)));
        if (h.zone() == ChinchiroBlockEntity.SEAT && !be.inGame()) {
            if (ChinchiroClient.isMine(be, h.a())) return;
            boolean ok = !be.seats[h.a()].taken() && ChinchiroClient.mySeat(be) < 0;
            double[] c = ChinchiroTable.stake(h.a());
            BlackjackRenderer.ringGlow(f.glow(), f.m(), c[0], c[1], 0.1, a << 24 | (ok ? 0xFFE9A8 : 0xFF6A6A));
        } else if (h.zone() == ChinchiroBlockEntity.BOWL && be.phase == ChinchiroBlockEntity.WAIT && ChinchiroClient.isMine(be, be.turn)) {
            f.m().pushPose();
            f.m().translate(0, ChinchiroTable.BOWL_H, 0);
            BlackjackRenderer.ringGlow(f.glow(), f.m(), 0, 0, ChinchiroTable.BOWL_R + 0.01, a << 24 | 0xFFE9A8);
            f.m().popPose();
        } else if (h.zone() == ChinchiroBlockEntity.RACK) {
            BlackjackRenderer.box(f.glow(), f.m(), FarkleTable.RACK_X0 - 0.01, FarkleTable.TOP + FarkleTable.RACK_H + 0.001, FarkleTable.RACK_Z0 - 0.01,
                    FarkleTable.RACK_X1 + 0.01, FarkleTable.TOP + FarkleTable.RACK_H + 0.004, FarkleTable.RACK_Z1 + 0.01, a / 2 << 24 | 0xFFE9A8, FULL_BRIGHT);
        }
    }

    // ------------------------------------------------------------------ 글

    private static final int[][] SIGN = {{1, 1, 1}, {6, 6, 6}, {4, 5, 6}, {2, 2, 5}, {1, 3, 5}, {1, 2, 3}};

    /** 눈의 순서를 적은 판: 센 것부터 주사위 그림과 이름, 배수. */
    private void drawSign(Frame f) {
        double x0 = ChinchiroTable.SIGN_X0 + 0.05, x1 = ChinchiroTable.SIGN_X1 - 0.05, z = ChinchiroTable.SIGN_Z + 0.0018, y = ChinchiroTable.SIGN_Y1 - 0.04;
        upright(f, Component.translatable("casino.newyearcountdown.chinchiro.sign.title").withStyle(ChatFormatting.BOLD), (x0 + x1) / 2, y, z, 0.0078f, GOLD, 0, 0.74);
        y -= 0.095;
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityCutout(FarkleRenderer.DICE));
        double s = 0.076;
        for (int r = 0; r < SIGN.length; r++) {
            for (int k = 0; k < 3; k++) {
                int e = SIGN[r][k];
                float xa = (float) (x0 + k * (s + 0.006)), xb = (float) (xa + s), ya = (float) (y - s), yb = (float) y, u0 = (e - 1) / 6f, u1 = e / 6f;
                PoseStack.Pose pose = f.m().last();
                FarkleRenderer.corner(vc, pose, xa, ya, (float) z, u0, 0.5f, 0xFFFFFFFF, FULL_BRIGHT, 0, 0, 1);
                FarkleRenderer.corner(vc, pose, xb, ya, (float) z, u1, 0.5f, 0xFFFFFFFF, FULL_BRIGHT, 0, 0, 1);
                FarkleRenderer.corner(vc, pose, xb, yb, (float) z, u1, 0, 0xFFFFFFFF, FULL_BRIGHT, 0, 0, 1);
                FarkleRenderer.corner(vc, pose, xa, yb, (float) z, u0, 0, 0xFFFFFFFF, FULL_BRIGHT, 0, 0, 1);
            }
            String key = "casino.newyearcountdown.chinchiro.sign.";
            upright(f, Component.translatable(key + "row." + (r + 1)), x0 + 3 * (s + 0.006) + 0.03, y - s / 2 + 0.027, z, 0.0068f, 0xFFFFFFFF, -1, 0.3);
            upright(f, Component.translatable(key + "mult." + (r + 1)), x1, y - s / 2 + 0.027, z, 0.0068f, r == 5 ? 0xFFFF8A80 : 0xFFFFE9A8, 1, 0.22);
            y -= 0.098;
        }
        upright(f, Component.translatable("casino.newyearcountdown.chinchiro.sign.fee", ChinchiroRules.FEE), (x0 + x1) / 2, y - 0.012, z, 0.0056f, 0xFF9FB0C2, 0, 0.74);
    }

    /** 난간 위: 자리마다 이름, 그 아래 건 칩. */
    private void drawNames(ChinchiroBlockEntity be, Frame f) {
        for (int s = 0; s < ChinchiroTable.SEATS; s++) {
            ChinchiroBlockEntity.Seat seat = be.seats[s];
            Component t = seat.taken() ? Component.literal(seat.name) : Component.translatable("casino.newyearcountdown.farkle.seat");
            boolean idle = be.inGame() && seat.taken() && !seat.playing;
            int color = !seat.taken() || idle ? 0x90D9C9A8 : s == be.turn && be.inGame() && be.phase != ChinchiroBlockEntity.RESULT ? 0xFFFFD54F : 0xFF000000 | RouletteRenderer.ownerColor(seat.player);
            boolean low = seat.paid > 0 || s == be.parent;
            double yaw = ChinchiroTable.yaw(s), y = ChinchiroTable.RAIL_TOP + 0.0015;
            double[] a = ChinchiroTable.seatPoint(s, 0, low ? 0.468 : 0.44), b = ChinchiroTable.seatPoint(s, 0, 0.398);
            flat(f, t, a[0], y, a[1], yaw, 0.0044f, color, 0.6);
            if (low) flat(f, s == be.parent ? Component.translatable("casino.newyearcountdown.chinchiro.parent") : Component.literal(CasinoChips.format(seat.paid)), b[0], y, b[1], yaw, 0.0044f, GOLD, 0.6);
        }
    }

    private void drawLabels(ChinchiroBlockEntity be, Frame f) {
        boolean result = be.phase == ChinchiroBlockEntity.RESULT;
        // 사발 위: 방금 나온 눈, 던지기 전에는 몇 번째인지
        Component t = ChinchiroClient.bowlText(be);
        if (t != null) {
            boolean landed = be.phase == ChinchiroBlockEntity.LANDED;
            double pop = landed ? 1 + 0.5 * Math.pow(1 - Mth.clamp((f.time() - be.rollAt - ChinchiroBlockEntity.ROLL_TICKS) / 6, 0, 1), 2) : 1;
            label(f, t, 0, ChinchiroTable.TOP + 0.5, 0, (float) ((landed ? 0.0145 : 0.0105) * pop), landed ? handColor(ChinchiroRules.hand(be.dice, be.out >= 0)) : 0xFFFFE9A8);
        }
        int me = ChinchiroClient.mySeat(be);
        for (int s = 0; s < ChinchiroTable.ALL && be.inGame(); s++) {
            ChinchiroBlockEntity.Seat seat = be.seats[s];
            if (!seat.playing || seat.hand == null) continue;
            boolean snow = s == ChinchiroTable.SNOW;
            double[] p = ChinchiroTable.seatPoint(s, snow ? 0 : 0.06, snow ? 0.02 : 0.05);
            double y = ChinchiroTable.TOP + 0.2;
            label(f, ChinchiroBlockEntity.handName(seat.hand), p[0], y, p[1], 0.0092f, handColor(seat.hand));
            if (result && !snow) label(f, Component.literal((seat.net > 0 ? "+" : seat.net < 0 ? "−" : "±") + CasinoChips.format(Math.abs(seat.net))), p[0], y + 0.12, p[1],
                    s == me ? 0.0145f : 0.0115f, seat.net > 0 ? 0xFFFFD54F : seat.net < 0 ? 0xFFFF8A80 : 0xFFFFFFFF);
        }
        label(f, ChinchiroClient.status(be, (long) f.time()), ChinchiroTable.SNOW_X, BlackjackTable.HAT_TOP + 0.22, ChinchiroTable.SNOW_Z, result ? 0.018f : 0.015f,
                result ? 0xFFFFD54F : be.phase == ChinchiroBlockEntity.OPEN || be.deciding() >= 0 ? 0xFFFFE9A8 : 0xFFFFFFFF);
    }

    static int handColor(ChinchiroRules.Hand h) {
        return h.special() ? 0xFFFFD54F : h.type() == ChinchiroRules.POINT ? 0xFFFFFFFF : h.type() == ChinchiroRules.NONE ? 0xFFC6CCD6 : 0xFFFF8A80;
    }
}
