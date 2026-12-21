package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.BaccaratBlockEntity;
import dev.newyear.countdown.casino.BaccaratRules;
import dev.newyear.countdown.casino.BaccaratTable;
import dev.newyear.countdown.casino.BlackjackRules;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.CasinoChips;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * 바카라 테이블 렌더러: 반달 테이블(BaccaratTable.PARTS)·펠트, 눈사람 딜러, 두 손의 카드(엎어서 날아오고, 가까운 끝부터 말아 올리며 쪼고, 그대로 뒤집힌다),
 * 칸마다 사람들의 칩 더미, 가운데 버튼, 전적판(큰길), 손 위의 합.
 */
public class BaccaratRenderer extends CasinoTableRenderer<BaccaratBlockEntity> {
    static final Identifier FELT = ModReg.id("textures/entity/casino/baccarat_felt.png");
    /** 쪼는 동안의 카드 앞면: 배치는 cards.png 와 같고, 귀퉁이의 끗수가 없다 (손가락으로 가린 셈: 무늬의 자리로 짐작한다). */
    static final Identifier SQUEEZE = ModReg.id("textures/entity/casino/cards_squeeze.png");
    /** 전적판의 표시: 동그라미 · 빗금(타이) · 점(페어), 한 칸 16px. */
    private static final Identifier ROAD = ModReg.id("textures/entity/casino/baccarat_road.png");
    static final int[] SIDE_COLOR = {0xFF5B9BF0, 0xFFF0626C, 0xFF5CC98A, 0xFF5B9BF0, 0xFFF0626C};
    private static final int GOLD = 0xFFE8C46A;

    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, BaccaratTable.PARTS)));
    private static final GeoBuffers.Part SNOW_HEAD = new GeoBuffers.Part(p -> parts(p, BaccaratTable.HEAD));

    public BaccaratRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        ghost(buffers, m, argb, BaccaratTable.PARTS, BaccaratTable.HEAD);
    }

    @Override
    void draw(BaccaratBlockEntity be, Frame f) {
        f.buffers().mesh(STATIC.get(), f.m(), f.light());
        RouletteRenderer.quadUp(f.buffers().getBuffer(RenderTypes.entityCutout(FELT)), f.m().last(), (float) BlackjackTable.FX0, (float) BlackjackTable.FZ0,
                (float) BlackjackTable.FX1, (float) BlackjackTable.FZ1, (float) BaccaratTable.TOP + 0.0005f, 0, 0, 1, 1, 0xFFFFFFFF, f.light());
        drawSnowman(be, f);
        if (f.dist() < 48) {
            BaccaratClient.Hover h = BaccaratClient.hover();
            if (h != null && !h.pos().equals(be.getBlockPos())) h = null;
            drawDiscards(be, f);
            drawZones(be, f, h);
            drawCards(be, f);
            drawBets(be, f);
            drawButtons(be, f, h);
        }
        if (f.dist() < 24) {
            drawFeltText(f);
            drawBoard(be, f);
        }
        if (f.dist() < 16) drawLabels(be, f);
    }

    // ------------------------------------------------------------------ 눈사람 딜러

    /** 가장 최근에 놓인 카드 {x, z, 시각} 와, 딜러가 가장 최근에 뒤집은 카드 (없으면 null). */
    private static double[] latest(BaccaratBlockEntity be, double time, boolean opened) {
        double[] best = null;
        for (int s = 0; s < 2; s++) {
            if (opened && be.squeezer[s] != null) continue;
            for (int k = 0; k < be.cards[s].size(); k++) {
                long t = opened ? be.openAt[s][k] : be.dealtAt[s][k];
                if (t == BaccaratBlockEntity.NEVER || t > time + 3 || best != null && t <= best[2]) continue;
                double[] p = BaccaratTable.cardPos(s, k);
                best = new double[]{p[0], p[1], t};
            }
        }
        return best;
    }

    private static void drawSnowman(BaccaratBlockEntity be, Frame f) {
        double time = f.time(), sx = BlackjackTable.SHOULDER_X, sy = BlackjackTable.SHOULDER_Y, sz = BaccaratTable.SNOW_Z + 0.02;
        double[] deal = latest(be, time, false), open = latest(be, time, true);
        double[] look = be.phase == BaccaratBlockEntity.OPEN ? idleLook(f, BaccaratTable.SNOW_X, BaccaratTable.SNOW_Z)
                : be.phase == BaccaratBlockEntity.REVEAL ? new double[]{(be.turn == BaccaratRules.PLAYER ? -1 : 1) * 0.5, BaccaratTable.CARD_Z} : new double[]{0, BaccaratTable.CARD_Z};
        if (deal != null && time - deal[2] < 12) look = deal;
        snowHead(be, f, SNOW_HEAD, BaccaratTable.SNOW_X, BaccaratTable.SNOW_Z, look, 0, 0);

        double[] restL = {0.72, -0.5, 0.48}, restR = {-0.72, -0.5, 0.48}, left = restL, right = restR;
        if (be.phase == BaccaratBlockEntity.SHUFFLE) {
            double w = Math.sin(time * 0.9);
            left = new double[]{-0.25, -0.35 + 0.25 * w, 0.95};
            right = new double[]{0.25, -0.35 - 0.25 * w, 0.95};
            VertexConsumer cards = f.buffers().getBuffer(RenderTypes.entityCutout(BlackjackRenderer.CARDS));
            for (int side = -1; side <= 1; side += 2) for (int k = 0; k < 7; k++) {
                double lift = Math.max(0, side * w) * 0.05 * k / 7.0;
                card(cards, f, side * 0.15, BaccaratTable.TOP + 0.002 + k * 0.004 + lift, BaccaratTable.CARD_Z, Math.PI / 2, Math.PI, BlackjackRules.HIDDEN);
            }
        }
        if (deal != null && time - deal[2] > -3 && time - deal[2] < BaccaratBlockEntity.FLY + 6) {
            double u = time - deal[2];
            double[] toShoe = BlackjackRenderer.dir(sx, sy, sz, BaccaratTable.MOUTH_X, BaccaratTable.MOUTH_Y, BaccaratTable.MOUTH_Z);
            double[] toCard = BlackjackRenderer.dir(sx, sy, sz, deal[0], BaccaratTable.TOP + 0.1, deal[1]);
            left = u < 0 ? toShoe : u < BaccaratBlockEntity.FLY ? BlackjackRenderer.lerp3(toShoe, toCard, u / 3.0) : BlackjackRenderer.lerp3(toCard, restL, (u - BaccaratBlockEntity.FLY) / 6.0);
        }
        if (open != null && time - open[2] > -3 && time - open[2] < 14) {
            double u = time - open[2];
            double[] to = BlackjackRenderer.dir(-sx, sy, sz, open[0], BaccaratTable.TOP + 0.05, open[1]);
            right = u < 0 ? BlackjackRenderer.lerp3(restR, to, (u + 3) / 3) : u < 7 ? to : BlackjackRenderer.lerp3(to, restR, (u - 7) / 7.0);
        }
        BlackjackRenderer.arm(f.solid(), f.m(), sx, sy, sz, left, f.light());
        BlackjackRenderer.arm(f.solid(), f.m(), -sx, sy, sz, right, f.light());
    }

    // ------------------------------------------------------------------ 카드

    private static void card(VertexConsumer vc, Frame f, double x, double y, double z, double yaw, double flip, int card) {
        BlackjackRenderer.card(vc, f.m(), x, y, z, yaw, flip, card, f.light(), BaccaratTable.CARD_W, BaccaratTable.CARD_H);
    }

    private static void drawDiscards(BaccaratBlockEntity be, Frame f) {
        if (be.discards <= 0) return;
        double h = Math.min(0.05, be.discards * 0.0004), hw = BaccaratTable.CARD_H / 2, hd = BaccaratTable.CARD_W / 2, y = BaccaratTable.TOP + 0.006;
        BlackjackRenderer.box(f.solid(), f.m(), BaccaratTable.DISCARD_X - hw, y, BaccaratTable.DISCARD_Z - hd, BaccaratTable.DISCARD_X + hw, y + h, BaccaratTable.DISCARD_Z + hd,
                BlackjackTable.CARD_EDGE, f.light());
        card(f.buffers().getBuffer(RenderTypes.entityCutout(BlackjackRenderer.CARDS)), f, BaccaratTable.DISCARD_X, y + h + 0.0006, BaccaratTable.DISCARD_Z, Math.PI / 2, Math.PI, BlackjackRules.HIDDEN);
    }

    /** 쪼은 정도 (0 ~ PEEL): 서버가 알려 준 값까지 네 틱에 걸쳐 부드럽게. */
    static double peel(BaccaratBlockEntity be, double time) {
        return be.peel == 0 ? 0 : be.peel - 1 + Mth.clamp((time - be.peelAt) / 4, 0, 1);
    }

    /** 카드의 가까운 끝에서 말려 올라간 길이 (카드 길이에 대한 비율). */
    static double curl(double peel) {
        return peel <= 0 ? 0 : 0.09 * Math.min(1, peel) + peel * 0.078;
    }

    private static void drawCards(BaccaratBlockEntity be, Frame f) {
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityCutout(BlackjackRenderer.CARDS));
        double time = f.time(), clear = be.phase == BaccaratBlockEntity.RESULT ? (time - (be.phaseEnd - BaccaratBlockEntity.CLEAR_TICKS)) / BaccaratBlockEntity.CLEAR_TICKS : 0;
        if (clear >= 1) return;
        for (int s = 0; s < 2; s++) {
            for (int k = 0; k < be.cards[s].size(); k++) {
                int c = be.cards[s].get(k);
                double[] p = BaccaratTable.cardPos(s, k);
                double y = BaccaratTable.TOP + 0.0014, u = (time - be.dealtAt[s][k]) / BaccaratBlockEntity.FLY;
                if (u < 0) continue;
                if (u < 1) {
                    double e = BlackjackRenderer.ease(u);
                    card(vc, f, Mth.lerp(e, BaccaratTable.MOUTH_X, p[0]), Mth.lerp(e, BaccaratTable.MOUTH_Y, y) + Math.sin(Math.PI * u) * 0.09, Mth.lerp(e, BaccaratTable.MOUTH_Z, p[1]),
                            p[2] * e, Math.PI, BlackjackRules.HIDDEN);
                    continue;
                }
                if (clear > 0) {
                    // 버린 카드 통으로 미끄러지며 엎어진다
                    double e = BlackjackRenderer.ease(clear);
                    card(vc, f, Mth.lerp(e, p[0], BaccaratTable.DISCARD_X), y + Math.sin(Math.PI * clear) * 0.07 + k * 0.001, Mth.lerp(e, p[1], BaccaratTable.DISCARD_Z),
                            Mth.lerp(e, p[2], Math.PI / 2), Math.PI * Mth.clamp(clear * 2, 0, 1), c);
                    continue;
                }
                double open = be.openAt[s][k] == BaccaratBlockEntity.NEVER ? -1 : (time - be.openAt[s][k]) / BaccaratBlockEntity.FLIP;
                boolean side = k == 2;
                if (open >= 1) {
                    card(vc, f, p[0], y, p[1], p[2], 0, c);
                } else if (open >= 0) {
                    // 접힌 데서 이어서 끝까지 넘긴다: 다 넘어가면 제자리의 앞면이 된다
                    double e = FarkleRenderer.smooth(open), from = curl(be.openFrom), r = Mth.lerp(e, 0.02, 0.004), len = side ? BaccaratTable.CARD_W : BaccaratTable.CARD_H;
                    double full = len + Math.PI * r, c0 = Mth.lerp(e, from * len, full);
                    peeled(vc, f, p[0], y + Math.sin(Math.PI * open) * 0.05, p[1] + full * e, side, c, c0, r);
                } else if (k == be.peeling() && s == be.turn && be.peel > 0) {
                    double len = side ? BaccaratTable.CARD_W : BaccaratTable.CARD_H;
                    peeled(f.buffers().getBuffer(RenderTypes.entityCutout(SQUEEZE)), f, p[0], y, p[1], side, c, curl(peel(be, time)) * len, 0.02);
                } else card(vc, f, p[0], y, p[1], p[2], Math.PI, BlackjackRules.HIDDEN);
            }
        }
    }

    /**
     * 엎은 카드를 앞에서부터 말아 올린 모습: 가까운 끝에서 c 만큼이 반지름 r 로 말려 뒤로 넘어가고, 넘어간 자리에 앞면이 보인다.
     * side = 가로로 눕힌 셋째 장 (긴 변을 말아 올린다). 다 넘기면(c = 길이 + πr) 바로 선 앞면이 된다.
     */
    private static void peeled(VertexConsumer vc, Frame f, double x, double y, double z, boolean side, int card, double c, double r) {
        double len = side ? BaccaratTable.CARD_W : BaccaratTable.CARD_H, wide = side ? BaccaratTable.CARD_H : BaccaratTable.CARD_W;
        float[] face = BlackjackRenderer.uv(card), back = BlackjackRenderer.uv(BlackjackRules.HIDDEN);
        int n = 20;
        double[] a = fold(0, len, c, r);
        for (int i = 0; i < n; i++) {
            double s0 = i / (double) n, s1 = (i + 1) / (double) n;
            double[] b = fold(s1 * len, len, c, r);
            strip(vc, f, x, y, z, wide / 2, a, b, s0, s1, side, back, false);
            strip(vc, f, x, y, z, wide / 2, a, b, s0, s1, side, face, true);
            a = b;
        }
    }

    /** 가까운 끝에서 s 만큼 떨어진 점 {z, y, 뒷면 법선의 z, y}. */
    private static double[] fold(double s, double len, double c, double r) {
        if (s >= c) return new double[]{len / 2 - s, 0, 0, 1};
        double a = (c - s) / r, zc = len / 2 - c;
        if (a >= Math.PI) return new double[]{zc - (c - s - Math.PI * r), 2 * r, 0, -1};
        return new double[]{zc + r * Math.sin(a), r * (1 - Math.cos(a)), -Math.sin(a), Math.cos(a)};
    }

    private static void strip(VertexConsumer vc, Frame f, double x, double y, double z, double hw, double[] a, double[] b, double s0, double s1, boolean side, float[] uv, boolean face) {
        int way = face ? -1 : 1;
        // 뒷면은 (왼쪽 s0, 오른쪽 s0, 오른쪽 s1, 왼쪽 s1), 앞면은 거꾸로 감는다
        for (int i = 0; i < 4; i++) {
            int k = face ? 3 - i : i;
            boolean right = k == 1 || k == 2, far = k >= 2;
            double[] p = far ? b : a;
            double q = right ? 1 : 0, t = far ? s1 : s0, u, v;
            if (side) {
                u = face ? 1 - t : t;
                v = q;
            } else {
                u = q;
                v = face ? t : 1 - t;
            }
            float nz = (float) (p[2] * way), ny = (float) (p[3] * way);
            vc.addVertex(f.m().last(), (float) (x + (right ? hw : -hw)), (float) (y + p[1] + ny * 0.0004), (float) (z + p[0] + nz * 0.0004)).setColor(0xFFFFFFFF)
                    .setUv((float) Mth.lerp(u, uv[0], uv[2]), (float) Mth.lerp(v, uv[1], uv[3])).setOverlay(OverlayTexture.NO_OVERLAY).setLight(f.light()).setNormal(f.m().last(), 0, ny, nz);
        }
    }

    // ------------------------------------------------------------------ 칸·칩

    private static void fill(Frame f, int zone, int argb) {
        double y0 = BaccaratTable.TOP + 0.0010, y1 = y0 + 0.0003;
        VertexConsumer vc = f.glow();
        if (zone == BaccaratRules.TIE) {
            BlackjackRenderer.box(vc, f.m(), -BaccaratTable.TIE_X, y0, BaccaratTable.ZONE_Z0, BaccaratTable.TIE_X, y1, BaccaratTable.TIE_Z1, argb, FULL_BRIGHT);
        } else if (zone > BaccaratRules.TIE) {
            boolean left = zone == BaccaratRules.PLAYER_PAIR;
            BlackjackRenderer.box(vc, f.m(), left ? -BaccaratTable.TIE_X : 0.012, y0, BaccaratTable.PAIR_Z0, left ? -0.012 : BaccaratTable.TIE_X, y1, BaccaratTable.PAIR_Z1, argb, FULL_BRIGHT);
        } else {
            int n = 40;
            double w = (BaccaratTable.BIG_X1 - BaccaratTable.BIG_X0) / n;
            for (int i = 0; i < n; i++) {
                double x = BaccaratTable.BIG_X0 + i * w, z = BaccaratTable.zoneEnd(x + w / 2);
                if (z <= BaccaratTable.ZONE_Z0) continue;
                double x0 = zone == BaccaratRules.PLAYER ? -x - w : x;
                BlackjackRenderer.box(vc, f.m(), x0, y0, BaccaratTable.ZONE_Z0, x0 + w, y1, z, argb, FULL_BRIGHT);
            }
        }
    }

    private static void drawZones(BaccaratBlockEntity be, Frame f, BaccaratClient.Hover h) {
        double wave = 0.5 + 0.5 * Math.sin(f.time() / 4.0);
        if (be.phase == BaccaratBlockEntity.RESULT) {
            for (int z = 0; z < BaccaratRules.ZONES; z++) if (BaccaratClient.won(be, z)) fill(f, z, (int) (50 + 70 * wave) << 24 | 0xFFE9A8);
        } else if (h != null && be.phase == BaccaratBlockEntity.OPEN && h.zone() == BaccaratBlockEntity.ZONE) fill(f, h.a(), (int) (36 + 30 * wave) << 24 | 0xFFE9A8);
        int k = be.peeling();
        if (k >= 0 && BaccaratClient.isMe(be.squeezer[be.turn])) {
            // 내가 쪼을 카드: 둘레가 빛난다
            double[] c = BaccaratTable.cardPos(be.turn, k);
            double hw = (k == 2 ? BaccaratTable.CARD_H : BaccaratTable.CARD_W) / 2 + 0.012, hd = (k == 2 ? BaccaratTable.CARD_W : BaccaratTable.CARD_H) / 2 + 0.012, y = BaccaratTable.TOP + 0.0008;
            BlackjackRenderer.box(f.glow(), f.m(), c[0] - hw, y, c[1] - hd, c[0] + hw, y + 0.0003, c[1] + hd, (int) (90 + 110 * wave) << 24 | 0xFFE9A8, FULL_BRIGHT);
        }
    }

    private static int[] order(long value) {
        return RouletteRenderer.stackOrder(CasinoChips.breakdown(value), 14);
    }

    private void drawBets(BaccaratBlockEntity be, Frame f) {
        boolean result = be.phase == BaccaratBlockEntity.RESULT;
        double since = f.time() - be.settledAt, clear = result ? (f.time() - (be.phaseEnd - BaccaratBlockEntity.CLEAR_TICKS)) / BaccaratBlockEntity.CLEAR_TICKS : 0;
        if (clear >= 1) return;
        for (BaccaratBlockEntity.Bet b : be.bets) {
            int owner = 0xFF000000 | RouletteRenderer.ownerColor(b.player);
            int[] order = RouletteRenderer.stackOrder(b.chips, 14);
            long value = b.value(), back = result ? BaccaratRules.returned(b.zone, value, be.cards[0], be.cards[1]) : value;
            if (back == 0) {
                // 진 칩은 딜러의 칩 받침 쪽으로 쓸려 간다
                double u = Mth.clamp((since - 6) / 18.0, 0, 1);
                if (u >= 1) continue;
                double e = BlackjackRenderer.ease(u);
                int alpha = (int) (255 * (1 - u));
                BlackjackRenderer.stack(alpha < 255 ? f.glow() : f.solid(), f.m(), Mth.lerp(e * 0.85, b.x, 0), Mth.lerp(e * 0.85, b.z, BlackjackTable.RACK_Z1), order, null, owner, f.light(), alpha);
                continue;
            }
            double[] lift = null;
            double drop = f.time() - b.at;
            if (drop >= 0 && drop < 5 && order.length > 0) {
                lift = new double[order.length];
                lift[order.length - 1] = Math.pow(1 - drop / 5.0, 2) * 0.35;
            }
            BlackjackRenderer.stack(f.solid(), f.m(), b.x, b.z, order, lift, owner, f.light(), 255);
            if (back > value && since > 6) {
                // 딴 칩: 딜러의 칩 받침에서 미끄러져 와 앞에 놓인다
                double u = BlackjackRenderer.ease((since - 6) / 14.0);
                BlackjackRenderer.stack(f.solid(), f.m(), Mth.lerp(u, 0, b.x + 0.03), Mth.lerp(u, BlackjackTable.RACK_Z1, b.z + 0.1), order(back - value), null, 0, f.light(), 255);
            }
        }
    }

    // ------------------------------------------------------------------ 버튼·글

    private void drawButtons(BaccaratBlockEntity be, Frame f, BaccaratClient.Hover h) {
        if (be.phase != BaccaratBlockEntity.OPEN) return;
        int hot = h != null && h.zone() == BaccaratBlockEntity.BUTTON ? h.a() : -1;
        boolean staked = BaccaratClient.myStake(be) > 0, voted = BaccaratClient.voted(be);
        int n = be.bettors().size();
        Component deal = n > 1 ? Component.translatable("casino.newyearcountdown.baccarat.btn.deal_n", be.voted(), n) : Component.translatable("casino.newyearcountdown.baccarat.btn.deal");
        button(f, 0, BaccaratTable.TOP, BaccaratTable.BTN_Z[0], 0, BaccaratTable.BTN_W, BaccaratTable.BTN_D, deal, 0xFF2F8A55, 0xFFFFFFFF, hot == 0, !staked || voted, staked);
        long again = BaccaratClient.myAgain(be);
        if (again > 0 && !staked) button(f, 0, BaccaratTable.TOP, BaccaratTable.BTN_Z[1], 0, BaccaratTable.BTN_W, BaccaratTable.BTN_D,
                Component.translatable("casino.newyearcountdown.baccarat.btn.again"), 0xFF3A6EB2, 0xFFFFFFFF, hot == 1, false, false);
    }

    private void drawFeltText(Frame f) {
        double y = BaccaratTable.TOP + 0.0014;
        for (int z = 0; z < BaccaratRules.ZONES; z++) {
            double[] p = BaccaratTable.zoneLabel(z);
            boolean big = z < BaccaratRules.TIE;
            Component name = BaccaratBlockEntity.zoneName(z).copy().withStyle(ChatFormatting.BOLD), odds = Component.literal(BaccaratRules.PAYOUT[z] + " : 1");
            if (big) {
                flat(f, name, p[0], y, p[1], 0, 0.0115f, 0xFFFFFFFF, 0.9, 1.8f);
                flat(f, z == BaccaratRules.BANKER ? Component.translatable("casino.newyearcountdown.baccarat.felt.six") : odds, p[0], y, p[1] + 0.155, 0, 0.0062f, GOLD, 0.9, 1.8f);
            } else {
                double room = z == BaccaratRules.TIE ? 0.62 : 0.31;
                flat(f, Component.empty().append(name).append(Component.literal("  ")).append(odds.copy().withColor(GOLD & 0xFFFFFF)), p[0], y, p[1], 0, z == BaccaratRules.TIE ? 0.0092f : 0.0062f, 0xFFFFFFFF, room, 1.6f);
            }
        }
        // 카드 자리 앞의 이름
        for (int s = 0; s < 2; s++)
            flat(f, BaccaratBlockEntity.zoneName(s), (s == 0 ? -1 : 1) * (BaccaratTable.HAND_X0 + BaccaratTable.HAND_X1) / 2, y, BaccaratTable.HAND_Z1 + 0.034, 0, 0.0056f, SIDE_COLOR[s], 0.7, 1.5f);
    }

    static final int ROAD_ROWS = 6, ROAD_COLS = 20;
    private static final double CELL = 0.0875;

    /** 전적판: 제목, 큰길(플레이어 파랑·뱅커 빨강, 빗금 = 타이, 점 = 페어), 이긴 횟수. */
    private void drawBoard(BaccaratBlockEntity be, Frame f) {
        double x0 = BaccaratTable.BOARD_X0 + 0.045, x1 = BaccaratTable.BOARD_X1 - 0.045, top = BaccaratTable.BOARD_Y1 - 0.045, z = BaccaratTable.BOARD_Z + 0.0014;
        upright(f, Component.translatable("casino.newyearcountdown.baccarat.board.title").withStyle(ChatFormatting.BOLD), x0, top, z, 0.0092f, GOLD, -1, 0.8);
        int[] n = new int[3];
        for (int h : be.history) n[BaccaratRules.recordWinner(h)]++;
        double cx = x1;
        for (int w = 2; w >= 0; w--) {
            Component c = Component.translatable("casino.newyearcountdown.baccarat.board.count." + BaccaratRules.ZONE_IDS[w], n[w]);
            upright(f, c, cx, top - 0.004, z, 0.008f, SIDE_COLOR[w], 1, 0.4);
            cx -= GeoBuffers.width(font, c) * 0.008 + 0.05;
        }
        double gx = (BaccaratTable.BOARD_X0 + BaccaratTable.BOARD_X1 - ROAD_COLS * CELL) / 2, gy = top - 0.125;
        VertexConsumer vc = f.solid();
        for (int i = 0; i <= ROAD_COLS; i++) BlackjackRenderer.box(vc, f.m(), gx + i * CELL - 0.0012, gy - ROAD_ROWS * CELL, z - 0.0008, gx + i * CELL + 0.0012, gy, z - 0.0004, 0xFF33404E, FULL_BRIGHT);
        for (int j = 0; j <= ROAD_ROWS; j++) BlackjackRenderer.box(vc, f.m(), gx, gy - j * CELL - 0.0012, z - 0.0007, gx + ROAD_COLS * CELL, gy - j * CELL + 0.0012, z - 0.0003, 0xFF33404E, FULL_BRIGHT);
        List<BaccaratRules.Cell> road = BaccaratRules.road(be.history, ROAD_ROWS);
        int last = 0;
        for (BaccaratRules.Cell c : road) last = Math.max(last, c.col());
        int skip = Math.max(0, last - ROAD_COLS + 1);
        VertexConsumer marks = f.buffers().getBuffer(RenderTypes.entityCutout(ROAD));
        for (int i = 0; i < road.size(); i++) {
            BaccaratRules.Cell c = road.get(i);
            if (c.col() < skip) continue;
            double x = gx + (c.col() - skip) * CELL, y = gy - (c.row() + 1) * CELL;
            boolean fresh = i == road.size() - 1 && f.time() - be.settledAt < 60 && Math.sin(f.time() * 0.5) < 0;
            if (fresh) continue;
            mark(marks, f, x + 0.006, y + 0.006, CELL - 0.012, z, 0, SIDE_COLOR[c.winner()]);
            if (c.ties() > 0) mark(marks, f, x + 0.006, y + 0.006, CELL - 0.012, z + 0.0004, 1, SIDE_COLOR[BaccaratRules.TIE]);
            if (c.playerPair()) mark(marks, f, x + CELL - 0.034, y + 0.002, 0.032, z + 0.0008, 2, SIDE_COLOR[0]);
            if (c.bankerPair()) mark(marks, f, x + 0.002, y + CELL - 0.034, 0.032, z + 0.0008, 2, SIDE_COLOR[1]);
        }
        Component foot = be.history.isEmpty() ? Component.translatable("casino.newyearcountdown.baccarat.board.empty") : Component.translatable("casino.newyearcountdown.baccarat.board.foot");
        upright(f, foot, (x0 + x1) / 2, gy - ROAD_ROWS * CELL - 0.045, z, 0.0062f, 0xFF9FB0C2, 0, x1 - x0);
    }

    private static void mark(VertexConsumer vc, Frame f, double x, double y, double size, double z, int col, int argb) {
        float u0 = col / 3f, u1 = (col + 1) / 3f, xa = (float) x, xb = (float) (x + size), ya = (float) y, yb = (float) (y + size);
        PoseStack.Pose e = f.m().last();
        FarkleRenderer.corner(vc, e, xa, ya, (float) z, u0, 1, argb, FULL_BRIGHT, 0, 0, 1);
        FarkleRenderer.corner(vc, e, xb, ya, (float) z, u1, 1, argb, FULL_BRIGHT, 0, 0, 1);
        FarkleRenderer.corner(vc, e, xb, yb, (float) z, u1, 0, argb, FULL_BRIGHT, 0, 0, 1);
        FarkleRenderer.corner(vc, e, xa, yb, (float) z, u0, 0, argb, FULL_BRIGHT, 0, 0, 1);
    }

    private void drawLabels(BaccaratBlockEntity be, Frame f) {
        boolean result = be.phase == BaccaratBlockEntity.RESULT;
        for (int s = 0; s < 2; s++) {
            Component t = BaccaratClient.total(be, s, f.time());
            if (t == null) continue;
            boolean won = result && BaccaratClient.won(be, s);
            label(f, t, (s == 0 ? -1 : 1) * BaccaratTable.CARD_X0, BaccaratTable.TOP + 0.27, BaccaratTable.CARD_Z, won ? 0.0155f : 0.0135f, won ? 0xFFFFD54F : SIDE_COLOR[s], s == 0 ? 1 : -1);
        }
        if (f.dist() < 11 && be.bets.size() <= 16) {
            for (BaccaratBlockEntity.Bet b : be.bets) {
                double y = BaccaratTable.TOP + 0.075 + Math.min(14, RouletteRenderer.stackOrder(b.chips, 14).length) * RouletteRenderer.CT * 0.78;
                long value = b.value(), back = result ? BaccaratRules.returned(b.zone, value, be.cards[0], be.cards[1]) : value;
                if (result && back == 0) continue;
                label(f, Component.literal(back > value ? "+" + CasinoChips.format(back - value) : CasinoChips.format(value)), b.x, y, b.z, back > value ? 0.0085f : 0.0065f,
                        back > value ? 0xFFFFD54F : 0xFF000000 | RouletteRenderer.ownerColor(b.player));
            }
        }
        label(f, BaccaratClient.shortStatus(be, (long) f.time()), BaccaratTable.SNOW_X, BlackjackTable.HAT_TOP + 0.22, BaccaratTable.SNOW_Z, result ? 0.018f : 0.015f,
                result ? 0xFFFFD54F : be.phase == BaccaratBlockEntity.OPEN ? 0xFFFFE9A8 : 0xFFFFFFFF);
    }
}
