package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.BlackjackBlockEntity;
import dev.newyear.countdown.casino.BlackjackRules;
import dev.newyear.countdown.casino.BlackjackRules.Hand;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.RouletteTable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 블랙잭 테이블 렌더러: 테이블(BlackjackTable.PARTS)·펠트 그림, 펠트에 인쇄된 규칙 글(테이블 규칙대로 바뀐다)과 안내판,
 * 눈사람 딜러(머리는 차례인 자리를 보고, 팔은 슈에서 카드를 집어 던진다), 카드(슈에서 날아와 뒤집히고, 딜러의 엎은 카드는 공개될 때 뒤집힌다),
 * 자리마다 칩 더미·보험 칩·손의 합, 지금 누를 수 있는 버튼, 이름, 결과 칩(이긴 칩은 딜러 칩 받침에서 오고 진 칩은 그리로 쓸려 간다),
 * 판이 끝나면 카드를 버린 카드 통으로 걷는 모습, 눈사람 위 진행 글.
 */
public class BlackjackRenderer implements BlockEntityRenderer<BlackjackBlockEntity, BeState<BlackjackBlockEntity>> {
    static final Identifier WHITE = JjanTableRenderer.WHITE;
    static final Identifier FELT = ModReg.id("textures/entity/casino/blackjack_felt.png");
    static final Identifier CARDS = ModReg.id("textures/entity/casino/cards.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    /** 카드 그림 묶음: 한 칸 32 x 48 (카드는 위 32 x 44), 13 열(끗수) x 4 줄(무늬), 뒷면은 다섯째 줄 첫 칸. */
    static final int ATLAS_W = 512, ATLAS_H = 256, CELL_W = 32, CELL_H = 48, CARD_PX_H = 44;
    private static final float CHIP_SCALE = 0.78f;
    /** 버튼 색 (동작 순서). */
    private static final int[] BUTTON = {0xFF2F8A55, 0xFFB23A3A, 0xFFD2A33A, 0xFF3A6EB2, 0xFF6F7680, 0xFF7A58B0, 0xFF6F7680, 0xFF2F8A55};
    private static final int[] BUTTON_INK = {0xFFFFFFFF, 0xFFFFFFFF, 0xFF2A1A08, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF};

    /** 움직이지 않는 부분 (처음 그릴 때 한 번 만든다). */
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(BlackjackRenderer::drawStatic));

    private static final GeoBuffers.Part SNOW_HEAD = new GeoBuffers.Part(p -> CasinoTableRenderer.parts(p, BlackjackTable.HEAD));

    private final Font font;

    /** 눈사람 머리가 보는 방향 (부드럽게 돌린다). */
    private static final Map<BlockPos, float[]> HEAD = new HashMap<>();

    public BlackjackRenderer(BlockEntityRendererProvider.Context ctx) {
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
    public BeState<BlackjackBlockEntity> createRenderState() {
        return new BeState<>();
    }

    @Override
    public void extractRenderState(BlackjackBlockEntity be, BeState<BlackjackBlockEntity> state, float partialTicks, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, camera, breakProgress);
        state.be = be;
        state.partialTicks = partialTicks;
    }

