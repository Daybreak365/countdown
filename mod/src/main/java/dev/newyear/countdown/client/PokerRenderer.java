package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.PokerBlockEntity;
import dev.newyear.countdown.casino.PokerRules;
import dev.newyear.countdown.casino.PokerTable;
import dev.newyear.countdown.casino.RouletteTable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 포커 테이블 렌더러: 타원 테이블(PokerTable.PARTS)·펠트 그림·펠트 글, 눈사람 딜러(차례인 자리를 보고 카드 더미에서 카드를 던진다),
 * 카드(더미에서 날아와 자리·가운데·딜러 앞에 놓이고, 내 카드와 공개된 카드는 앞면, 폴드하면 버린 카드 통으로),
 * 칩(자리마다 스택, 이번 줄 베팅, 줄이 끝나면 팟으로 모이고, 판이 끝나면 이긴 사람에게), 딜러 버튼, 내 차례 버튼, 규칙판 글,
 * 난간 위 이름·스택, 자리 위 마지막 동작·족보·받은 칩, 눈사람 위 진행.
 */
public class PokerRenderer implements BlockEntityRenderer<PokerBlockEntity, BeState<PokerBlockEntity>> {
    static final Identifier WHITE = JjanTableRenderer.WHITE;
    static final Identifier FELT = ModReg.id("textures/entity/casino/poker_felt.png");
    static final Identifier CARDS = BlackjackRenderer.CARDS;
    private static final int FULL_BRIGHT = 0xF000F0;
    /** 버튼 색 (동작 순서: 폴드 체크 콜 베팅 레이즈 올인 딜 혼자 카지노폴드 카지노콜). */
    private static final int[] BUTTON = {0xFFB23A3A, 0xFF4F7A68, 0xFF2F8A55, 0xFFD2A33A, 0xFFD2A33A, 0xFF7A58B0, 0xFF2F8A55, 0xFF3A6EB2, 0xFFB23A3A, 0xFF2F8A55};
    private static final int[] BUTTON_INK = {0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF2A1A08, 0xFF2A1A08, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF};

