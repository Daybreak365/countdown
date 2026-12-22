package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.casino.CasinoStyle;
import dev.newyear.countdown.casino.RouletteTable;
import dev.newyear.countdown.client.fishing.FishModels;
import dev.newyear.countdown.fishing.Catch;
import dev.newyear.countdown.fishing.FishMarketBlockEntity;
import dev.newyear.countdown.fishing.FishRules;
import dev.newyear.countdown.fishing.FishRules.Kind;
import dev.newyear.countdown.fishing.FishStall;
import dev.newyear.countdown.fishing.FloatEntity;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 어판장 렌더러: 가게 조각(FishStall.PARTS), 손님을 바라보는 눈사람 어부(팔면 저울을 가리키고 고개를 끄덕인다), 얼음 위의 물고기들,
 * 저울의 바늘과 방금 판 물고기, 처마 밑 판(최근의 귀한 물고기와 낚은 사람), 간판과 등.
 */
public class FishMarketRenderer implements BlockEntityRenderer<FishMarketBlockEntity, BeState<FishMarketBlockEntity>> {
    private static final int FULL_BRIGHT = 0xF000F0, GOLD_TEXT = 0xFFE8C46A, CREAM_TEXT = 0xFFF6F1E4, DIM = 0xFF8FA3B4;
    /** 판 뒤 저울에 물고기가 올라 있는 시간, 고개를 끄덕이는 시간 (틱). */
    private static final double WEIGH = 70, NOD = 16;
    private static final Map<BlockPos, float[]> HEAD = new HashMap<>();
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(FishMarketRenderer::drawStatic));
    private static final Map<Kind, GeoBuffers.Mesh> FISH = new EnumMap<>(Kind.class);

    private final Font font;

    public FishMarketRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.font();
        FISH.clear();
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
    public BeState<FishMarketBlockEntity> createRenderState() {
        return new BeState<>();
    }

    @Override
    public void extractRenderState(FishMarketBlockEntity be, BeState<FishMarketBlockEntity> state, float partialTicks, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, camera, breakProgress);
        state.be = be;
        state.partialTicks = partialTicks;
    }

    @Override
    public void submit(BeState<FishMarketBlockEntity> state, PoseStack m, SubmitNodeCollector collector, CameraRenderState camera) {
        FishMarketBlockEntity be = state.be;
        Level world = be == null ? null : be.getLevel();
        if (world == null || !GeoBuffers.inView(camera, be.getBlockPos())) return;
        GeoBuffers buffers = new GeoBuffers();
        double time = world.getGameTime() + state.partialTicks;
        int light = LightCoordsUtil.getLightCoords(world, be.getBlockPos().above());
        double dist = camera.pos.distanceTo(Vec3.atCenterOf(be.getBlockPos()));
        m.pushPose();
        m.translate(0.5, 0, 0.5);
        m.rotate(Axis.YP.rotationDegrees(-be.facing().toYRot()));
        buffers.mesh(STATIC.get(), m, light);
        drawSnowman(buffers, m, light, be, time, be.local(camera.pos));
        drawScale(buffers, m, light, be, time);
        drawLamps(buffers, m, FloatEntity.night(world), light);
        if (dist < 40) drawIce(buffers, m, light, be, time);
        if (dist < 28) drawTexts(buffers, m, be);
        m.popPose();
        buffers.flush(collector);
    }

    static void drawStatic(BellModel.Painter p) {
        for (RouletteTable.Part part : FishStall.PARTS) part(p, part);
    }

    private static void part(BellModel.Painter p, RouletteTable.Part part) {
        p.use(RouletteRenderer.tex(part.texture()), part.color());
        p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
    }

    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        BellModel.Painter p = new BellModel.Painter(buffers, m, FULL_BRIGHT, argb);
        drawStatic(p);
        for (RouletteTable.Part part : FishStall.HEAD) part(p, part);
    }

    private static void box(VertexConsumer vc, PoseStack m, double x0, double y0, double z0, double x1, double y1, double z1, int argb, int light) {
        JjanGlassMesh.box(vc, m.last(), (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, argb, light);
    }

    // ------------------------------------------------------------------ 물고기

    private static GeoBuffers.Mesh mesh(Kind k) {
        return FISH.computeIfAbsent(k, x -> GeoBuffers.Mesh.bake(p -> {
            p.use(JjanTableRenderer.WHITE, 0xFFFFFFFF);
            FishModels.draw(p.buffer(), p.m.last(), FishModels.get(x), p.light, FishModels.Look.STILL);
        }));
    }

    /** 얼음 위에 옆으로 눕힌 물고기들. 방금 판 것은 위에서 툭 떨어진다. */
    private static void drawIce(GeoBuffers buffers, PoseStack m, int light, FishMarketBlockEntity be, double time) {
        double slope = Math.toDegrees(Math.atan2(FishStall.ICE_BACK - FishStall.ICE_FRONT, FishStall.ICE_Z1 - FishStall.ICE_Z0));
        double fall = 1 - Mth.clamp((time - be.soldAt) / 7, 0, 1);
        for (int i = 0; i < Math.min(FishStall.SPOTS, be.shown.size()); i++) {
            Catch c = be.shown.get(i);
            Kind k = c.kind();
            if (k == null) continue;
            double[] s = FishStall.spot(i);
            boolean flat = FishModels.flat(k);
            FishModels.Model model = FishModels.get(k);
            float size = Mth.clamp(FishModels.shown(c.mm()), 0.24f, k.tier.rank() >= FishRules.Tier.RARE.rank() ? 0.60f : 0.44f);
            double thick = (flat ? model.height() : model.depth()) * size / 2;
            m.pushPose();
            m.translate(s[0], FishStall.iceY(s[1]) + thick - 0.01 + fall * fall * 0.5, s[1]);
            m.rotate(Axis.XP.rotationDegrees((float) slope));
            m.rotate(Axis.YP.rotationDegrees((i * 37 % 5 - 2) * 6f + (i % 2 == 0 ? 0 : 180)));
            if (!flat) m.rotate(Axis.XP.rotationDegrees(i % 2 == 0 ? -90 : 90));
            m.scale(size, size, size);
            buffers.mesh(mesh(k), m, light);
            m.popPose();
        }
    }

    /** 저울: 접시와 바늘. 판 뒤에는 가장 비싼 물고기가 잠깐 올라가고 바늘이 떨리며 멈춘다. */
    private static void drawScale(GeoBuffers buffers, PoseStack m, int light, FishMarketBlockEntity be, double time) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(JjanTableRenderer.WHITE));
        double x = FishStall.SCALE_X, z = FishStall.SCALE_Z, t = time - be.soldAt;
        Catch c = be.weighed;
        Kind k = c == null ? null : c.kind();
        boolean on = k != null && t >= 0 && t < WEIGH;
        double weight = on ? Mth.clamp(0.25 + c.mm() / 1500.0, 0.1, 1) : 0;
        double press = on ? weight * (1 - Math.exp(-t * 0.4) * Math.cos(t * 0.8)) : 0;
        double y = FishStall.PAN_Y - 0.03 * press;
        box(vc, m, x - 0.02, FishStall.COUNTER + 0.23, z - 0.02, x + 0.02, y, z + 0.02, CasinoStyle.BRASS, light);
        box(vc, m, x - 0.155, y, z - 0.125, x + 0.155, y + 0.012, z + 0.125, CasinoStyle.GOLD, light);
        for (double s : new double[] {-1, 1}) {
            box(vc, m, x + s * 0.155 - 0.006, y, z - 0.125, x + s * 0.155 + 0.006, y + 0.03, z + 0.125, CasinoStyle.GOLD_DARK, light);
            box(vc, m, x - 0.155, y, z + s * 0.125 - 0.006, x + 0.155, y + 0.03, z + s * 0.125 + 0.006, CasinoStyle.GOLD_DARK, light);
        }
        m.pushPose();
        m.translate(x, FishStall.COUNTER + 0.105, z + 0.066);
        m.rotate(Axis.ZP.rotation((float) (1.15 - 2.3 * press)));
        box(vc, m, -0.004, -0.012, -0.001, 0.004, 0.082, 0.002, 0xFFC03030, light);
        m.popPose();
        box(vc, m, x - 0.01, FishStall.COUNTER + 0.095, z + 0.062, x + 0.01, FishStall.COUNTER + 0.115, z + 0.071, 0xFF3A3A40, light);
        if (!on) return;
        FishModels.Model model = FishModels.get(k);
        boolean flat = FishModels.flat(k);
        float size = Mth.clamp(FishModels.shown(c.mm()), 0.26f, 0.62f);
        double drop = Math.max(0, 1 - t / 5);
        m.pushPose();
        m.translate(x, y + 0.012 + (flat ? model.height() : k.junk() ? model.height() : model.depth()) * size / 2 + drop * drop * 0.6, z);
        m.rotate(Axis.YP.rotationDegrees(14));
        if (!flat && !k.junk()) m.rotate(Axis.XP.rotationDegrees(-90));
        m.scale(size, size, size);
        buffers.mesh(mesh(k), m, light);
        m.popPose();
    }

    // ------------------------------------------------------------------ 눈사람 어부

    private static void drawSnowman(GeoBuffers buffers, PoseStack m, int light, FishMarketBlockEntity be, double time, Vec3 cam) {
        double sale = time - be.soldAt, nod = time - be.nodAt;
        boolean weighing = sale >= 0 && sale < 34;
        double tx = weighing && sale < 24 ? FishStall.SCALE_X : cam.x, tz = weighing && sale < 24 ? FishStall.SCALE_Z : cam.z;
        float target = (float) Mth.clamp(Math.atan2(tx - FishStall.SNOW_X, tz - FishStall.SNOW_Z), -1.2, 1.2);
        if (HEAD.size() > 32) HEAD.clear();
        float[] head = HEAD.computeIfAbsent(be.getBlockPos().immutable(), k -> new float[] {target, (float) time});
        float dt = (float) Mth.clamp(time - head[1], 0, 5);
        head[1] = (float) time;
        head[0] += (target - head[0]) * (1 - (float) Math.exp(-dt * 0.3));
        // 다 달아 보면(24틱) 끄덕, 물건을 팔면 끄덕
        double n = sale >= 24 && sale < 24 + NOD ? sale - 24 : nod >= 0 && nod < NOD ? nod : -1;
        BellModel.Painter p = new BellModel.Painter(buffers, m, light, 0);
        m.pushPose();
        m.translate(FishStall.SNOW_X, FishStall.NECK_Y + Math.sin(time / 24.0) * 0.006, FishStall.SNOW_Z);
        m.rotate(Axis.YP.rotation(head[0]));
        if (n >= 0) m.rotate(Axis.XP.rotation((float) (0.22 * Math.abs(Math.sin(n / NOD * Math.PI * 2)))));
        m.translate(-FishStall.SNOW_X, -FishStall.NECK_Y, -FishStall.SNOW_Z);
        for (RouletteTable.Part part : FishStall.HEAD) part(p, part);
        m.popPose();

        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(JjanTableRenderer.WHITE));
        double sy = FishStall.SHOULDER_Y, sz = FishStall.SNOW_Z + 0.02, sx = FishStall.SHOULDER_X;
        double sway = 0.03 * Math.sin(time / 19.0);
        double[] left = {0.72, -0.46 + sway, 0.5}, right = {-0.72, -0.46 - sway, 0.5};
        if (weighing) {
            double[] to = BlackjackRenderer.dir(FishStall.SNOW_X + sx, sy, sz, FishStall.SCALE_X, FishStall.PAN_Y + 0.1, FishStall.SCALE_Z);
            left = BlackjackRenderer.lerp3(left, to, Math.min(1, Math.min(sale / 5, (34 - sale) / 8)));
        }
        BlackjackRenderer.arm(buffers, m, FishStall.SNOW_X + sx, sy, sz, left, light);
        BlackjackRenderer.arm(buffers, m, FishStall.SNOW_X - sx, sy, sz, right, light);
    }

    // ------------------------------------------------------------------ 등과 글자

    /** 처마 양쪽의 등: 밤에는 환하다. */
    private static void drawLamps(GeoBuffers buffers, PoseStack m, boolean night, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(JjanTableRenderer.WHITE));
        for (double s : new double[] {-1, 1}) {
            double x = FishStall.CX + s * 0.86, y = FishStall.ROOF_Y - 0.10, z = FishStall.ZF + 0.03;
            box(vc, m, x - 0.045, y - 0.015, z - 0.045, x + 0.045, y, z + 0.045, CasinoStyle.GOLD_DARK, light);
            box(vc, m, x - 0.036, y - 0.12, z - 0.036, x + 0.036, y - 0.015, z + 0.036, night ? 0xFFFFE6A0 : 0xFFF3E3B4, night ? FULL_BRIGHT : light);
            box(vc, m, x - 0.045, y - 0.135, z - 0.045, x + 0.045, y - 0.12, z + 0.045, CasinoStyle.GOLD_DARK, light);
            if (night) box(buffers.getBuffer(RenderTypes.entityTranslucent(JjanTableRenderer.WHITE)), m, x - 0.07, y - 0.15, z - 0.07, x + 0.07, y + 0.01, z + 0.07, 0x38FFD98A, FULL_BRIGHT);
        }
    }

    private void drawTexts(GeoBuffers buffers, PoseStack m, FishMarketBlockEntity be) {
        String k = "fishing.newyearcountdown.market.";
        double cx = FishStall.CX, sz = FishStall.SIGN_Z + 0.013, w = (FishStall.SIGN_X - 0.1) * 2;
        Component sign = Component.translatable(k + "sign");
        text(buffers, m, sign, cx, (FishStall.SIGN_Y0 + FishStall.SIGN_Y1) / 2 + 0.085, sz, fit(sign, 0.021f, w), CREAM_TEXT);
        double bz = FishStall.BOARD_Z + 0.006, bw = FishStall.BOARD_X * 2 - 0.08;
        Kind kind = be.star == null ? null : be.star.kind();
        if (kind == null) {
            Component none = Component.translatable(k + "board.none");
            text(buffers, m, none, cx, 1.98, bz, fit(none, 0.0088f, bw), DIM);
            return;
        }
        Component head = Component.translatable(k + "board.head", be.starName);
        Component main = Component.translatable(k + "board.fish", be.star.name(), be.star.length());
        text(buffers, m, head, cx, FishStall.BOARD_Y1 - 0.035, bz, fit(head, 0.0072f, bw), GOLD_TEXT);
        text(buffers, m, main, cx, FishStall.BOARD_Y1 - 0.125, bz, fit(main, 0.0125f, bw), 0xFFFFFFFF);
    }

    private float fit(Component t, float scale, double maxWidth) {
        float w = GeoBuffers.width(font, t) * scale;
        return w > maxWidth ? (float) (scale * maxWidth / w) : scale;
    }

    /** 앞(+z)을 보는 판 위의 가운데 맞춘 글자. (x, y) 는 글자 가운데 위. */
    private void text(GeoBuffers buffers, PoseStack m, Component t, double x, double y, double z, float scale, int color) {
        m.pushPose();
        m.translate(x, y, z);
        m.scale(scale, -scale, scale);
        buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, color, false, 0, FULL_BRIGHT);
        m.popPose();
    }
}