    @Override
    public void submit(BeState<BlackjackBlockEntity> state, PoseStack m, SubmitNodeCollector collector, CameraRenderState camera) {
        BlackjackBlockEntity be = state.be;
        Level world = be == null ? null : be.getLevel();
        if (world == null) return;
        GeoBuffers buffers = new GeoBuffers();
        double time = world.getGameTime() + state.partialTicks;
        int light = LightCoordsUtil.getLightCoords(world, be.getBlockPos().above());
        float yaw = be.facing().toYRot();
        double dist = camera.pos.distanceTo(Vec3.atCenterOf(be.getBlockPos()));
        CasinoHud.seen(be.getBlockPos(), dist);
        dist = GeoBuffers.lod(dist);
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
            drawDiscards(buffers, cards, m, light, be);
            drawDealer(cards, m, light, be, time);
            drawSeats(buffers, cards, m, light, be, time);
            BlackjackClient.Hover hover = BlackjackClient.hover();
            boolean hovered = hover != null && hover.pos().equals(be.getBlockPos());
            drawButtons(buffers, m, be, time, hovered ? hover : null);
            if (hovered) drawHover(buffers, m, be, hover, time);
        }
        if (dist < 20) {
            drawFeltText(buffers, m, be.config);
            drawSign(buffers, m, be);
            drawNames(buffers, m, be);
        }
        if (dist < 16) drawLabels(buffers, m, camera, yaw, be, time);
        m.popPose();
        buffers.flush(collector);
    }

    // ------------------------------------------------------------------ 테이블

    static void drawStatic(BellModel.Painter p) {
        for (RouletteTable.Part part : BlackjackTable.PARTS) {
            p.setTranslucent(part.translucent());
            p.use(RouletteRenderer.tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
        p.setTranslucent(false);
    }

    private static void drawFelt(GeoBuffers buffers, PoseStack m, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(FELT));
        RouletteRenderer.quadUp(vc, m.last(), (float) BlackjackTable.FX0, (float) BlackjackTable.FZ0, (float) BlackjackTable.FX1, (float) BlackjackTable.FZ1,
                (float) BlackjackTable.TOP + 0.0005f, 0, 0, 1, 1, 0xFFFFFFFF, light);
    }

    /** 설치 홀로그램: 테이블 조각 전부, 펠트 판, 눈사람 머리. */
    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        BellModel.Painter p = new BellModel.Painter(buffers, m, FULL_BRIGHT, argb);
        drawStatic(p);
        for (RouletteTable.Part part : BlackjackTable.HEAD) {
            p.use(RouletteRenderer.tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
    }

    static void box(VertexConsumer vc, PoseStack m, double x0, double y0, double z0, double x1, double y1, double z1, int argb, int light) {
        JjanGlassMesh.box(vc, m.last(), (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, argb, light);
    }

    // ------------------------------------------------------------------ 눈사람

    /** 지금 눈사람이 볼 곳 (로컬 {x, z}). */
    private static double[] lookTarget(BlackjackBlockEntity be, double time, Vec3 cam) {
        if (be.phase == BlackjackBlockEntity.PLAYING && be.activeSeat >= 0) return BlackjackTable.seat(be.activeSeat);
        double[] deal = lastDeal(be, time);
        if (deal != null && time - deal[2] < 14) return new double[]{deal[0], deal[1]};
        if (be.phase == BlackjackBlockEntity.DEALER || be.phase == BlackjackBlockEntity.SHUFFLE) return new double[]{0, BlackjackTable.DEALER_Z + 0.3};
        if (cam.distanceToSqr(BlackjackTable.SNOW_X, cam.y, BlackjackTable.SNOW_Z) < 64) return new double[]{cam.x, cam.z};
        double a = Math.sin(time / 90.0) * 0.9;
        return new double[]{Math.sin(a) * 2, BlackjackTable.SNOW_Z + Math.cos(a) * 2};
    }

    /** 가장 최근에 놓인 카드 {x, z, 놓인 시각} (없으면 null). */
    private static double[] lastDeal(BlackjackBlockEntity be, double time) {
        double[] best = null;
        for (int k = 0; k < be.dealer.size() && k < be.dealerTimes.size(); k++) {
            long t = be.dealerTimes.get(k);
            if (t <= time + 1 && (best == null || t > best[2])) {
                double[] p = dealerPos(k);
                best = new double[]{p[0], p[1], t};
            }
        }
        for (int s = 0; s < be.seats.length; s++) {
            List<Hand> hands = be.seats[s].hands;
            for (int h = 0; h < hands.size(); h++) {
                Hand hand = hands.get(h);
                for (int k = 0; k < hand.cards.size() && k < hand.times.size(); k++) {
                    long t = hand.times.get(k);
                    if (t <= time + 1 && (best == null || t > best[2])) {
                        double[] p = BlackjackTable.cardPos(s, h, hands.size(), k);
                        best = new double[]{p[0], p[1], t};
                    }
                }
            }
        }
        return best;
    }

    private void drawSnowman(GeoBuffers buffers, PoseStack m, int light, BlackjackBlockEntity be, double time, Vec3 cam) {
        // 머리: 볼 곳을 향해 부드럽게 돌리고, 숨 쉬듯 살짝 오르내린다
        double[] t = lookTarget(be, time, cam);
        float target = (float) Mth.clamp(Math.atan2(t[0] - BlackjackTable.SNOW_X, t[1] - BlackjackTable.SNOW_Z), -1.25, 1.25);
        float[] head = HEAD.computeIfAbsent(be.getBlockPos().immutable(), k -> new float[]{target, (float) time});
        if (HEAD.size() > 32) HEAD.clear();
        float dt = (float) Mth.clamp(time - head[1], 0, 5);
        head[1] = (float) time;
        head[0] += (target - head[0]) * (1 - (float) Math.exp(-dt * 0.35));
        BellModel.Painter p = new BellModel.Painter(buffers, m, light, 0);
        m.pushPose();
        m.translate(BlackjackTable.SNOW_X, BlackjackTable.NECK_Y + Math.sin(time / 22.0) * 0.006, BlackjackTable.SNOW_Z);
        m.rotate(Axis.YP.rotation(head[0]));
        m.translate(-BlackjackTable.SNOW_X, -BlackjackTable.NECK_Y, -BlackjackTable.SNOW_Z);
        SNOW_HEAD.draw(p);
        m.popPose();

        // 팔: 왼팔(+X, 슈 쪽)은 카드를 집어 던지고, 오른팔은 딜러 카드를 뒤집는다. 섞을 때는 두 팔이 번갈아 오르내린다
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        double sy = BlackjackTable.SHOULDER_Y, sz = BlackjackTable.SNOW_Z + 0.02;
        double[] restL = {0.72, -0.5, 0.48}, restR = {-0.72, -0.5, 0.48};
        double[] left = restL, right = restR;
        double[] deal = lastDeal(be, time);
        if (be.phase == BlackjackBlockEntity.SHUFFLE) {
            double w = Math.sin((time - be.shuffleAt) * 0.9);
            left = new double[]{-0.25, -0.35 + 0.25 * w, 0.95};
            right = new double[]{0.25, -0.35 - 0.25 * w, 0.95};
        } else if (deal != null && time - deal[2] > -4 && time - deal[2] < BlackjackBlockEntity.FLY + 6) {
            double u = time - deal[2];
            double[] toShoe = dir(BlackjackTable.SHOULDER_X, sy, sz, BlackjackTable.MOUTH_X, BlackjackTable.MOUTH_Y, BlackjackTable.MOUTH_Z);
            double[] toCard = dir(BlackjackTable.SHOULDER_X, sy, sz, deal[0], BlackjackTable.TOP + 0.1, deal[1]);
            if (u < 0) left = toShoe;
            else if (u < BlackjackBlockEntity.FLY) left = lerp3(toShoe, toCard, Math.min(1, u / 3.0));
            else left = lerp3(toCard, restL, (u - BlackjackBlockEntity.FLY) / 6.0);
        }
        double rev = time - be.revealAt;
        if (be.holeShown && rev > -2 && rev < 14) {
            double[] toHole = dir(-BlackjackTable.SHOULDER_X, sy, sz, dealerPos(1)[0], BlackjackTable.TOP + 0.05, dealerPos(1)[1]);
            right = rev < 8 ? toHole : lerp3(toHole, restR, (rev - 8) / 6.0);
        }
        arm(buffers, m, BlackjackTable.SHOULDER_X, sy, sz, left, light);
        arm(buffers, m, -BlackjackTable.SHOULDER_X, sy, sz, right, light);
        // 섞을 때: 딜러 앞의 카드 두 더미가 번갈아 들썩인다
        if (be.phase == BlackjackBlockEntity.SHUFFLE) {
            VertexConsumer cards = buffers.getBuffer(RenderTypes.entityCutout(CARDS));
            double w = Math.sin((time - be.shuffleAt) * 0.9);
            for (int side = -1; side <= 1; side += 2) {
                double lift = Math.max(0, side * w) * 0.05;
                for (int k = 0; k < 6; k++) {
                    card(cards, m, side * 0.11, BlackjackTable.TOP + 0.002 + k * 0.004 + lift * k / 6.0, BlackjackTable.DEALER_Z, Math.PI / 2, Math.PI,
                            BlackjackRules.HIDDEN, light);
                }
            }
        }
    }

    static double[] dir(double x0, double y0, double z0, double x1, double y1, double z1) {
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return len < 1e-6 ? new double[]{0, -1, 0} : new double[]{dx / len, dy / len, dz / len};
    }

    static double[] lerp3(double[] a, double[] b, double t) {
        t = Mth.clamp(t, 0, 1);
        double[] r = {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
        double len = Math.sqrt(r[0] * r[0] + r[1] * r[1] + r[2] * r[2]);
        return len < 1e-6 ? b : new double[]{r[0] / len, r[1] / len, r[2] / len};
    }

    /** 나뭇가지 팔: 어깨에서 d 방향으로, 끝에 잔가지 손가락 둘. */
    static void arm(GeoBuffers buffers, PoseStack m, double x, double y, double z, double[] d, int light) {
        double h = Math.hypot(d[0], d[2]);
        float yaw = (float) Math.atan2(-d[2], d[0]), pitch = (float) Math.atan2(d[1], h);
        m.pushPose();
        m.translate(x, y, z);
        m.rotate(Axis.YP.rotation(yaw));
        m.rotate(Axis.ZP.rotation(pitch));
        ARM.draw(buffers, m, light);
        m.popPose();
    }

    private static final GeoBuffers.Part ARM = new GeoBuffers.Part(p -> armShape(p.providers.cutout(WHITE), p.m, p.light));

    /** 어깨를 원점으로 +X 로 뻗은 팔의 모양. */
    private static void armShape(VertexConsumer vc, PoseStack m, int light) {
        double len = BlackjackTable.ARM_LEN, t = 0.018;
        box(vc, m, 0, -t, -t, len, t, t, BlackjackTable.STICK, light);
        box(vc, m, len * 0.55, t * 0.4, -t * 0.6, len * 0.55 + 0.012, t + 0.05, t * 0.6, BlackjackTable.STICK, light);
        box(vc, m, len - 0.01, -t * 0.7, -t * 0.7, len + 0.07, t * 0.7, t * 0.7, BlackjackTable.STICK, light);
        box(vc, m, len - 0.02, t * 0.5, -t * 0.6, len + 0.03, t + 0.045, t * 0.6, BlackjackTable.STICK, light);
        box(vc, m, len - 0.02, -t * 0.6, t * 0.5, len + 0.035, t * 0.6, t + 0.04, BlackjackTable.STICK, light);
    }

    // ------------------------------------------------------------------ 카드

    /**
     * 카드 한 장: 가운데 (x, y, z), 회전 yaw (로컬 +Z 가 카드 아래쪽 = 보는 사람 쪽), flip (긴 축으로 뒤집은 각도, π 면 엎은 것).
     * 앞면은 위를, 뒷면은 아래를 보는 사각형 두 장이라 뒤집으면 뒷면이 보인다.
     */
    static void card(VertexConsumer vc, PoseStack m, double x, double y, double z, double yaw, double flip, int card, int light) {
        card(vc, m, x, y, z, yaw, flip, card, light, BlackjackTable.CARD_W, BlackjackTable.CARD_H);
    }

    static void card(VertexConsumer vc, PoseStack m, double x, double y, double z, double yaw, double flip, int card, int light, double w, double h) {
        m.pushPose();
        m.translate(x, y, z);
        m.rotate(Axis.YP.rotation((float) yaw));
        if (flip != 0) m.rotate(Axis.ZP.rotation((float) flip));
        float hw = (float) w / 2, hh = (float) h / 2;
        float[] f = uv(card), b = uv(BlackjackRules.HIDDEN);
        PoseStack.Pose e = m.last();
        float y0 = 0.0004f;
        vc.addVertex(e, -hw, y0, hh).setColor(0xFFFFFFFF).setUv(f[0], f[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, 1, 0);
        vc.addVertex(e, hw, y0, hh).setColor(0xFFFFFFFF).setUv(f[2], f[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, 1, 0);
        vc.addVertex(e, hw, y0, -hh).setColor(0xFFFFFFFF).setUv(f[2], f[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, 1, 0);
        vc.addVertex(e, -hw, y0, -hh).setColor(0xFFFFFFFF).setUv(f[0], f[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, 1, 0);
        vc.addVertex(e, -hw, -y0, -hh).setColor(0xFFFFFFFF).setUv(b[0], b[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, -1, 0);
        vc.addVertex(e, hw, -y0, -hh).setColor(0xFFFFFFFF).setUv(b[2], b[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, -1, 0);
        vc.addVertex(e, hw, -y0, hh).setColor(0xFFFFFFFF).setUv(b[2], b[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, -1, 0);
        vc.addVertex(e, -hw, -y0, hh).setColor(0xFFFFFFFF).setUv(b[0], b[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, -1, 0);
        m.popPose();
    }

    /** 카드 그림 자리 {u0, v0, u1, v1}. 엎은 카드는 뒷면. */
    static float[] uv(int card) {
        int col = card < 0 ? 0 : BlackjackRules.rank(card), row = card < 0 ? 4 : BlackjackRules.suit(card);
        float u0 = col * CELL_W / (float) ATLAS_W, v0 = row * CELL_H / (float) ATLAS_H;
        return new float[]{u0, v0, u0 + CELL_W / (float) ATLAS_W, v0 + CARD_PX_H / (float) ATLAS_H};
    }

    /** 딜러 카드 k 의 자리: 처음 두 장이 가운데, 더 받으면 오른쪽(보는 사람 기준)으로 이어진다. */
    static double[] dealerPos(int k) {
        return new double[]{(k - 0.5) * BlackjackTable.DEALER_STEP, BlackjackTable.DEALER_Z};
    }

    static double ease(double u) {
        u = Mth.clamp(u, 0, 1);
        return 1 - (1 - u) * (1 - u) * (1 - u);
    }

    /**
     * 날아오는 중이면 슈 입구에서 목표까지 호를 그리며 오고, 반쯤 와서 앞면으로 뒤집힌다 (faceUp 이 아니면 엎은 채).
     * 판이 끝나 걷을 때는 버린 카드 통으로 미끄러지며 엎어진다.
     */
    private static void flyCard(VertexConsumer vc, PoseStack m, BlackjackBlockEntity be, double time, double tx, double ty, double tz, double yaw,
                                boolean faceUp, long dealt, int card, int light) {
        double u = (time - dealt) / BlackjackBlockEntity.FLY;
        if (u < 0) return;
        double flip = faceUp ? 0 : Math.PI;
        double x = tx, y = ty, z = tz, a = yaw;
        if (u < 1) {
            double e = ease(u);
            x = BlackjackTable.MOUTH_X + (tx - BlackjackTable.MOUTH_X) * e;
            z = BlackjackTable.MOUTH_Z + (tz - BlackjackTable.MOUTH_Z) * e;
            y = BlackjackTable.MOUTH_Y + (ty - BlackjackTable.MOUTH_Y) * e + Math.sin(Math.PI * u) * 0.09;
            a = yaw * e;
            flip = faceUp ? Math.PI * (1 - Mth.clamp((u - 0.25) / 0.6, 0, 1)) : Math.PI;
        }
        if (be.phase == BlackjackBlockEntity.RESULT) {
            double c = (time - (be.phaseEnd - BlackjackBlockEntity.CLEAR_TICKS)) / BlackjackBlockEntity.CLEAR_TICKS;
            if (c > 0) {
                double e = ease(c);
                x += (BlackjackTable.DISCARD_X - x) * e;
                z += (BlackjackTable.DISCARD_Z - z) * e;
                y += Math.sin(Math.PI * c) * 0.05;
                a += (Math.PI / 2 - a) * e;
                flip = flip + (Math.PI - flip) * Mth.clamp(c * 2, 0, 1);
                if (c >= 1) return;
            }
        }
        card(vc, m, x, y, z, a, flip, card, light);
    }

    private static void drawDealer(VertexConsumer vc, PoseStack m, int light, BlackjackBlockEntity be, double time) {
        for (int k = 0; k < be.dealer.size(); k++) {
            int c = be.dealer.get(k);
            long t = k < be.dealerTimes.size() ? be.dealerTimes.get(k) : 0;
            double[] p = dealerPos(k);
            double y = BlackjackTable.TOP + 0.001 + k * 0.0012;
            boolean hole = k == 1;
            if (hole && be.holeShown && c >= 0) {
                double r = (time - be.revealAt) / 5.0;
                if (r < 1 && time >= t + BlackjackBlockEntity.FLY) {
                    // 엎은 카드를 공개: 긴 축으로 뒤집으며 살짝 들린다
                    card(vc, m, p[0], y + Math.sin(Math.PI * Math.max(0, r)) * 0.06, p[1], 0, Math.PI * (1 - Mth.clamp(r, 0, 1)), c, light);
                    continue;
                }
            }
            flyCard(vc, m, be, time, p[0], y, p[1], 0, !hole || be.holeShown && c >= 0, t, c, light);
        }
    }

    private static void drawDiscards(GeoBuffers buffers, VertexConsumer cards, PoseStack m, int light, BlackjackBlockEntity be) {
        if (be.discards <= 0) return;
        double h = Math.min(0.04, be.discards * 0.00045);
        double hw = BlackjackTable.CARD_H / 2, hd = BlackjackTable.CARD_W / 2;
        box(buffers.getBuffer(RenderTypes.entityCutout(WHITE)), m, BlackjackTable.DISCARD_X - hw, BlackjackTable.TOP + 0.006,
                BlackjackTable.DISCARD_Z - hd, BlackjackTable.DISCARD_X + hw, BlackjackTable.TOP + 0.006 + h, BlackjackTable.DISCARD_Z + hd, BlackjackTable.CARD_EDGE, light);
        card(cards, m, BlackjackTable.DISCARD_X, BlackjackTable.TOP + 0.0062 + h, BlackjackTable.DISCARD_Z, Math.PI / 2, Math.PI, BlackjackRules.HIDDEN, light);
    }

    // ------------------------------------------------------------------ 자리: 카드·칩

    private void drawSeats(GeoBuffers buffers, VertexConsumer cards, PoseStack m, int light, BlackjackBlockEntity be, double time) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        VertexConsumer fade = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        boolean result = be.phase == BlackjackBlockEntity.RESULT;
        double since = time - be.settledAt;
        double clear = result ? (time - (be.phaseEnd - BlackjackBlockEntity.CLEAR_TICKS)) / BlackjackBlockEntity.CLEAR_TICKS : 0;
        for (int s = 0; s < be.seats.length; s++) {
            BlackjackBlockEntity.Seat seat = be.seats[s];
            if (!seat.taken()) continue;
            int owner = 0xFF000000 | RouletteRenderer.ownerColor(seat.player);
            double yaw = BlackjackTable.yaw(s);
            if (seat.hands.isEmpty()) {
                // 베팅 중: 처음 건 칩 더미 (맨 위 칩이 떨어진다)
                double[] c = BlackjackTable.chipPos(s, 0, 1, 0);
                int[] order = RouletteRenderer.stackOrder(seat.chips, 14);
                double[] lift = new double[order.length];
                double drop = time - seat.at;
                if (drop >= 0 && drop < 5 && order.length > 0) lift[order.length - 1] = Math.pow(1 - drop / 5.0, 2) * 0.35;
                stack(vc, m, c[0], c[1], order, lift, owner, light, 255);
                continue;
            }
            int n = seat.hands.size();
            for (int h = 0; h < n; h++) {
                Hand hand = seat.hands.get(h);
                for (int k = 0; k < hand.cards.size(); k++) {
                    double[] p = BlackjackTable.cardPos(s, h, n, k);
                    long t = k < hand.times.size() ? hand.times.get(k) : 0;
                    flyCard(cards, m, be, time, p[0], BlackjackTable.TOP + 0.001 + k * 0.0012, p[1], yaw, true, t, hand.cards.get(k), light);
                }
                if (clear >= 1) continue;
                // 칩: 한 손이고 더블하지 않았으면 처음 건 칩 그대로, 아니면 금액을 칩으로 나눠서
                long base = hand.doubled ? hand.stake / 2 : hand.stake;
                int[] order = n == 1 && !hand.doubled ? RouletteRenderer.stackOrder(seat.chips, 14) : RouletteRenderer.stackOrder(CasinoChips.breakdown(base), 14);
                double[] c = BlackjackTable.chipPos(s, h, n, 0);
                double[] c2 = BlackjackTable.chipPos(s, h, n, 1);
                long back = result && hand.returned >= 0 ? hand.returned : hand.stake;
                if (result && back < hand.stake) {
                    // 진 칩은 딜러 칩 받침 쪽으로 쓸려 가며 사라진다 (서렌더는 절반이 남는다)
                    double u = Mth.clamp((since - 4) / 18.0, 0, 1);
                    if (back > 0) stack(vc, m, c[0], c[1], RouletteRenderer.stackOrder(CasinoChips.breakdown(back), 14), null, owner, light, 255);
                    if (u < 1) {
                        int alpha = (int) (255 * (1 - u));
                        double[] r = rackPoint(c, u);
                        stack(alpha < 255 ? fade : vc, m, r[0], r[1], order, null, owner, light, alpha);
                        if (hand.doubled) {
                            double[] r2 = rackPoint(c2, u);
                            stack(alpha < 255 ? fade : vc, m, r2[0], r2[1], RouletteRenderer.stackOrder(CasinoChips.breakdown(hand.stake - base), 14), null, owner, light, alpha);
                        }
                    }
                    continue;
                }
                stack(vc, m, c[0], c[1], order, null, owner, light, 255);
                if (hand.doubled) stack(vc, m, c2[0], c2[1], RouletteRenderer.stackOrder(CasinoChips.breakdown(hand.stake - base), 14), null, owner, light, 255);
                if (result && back > hand.stake) {
                    // 이긴 칩: 딜러 칩 받침에서 미끄러져 와 옆에 쌓인다
                    double u = ease((since - 6) / 12.0);
                    if (since > 6) {
                        double[] w = BlackjackTable.chipPos(s, h, n, hand.doubled ? -1 : 1);
                        double[] from = {0, BlackjackTable.RACK_Z1};
                        double x = from[0] + (w[0] - from[0]) * u, z = from[1] + (w[1] - from[1]) * u;
                        stack(vc, m, x, z, RouletteRenderer.stackOrder(CasinoChips.breakdown(back - hand.stake), 14), null, 0, light, 255);
                    }
                }
            }
            // 보험 칩: 동그라미 옆 안쪽. 딜러가 블랙잭이 아니면 확인한 뒤 걷혀 간다
            if (seat.insurance > 0 && clear < 1) {
                double[] c = BlackjackTable.seatPoint(s, 0.16, -0.135);
                int[] order = RouletteRenderer.stackOrder(CasinoChips.breakdown(seat.insurance), 10);
                boolean won = be.holeShown && BlackjackRules.natural(be.dealer, false);
                if (won) {
                    stack(vc, m, c[0], c[1], order, null, owner, light, 255);
                    if (result && since > 6) stack(vc, m, c[0] + 0.0, c[1], RouletteRenderer.stackOrder(CasinoChips.breakdown(seat.insurance * 2), 10),
                            null, 0, light, 255);
                } else if (be.phase > BlackjackBlockEntity.INSURANCE) {
                    double u = Mth.clamp((time - be.insuranceAt - 6) / 15.0, 0, 1);
                    if (u < 1) {
                        double[] r = rackPoint(c, u);
                        int alpha = (int) (255 * (1 - u));
                        stack(alpha < 255 ? fade : vc, m, r[0], r[1], order, null, owner, light, alpha);
                    }
                } else stack(vc, m, c[0], c[1], order, null, owner, light, 255);
            }
        }
    }

    /** 칩이 (c) 에서 딜러 칩 받침으로 u 만큼 간 자리. */
    private static double[] rackPoint(double[] c, double u) {
        double e = ease(u);
        return new double[]{c[0] + (0 - c[0]) * e * 0.85, c[1] + (BlackjackTable.RACK_Z1 - c[1]) * e * 0.85};
    }

    /** 칩 더미 하나 (바닥 밑에 주인 색 받침). */
    static void stack(VertexConsumer vc, PoseStack m, double x, double z, int[] order, double[] lift, int owner, int light, int alpha) {
        m.pushPose();
        m.translate(x, BlackjackTable.TOP + 0.001, z);
        m.scale(CHIP_SCALE, CHIP_SCALE, CHIP_SCALE);
        float cr = RouletteRenderer.CR, ct = RouletteRenderer.CT;
        if (owner != 0 && order.length > 0) ownerRing(vc, m, cr + 0.012, (alpha << 24) | (owner & 0xFFFFFF), light);
        for (int i = 0; i < order.length; i++) {
            double up = 0.003 + i * ct + (lift != null && i < lift.length ? lift[i] : 0);
            RouletteRenderer.chip(vc, m, 0, up, 0, order[i], i == order.length - 1, i % 2 == 1, light, alpha);
        }
        m.popPose();
    }

    /** 칩 더미 바닥의 주인 색 고리 (16 조각, 두께 0.01). */
    static void ownerRing(VertexConsumer vc, PoseStack m, double r, int argb, int light) {
        PoseStack.Pose e = m.last();
        int n = 16;
        float y = 0.0015f;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n, r0 = r - 0.01;
            float[][] p = {{(float) (Math.cos(a0) * r), (float) (Math.sin(a0) * r)}, {(float) (Math.cos(a1) * r), (float) (Math.sin(a1) * r)},
                    {(float) (Math.cos(a1) * r0), (float) (Math.sin(a1) * r0)}, {(float) (Math.cos(a0) * r0), (float) (Math.sin(a0) * r0)}};
            for (int k = 3; k >= 0; k--) {
                vc.addVertex(e, p[k][0], y, p[k][1]).setColor(argb).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, 1, 0);
            }
        }
    }

    // ------------------------------------------------------------------ 버튼·강조

    /** 버튼 이름 (펠트에 쓰는 짧은 글). */
    static Component buttonText(BlackjackBlockEntity be, int s, int action) {
        if (action == BlackjackBlockEntity.DEAL) {
            Minecraft mc = Minecraft.getInstance();
            boolean ready = mc.player != null && be.ready.contains(be.seats[s].player);
            return Component.translatable(ready ? "casino.newyearcountdown.blackjack.btn.ready" : "casino.newyearcountdown.blackjack.btn.deal");
        }
        return Component.translatable("casino.newyearcountdown.blackjack.btn." + BlackjackBlockEntity.ACTION_IDS[action]);
    }

    private void drawButtons(GeoBuffers buffers, PoseStack m, BlackjackBlockEntity be, double time, BlackjackClient.Hover hover) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        VertexConsumer glow = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        Minecraft mc = Minecraft.getInstance();
        long money = mc.player == null ? 0 : dev.newyear.countdown.casino.CasinoBank.chipValue(mc.player);
        for (int s = 0; s < be.seats.length; s++) {
            int[] b = be.buttons(s);
            if (b.length == 0) continue;
            boolean mine = mc.player != null && mc.player.getUUID().equals(be.seats[s].player);
            boolean readyDone = b[0] == BlackjackBlockEntity.DEAL && be.ready.contains(be.seats[s].player);
            float pulse = (float) (0.5 + 0.5 * Math.sin(time / 4.0));
            m.pushPose();
            for (int k = 0; k < b.length; k++) {
                double[] c = BlackjackTable.buttonPos(s, k, b.length);
                long cost = be.cost(s, b[k]);
                boolean poor = mine && cost > money;
                boolean hot = hover != null && hover.zone() == BlackjackClient.BUTTON && hover.seat() == s && hover.action() == b[k];
                int color = BUTTON[b[k]];
                if (readyDone) color = 0xFF4A5560;
                if (poor) color = mix(color, 0xFF404448, 0.6);
                if (hot) color = mix(color, 0xFFFFFFFF, 0.28);
                m.pushPose();
                m.translate(c[0], BlackjackTable.TOP, c[1]);
                m.rotate(Axis.YP.rotation((float) BlackjackTable.yaw(s)));
                double hw = BlackjackTable.BTN_W / 2, hd = BlackjackTable.BTN_D / 2;
                double up = hot ? 0.004 : 0.008;
                box(vc, m, -hw, 0.0005, -hd, hw, 0.003, hd, 0xFF0E1A12, FULL_BRIGHT);
                box(vc, m, -hw + 0.006, 0.003, -hd + 0.006, hw - 0.006, 0.003 + up, hd - 0.006, color, FULL_BRIGHT);
                if (!readyDone && (b[k] != BlackjackBlockEntity.DEAL) && mine) {
                    int a = (int) (60 + 70 * pulse);
                    box(glow, m, -hw - 0.006, 0.0008, -hd - 0.006, hw + 0.006, 0.0012, hd + 0.006, (a << 24) | 0xFFE9A8, FULL_BRIGHT);
                }
                Component t = buttonText(be, s, b[k]);
                float scale = 0.0048f;
                float w = GeoBuffers.width(font, t) * scale;
                if (w > BlackjackTable.BTN_W - 0.02) scale *= (float) ((BlackjackTable.BTN_W - 0.02) / w);
                m.translate(0, 0.0035 + up, -4 * scale);
                m.rotate(Axis.XP.rotationDegrees(90));
                m.scale(scale, scale, scale);
                buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, poor ? 0xFFB0B4B8 : BUTTON_INK[b[k]], false, 0, FULL_BRIGHT);
                m.popPose();
            }
            m.popPose();
        }
    }

    static int mix(int a, int b, double t) {
        int r = (int) Math.round((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int g = (int) Math.round((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (a & 0xFF000000) | r << 16 | g << 8 | bl;
    }

    /** 칩을 든 채 자리를 가리키면 동그라미 테두리가 빛나고, 놓일 자리에 반투명 칩. 칩 받침·안내판도 테두리 빛. */
    private void drawHover(GeoBuffers buffers, PoseStack m, BlackjackBlockEntity be, BlackjackClient.Hover h, double time) {
        VertexConsumer glow = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        float pulse = (float) (0.5 + 0.5 * Math.sin(time / 3.0));
        int a = (int) (90 + 80 * pulse);
        switch (h.zone()) {
            case BlackjackClient.SEAT -> {
                if (be.phase != BlackjackBlockEntity.OPEN) return;
                double[] c = BlackjackTable.seat(h.seat());
                boolean free = !be.seats[h.seat()].taken() || BlackjackClient.isMine(be.seats[h.seat()]);
                int rgb = free ? 0xFFE9A8 : 0xFF6A6A;
                ringGlow(glow, m, c[0], c[1], BlackjackTable.CIRCLE_R, (a << 24) | rgb);
                int tier = RouletteClient.heldTier();
                if (free && tier >= 0) {
                    int[] order = RouletteRenderer.stackOrder(be.seats[h.seat()].chips, 14);
                    m.pushPose();
                    m.translate(c[0], BlackjackTable.TOP + 0.001, c[1]);
                    m.scale(CHIP_SCALE, CHIP_SCALE, CHIP_SCALE);
                    RouletteRenderer.chip(glow, m, 0, 0.003 + order.length * RouletteRenderer.CT + 0.02, 0, tier, true, false, FULL_BRIGHT, 120);
                    m.popPose();
                }
            }
            case BlackjackClient.RACK -> box(glow, m, BlackjackTable.RACK_X0 - 0.01, BlackjackTable.TOP + BlackjackTable.RACK_H + 0.001, BlackjackTable.RACK_Z0 - 0.01,
                    BlackjackTable.RACK_X1 + 0.01, BlackjackTable.TOP + BlackjackTable.RACK_H + 0.004, BlackjackTable.RACK_Z1 + 0.01, (a / 2 << 24) | 0xFFE9A8, FULL_BRIGHT);
            case BlackjackClient.SIGN -> box(glow, m, BlackjackTable.SIGN_X0, BlackjackTable.SIGN_Y1 + 0.002, BlackjackTable.SIGN_FACE_Z - 0.02,
                    BlackjackTable.SIGN_X1, BlackjackTable.SIGN_Y1 + 0.006, BlackjackTable.SIGN_FACE_Z + 0.004, (a << 24) | 0xFFE9A8, FULL_BRIGHT);
            default -> {
            }
        }
    }

    /** 펠트 위 고리 빛 (반지름 r, 24 조각). */
    static void ringGlow(VertexConsumer vc, PoseStack m, double cx, double cz, double r, int argb) {
        int n = 24;
        double y = BlackjackTable.TOP + 0.0015;
        PoseStack.Pose e = m.last();
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            double r0 = r - 0.012, r1 = r + 0.014;
            float[][] pts = {{(float) (cx + Math.cos(a0) * r1), (float) (cz + Math.sin(a0) * r1)}, {(float) (cx + Math.cos(a1) * r1), (float) (cz + Math.sin(a1) * r1)},
                    {(float) (cx + Math.cos(a1) * r0), (float) (cz + Math.sin(a1) * r0)}, {(float) (cx + Math.cos(a0) * r0), (float) (cz + Math.sin(a0) * r0)}};
            for (int k = 3; k >= 0; k--) {
                vc.addVertex(e, pts[k][0], (float) y, pts[k][1]).setColor(argb).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, 0, 1, 0);
            }
        }
    }

    // ------------------------------------------------------------------ 글

    /** 펠트에 인쇄된 규칙: 딜러 쪽을 감싸는 호 세 줄 (블랙잭 배당 · 딜러 17 규칙 · 보험). */
    private void drawFeltText(GeoBuffers buffers, PoseStack m, BlackjackRules.Config cfg) {
        Component pay = Component.translatable("casino.newyearcountdown.blackjack.felt.payout",
                Component.translatable("casino.newyearcountdown.blackjack.opt.payout." + cfg.get(BlackjackRules.OPT_PAYOUT))).withStyle(ChatFormatting.BOLD);
        arcText(buffers, m, pay, 1.12, 0.84, 0.0095f, 0xFFE8C46A);
        Component s17 = Component.translatable(cfg.h17() ? "casino.newyearcountdown.blackjack.felt.h17" : "casino.newyearcountdown.blackjack.felt.s17");
        arcText(buffers, m, s17, 0.94, 0.70, 0.0062f, 0xFFDCE7DA);
        if (cfg.insurance()) arcText(buffers, m, Component.translatable("casino.newyearcountdown.blackjack.felt.insurance"), 0.80, 0.595, 0.0062f, 0xFFE8C46A);
    }

    /** 반지름 (a, b) 타원 호를 따라 글자를 하나씩 눕혀 쓴다 (글자 위가 딜러 쪽, 앞에서 왼쪽→오른쪽으로 읽힌다). */
    private void arcText(GeoBuffers buffers, PoseStack m, Component text, double a, double b, float scale, int color) {
        String s = text.getString();
        net.minecraft.network.chat.Style style = text.getStyle();
        int n = 200;
        double[] len = new double[n + 1];
        double t0 = -Math.PI * 0.48, t1 = Math.PI * 0.48;
        for (int i = 1; i <= n; i++) {
            double p0 = t0 + (t1 - t0) * (i - 1) / n, p1 = t0 + (t1 - t0) * i / n;
            len[i] = len[i - 1] + Math.hypot(a * (Math.sin(p1) - Math.sin(p0)), b * (Math.cos(p1) - Math.cos(p0)));
        }
        double total = 0;
        int[] cps = s.codePoints().toArray();
        double[] w = new double[cps.length];
        for (int i = 0; i < cps.length; i++) {
            w[i] = GeoBuffers.width(font, Component.literal(new String(Character.toChars(cps[i]))).withStyle(style)) * scale;
            total += w[i];
        }
        double start = len[n] / 2 - total / 2, at = start;
        for (int i = 0; i < cps.length; i++) {
            double mid = at + w[i] / 2;
            at += w[i];
            int k = 1;
            while (k < n && len[k] < mid) k++;
            double f = (mid - len[k - 1]) / Math.max(1e-9, len[k] - len[k - 1]);
            double th = t0 + (t1 - t0) * (k - 1 + f) / n;
            double x = a * Math.sin(th), z = BlackjackTable.ZB + b * Math.cos(th);
            double tx = a * Math.cos(th), tz = -b * Math.sin(th);   // 접선 (+x 쪽)
            float rot = (float) Math.atan2(-tz, tx);
            m.pushPose();
            m.translate(x, BlackjackTable.TOP + 0.0012, z);
            m.rotate(Axis.YP.rotation(rot));
            m.translate(0, 0, -4 * scale);
            m.rotate(Axis.XP.rotationDegrees(90));
            m.scale(scale, scale, scale);
            Component ch = Component.literal(new String(Character.toChars(cps[i]))).withStyle(style);
            buffers.text(m, ch, -GeoBuffers.width(font, ch) / 2f, 0, color, false, 0, FULL_BRIGHT);
            m.popPose();
        }
    }

    /** 테이블 규칙 안내판: 제목, 베팅 한도, 배당·덱 수. */
    private void drawSign(GeoBuffers buffers, PoseStack m, BlackjackBlockEntity be) {
        BlackjackRules.Config c = be.config;
        double cx = (BlackjackTable.SIGN_X0 + BlackjackTable.SIGN_X1) / 2;
        double room = BlackjackTable.SIGN_X1 - BlackjackTable.SIGN_X0 - 0.05;
        Component[] lines = {
                Component.translatable("casino.newyearcountdown.blackjack.sign.title").withStyle(ChatFormatting.BOLD),
                Component.translatable("casino.newyearcountdown.blackjack.sign.limit", CasinoChips.format(c.minBet()), CasinoChips.format(c.maxBet())),
                Component.translatable("casino.newyearcountdown.blackjack.sign.rules",
                        Component.translatable("casino.newyearcountdown.blackjack.opt.payout." + c.get(BlackjackRules.OPT_PAYOUT)), c.decks())};
        int[] colors = {0xFFE8C46A, 0xFFFFFFFF, 0xFFB8C4D0};
        double y = BlackjackTable.SIGN_Y1 - 0.024;
        for (int i = 0; i < lines.length; i++) {
            float scale = i == 0 ? 0.0034f : 0.0027f;
            float w = GeoBuffers.width(font, lines[i]) * scale;
            if (w > room) scale *= (float) (room / w);
            m.pushPose();
            m.translate(cx, y, BlackjackTable.SIGN_FACE_Z + 0.0018);
            m.scale(scale, -scale, scale);
            buffers.text(m, lines[i], -GeoBuffers.width(font, lines[i]) / 2f, 0, colors[i], false, 0, FULL_BRIGHT);
            m.popPose();
            y -= i == 0 ? 0.034 : 0.028;
        }
    }

    /** 난간 위, 자리마다 앉은 사람 이름 (차례면 금색). */
    private void drawNames(GeoBuffers buffers, PoseStack m, BlackjackBlockEntity be) {
        for (int s = 0; s < be.seats.length; s++) {
            BlackjackBlockEntity.Seat seat = be.seats[s];
            Component t = seat.taken() ? Component.literal(seat.name)
                    : Component.translatable("casino.newyearcountdown.blackjack.seat", s + 1);
            int color = !seat.taken() ? 0x90D9C9A8 : s == be.activeSeat ? 0xFFFFD54F : 0xFF000000 | RouletteRenderer.ownerColor(seat.player);
            double[] p = BlackjackTable.seatPoint(s, 0, railOut(s));
            float scale = 0.0042f;
            float w = GeoBuffers.width(font, t) * scale;
            if (w > 0.5) scale *= (float) (0.5 / w);
            m.pushPose();
            m.translate(p[0], BlackjackTable.RAIL_TOP + 0.0015, p[1]);
            m.rotate(Axis.YP.rotation((float) BlackjackTable.yaw(s)));
            m.translate(0, 0, -4 * scale);
            m.rotate(Axis.XP.rotationDegrees(90));
            m.scale(scale, scale, scale);
            buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, color, false, 0, FULL_BRIGHT);
            m.popPose();
        }
    }

    private static final double[] RAIL_OUT = new double[BlackjackTable.SEATS];

    /** 자리 중심에서 바깥으로 난간 가운데(가장 높은 띠)까지의 거리. */
    private static double railOut(int s) {
        if (RAIL_OUT[s] > 0) return RAIL_OUT[s];
        double a = BlackjackTable.A_IN + (BlackjackTable.A_OUT - BlackjackTable.A_IN) * 0.5, b = BlackjackTable.B_IN + (BlackjackTable.B_OUT - BlackjackTable.B_IN) * 0.5;
        double d = 0;
        for (; d < 1.5; d += 0.005) {
            double[] p = BlackjackTable.seatPoint(s, 0, d);
            if (!BlackjackTable.inD(p[0], p[1], a, b)) break;
        }
        return RAIL_OUT[s] = d;
    }

    /** 손의 합 글 (공중에 뜬 작은 글): 블랙잭·버스트·소프트 합, 결과가 나오면 승패와 받은 칩. */
    static Component handLabel(Hand h, boolean result, List<Integer> dealer) {
        if (result && h.returned >= 0) {
            int out = BlackjackRules.outcome(h, dealer);
            long net = h.returned - h.stake;
            String key = switch (out) {
                case BlackjackRules.BLACKJACK -> "blackjack";
                case BlackjackRules.WIN -> "win";
                case BlackjackRules.PUSH -> "push";
                case BlackjackRules.SURRENDER -> "surrender";
                case BlackjackRules.BUST -> "bust";
                default -> "lose";
            };
            return Component.translatable("casino.newyearcountdown.blackjack.label." + key, CasinoChips.format(Math.abs(net)));
        }
        if (h.natural()) return Component.translatable("casino.newyearcountdown.blackjack.label.natural");
        if (h.busted()) return Component.translatable("casino.newyearcountdown.blackjack.label.busted");
        if (h.surrendered) return Component.translatable("casino.newyearcountdown.blackjack.label.surrendered");
        int t = h.total();
        if (BlackjackRules.soft(h.cards) && t < 21 && !h.done) return Component.literal((t - 10) + " / " + t);
        return Component.literal(String.valueOf(t));
    }

    static int labelColor(Hand h, boolean result, List<Integer> dealer) {
        if (result && h.returned >= 0) {
            return switch (BlackjackRules.outcome(h, dealer)) {
                case BlackjackRules.BLACKJACK -> 0xFFFFD54F;
                case BlackjackRules.WIN -> 0xFF7BE08A;
                case BlackjackRules.PUSH -> 0xFFFFFFFF;
                default -> 0xFFFF7A7A;
            };
        }
        if (h.natural()) return 0xFFFFD54F;
        if (h.busted()) return 0xFFFF6A6A;
        return h.total() == 21 ? 0xFF7BE08A : 0xFFFFFFFF;
    }

    private void drawLabels(GeoBuffers buffers, PoseStack m, CameraRenderState camera, float yaw, BlackjackBlockEntity be, double time) {
        boolean result = be.phase == BlackjackBlockEntity.RESULT;
        double clear = result ? (time - (be.phaseEnd - BlackjackBlockEntity.CLEAR_TICKS)) / BlackjackBlockEntity.CLEAR_TICKS : 0;
        if (clear < 0.3) {
            for (int s = 0; s < be.seats.length; s++) {
                BlackjackBlockEntity.Seat seat = be.seats[s];
                int n = seat.hands.size();
                for (int h = 0; h < n; h++) {
                    Hand hand = seat.hands.get(h);
                    if (hand.cards.size() < 2 || hand.times.isEmpty() || time < hand.times.get(hand.times.size() - 1) + BlackjackBlockEntity.FLY) continue;
                    double[] p = BlackjackTable.cardPos(s, h, n, Math.max(0, hand.cards.size() - 1));
                    boolean active = s == be.activeSeat && h == be.activeHand && be.phase == BlackjackBlockEntity.PLAYING;
                    label(buffers, m, camera, yaw, handLabel(hand, result, be.dealer), p[0], BlackjackTable.TOP + 0.2, p[1], active ? 0.011f : 0.0085f,
                            labelColor(hand, result, be.dealer), active ? 0x80403000 : 0x60000000);
                }
            }
            // 딜러 합: 엎은 카드가 있으면 보이는 카드만
            if (be.dealer.size() >= 2 && !be.dealerTimes.isEmpty() && time >= be.dealerTimes.get(be.dealerTimes.size() - 1) + BlackjackBlockEntity.FLY) {
                List<Integer> shown = be.holeShown ? be.dealer : be.dealer.subList(0, 1);
                int total = BlackjackRules.total(shown);
                Component t = BlackjackRules.natural(be.dealer, false) && be.holeShown ? Component.translatable("casino.newyearcountdown.blackjack.label.natural")
                        : total > 21 ? Component.translatable("casino.newyearcountdown.blackjack.label.busted") : Component.literal(String.valueOf(total));
                int color = total > 21 ? 0xFFFF6A6A : 0xFFFFFFFF;
                double[] p = dealerPos(Math.max(0, be.dealer.size() - 1));
                label(buffers, m, camera, yaw, t, (dealerPos(0)[0] + p[0]) / 2, BlackjackTable.TOP + 0.22, BlackjackTable.DEALER_Z, 0.01f, color, 0x60000000);
            }
        }
        // 눈사람 위: 진행
        Component line;
        int color = 0xFFFFFFFF;
        float scale = 0.016f;
        long now = (long) time;
        switch (be.phase) {
            case BlackjackBlockEntity.SHUFFLE -> line = Component.translatable("casino.newyearcountdown.blackjack.status.shuffle");
            case BlackjackBlockEntity.DEALING -> line = Component.translatable("casino.newyearcountdown.blackjack.status.dealing");
            case BlackjackBlockEntity.INSURANCE -> line = Component.translatable("casino.newyearcountdown.blackjack.status.insurance", secs(be.phaseEnd - now));
            case BlackjackBlockEntity.PLAYING -> {
                BlackjackBlockEntity.Seat seat = be.activeSeat >= 0 ? be.seats[be.activeSeat] : null;
                line = seat == null ? Component.empty() : Component.translatable("casino.newyearcountdown.blackjack.status.turn", seat.name, secs(be.turnEnd - now));
                color = 0xFFFFE9A8;
            }
            case BlackjackBlockEntity.DEALER -> line = Component.translatable("casino.newyearcountdown.blackjack.status.dealer");
            case BlackjackBlockEntity.RESULT -> {
                line = be.history.isEmpty() ? Component.empty() : BlackjackBlockEntity.dealerText(be.history.get(0));
                scale = 0.022f;
                color = 0xFFFFD54F;
            }
            default -> {
                if (!be.anyTaken()) {
                    line = Component.translatable("casino.newyearcountdown.blackjack.status.idle");
                    color = 0xFFFFE9A8;
                } else {
                    line = Component.translatable("casino.newyearcountdown.blackjack.status.betting", secs(be.deadline - now), BlackjackClient.readyCount(be), be.players().size());
                    color = ((int) (time / 8)) % 2 == 0 ? 0xFFFFFFFF : 0xFFFFD54F;
                }
            }
        }
        label(buffers, m, camera, yaw, line, BlackjackTable.SNOW_X, BlackjackTable.HAT_TOP + 0.22, BlackjackTable.SNOW_Z, scale, color, 0x60000000);
    }

    static long secs(long ticks) {
        return Math.max(0, (ticks + 19) / 20);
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