    /** 움직이지 않는 부분 (처음 그릴 때 한 번 만든다). */
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(PokerRenderer::drawStatic));

    private final Font font;
    private static final Map<BlockPos, float[]> HEAD = new HashMap<>();

    public PokerRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.font();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 80;
    }

    @Override
    public BeState<PokerBlockEntity> createRenderState() {
        return new BeState<>();
    }

    @Override
    public void extractRenderState(PokerBlockEntity be, BeState<PokerBlockEntity> state, float partialTicks, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, camera, breakProgress);
        state.be = be;
        state.partialTicks = partialTicks;
    }

    @Override
    public void submit(BeState<PokerBlockEntity> state, PoseStack m, SubmitNodeCollector collector, CameraRenderState camera) {
        PokerBlockEntity be = state.be;
        Level world = be == null ? null : be.getLevel();
        if (world == null) return;
        GeoBuffers buffers = new GeoBuffers();
        double time = world.getGameTime() + state.partialTicks;
        int light = LightCoordsUtil.getLightCoords(world, be.getBlockPos().above());
        float yaw = be.facing().toYRot();
        double dist = camera.pos.distanceTo(Vec3.atCenterOf(be.getBlockPos()));
        CasinoHud.seen(be.getBlockPos(), dist);
        if (!GeoBuffers.inView(camera, be.getBlockPos())) return;
        Vec3 camLocal = be.local(camera.pos);

        m.pushPose();
        m.translate(0.5, 0, 0.5);
        m.rotate(Axis.YP.rotationDegrees(-yaw));
        buffers.mesh(STATIC.get(), m, light);
        drawFelt(buffers, m, light);
        drawSnowman(buffers, m, light, be, time, camLocal);
        if (dist < 48) {
            VertexConsumer cards = buffers.getBuffer(RenderTypes.entityCutout(CARDS));
            drawDeckAndDiscards(buffers, cards, m, light, be);
            drawBoard(buffers, cards, m, light, be, time);
            drawDealer(cards, m, light, be, time);
            drawSeatCards(cards, m, light, be, time);
            drawChips(buffers, m, light, be, time);
            drawDealerButton(buffers, m, light, be);
            PokerClient.Hover hover = PokerClient.hover();
            boolean hovered = hover != null && hover.pos().equals(be.getBlockPos());
            drawButtons(buffers, m, be, time, hovered ? hover : null);
            if (hovered) drawHover(buffers, m, be, hover, time);
        }
        if (dist < 20) {
            drawFeltText(buffers, m, be);
            drawSign(buffers, m, be);
            drawNames(buffers, m, be);
        }
        if (dist < 16) drawLabels(buffers, m, camera, yaw, be, time);
        m.popPose();
        buffers.flush(collector);
    }

    // ------------------------------------------------------------------ 테이블

    static void drawStatic(BellModel.Painter p) {
        for (RouletteTable.Part part : PokerTable.PARTS) {
            p.setTranslucent(part.translucent());
            p.use(RouletteRenderer.tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
        p.setTranslucent(false);
    }

    private static void drawFelt(GeoBuffers buffers, PoseStack m, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(FELT));
        RouletteRenderer.quadUp(vc, m.last(), (float) PokerTable.FX0, (float) PokerTable.FZ0, (float) PokerTable.FX1, (float) PokerTable.FZ1,
                (float) PokerTable.TOP + 0.0005f, 0, 0, 1, 1, 0xFFFFFFFF, light);
    }

    /** 설치 홀로그램: 테이블 조각 전부, 펠트 판, 눈사람 머리. */
    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        BellModel.Painter p = new BellModel.Painter(buffers, m, FULL_BRIGHT, argb);
        drawStatic(p);
        for (RouletteTable.Part part : PokerTable.HEAD) {
            p.use(RouletteRenderer.tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
        p.use(WHITE, PokerTable.FELT);
        for (double[] r : PokerTable.eRows(PokerTable.A_IN, PokerTable.B_IN, 0, 0, 1.0 / 8))
            p.box((float) r[0], (float) PokerTable.TOP - 0.01f, (float) r[1], (float) r[2], (float) PokerTable.TOP, (float) r[3]);
    }

    // ------------------------------------------------------------------ 눈사람

    /** 가장 최근에 놓인 카드 {x, z, 놓인 시각} (없으면 null). */
    private static double[] lastDeal(PokerBlockEntity be, double time) {
        double[] best = null;
        for (int k = 0; k < be.board.size() && k < be.boardT.size(); k++) {
            long t = be.boardT.get(k);
            if (t <= time + 1 && (best == null || t > best[2])) best = new double[]{PokerTable.boardPos(k)[0], PokerTable.boardPos(k)[1], t};
        }
        for (int k = 0; k < be.dealer.size() && k < be.dealerT.size(); k++) {
            long t = be.dealerT.get(k);
            if (t <= time + 1 && (best == null || t > best[2])) best = new double[]{PokerTable.dealerCard(k)[0], PokerTable.dealerCard(k)[1], t};
        }
        for (int s = 0; s < be.seats.length; s++) {
            PokerBlockEntity.Seat seat = be.seats[s];
            for (int k = 0; k < seat.holeN; k++) {
                long t = seat.holeT[k];
                if (t <= time + 1 && (best == null || t > best[2])) best = new double[]{PokerTable.holePos(s, k)[0], PokerTable.holePos(s, k)[1], t};
            }
        }
        return best;
    }

    private static double[] lookTarget(PokerBlockEntity be, double time, Vec3 cam) {
        int a = be.activeSeat();
        if (a >= 0) return PokerTable.seat(a);
        double[] deal = lastDeal(be, time);
        if (deal != null && time - deal[2] < 14) return new double[]{deal[0], deal[1]};
        if (be.phase == PokerBlockEntity.SHUFFLE || be.phase == PokerBlockEntity.STREET || be.phase == PokerBlockEntity.C_RUNOUT)
            return new double[]{0, PokerTable.BOARD_Z};
        if (be.phase == PokerBlockEntity.RESULT) return new double[]{PokerTable.POT_X, PokerTable.POT_Z};
        if (cam.distanceToSqr(PokerTable.SNOW_X, cam.y, PokerTable.SNOW_Z) < 64) return new double[]{cam.x, cam.z};
        double s = Math.sin(time / 90.0) * 0.9;
        return new double[]{Math.sin(s) * 2, PokerTable.SNOW_Z + Math.cos(s) * 2};
    }

    private void drawSnowman(GeoBuffers buffers, PoseStack m, int light, PokerBlockEntity be, double time, Vec3 cam) {
        double[] t = lookTarget(be, time, cam);
        float target = (float) Mth.clamp(Math.atan2(t[0] - PokerTable.SNOW_X, t[1] - PokerTable.SNOW_Z), -1.35, 1.35);
        float[] head = HEAD.computeIfAbsent(be.getBlockPos().immutable(), k -> new float[]{target, (float) time});
        if (HEAD.size() > 32) HEAD.clear();
        float dt = (float) Mth.clamp(time - head[1], 0, 5);
        head[1] = (float) time;
        head[0] += (target - head[0]) * (1 - (float) Math.exp(-dt * 0.35));
        BellModel.Painter p = new BellModel.Painter(buffers, m, light, 0);
        m.pushPose();
        m.translate(PokerTable.SNOW_X, PokerTable.NECK_Y + Math.sin(time / 22.0) * 0.006, PokerTable.SNOW_Z);
        m.rotate(Axis.YP.rotation(head[0]));
        m.translate(-PokerTable.SNOW_X, -PokerTable.NECK_Y, -PokerTable.SNOW_Z);
        for (RouletteTable.Part part : PokerTable.HEAD) {
            p.use(RouletteRenderer.tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
        m.popPose();

        // 팔: 왼팔(+X, 카드 더미 쪽)은 카드를 집어 던지고, 오른팔은 딜러 카드를 뒤집는다. 섞을 때는 두 팔이 번갈아 오르내린다
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        double sy = PokerTable.SHOULDER_Y, sz = PokerTable.SNOW_Z + 0.02;
        double[] restL = {0.72, -0.5, 0.48}, restR = {-0.72, -0.5, 0.48};
        double[] left = restL, right = restR;
        double[] deal = lastDeal(be, time);
        if (be.phase == PokerBlockEntity.SHUFFLE) {
            double w = Math.sin((time - be.shuffleAt) * 0.9);
            left = new double[]{-0.25, -0.35 + 0.25 * w, 0.95};
            right = new double[]{0.25, -0.35 - 0.25 * w, 0.95};
        } else if (deal != null && time - deal[2] > -4 && time - deal[2] < PokerBlockEntity.FLY + 6) {
            double u = time - deal[2];
            double[] toDeck = BlackjackRenderer.dir(PokerTable.SHOULDER_X, sy, sz, PokerTable.MOUTH_X, PokerTable.MOUTH_Y, PokerTable.MOUTH_Z);
            double[] toCard = BlackjackRenderer.dir(PokerTable.SHOULDER_X, sy, sz, deal[0], PokerTable.TOP + 0.1, deal[1]);
            if (u < 0) left = toDeck;
            else if (u < PokerBlockEntity.FLY) left = BlackjackRenderer.lerp3(toDeck, toCard, Math.min(1, u / 3.0));
            else left = BlackjackRenderer.lerp3(toCard, restL, (u - PokerBlockEntity.FLY) / 6.0);
        }
        double rev = time - be.revealAt;
        if (be.dealerShown && rev > -2 && rev < 14) {
            double[] toHole = BlackjackRenderer.dir(-PokerTable.SHOULDER_X, sy, sz, 0, PokerTable.TOP + 0.05, PokerTable.DEALER_Z);
            right = rev < 8 ? toHole : BlackjackRenderer.lerp3(toHole, restR, (rev - 8) / 6.0);
        }
        BlackjackRenderer.arm(vc, m, PokerTable.SHOULDER_X, sy, sz, left, light);
        BlackjackRenderer.arm(vc, m, -PokerTable.SHOULDER_X, sy, sz, right, light);
        if (be.phase == PokerBlockEntity.SHUFFLE) {
            VertexConsumer cards = buffers.getBuffer(RenderTypes.entityCutout(CARDS));
            double w = Math.sin((time - be.shuffleAt) * 0.9);
            for (int side = -1; side <= 1; side += 2) {
                double lift = Math.max(0, side * w) * 0.05;
                for (int k = 0; k < 6; k++) {
                    BlackjackRenderer.card(cards, m, side * 0.11, PokerTable.TOP + 0.002 + k * 0.004 + lift * k / 6.0, PokerTable.DEALER_Z - 0.18, Math.PI / 2, Math.PI,
                            PokerRules.HIDDEN, light);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 카드

    /** 판이 끝나 카드를 걷는 진행 (0 ~ 1, 아니면 0). */
    private static double clearing(PokerBlockEntity be, double time) {
        if (be.phase != PokerBlockEntity.RESULT) return 0;
        return Mth.clamp((time - (be.phaseEnd - PokerBlockEntity.CLEAR_TICKS)) / PokerBlockEntity.CLEAR_TICKS, 0, 1);
    }

    /**
     * 카드 한 장: 날아오는 중이면 더미 입구에서 목표까지 호를 그리며 오고 (faceUp 이면 반쯤 와서 뒤집힌다),
     * muck (0 ~ 1) 만큼 버린 카드 통으로 미끄러지며 엎어진다.
     */
    private static void flyCard(VertexConsumer vc, PoseStack m, double time, double tx, double ty, double tz, double yaw,
                                boolean faceUp, long dealt, int card, double muck, double flipAt, int light) {
        double u = (time - dealt) / PokerBlockEntity.FLY;
        if (u < 0 || muck >= 1) return;
        double flip = faceUp ? 0 : Math.PI;
        if (faceUp && flipAt > -1e9) {
            double r = (time - flipAt) / 5.0;
            if (r < 1) flip = Math.PI * (1 - Mth.clamp(r, 0, 1));
        }
        double x = tx, y = ty, z = tz, a = yaw;
        if (u < 1) {
            double e = BlackjackRenderer.ease(u);
            x = PokerTable.MOUTH_X + (tx - PokerTable.MOUTH_X) * e;
            z = PokerTable.MOUTH_Z + (tz - PokerTable.MOUTH_Z) * e;
            y = PokerTable.MOUTH_Y + (ty - PokerTable.MOUTH_Y) * e + Math.sin(Math.PI * u) * 0.09;
            a = Math.PI / 2 + (yaw - Math.PI / 2) * e;
            flip = faceUp && flipAt <= -1e9 ? Math.PI * (1 - Mth.clamp((u - 0.25) / 0.6, 0, 1)) : Math.PI;
        }
        if (muck > 0) {
            double e = BlackjackRenderer.ease(muck);
            x += (PokerTable.DISCARD_X - x) * e;
            z += (PokerTable.DISCARD_Z - z) * e;
            y += Math.sin(Math.PI * muck) * 0.05;
            a += (Math.PI / 2 - a) * e;
            flip = flip + (Math.PI - flip) * Mth.clamp(muck * 2, 0, 1);
        }
        BlackjackRenderer.card(vc, m, x, y, z, a, flip, card, light);
    }

    private static void drawDeckAndDiscards(GeoBuffers buffers, VertexConsumer cards, PoseStack m, int light, PokerBlockEntity be) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        double hw = PokerTable.CARD_H / 2, hd = PokerTable.CARD_W / 2;
        // 카드 더미: 판 밖에는 한 벌, 판 도중에는 남은 만큼
        int used = 0;
        for (PokerBlockEntity.Seat s : be.seats) used += s.holeN;
        used += be.board.size() + be.dealer.size();
        double h = be.phase == PokerBlockEntity.SHUFFLE ? 0.004 : Math.max(0.004, (52 - used) * 0.0004);
        BlackjackRenderer.box(vc, m, PokerTable.DECK_X - hw, PokerTable.TOP + 0.004, PokerTable.DECK_Z - hd, PokerTable.DECK_X + hw, PokerTable.TOP + 0.004 + h,
                PokerTable.DECK_Z + hd, PokerTable.CARD_EDGE, light);
        BlackjackRenderer.card(cards, m, PokerTable.DECK_X, PokerTable.TOP + 0.0042 + h, PokerTable.DECK_Z, Math.PI / 2, Math.PI, PokerRules.HIDDEN, light);
        if (be.discards <= 0) return;
        double dh = Math.min(0.03, be.discards * 0.0006);
        BlackjackRenderer.box(vc, m, PokerTable.DISCARD_X - hw, PokerTable.TOP + 0.006, PokerTable.DISCARD_Z - hd, PokerTable.DISCARD_X + hw, PokerTable.TOP + 0.006 + dh,
                PokerTable.DISCARD_Z + hd, PokerTable.CARD_EDGE, light);
        BlackjackRenderer.card(cards, m, PokerTable.DISCARD_X, PokerTable.TOP + 0.0062 + dh, PokerTable.DISCARD_Z, Math.PI / 2, Math.PI, PokerRules.HIDDEN, light);
    }

    /** 결과에서 빛낼 카드: 가장 많이 받은 사람의 가장 좋은 다섯 장. */
    static Set<Integer> winningFive(PokerBlockEntity be) {
        Set<Integer> out = new HashSet<>();
        if (be.phase != PokerBlockEntity.RESULT) return out;
        int best = -1;
        long won = 0;
        for (int i = 0; i < be.seats.length; i++) {
            PokerBlockEntity.Seat s = be.seats[i];
            if (s.inHand && s.shown && s.won > won && s.hole[0] >= 0) {
                best = i;
                won = s.won;
            }
        }
        if (be.mode == PokerBlockEntity.CASINO && be.casinoSeat >= 0) {
            PokerBlockEntity.Seat s = be.seats[be.casinoSeat];
            if (s.won > s.wagered && s.hole[0] >= 0) best = be.casinoSeat;
            else if (be.dealerShown && be.dealer.size() == 2 && be.dealer.get(0) >= 0 && s.won <= 0) {
                List<Integer> all = new ArrayList<>(be.dealer);
                all.addAll(be.board);
                PokerRules.Best b = PokerRules.best(all);
                if (b != null) for (int c : b.five()) out.add(c);
                return out;
            }
        }
        if (best < 0) return out;
        List<Integer> all = new ArrayList<>(be.seats[best].holeList());
        all.addAll(be.board);
        PokerRules.Best b = PokerRules.best(all);
        if (b != null) for (int c : b.five()) out.add(c);
        return out;
    }

    private static void drawBoard(GeoBuffers buffers, VertexConsumer vc, PoseStack m, int light, PokerBlockEntity be, double time) {
        double clear = clearing(be, time);
        Set<Integer> win = winningFive(be);
        VertexConsumer glow = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        float pulse = (float) (0.5 + 0.5 * Math.sin(time / 4.0));
        for (int k = 0; k < be.board.size(); k++) {
            double[] p = PokerTable.boardPos(k);
            long t = k < be.boardT.size() ? be.boardT.get(k) : 0;
            int c = be.board.get(k);
            boolean lit = win.contains(c) && time - be.settledAt > 8 && clear <= 0;
            double lift = lit ? 0.006 : 0;
            if (lit) glowRect(glow, m, p[0], p[1], 0, (int) (110 + 80 * pulse));
            flyCard(vc, m, time, p[0], PokerTable.TOP + 0.001 + lift, p[1], 0, true, t, c, clear, -1e18, light);
        }
    }

    private static void drawDealer(VertexConsumer vc, PoseStack m, int light, PokerBlockEntity be, double time) {
        double clear = clearing(be, time);
        for (int k = 0; k < be.dealer.size(); k++) {
            int c = be.dealer.get(k);
            long t = k < be.dealerT.size() ? be.dealerT.get(k) : 0;
            double[] p = PokerTable.dealerCard(k);
            boolean up = be.dealerShown && c >= 0;
            flyCard(vc, m, time, p[0], PokerTable.TOP + 0.001 + k * 0.0012, p[1], 0, up, t, c, clear, up ? be.revealAt : -1e18, light);
        }
    }

    private static void drawSeatCards(VertexConsumer vc, PoseStack m, int light, PokerBlockEntity be, double time) {
        double clear = clearing(be, time);
        for (int s = 0; s < be.seats.length; s++) {
            PokerBlockEntity.Seat seat = be.seats[s];
            if (!seat.inHand || seat.holeN == 0) continue;
            boolean folded = seat.last == PokerBlockEntity.FOLD && (be.mode == PokerBlockEntity.HOLDEM ? be.bet != null && !be.bet.live[s] : be.casinoFolded);
            double muck = folded ? Mth.clamp((time - seat.lastAt) / 10.0, 0, 1) : clear;
            // 폴드한 카지노 홀덤은 결과를 볼 때까지 그대로 둔다
            if (folded && be.mode == PokerBlockEntity.CASINO) muck = clear;
            double flipAt = seat.shown && seat.hole[0] >= 0 ? (be.phase == PokerBlockEntity.RESULT ? be.settledAt : be.collectAt) : -1e18;
            boolean mineShown = PokerClient.myHole(be, s) != null;
            if (mineShown) flipAt = -1e18;
            double yaw = PokerTable.yaw(s);
            for (int k = 0; k < seat.holeN; k++) {
                double[] p = PokerTable.holePos(s, k);
                int c = PokerClient.card(be, s, k);
                double fan = (k == 0 ? 0.09 : -0.09);
                flyCard(vc, m, time, p[0], PokerTable.TOP + 0.001 + k * 0.0014, p[1], yaw + fan, c >= 0, seat.holeT[k], c, muck, c >= 0 ? flipAt : -1e18, light);
            }
        }
    }

    /** 카드 크기 금빛 테두리 (빛나는 카드). */
    private static void glowRect(VertexConsumer vc, PoseStack m, double x, double z, double yaw, int alpha) {
        m.pushPose();
        m.translate(x, PokerTable.TOP + 0.0009, z);
        m.rotate(Axis.YP.rotation((float) yaw));
        double hw = PokerTable.CARD_W / 2 + 0.012, hh = PokerTable.CARD_H / 2 + 0.012;
        BlackjackRenderer.box(vc, m, -hw, 0, -hh, hw, 0.0006, hh, (alpha << 24) | 0xFFE08A, FULL_BRIGHT);
        m.popPose();
    }

    // ------------------------------------------------------------------ 칩

    private static int[] order(long value, int max) {
        return RouletteRenderer.stackOrder(CasinoChips.breakdown(value), max);
    }

    /** 칩 더미를 a 에서 b 로 u 만큼 옮긴 자리. */
    private static double[] lerp(double[] a, double[] b, double u) {
        double e = BlackjackRenderer.ease(u);
        return new double[]{a[0] + (b[0] - a[0]) * e, a[1] + (b[1] - a[1]) * e};
    }

    private static void drawChips(GeoBuffers buffers, PoseStack m, int light, PokerBlockEntity be, double time) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        VertexConsumer fade = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        boolean result = be.phase == PokerBlockEntity.RESULT;
        double since = time - be.settledAt;
        double collect = (time - be.collectAt) / PokerBlockEntity.COLLECT_TICKS;
        boolean collecting = be.bet != null && collect >= 0 && collect < 1;
        double[] pot = {PokerTable.POT_X, PokerTable.POT_Z};
        // 이긴 칩이 팟에서 자리로 가는 시각
        double awardStart = PokerBlockEntity.COLLECT_TICKS + 6, awardLen = 16;
        double award = result ? Mth.clamp((since - awardStart) / awardLen, 0, 1) : 0;

        for (int s = 0; s < be.seats.length; s++) {
            PokerBlockEntity.Seat seat = be.seats[s];
            if (!seat.taken()) continue;
            int owner = 0xFF000000 | RouletteRenderer.ownerColor(seat.player);
            double[] st = PokerTable.stackPos(s);
            // 스택 (결과에서 받는 칩은 도착한 뒤에 더한다, 카지노 홀덤은 돌려받는 칩 전부)
            long stack = seat.stack;
            if (result && seat.won > 0 && award < 1) stack -= seat.won;
            int[] o = order(Math.max(0, stack), 18);
            double[] lift = null;
            double drop = time - seat.chipsAt;
            if (drop >= 0 && drop < 6 && o.length > 0) {
                lift = new double[o.length];
                for (int i = 0; i < o.length; i++) lift[i] = Math.pow(1 - drop / 6.0, 2) * 0.25 * (i + 1) / o.length;
            }
            BlackjackRenderer.stack(vc, m, st[0], st[1], o, lift, owner, light, 255);

            if (be.mode == PokerBlockEntity.HOLDEM) {
                long b = be.betOf(s);
                if (b > 0 && !(collecting && be.phase == PokerBlockEntity.STREET)) {
                    double[] bp = PokerTable.betPos(s, 0);
                    BlackjackRenderer.stack(vc, m, bp[0], bp[1], order(b, 12), null, owner, light, 255);
                }
                if (collecting && be.lastBets[s] > 0) {
                    double[] r = lerp(PokerTable.betPos(s, 0), pot, collect);
                    BlackjackRenderer.stack(vc, m, r[0], r[1], order(be.lastBets[s], 12), null, owner, light, 255);
                }
            } else if (seat.inHand) {
                // 카지노 홀덤: 앤티·콜 칩, 결과에서 진 칩은 칩 받침으로, 받는 칩은 칩 받침에서 와서 자리로
                double[] a = PokerTable.betPos(s, 0), c = PokerTable.betPos(s, 1);
                double[] rack = {0, PokerTable.RACK_Z1};
                long back = result ? seat.won : -1;
                if (!result || back >= seat.wagered) {
                    if (award < 1) {
                        if (seat.ante > 0) BlackjackRenderer.stack(vc, m, a[0], a[1], order(seat.ante, 10), null, owner, light, 255);
                        if (seat.call > 0) BlackjackRenderer.stack(vc, m, c[0], c[1], order(seat.call, 10), null, owner, light, 255);
                    }
                    if (result && back > seat.wagered && award < 1) {
                        double u = Mth.clamp((since - 4) / 12.0, 0, 1);
                        double[] w = PokerTable.betPos(s, -1);
                        double[] r = lerp(rack, w, u);
                        if (since > 4) BlackjackRenderer.stack(vc, m, r[0], r[1], order(back - seat.wagered, 12), null, 0, light, 255);
                    }
                } else {
                    double u = Mth.clamp((since - 4) / 16.0, 0, 1);
                    if (back > 0 && award < 1) BlackjackRenderer.stack(vc, m, a[0], a[1], order(back, 10), null, owner, light, 255);
                    if (u < 1) {
                        int alpha = (int) (255 * (1 - u));
                        long lost = seat.wagered - Math.max(0, back);
                        double[] r = lerp(a, rack, u * 0.85);
                        BlackjackRenderer.stack(alpha < 255 ? fade : vc, m, r[0], r[1], order(lost, 12), null, owner, light, alpha);
                    }
                }
                if (result && back > 0 && award > 0 && award < 1) {
                    double[] r = lerp(a, st, award);
                    BlackjackRenderer.stack(vc, m, r[0], r[1], order(back, 14), null, owner, light, 255);
                }
            }
            // 이긴 칩: 팟에서 자리로
            if (be.mode == PokerBlockEntity.HOLDEM && result && seat.won > 0 && award > 0 && award < 1) {
                double[] r = lerp(pot, st, award);
                BlackjackRenderer.stack(vc, m, r[0], r[1], order(seat.won, 16), null, 0, light, 255);
            }
        }
        // 팟
        if (be.mode == PokerBlockEntity.HOLDEM && be.bet != null) {
            long p;
            if (result) {
                if (award > 0) return;
                p = be.bet.potTotal() - be.rakeTaken;
                if (collecting) for (long b : be.lastBets) p -= b;
            } else {
                p = be.pot();
                if (collecting) for (long b : be.lastBets) p -= b;
            }
            if (p > 0) drawPot(vc, m, light, p);
        }
    }

    /** 팟 칩: 큰 금액은 더미 몇 개로 나눠 쌓는다. */
    private static void drawPot(VertexConsumer vc, PoseStack m, int light, long value) {
        int[] counts = CasinoChips.breakdown(value);
        List<int[]> piles = new ArrayList<>();
        for (int t = CasinoChips.TIERS - 1; t >= 0; t--) {
            int n = counts[t];
            while (n > 0) {
                int take = Math.min(n, 12);
                int[] c = new int[CasinoChips.TIERS];
                c[t] = take;
                piles.add(c);
                n -= take;
                if (piles.size() >= 6) break;
            }
            if (piles.size() >= 6) break;
        }
        double[][] spots = {{0, 0}, {0.09, 0.02}, {-0.09, 0.02}, {0.045, 0.085}, {-0.045, 0.085}, {0.13, 0.09}};
        for (int i = 0; i < piles.size(); i++) {
            BlackjackRenderer.stack(vc, m, PokerTable.POT_X + spots[i][0], PokerTable.POT_Z + spots[i][1],
                    RouletteRenderer.stackOrder(piles.get(i), 12), null, 0, light, 255);
        }
    }

    /** 딜러 버튼: 흰 원판에 D (홀덤 판 도중, 또는 지난 판 버튼). */
    private void drawDealerButton(GeoBuffers buffers, PoseStack m, int light, PokerBlockEntity be) {
        int b = be.bet != null ? be.bet.button : be.button;
        if (b < 0 || b >= be.seats.length || !be.seats[b].taken() || be.mode == PokerBlockEntity.CASINO && be.inHand()) return;
        double[] p = PokerTable.dealerButtonPos(b);
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        double r = 0.045;
        m.pushPose();
        m.translate(p[0], PokerTable.TOP, p[1]);
        BlackjackRenderer.box(vc, m, -r, 0.0005, -r * 0.6, r, 0.012, r * 0.6, 0xFFF4F4EE, light);
        BlackjackRenderer.box(vc, m, -r * 0.6, 0.0005, -r, r * 0.6, 0.012, r, 0xFFF4F4EE, light);
        BlackjackRenderer.box(vc, m, -r * 0.85, 0.0005, -r * 0.85, r * 0.85, 0.012, r * 0.85, 0xFFE8E8E0, light);
        m.rotate(Axis.YP.rotation((float) PokerTable.yaw(b)));
        float scale = 0.006f;
        Component d = Component.literal("D").withStyle(ChatFormatting.BOLD);
        m.translate(0, 0.0125, -4 * scale);
        m.rotate(Axis.XP.rotationDegrees(90));
        m.scale(scale, scale, scale);
        buffers.text(m, d, -GeoBuffers.width(font, d) / 2f, 0, 0xFF202020, false, 0, light);
        m.popPose();
    }

    // ------------------------------------------------------------------ 버튼·강조

    static Component buttonText(PokerBlockEntity be, int s, int action) {
        String k = "casino.newyearcountdown.poker.btn.";
        return switch (action) {
            case PokerBlockEntity.DEAL -> Component.translatable(be.ready.contains(be.seats[s].player) ? k + "ready" : k + "deal");
            case PokerBlockEntity.CALL, PokerBlockEntity.ALLIN, PokerBlockEntity.C_CALL ->
                    Component.translatable(k + PokerBlockEntity.ACTION_IDS[action], CasinoChips.format(be.cost(s, action)));
            default -> Component.translatable(k + PokerBlockEntity.ACTION_IDS[action]);
        };
    }

    private void drawButtons(GeoBuffers buffers, PoseStack m, PokerBlockEntity be, double time, PokerClient.Hover hover) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        VertexConsumer glow = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        for (int s = 0; s < be.seats.length; s++) {
            int[] b = be.buttons(s);
            if (b.length == 0) continue;
            boolean mine = PokerClient.isMine(be.seats[s]);
            boolean readyDone = b[0] == PokerBlockEntity.DEAL && be.ready.contains(be.seats[s].player);
            float pulse = (float) (0.5 + 0.5 * Math.sin(time / 4.0));
            for (int k = 0; k < b.length; k++) {
                double[] c = PokerTable.buttonPos(s, k, b.length);
                boolean hot = hover != null && hover.zone() == PokerClient.BUTTON && hover.seat() == s && hover.action() == b[k];
                int color = BUTTON[b[k]];
                if (readyDone) color = 0xFF4A5560;
                if (!mine) color = BlackjackRenderer.mix(color, 0xFF404448, 0.35);
                if (hot) color = BlackjackRenderer.mix(color, 0xFFFFFFFF, 0.28);
                m.pushPose();
                m.translate(c[0], PokerTable.TOP, c[1]);
                m.rotate(Axis.YP.rotation((float) PokerTable.yaw(s)));
                double hw = PokerTable.BTN_W / 2, hd = PokerTable.BTN_D / 2;
                double up = hot ? 0.004 : 0.008;
                BlackjackRenderer.box(vc, m, -hw, 0.0005, -hd, hw, 0.003, hd, 0xFF0E1A12, FULL_BRIGHT);
                BlackjackRenderer.box(vc, m, -hw + 0.006, 0.003, -hd + 0.006, hw - 0.006, 0.003 + up, hd - 0.006, color, FULL_BRIGHT);
                if (mine && !readyDone && b[k] != PokerBlockEntity.DEAL) {
                    int a = (int) (60 + 70 * pulse);
                    BlackjackRenderer.box(glow, m, -hw - 0.006, 0.0008, -hd - 0.006, hw + 0.006, 0.0012, hd + 0.006, (a << 24) | 0xFFE9A8, FULL_BRIGHT);
                }
                Component t = buttonText(be, s, b[k]);
                float scale = 0.0046f;
                float w = GeoBuffers.width(font, t) * scale;
                if (w > PokerTable.BTN_W - 0.02) scale *= (float) ((PokerTable.BTN_W - 0.02) / w);
                m.translate(0, 0.0035 + up, -4 * scale);
                m.rotate(Axis.XP.rotationDegrees(90));
                m.scale(scale, scale, scale);
                buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, BUTTON_INK[b[k]], false, 0, FULL_BRIGHT);
                m.popPose();
            }
        }
    }

    private void drawHover(GeoBuffers buffers, PoseStack m, PokerBlockEntity be, PokerClient.Hover h, double time) {
        VertexConsumer glow = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        float pulse = (float) (0.5 + 0.5 * Math.sin(time / 3.0));
        int a = (int) (90 + 80 * pulse);
        switch (h.zone()) {
            case PokerClient.SEAT -> {
                PokerBlockEntity.Seat seat = be.seats[h.seat()];
                boolean ok = !seat.taken() ? PokerClient.mySeat(be) < 0 : PokerClient.isMine(seat);
                double[] c = PokerTable.seat(h.seat());
                BlackjackRenderer.ringGlow(glow, m, c[0], c[1], 0.3, (a << 24) | (ok ? 0xFFE9A8 : 0xFF6A6A));
                if (!seat.taken() && ok) {
                    // 빈자리: 앉으면 놓일 카드 자리를 옅게
                    for (int k = 0; k < 2; k++) {
                        double[] p = PokerTable.holePos(h.seat(), k);
                        glowRect(glow, m, p[0], p[1], PokerTable.yaw(h.seat()) + (k == 0 ? 0.09 : -0.09), a / 2);
                    }
                }
            }
            case PokerClient.RACK -> BlackjackRenderer.box(glow, m, PokerTable.RACK_X0 - 0.01, PokerTable.TOP + PokerTable.RACK_H + 0.001, PokerTable.RACK_Z0 - 0.01,
                    PokerTable.RACK_X1 + 0.01, PokerTable.TOP + PokerTable.RACK_H + 0.004, PokerTable.RACK_Z1 + 0.01, (a / 2 << 24) | 0xFFE9A8, FULL_BRIGHT);
            case PokerClient.SIGN -> BlackjackRenderer.box(glow, m, PokerTable.SIGN_X0, PokerTable.SIGN_Y1 + 0.002, PokerTable.SIGN_Z - PokerTable.SIGN_T,
                    PokerTable.SIGN_X1, PokerTable.SIGN_Y1 + 0.008, PokerTable.SIGN_Z + 0.004, (a << 24) | 0xFFE9A8, FULL_BRIGHT);
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ 글

    /** 펠트에 인쇄된 글: 게임 이름, 블라인드 (딜러 쪽에서 앞으로 읽힌다). */
    private void drawFeltText(GeoBuffers buffers, PoseStack m, PokerBlockEntity be) {
        Component title = Component.translatable("casino.newyearcountdown.poker.felt.title").withStyle(ChatFormatting.BOLD);
        flat(buffers, m, title, 0, -0.36, 0.0068f, 0xFFE8C46A);
        Component blinds = Component.translatable("casino.newyearcountdown.poker.felt.blinds", CasinoChips.format(be.config.sb()), CasinoChips.format(be.config.bb()));
        flat(buffers, m, blinds, 0, -0.43, 0.0044f, 0xFFD6E6E2);
    }

    private void flat(GeoBuffers buffers, PoseStack m, Component t, double x, double z, float scale, int color) {
        m.pushPose();
        m.translate(x, PokerTable.TOP + 0.0012, z);
        m.translate(0, 0, -4 * scale);
        m.rotate(Axis.XP.rotationDegrees(90));
        m.scale(scale, scale, scale);
        buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, color, false, 0, FULL_BRIGHT);
        m.popPose();
    }

    /** 규칙판: 제목, 블라인드·바이인, 카지노 홀덤 배당표와 딜러 자격. */
    private void drawSign(GeoBuffers buffers, PoseStack m, PokerBlockEntity be) {
        PokerRules.Config c = be.config;
        double cx = (PokerTable.SIGN_X0 + PokerTable.SIGN_X1) / 2, room = PokerTable.SIGN_X1 - PokerTable.SIGN_X0 - 0.07;
        List<Component> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        lines.add(Component.translatable("casino.newyearcountdown.poker.sign.title").withStyle(ChatFormatting.BOLD));
        colors.add(0xFFE8C46A);
        lines.add(Component.translatable("casino.newyearcountdown.poker.sign.blinds", CasinoChips.format(c.sb()), CasinoChips.format(c.bb())));
        colors.add(0xFFFFFFFF);
        lines.add(Component.translatable("casino.newyearcountdown.poker.sign.buyin", CasinoChips.format(c.minBuyIn()), CasinoChips.format(c.maxBuyIn())));
        colors.add(0xFFB8C4D0);
        if (c.casino()) {
            lines.add(Component.translatable("casino.newyearcountdown.poker.sign.casino", CasinoChips.format(c.anteMin()), CasinoChips.format(c.anteMax())));
            colors.add(0xFF9FD8E0);
            for (int[] row : PokerRules.PAYTABLE) {
                lines.add(Component.translatable("casino.newyearcountdown.poker.sign.pay", Component.translatable("casino.newyearcountdown.poker.pay." + row[0]), row[1]));
                colors.add(0xFFFFFFFF);
            }
            lines.add(Component.translatable("casino.newyearcountdown.poker.sign.qualify"));
            colors.add(0xFFB8C4D0);
        } else {
            lines.add(Component.translatable("casino.newyearcountdown.poker.sign.no_casino"));
            colors.add(0xFFB8C4D0);
        }
        double y = PokerTable.SIGN_Y1 - 0.045;
        double gap = Math.min(0.055, (PokerTable.SIGN_Y1 - PokerTable.SIGN_Y0 - 0.08) / lines.size());
        for (int i = 0; i < lines.size(); i++) {
            float scale = i == 0 ? 0.0052f : 0.0036f;
            float w = GeoBuffers.width(font, lines.get(i)) * scale;
            if (w > room) scale *= (float) (room / w);
            m.pushPose();
            m.translate(cx, y, PokerTable.SIGN_Z + 0.0018);
            m.scale(scale, -scale, scale);
            buffers.text(m, lines.get(i), -GeoBuffers.width(font, lines.get(i)) / 2f, 0, colors.get(i), false, 0, FULL_BRIGHT);
            m.popPose();
            y -= i == 0 ? gap * 1.2 : gap;
        }
    }

    private static final double[] RAIL_OUT = new double[PokerTable.SEATS];

    private static double railOut(int s) {
        if (RAIL_OUT[s] > 0) return RAIL_OUT[s];
        double a = (PokerTable.A_IN + PokerTable.A_OUT) / 2, b = (PokerTable.B_IN + PokerTable.B_OUT) / 2;
        double d = 0;
        for (; d < 1.5; d += 0.005) {
            double[] p = PokerTable.seatPoint(s, 0, d);
            if (!PokerTable.inE(p[0], p[1], a, b)) break;
        }
        return RAIL_OUT[s] = d;
    }

    /** 난간 위: 자리마다 이름과 스택 (차례면 금색). */
    private void drawNames(GeoBuffers buffers, PoseStack m, PokerBlockEntity be) {
        int active = be.activeSeat();
        for (int s = 0; s < be.seats.length; s++) {
            PokerBlockEntity.Seat seat = be.seats[s];
            Component t = seat.taken() ? Component.literal(seat.name) : Component.translatable("casino.newyearcountdown.poker.seat", s + 1);
            int color = !seat.taken() ? 0x90D9C9A8 : s == active ? 0xFFFFD54F : 0xFF000000 | RouletteRenderer.ownerColor(seat.player);
            double out = railOut(s);
            railText(buffers, m, s, t, out + 0.03, 0.0042f, color);
            if (seat.taken()) railText(buffers, m, s, Component.literal(CasinoChips.format(seat.stack)), out - 0.045, 0.0034f, 0xFFE8C46A);
        }
    }

    private void railText(GeoBuffers buffers, PoseStack m, int s, Component t, double out, float scale, int color) {
        double[] p = PokerTable.seatPoint(s, 0, out);
        float w = GeoBuffers.width(font, t) * scale;
        if (w > 0.5) scale *= (float) (0.5 / w);
        m.pushPose();
        m.translate(p[0], PokerTable.RAIL_TOP + 0.0015, p[1]);
        m.rotate(Axis.YP.rotation((float) PokerTable.yaw(s)));
        m.translate(0, 0, -4 * scale);
        m.rotate(Axis.XP.rotationDegrees(90));
        m.scale(scale, scale, scale);
        buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, color, false, 0, FULL_BRIGHT);
        m.popPose();
    }

    /** 자리 위에 뜨는 마지막 동작 글. */
    static Component lastText(PokerBlockEntity.Seat seat) {
        String k = "casino.newyearcountdown.poker.last.";
        String amt = CasinoChips.format(seat.lastAmt);
        return switch (seat.last) {
            case PokerBlockEntity.LAST_SB -> Component.translatable(k + "sb", amt);
            case PokerBlockEntity.LAST_BB -> Component.translatable(k + "bb", amt);
            case PokerBlockEntity.FOLD -> Component.translatable(k + "fold");
            case PokerBlockEntity.CHECK -> Component.translatable(k + "check");
            case PokerBlockEntity.CALL -> Component.translatable(k + "call", amt);
            case PokerBlockEntity.BET -> Component.translatable(k + "bet", amt);
            case PokerBlockEntity.RAISE -> Component.translatable(k + "raise", amt);
            case PokerBlockEntity.ALLIN -> Component.translatable(k + "allin", amt);
            case PokerBlockEntity.C_CALL -> Component.translatable(k + "c_call", CasinoChips.format(seat.call));
            default -> null;
        };
    }

    private void drawLabels(GeoBuffers buffers, PoseStack m, CameraRenderState camera, float yaw, PokerBlockEntity be, double time) {
        long now = (long) time;
        boolean result = be.phase == PokerBlockEntity.RESULT;
        double clear = clearing(be, time);
        int active = be.activeSeat();
        if (clear < 0.3) {
            for (int s = 0; s < be.seats.length; s++) {
                PokerBlockEntity.Seat seat = be.seats[s];
                if (!seat.inHand) continue;
                double[] p = PokerTable.seatPoint(s, 0, PokerTable.HOLE_OUT - 0.05);
                double y = PokerTable.TOP + 0.24;
                if (s == active) {
                    Component t = Component.translatable("casino.newyearcountdown.poker.label.thinking", PokerClient.secs(be.turnEnd - now));
                    label(buffers, m, camera, yaw, t, p[0], y, p[1], 0.011f, 0xFFFFD54F, 0x80403000);
                    continue;
                }
                if (result && seat.shown && seat.score >= 0 && (be.mode == PokerBlockEntity.HOLDEM || seat.won >= 0)) {
                    boolean won = seat.won > 0 && (be.mode == PokerBlockEntity.HOLDEM || seat.won > seat.wagered);
                    label(buffers, m, camera, yaw, PokerBlockEntity.handName(seat.score), p[0], y, p[1], 0.0095f, won ? 0xFF7BE08A : 0xFFFFFFFF, 0x60000000);
                    y += 0.09;
                }
                if (result && seat.won >= 0 && time - be.settledAt > 6) {
                    long net = seat.won - seat.wagered;
                    Component t = Component.literal((net > 0 ? "+" : net < 0 ? "−" : "±") + CasinoChips.format(Math.abs(net)));
                    label(buffers, m, camera, yaw, t, p[0], y, p[1], 0.012f, net > 0 ? 0xFFFFD54F : net < 0 ? 0xFFFF8A80 : 0xFFFFFFFF, 0x60000000);
                    continue;
                }
                Component last = lastText(seat);
                if (last != null && !result) {
                    int color = seat.last == PokerBlockEntity.FOLD ? 0xFFA0A8B0 : seat.last == PokerBlockEntity.ALLIN ? 0xFFE0A0FF : 0xFFFFFFFF;
                    label(buffers, m, camera, yaw, last, p[0], y, p[1], 0.009f, color, 0x60000000);
                }
            }
            // 팟
            if (be.mode == PokerBlockEntity.HOLDEM && be.bet != null && !result) {
                long onTable = 0;
                for (long b : be.bet.bet) onTable += b;
                long pot = be.pot() + onTable;
                if (pot > 0) label(buffers, m, camera, yaw, Component.translatable("casino.newyearcountdown.poker.label.pot", CasinoChips.format(pot)),
                        PokerTable.POT_X, PokerTable.TOP + 0.16, PokerTable.POT_Z, 0.0095f, 0xFFE8C46A, 0x60000000);
            }
            // 카지노 홀덤 딜러 족보
            if (be.mode == PokerBlockEntity.CASINO && be.dealerShown && be.dealer.size() == 2 && be.dealer.get(0) >= 0 && time - be.revealAt > 5) {
                int ds = PokerRules.score(be.dealer, be.board);
                if (ds >= 0) {
                    Component t = PokerBlockEntity.handName(ds).copy();
                    if (!PokerRules.qualifies(ds)) t = Component.translatable("casino.newyearcountdown.poker.label.no_qualify", t);
                    label(buffers, m, camera, yaw, t, 0, PokerTable.TOP + 0.22, PokerTable.DEALER_Z, 0.0095f,
                            PokerRules.qualifies(ds) ? 0xFFFFFFFF : 0xFFB0C4D0, 0x60000000);
                }
            }
        }
        // 눈사람 위: 진행
        Component line = PokerClient.status(be, now);
        int color = 0xFFFFFFFF;
        float scale = 0.016f;
        if (be.phase == PokerBlockEntity.OPEN && be.deadline >= 0) color = ((int) (time / 8)) % 2 == 0 ? 0xFFFFFFFF : 0xFFFFD54F;
        else if (be.phase == PokerBlockEntity.BETTING || be.phase == PokerBlockEntity.C_DECIDE) color = 0xFFFFE9A8;
        else if (result) {
            color = 0xFFFFD54F;
            scale = 0.019f;
        } else if (be.phase == PokerBlockEntity.OPEN) color = 0xFFFFE9A8;
        label(buffers, m, camera, yaw, line, PokerTable.SNOW_X, PokerTable.HAT_TOP + 0.22, PokerTable.SNOW_Z, scale, color, 0x60000000);
    }

    private void label(GeoBuffers buffers, PoseStack m, CameraRenderState camera, float yaw, Component text, double x, double y, double z, float scale, int color, int background) {
        m.pushPose();
        m.translate(x, y, z);
        m.rotate(Axis.YP.rotationDegrees(yaw));
        m.rotate(camera.orientation);
        m.scale(scale, -scale, scale);
        buffers.text(m, text, -GeoBuffers.width(font, text) / 2f, 0f, color, false, background, FULL_BRIGHT);
        m.popPose();
    }
}
