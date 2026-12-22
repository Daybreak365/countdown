package dev.newyear.countdown.client;

import net.minecraft.ChatFormatting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.LuckRules;
import dev.newyear.countdown.casino.RouletteTable;
import dev.newyear.countdown.casino.WheelBlockEntity;
import dev.newyear.countdown.casino.WheelGame;
import dev.newyear.countdown.casino.WheelRules;
import dev.newyear.countdown.casino.WheelSpin;
import dev.newyear.countdown.casino.WheelStand;
import java.util.HashMap;
import java.util.Map;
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
 * 돌림판 렌더러 (네 돌림판 공용): 받침대·틀(WheelStand.parts), 돌아가는 휠(그림 한 장 + 금 못 + 가운데 마개)과 거기 붙은 칩
 * (복불복은 칩이 앞 테이블 위에 쌓인다),
 * 못에 걸려 튕기는 가죽 바늘, 틀 옆의 레버, 진행에 따라 켜지고 꺼지는 틀의 전구, 가리키는 칸 강조, 당첨 칸 빛,
 * 받침대 위 최근 결과 칸과 이름판, 휠 위 상태 글자. 휠은 서버가 보낸 (스핀 시작 시각, 출발 각도, 결과 칸, offset) 으로 WheelSpin 이 계산한 각도에 그린다.
 */
public class WheelRenderer implements BlockEntityRenderer<WheelBlockEntity, BeState<WheelBlockEntity>> {
    static final Identifier WHITE = JjanTableRenderer.WHITE;
    private static final int FULL_BRIGHT = 0xF000F0;
    /** 전구 켜진 색 (따뜻한 노란빛) 과 꺼진 유리색. */
    private static final int BULB_ON = 0xFFFFE6A0, BULB_OFF = 0xFF8A7A5A;
    /** 레버 손잡이 공 (붉은 옻칠) 과 팔 (금). */
    private static final int KNOB = 0xFFC8323C, KNOB_HI = 0xFFF07A80, ARM = 0xFFE8C46A, ARM_DARK = 0xFFB8913A;

    /** 움직이지 않는 부분 (돌림판 종류마다 처음 그릴 때 한 번 만든다). */
    private static final Map<WheelGame, GeoBuffers.Mesh> STATIC = new HashMap<>();

    private final Font font;

