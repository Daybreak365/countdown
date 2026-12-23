package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.ChinchiroTable;
import dev.newyear.countdown.casino.FarkleTable;
import dev.newyear.countdown.casino.SeotdaBets;
import dev.newyear.countdown.casino.SeotdaBlockEntity;
import dev.newyear.countdown.casino.SeotdaRules;
import dev.newyear.countdown.casino.SeotdaTable;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** 섯다 테이블 렌더러: 국방색 담요, 화투 패(돌리기·펼치기·다이), 낸 칩과 모인 칩, 버튼, 족보 판, 눈사람. */
public class SeotdaRenderer extends CasinoTableRenderer<SeotdaBlockEntity> {
    static final Identifier FELT = ModReg.id("textures/entity/casino/seotda_felt.png"), CARDS = ModReg.id("textures/entity/casino/hwatu.png");
    /** 화투 그림: 한 장의 크기, 줄과 칸. 스물한 번째가 뒷면. */
    static final int PX_W = 48, PX_H = 72, COLS = 7, ROWS = 3, BACK = SeotdaRules.CARDS;
    private static final int GOLD = 0xFFE8C46A;
    /** 동작마다의 버튼 색 (다이 체크 콜 삥 따당 하프 올인). */
    private static final int[] ACT = {0xFF6F7680, 0xFF3C7FA0, 0xFF2F8A55, 0xFF7A6A2C, 0xFFB06A26, 0xFFB4482E, 0xFF9A2440};
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, SeotdaTable.PARTS)));
    private static final GeoBuffers.Part SNOW_HEAD = new GeoBuffers.Part(p -> parts(p, SeotdaTable.HEAD));

    public SeotdaRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        ghost(buffers, m, argb, SeotdaTable.PARTS, SeotdaTable.HEAD);
    }

    @Override
    void draw(SeotdaBlockEntity be, Frame f) {
        f.buffers().mesh(STATIC.get(), f.m(), f.light());
        RouletteRenderer.quadUp(f.buffers().getBuffer(RenderTypes.entityCutout(FELT)), f.m().last(), (float) ChinchiroTable.F0, (float) ChinchiroTable.F0,
                (float) ChinchiroTable.F1, (float) ChinchiroTable.F1, (float) SeotdaTable.TOP + 0.0005f, 0, 0, 1, 1, 0xFFFFFFFF, f.light());
        drawSnowman(be, f);
        if (f.dist() < 48) {
            SeotdaClient.Hover h = SeotdaClient.hover();
            if (h != null && h.be() != be) h = null;
            drawCards(be, f);
            drawChips(be, f);
            drawButtons(be, f, h);
            if (h != null) drawHover(be, f, h);
        }
        if (f.dist() < 20) {
            drawSign(f);
            drawNames(be, f);
        }
        if (f.dist() < FLOAT_VIEW) drawFloating(be, f);
        if (f.dist() < 16) drawLabels(be, f);
    }

    private static void drawSnowman(SeotdaBlockEntity be, Frame f) {
        double sx = FarkleTable.SHOULDER_X, sy = FarkleTable.SHOULDER_Y, sz = ChinchiroTable.SNOW_Z + 0.02;
        int t = be.deciding();
        double[] look = !be.inGame() ? idleLook(f, ChinchiroTable.SNOW_X, ChinchiroTable.SNOW_Z) : t >= 0 ? ChinchiroTable.seatPoint(t, 0, 0.4) : new double[]{0, 0};
        boolean won = be.phase == SeotdaBlockEntity.RESULT && be.seats[SeotdaTable.SNOW].won;
        snowHead(be, f, SNOW_HEAD, ChinchiroTable.SNOW_X, ChinchiroTable.SNOW_Z, look, 0, won ? Math.abs(Math.sin(f.time() * 0.35)) * 0.03 : 0);
        double[] left = {0.72, -0.5, 0.48}, right = {-0.72, -0.5, 0.48};
        if (be.phase == SeotdaBlockEntity.DEAL) {
            // 패를 한 장씩 던져 준다
            double u = (f.time() - be.dealAt) / SeotdaBlockEntity.GAP, k = u < 0 ? 0 : 0.5 - 0.5 * Math.cos(u * Math.PI * 2);
            left = BlackjackRenderer.lerp3(BlackjackRenderer.dir(sx, sy, sz, SeotdaTable.DECK_X, SeotdaTable.TOP + 0.12, SeotdaTable.DECK_Z), new double[]{0.35, -0.25, 0.9}, k * 0.7);
        }
        BlackjackRenderer.arm(f.buffers(), f.m(), sx, sy, sz, left, f.light());
        BlackjackRenderer.arm(f.buffers(), f.m(), -sx, sy, sz, right, f.light());
    }

    // ------------------------------------------------------------------ 패

    private static float[] uv(int card) {
        int c = card < 0 ? BACK : card, col = c % COLS, row = c / COLS;
        return new float[]{col / (float) COLS, row / (float) ROWS, (col + 1) / (float) COLS, (row + 1) / (float) ROWS};
    }

    /** 화투 한 장: 두께가 있는 붉은 옆면과, 앞(위)·뒤(아래) 그림. flip = π 면 엎은 것. */
    private static void card(Frame f, double x, double y, double z, double yaw, double flip, int card, int tint) {
        PoseStack m = f.m();
        m.pushPose();
        m.translate(x, y, z);
        m.rotate(Axis.YP.rotation((float) yaw));
        if (flip != 0) m.rotate(Axis.ZP.rotation((float) flip));
        float hw = (float) SeotdaTable.CARD_W / 2, hh = (float) SeotdaTable.CARD_H / 2, t = 0.0035f;
        BlackjackRenderer.box(f.solid(), m, -hw, -t, -hh, hw, t, hh, BlackjackRenderer.mix(0xFF8E1A22, 0xFF000000, tint == 0xFFFFFFFF ? 0 : 0.5), f.light());
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityCutout(CARDS));
        PoseStack.Pose e = m.last();
        float[] a = uv(card), b = uv(-1);
        float y1 = t + 0.0006f;
        corner(vc, e, -hw, y1, hh, a[0], a[3], tint, f.light(), 1);
        corner(vc, e, hw, y1, hh, a[2], a[3], tint, f.light(), 1);
        corner(vc, e, hw, y1, -hh, a[2], a[1], tint, f.light(), 1);
        corner(vc, e, -hw, y1, -hh, a[0], a[1], tint, f.light(), 1);
        corner(vc, e, -hw, -y1, -hh, b[0], b[1], tint, f.light(), -1);
        corner(vc, e, hw, -y1, -hh, b[2], b[1], tint, f.light(), -1);
        corner(vc, e, hw, -y1, hh, b[2], b[3], tint, f.light(), -1);
        corner(vc, e, -hw, -y1, hh, b[0], b[3], tint, f.light(), -1);
        m.popPose();
    }

    private static void corner(VertexConsumer vc, PoseStack.Pose e, float x, float y, float z, float u, float v, int argb, int light, float ny) {
        vc.addVertex(e, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, ny, 0);
    }

    private static void drawCards(SeotdaBlockEntity be, Frame f) {
        // 쌓아 둔 패
        double dx = SeotdaTable.DECK_X, dz = SeotdaTable.DECK_Z, top = SeotdaTable.TOP + 0.0045;
        for (int i = 0; i < 5; i++) card(f, dx, top + i * 0.0082, dz, 0.12 + i * 0.015, Math.PI, -1, 0xFFFFFFFF);
        if (!be.inGame()) return;
        int me = SeotdaClient.mySeat(be);
        for (int s = 0; s < SeotdaTable.ALL; s++) {
            boolean snow = s == SeotdaTable.SNOW;
            if (snow ? !be.solo : !be.seats[s].playing) continue;
            int[] c = SeotdaClient.cards(be, s);
            int pick = SeotdaClient.pick(be, s), out = SeotdaClient.shown(be, s);
            boolean dead = !be.live(s), won = be.phase == SeotdaBlockEntity.RESULT && be.seats[s].won;
            double yaw = ChinchiroTable.yaw(s) + (snow ? Math.PI : 0);
            // 돌리기 전에 이미 다이한 자리에는 새 장이 가지 않는다
            int n = dead && be.seats[s].lastAt < be.dealAt ? be.dealtFrom : be.dealt;
            double told = told(be, f, s);
            for (int k = 0; k < n; k++) {
                double u = (f.time() - be.cardAt(s, k)) / SeotdaBlockEntity.FLY;
                if (u <= 0) continue;
                u = BlackjackRenderer.ease(Math.min(1, u));
                boolean face = k == out && be.phase != SeotdaBlockEntity.SHOW;
                double[] p = SeotdaTable.card(s, snow ? 2 - k : k, face ? BlackjackRenderer.ease(Mth.clamp(told / 6, 0, 1)) * SeotdaTable.SHOWN_IN : 0);
                double x = Mth.lerp(u, dx, p[0]), z = Mth.lerp(u, dz, p[1]), y = top + 0.10 * Math.sin(Math.PI * u) + (1 - u) * 0.03;
                // 엎은 채 날아와, 볼 수 있는 패는 놓인 뒤에 뒤집힌다. 남의 패는 펼칠 때 뒤집힌다
                boolean up = c[k] >= 0;
                double flip = flip(be, f, s, k, up, s == me, face);
                double lift = up && flip > 0 && flip < Math.PI ? Math.sin(flip) * (SeotdaTable.CARD_W / 2 + 0.02) : 0;
                double turn = yaw + (1 - u) * 2.6 + (dead ? (k - 1) * 0.4 : 0);
                card(f, x, y + lift, z, turn, flip, c[k], dead || c[k] >= 0 && SeotdaClient.spare(be, s, pick, k) ? 0xFF7C7C84 : 0xFFFFFFFF);
            }
            if (won && f.time() - be.resultAt > 4) for (int k = 0; k < SeotdaRules.HAND; k++) {
                if (pick < 0 || !used(pick, k)) continue;
                double[] p = SeotdaTable.card(s, snow ? 2 - k : k, k == out ? SeotdaTable.SHOWN_IN : 0);
                int a = (int) (130 + 70 * Math.sin(f.time() / 4));
                frame(f, p[0], p[1], yaw, a << 24 | 0xFFD54F);
            }
        }
    }

    /** 공개할 장을 펼치기 시작한 뒤 지난 시간 (먼저 하는 자리부터 차례로). */
    private static double told(SeotdaBlockEntity be, Frame f, int s) {
        return f.time() - be.shownAt - Math.floorMod(s - be.first, SeotdaTable.ALL) * 2;
    }

    /** 엎은 정도 (π = 엎음, 0 = 펼침). up = 무엇인지 아는 장, mine = 내 패, face = 공개한 장. */
    private static double flip(SeotdaBlockEntity be, Frame f, int s, int k, boolean up, boolean mine, boolean face) {
        if (!up) return Math.PI;
        double since = mine || s == SeotdaTable.SNOW && k == 0 ? f.time() - be.cardAt(s, k) - SeotdaBlockEntity.FLY : face ? told(be, f, s)
                : f.time() - be.resultAt - 4 - Math.floorMod(s - be.first, SeotdaTable.ALL) * 3;
        return Math.PI * (1 - BlackjackRenderer.ease(Mth.clamp(since / 6, 0, 1)));
    }

    // ------------------------------------------------------------------ 공중에 띄운 패

    /** 띄운 패가 보이는 거리, 테이블 위 높이(가장 가까운 자리의 패 아랫변), 건너편으로 갈수록 더 높아지는 만큼, 자리 중심에서 바깥으로, 놓인 패의 몇 배로 그리는지. */
    private static final double FLOAT_VIEW = 24, FLOAT_Y = 0.07, FLOAT_RISE = 1.15, FLOAT_OUT = 0.21, FLOAT_SCALE = 1.45;

    /** 자리 s 의 패를 띄우는 곳 {x, y, z, 크기}. 보는 사람에게서 먼 자리일수록 높아 앞자리의 패에 가리지 않는다. */
    private static double[] floating(Frame f, int s) {
        boolean snow = s == SeotdaTable.SNOW;
        double[] p = ChinchiroTable.seatPoint(s, 0, snow ? -0.2 : FLOAT_OUT);
        double r = ChinchiroTable.SEAT_R + FLOAT_OUT, d = Math.hypot(f.cam().x - p[0], f.cam().z - p[1]);
        double far = Mth.clamp((d - Math.abs(Math.hypot(f.cam().x, f.cam().z) - r)) / (2 * r), 0, 1);
        double y = SeotdaTable.TOP + (snow ? 0.34 : FLOAT_Y + FLOAT_RISE * far);
        return new double[]{p[0], y, p[1], FLOAT_SCALE * Mth.clamp(Math.hypot(d, f.cam().y - y) / 2.6, 1, 1.55)};
    }

    /** 띄운 패의 좌표계로: 원점이 패 아랫변의 가운데, +x 오른쪽, +y 위, 카메라를 본다. */
    private static void toFloating(Frame f, double[] at) {
        PoseStack m = f.m();
        m.translate(at[0], at[1], at[2]);
        m.rotate(Axis.YP.rotationDegrees(f.yaw()));
        m.rotate(f.camera().orientation);
        m.scale((float) at[3], (float) at[3], (float) at[3]);
    }

    /** 띄운 패 아래의 글 (y = 글 윗변, 패 아랫변에서). */
    private void under(Frame f, int s, Component t, double y, float scale, int color) {
        PoseStack m = f.m();
        m.pushPose();
        toFloating(f, floating(f, s));
        m.translate(0, y, 0.004);
        m.scale(scale, -scale, scale);
        f.buffers().text(m, t, -GeoBuffers.width(font, t) / 2f, 0, color, false, 0x60000000, FULL_BRIGHT);
        m.popPose();
    }

    /** 남의 패를 자리 위에 세워 띄운다: 자리에 선 채로 누가 무엇을 공개했는지 보인다. 테이블에 엎어 둔 장은 여기서도 뒷면이다. */
    private void drawFloating(SeotdaBlockEntity be, Frame f) {
        if (!be.inGame()) return;
        int me = SeotdaClient.mySeat(be);
        for (int s = 0; s < SeotdaTable.ALL; s++) {
            boolean snow = s == SeotdaTable.SNOW;
            if (s == me || (snow ? !be.solo : !be.seats[s].playing)) continue;
            int[] c = SeotdaClient.cards(be, s);
            int pick = SeotdaClient.pick(be, s), out = SeotdaClient.shown(be, s);
            boolean dead = !be.live(s), won = be.phase == SeotdaBlockEntity.RESULT && be.seats[s].won && f.time() - be.resultAt > 4;
            int n = dead && be.seats[s].lastAt < be.dealAt ? be.dealtFrom : be.dealt;
            PoseStack m = f.m();
            m.pushPose();
            toFloating(f, floating(f, s));
            for (int k = 0; k < n; k++) {
                double in = BlackjackRenderer.ease(Mth.clamp((f.time() - be.cardAt(s, k) - SeotdaBlockEntity.FLY) / 4, 0, 1));
                if (in <= 0) continue;
                boolean face = k == out && be.phase != SeotdaBlockEntity.SHOW;
                double flip = flip(be, f, s, k, c[k] >= 0, false, face);
                boolean front = flip < Math.PI / 2, spare = SeotdaClient.spare(be, s, pick, k);
                m.pushPose();
                m.translate((k - (n - 1) / 2.0) * SeotdaTable.CARD_STEP, SeotdaTable.CARD_H / 2 + (1 - in) * 0.05, 0);
                m.scale((float) Math.max(0.02, Math.abs(Math.cos(flip)) * in), (float) in, 1);
                standing(f, front ? c[k] : -1, dead || spare ? 0xFF7C7C84 : 0xFFFFFFFF, won && !spare ? 0xFFFFD54F : front && !dead ? 0xFFE8C46A : 0xFF1A1418);
                if (front) {
                    // 그림만으로 몇 월인지 모르는 사람도 있다
                    Component t = Component.translatable(SeotdaClient.K + "month", SeotdaRules.month(c[k]));
                    float z = 0.0052f;
                    m.translate(0, SeotdaTable.CARD_H / 2 + 0.054, 0);
                    m.scale(z, -z, z);
                    f.buffers().text(m, t, -GeoBuffers.width(font, t) / 2f, 0, dead || spare ? 0xFFA8ACB4 : 0xFFFFFFFF, false, 0x60000000, FULL_BRIGHT);
                }
                m.popPose();
            }
            m.popPose();
        }
    }

    /** 세워 둔 화투 한 장 (가운데가 원점, +z 를 본다): 테와 그림. */
    private static void standing(Frame f, int card, int tint, int edge) {
        float hw = (float) SeotdaTable.CARD_W / 2, hh = (float) SeotdaTable.CARD_H / 2, t = 0.004f, z = 0.0012f;
        BlackjackRenderer.box(f.solid(), f.m(), -hw - t, -hh - t, -0.002, hw + t, hh + t, 0, edge, FULL_BRIGHT);
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityCutout(CARDS));
        PoseStack.Pose e = f.m().last();
        float[] a = uv(card);
        corner(vc, e, -hw, -hh, z, a[0], a[3], tint, FULL_BRIGHT, 1);
        corner(vc, e, hw, -hh, z, a[2], a[3], tint, FULL_BRIGHT, 1);
        corner(vc, e, hw, hh, z, a[2], a[1], tint, FULL_BRIGHT, 1);
        corner(vc, e, -hw, hh, z, a[0], a[1], tint, FULL_BRIGHT, 1);
    }

    /** k 번째 장이 고르기 pick 에 드는지 (모르거나 아직 두 장뿐이면 모두 든다). */
    static boolean used(int pick, int k) {
        return pick < 0 || SeotdaRules.PAIRS[pick][0] == k || SeotdaRules.PAIRS[pick][1] == k;
    }

    private static void frame(Frame f, double x, double z, double yaw, int argb) {
        PoseStack m = f.m();
        m.pushPose();
        m.translate(x, SeotdaTable.TOP + 0.0009, z);
        m.rotate(Axis.YP.rotation((float) yaw));
        double w = SeotdaTable.CARD_W / 2, h = SeotdaTable.CARD_H / 2, t = 0.012;
        VertexConsumer vc = f.glow();
        BlackjackRenderer.box(vc, m, -w - t, 0, -h - t, w + t, 0.0004, -h, argb, FULL_BRIGHT);
        BlackjackRenderer.box(vc, m, -w - t, 0, h, w + t, 0.0004, h + t, argb, FULL_BRIGHT);
        BlackjackRenderer.box(vc, m, -w - t, 0, -h, -w, 0.0004, h, argb, FULL_BRIGHT);
        BlackjackRenderer.box(vc, m, w, 0, -h, w + t, 0.0004, h, argb, FULL_BRIGHT);
        m.popPose();
    }

    // ------------------------------------------------------------------ 칩

    private static int[] order(long value) {
        return RouletteRenderer.stackOrder(CasinoChips.breakdown(value), 14);
    }

    /** 이번에 낸 칩은 자리 앞에, 베팅이 끝나면 가운데로 모이고, 끝나면 이긴 사람에게 간다. */
    private static void drawChips(SeotdaBlockEntity be, Frame f) {
        if (!be.inGame()) return;
        double from = switch (be.phase) {
            case SeotdaBlockEntity.DEAL, SeotdaBlockEntity.SHOW -> be.dealAt - 4;
            case SeotdaBlockEntity.BET, SeotdaBlockEntity.PICK -> Double.MAX_VALUE;
            default -> be.resultAt;
        }, k = BlackjackRenderer.ease(Mth.clamp((f.time() - from) / 9, 0, 1));
        long loose = 0;
        boolean solo = be.solo;
        for (int s = 0; s < SeotdaTable.SEATS; s++) {
            if (!be.seats[s].playing) continue;
            long v = solo ? be.bets.paid[s] : be.bets.street[s];
            // 첫 장을 돌리는 동안은 판돈이 자리에서 가운데로 간다
            if (!solo && be.phase == SeotdaBlockEntity.DEAL && be.dealtFrom == 0 && be.rematches == 0) v = be.bets.ante;
            if (solo && be.phase != SeotdaBlockEntity.RESULT) k = 0;
            loose += v;
            if (v <= 0 || k >= 1) continue;
            double[] p = SeotdaTable.bet(s);
            double[] lift = null;
            int[] o = order(v);
            double drop = f.time() - be.seats[s].lastAt;
            if (drop >= 0 && drop < 6 && o.length > 0 && be.seats[s].lastCost > 0) {
                lift = new double[o.length];
                lift[o.length - 1] = Math.pow(1 - drop / 6.0, 2) * 0.25;
            }
            BlackjackRenderer.stack(f.solid(), f.m(), p[0] * (1 - k), p[1] * (1 - k), o, lift, 0xFF000000 | RouletteRenderer.ownerColor(be.seats[s].player), f.light(), 255);
        }
        long pot = k >= 1 ? be.bets.pot : be.bets.pot - loose;
        if (be.phase == SeotdaBlockEntity.RESULT) {
            int n = 0;
            for (SeotdaBlockEntity.Seat s : be.seats) if (s.won) n++;
            double go = BlackjackRenderer.ease(Mth.clamp((f.time() - be.resultAt - 12) / 14, 0, 1));
            if (k < 1) go = 0;
            if (n == 0 && solo) n = 1;
            for (int s = 0; s < SeotdaTable.ALL && n > 0; s++) {
                boolean to = be.seats[s].won || solo && !be.seats[SeotdaTable.SNOW].won && s == be.first;
                if (!to) continue;
                double[] p = s == SeotdaTable.SNOW ? new double[]{0, -0.95} : SeotdaTable.bet(s);
                long v = solo && s != SeotdaTable.SNOW ? be.bets.paid[s] + Math.max(0, be.seats[s].net) : be.bets.pot / n;
                pile(f, p[0] * go, p[1] * go, v);
            }
            return;
        }
        if (pot > 0) pile(f, 0, 0, pot);
    }

    /** 모인 칩: 종류마다 한 더미씩 둥글게. */
    private static void pile(Frame f, double x, double z, long value) {
        int[] n = CasinoChips.breakdown(value);
        int kinds = 0, i = 0;
        for (int c : n) if (c > 0) kinds++;
        for (int t = n.length - 1; t >= 0; t--) {
            if (n[t] == 0) continue;
            int[] o = new int[Math.min(14, n[t])];
            java.util.Arrays.fill(o, t);
            double a = i++ * Math.PI * 2 / kinds + 0.6, r = kinds == 1 ? 0 : kinds == 2 ? 0.078 : 0.10 + kinds * 0.008;
            BlackjackRenderer.stack(f.solid(), f.m(), x + Math.sin(a) * r, z + Math.cos(a) * r, o, null, 0, f.light(), 255);
        }
    }

    // ------------------------------------------------------------------ 버튼·강조

    private void drawButtons(SeotdaBlockEntity be, Frame f, SeotdaClient.Hover h) {
        int me = SeotdaClient.mySeat(be);
        for (int s = 0; s < SeotdaTable.SEATS; s++) {
            int[] b = be.buttons(s);
            if (s != me && b.length > 0 && b[0] >= SeotdaBlockEntity.SHOW_CARD) continue;   // 무엇을 고르는지는 그 사람만 본다
            int best = b.length == SeotdaRules.PAIRS.length && b[0] == SeotdaBlockEntity.PICK_PAIR ? SeotdaBlockEntity.PICK_PAIR + SeotdaClient.bestOf(be, s) : -1;
            for (int k = 0; k < b.length; k++) {
                double[] c = SeotdaTable.buttonPos(s, k, b.length);
                boolean hot = h != null && h.zone() == SeotdaBlockEntity.BUTTON && h.a() == s && h.b() == b[k], join = b[k] == SeotdaBlockEntity.JOIN, mine = s == me;
                boolean off = b[k] == SeotdaBlockEntity.MINUS && be.anteLevel == 0 || b[k] == SeotdaBlockEntity.PLUS && be.anteLevel == SeotdaRules.ANTES.length - 1;
                int color = b[k] >= SeotdaBlockEntity.SHOW_CARD ? b[k] == best ? 0xFF2F8A55 : 0xFF3C7FA0 : join ? be.seats[s].ready ? 0xFFD2A33A : 0xFF2F8A55 : b[k] >= SeotdaBlockEntity.MINUS ? 0xFF5A6470 : ACT[b[k]];
                button(f, c[0], SeotdaTable.TOP, c[1], ChinchiroTable.yaw(s), SeotdaTable.BTN_W, SeotdaTable.BTN_D, SeotdaClient.buttonText(be, s, b[k]), mine ? color : BlackjackRenderer.mix(color, 0xFF404448, 0.35),
                        join && be.seats[s].ready ? 0xFF2A1A08 : 0xFFFFFFFF, hot, off, mine && (join && !be.seats[s].ready || b[k] == SeotdaBets.CALL || b[k] == SeotdaBets.CHECK || b[k] == best));
            }
        }
    }

    private static void drawHover(SeotdaBlockEntity be, Frame f, SeotdaClient.Hover h) {
        int a = (int) (90 + 80 * (0.5 + 0.5 * Math.sin(f.time() / 3.0)));
        if (h.zone() == SeotdaBlockEntity.SEAT && !be.seats[h.a()].taken() && SeotdaClient.mySeat(be) < 0) {
            double yaw = ChinchiroTable.yaw(h.a());
            for (int k = 0; k < SeotdaRules.HAND; k++) {
                double[] p = SeotdaTable.card(h.a(), k, 0);
                frame(f, p[0], p[1], yaw, a << 24 | 0xFFE9A8);
            }
        } else if (h.zone() == SeotdaBlockEntity.RACK) {
            BlackjackRenderer.box(f.glow(), f.m(), FarkleTable.RACK_X0 - 0.01, FarkleTable.TOP + FarkleTable.RACK_H + 0.001, FarkleTable.RACK_Z0 - 0.01,
                    FarkleTable.RACK_X1 + 0.01, FarkleTable.TOP + FarkleTable.RACK_H + 0.004, FarkleTable.RACK_Z1 + 0.01, a / 2 << 24 | 0xFFE9A8, FULL_BRIGHT);
        }
    }

    // ------------------------------------------------------------------ 글

    private static final int SIGN_ROWS = 10;

    /** 족보 판: 센 것부터 이름과 어떤 패인지. */
    private void drawSign(Frame f) {
        double x0 = ChinchiroTable.SIGN_X0 + 0.05, x1 = ChinchiroTable.SIGN_X1 - 0.05, z = ChinchiroTable.SIGN_Z + 0.0018, y = ChinchiroTable.SIGN_Y1 - 0.035;
        upright(f, Component.translatable(SeotdaClient.K + "sign.title").withStyle(ChatFormatting.BOLD), (x0 + x1) / 2, y, z, 0.0078f, GOLD, 0, 0.74);
        y -= 0.090;
        for (int r = 1; r <= SIGN_ROWS; r++) {
            upright(f, Component.translatable(SeotdaClient.K + "sign.name." + r), x0, y, z, 0.0062f, r <= 2 ? 0xFFFFD54F : r >= 8 ? 0xFF9FD0FF : 0xFFFFFFFF, -1, 0.27);
            upright(f, Component.translatable(SeotdaClient.K + "sign.cards." + r), x1, y, z, 0.0054f, 0xFFD9C9A8, 1, 0.45);
            y -= 0.0705;
        }
    }

    /** 난간 위: 자리마다 이름, 그 아래 이번 판에 낸 칩. */
    private void drawNames(SeotdaBlockEntity be, Frame f) {
        for (int s = 0; s < SeotdaTable.SEATS; s++) {
            SeotdaBlockEntity.Seat seat = be.seats[s];
            boolean idle = be.inGame() && seat.taken() && !be.live(s);
            int color = !seat.taken() || idle ? 0x90D9C9A8 : s == be.deciding() ? 0xFFFFD54F : 0xFF000000 | RouletteRenderer.ownerColor(seat.player);
            boolean low = be.inGame() && seat.playing;
            double yaw = ChinchiroTable.yaw(s), y = ChinchiroTable.RAIL_TOP + 0.0015;
            double[] a = ChinchiroTable.seatPoint(s, 0, low ? 0.468 : 0.44), b = ChinchiroTable.seatPoint(s, 0, 0.398);
            flat(f, seat.taken() ? Component.literal(seat.name) : Component.translatable("casino.newyearcountdown.farkle.seat"), a[0], y, a[1], yaw, 0.0044f, color, 0.6);
            if (low) flat(f, Component.literal(CasinoChips.format(be.bets.paid[s])), b[0], y, b[1], yaw, 0.0044f, GOLD, 0.6);
        }
    }

    private void drawLabels(SeotdaBlockEntity be, Frame f) {
        boolean result = be.phase == SeotdaBlockEntity.RESULT;
        int me = SeotdaClient.mySeat(be);
        if (be.inGame() && !be.solo && !result) label(f, Component.translatable(SeotdaClient.K + "pot", CasinoChips.format(be.bets.pot)), 0, SeotdaTable.TOP + 0.34, 0, 0.0115f, 0xFFFFE9A8);
        for (int s = 0; s < SeotdaTable.ALL && be.inGame(); s++) {
            boolean snow = s == SeotdaTable.SNOW;
            SeotdaBlockEntity.Seat seat = be.seats[s];
            if (snow ? !be.solo : !seat.playing) continue;
            int[] c = SeotdaClient.hand(be, s);
            boolean known = c != null && f.time() > be.cardAt(s, 1) + SeotdaBlockEntity.FLY + 4;
            boolean shown = known && (s == me || f.time() > be.resultAt + 10 + Math.floorMod(s - be.first, SeotdaTable.ALL) * 3);
            Component t = null;
            int color = 0xFFFFFFFF;
            if (shown && (be.live(s) || s == me)) {
                t = SeotdaBlockEntity.handName(c[0], c[1]);
                color = be.live(s) ? handColor(c) : 0xFFC6CCD6;
            } else if (!snow && be.live(s) && (be.phase == SeotdaBlockEntity.SHOW || be.phase == SeotdaBlockEntity.PICK)) {
                t = Component.translatable(SeotdaClient.K + (seat.chosen ? "chosen" : "choosing"));
                if (seat.chosen) color = 0xFF9FE0B0;
            } else if (seat.last >= 0 && !result) {
                t = SeotdaClient.action(seat.last, seat.lastCost);
                if (seat.last == SeotdaBets.DIE) color = 0xFFB0B6C0;
            }
            Component net = result && !snow ? Component.literal((seat.net > 0 ? "+" : seat.net < 0 ? "−" : "±") + CasinoChips.format(Math.abs(seat.net))) : null;
            int paid = seat.net > 0 ? 0xFFFFD54F : seat.net < 0 ? 0xFFFF8A80 : 0xFFFFFFFF;
            if (s == me) {
                double[] p = ChinchiroTable.seatPoint(s, 0, 0);
                double y = SeotdaTable.TOP + 0.2;
                if (t != null) label(f, t, p[0], y, p[1], 0.0092f, color);
                if (net != null) label(f, net, p[0], y + 0.12, p[1], 0.0145f, paid);
            } else {
                // 남의 것은 띄운 패 바로 아래에
                if (net != null) t = t == null ? net.copy().withColor(paid) : t.copy().withColor(color).append(Component.literal("  ")).append(net.copy().withColor(paid));
                if (t != null) under(f, s, t, -0.012, 0.0062f, color);
            }
        }
        label(f, SeotdaClient.status(be, (long) f.time()), ChinchiroTable.SNOW_X, BlackjackTable.HAT_TOP + 0.22, ChinchiroTable.SNOW_Z, result ? 0.018f : 0.015f,
                result ? 0xFFFFD54F : be.phase == SeotdaBlockEntity.OPEN || be.deciding() >= 0 ? 0xFFFFE9A8 : 0xFFFFFFFF);
    }

    static int handColor(int[] c) {
        if (c[0] < 0 || c[1] < 0) return 0xFFFFFFFF;
        int s = SeotdaRules.score(c[0], c[1]);
        return s >= 99 ? 0xFFFF9A3C : s > 80 ? 0xFFFFD54F : s >= 65 ? 0xFF9FE0B0 : SeotdaRules.special(c[0], c[1]) != SeotdaRules.PLAIN ? 0xFF9FD0FF : 0xFFFFFFFF;
    }
}
