package dev.newyear.countdown.client.fireworks;

import dev.newyear.countdown.client.ShaderPacks;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.client.ClientConfig;
import dev.newyear.countdown.fireworks.FwLod;
import dev.newyear.countdown.fireworks.FwSink;
import dev.newyear.countdown.fireworks.Shell;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * 불꽃을 프레임마다 묶음(연기, 빛, 반사)으로 모아 그린다.
 *
 * <ul>
 *   <li>빛은 가산 혼합 + 깊이 기록 없음: 겹칠수록 하얗게 타오르고, 순서를 정렬할 필요가 없다.</li>
 *   <li>보이는 거리(depthFar)보다 먼 불꽃은 같은 방향·같은 겉보기 크기로 안쪽에 당겨 그린다(하늘 상자와 같은 방법).
 *       그래서 시야 거리 설정이 낮아도 멀리 높이 터지는 불꽃이 잘리지 않는다.</li>
 *   <li>멀리서 1픽셀보다 작아지는 별은 최소 크기로 키우고 그만큼 조금 어둡게 해 반짝이며 사라지지 않게 한다.</li>
 *   <li>그리는 양은 품질 단계(사각형 상한)와 자동 조절(프레임 시간)로 정한다: {@link #lod}.</li>
 *   <li>낮음은 바닐라 묶음 그리기(8비트 화면에 바로 더함). 보통부터는 {@link FwGpu} 가 HDR·블룸·반사·조명으로 그린다.</li>
 * </ul>
 */
public final class FireworksRenderer implements FwSink {
    private static final RenderPipeline GLOW_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(ModReg.id("pipeline/firework_glow"))
                    .withVertexShader(ModReg.id("core/firework"))
                    .withFragmentShader(ModReg.id("core/firework_glow"))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    // 색은 더하고(ONE, ONE), 알파는 그대로 둔다
                    .withColorTargetState(new ColorTargetState(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)))
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withCull(false)
                    .build());

    private static final RenderPipeline SMOKE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(ModReg.id("pipeline/firework_smoke"))
                    .withVertexShader(ModReg.id("core/firework"))
                    .withFragmentShader(ModReg.id("core/firework_smoke"))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withCull(false)
                    .build());

    static final RenderType GLOW = RenderType.create("newyearcountdown_firework_glow", RenderSetup.builder(GLOW_PIPELINE).createRenderSetup());
    static final RenderType SMOKE = RenderType.create("newyearcountdown_firework_smoke", RenderSetup.builder(SMOKE_PIPELINE).sortOnUpload().createRenderSetup());

    /** 클래스를 일찍 불러 파이프라인을 자원 읽기 전에 등록한다. */
    public static void init() {
        FwGpu.init();
    }

    // ------------------------------------------------------------------ 품질

    /** 품질 단계별(낮음·보통·높음·최고·광선 추적): 빛 사각형 상한, 연기 덩이 상한, 꼬리 마디, 반짝이, 타닥, 오르는 불티 비율, 연기 비율. */
    private static final int[] QUAD_CAP = {4_000, 12_000, 28_000, 60_000, 80_000};
    private static final int[] SMOKE_CAP = {60, 150, 300, 520, 640};
    private static final int[] TRAIL = {2, 4, 6, 10, 12};
    private static final int[] GLITTER = {1, 2, 3, 4, 4};
    private static final int[] CRACKLE = {3, 5, 6, 8, 8};
    private static final float[] LIFT = {0.4f, 0.7f, 1f, 1f, 1f};
    private static final float[] SMOKE_MUL = {0.35f, 0.7f, 1f, 1f, 1f};
    static final int TIERS = 5;

    final FwLod lod = new FwLod();
    final FwLod smokeLod = new FwLod();
    final FwGpu gpu = new FwGpu();
    /** 자동 조절이 정한 별 비율. */
    private float autoDetail = 1f;
    private float frameMsEma = 16f;
    private long lastFrameNs;
    private int lastQuads, lastPuffs;
    /** 상한과 상관없이 이번 프레임에 그리려던 양. 다음 프레임의 비율을 정하는 데 쓴다. */
    private int glowWanted, smokeWanted;
    /** 연기 덩이 중 그리는 비율 (모든 포탄에서 고르게 줄인다). */
    private float smokeFrac = 1f;
    /** 사각형 상한 때문에 줄인 비율. */
    private float capScale = 1f;
    /** 반사에 비출 별의 비율과 고르게 솎는 누산기, 이번 프레임에 비추려던 수. 솎은 만큼 남은 별을 밝힌다. */
    private float reflFrac = 1f, reflAcc;
    private int reflWanted;
    /** 불꽃이 없을 때의 평소 프레임 시간. */
    private float baselineMs = 16f;
    private int tier;
    /** 이번 프레임을 고급 경로({@link FwGpu})로 그리는지. */
    private boolean gpuFrame;
    private long idleSinceNs;

    // ------------------------------------------------------------------ 버퍼 (두 벌을 번갈아 쓴다)

    static final class Buf {
        float[] v = new float[5 * 4 * 1024];   // x y z u v
        int[] c = new int[4 * 1024];
        float[] dist = new float[1024];        // 연기 정렬용 거리
        int quads;

        void ensure(int q) {
            if (q * 4 > c.length) {
                int cap = Math.max(q * 4, c.length * 2);
                v = Arrays.copyOf(v, cap * 5);
                c = Arrays.copyOf(c, cap);
            }
            if (q > dist.length) dist = Arrays.copyOf(dist, Math.max(q, dist.length * 2));
        }
    }

    private final Buf[] glowBufs = {new Buf(), new Buf()};
    private final Buf[] smokeBufs = {new Buf(), new Buf()};
    private final Buf[] reflBufs = {new Buf(), new Buf()};
    private int flip;
    Buf glow, smoke, refl;
    private int quadCap, smokeCap;
    private long[] sortKeys = new long[256];
    private int[] order = new int[256];

    // ------------------------------------------------------------------ 카메라

    private double camX, camY, camZ;
    private float rX, rY, rZ, uX, uY, uZ, fX, fY, fZ;
    private double maxDist;
    private double radPerPx;
    private double cosHalfDiag, halfDiag;
    /** 카메라 앞·오른쪽·위 벡터와 화면 반각 탄젠트 (수면 고르기에 넘긴다). */
    private final float[] viewVec = new float[11];
    /** 물 반사: 반사면 높이와 이번 프레임에 반사를 그리는지. */
    private boolean mirror;
    private double mirrorY;
    /** 먼 불꽃을 살짝 어둡고 푸르게(대기 원근). */
    private boolean aerial;
    /** 연기의 역광 산란(빛이 연기 뒤에 있으면 연기가 밝게 빛난다). */
    private boolean scatter;

    // ------------------------------------------------------------------ 이번 프레임의 빛

    private static final int MAX_LIGHTS = 48;
    private final float[] lights = new float[MAX_LIGHTS * 8];
    private int nLights;
    private boolean collectingLights;
    private float baseSmokeR, baseSmokeG, baseSmokeB;
    /** 비·뇌우·물속에서 빛이 흐려지는 정도 (1 = 맑음). */
    private float weather = 1f;
    private boolean skyFlashed;

    /** 고급 경로에 넘기는 빛: 카메라 기준 위치·반경, 색 × 세기·그림자 자리, 그림자 광선을 쏠 곳. */
    final float[] gpuLightPos = new float[16 * 4];
    final float[] gpuLightCol = new float[16 * 4];
    final float[] gpuShadowPos = new float[4 * 4];
    /** 그림자 자리마다 바로 전 과녁(카메라 기준)과 그 그림자를 겹쳐 그릴 몫(w, 1 → 0). */
    final float[] gpuShadowPrev = new float[4 * 4];
    int gpuLights, gpuShadows;
    private final FwShadowSlots shadowSlots = new FwShadowSlots();
    private final double[] slotX = new double[16], slotY = new double[16], slotZ = new double[16];
    private final float[] slotScore = new float[16];
    private long shadowNs;
    boolean lightEnabled;
    private final float[] score = new float[MAX_LIGHTS];
    private final int[] pick = new int[MAX_LIGHTS];

    // ------------------------------------------------------------------ 프레임

    void begin(CameraRenderState cam) {
        Minecraft mc = Minecraft.getInstance();
        ClientConfig cfg = ClientConfig.get();
        int q = Math.max(0, Math.min(TIERS - 1, cfg.fireworksQuality));
        // 쉐이더 팩을 쓰면 가장 가벼운 단계는 그려지지 않는다 (바닐라 묶음에 제 파이프라인을 끼우는 방식)
        if (ShaderPacks.active()) q = Math.max(1, q);
        tier = q;
        gpuFrame = q >= 1 && !gpu.disabled();
        lightEnabled = cfg.fireworksLight;
        idleSinceNs = 0;

        // 프레임 시간으로 자동 조절. 목표는 FPS 제한과 '불꽃 없을 때의 평소 프레임 시간' 중 느린 쪽:
        // 원래 30fps 로 도는 컴퓨터를 불꽃 탓으로 여겨 괜히 줄이지 않는다.
        long now = System.nanoTime();
        if (lastFrameNs != 0) {
            float dt = (now - lastFrameNs) / 1e6f;
            if (dt > 0 && dt < 250) frameMsEma = frameMsEma * 0.92f + dt * 0.08f;
        }
        lastFrameNs = now;
        quadCap = QUAD_CAP[q];
        smokeCap = SMOKE_CAP[q];
        if (cfg.fireworksAuto && !FwClock.replaying()) {
            int limit = mc.options.framerateLimit().get();
            if (mc.options.enableVsync().get()) limit = Math.min(limit, 60);
            float target = Math.max(1000f / Math.min(50f, Math.max(20f, limit * 0.9f)), baselineMs * 1.15f);
            if (frameMsEma > target * 1.25f) autoDetail = Math.max(0.15f, autoDetail - 0.015f);
            else if (frameMsEma < target * 1.05f) autoDetail = Math.min(1f, autoDetail + 0.004f);
        } else {
            autoDetail = 1f;
        }
        // 상한을 넘겼으면 모든 포탄의 별을 같은 비율로 줄인다 (먼저 온 포탄만 그려지고 나중 것이 통째로 빠지지 않도록)
        if (glowWanted > quadCap) capScale = Math.max(0.08f, capScale * quadCap / (float) glowWanted * 0.95f);
        else if (glowWanted < quadCap * 0.8f) capScale = Math.min(1f, capScale * 1.02f + 0.002f);
        float detail = autoDetail * capScale;
        lod.detail = detail;
        lod.trailSegments = Math.max(1, Math.round(TRAIL[q] * (0.5f + 0.5f * autoDetail)));
        lod.glitter = detail < 0.4f ? Math.max(0, GLITTER[q] - 1) : GLITTER[q];
        lod.crackle = CRACKLE[q];
        lod.liftSparks = LIFT[q] * autoDetail;
        lod.smoke = 0;
        lod.temperature = q >= 1;
        // 연기도 같은 방법으로 (덩이마다 정해 둔 순위로 고르게 솎는다)
        float smokeMax = SMOKE_MUL[q] * (0.4f + 0.6f * autoDetail);
        if (smokeWanted > smokeCap) smokeFrac = Math.max(0.02f, smokeFrac * smokeCap / (float) smokeWanted * 0.95f);
        else if (smokeWanted < smokeCap * 0.8f) smokeFrac = smokeFrac * 1.03f + 0.002f;
        smokeFrac = Math.min(smokeFrac, smokeMax);
        smokeLod.smoke = cfg.fireworksSmoke ? smokeFrac : 0f;
        // 높음부터: 연기가 오래 짙게 남아 쇼 후반에 연기층이 쌓인다
        smokeLod.smokeFade = q >= 2 ? 0.9f : 1.4f;
        smokeLod.smokeGrow = q >= 2 ? 1.15f : 1f;
        glowWanted = 0;
        // 비추려던 별 수는 비율과 상관없으니 상한에 맞는 비율을 바로 정한다(조금씩 따라가 깜빡이지 않게)
        float reflTarget = reflWanted > 0 ? Math.min(1f, quadCap / 2 * 0.95f / reflWanted) : 1f;
        reflFrac = Math.max(0.05f, reflFrac + (reflTarget - reflFrac) * 0.25f);
        reflWanted = 0;
        smokeWanted = 0;

        flip ^= 1;
        glow = glowBufs[flip];
        smoke = smokeBufs[flip];
        refl = reflBufs[flip];
        glow.quads = 0;
        smoke.quads = 0;
        refl.quads = 0;
        nLights = 0;
        gpuLights = 0;
        gpuShadows = 0;
        skyFlashed = false;

        Vec3 p = cam.pos;
        camX = p.x;
        camY = p.y;
        camZ = p.z;
        Vector3f r = cam.orientation.transform(new Vector3f(1, 0, 0));
        Vector3f u = cam.orientation.transform(new Vector3f(0, 1, 0));
        Vector3f f = cam.orientation.transform(new Vector3f(0, 0, -1));
        rX = r.x; rY = r.y; rZ = r.z;
        uX = u.x; uY = u.y; uZ = u.z;
        fX = f.x; fY = f.y; fZ = f.z;
        maxDist = Math.max(64, cam.depthFar * 0.85);
        Matrix4f proj = cam.projectionMatrix;
        float m00 = proj == null ? 1.4f : Math.abs(proj.m00()), m11 = proj == null ? 1.4f : Math.abs(proj.m11());
        int h = Math.max(240, mc.gameRenderer.mainRenderTarget().height);   // 영상은 창과 다른 크기로 그린다
        radPerPx = 2.0 / (Math.max(0.1f, m11) * h);
        double tx = 1.0 / Math.max(0.05f, m00), ty = 1.0 / Math.max(0.05f, m11);
        halfDiag = Math.atan(Math.sqrt(tx * tx + ty * ty));
        cosHalfDiag = Math.cos(halfDiag);
        float[] vv = viewVec;
        vv[0] = fX; vv[1] = fY; vv[2] = fZ;
        vv[3] = rX; vv[4] = rY; vv[5] = rZ;
        vv[6] = uX; vv[7] = uY; vv[8] = uZ;
        vv[9] = (float) tx;
        vv[10] = (float) ty;

        // 빗줄기와 물은 빛을 흩어 흐리게 한다 (바닐라는 비가 오면 96블록 밖을 안개로 지우지만 불꽃은 남긴다)
        weather = 1f;
        if (mc.level != null) {
            weather -= 0.3f * mc.level.getRainLevel(1f) + 0.15f * mc.level.getThunderLevel(1f);
        }
        boolean underwater = mc.gameRenderer.mainCamera().getFluidInCamera() == net.minecraft.world.level.material.FogType.WATER;
        if (underwater) weather *= 0.45f;

        // 연기 바탕색: 밤에는 달빛에 거의 안 보이는 어두운 남회색, 낮에는 흰 회색
        float day = mc.level == null ? 0f : 1f - mc.level.getSkyDarken() / 11f;
        baseSmokeR = 0.05f + 0.5f * day;
        baseSmokeG = 0.055f + 0.5f * day;
        baseSmokeB = 0.07f + 0.52f * day;

        aerial = gpuFrame;
        scatter = gpuFrame;
        // 블록 격자(그림자)와 수면 지도(반사)는 CPU 에서 조금씩 채운다
        mirror = false;
        if (gpuFrame && mc.level != null) {
            if (q >= 3 && lightEnabled) gpu.voxels.update(mc.level, camX, camY, camZ, q >= 4 ? 8 : 6);
            if (q >= 2) {
                gpu.water.update(mc.level, camX, camY, camZ, viewVec, 24);
                if (gpu.water.active() && !underwater && camY > gpu.water.planeY() + 0.3) {
                    mirror = true;
                    mirrorY = gpu.water.planeY();
                }
            }
        }
    }

    /** 다 쓴 그리는 곳 (영상용): 큰 버퍼를 놓는다. */
    void close() {
        gpu.dispose();
    }

    /** 불꽃이 없는 프레임: 평소 프레임 시간을 천천히 잰다. 오래 비면 고급 경로의 큰 버퍼를 놓는다. */
    void idle() {
        long now = System.nanoTime();
        if (lastFrameNs != 0) {
            float dt = (now - lastFrameNs) / 1e6f;
            if (dt > 0 && dt < 250) baselineMs = baselineMs * 0.98f + dt * 0.02f;
        }
        lastFrameNs = now;
        gpuFrame = false;
        if (idleSinceNs == 0) idleSinceNs = now;
        else if (now - idleSinceNs > 30_000_000_000L) {
            gpu.release();
            idleSinceNs = now + 3_600_000_000_000L;
        }
    }

    /** 시각 t 에 그릴 것의 경계 구가 시야 원뿔에 걸치는지 (반사면에 비친 모습도). */
    boolean visible(Shell s, double t) {
        boolean lift = s.lifting(t);
        double R = lift ? s.liftR : s.boundR;
        double x = lift ? s.liftX : s.cx, y = lift ? s.liftY : s.cy, z = lift ? s.liftZ : s.cz;
        return inView(x, y, z, R) || mirror && inView(x, 2 * mirrorY - y, z, R);
    }

    private boolean inView(double x, double y, double z, double R) {
        double dx = x - camX, dy = y - camY, dz = z - camZ;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d <= R) return true;
        double cos = (dx * fX + dy * fY + dz * fZ) / d;
        double ang = Math.acos(Math.max(-1, Math.min(1, cos)));
        return ang < halfDiag + Math.asin(Math.min(1.0, R / d)) + 0.05;
    }

    void lights(Shell s, double t) {
        collectingLights = true;
        s.collectLight(t, this);
        collectingLights = false;
    }

    /** 포탄이 아닌 것(스파클러)의 빛을 모은다. */
    void collectLights(Runnable r) {
        collectingLights = true;
        try {
            r.run();
        } finally {
            collectingLights = false;
        }
    }

    /** 이번 프레임에 모은 불꽃 빛을 밝은 것부터 max 개까지 넘긴다 (시가 연기가 물든다). */
    void eachLight(int max, FireworksClient.LightSink out) {
        for (int k = 0; k < Math.min(max, nLights); k++) {
            int best = -1;
            float top = 0;
            for (int i = 0; i < nLights; i++) {
                int o = i * 8;
                double dx = lights[o] - camX, dy = lights[o + 1] - camY, dz = lights[o + 2] - camZ;
                double R = lights[o + 7];
                score[i] = k > 0 && score[i] < 0 ? -1 : (float) (lights[o + 6] * R * R / (R * R + dx * dx + dy * dy + dz * dz));
                if (score[i] > top) {
                    top = score[i];
                    best = i;
                }
            }
            if (best < 0) return;
            score[best] = -1;
            int o = best * 8;
            out.light(lights[o], lights[o + 1], lights[o + 2], lights[o + 3], lights[o + 4], lights[o + 5], lights[o + 6] * weather, lights[o + 7]);
        }
    }

    /** 지금 세밀도 (작은 불꽃 쇼가 같은 기준으로 그리도록). */
    FwLod lod() {
        return lod;
    }

    boolean smokeOn() {
        return smokeLod.smoke > 0;
    }

    void draw(Shell s, double t) {
        s.collect(t, this, lod);
    }

    void drawSmoke(Shell s, double t) {
        if (smokeLod.smoke > 0) s.collectSmoke(t, this, smokeLod);
    }

    /** 카메라에 닿는 불꽃 빛의 합 (땅·하늘 물들이기) + 고급 경로에 넘길 빛 고르기. */
    void updateWorldLight(boolean enabled) {
        if (gpuFrame) prepareGpuLights();
        if (!enabled || nLights == 0) {
            FireworksLight.set(0, 0, 0);
            return;
        }
        float r = 0, g = 0, b = 0;
        for (int i = 0; i < nLights; i++) {
            int o = i * 8;
            double dx = lights[o] - camX, dy = lights[o + 1] - camY, dz = lights[o + 2] - camZ;
            double R = lights[o + 7];
            float k = (float) (lights[o + 6] * R * R / (R * R + dx * dx + dy * dy + dz * dz));
            r += lights[o + 3] * k;
            g += lights[o + 4] * k;
            b += lights[o + 5] * k;
        }
        // 최고부터는 방향 있는 조명이 대부분을 맡고, 하늘빛은 은은한 바탕만
        float s = 0.5f * weather * (gpuFrame && tier >= 3 ? 0.35f : 1f);
        FireworksLight.set(Math.min(1.2f, r * s), Math.min(1.2f, g * s), Math.min(1.2f, b * s));
    }

    /** 카메라에 가장 많이 닿는 빛부터 고르고, 그림자 광선을 쏠 곳(그림자 자리, {@link FwShadowSlots})에 묶는다. */
    private void prepareGpuLights() {
        int max = Math.min(FwGpu.LIGHTS[tier], nLights);
        for (int i = 0; i < nLights; i++) {
            int o = i * 8;
            double dx = lights[o] - camX, dy = lights[o + 1] - camY, dz = lights[o + 2] - camZ;
            double R = lights[o + 7];
            score[i] = (float) (lights[o + 6] * R * R / (R * R + dx * dx + dy * dy + dz * dz));
            pick[i] = i;
        }
        for (int a = 0; a < max; a++) {
            int best = a;
            for (int b = a + 1; b < nLights; b++) if (score[pick[b]] > score[pick[best]]) best = b;
            int t = pick[a];
            pick[a] = pick[best];
            pick[best] = t;
        }
        int shadows = Math.min(FwGpu.SHADOW_RAYS[tier], max);
        for (int j = 0; j < max; j++) {
            int o = pick[j] * 8;
            float in = lights[o + 6] * weather;
            gpuLightPos[j * 4] = (float) (lights[o] - camX);
            gpuLightPos[j * 4 + 1] = (float) (lights[o + 1] - camY);
            gpuLightPos[j * 4 + 2] = (float) (lights[o + 2] - camZ);
            gpuLightPos[j * 4 + 3] = lights[o + 7];
            gpuLightCol[j * 4] = lights[o + 3] * in;
            gpuLightCol[j * 4 + 1] = lights[o + 4] * in;
            gpuLightCol[j * 4 + 2] = lights[o + 5] * in;
            gpuLightCol[j * 4 + 3] = 0;
            slotX[j] = lights[o];
            slotY[j] = lights[o + 1];
            slotZ[j] = lights[o + 2];
            slotScore[j] = score[pick[j]];
        }
        // 그림자 자리는 프레임 사이에 이어 간다 (매번 새로 고르면 포탄이 터질 때마다 그림자가 순간이동한다)
        // 영상으로 내보낼 때는 장면 시계로 (한 장면을 여러 번 그려도 시간이 흐르지 않는다)
        long now = FwClock.replaying() ? (long) (FwClock.nowSec() * 1e9) : System.nanoTime();
        float dt = shadowNs == 0 ? 0f : Math.max(0f, Math.min(0.25f, (now - shadowNs) / 1e9f));
        shadowNs = now;
        shadowSlots.update(shadows, max, slotX, slotY, slotZ, slotScore, camX, camY, camZ, dt);
        for (int j = 0; j < max; j++) gpuLightCol[j * 4 + 3] = shadows > 0 ? shadowSlots.bind[j] : 0;
        for (int k = 0; k < FwShadowSlots.MAX; k++) {
            boolean on = k < shadows && shadowSlots.has[k];
            gpuShadowPos[k * 4] = on ? (float) (shadowSlots.tx[k] - camX) : 0f;
            gpuShadowPos[k * 4 + 1] = on ? (float) (shadowSlots.ty[k] - camY) : 0f;
            gpuShadowPos[k * 4 + 2] = on ? (float) (shadowSlots.tz[k] - camZ) : 0f;
            float f = on ? shadowSlots.fade[k] : 0f;
            gpuShadowPrev[k * 4] = f > 0 ? (float) (shadowSlots.px[k] - camX) : 0f;
            gpuShadowPrev[k * 4 + 1] = f > 0 ? (float) (shadowSlots.py[k] - camY) : 0f;
            gpuShadowPrev[k * 4 + 2] = f > 0 ? (float) (shadowSlots.pz[k] - camZ) : 0f;
            gpuShadowPrev[k * 4 + 3] = f;
        }
        gpuLights = max;
        gpuShadows = shadows;
    }

    void submit(SubmitNodeCollector collector, PoseStack poseStack) {
        lastQuads = glow.quads;
        lastPuffs = smoke.quads;
        if (gpuFrame) return;   // 고급 경로는 END_MAIN 에서 그린다
        if (smoke.quads > 0) {
            Buf b = smoke;
            int n = b.quads * 4;
            collector.submitCustomGeometry(poseStack, SMOKE, (pose, vc) -> replay(b, n, pose, vc));
        }
        if (glow.quads > 0) {
            Buf b = glow;
            int n = b.quads * 4;
            collector.submitCustomGeometry(poseStack, GLOW, (pose, vc) -> replay(b, n, pose, vc));
        }
    }

    /** END_MAIN: 고급 경로로 그린다 (이번 프레임을 모았을 때만). */
    void renderGpu(CameraRenderState cam) {
        if (!gpuFrame) return;
        gpuFrame = false;
        gpu.render(this, cam, tier);
    }

    /** 연기를 먼 것부터 그리는 차례 (반투명은 뒤에서 앞으로). */
    int[] smokeOrder() {
        int n = smoke.quads;
        if (sortKeys.length < n) {
            sortKeys = new long[n * 2];
            order = new int[n * 2];
        }
        for (int i = 0; i < n; i++) sortKeys[i] = (long) Float.floatToIntBits(smoke.dist[i]) << 32 | i;
        Arrays.sort(sortKeys, 0, n);
        for (int i = 0; i < n; i++) order[i] = (int) sortKeys[n - 1 - i];
        return order;
    }

    private static void replay(Buf b, int n, PoseStack.Pose pose, VertexConsumer vc) {
        Matrix4fc m = pose.pose();
        boolean identity = (m.properties() & Matrix4fc.PROPERTY_IDENTITY) != 0;
        float[] v = b.v;
        int[] c = b.c;
        for (int i = 0; i < n; i++) {
            int o = i * 5;
            (identity ? vc.addVertex(v[o], v[o + 1], v[o + 2]) : vc.addVertex(m, v[o], v[o + 1], v[o + 2]))
                    .setUv(v[o + 3], v[o + 4])
                    .setColor(c[i]);
        }
    }

    int quads() {
        return lastQuads;
    }

    int puffs() {
        return lastPuffs;
    }

    float detail() {
        return autoDetail * capScale;
    }

    String mode() {
        if (tier == 0 || gpu.disabled()) return "basic";
        return switch (tier) {
            case 1 -> "hdr";
            case 2 -> mirror ? "hdr+reflect" : "hdr";
            case 3 -> "hdr+light" + (mirror ? "+reflect" : "") + (gpu.voxels.ready() ? "+shadow" : "");
            default -> "raytraced" + (mirror ? "+reflect" : "") + (gpu.voxels.ready() ? "" : " (grid loading)");
        };
    }

    // ------------------------------------------------------------------ FwSink

    private static int argb(float r, float g, float b, float intensity) {
        int a = (int) (Math.max(0f, Math.min(1f, intensity * 0.25f)) * 255f + 0.5f);
        int ri = (int) (Math.max(0f, Math.min(1f, r)) * 255f + 0.5f);
        int gi = (int) (Math.max(0f, Math.min(1f, g)) * 255f + 0.5f);
        int bi = (int) (Math.max(0f, Math.min(1f, b)) * 255f + 0.5f);
        return a << 24 | ri << 16 | gi << 8 | bi;
    }

    private static void put(Buf b, int vi, float x, float y, float z, float u, float v, int color) {
        int o = vi * 5;
        b.v[o] = x;
        b.v[o + 1] = y;
        b.v[o + 2] = z;
        b.v[o + 3] = u;
        b.v[o + 4] = v;
        b.c[vi] = color;
    }

    @Override
    public void glow(double x, double y, double z, float r, float g, float b, float intensity, float size) {
        intensity *= weather;
        if (collectingLights || intensity <= 0.002f) return;
        glowWanted++;
        if (glow.quads >= quadCap) return;
        if (aerial) {
            // 대기 원근: 멀수록 조금 어둡고 푸르스름하게
            double dx = x - camX, dy = y - camY, dz = z - camZ;
            float a = (float) Math.exp(-Math.sqrt(dx * dx + dy * dy + dz * dz) / 2600.0);
            float bl = (1f - a) * 0.6f;
            intensity *= a;
            r += (0.75f - r) * bl;
            g += (0.82f - g) * bl;
            b += (1f - b) * bl;
        }
        emitGlow(glow, x - camX, y - camY, z - camZ, r, g, b, intensity, size);
        if (mirror && y > mirrorY && onScreen(x - camX, 2 * mirrorY - y - camY, z - camZ, size) && pickReflection()) {
            emitGlow(refl, x - camX, 2 * mirrorY - y - camY, z - camZ, r, g, b, Math.min(4f, intensity / reflFrac), size);
        }
    }

    /** 카메라 기준 점(반지름 r)이 화면 원뿔 안에 있는지. 하늘을 올려다볼 때 화면 밖인 물속 반사를 만들지 않는다. */
    private boolean onScreen(double dx, double dy, double dz, double r) {
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return dx * fX + dy * fY + dz * fZ >= (cosHalfDiag - 0.03) * d - r;
    }

    /** 반사에 비출 차례인지: 모든 포탄에서 같은 비율로 고르게 고른다(상한에 걸려 뒤에 온 포탄만 빠지지 않게). */
    private boolean pickReflection() {
        reflWanted++;
        if (refl.quads >= quadCap / 2) return false;
        reflAcc += reflFrac;
        if (reflAcc < 1f) return false;
        reflAcc -= 1f;
        return true;
    }

    private void emitGlow(Buf buf, double dx, double dy, double dz, float r, float g, float b, float intensity, float size) {
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double s = size;
        if (d > maxDist) {
            double k = maxDist / d;
            dx *= k;
            dy *= k;
            dz *= k;
            s *= k;
            d = maxDist;
        }
        double min = d * radPerPx * 4.5;
        if (s < min) {
            intensity *= (float) Math.pow(s / min, 0.6);
            s = min;
        }
        if (intensity <= 0.002f) return;
        int col = argb(r, g, b, intensity);
        float sx = (float) s;
        float ax = rX * sx, ay = rY * sx, az = rZ * sx, bx = uX * sx, by = uY * sx, bz = uZ * sx;
        float cx = (float) dx, cy = (float) dy, cz = (float) dz;
        buf.ensure(buf.quads + 1);
        int vi = buf.quads * 4;
        put(buf, vi, cx - ax - bx, cy - ay - by, cz - az - bz, -1, -1, col);
        put(buf, vi + 1, cx + ax - bx, cy + ay - by, cz + az - bz, 1, -1, col);
        put(buf, vi + 2, cx + ax + bx, cy + ay + by, cz + az + bz, 1, 1, col);
        put(buf, vi + 3, cx - ax + bx, cy - ay + by, cz - az + bz, -1, 1, col);
        buf.quads++;
    }

    @Override
    public void streak(double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float b, float i0, float i1, float width) {
        i0 *= weather;
        i1 *= weather;
        if (collectingLights || (i0 <= 0.002f && i1 <= 0.002f)) return;
        glowWanted++;
        if (glow.quads >= quadCap) return;
        if (aerial) {
            double mx = (x0 + x1) * 0.5 - camX, my = (y0 + y1) * 0.5 - camY, mz = (z0 + z1) * 0.5 - camZ;
            float a = (float) Math.exp(-Math.sqrt(mx * mx + my * my + mz * mz) / 2600.0);
            float bl = (1f - a) * 0.6f;
            i0 *= a;
            i1 *= a;
            r += (0.75f - r) * bl;
            g += (0.82f - g) * bl;
            b += (1f - b) * bl;
        }
        emitStreak(glow, x0 - camX, y0 - camY, z0 - camZ, x1 - camX, y1 - camY, z1 - camZ, r, g, b, i0, i1, width);
        if (mirror && y0 > mirrorY && y1 > mirrorY
                && (onScreen(x0 - camX, 2 * mirrorY - y0 - camY, z0 - camZ, width) || onScreen(x1 - camX, 2 * mirrorY - y1 - camY, z1 - camZ, width))
                && pickReflection()) {
            float k = 1f / reflFrac;
            emitStreak(refl, x0 - camX, 2 * mirrorY - y0 - camY, z0 - camZ, x1 - camX, 2 * mirrorY - y1 - camY, z1 - camZ, r, g, b,
                    Math.min(4f, i0 * k), Math.min(4f, i1 * k), width);
        }
    }

    private void emitStreak(Buf buf, double ax, double ay, double az, double bx, double by, double bz,
                            float r, float g, float b, float i0, float i1, float width) {
        double da = Math.sqrt(ax * ax + ay * ay + az * az), db = Math.sqrt(bx * bx + by * by + bz * bz);
        double w = width;
        if (da > maxDist || db > maxDist) {
            double ka = Math.min(1, maxDist / da), kb = Math.min(1, maxDist / db);
            ax *= ka; ay *= ka; az *= ka;
            bx *= kb; by *= kb; bz *= kb;
            w *= (ka + kb) * 0.5;
        }
        double mx = (ax + bx) * 0.5, my = (ay + by) * 0.5, mz = (az + bz) * 0.5;
        double dm = Math.sqrt(mx * mx + my * my + mz * mz);
        double min = dm * radPerPx * 2.5;
        if (w < min) {
            float k = (float) Math.pow(w / min, 0.6);
            i0 *= k;
            i1 *= k;
            w = min;
        }
        // 줄기 방향과 시선에 모두 수직인 쪽으로 폭을 준다
        double ex = bx - ax, ey = by - ay, ez = bz - az;
        double sx = ey * mz - ez * my, sy = ez * mx - ex * mz, sz = ex * my - ey * mx;
        double sl = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1e-6) return;
        double k = w / sl;
        float px = (float) (sx * k), py = (float) (sy * k), pz = (float) (sz * k);
        int c0 = argb(r, g, b, i0), c1 = argb(r, g, b, i1);
        buf.ensure(buf.quads + 1);
        int vi = buf.quads * 4;
        put(buf, vi, (float) ax - px, (float) ay - py, (float) az - pz, 0, -1, c0);
        put(buf, vi + 1, (float) ax + px, (float) ay + py, (float) az + pz, 0, 1, c0);
        put(buf, vi + 2, (float) bx + px, (float) by + py, (float) bz + pz, 0, 1, c1);
        put(buf, vi + 3, (float) bx - px, (float) by - py, (float) bz - pz, 0, -1, c1);
        buf.quads++;
    }

    @Override
    public void light(double x, double y, double z, float r, float g, float b, float intensity, float radius) {
        if (!collectingLights || intensity <= 0.01f) return;
        int slot;
        if (nLights < MAX_LIGHTS) {
            slot = nLights++;
        } else {
            // 가장 약한 빛 자리를 빼앗는다
            slot = 0;
            for (int i = 1; i < MAX_LIGHTS; i++) if (lights[i * 8 + 6] < lights[slot * 8 + 6]) slot = i;
            if (lights[slot * 8 + 6] >= intensity) return;
        }
        int o = slot * 8;
        lights[o] = (float) x;
        lights[o + 1] = (float) y;
        lights[o + 2] = (float) z;
        lights[o + 3] = r;
        lights[o + 4] = g;
        lights[o + 5] = b;
        lights[o + 6] = intensity;
        lights[o + 7] = radius;
    }

    @Override
    public void smoke(double x, double y, double z, float radius, float alpha, float shade, int seed) {
        smokeWanted++;
        if (smoke.quads >= smokeCap) return;
        // 불꽃 빛을 받은 만큼 밝아지고 물든다
        float cr = baseSmokeR + shade * 0.55f, cg = baseSmokeG + shade * 0.45f, cb = baseSmokeB + shade * 0.35f;
        double vx = camX - x, vy = camY - y, vz = camZ - z;
        double vl = Math.sqrt(vx * vx + vy * vy + vz * vz) + 1e-6;
        for (int i = 0; i < nLights; i++) {
            int o = i * 8;
            double ddx = lights[o] - x, ddy = lights[o + 1] - y, ddz = lights[o + 2] - z;
            double R = lights[o + 7] * 0.8;
            double dd = ddx * ddx + ddy * ddy + ddz * ddz;
            float k = (float) (lights[o + 6] * R * R / (R * R + dd)) * 0.45f;
            if (scatter) {
                // 역광 산란(헤니-그린스타인, g = 0.5): 빛이 연기 너머에 있으면(빛 → 연기 → 눈이 한 줄) 연기가 환하게 빛난다
                double cos = -(ddx * vx + ddy * vy + ddz * vz) / (Math.sqrt(dd) * vl + 1e-6);
                double phase = 0.75 / Math.pow(1.25 - cos, 1.5);
                k *= (float) (0.35 + 0.65 * phase);
            }
            cr += lights[o + 3] * k;
            cg += lights[o + 4] * k;
            cb += lights[o + 5] * k;
        }
        double dx = x - camX, dy = y - camY, dz = z - camZ;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double s = radius;
        if (d > maxDist) {
            double k = maxDist / d;
            dx *= k;
            dy *= k;
            dz *= k;
            s *= k;
            d = maxDist;
        }
        int a = (int) (Math.max(0f, Math.min(1f, alpha)) * 255f + 0.5f);
        int col = a << 24 | (int) (Math.min(1f, cr) * 255f) << 16 | (int) (Math.min(1f, cg) * 255f) << 8 | (int) (Math.min(1f, cb) * 255f);
        float sx = (float) s;
        float ax = rX * sx, ay = rY * sx, az = rZ * sx, bx = uX * sx, by = uY * sx, bz = uZ * sx;
        float cx = (float) dx, cy = (float) dy, cz = (float) dz;
        float off = 4f * Math.floorMod(seed, 200);
        Buf buf = smoke;
        buf.ensure(buf.quads + 1);
        int vi = buf.quads * 4;
        put(buf, vi, cx - ax - bx, cy - ay - by, cz - az - bz, off - 1, -1, col);
        put(buf, vi + 1, cx + ax - bx, cy + ay - by, cz + az - bz, off + 1, -1, col);
        put(buf, vi + 2, cx + ax + bx, cy + ay + by, cz + az + bz, off + 1, 1, col);
        put(buf, vi + 3, cx - ax + bx, cy - ay + by, cz - az + bz, off - 1, 1, col);
        buf.dist[buf.quads] = (float) d;
        buf.quads++;
    }

    @Override
    public void skyFlash(double x, double y, double z, float strength) {
        if (skyFlashed || !ClientConfig.get().fireworksLight) return;
        double dx = x - camX, dy = y - camY, dz = z - camZ;
        if (dx * dx + dy * dy + dz * dz > 320 * 320) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.level.setSkyFlashTime(2);
        skyFlashed = true;
    }
}
