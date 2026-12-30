package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.RouletteBlockEntity;
import dev.newyear.countdown.casino.RouletteRules;
import dev.newyear.countdown.casino.RouletteSpin;
import dev.newyear.countdown.casino.RouletteTable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 룰렛 테이블 렌더러: 테이블(RouletteTable.PARTS), 베팅판 펠트(텍스처 한 장), 휠(돌아가는 로터·프렛·원뿔·눈꽃 손잡이),
 * 눈뭉치 공, 자리마다 쌓인 칩, 내가 가리키는 베팅 자리 강조, 결과 칸의 꼬마 눈사람 표시, 휠 위 상태 글자, 결과 전광판.
 * 휠과 공은 서버가 보낸 (스핀 시작 시각, 출발 칸, 결과) 로 RouletteSpin 이 계산한 자리에 그린다.
 */
public class RouletteRenderer implements BlockEntityRenderer<RouletteBlockEntity, BeState<RouletteBlockEntity>> {
    static final Identifier FELT = ModReg.id("textures/entity/casino/roulette_felt.png");
    static final Identifier ROTOR = ModReg.id("textures/entity/casino/roulette_rotor.png");
    static final Identifier WHITE = JjanTableRenderer.WHITE;
    private static final int FULL_BRIGHT = 0xF000F0;
    /** 칩 반지름·두께 (블록). */
    static final float CR = 0.068f, CT = 0.021f;
    private static final int[] OWNER = {0xFFE5534B, 0xFF4FA3E0, 0xFF5DD39E, 0xFFB47CE0, 0xFFF29A4A, 0xFF4ED3C6, 0xFFF06292, 0xFF9CCC65};
    private static final int ME = 0xFFFFD54F;
    /** 원뿔 층 {반지름, 높이}. */
    private static final float[][] CONE = {{0.34f, 0.03f}, {0.28f, 0.055f}, {0.22f, 0.08f}, {0.16f, 0.10f}, {0.10f, 0.115f}};
    private static final List<float[][]> CONE_ROWS = new ArrayList<>();

    static {
        for (float[] c : CONE) CONE_ROWS.add(discRows(c[0]));
    }

