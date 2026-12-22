package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.LotteryBlockEntity;
import dev.newyear.countdown.casino.LotteryBooth;
import dev.newyear.countdown.casino.LotteryRules;
import dev.newyear.countdown.casino.RouletteTable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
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
 * 복권 판매대 렌더러: 판매대 조각(LotteryBooth.PARTS), 손님을 바라보는 눈사람 머리와 복권을 건네는 팔,
 * 진열장의 복권 셋(앞면 그림, 조준한 복권은 유리 위로 떠올라 커지고 나머지는 어두워진다)과 비스듬한 유리, 값표, 탁상 종(누르면 눌림),
 * 전광판(1등 상금·남은 장수 표), 간판(복권 · 1등 명당 별), 처마 전구.
 */
public class LotteryRenderer implements BlockEntityRenderer<LotteryBlockEntity, BeState<LotteryBlockEntity>> {
    static final Identifier WHITE = JjanTableRenderer.WHITE;
    static final Identifier[] FACE = new Identifier[LotteryRules.TYPES];
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int BULB_ON = 0xFFFFE6A0, BULB_OFF = 0xFF8A7A5A, GOLD_TEXT = 0xFFE8C46A, LED_DIM = 0xFF8D7A52;
    static final int[] ROW_COLOR = {0xFFA8CCFF, 0xFFFF9A9A, 0xFFFFE08A};
    private static final int BRASS_HI = 0xFFF2D27A, BRASS = 0xFFC9A048, BRASS_DARK = 0xFF8E6E2A;
    /** 전광판 표의 글자 배율, 글자 맞춤. */
    private static final float LED_TEXT = 0.0074f, LED_HEAD = 0.0052f;
    private static final int LEFT = -1, CENTER = 0, RIGHT = 1;
    /** 복권을 건네는 동작 길이 (틱). */
    private static final double SALE = 26, CHEER = 60;
    private static final Map<BlockPos, float[]> HEAD = new HashMap<>();
    /** 판매대마다 {마지막 시각, 칸별로 떠오른 정도 0~1}. 조준은 사람마다 달라서 클라이언트에만 있다. */
    private static final Map<BlockPos, float[]> LIFT = new HashMap<>();

    static {
        for (int t = 0; t < LotteryRules.TYPES; t++) FACE[t] = ModReg.id("textures/entity/casino/lottery_" + LotteryRules.IDS[t] + "_face.png");
    }

