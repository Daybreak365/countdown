package dev.newyear.countdown.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.CasinoTableEntity;
import dev.newyear.countdown.casino.MatchTableEntity;
import dev.newyear.countdown.casino.RouletteTable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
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
 * TableKind 로 만든 카지노 테이블(바카라·다이사이·크랩스·친치로)의 렌더러가 함께 쓰는 틀: 매 프레임의 준비(거리, 시야, 테이블 로컬 좌표로 옮기기),
 * 눈사람 머리와 팔, 펠트의 글, 판에 쓰는 글, 버튼, 공중에 뜬 글. 게임마다 draw 만 채운다.
 */
abstract class CasinoTableRenderer<T extends CasinoTableEntity> implements BlockEntityRenderer<T, BeState<T>> {
    static final Identifier WHITE = JjanTableRenderer.WHITE;
    static final int FULL_BRIGHT = 0xF000F0;
    /** 눈사람 머리가 보는 방향 (부드럽게 돌린다). */
    private static final Map<BlockPos, float[]> HEAD = new HashMap<>();

    protected final Font font;

    CasinoTableRenderer(BlockEntityRendererProvider.Context ctx) {
        font = ctx.font();
    }

    /** 한 프레임에 필요한 것들. */
    record Frame(GeoBuffers buffers, PoseStack m, CameraRenderState camera, Vec3 cam, int light, float yaw, double time, double dist) {
        VertexConsumer solid() {
            return buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        }

        VertexConsumer glow() {
            return buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        }
    }

    /** 테이블 로컬 좌표에서 그린다 (cam = 카메라의 로컬 좌표). */
    abstract void draw(T be, Frame f);

    /** 화면에 들어오는지 (긴 레인은 더 넓게 본다). */
    boolean inView(T be, CameraRenderState camera) {
        return GeoBuffers.inView(camera, be.getBlockPos());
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
    public BeState<T> createRenderState() {
        return new BeState<>();
    }

    @Override
    public void extractRenderState(T be, BeState<T> state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, camera, breakProgress);
        state.be = be;
        state.partialTicks = partialTicks;
    }

    @Override
    public void submit(BeState<T> state, PoseStack m, SubmitNodeCollector collector, CameraRenderState camera) {
        T be = state.be;
        Level world = be == null ? null : be.getLevel();
        if (world == null) return;
        double dist = camera.pos.distanceTo(Vec3.atCenterOf(be.getBlockPos()));
        CasinoHud.seen(be.getBlockPos(), dist);
        dist = GeoBuffers.lod(dist);
        if (!inView(be, camera)) return;
        GeoBuffers buffers = new GeoBuffers();
        float yaw = be.facing().toYRot();
        // 따로 쓰는 변환: 그리다 오류가 나 쌓아 둔 것이 남아도 게임의 변환은 그대로다
        PoseStack own = new PoseStack();
        own.last().set(m.last());
        own.translate(0.5, 0, 0.5);
        own.rotate(Axis.YP.rotationDegrees(-yaw));
        try {
            draw(be, new Frame(buffers, own, camera, be.local(camera.pos), LightCoordsUtil.getLightCoords(world, be.getBlockPos().above()), yaw,
                    world.getGameTime() + state.partialTicks, dist));
        } catch (RuntimeException e) {
            // 기계 하나의 그림 오류로 보고 있던 사람이 모두 튕기면 안 된다: 이 기계만 이번 프레임을 건너뛴다
            if (FAILED.add(e.getClass().getName() + getClass().getName())) NewYearCountdown.LOGGER.error("[카지노] {} 을(를) 그리지 못했습니다 {}", getClass().getSimpleName(), be.getBlockPos(), e);
            return;
        }
        buffers.flush(collector);
    }

    /** 이미 기록에 남긴 오류 (프레임마다 되풀이해 적지 않는다). */
    private static final java.util.Set<String> FAILED = new java.util.HashSet<>();

    // ------------------------------------------------------------------ 모양