    /** 움직이지 않는 부분 (처음 그릴 때 한 번 만든다). */
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(RouletteRenderer::drawStatic));

    private static final GeoBuffers.Part ROTOR_PART = new GeoBuffers.Part(p -> rotor(p.providers, p.m, p.light));

    private final Font font;

    public RouletteRenderer(BlockEntityRendererProvider.Context ctx) {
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
    public BeState<RouletteBlockEntity> createRenderState() {
        return new BeState<>();
    }

    @Override
    public void extractRenderState(RouletteBlockEntity be, BeState<RouletteBlockEntity> state, float partialTicks, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, camera, breakProgress);
        state.be = be;
        state.partialTicks = partialTicks;
    }

    @Override
    public void submit(BeState<RouletteBlockEntity> state, PoseStack m, SubmitNodeCollector collector, CameraRenderState camera) {
        RouletteBlockEntity be = state.be;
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

        m.pushPose();
        m.translate(0.5, 0, 0.5);
        m.rotate(Axis.YP.rotationDegrees(-yaw));
        buffers.mesh(STATIC.get(), m, light);
        drawFelt(buffers, m, light);

        double rotor = be.rotorAngle(time);
        drawRotor(buffers, m, light, rotor);
        drawBall(buffers, m, light, be, time, rotor);
        RouletteClient.Hover hover = RouletteClient.hover();
        boolean hovered = hover != null && hover.pos().equals(be.getBlockPos());
        if (dist < 40) {
            drawChips(buffers, m, light, be, time);
            if (hovered) drawHover(buffers, m, hover, time);
            if (be.phase == RouletteBlockEntity.RESULT && be.result >= 0) drawWinner(buffers, m, light, be.result, time);
        }
        if (dist < 24) drawBoard(buffers, m, be);
        if (dist < 18) drawStatus(buffers, m, camera, yaw, be, time);
        m.popPose();
        buffers.flush(collector);
    }

    // ------------------------------------------------------------------ 테이블

    static Identifier tex(String name) {
        return JjanTableRenderer.tex(name);
    }

    static void drawStatic(BellModel.Painter p) {
        for (RouletteTable.Part part : RouletteTable.PARTS) {
            p.setTranslucent(part.translucent());
            p.use(tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
        p.setTranslucent(false);
    }

    private static void drawFelt(GeoBuffers buffers, PoseStack m, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(FELT));
        quadUp(vc, m.last(), (float) RouletteTable.FX0, (float) RouletteTable.FZ0, (float) RouletteTable.FX1, (float) RouletteTable.FZ1,
                (float) RouletteTable.TOP + 0.0005f, 0, 0, 1, 1, 0xFFFFFFFF, light);
    }

    /** 설치 홀로그램: 테이블 조각 + 펠트 판 + 휠 원판. */
    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        BellModel.Painter p = new BellModel.Painter(buffers, m, FULL_BRIGHT, argb);
        drawStatic(p);
        p.use(WHITE, RouletteTable.FELT);
        p.box((float) RouletteTable.FX0, (float) RouletteTable.TOP - 0.01f, (float) RouletteTable.FZ0,
                (float) RouletteTable.FX1, (float) RouletteTable.TOP, (float) RouletteTable.FZ1);
    }

    /** 위를 보는 사각형 하나 (UV 지정). */
    static void quadUp(VertexConsumer vc, PoseStack.Pose e, float x0, float z0, float x1, float z1, float y,
                       float u0, float v0, float u1, float v1, int argb, int light) {
        vc.addVertex(e, x0, y, z1).setColor(argb).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, 1, 0);
        vc.addVertex(e, x1, y, z1).setColor(argb).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, 1, 0);
        vc.addVertex(e, x1, y, z0).setColor(argb).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, 1, 0);
        vc.addVertex(e, x0, y, z0).setColor(argb).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, 1, 0);
    }

    private static void box(VertexConsumer vc, PoseStack m, double x0, double y0, double z0, double x1, double y1, double z1, int argb, int light) {
        JjanGlassMesh.box(vc, m.last(), (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, argb, light);
    }

    // ------------------------------------------------------------------ 휠

    /** 반지름 r 원판을 1/32 블록 행으로 나눈 상자들 {x0, z0, x1, z1} (중심 원점). */
    private static float[][] discRows(float r) {
        List<float[]> rows = new ArrayList<>();
        float step = 1f / 32f;
        int n = (int) Math.ceil(r / step);
        for (int j = -n; j < n; j++) {
            float zc = (j + 0.5f) * step;
            if (Math.abs(zc) >= r) continue;
            float xo = Math.round((float) Math.sqrt(r * r - zc * zc) / step) * step;
            if (xo > 0) rows.add(new float[]{-xo, j * step, xo, (j + 1) * step});
        }
        return rows.toArray(new float[0][]);
    }

    private static void drawRotor(GeoBuffers buffers, PoseStack m, int light, double angle) {
        m.pushPose();
        m.translate(RouletteTable.WX, 0, RouletteTable.WZ);
        m.rotate(Axis.YP.rotation((float) angle));
        ROTOR_PART.draw(buffers, m, light);
        m.popPose();
    }

    /** 돌아가는 부분의 모양 (휠 가운데가 원점). */
    private static void rotor(GeoBuffers buffers, PoseStack m, int light) {
        float r = (float) RouletteTable.R_ROTOR;
        quadUp(buffers.cutout(ROTOR), m.last(), -r, -r, r, r, (float) RouletteTable.Y_ROTOR, 0, 0, 1, 1, 0xFFFFFFFF, light);
        VertexConsumer vc = buffers.cutout(WHITE);
        // 칸 사이 놋쇠 프렛
        float y = (float) RouletteTable.Y_ROTOR;
        for (int i = 0; i < RouletteRules.POCKETS; i++) {
            m.pushPose();
            m.rotate(Axis.YP.rotation((float) (RouletteSpin.pocketAngle(i) + Math.PI / RouletteRules.POCKETS)));
            box(vc, m, RouletteTable.R_POCKET_IN, y, -0.006, RouletteTable.R_NUM_IN + 0.004, y + 0.024, 0.006, RouletteTable.BRASS, light);
            m.popPose();
        }
        // 칸 바깥 테두리 고리 (놋쇠, 16조각)
        for (int i = 0; i < 16; i++) {
            m.pushPose();
            m.rotate(Axis.YP.rotation((float) (i * Math.PI / 8)));
            float a = (float) (RouletteTable.R_NUM_IN * Math.tan(Math.PI / 16)) + 0.004f;
            box(vc, m, RouletteTable.R_NUM_IN - 0.006, y, -a, RouletteTable.R_NUM_IN + 0.006, y + 0.012, a, RouletteTable.BRASS, light);
            m.popPose();
        }
        // 호두나무 원뿔 (픽셀 원판을 층층이, 위로 갈수록 밝게) 과 놋쇠 눈꽃 손잡이
        int[] coneColor = {RouletteTable.WALNUT_DARK, RouletteTable.WALNUT, RouletteTable.WALNUT_EDGE, 0xFF6A4528, RouletteTable.GOLD_DARK};
        float base = y;
        for (int k = 0; k < CONE.length; k++) {
            float y1 = y + CONE[k][1];
            for (float[] row : CONE_ROWS.get(k)) box(vc, m, row[0], base, row[1], row[2], y1, row[3], coneColor[k], light);
            base = y1;
        }
        float top = base;
        box(vc, m, -0.025, top, -0.025, 0.025, top + 0.13, 0.025, RouletteTable.BRASS, light);
        float arm = top + 0.10f;
        for (int k = 0; k < 2; k++) {
            m.pushPose();
            m.rotate(Axis.YP.rotation((float) (k * Math.PI / 2)));
            box(vc, m, -0.15, arm, -0.012, 0.15, arm + 0.024, 0.012, RouletteTable.BRASS, light);
            for (float s : new float[]{-1, 1}) {
                box(vc, m, s * 0.15 - 0.022, arm - 0.008, -0.022, s * 0.15 + 0.022, arm + 0.032, 0.022, RouletteTable.GOLD, light);
                // 눈꽃 가지
                box(vc, m, s * 0.09 - 0.008, arm + 0.004, -0.04, s * 0.09 + 0.008, arm + 0.02, 0.04, RouletteTable.BRASS, light);
            }
            m.popPose();
        }
        box(vc, m, -0.035, top + 0.13, -0.035, 0.035, top + 0.165, 0.035, RouletteTable.GOLD, light);
    }

    private static void drawBall(GeoBuffers buffers, PoseStack m, int light, RouletteBlockEntity be, double time, double rotor) {
        double sec = (time - be.spinStart) / 20.0;
        boolean spinning = be.result >= 0 && sec >= 0 && sec < RouletteSpin.SETTLE;
        double rel, rn, hop;
        if (spinning) {
            rel = RouletteSpin.ballRelative(sec, be.from, be.result);
            rn = RouletteSpin.ballRadius(sec);
            hop = RouletteSpin.hop(sec);
        } else {
            rel = RouletteSpin.pocketAngle(RouletteRules.pocketOf(be.restingNumber()));
            rn = 0;
            hop = 0;
        }
        double a = rotor + rel;
        double r = Mth.lerp(rn, RouletteTable.BALL_R_POCKET, RouletteTable.BALL_R_TRACK);
        double y = Mth.lerp(rn, RouletteTable.BALL_Y_POCKET, RouletteTable.BALL_Y_TRACK) + hop;
        double x = RouletteTable.WX + Math.cos(a) * r, z = RouletteTable.WZ - Math.sin(a) * r;
        float b = (float) RouletteTable.BALL;
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        m.pushPose();
        m.translate(x, y, z);
        m.rotate(Axis.YP.rotation((float) a));
        if (spinning) m.rotate(Axis.ZP.rotation((float) (time * 0.9)));
        // 눈뭉치: 큰 정육면체 + 덧붙은 눈 몇 조각
        box(vc, m, -b, -b, -b, b, b, b, 0xFFF7FAFF, FULL_BRIGHT);
        box(vc, m, -b * 0.7, b * 0.6, -b * 0.7, b * 0.7, b * 1.15, b * 0.5, 0xFFFFFFFF, FULL_BRIGHT);
        box(vc, m, b * 0.6, -b * 0.5, -b * 0.4, b * 1.12, b * 0.4, b * 0.6, 0xFFE8F0FA, FULL_BRIGHT);
        m.popPose();
    }

    // ------------------------------------------------------------------ 칩

    static int ownerColor(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(id)) return ME;
        return OWNER[Math.floorMod(id.hashCode(), OWNER.length)];
    }

    /** 칩 한 장 (가운데 (x, z), 바닥 높이 y): 둥글게 보이는 십자 몸통 + 테두리 무늬 4개 + (맨 위면) 가운데 장식. */
    static void chip(VertexConsumer vc, PoseStack m, double x, double y, double z, int tier, boolean top, boolean odd, int light, int alpha) {
        int a = alpha << 24;
        int body = a | (odd ? CasinoChips.SHADE[tier] : CasinoChips.BODY[tier]);
        int spot = a | CasinoChips.SPOT[tier];
        float r = CR, w = CR * 0.62f, t = CT;
        box(vc, m, x - r, y, z - w, x + r, y + t, z + w, body, light);
        box(vc, m, x - w, y, z - r, x + w, y + t, z + r, body, light);
        float s = CR * 0.2f, e = 0.0015f;
        box(vc, m, x + r - 0.004, y + 0.002, z - s, x + r + e, y + t - 0.002, z + s, spot, light);
        box(vc, m, x - r - e, y + 0.002, z - s, x - r + 0.004, y + t - 0.002, z + s, spot, light);
        box(vc, m, x - s, y + 0.002, z + r - 0.004, x + s, y + t - 0.002, z + r + e, spot, light);
        box(vc, m, x - s, y + 0.002, z - r - e, x + s, y + t - 0.002, z - r + 0.004, spot, light);
        if (top) {
            float k = CR * 0.42f;
            box(vc, m, x - k, y + t, z - k, x + k, y + t + 0.0015, z + k, a | CasinoChips.INLAY[tier], light);
            float d = CR * 0.14f;
            box(vc, m, x - d, y + t + 0.0015, z - d, x + d, y + t + 0.003, z + d, spot, light);
            // 윗면 가장자리의 무늬 끝
            box(vc, m, x + r - 0.018, y + t, z - s, x + r, y + t + 0.0012, z + s, spot, light);
            box(vc, m, x - r, y + t, z - s, x - r + 0.018, y + t + 0.0012, z + s, spot, light);
            box(vc, m, x - s, y + t, z + r - 0.018, x + s, y + t + 0.0012, z + r, spot, light);
            box(vc, m, x - s, y + t, z - r, x + s, y + t + 0.0012, z - r + 0.018, spot, light);
        }
        if (tier == CasinoChips.WATCH) watch(vc, m, x, y, z, top, a, light);
    }

    /** 자정의 회중시계: 칩 몸통에 용두, 맨 위면 넓은 상아 문자판과 열두 시에 겹친 두 바늘 (짧고 굵은 시침이 옆으로 비어져 나온다). */
    private static void watch(VertexConsumer vc, PoseStack m, double x, double y, double z, boolean top, int a, int light) {
        double r = CR, t = CT;
        int gold = a | CasinoChips.SPOT[CasinoChips.WATCH], navy = a | CasinoChips.SHADE[CasinoChips.WATCH], dial = a | CasinoChips.INLAY[CasinoChips.WATCH];
        box(vc, m, x - r * 0.12, y + t * 0.2, z - r * 1.28, x + r * 0.12, y + t * 0.8, z - r, gold, light);
        if (!top) return;
        double k = r * 0.68, n = r * 0.48, h = y + t + 0.0032;
        box(vc, m, x - k, y + t, z - n, x + k, h, z + n, dial, light);
        box(vc, m, x - n, y + t, z - k, x + n, h, z + k, dial, light);
        box(vc, m, x - r * 0.05, h, z - r * 0.6, x + r * 0.05, h + 0.0012, z + r * 0.08, navy, light);
        box(vc, m, x - r * 0.05, h, z - r * 0.38, x + r * 0.15, h + 0.0014, z + r * 0.08, navy, light);
        box(vc, m, x - r * 0.09, h, z - r * 0.09, x + r * 0.09, h + 0.002, z + r * 0.09, gold, light);
    }

    /** 쌓을 칩 순서: 큰 칩이 아래. 너무 많으면 maxShown 장까지만. */
    static int[] stackOrder(int[] counts, int maxShown) {
        List<Integer> l = new ArrayList<>();
        for (int t = CasinoChips.TIERS - 1; t >= 0; t--) for (int i = 0; i < counts[t]; i++) l.add(t);
        int n = Math.min(maxShown, l.size());
        int[] out = new int[n];
        // 너무 많으면 종류마다 비율을 지켜 줄인다 (맨 위 칩 종류는 그대로)
        double step = l.size() / (double) n;
        for (int i = 0; i < n; i++) out[i] = l.get(Math.min(l.size() - 1, (int) Math.floor(i * step)));
        if (n > 0) out[n - 1] = l.get(l.size() - 1);
        return out;
    }

    /** 한 자리에 여러 사람이 걸면 사람마다 조금씩 비켜 쌓는다. */
    private static final double[][] OFFSETS = {{0, 0}, {0.05, -0.045}, {-0.05, 0.045}, {0.05, 0.045}, {-0.05, -0.045}, {0, 0.07}, {0, -0.07}, {0.075, 0}};

    private void drawChips(GeoBuffers buffers, PoseStack m, int light, RouletteBlockEntity be, double time) {
        if (be.bets.isEmpty()) return;
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        VertexConsumer fade = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        Map<Integer, Integer> perSpot = new HashMap<>();
        boolean result = be.phase == RouletteBlockEntity.RESULT && be.result >= 0;
        double since = time - (be.spinStart + RouletteSpin.SPIN_TICKS);
        for (RouletteBlockEntity.Bet b : be.bets) {
            RouletteRules.Spot s = RouletteRules.spot(b.spot);
            if (s == null) continue;
            int k = perSpot.merge(b.spot, 1, Integer::sum) - 1;
            double[] o = OFFSETS[k % OFFSETS.length];
            double x = RouletteTable.layoutToX(s.u()) + o[0], z = RouletteTable.layoutToZ(s.v()) + o[1];
            double y = RouletteTable.TOP;
            int alpha = 255;
            boolean won = result && s.wins(be.result);
            if (result && !won) {
                // 진 칩은 딜러 쪽으로 쓸려 가며 사라진다
                double u = Mth.clamp((since - 8) / 22.0, 0, 1);
                if (u >= 1) continue;
                z -= u * u * 0.9;
                alpha = (int) (255 * (1 - u));
            }
            VertexConsumer out = alpha < 255 ? fade : vc;
            box(out, m, x - CR - 0.012, y, z - CR - 0.012, x + CR + 0.012, y + 0.0025, z + CR + 0.012, (alpha << 24) | (ownerColor(b.player) & 0xFFFFFF), light);
            int[] order = stackOrder(b.chips, 24);
            double drop = time - b.at;
            for (int i = 0; i < order.length; i++) {
                double cy = y + 0.0025 + i * CT;
                if (i == order.length - 1 && drop >= 0 && drop < 5 && !result) cy += Math.pow(1 - drop / 5.0, 2) * 0.22;
                chip(out, m, x, cy, z, order[i], i == order.length - 1, i % 2 == 1, light, alpha);
            }
            if (won) {
                // 이긴 자리 옆에 배당 칩이 차례로 내려앉는다
                long pay = b.value() * s.kind().payout;
                int[] payOrder = stackOrder(CasinoChips.breakdown(pay), 24);
                double px = x + CR * 2.3, pz = z;
                for (int i = 0; i < payOrder.length; i++) {
                    double at = 6 + i * 1.2;
                    if (since < at) break;
                    double cy = y + i * CT + Math.pow(1 - Mth.clamp((since - at) / 4.0, 0, 1), 2) * 0.25;
                    chip(vc, m, px, cy, pz, payOrder[i], i == payOrder.length - 1, i % 2 == 1, light, 255);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 가리키는 자리·결과 표시

    private static void rect(VertexConsumer vc, PoseStack m, double u0, double v0, double u1, double v1, double y, int argb) {
        quadUp(vc, m.last(), (float) RouletteTable.layoutToX(u0), (float) RouletteTable.layoutToZ(v0),
                (float) RouletteTable.layoutToX(u1), (float) RouletteTable.layoutToZ(v1), (float) y, 0.25f, 0.25f, 0.75f, 0.75f, argb, FULL_BRIGHT);
    }

    private void drawHover(GeoBuffers buffers, PoseStack m, RouletteClient.Hover h, double time) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        float pulse = 0.5f + 0.5f * (float) Math.sin(time * 0.35);
        double y = RouletteTable.TOP + 0.002;
        if (h.spot() >= 0) {
            RouletteRules.Spot s = RouletteRules.spot(h.spot());
            int a = (int) (70 + 50 * pulse);
            for (int n : s.numbers()) {
                int[] c = RouletteRules.cellRect(n);
                rect(vc, m, c[0] + 0.5, c[1] + 0.5, c[2] - 0.5, c[3] - 0.5, y, (a << 24) | 0xFFFFFF);
            }
            if (s.box() != null) {
                int[] c = s.box();
                rect(vc, m, c[0] + 0.5, c[1] + 0.5, c[2] - 0.5, c[3] - 0.5, y, ((a + 30) << 24) | 0xFFE9A8);
            }
            // 칩을 들고 있으면 놓일 자리에 반투명 칩
            int tier = RouletteClient.heldTier();
            if (tier >= 0) {
                double x = RouletteTable.layoutToX(s.u()), z = RouletteTable.layoutToZ(s.v());
                chip(vc, m, x, RouletteTable.TOP + 0.03 + 0.01 * pulse, z, tier, true, false, FULL_BRIGHT, 150);
            }
        } else if (h.zone() == RouletteClient.WHEEL) {
            double r = RouletteTable.R_BOWL + 0.02, x = RouletteTable.WX;
            int a = (int) (60 + 60 * pulse);
            for (int i = 0; i < 48; i++) {
                m.pushPose();
                m.translate(x, 0, RouletteTable.WZ);
                m.rotate(Axis.YP.rotation((float) (i * Math.PI / 24)));
                box(vc, m, r - 0.03, RouletteTable.RAIL_TOP + 0.002, -0.07, r + 0.01, RouletteTable.RAIL_TOP + 0.012, 0.07, (a << 24) | 0xBFE6FF, FULL_BRIGHT);
                m.popPose();
            }
        } else if (h.zone() == RouletteClient.TRAY) {
            int a = (int) (60 + 70 * pulse);
            box(vc, m, RouletteTable.TRAY_X0 - 0.03, RouletteTable.RAIL_TOP + 0.003, RouletteTable.TRAY_Z0, RouletteTable.TRAY_X1 + 0.03,
                    RouletteTable.RAIL_TOP + 0.015, RouletteTable.TRAY_Z1, (a << 24) | 0xFFE9A8, FULL_BRIGHT);
        }
    }

    /** 당첨 칸: 금빛으로 깜빡이고, 그 위에 꼬마 눈사람(딜러의 표시 인형)이 선다. */
    private static void drawWinner(GeoBuffers buffers, PoseStack m, int light, int n, double time) {
        int[] c = RouletteRules.cellRect(n);
        float pulse = 0.5f + 0.5f * (float) Math.sin(time * 0.3);
        rect(buffers.getBuffer(RenderTypes.entityTranslucent(WHITE)), m, c[0] + 0.5, c[1] + 0.5, c[2] - 0.5, c[3] - 0.5,
                RouletteTable.TOP + 0.003, ((int) (90 + 90 * pulse) << 24) | 0xFFD54F);
        double x = RouletteTable.layoutToX((c[0] + c[2]) / 2.0), z = RouletteTable.layoutToZ((c[1] + c[3]) / 2.0);
        double bob = Math.abs(Math.sin(time * 0.25)) * 0.015;
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        m.pushPose();
        m.translate(x, RouletteTable.TOP + bob, z);
        m.rotate(Axis.YP.rotation((float) (time * 0.04)));
        box(vc, m, -0.05, 0, -0.05, 0.05, 0.085, 0.05, RouletteTable.SNOW, light);
        box(vc, m, -0.038, 0.085, -0.038, 0.038, 0.15, 0.038, RouletteTable.SNOW, light);
        box(vc, m, -0.03, 0.15, -0.03, 0.03, 0.205, 0.03, RouletteTable.SNOW, light);
        box(vc, m, -0.042, 0.205, -0.042, 0.042, 0.212, 0.042, 0xFF1B1E28, light);          // 모자 챙
        box(vc, m, -0.026, 0.212, -0.026, 0.026, 0.255, 0.026, 0xFF1B1E28, light);          // 모자
        box(vc, m, -0.027, 0.214, -0.027, 0.027, 0.224, 0.027, 0xFFC62F3A, light);          // 모자 띠
        box(vc, m, -0.006, 0.172, 0.03, 0.006, 0.184, 0.06, 0xFFF08A24, light);             // 당근 코
        box(vc, m, -0.02, 0.188, 0.029, -0.01, 0.198, 0.032, 0xFF1B1E28, light);            // 눈
        box(vc, m, 0.01, 0.188, 0.029, 0.02, 0.198, 0.032, 0xFF1B1E28, light);
        box(vc, m, -0.04, 0.142, -0.04, 0.04, 0.156, 0.04, 0xFFC62F3A, light);              // 목도리
        box(vc, m, 0.012, 0.09, 0.037, 0.028, 0.142, 0.05, 0xFFC62F3A, light);
        box(vc, m, -0.005, 0.11, 0.037, 0.005, 0.12, 0.04, 0xFF1B1E28, light);              // 단추
        box(vc, m, -0.005, 0.06, 0.049, 0.005, 0.07, 0.052, 0xFF1B1E28, light);
        m.popPose();
    }

    // ------------------------------------------------------------------ 글자

    /** 결과 전광판: 최근 결과를 위에서부터. 빨강은 오른쪽, 검정은 왼쪽, 0 은 가운데 (카지노 전광판 관례). */
    private void drawBoard(GeoBuffers buffers, PoseStack m, RouletteBlockEntity be) {
        double x0 = RouletteTable.BOARD_X0 + 0.07, x1 = RouletteTable.BOARD_X1 - 0.07, cx = (x0 + x1) / 2;
        double yTop = RouletteTable.BOARD_Y1 - 0.13, z = RouletteTable.BOARD_Z + 0.004;
        float s = 0.0075f;
        int rows = Math.min(10, be.history.size());
        if (rows == 0) {
            text(buffers, m, Component.literal("NO SPIN"), cx, yTop - 0.3, z, s * 0.9f, 0xFF7F8FA6, true);
            return;
        }
        for (int i = 0; i < rows; i++) {
            int n = be.history.get(i);
            int col = RouletteRules.color(n);
            String t = Integer.toString(n);
            double y = yTop - i * 0.068;
            double x = col == RouletteRules.GREEN ? cx : col == RouletteRules.RED_COLOR ? x1 - font.width(t) * s / 2 : x0 + font.width(t) * s / 2;
            int color = col == RouletteRules.GREEN ? 0xFF5DD39E : col == RouletteRules.RED_COLOR ? 0xFFFF5A5F : 0xFFE6ECF5;
            text(buffers, m, Component.literal(t), x, y, z, i == 0 ? s * 1.25f : s, i == 0 ? color : (color & 0x00FFFFFF) | 0xC0000000, true);
        }
    }

    /** 정면(+Z)을 보는 판 위의 글자. (x, y) 는 글자 가운데 위. */
    private void text(GeoBuffers buffers, PoseStack m, Component t, double x, double y, double z, float scale, int color, boolean center) {
        m.pushPose();
        m.translate(x, y, z);
        m.scale(scale, -scale, scale);
        buffers.text(m, t, center ? -GeoBuffers.width(font, t) / 2f : 0, 0, color, false, 0, FULL_BRIGHT);
        m.popPose();
    }

    private void drawStatus(GeoBuffers buffers, PoseStack m, CameraRenderState camera, float yaw, RouletteBlockEntity be, double time) {
        Component line;
        int color = 0xFFFFFFFF;
        float scale = 0.018f;
        switch (be.phase) {
            case RouletteBlockEntity.SPINNING -> {
                line = Component.translatable("casino.newyearcountdown.label.spinning");
                color = 0xFFBFE6FF;
            }
            case RouletteBlockEntity.RESULT -> {
                line = RouletteBlockEntity.numberText(be.result);
                scale = 0.03f;
            }
            default -> {
                if (be.deadline < 0) {
                    line = Component.translatable("casino.newyearcountdown.label.idle");
                    color = 0xFFFFE9A8;
                } else {
                    int sec = (int) Math.ceil(Math.max(0, be.deadline - time) / 20.0);
                    line = Component.translatable("casino.newyearcountdown.label.betting", sec, be.votes.size(), be.bettors().size());
                    color = sec <= 3 ? 0xFFFF8A80 : 0xFFFFFFFF;
                }
            }
        }
        label(buffers, m, camera, yaw, line, (float) RouletteTable.WX, 1.62f, (float) RouletteTable.WZ, scale, color, 0x60000000);
    }

    private void label(GeoBuffers buffers, PoseStack m, CameraRenderState camera, float yaw, Component text,
                       float x, float y, float z, float scale, int color, int background) {
        m.pushPose();
        m.translate(x, y, z);
        m.rotate(Axis.YP.rotationDegrees(yaw));   // 구조물 회전을 되돌리고
        m.rotate(camera.orientation);             // 카메라를 향하게
        m.scale(scale, -scale, scale);
        buffers.text(m, text, -GeoBuffers.width(font, text) / 2f, 0f, color, false, background, FULL_BRIGHT);
        m.popPose();
    }
}