    /** 움직이지 않는 부분 (처음 그릴 때 한 번 만든다). */
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(LotteryRenderer::drawStatic));

    private final Font font;

    public LotteryRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.font();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 64;
    }

    @Override
    public BeState<LotteryBlockEntity> createRenderState() {
        return new BeState<>();
    }

    @Override
    public void extractRenderState(LotteryBlockEntity be, BeState<LotteryBlockEntity> state, float partialTicks, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, camera, breakProgress);
        state.be = be;
        state.partialTicks = partialTicks;
    }

    @Override
    public void submit(BeState<LotteryBlockEntity> state, PoseStack m, SubmitNodeCollector collector, CameraRenderState camera) {
        LotteryBlockEntity be = state.be;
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
        Vec3 cam = be.local(camera.pos);
        LotteryClient.Hover h = LotteryClient.hover();
        int aimed = h != null && h.zone() >= LotteryClient.SLOT0 && h.pos().equals(be.getBlockPos()) ? h.zone() - LotteryClient.SLOT0 : -1;
        float[] lift = lift(be.getBlockPos(), aimed, time);

        m.pushPose();
        m.translate(0.5, 0, 0.5);
        m.rotate(Axis.YP.rotationDegrees(-yaw));
        buffers.mesh(STATIC.get(), m, light);
        drawSnowman(buffers, m, light, be, time, cam);
        drawDeskBell(buffers, m, light, time - be.bellAt);
        drawBulbs(buffers, m, be, time, light);
        if (dist < 40) {
            drawDisplay(buffers, m, light, aimed, lift, time);
        }
        if (dist < 28) {
            drawPrices(buffers, m, aimed);
            drawLed(buffers, m, be);
            drawSign(buffers, m, be, time);
        }
        m.popPose();
        buffers.flush(collector);
    }

    // ------------------------------------------------------------------ 움직이지 않는 부분

    static void drawStatic(BellModel.Painter p) {
        for (RouletteTable.Part part : LotteryBooth.PARTS) {
            p.setTranslucent(part.translucent());
            p.use(RouletteRenderer.tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
        p.setTranslucent(false);
    }

    /** 설치 홀로그램: 판매대 조각과 눈사람 머리, 진열장 복권 자리. */
    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        BellModel.Painter p = new BellModel.Painter(buffers, m, FULL_BRIGHT, argb);
        drawStatic(p);
        for (RouletteTable.Part part : LotteryBooth.HEAD) {
            p.use(RouletteRenderer.tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
    }

    private static void box(VertexConsumer vc, PoseStack m, double x0, double y0, double z0, double x1, double y1, double z1, int argb, int light) {
        JjanGlassMesh.box(vc, m.last(), (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, argb, light);
    }

    /** 네 꼭짓점 사각형 (a 왼아래 → b 오른아래 → c 오른위 → d 왼위), 그림 전체를 붙인다. */
    private static void quad(VertexConsumer vc, PoseStack m, double[] a, double[] b, double[] c, double[] d, int argb, int light) {
        PoseStack.Pose e = m.last();
        double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = d[0] - a[0], vy = d[1] - a[1], vz = d[2] - a[2];
        float nx = (float) (uy * vz - uz * vy), ny = (float) (uz * vx - ux * vz), nz = (float) (ux * vy - uy * vx);
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1e-6f) { nx /= len; ny /= len; nz /= len; }
        vc.addVertex(e, (float) a[0], (float) a[1], (float) a[2]).setColor(argb).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, nx, ny, nz);
        vc.addVertex(e, (float) b[0], (float) b[1], (float) b[2]).setColor(argb).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, nx, ny, nz);
        vc.addVertex(e, (float) c[0], (float) c[1], (float) c[2]).setColor(argb).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, nx, ny, nz);
        vc.addVertex(e, (float) d[0], (float) d[1], (float) d[2]).setColor(argb).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, nx, ny, nz);
    }

    // ------------------------------------------------------------------ 진열장

    /** 조준한 칸은 1 로, 나머지는 0 으로 부드럽게 다가가는 칸별 떠오른 정도. */
    private static float[] lift(BlockPos pos, int aimed, double time) {
        if (LIFT.size() > 32) LIFT.clear();
        float[] l = LIFT.computeIfAbsent(pos.immutable(), k -> new float[]{(float) time, 0, 0, 0});
        float step = 1 - (float) Math.exp(-Mth.clamp(time - l[0], 0, 5) * 0.45);
        l[0] = (float) time;
        for (int k = 0; k < LotteryBooth.SLOTS; k++) l[k + 1] += ((k == aimed ? 1 : 0) - l[k + 1]) * step;
        return l;
    }

    /**
     * 진열장의 복권 셋 (앞면 그림, 뒤로 기대 놓임)과 그 위의 비스듬한 유리. 조준한 복권(aimed)은 유리 위로 떠올라 손님 쪽으로 서면서
     * 커지고 금테가 빛난다. 그동안 나머지 복권은 어두워진다.
     */
    private static void drawDisplay(GeoBuffers buffers, PoseStack m, int light, int aimed, float[] lift, double time) {
        float focus = Math.max(lift[1], Math.max(lift[2], lift[3]));
        for (int k = 0; k < LotteryBooth.SLOTS; k++) {
            double[] d = LotteryBooth.displayTicket(k);
            float u = lift[k + 1];
            int shade = (int) (255 * (1 - 0.6f * focus * (1 - u)));
            ticket(buffers.getBuffer(RenderTypes.entityCutout(FACE[k])), m, d, u, 0, 0, 0xFF000000 | shade << 16 | shade << 8 | shade,
                    k == aimed ? FULL_BRIGHT : light);
            if (u > 0.05f) {
                double pulse = 0.5 + 0.5 * Math.sin(time * 0.35);
                int gold = 0xFF000000 | Mth.lerpInt((float) pulse, 0xE8, 0xFF) << 16 | Mth.lerpInt((float) pulse, 0xB8, 0xF0) << 8 | Mth.lerpInt((float) pulse, 0x40, 0xB0);
                ticket(buffers.getBuffer(RenderTypes.entityCutout(WHITE)), m, d, u, 0.011 * u, -0.002, gold, FULL_BRIGHT);
                ticket(buffers.getBuffer(RenderTypes.entityTranslucent(WHITE)), m, d, u, 0.03 * u, -0.004, (int) (u * (60 + 50 * pulse)) << 24 | 0xFFE08A, FULL_BRIGHT);
            }
            // 받침 (뒤로 넘어가지 않게 받친 작은 금 받침대)
            box(buffers.getBuffer(RenderTypes.entityCutout(WHITE)), m, (d[0] + d[1]) / 2 - 0.02, LotteryBooth.TOP + 0.046, d[5] - 0.02,
                    (d[0] + d[1]) / 2 + 0.02, d[4] - 0.01, d[5] - 0.008, LotteryBooth.GOLD_DARK, light);
        }
        VertexConsumer glass = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        double x0 = LotteryBooth.CASE_X0 + 0.022, x1 = LotteryBooth.CASE_X1 - 0.022;
        double fy = LotteryBooth.CASE_FRONT_Y, fz = LotteryBooth.CASE_Z1 - 0.03, by = LotteryBooth.CASE_BACK_Y, bz = LotteryBooth.CASE_Z0 + 0.025;
        quad(glass, m, new double[]{x0, fy, fz}, new double[]{x1, fy, fz}, new double[]{x1, by, bz}, new double[]{x0, by, bz}, 0x30D8ECFF, light);
        // 유리의 반사 줄 둘
        for (double s : new double[]{0.18, 0.26}) {
            double xa = x0 + (x1 - x0) * s, w = s < 0.2 ? 0.05 : 0.018;
            quad(glass, m, new double[]{xa, fy + 0.0015, fz}, new double[]{xa + w, fy + 0.0015, fz}, new double[]{xa + w + 0.12, by + 0.0015, bz},
                    new double[]{xa + 0.12, by + 0.0015, bz}, 0x38FFFFFF, FULL_BRIGHT);
        }
    }

    /**
     * 진열장의 복권 한 장을 u(0 제자리 ~ 1 떠오름)만큼 띄워 그린다. 떠오를수록 유리에서 멀어지고, 25도에서 50도로 서고, 1.35배로 커진다.
     * margin 만큼 네 변을 넓히고, 복권 면에서 depth 만큼 앞(+)·뒤(-)에 놓는다 (금테·빛 번짐).
     */
    private static void ticket(VertexConsumer vc, PoseStack m, double[] d, float u, double margin, double depth, int argb, int light) {
        double dy = d[4] - d[2], dz = d[5] - d[3], len = Math.sqrt(dy * dy + dz * dz);
        double base = Math.atan2(dy, -dz), ang = Mth.lerp(u, base, Math.toRadians(50)), scale = 1 + 0.35 * u;
        double hw = (d[1] - d[0]) / 2 * scale + margin, hl = len / 2 * scale + margin;
        // 떠오르는 쪽은 제자리 면의 수직, 앞뒤(depth)는 선 면의 수직
        double cx = (d[0] + d[1]) / 2, cy = (d[2] + d[4]) / 2 + Math.cos(base) * 0.14 * u + Math.cos(ang) * depth;
        double cz = (d[3] + d[5]) / 2 + Math.sin(base) * 0.14 * u + Math.sin(ang) * depth;
        double uy = Math.sin(ang) * hl, uz = -Math.cos(ang) * hl;
        quad(vc, m, new double[]{cx - hw, cy - uy, cz - uz}, new double[]{cx + hw, cy - uy, cz - uz},
                new double[]{cx + hw, cy + uy, cz + uz}, new double[]{cx - hw, cy + uy, cz + uz}, argb, light);
    }

    /** 진열장 앞 턱의 값표: "10 칩". 조준한 복권의 값은 희게, 나머지는 흐리게. */
    private void drawPrices(GeoBuffers buffers, PoseStack m, int aimed) {
        double y = (LotteryBooth.TOP + 0.04 + LotteryBooth.CASE_FRONT_Y) / 2 + 0.012, z = LotteryBooth.CASE_Z1 + 0.0045;
        for (int k = 0; k < LotteryBooth.SLOTS; k++) {
            double xc = LotteryBooth.CASE_X0 + (k + 0.5) * LotteryBooth.SLOT_W;
            Component t = Component.translatable("casino.newyearcountdown.lottery.price", CasinoChips.format(LotteryRules.PRICE[k]));
            text(buffers, m, t, xc, y, z, fit(t, 0.0036f, LotteryBooth.SLOT_W - 0.04),
                    aimed < 0 ? GOLD_TEXT : aimed == k ? 0xFFFFFFFF : 0xFF7A6838);
        }
    }

    // ------------------------------------------------------------------ 눈사람

    private void drawSnowman(GeoBuffers buffers, PoseStack m, int light, LotteryBlockEntity be, double time, Vec3 cam) {
        double sale = time - be.saleAt, cheer = time - be.cheerAt;
        boolean selling = sale >= 0 && sale < SALE, cheering = cheer >= 0 && cheer < CHEER;
        double[] slot = slotCenter(be.saleType);
        // 머리: 팔 때는 진열장을 보다가 손님을, 평소에는 다가온 사람을 본다
        double tx = cam.x, tz = cam.z;
        if (selling && sale < 8) { tx = slot[0]; tz = slot[2]; }
        float target = (float) Mth.clamp(Math.atan2(tx - LotteryBooth.SNOW_X, tz - LotteryBooth.SNOW_Z), -1.2, 1.2);
        float[] head = HEAD.computeIfAbsent(be.getBlockPos().immutable(), k -> new float[]{target, (float) time});
        if (HEAD.size() > 32) HEAD.clear();
        float dt = (float) Mth.clamp(time - head[1], 0, 5);
        head[1] = (float) time;
        head[0] += (target - head[0]) * (1 - (float) Math.exp(-dt * 0.3));
        double bob = Math.sin(time / 22.0) * 0.006 + (cheering ? Math.abs(Math.sin(cheer * 0.45)) * 0.03 : 0);
        BellModel.Painter p = new BellModel.Painter(buffers, m, light, 0);
        m.pushPose();
        m.translate(LotteryBooth.SNOW_X, LotteryBooth.NECK_Y + bob, LotteryBooth.SNOW_Z);
        m.rotate(Axis.YP.rotation(head[0]));
        m.translate(-LotteryBooth.SNOW_X, -LotteryBooth.NECK_Y, -LotteryBooth.SNOW_Z);
        for (RouletteTable.Part part : LotteryBooth.HEAD) {
            p.use(RouletteRenderer.tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
        m.popPose();

        // 팔: 복권 칸 쪽 팔이 진열장으로 뻗었다가 손님 쪽으로 건넨다. 큰 당첨에는 두 팔을 흔든다
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        double sy = LotteryBooth.SHOULDER_Y, sz = LotteryBooth.SNOW_Z + 0.02, sx = LotteryBooth.SHOULDER_X;
        double[] restL = {0.72, -0.5, 0.48}, restR = {-0.72, -0.5, 0.48};
        double[] left = restL, right = restR;
        double[] tip = null;
        if (cheering) {
            double w = Math.sin(cheer * 0.5);
            left = BlackjackRenderer.lerp3(restL, new double[]{0.45, 0.85 + 0.15 * w, 0.2 + 0.25 * w}, Math.min(1, cheer / 4.0));
            right = BlackjackRenderer.lerp3(restR, new double[]{-0.45, 0.85 - 0.15 * w, 0.2 - 0.25 * w}, Math.min(1, cheer / 4.0));
            if (cheer > CHEER - 8) {
                double u = (cheer - (CHEER - 8)) / 8.0;
                left = BlackjackRenderer.lerp3(left, restL, u);
                right = BlackjackRenderer.lerp3(right, restR, u);
            }
        } else if (selling) {
            boolean useLeft = slot[0] >= LotteryBooth.SNOW_X;
            double ax = useLeft ? sx : -sx;
            double[] toSlot = BlackjackRenderer.dir(LotteryBooth.SNOW_X + ax, sy, sz, slot[0], slot[1] + 0.1, slot[2]);
            double[] toFront = BlackjackRenderer.dir(LotteryBooth.SNOW_X + ax, sy, sz, slot[0], LotteryBooth.TOP + 0.05, LotteryBooth.TOP_Z1);
            double[] rest = useLeft ? restL : restR;
            double[] arm;
            if (sale < 6) arm = BlackjackRenderer.lerp3(rest, toSlot, sale / 6.0);
            else if (sale < 14) arm = BlackjackRenderer.lerp3(toSlot, toFront, (sale - 6) / 8.0);
            else if (sale < 18) arm = toFront;
            else arm = BlackjackRenderer.lerp3(toFront, rest, (sale - 18) / 8.0);
            if (useLeft) left = arm;
            else right = arm;
            if (sale >= 5 && sale < 18) {
                double reach = BlackjackTable.ARM_LEN + 0.06;
                tip = new double[]{LotteryBooth.SNOW_X + ax + arm[0] * reach, sy + arm[1] * reach, sz + arm[2] * reach};
            }
        }
        BlackjackRenderer.arm(buffers, m, LotteryBooth.SNOW_X + sx, sy, sz, left, light);
        BlackjackRenderer.arm(buffers, m, LotteryBooth.SNOW_X - sx, sy, sz, right, light);

        // 건네는 복권: 손끝에 붙었다가 계산대 앞 가장자리로 미끄러져 나온다
        if (selling && sale >= 5) {
            double[] at;
            double[] edge = {slot[0], LotteryBooth.TOP + 0.006, LotteryBooth.TOP_Z1 - 0.07};
            if (tip != null) at = tip;
            else at = edge;
            if (sale >= 14 && sale < 18) {
                double u = (sale - 14) / 4.0;
                at = new double[]{Mth.lerp(u, tip[0], edge[0]), Mth.lerp(u, tip[1], edge[1]), Mth.lerp(u, tip[2], edge[2])};
            }
            if (sale < SALE - 1) handTicket(buffers, m, at, be.saleType, light, sale >= 18);
        }
    }

    private static double[] slotCenter(int k) {
        double[] d = LotteryBooth.displayTicket(Mth.clamp(k, 0, LotteryBooth.SLOTS - 1));
        return new double[]{(d[0] + d[1]) / 2, (d[2] + d[4]) / 2, (d[3] + d[5]) / 2};
    }

    /** 작은 복권 한 장 (손에 들린 것은 세워서, 계산대 위의 것은 눕혀서). */
    private static void handTicket(GeoBuffers buffers, PoseStack m, double[] c, int type, int light, boolean flat) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(FACE[Mth.clamp(type, 0, LotteryRules.TYPES - 1)]));
        double hw = 0.07, hh = hw * LotteryRules.H[type] / LotteryRules.W[type];
        if (flat) {
            quad(vc, m, new double[]{c[0] - hw, c[1], c[2] + hh}, new double[]{c[0] + hw, c[1], c[2] + hh}, new double[]{c[0] + hw, c[1], c[2] - hh},
                    new double[]{c[0] - hw, c[1], c[2] - hh}, 0xFFFFFFFF, light);
        } else {
            quad(vc, m, new double[]{c[0] - hw, c[1] - hh, c[2] + 0.01}, new double[]{c[0] + hw, c[1] - hh, c[2] + 0.01},
                    new double[]{c[0] + hw, c[1] + hh, c[2] + 0.01}, new double[]{c[0] - hw, c[1] + hh, c[2] + 0.01}, 0xFFFFFFFF, light);
        }
    }

    // ------------------------------------------------------------------ 탁상 종

    /** 놋쇠 탁상 종: 둥근 몸통(층층이 좁아지는 원판)과 누름쇠. 울린 직후 몇 틱 눌려 있다. */
    private static void drawDeskBell(GeoBuffers buffers, PoseStack m, int light, double since) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        double x = LotteryBooth.BELL_X, z = LotteryBooth.BELL_Z, y0 = LotteryBooth.TOP + 0.022, r = LotteryBooth.BELL_R - 0.008;
        int n = 7;
        for (int i = 0; i < n; i++) {
            double t0 = i / (double) n, t1 = (i + 1) / (double) n;
            double rr = r * Math.cos(t0 * Math.PI / 2 * 0.92);
            int col = i < 2 ? BRASS : i < 5 ? BRASS_HI : BRASS;
            box(vc, m, x - rr, y0 + t0 * 0.06, z - rr, x + rr, y0 + t1 * 0.06, z + rr, col, light);
        }
        double press = since >= 0 && since < 4 ? 0.012 * (1 - since / 4.0) : 0;
        box(vc, m, x - 0.006, y0 + 0.058, z - 0.006, x + 0.006, y0 + 0.078 - press, z + 0.006, BRASS_DARK, light);
        box(vc, m, x - 0.016, y0 + 0.078 - press, z - 0.016, x + 0.016, y0 + 0.09 - press, z + 0.016, BRASS_HI, light);
        // 울리면 둘레에 잠깐 반짝
        if (since >= 0 && since < 10) {
            VertexConsumer glow = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
            int a = (int) (110 * (1 - since / 10.0));
            double g = r + 0.012 + since * 0.004;
            box(glow, m, x - g, y0 + 0.01, z - g, x + g, y0 + 0.07, z + g, a << 24 | 0xFFF2C0, FULL_BRIGHT);
        }
    }

    // ------------------------------------------------------------------ 전광판 · 간판 · 전구

    /** 전광판: 복권 이름 · 1등 상금 · 남은 장수 표. 1등이 이미 나온 복권은 줄을 흐리게 하고 상금 자리에 "나감". */
    private void drawLed(GeoBuffers buffers, PoseStack m, LotteryBlockEntity be) {
        double z = LotteryBooth.LED_Z + 0.0045, head = 0.07, row = (LotteryBooth.LED_Y1 - LotteryBooth.LED_Y0 - head) / LotteryRules.TYPES;
        double xName = LotteryBooth.CX - LotteryBooth.LED_X + 0.05, xPrize = LotteryBooth.CX + 0.28, xLeft = LotteryBooth.CX + LotteryBooth.LED_X - 0.05;
        String k = "casino.newyearcountdown.lottery.";
        VertexConsumer line = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        double top = LotteryBooth.LED_Y1 - head;
        text(buffers, m, Component.translatable(k + "led.name"), xName, LotteryBooth.LED_Y1 - 0.015, z, LED_HEAD, LED_DIM, LEFT);
        text(buffers, m, Component.translatable(k + "led.first"), xPrize, LotteryBooth.LED_Y1 - 0.015, z, LED_HEAD, LED_DIM, RIGHT);
        text(buffers, m, Component.translatable(k + "led.left"), xLeft, LotteryBooth.LED_Y1 - 0.015, z, LED_HEAD, LED_DIM, RIGHT);
        for (int t = 0; t < LotteryRules.TYPES; t++) {
            double y0 = top - row * t, y = y0 - (row - 8 * LED_TEXT) / 2;
            box(line, m, xName - 0.02, y0 - 0.001, z - 0.001, xLeft + 0.02, y0 + 0.001, z - 0.0005, t == 0 ? 0xFF6B5A34 : 0xFF2A2F3A, FULL_BRIGHT);
            boolean in = be.hidden(t, 0) > 0;
            text(buffers, m, Component.translatable(k + "type." + LotteryRules.IDS[t]), xName, y, z, LED_TEXT, in ? ROW_COLOR[t] : LED_DIM, LEFT);
            if (be.seriesNo[t] <= 0) continue;   // 아직 서버에서 숫자를 받지 못했다
            Component prize = in ? Component.translatable(k + "price", CasinoChips.format(LotteryRules.PRIZE[t][0])) : Component.translatable(k + "led.gone");
            text(buffers, m, prize, xPrize, y, z, LED_TEXT, in ? 0xFFFFD54F : LED_DIM, RIGHT);
            text(buffers, m, Component.translatable(k + "led.count", be.left[t]), xLeft, y, z, LED_TEXT, in ? 0xFFF0EBDD : LED_DIM, RIGHT);
        }
    }

    private void drawSign(GeoBuffers buffers, PoseStack m, LotteryBlockEntity be, double time) {
        double z = LotteryBooth.SIGN_Z + 0.0085;
        double y0 = LotteryBooth.SIGN_Y0 + 0.066, y1 = LotteryBooth.SIGN_Y1 - 0.106, cy = (y0 + y1) / 2;
        double maxW = (LotteryBooth.SIGN_X - 0.09) * 2;
        Component title = Component.translatable("casino.newyearcountdown.lottery.sign");
        boolean cheer = time - be.cheerAt >= 0 && time - be.cheerAt < CHEER;
        int tc = cheer && ((int) ((time - be.cheerAt) / 4)) % 2 == 0 ? 0xFFFFFFFF : GOLD_TEXT;
        text(buffers, m, title, LotteryBooth.CX, cy + 0.12, z, fit(title, 0.017f, maxW), tc);
        Component sub = be.wins > 0 ? Component.translatable("casino.newyearcountdown.lottery.sign.wins", be.wins)
                : Component.translatable("casino.newyearcountdown.lottery.sign.sub");
        text(buffers, m, sub, LotteryBooth.CX, cy - 0.06, z, fit(sub, 0.0062f, maxW), be.wins > 0 ? 0xFFFFE9A8 : LED_DIM);
    }

    /** 처마 전구: 평소에는 천천히 흐르고, 팔 때는 빠르게 쫓아가고, 큰 당첨에는 다 같이 깜빡인다. */
    private static void drawBulbs(GeoBuffers buffers, PoseStack m, LotteryBlockEntity be, double time, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        VertexConsumer glow = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        List<double[]> spots = LotteryBooth.bulbSpots();
        double z = LotteryBooth.ZF + 0.09;
        double cheer = time - be.cheerAt, sale = time - be.saleAt;
        for (int i = 0; i < spots.size(); i++) {
            boolean on;
            int color = BULB_ON;
            if (cheer >= 0 && cheer < CHEER) {
                on = ((int) (cheer / 4)) % 2 == 0;
                if (i % 2 == 0) color = 0xFFFF8A80;
            } else if (sale >= 0 && sale < SALE) on = Math.floorMod(i - (int) (time / 1.5), 4) == 0;
            else on = Math.floorMod(i - (int) (time / 6), 6) < 3;
            double[] p = spots.get(i);
            double s = 0.018;
            box(vc, m, p[0] - s, p[1] - s, z, p[0] + s, p[1] + s, z + 0.014, on ? color : BULB_OFF, on ? FULL_BRIGHT : light);
            if (on) box(glow, m, p[0] - s * 1.7, p[1] - s * 1.7, z + 0.014, p[0] + s * 1.7, p[1] + s * 1.7, z + 0.0145, 0x50000000 | (color & 0xFFFFFF), FULL_BRIGHT);
        }
    }

    // ------------------------------------------------------------------ 글자

    private float fit(Component t, float scale, double maxWidth) {
        float w = GeoBuffers.width(font, t) * scale;
        return w > maxWidth ? (float) (scale * maxWidth / w) : scale;
    }

    /** 앞(+Z)을 보는 판 위의 가운데 맞춘 글자. (x, y) 는 글자 가운데 위. */
    private void text(GeoBuffers buffers, PoseStack m, Component t, double x, double y, double z, float scale, int color) {
        text(buffers, m, t, x, y, z, scale, color, CENTER);
    }

    /** align: x 가 글자의 왼쪽 끝(LEFT)·가운데(CENTER)·오른쪽 끝(RIGHT). */
    private void text(GeoBuffers buffers, PoseStack m, Component t, double x, double y, double z, float scale, int color, int align) {
        m.pushPose();
        m.translate(x, y, z);
        m.scale(scale, -scale, scale);
        buffers.text(m, t, -GeoBuffers.width(font, t) * (align + 1) / 2f, 0, color, false, 0, FULL_BRIGHT);
        m.popPose();
    }
}