    static void parts(BellModel.Painter p, List<RouletteTable.Part> list) {
        for (RouletteTable.Part part : list) {
            p.setTranslucent(part.translucent());
            p.use(RouletteRenderer.tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
        p.setTranslucent(false);
    }

    /** 설치 홀로그램. */
    static void ghost(GeoBuffers buffers, PoseStack m, int argb, List<RouletteTable.Part> table, List<RouletteTable.Part> head) {
        BellModel.Painter p = new BellModel.Painter(buffers, m, FULL_BRIGHT, argb);
        parts(p, table);
        parts(p, head);
    }

    // ------------------------------------------------------------------ 눈사람

    /** 볼 곳 {x, z} 이 없을 때: 가까이 있는 사람을 보거나 천천히 두리번거린다. */
    static double[] idleLook(Frame f, double snowX, double snowZ) {
        if (f.cam.distanceToSqr(snowX, f.cam.y, snowZ) < 64) return new double[]{f.cam.x, f.cam.z};
        double s = Math.sin(f.time / 90.0) * 0.9;
        return new double[]{snowX + Math.sin(s) * 2, snowZ + Math.cos(s) * 2};
    }

    /** 머리를 look 쪽으로 부드럽게 돌려 그린다. shake = 고개 젓기(라디안), up = 까닥이는 높이. */
    static void snowHead(CasinoTableEntity be, Frame f, GeoBuffers.Part head, double x, double z, double[] look, double shake, double up) {
        float target = (float) Mth.clamp(Math.atan2(look[0] - x, look[1] - z), -1.35, 1.35);
        if (HEAD.size() > 64) HEAD.clear();
        float[] h = HEAD.computeIfAbsent(be.getBlockPos().immutable(), k -> new float[]{target, (float) f.time});
        float dt = (float) Mth.clamp(f.time - h[1], 0, 5);
        h[1] = (float) f.time;
        h[0] += (target - h[0]) * (1 - (float) Math.exp(-dt * 0.35));
        f.m.pushPose();
        f.m.translate(x, BlackjackTable.NECK_Y + Math.sin(f.time / 22.0) * 0.006 + up, z);
        f.m.rotate(Axis.YP.rotation((float) (h[0] + shake)));
        f.m.translate(-x, -BlackjackTable.NECK_Y, -z);
        head.draw(new BellModel.Painter(f.buffers, f.m, f.light, 0));
        f.m.popPose();
    }

    // ------------------------------------------------------------------ 버튼

    /** 펠트에 놓인 버튼 하나 (가운데 (x, z), 글이 yaw 쪽에서 바로 읽힌다). active = 지금 누를 만한 버튼이라 테가 숨 쉰다. */
    void button(Frame f, double x, double y, double z, double yaw, double w, double d, Component t, int color, int ink, boolean hot, boolean off, boolean active) {
        if (off) color = 0xFF4A5560;
        else if (hot) color = BlackjackRenderer.mix(color, 0xFFFFFFFF, 0.28);
        PoseStack m = f.m;
        m.pushPose();
        m.translate(x, y, z);
        m.rotate(Axis.YP.rotation((float) yaw));
        double hw = w / 2, hd = d / 2, up = hot ? 0.004 : 0.008;
        BlackjackRenderer.box(f.solid(), m, -hw, 0.0008, -hd, hw, 0.003, hd, 0xFF120E1E, FULL_BRIGHT);
        BlackjackRenderer.box(f.solid(), m, -hw + 0.006, 0.003, -hd + 0.006, hw - 0.006, 0.003 + up, hd - 0.006, color, FULL_BRIGHT);
        if (active && !off) {
            int a = (int) (95 + 35 * Math.sin(f.time / 4.0));
            BlackjackRenderer.box(f.glow(), m, -hw - 0.006, 0.0014, -hd - 0.006, hw + 0.006, 0.0018, hd + 0.006, a << 24 | 0xFFE9A8, FULL_BRIGHT);
        }
        m.popPose();
        flat(f, t, x, y + 0.0036 + up, z, yaw, 0.0052f, off ? 0xFFB0B8C0 : ink, w - 0.024);
    }

    /** 겨루기 기계(다트·볼링)의 단추 판: 1 − , 2 +, 3 놀이 고르기, 4 참가, 5 시작, 6 칩, 7 규칙. 단추는 {줄, x0, x1} (cx 에서), 줄은 {아래, 위}. */
    void panel(MatchTableEntity be, Frame f, double[][] button, double[][] row, double cx, double z, int hot, Component mode) {
        if (f.dist() > 16) return;
        Minecraft mc = Minecraft.getInstance();
        String key = "casino.newyearcountdown.match.";
        boolean playing = be.playing(), in = mc.player != null && be.seat(mc.player.getUUID()) != null;
        for (int b = 1; b < button.length; b++) {
            double[] q = button[b], r = row[(int) q[0]];
            boolean money = b <= 2;
            boolean off = playing && b != 6 && b != 7 && !(b == 4 && in) || b == 1 && be.stakeLevel == 0 || b == 2 && be.stakeLevel == MatchTableEntity.STAKES.length - 1;
            Component t = switch (b) {
                case 1 -> Component.literal("−");
                case 2 -> Component.literal("+");
                case 3 -> mode;
                case 4 -> Component.translatable(key + (playing && in ? "quit" : in ? "leave" : "join"));
                case 5 -> Component.translatable(key + "start");
                case 6 -> Component.translatable(key + "chips");
                default -> Component.translatable(key + "rules");
            };
            int color = off ? 0xFF3A444F : switch (b) {
                case 3 -> 0xFF7A4FB0;
                case 4 -> playing ? 0xFF8C3A3A : in ? 0xFF5F7488 : 0xFF2F7FB0;
                case 5 -> 0xFF3B9A57;
                case 6, 7 -> 0xFF46586C;
                default -> 0xFFE8C46A;
            };
            if (hot == b && !off) color = BlackjackRenderer.mix(color, 0xFFFFFFFF, 0.28);
            double up = hot == b ? 0.010 : 0.014, x0 = cx + q[1], x1 = cx + q[2];
            BlackjackRenderer.box(f.solid(), f.m(), x0, r[0], z, x1, r[1], z + up, color, off ? f.light() : 0xE000E0);
            if (!playing && b == (in ? 5 : 4)) {
                int a = (int) (95 + 35 * Math.sin(f.time() / 4.0));
                BlackjackRenderer.box(f.glow(), f.m(), x0 - 0.007, r[0] - 0.007, z, x1 + 0.007, r[1] + 0.007, z + 0.002, a << 24 | 0xFFE9A8, FULL_BRIGHT);
            }
            float s = money ? 0.0100f : 0.0085f;
            upright(f, t.copy().withStyle(ChatFormatting.BOLD), (x0 + x1) / 2, (r[0] + r[1]) / 2 + 4 * s, z + up + 0.001, s, off ? 0xFF7F8C99 : money ? 0xFF2A1A10 : 0xFFFFFFFF, 0, x1 - x0 - 0.03);
        }
        Component stake = playing && be.pot() > 0 ? Component.translatable(key + "pot", CasinoChips.format(be.pot())) : be.stake() == 0 || playing ? Component.translatable(key + "free") : Component.translatable(key + "stake", CasinoChips.format(be.stake()));
        double y = (row[0][0] + row[0][1]) / 2, l = button[1][2], g = button[2][1];
        upright(f, stake.copy().withStyle(ChatFormatting.BOLD), cx + (l + g) / 2, y + 0.026, z + 0.0055, 0.0065f, 0xFFFFE9A8, 0, g - l - 0.03);
    }

    // ------------------------------------------------------------------ 글

    /** 판판하게 눕힌 글 (가운데 (x, z), 글 위쪽이 자리의 안쪽). room 보다 길면 줄인다. */
    void flat(Frame f, Component t, double x, double y, double z, double yaw, float scale, int color, double room) {
        flat(f, t, x, y, z, yaw, scale, color, room, 1);
    }

    /** tall: 낮은 눈높이에서 비스듬히 보아도 납작해 보이지 않게 앞뒤로 늘이는 배수 (길바닥 글씨처럼). */
    void flat(Frame f, Component t, double x, double y, double z, double yaw, float scale, int color, double room, float tall) {
        float w = GeoBuffers.width(font, t) * scale;
        if (w > room) scale *= (float) (room / w);
        PoseStack m = f.m;
        m.pushPose();
        m.translate(x, y, z);
        m.rotate(Axis.YP.rotation((float) yaw));
        m.translate(0, 0, -4 * scale);
        m.rotate(Axis.XP.rotationDegrees(90));
        m.scale(scale, scale * tall, scale);
        f.buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, color, false, 0, FULL_BRIGHT);
        m.popPose();
    }

    /** 서 있는 판의 글 한 줄 (y = 글 윗변). align -1 = 왼쪽, 0 = 가운데, 1 = 오른쪽 맞춤. */
    void upright(Frame f, Component t, double x, double y, double z, float scale, int color, int align, double room) {
        float w = GeoBuffers.width(font, t) * scale;
        if (w > room) {
            y -= 4 * scale * (1 - room / w);
            scale *= (float) (room / w);
        }
        PoseStack m = f.m;
        m.pushPose();
        m.translate(x, y, z);
        m.scale(scale, -scale, scale);
        f.buffers.text(m, t, -GeoBuffers.width(font, t) * (align + 1) / 2f, 0, color, false, 0, FULL_BRIGHT);
        m.popPose();
    }

    /** 공중에 떠서 늘 카메라를 보는 글. */
    void label(Frame f, Component t, double x, double y, double z, float scale, int color) {
        label(f, t, x, y, z, scale, color, 0);
    }

    /** align -1 = 그 자리에서 오른쪽으로, 0 = 가운데, 1 = 그 자리까지 왼쪽에서. */
    void label(Frame f, Component t, double x, double y, double z, float scale, int color, int align) {
        PoseStack m = f.m;
        m.pushPose();
        m.translate(x, y, z);
        m.rotate(Axis.YP.rotationDegrees(f.yaw));
        m.rotate(f.camera.orientation);
        m.scale(scale, -scale, scale);
        f.buffers.text(m, t, -GeoBuffers.width(font, t) * (align + 1) / 2f, 0f, color, false, 0x60000000, FULL_BRIGHT);
        m.popPose();
    }

    /** 스스로 빛나는 사각형 하나 (유리와 빛 자국). */
    static void quad(VertexConsumer vc, PoseStack.Pose e, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, int argb) {
        float[] v = {x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3};
        for (int i = 0; i < 12; i += 3) vc.addVertex(e, v[i], v[i + 1], v[i + 2]).setColor(argb).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, 0, 1, 0);
    }
}