    public WheelRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.font();
    }

    /** 휠 앞면 그림. */
    static Identifier face(WheelGame g) {
        return ModReg.id("textures/entity/casino/" + g.id + ".png");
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
    public BeState<WheelBlockEntity> createRenderState() {
        return new BeState<>();
    }

    @Override
    public void extractRenderState(WheelBlockEntity be, BeState<WheelBlockEntity> state, float partialTicks, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, camera, breakProgress);
        state.be = be;
        state.partialTicks = partialTicks;
    }

    @Override
    public void submit(BeState<WheelBlockEntity> state, PoseStack m, SubmitNodeCollector collector, CameraRenderState camera) {
        WheelBlockEntity be = state.be;
        Level world = be == null ? null : be.getLevel();
        if (world == null) return;
        WheelGame game = be.game();
        GeoBuffers buffers = new GeoBuffers();
        double time = world.getGameTime() + state.partialTicks;
        int light = LightCoordsUtil.getLightCoords(world, be.getBlockPos().above());
        float yaw = be.facing().toYRot();
        double dist = camera.pos.distanceTo(Vec3.atCenterOf(be.getBlockPos()));
        CasinoHud.seen(be.getBlockPos(), dist);
        WheelClient.tick(be, time, dist);
        dist = GeoBuffers.lod(dist);
        if (!GeoBuffers.inView(camera, be.getBlockPos())) return;

        m.pushPose();
        m.translate(0.5, 0, 0.5);
        m.rotate(Axis.YP.rotationDegrees(-yaw));
        buffers.mesh(STATIC.computeIfAbsent(game, g -> GeoBuffers.Mesh.bake(p -> drawStatic(p, g))), m, light);
        double angle = be.angle(time);
        drawWheel(buffers, m, light, angle, game);
        drawPointer(buffers, m, light, WheelSpin.pointerTilt(angle, game.segments));
        double lever = leverAngle(be, time);
        m.pushPose();
        m.translate(WheelStand.LEVER_X, WheelStand.LEVER_Y, WheelStand.LEVER_Z);
        m.rotate(Axis.XP.rotation((float) lever));
        LEVER.draw(buffers, m, light);
        m.popPose();
        drawBulbs(buffers, m, light, be, time);
        WheelClient.Hover hover = WheelClient.hover();
        boolean hovered = hover != null && hover.pos().equals(be.getBlockPos());
        boolean result = be.phase == WheelBlockEntity.RESULT && be.result >= 0;
        if (dist < 40) {
            drawHistory(buffers, m, light, be);
            drawChips(buffers, m, light, be, time);
            if (result) drawWinner(buffers, m, be, time, angle);
            if (hovered) drawHover(buffers, m, be, hover, time, angle, lever);
        }
        if (dist < 24) {
            drawPlate(buffers, m, light, game);
            drawTableText(buffers, m, light, game);
            drawHistoryText(buffers, m, light, be);
        }
        if (dist < 18) drawStatus(buffers, m, camera, yaw, be, time);
        m.popPose();
        buffers.flush(collector);
    }

    // ------------------------------------------------------------------ 움직이지 않는 부분

    static void drawStatic(BellModel.Painter p, WheelGame game) {
        for (RouletteTable.Part part : WheelStand.parts(game)) {
            p.setTranslucent(part.translucent());
            p.use(RouletteRenderer.tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
        p.setTranslucent(false);
    }

    /** 설치 홀로그램: 돌림판 조각 전부와 쉬고 있는 레버. */
    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb, WheelGame game) {
        drawStatic(new BellModel.Painter(buffers, m, FULL_BRIGHT, argb), game);
        drawLever(buffers.getBuffer(RenderTypes.entityTranslucent(WHITE)), m, FULL_BRIGHT, WheelStand.LEVER_REST, argb);
    }

    private static void box(VertexConsumer vc, PoseStack m, double x0, double y0, double z0, double x1, double y1, double z1, int argb, int light) {
        JjanGlassMesh.box(vc, m.last(), (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, argb, light);
    }

    /** 앞(+Z)을 보는 사각형 하나 (네 점, 반시계 순서). */
    private static void quadFront(VertexConsumer vc, PoseStack.Pose e, float[] xs, float[] ys, float z, float[] us, float[] vs, int argb, int light) {
        for (int i = 0; i < 4; i++) {
            vc.addVertex(e, xs[i], ys[i], z).setColor(argb).setUv(us[i], vs[i]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, 0, 0, 1);
        }
    }

    private static final float[] MID_U = {0.25f, 0.75f, 0.75f, 0.25f}, MID_V = {0.75f, 0.75f, 0.25f, 0.25f};

    /** 휠 중심 기준(이미 옮겨 둔 자리) 12시 방향 쐐기의 r0 ~ r1 부분 (각도 폭 width). */
    private static void wedge(VertexConsumer vc, PoseStack m, double width, double r0, double r1, float z, int argb) {
        float t = (float) Math.tan(width / 2), a = (float) r0, b = (float) r1;
        quadFront(vc, m.last(), new float[]{-a * t, a * t, b * t, -b * t}, new float[]{a, a, b, b}, z, MID_U, MID_V, argb, FULL_BRIGHT);
    }

    /** 휠 앞의 고리 (휠 중심 기준, 48 조각). */
    private static void ring(VertexConsumer vc, PoseStack m, double r0, double r1, float z, int argb) {
        int n = 48;
        PoseStack.Pose e = m.last();
        for (int i = 0; i < n; i++) {
            double a0 = i * WheelSpin.TAU / n, a1 = (i + 1) * WheelSpin.TAU / n;
            float s0 = (float) Math.sin(a0), c0 = (float) Math.cos(a0), s1 = (float) Math.sin(a1), c1 = (float) Math.cos(a1);
            float i0 = (float) r0, o0 = (float) r1;
            quadFront(vc, e, new float[]{o0 * s0, i0 * s0, i0 * s1, o0 * s1}, new float[]{o0 * c0, i0 * c0, i0 * c1, o0 * c1}, z, MID_U, MID_V, argb, FULL_BRIGHT);
        }
    }

    /** 칸이 시작하는 반지름 (가운데 원판 바깥). */
    private static double innerRadius(WheelGame g) {
        return g.luck() ? WheelStand.LUCK_IN : WheelStand.FORTUNE_HUB_RING;
    }

    // ------------------------------------------------------------------ 휠·바늘·레버·전구

    /** 휠: 휠 중심에서 앞에서 볼 때 시계 방향으로 angle 만큼 돌려 그림·못·마개를 그린다. */
    private static void drawWheel(GeoBuffers buffers, PoseStack m, int light, double angle, WheelGame game) {
        m.pushPose();
        m.translate(WheelStand.WX, WheelStand.WY, 0);
        m.rotate(Axis.ZP.rotation((float) -angle));
        WHEELS.computeIfAbsent(game, g -> new GeoBuffers.Part(p -> wheel(p.providers, p.m, p.light, g))).draw(buffers, m, light);
        m.popPose();
    }

    /** 휠 가운데를 원점으로 한 원판과 못의 모양. */
    private static void wheel(GeoBuffers buffers, PoseStack m, int light, WheelGame game) {
        float r = (float) WheelStand.R_FACE, z = (float) WheelStand.FACE_Z + 0.0005f;
        quadFront(buffers.cutout(face(game)), m.last(), new float[]{-r, r, r, -r}, new float[]{-r, -r, r, r}, z,
                new float[]{0, 1, 1, 0}, new float[]{1, 1, 0, 0}, 0xFFFFFFFF, light);
        VertexConsumer vc = buffers.cutout(WHITE);
        // 칸 경계의 금 못: 판에 박힌 기둥 + 둥근 머리
        double h = WheelStand.PEG / 2;
        for (int i = 0; i < game.segments; i++) {
            double a = (i + 0.5) * game.seg;
            double x = Math.sin(a) * WheelStand.R_PEG, y = Math.cos(a) * WheelStand.R_PEG;
            box(vc, m, x - h, y - h, WheelStand.FACE_Z, x + h, y + h, WheelStand.PEG_Z1 - 0.012, 0xFFC9A04A, light);
            box(vc, m, x - h * 1.45, y - h * 1.45, WheelStand.PEG_Z1 - 0.014, x + h * 1.45, y + h * 1.45, WheelStand.PEG_Z1, 0xFFF3D98A, light);
        }
        // 가운데 축: 원판 한가운데의 작은 못. 일반 돌림판은 금 돔 위 금 못, 복불복은 눈꽃 가운데 다이아몬드를 가리지 않게 얼음빛
        double fz = WheelStand.FACE_Z;
        boolean ice = game.luck();
        box(vc, m, -0.024, -0.024, fz, 0.024, 0.024, fz + 0.026, ice ? 0xFFBFDDF5 : 0xFFE8C46A, light);
        box(vc, m, -0.013, -0.013, fz + 0.026, 0.013, 0.013, fz + 0.036, ice ? 0xFFF4FBFF : 0xFFF3D98A, light);
    }

    /** 가죽 바늘: 꼭대기 경첩에서 늘어져 못이 지나갈 때 휠이 도는 쪽으로 밀렸다 튕겨 돌아온다. */
    private static void drawPointer(GeoBuffers buffers, PoseStack m, int light, double tilt) {
        m.pushPose();
        m.translate(WheelStand.WX, WheelStand.PIVOT_Y, 0);
        m.rotate(Axis.ZP.rotation((float) tilt));
        POINTER.draw(buffers, m, light);
        m.popPose();
    }

    /** 경첩을 원점으로 한 바늘의 모양. */
    private static void pointer(VertexConsumer vc, PoseStack m, int light) {
        double z0 = WheelStand.POINTER_Z0, z1 = WheelStand.POINTER_Z1;
        box(vc, m, -0.036, -0.04, z0 - 0.008, 0.036, 0.012, z1 + 0.008, 0xFFE8C46A, light);   // 경첩 금 덮개
        double len = WheelStand.POINTER_LEN;
        int steps = 4;
        double top = -0.035, flapEnd = -(len - 0.05), seg = (top - flapEnd) / steps;
        for (int s = 0; s < steps; s++) {
            double hw = 0.032 - s * 0.006;
            box(vc, m, -hw, top - (s + 1) * seg, z0, hw, top - s * seg, z1, s % 2 == 0 ? 0xFFB02A34 : 0xFFA02430, light);   // 붉은 가죽
        }
        box(vc, m, -0.012, -len, z0 - 0.003, 0.012, flapEnd, z1 + 0.003, 0xFFE8C46A, light);   // 금 끝
        box(vc, m, -0.004, flapEnd, z1, 0.004, top, z1 + 0.003, 0xFFE8C46A, light);           // 가운데 금 바느질 선
    }

    /**
     * 레버 팔 각도 (라디안, 위에서 앞쪽으로 +). 당기면 4틱 만에 끝까지 내려갔다 2틱 머문 뒤, 용수철에 끌려 튕기듯 돌아와
     * 살짝 뒤로 넘어갔다 선다. 휠이 돌지 않는 당김(칩을 안 걸었거나 도는 중)은 조금만 덜컥 내려갔다 돌아온다.
     */
    static double leverAngle(WheelBlockEntity be, double time) {
        double t = time - be.leverAt;
        double rest = WheelStand.LEVER_REST, swing = WheelStand.LEVER_PULL - rest;
        if (t < 0 || t > WheelBlockEntity.LEVER_TICKS + 6) return rest;
        double full = be.leverOk ? 1.0 : 0.22;
        double down = be.leverOk ? 4.0 : 2.0, hold = be.leverOk ? 2.0 : 0.0;
        double k;
        if (t < down) {
            double u = t / down;
            k = 1 - (1 - u) * (1 - u);
        } else if (t < down + hold) {
            k = 1;
        } else {
            double u = Math.min(1, (t - down - hold) / (WheelBlockEntity.LEVER_TICKS + 6 - down - hold));
            k = Math.exp(-4.2 * u) * Math.cos(u * Math.PI * 1.35) * (1 - u);
        }
        return rest + swing * full * k;
    }

    /**
     * 레버: 틀 옆 받침의 축에서 뻗은 금 팔과 붉은 손잡이 공. angle 만큼 앞(플레이어 쪽)으로 눕는다.
     * ghost 가 0 이 아니면 그 색 홀로그램으로.
     */
    static void drawLever(VertexConsumer vc, PoseStack m, int light, double angle, int ghost) {
        m.pushPose();
        m.translate(WheelStand.LEVER_X, WheelStand.LEVER_Y, WheelStand.LEVER_Z);
        m.rotate(Axis.XP.rotation((float) angle));
        lever(vc, m, light, ghost);
        m.popPose();
    }

    private static final GeoBuffers.Part LEVER = new GeoBuffers.Part(p -> lever(p.providers.cutout(WHITE), p.m, p.light, 0));
    private static final GeoBuffers.Part POINTER = new GeoBuffers.Part(p -> pointer(p.providers.cutout(WHITE), p.m, p.light));
    private static final java.util.Map<WheelGame, GeoBuffers.Part> WHEELS = new java.util.HashMap<>();

    /** 축을 원점으로 한 레버의 모양. */
    private static void lever(VertexConsumer vc, PoseStack m, int light, int ghost) {
        double len = WheelStand.LEVER_LEN, k = WheelStand.LEVER_KNOB;
        int arm = ghost != 0 ? ghost : ARM, armDark = ghost != 0 ? ghost : ARM_DARK;
        int knob = ghost != 0 ? ghost : KNOB, knobHi = ghost != 0 ? ghost : KNOB_HI;
        box(vc, m, -0.032, -0.032, -0.032, 0.032, 0.05, 0.032, armDark, light);          // 축 소매
        box(vc, m, -0.017, 0.05, -0.015, 0.017, len - k * 0.6, 0.015, arm, light);       // 팔
        box(vc, m, -0.024, len - k * 0.95, -0.022, 0.024, len - k * 0.6, 0.022, armDark, light);   // 손잡이 목
        // 손잡이 공: 세 방향 상자로 둥글게
        box(vc, m, -k, len - k * 0.72, -k * 0.72, k, len + k * 0.72, k * 0.72, knob, light);
        box(vc, m, -k * 0.72, len - k, -k * 0.72, k * 0.72, len + k, k * 0.72, knob, light);
        box(vc, m, -k * 0.72, len - k * 0.72, -k, k * 0.72, len + k * 0.72, k, knob, light);
        box(vc, m, -k * 0.3, len + k * 0.3, k * 0.55, k * 0.15, len + k * 0.75, k * 0.76, knobHi, light);   // 윤 (앞쪽 위)
    }

    /** 전구 하나가 지금 켜졌는지와 색. 진행마다 무늬가 다르다. */
    private static int bulbColor(WheelBlockEntity be, int i, double time) {
        int n = WheelStand.BULBS;
        WheelGame game = be.game();
        switch (be.phase) {
            case WheelBlockEntity.SPINNING -> {
                if (be.turning(time)) {
                    double sec = (time - be.spinStart) / 20.0;
                    double v = WheelSpin.speed(be.from, WheelSpin.restAngle(be.result, be.offset, game.segments), sec);
                    int step = (int) Math.floor(be.angle(time) / (WheelSpin.TAU / n));
                    boolean on = Math.floorMod(i - step, 7) < (v > 3 ? 3 : 2);
                    return on ? BULB_ON : 0;
                }
                return BULB_ON;
            }
            case WheelBlockEntity.RESULT -> {
                double since = time - (be.spinStart + WheelSpin.SPIN_TICKS);
                if (since < 40 && ((int) (since / 4)) % 2 == 1) return 0;
                if (game.jackpot(be.result)) {
                    int c = WheelRules.SAEKDONG[Math.floorMod(i + (int) (time / 3), WheelRules.SAEKDONG.length)];
                    return 0xFF000000 | lighten(c, 0.35);
                }
                if (game.luck()) {
                    // 복불복: 큰 칸이면 금빛이 빙글 돌고, 아니면 고르게 켜진다
                    if (game.big(be.result)) return Math.floorMod(i - (int) (time / 2), 3) == 0 ? 0xFFFFD54F : BULB_ON;
                    return BULB_ON;
                }
                int kind = WheelRules.kindAt(be.result);
                return kind == 0 || kind == 4 ? BULB_ON : 0xFF000000 | lighten(WheelRules.COLOR[kind], 0.3);
            }
            default -> {
                if (be.bets.isEmpty()) {
                    // 기다리는 중: 천천히 도는 불빛
                    return Math.floorMod(i - (int) (time / 5), 4) == 0 ? BULB_ON : 0;
                }
                // 칩이 걸렸다: 레버를 당기라고 번갈아 깜빡인다
                return Math.floorMod(i + (int) (time / 8), 2) == 0 ? BULB_ON : 0;
            }
        }
    }

    private static int lighten(int rgb, double k) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        r += (int) ((255 - r) * k);
        g += (int) ((255 - g) * k);
        b += (int) ((255 - b) * k);
        return (r << 16) | (g << 8) | b;
    }

    private static void drawBulbs(GeoBuffers buffers, PoseStack m, int light, WheelBlockEntity be, double time) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        double z = WheelStand.FRAME_Z1 + 0.006, s = 0.022;
        for (int i = 0; i < WheelStand.BULBS; i++) {
            double a = (i + 0.5) * WheelSpin.TAU / WheelStand.BULBS;
            double x = WheelStand.WX + Math.sin(a) * WheelStand.R_BULB, y = WheelStand.WY + Math.cos(a) * WheelStand.R_BULB;
            int c = bulbColor(be, i, time);
            boolean on = c != 0;
            box(vc, m, x - s, y - s, z, x + s, y + s, z + 0.03, on ? c : BULB_OFF, on ? FULL_BRIGHT : light);
            if (on) box(vc, m, x - s * 0.45, y - s * 0.45, z + 0.03, x + s * 0.45, y + s * 0.45, z + 0.036, 0xFFFFFFFF, FULL_BRIGHT);
        }
    }

    // ------------------------------------------------------------------ 테이블 위 칩

    /** 칩 더미 바닥 자리 (테이블 펠트 위, 위로 쌓인다). */
    private record Anchor(double x, double y, double z, float scale) {}

    /** 칩 더미 자리: 일반 돌림판은 배수 칸 spot 의 k 번째 사람 자리, 복불복은 테이블의 slot 번째(베팅한 순서) 자리. */
    private static Anchor anchorOf(WheelGame game, int spot, int k, int slot) {
        if (game.luck()) {
            double[] t = WheelStand.tableSlot(slot);
            return new Anchor(t[0], WheelStand.TABLE_Y + 0.001, t[1], WheelStand.TABLE_CHIP_SCALE);
        }
        double[] t = WheelStand.boxSlot(spot, k);
        return new Anchor(t[0], WheelStand.TABLE_Y + 0.002, t[1], WheelStand.BOX_CHIP_SCALE);
    }

    /**
     * 칩 더미 하나. 칩 바닥 밑에 건 사람 색 받침. lift[i] 는 i 번째 칩이 날아오는 중일 때 바닥에서 떨어진 거리.
     */
    private static void stack(VertexConsumer vc, PoseStack m, Anchor a, int[] order, double[] lift, int owner, int light, int alpha) {
        m.pushPose();
        m.translate(a.x(), a.y(), a.z());
        m.scale(a.scale(), a.scale(), a.scale());
        float cr = RouletteRenderer.CR, ct = RouletteRenderer.CT;
        if (owner != 0) box(vc, m, -cr - 0.014, 0, -cr - 0.014, cr + 0.014, 0.003, cr + 0.014, (alpha << 24) | (owner & 0xFFFFFF), light);
        for (int i = 0; i < order.length; i++) {
            double up = 0.003 + i * ct + (lift != null && i < lift.length ? lift[i] : 0);
            RouletteRenderer.chip(vc, m, 0, up, 0, order[i], i == order.length - 1, i % 2 == 1, light, alpha);
        }
        m.popPose();
    }

    /**
     * 테이블 위 칩 더미: 일반 돌림판은 배수 칸마다 건 사람 순서대로, 복불복은 사람마다 한 더미. 결과가 나오면: 이긴 더미 위로 딴 칩이
     * 차례로 내려와 쌓인다. 진 더미는 휠 쪽으로 쓸려 사라지고, 일부만 돌려받으면(×0.2 같은 칸) 그 자리에 돌려받은 만큼의 작은 더미가 남는다.
     */
    private void drawChips(GeoBuffers buffers, PoseStack m, int light, WheelBlockEntity be, double time) {
        if (be.bets.isEmpty()) return;
        WheelGame game = be.game();
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        VertexConsumer fade = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        Map<Integer, Integer> perSpot = new HashMap<>();
        boolean result = be.phase == WheelBlockEntity.RESULT && be.result >= 0;
        double since = time - (be.spinStart + WheelSpin.SPIN_TICKS);
        int slot = 0;
        for (WheelBlockEntity.Bet b : be.bets) {
            int k = perSpot.merge(b.spot, 1, Integer::sum) - 1;
            Anchor at = anchorOf(game, b.spot, k, slot++);
            int owner = 0xFF000000 | RouletteRenderer.ownerColor(b.player);
            long stake = b.value();
            long back = result ? game.returnFor(b.spot, stake, be.result) : stake;
            int[] order = RouletteRenderer.stackOrder(b.chips, 12);
            if (back < stake) {
                double u = Mth.clamp((since - 8) / 22.0, 0, 1);
                if (back > 0 && u >= 0.5) {
                    stack(vc, m, at, RouletteRenderer.stackOrder(CasinoChips.breakdown(back), 12), null, owner, light, 255);
                }
                if (u >= 1) continue;
                // 휠 쪽으로 쓸려 가며 사라진다
                int alpha = (int) (255 * (1 - u));
                Anchor gone = new Anchor(at.x(), at.y() + 0.04 * Math.sin(u * Math.PI), at.z() - 0.5 * u, at.scale());
                stack(alpha < 255 ? fade : vc, m, gone, order, null, owner, light, alpha);
                continue;
            }
            double[] lift = new double[order.length + 12];
            double drop = time - b.at;
            if (!result && drop >= 0 && drop < 5 && order.length > 0) lift[order.length - 1] = Math.pow(1 - drop / 5.0, 2) * 0.35;
            int[] all = order;
            if (back > stake) {
                // 딴 칩이 한 장씩 내려와 더미 위에 쌓인다
                int[] pay = RouletteRenderer.stackOrder(CasinoChips.breakdown(back - stake), 12);
                int shown = 0;
                for (int i = 0; i < pay.length; i++) {
                    double t0 = 6 + i * 1.2;
                    if (since < t0) break;
                    lift[order.length + i] = Math.pow(1 - Mth.clamp((since - t0) / 4.0, 0, 1), 2) * 0.4;
                    shown++;
                }
                all = new int[order.length + shown];
                System.arraycopy(order, 0, all, 0, order.length);
                System.arraycopy(pay, 0, all, order.length, shown);
            }
            stack(vc, m, at, all, lift, owner, light, 255);
        }
    }

    // ------------------------------------------------------------------ 강조·당첨·최근 결과

    /** 휠과 함께 돌려 칸 seg 자리에 쐐기꼴 빛. */
    private static void segmentGlow(VertexConsumer vc, PoseStack m, WheelGame game, int seg, double angle, double r0, double r1, float dz, int argb) {
        m.pushPose();
        m.translate(WheelStand.WX, WheelStand.WY, 0);
        m.rotate(Axis.ZP.rotation((float) -angle));
        m.rotate(Axis.ZP.rotation((float) -(seg * game.seg)));
        wedge(vc, m, game.seg * 0.96, r0, r1, (float) WheelStand.FACE_Z + dz, argb);
        m.popPose();
    }

    private void drawHover(GeoBuffers buffers, PoseStack m, WheelBlockEntity be, WheelClient.Hover h, double time, double angle, double lever) {
        WheelGame game = be.game();
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        float pulse = 0.5f + 0.5f * (float) Math.sin(time * 0.35);
        double rOut = WheelStand.R_FACE - 0.018;
        boolean bet = h.zone() == WheelClient.FACE && h.seg() >= 0 || h.zone() == WheelClient.TABLE;
        if (bet) {
            if (be.phase != WheelBlockEntity.OPEN) return;
            int spot = h.seg();
            if (game.luck()) {
                // 복불복: 테이블이나 휠 어디를 눌러도 이 휠에 걸리니 칸 고리 전체와 테이블 베팅 자리를 옅게 밝힌다
                m.pushPose();
                m.translate(WheelStand.WX, WheelStand.WY, 0);
                ring(vc, m, innerRadius(game), rOut, (float) WheelStand.FACE_Z + 0.003f, ((int) (20 + 25 * pulse) << 24) | 0xFFFFFF);
                ring(vc, m, rOut - 0.016, rOut, (float) WheelStand.FACE_Z + 0.0035f, ((int) (140 + 90 * pulse) << 24) | 0xFFE9A8);
                m.popPose();
                double fy = WheelStand.TABLE_Y + 0.002;
                box(vc, m, WheelStand.BET_X0, fy, WheelStand.BET_Z0, WheelStand.BET_X1, fy + 0.002, WheelStand.BET_Z1,
                        ((int) (30 + 35 * pulse) << 24) | 0xFFF3C4, FULL_BRIGHT);
                int tier = RouletteClient.heldTier();
                if (tier >= 0) {
                    // 내 더미 자리(없으면 다음 자리) 맨 위에 들고 있는 칩 한 장을 반투명으로
                    int slot = 0;
                    WheelBlockEntity.Bet mine = null;
                    for (WheelBlockEntity.Bet b : be.bets) {
                        if (WheelClient.isMine(b)) {
                            mine = b;
                            break;
                        }
                        slot++;
                    }
                    int base = mine == null ? 0 : RouletteRenderer.stackOrder(mine.chips, 12).length;
                    double[] lift = {base * RouletteRenderer.CT + 0.03 + 0.012 * pulse};
                    stack(vc, m, anchorOf(game, 0, 0, slot), new int[]{tier}, lift, 0, FULL_BRIGHT, 150);
                }
                return;
            }
            // 일반 돌림판: 테이블의 그 배수 칸과 휠의 같은 배수 칸을 모두 밝힌다 (휠을 가리키면 그 칸은 더 밝게)
            int kind = h.zone() == WheelClient.FACE ? WheelRules.kindAt(spot) : spot;
            if (kind < 0) return;
            for (int s = 0; s < game.segments; s++) {
                if (WheelRules.kindAt(s) != kind) continue;
                int a = h.zone() == WheelClient.FACE && s == spot ? (int) (70 + 60 * pulse) : (int) (30 + 30 * pulse);
                segmentGlow(vc, m, game, s, angle, innerRadius(game), rOut, 0.003f, (a << 24) | 0xFFFFFF);
            }
            boxGlow(vc, m, kind, ((int) (45 + 45 * pulse) << 24) | 0xFFF3C4);
            int tier = RouletteClient.heldTier();
            if (tier >= 0) {
                int k = 0;
                for (WheelBlockEntity.Bet b : be.bets) {
                    if (b.spot != kind) continue;
                    if (WheelClient.isMine(b)) break;
                    k++;
                }
                // 놓일 자리(내 더미가 있으면 그 맨 위)에 들고 있는 칩 한 장을 반투명으로
                WheelBlockEntity.Bet mine = WheelClient.myBetAt(be, kind);
                int base = mine == null ? 0 : RouletteRenderer.stackOrder(mine.chips, 12).length;
                double[] lift = {base * RouletteRenderer.CT + 0.03 + 0.012 * pulse};
                stack(vc, m, anchorOf(game, kind, k, 0), new int[]{tier}, lift, 0, FULL_BRIGHT, 150);
            }
        } else if (h.zone() == WheelClient.LEVER) {
            // 손잡이 둘레의 빛
            int a = (int) (70 + 70 * pulse);
            m.pushPose();
            m.translate(WheelStand.LEVER_X, WheelStand.LEVER_Y, WheelStand.LEVER_Z);
            m.rotate(Axis.XP.rotation((float) lever));
            double k = WheelStand.LEVER_KNOB * 1.35, len = WheelStand.LEVER_LEN;
            box(vc, m, -k, len - k, -k, k, len + k, k, (a << 24) | 0xFFE9A8, FULL_BRIGHT);
            m.popPose();
        } else if (h.zone() == WheelClient.RACK) {
            int a = (int) (60 + 70 * pulse);
            box(vc, m, WheelStand.RACK_X0 - 0.02, WheelStand.TABLE_Y + 0.004, WheelStand.RACK_Z0 - 0.02, WheelStand.RACK_X1 + 0.02,
                    WheelStand.TABLE_Y + 0.05, WheelStand.RACK_Z1 + 0.02, (a << 24) | 0xFFE9A8, FULL_BRIGHT);
        } else if (h.zone() == WheelClient.BASE) {
            int a = (int) (60 + 70 * pulse);
            box(vc, m, WheelStand.TRAY_X0 - 0.025, WheelStand.PLINTH_Y + 0.004, WheelStand.TRAY_Z0 - 0.025, WheelStand.TRAY_X1 + 0.025,
                    WheelStand.PLINTH_Y + 0.05, WheelStand.TRAY_Z1 + 0.025, (a << 24) | 0xFFE9A8, FULL_BRIGHT);
        }
    }

    /** 테이블의 배수 칸 하나를 밝힌다 (칸 색 판 바로 위). */
    private static void boxGlow(VertexConsumer vc, PoseStack m, int kind, int argb) {
        double[] b = WheelStand.box(kind);
        double y = WheelStand.TABLE_Y + 0.0035;
        box(vc, m, b[0] + 0.004, y, b[1] + 0.004, b[2] - 0.004, y + 0.002, b[3] - 0.004, argb, FULL_BRIGHT);
    }

    /** 당첨: 휠의 결과 칸이 금빛으로 깜빡인다. 일반 돌림판은 같은 배수 칸과 테이블의 그 배수 칸도 함께. */
    private static void drawWinner(GeoBuffers buffers, PoseStack m, WheelBlockEntity be, double time, double angle) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        WheelGame game = be.game();
        float pulse = 0.5f + 0.5f * (float) Math.sin(time * 0.3);
        double r0 = innerRadius(game), r1 = WheelStand.R_FACE - 0.01;
        if (!game.luck()) {
            int kind = WheelRules.kindAt(be.result);
            for (int s = 0; s < game.segments; s++) {
                if (s != be.result && WheelRules.kindAt(s) == kind) segmentGlow(vc, m, game, s, angle, r0, r1, 0.004f, ((int) (20 + 30 * pulse) << 24) | 0xFFF3C4);
            }
            boxGlow(vc, m, kind, ((int) (60 + 80 * pulse) << 24) | 0xFFF3C4);
        }
        segmentGlow(vc, m, game, be.result, angle, r0, r1, 0.004f, ((int) (50 + 70 * pulse) << 24) | 0xFFF3C4);
    }

    /** 칸 하나의 색 조각 색 (가장 최근 i 번째 결과). */
    private static int historyColor(WheelGame game, int seg, int i) {
        if (game.luck()) {
            int f = LuckRules.tenths(game.ring, seg);
            return f == LuckRules.TOP ? WheelRules.SAEKDONG[i % WheelRules.SAEKDONG.length] : LuckRules.cellColor(game.ring, f);
        }
        return WheelRules.COLOR[WheelRules.kindAt(seg)];
    }

    /** 최근 결과: 받침대 윗면 오른쪽 판에 칸 색 조각을 왼쪽(칩 받침 쪽)부터 (가장 최근이 왼쪽, 조금 더 높게). 잔치 칸은 색동. */
    private static void drawHistory(GeoBuffers buffers, PoseStack m, int light, WheelBlockEntity be) {
        if (be.history.isEmpty()) return;
        WheelGame game = be.game();
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        int n = Math.min(WheelStand.HISTORY_TILES, be.history.size());
        double tw = (WheelStand.HIST_X1 - WheelStand.HIST_X0) / WheelStand.HISTORY_TILES;
        double y = WheelStand.PLINTH_Y + 0.008;
        for (int i = 0; i < n; i++) {
            int seg = be.history.get(i);
            double x0 = WheelStand.HIST_X0 + i * tw + 0.007, x1 = x0 + tw - 0.014;
            double z0 = WheelStand.HIST_Z0 + 0.008, z1 = WheelStand.HIST_Z1 - 0.008;
            double hgt = i == 0 ? 0.014 : 0.007;
            if (game.jackpot(seg)) {
                int bands = 4;
                double bw = (x1 - x0) / bands;
                for (int b = 0; b < bands; b++) {
                    box(vc, m, x0 + b * bw, y, z0, x0 + (b + 1) * bw, y + hgt, z1, 0xFF000000 | WheelRules.SAEKDONG[b * 2 % WheelRules.SAEKDONG.length], light);
                }
            } else {
                box(vc, m, x0, y, z0, x1, y + hgt, z1, 0xFF000000 | historyColor(game, seg, i), light);
            }
        }
    }

    // ------------------------------------------------------------------ 글자

    /** 최근 결과 조각 위의 배수 글자 (누워서, 앞에서 읽히게). */
    private void drawHistoryText(GeoBuffers buffers, PoseStack m, int light, WheelBlockEntity be) {
        if (be.history.isEmpty()) return;
        WheelGame game = be.game();
        int n = Math.min(WheelStand.HISTORY_TILES, be.history.size());
        double tw = (WheelStand.HIST_X1 - WheelStand.HIST_X0) / WheelStand.HISTORY_TILES;
        for (int i = 0; i < n; i++) {
            int seg = be.history.get(i);
            Component t;
            int ink;
            if (game.luck()) {
                int f = LuckRules.tenths(game.ring, seg);
                t = f == 0 ? Component.translatable("casino.newyearcountdown.luck.zero") : Component.literal("×" + LuckRules.number(f));
                ink = f == LuckRules.TOP ? 0xFFFFE08A : 0xFF000000 | LuckRules.cellInk(game.ring, f);
            } else {
                int kind = WheelRules.kindAt(seg);
                t = Component.literal("×" + WheelRules.MULT[kind]);
                ink = kind == WheelRules.JACKPOT ? 0xFFFFE08A : 0xFF000000 | WheelRules.INK[kind];
            }
            double hgt = i == 0 ? 0.014 : 0.007;
            double cx = WheelStand.HIST_X0 + (i + 0.5) * tw;
            double cz = (WheelStand.HIST_Z0 + WheelStand.HIST_Z1) / 2 - 0.02;
            flatText(buffers, m, t, cx, WheelStand.PLINTH_Y + 0.008 + hgt + 0.0012, cz, i == 0 ? 0.0046f : 0.004f, ink, light);
        }
    }

    /** 받침대 앞 이름판 글자: "돌 림 판" / "복불복 · 위험 높음". */
    private void drawPlate(GeoBuffers buffers, PoseStack m, int light, WheelGame game) {
        Component t = game.luck() ? Component.translatable("casino.newyearcountdown.luck.plate", WheelGame.ringName(game.ring))
                : Component.translatable("casino.newyearcountdown.wheel.plate");
        float scale = 0.0072f;
        float w = GeoBuffers.width(font, t) * scale;
        if (w > WheelStand.PLATE_X * 1.8) scale *= (float) (WheelStand.PLATE_X * 1.8 / w);
        m.pushPose();
        m.translate(0, (WheelStand.PLATE_Y0 + WheelStand.PLATE_Y1) / 2 + 4.5 * scale, WheelStand.PLINTH_Z1 + 0.0125);
        m.scale(scale, -scale, scale);
        buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, 0xFFE8C46A, false, 0, FULL_BRIGHT);
        m.popPose();
    }

    /** 테이블 펠트 앞쪽에 쓴 휠 이름과, 일반 돌림판 배수 칸의 배수 글자 (앞에서 읽힌다). */
    private void drawTableText(GeoBuffers buffers, PoseStack m, int light, WheelGame game) {
        Component t = game.luck() ? Component.translatable("casino.newyearcountdown.luck.plate", WheelGame.ringName(game.ring))
                : Component.translatable("casino.newyearcountdown.wheel.plate");
        float scale = 0.0045f;
        double room = WheelStand.BET_X1 - WheelStand.BET_X0 - 0.04;
        if (GeoBuffers.width(font, t) * scale > room) scale = (float) (room / GeoBuffers.width(font, t));
        flatText(buffers, m, t, (WheelStand.BET_X0 + WheelStand.BET_X1) / 2, WheelStand.TABLE_Y + 0.003,
                WheelStand.TABLE_TEXT_Z - 4 * scale, scale, 0xFFE8C46A, FULL_BRIGHT);
        if (game.luck()) return;
        float s = 0.0058f;
        for (int k = 0; k < WheelRules.KINDS; k++) {
            double[] b = WheelStand.box(k);
            Component label = Component.literal("×" + WheelRules.MULT[k]).withStyle(ChatFormatting.BOLD);
            flatText(buffers, m, label, (b[0] + b[2]) / 2, WheelStand.TABLE_Y + 0.003, b[3] - WheelStand.BOX_LABEL / 2 - 4 * s, s,
                    0xFF000000 | WheelRules.INK[k], FULL_BRIGHT);
        }
    }

    /** 누운 글자. (x, z) 는 글자 가운데 위(휠 쪽) 끝, y 는 높이. */
    private void flatText(GeoBuffers buffers, PoseStack m, Component t, double x, double y, double z, float scale, int color, int light) {
        m.pushPose();
        m.translate(x, y, z);
        m.rotate(Axis.XP.rotationDegrees(90));
        m.scale(scale, scale, scale);
        buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, color, false, 0, light);
        m.popPose();
    }

    private void drawStatus(GeoBuffers buffers, PoseStack m, CameraRenderState camera, float yaw, WheelBlockEntity be, double time) {
        Component line;
        int color = 0xFFFFFFFF;
        float scale = 0.018f;
        switch (be.phase) {
            case WheelBlockEntity.SPINNING -> {
                line = Component.translatable("casino.newyearcountdown.label.spinning");
                color = 0xFFFFE9A8;
            }
            case WheelBlockEntity.RESULT -> {
                line = be.game().resultText(be.result);
                scale = 0.03f;
            }
            default -> {
                if (be.bets.isEmpty()) {
                    line = Component.translatable(be.game().key("label.idle"));
                    color = 0xFFFFE9A8;
                } else {
                    line = Component.translatable("casino.newyearcountdown.wheel.label.ready");
                    color = ((int) (time / 8)) % 2 == 0 ? 0xFFFFFFFF : 0xFFFFD54F;
                }
            }
        }
        label(buffers, m, camera, yaw, line, (float) WheelStand.WX, (float) (WheelStand.WY + WheelStand.R_FRAME_OUT + 0.32), (float) WheelStand.WZ, scale, color, 0x60000000);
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
