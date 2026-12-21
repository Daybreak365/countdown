package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.FarkleBlockEntity;
import dev.newyear.countdown.casino.FarkleRules;
import dev.newyear.countdown.casino.FarkleTable;
import dev.newyear.countdown.casino.RouletteTable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * 파클 테이블 렌더러: 둥근 테이블(FarkleTable.PARTS)·펠트 그림, 눈사람(자기 차례엔 컵을 흔들고, 아니면 굴러가는 주사위나 차례인 자리를 본다),
 * 주사위(컵에서 쏟아져 튀고 구르다 그 눈으로 멈추고, 고르면 자리 앞 줄로 옮겨 간다), 자리마다 주사위 컵과 판돈, 버튼, 점수판(주사위 그림 점수표),
 * 난간 위 이름·점수, 판 위 이번 차례 점수, 눈사람 위 진행.
 */
public class FarkleRenderer implements BlockEntityRenderer<FarkleBlockEntity, BeState<FarkleBlockEntity>> {
    static final Identifier WHITE = JjanTableRenderer.WHITE;
    static final Identifier FELT = ModReg.id("textures/entity/casino/farkle_felt.png");
    /** 주사위 그림: 가로 눈 1 ~ 6, 세로 색(상아 · 얼음), 한 칸 DIE_PX. */
    static final Identifier DICE = ModReg.id("textures/entity/casino/dice.png");
    static final int DIE_PX = 16, DICE_W = DIE_PX * 6, DICE_H = DIE_PX * 2;
    private static final int FULL_BRIGHT = 0xF000F0;
    /** 버튼 색 (동작 순서: 준비 눈사람전 굴리기 멈추기). */
    private static final int[] BUTTON = {0xFF2F8A55, 0xFF3A6EB2, 0xFF2F8A55, 0xFFD2A33A};
    private static final int[] BUTTON_INK = {0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF2A1A08};
    private static final int DIM = 0xFF9C98AC, LOST = 0xFF7D7884;

    /** 움직이지 않는 부분 (처음 그릴 때 한 번 만든다). */
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(FarkleRenderer::drawStatic));
    private static final GeoBuffers.Part CUP = new GeoBuffers.Part(p -> parts(p, FarkleTable.CUP));
    private static final GeoBuffers.Part SNOW_HEAD = new GeoBuffers.Part(p -> parts(p, FarkleTable.HEAD));

    private final Font font;
    private static final Map<BlockPos, float[]> HEAD = new HashMap<>();

    public FarkleRenderer(BlockEntityRendererProvider.Context ctx) {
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
    public BeState<FarkleBlockEntity> createRenderState() {
        return new BeState<>();
    }

    @Override
    public void extractRenderState(FarkleBlockEntity be, BeState<FarkleBlockEntity> state, float partialTicks, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, camera, breakProgress);
        state.be = be;
        state.partialTicks = partialTicks;
    }

    @Override
    public void submit(BeState<FarkleBlockEntity> state, PoseStack m, SubmitNodeCollector collector, CameraRenderState camera) {
        FarkleBlockEntity be = state.be;
        Level world = be == null ? null : be.getLevel();
        if (world == null) return;
        double time = world.getGameTime() + state.partialTicks;
        double dist = camera.pos.distanceTo(Vec3.atCenterOf(be.getBlockPos()));
        CasinoHud.seen(be.getBlockPos(), dist);
        if (!GeoBuffers.inView(camera, be.getBlockPos())) return;
        GeoBuffers buffers = new GeoBuffers();
        int light = LightCoordsUtil.getLightCoords(world, be.getBlockPos().above());
        float yaw = be.facing().toYRot();

        m.pushPose();
        m.translate(0.5, 0, 0.5);
        m.rotate(Axis.YP.rotationDegrees(-yaw));
        buffers.mesh(STATIC.get(), m, light);
        VertexConsumer felt = buffers.getBuffer(RenderTypes.entityCutout(FELT));
        RouletteRenderer.quadUp(felt, m.last(), (float) FarkleTable.F0, (float) FarkleTable.F0, (float) FarkleTable.F1, (float) FarkleTable.F1,
                (float) FarkleTable.TOP + 0.0005f, 0, 0, 1, 1, 0xFFFFFFFF, light);
        drawSnowman(buffers, m, light, be, time, be.local(camera.pos));
        if (dist < 48) {
            FarkleClient.Hover hover = FarkleClient.hover();
            if (hover != null && !hover.pos().equals(be.getBlockPos())) hover = null;
            drawCups(buffers, m, light, be, time);
            drawStakes(buffers, m, light, be, time);
            drawDice(buffers, m, light, be, time, hover);
            drawButtons(buffers, m, be, time, hover);
            if (hover != null) drawHover(buffers, m, be, hover, time);
        }
        if (dist < 20) {
            drawSign(buffers, m, be);
            drawNames(buffers, m, be);
        }
        if (dist < 16) drawLabels(buffers, m, camera, yaw, be, time);
        m.popPose();
        buffers.flush(collector);
    }

    // ------------------------------------------------------------------ 테이블

    private static void parts(BellModel.Painter p, List<RouletteTable.Part> list) {
        for (RouletteTable.Part part : list) {
            p.use(RouletteRenderer.tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
    }

    static void drawStatic(BellModel.Painter p) {
        parts(p, FarkleTable.PARTS);
    }

    /** 설치 홀로그램: 테이블 조각 전부, 펠트 판, 눈사람 머리. */
    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        BellModel.Painter p = new BellModel.Painter(buffers, m, FULL_BRIGHT, argb);
        drawStatic(p);
        parts(p, FarkleTable.HEAD);
    }

    // ------------------------------------------------------------------ 눈사람

    private static double[] lookTarget(FarkleBlockEntity be, double time, Vec3 cam) {
        if (be.phase == FarkleBlockEntity.ROLLING || be.phase == FarkleBlockEntity.FARKLE || be.inGame() && be.turn == FarkleTable.SNOW) return new double[]{0, 0};
        if (be.inGame() && be.turn >= 0) return FarkleTable.seat(be.turn);
        if (cam.distanceToSqr(FarkleTable.SNOW_X, cam.y, FarkleTable.SNOW_Z) < 64) return new double[]{cam.x, cam.z};
        double s = Math.sin(time / 90.0) * 0.9;
        return new double[]{Math.sin(s) * 2, FarkleTable.SNOW_Z + Math.cos(s) * 2};
    }

    private static void drawSnowman(GeoBuffers buffers, PoseStack m, int light, FarkleBlockEntity be, double time, Vec3 cam) {
        double[] t = lookTarget(be, time, cam);
        float target = (float) Mth.clamp(Math.atan2(t[0] - FarkleTable.SNOW_X, t[1] - FarkleTable.SNOW_Z), -1.35, 1.35);
        if (HEAD.size() > 32) HEAD.clear();
        float[] head = HEAD.computeIfAbsent(be.getBlockPos().immutable(), k -> new float[]{target, (float) time});
        float dt = (float) Mth.clamp(time - head[1], 0, 5);
        head[1] = (float) time;
        head[0] += (target - head[0]) * (1 - (float) Math.exp(-dt * 0.35));
        boolean mine = be.inGame() && be.turn == FarkleTable.SNOW;
        // 파클이면 고개를 젓고, 눈사람이 이기면 까닥인다
        double shake = mine && be.phase == FarkleBlockEntity.FARKLE ? Math.sin(time * 0.9) * 0.3 : 0;
        double nod = be.phase == FarkleBlockEntity.RESULT && be.seats[FarkleTable.SNOW].won > be.stake ? Math.abs(Math.sin(time * 0.35)) * 0.03 : 0;
        BellModel.Painter p = new BellModel.Painter(buffers, m, light, 0);
        m.pushPose();
        m.translate(FarkleTable.SNOW_X, FarkleTable.NECK_Y + Math.sin(time / 22.0) * 0.006 + nod, FarkleTable.SNOW_Z);
        m.rotate(Axis.YP.rotation((float) (head[0] + shake)));
        m.translate(-FarkleTable.SNOW_X, -FarkleTable.NECK_Y, -FarkleTable.SNOW_Z);
        SNOW_HEAD.draw(p);
        m.popPose();

        // 팔: 오른팔(−X)은 자기 차례에 컵을 잡아 흔들고 던지고, 왼팔은 주사위를 고른다
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        double sy = FarkleTable.SHOULDER_Y, sz = FarkleTable.SNOW_Z + 0.02;
        double[] left = {0.72, -0.5, 0.48}, right = {-0.72, -0.5, 0.48};
        if (mine) {
            double e = time - be.rollAt;
            if (be.phase == FarkleBlockEntity.WAIT || be.phase == FarkleBlockEntity.ROLLING) {
                double[] c = cupPose(be, FarkleTable.SNOW, time);
                double[] toCup = BlackjackRenderer.dir(-FarkleTable.SHOULDER_X, sy, sz, c[0], c[1] + 0.12, c[2]);
                double back = be.phase == FarkleBlockEntity.ROLLING ? Mth.clamp((e - FarkleBlockEntity.SHAKE - 8) / 8, 0, 1) : 0;
                right = BlackjackRenderer.lerp3(toCup, right, back);
            } else if (be.phase == FarkleBlockEntity.CHOOSE) {
                left = BlackjackRenderer.dir(FarkleTable.SHOULDER_X, sy, sz, 0.1 * Math.sin(time * 0.25), FarkleTable.TOP + 0.05, -0.5);
            }
        }
        BlackjackRenderer.arm(vc, m, FarkleTable.SHOULDER_X, sy, sz, left, light);
        BlackjackRenderer.arm(vc, m, -FarkleTable.SHOULDER_X, sy, sz, right, light);
    }

    // ------------------------------------------------------------------ 컵·판돈

    /** 자리 s 의 컵 {x, y, z, 안쪽으로 기운 각}: 던질 때 들어 흔들고 가운데로 쏟는다. */
    private static double[] cupPose(FarkleBlockEntity be, int s, double time) {
        double[] c = FarkleTable.cup(s);
        double x = c[0], y = FarkleTable.TOP + 0.001, z = c[1], tilt = 0;
        double e = time - be.rollAt;
        if (be.inGame() && be.turn == s && be.phase == FarkleBlockEntity.ROLLING && e < FarkleBlockEntity.SHAKE + 14) {
            double lift = Mth.clamp(e / 2.5, 0, 1), pour = Mth.clamp((e - FarkleBlockEntity.SHAKE + 2.5) / 3.5, 0, 1), back = Mth.clamp((e - FarkleBlockEntity.SHAKE - 6) / 7, 0, 1);
            lift = lift * (1 - back);
            pour = BlackjackRenderer.ease(pour) * (1 - back * back * (3 - 2 * back));
            double wobble = e < FarkleBlockEntity.SHAKE - 1 ? Math.sin(e * 2.6) * lift : 0;
            double[] in = FarkleTable.seatPoint(s, FarkleTable.CUP_ALONG * (1 - 0.35 * pour), FarkleTable.CUP_OUT - 0.14 * pour);
            x = in[0];
            z = in[1];
            y += 0.1 * lift + 0.025 * wobble + 0.03 * pour;
            tilt = pour * 1.95 + 0.16 * wobble;
        }
        return new double[]{x, y, z, tilt};
    }

    private static void drawCups(GeoBuffers buffers, PoseStack m, int light, FarkleBlockEntity be, double time) {
        BellModel.Painter p = new BellModel.Painter(buffers, m, light, 0);
        for (int s = 0; s < FarkleTable.ALL; s++) {
            if (s == FarkleTable.SNOW ? be.inGame() && !be.solo : be.inGame() && !be.seats[s].playing) continue;
            double[] c = cupPose(be, s, time);
            m.pushPose();
            m.translate(c[0], c[1], c[2]);
            m.rotate(Axis.YP.rotation((float) FarkleTable.yaw(s)));
            if (c[3] != 0) {
                m.translate(0, FarkleTable.CUP_H / 2, 0);
                m.rotate(Axis.XP.rotation((float) -c[3]));
                m.translate(0, -FarkleTable.CUP_H / 2, 0);
            }
            CUP.draw(p);
            m.popPose();
        }
    }

    private static int[] order(long value) {
        return RouletteRenderer.stackOrder(CasinoChips.breakdown(value), 14);
    }

    /** 판돈: 자리마다 왼쪽에 쌓여 있다가, 결과가 나면 이긴 사람에게 모인다 (눈사람전에서 지면 칩 받침으로). */
    private static void drawStakes(GeoBuffers buffers, PoseStack m, int light, FarkleBlockEntity be, double time) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        boolean result = be.phase == FarkleBlockEntity.RESULT;
        double since = result ? time - (be.phaseEnd - FarkleBlockEntity.RESULT_TICKS) : 0;
        double u = BlackjackRenderer.ease((since - 12) / 18);
        int winner = -1;
        if (result) for (int s = 0; s < FarkleTable.ALL; s++) if (be.seats[s].won > be.seats[s].paid && winner < 0) winner = s;
        for (int s = 0; s < FarkleTable.ALL; s++) {
            FarkleBlockEntity.Seat seat = be.seats[s];
            if (seat.paid <= 0) continue;
            double[] at = FarkleTable.stake(s);
            if (winner >= 0 && s != winner) {
                double[] to = FarkleTable.stake(winner);
                at = new double[]{at[0] + (to[0] - at[0]) * u, at[1] + (to[1] - at[1]) * u};
                if (u >= 1) continue;
            }
            int[] o = order(winner == s && u >= 1 ? seat.won : seat.paid);
            double drop = time - seat.paidAt;
            double[] lift = null;
            if (drop >= 0 && drop < 6 && o.length > 0) {
                lift = new double[o.length];
                lift[o.length - 1] = Math.pow(1 - drop / 6.0, 2) * 0.25;
            }
            int owner = s == FarkleTable.SNOW ? 0xFFBFE6FF : 0xFF000000 | RouletteRenderer.ownerColor(seat.player);
            BlackjackRenderer.stack(vc, m, at[0], at[1], o, lift, owner, light, 255);
        }
    }

    // ------------------------------------------------------------------ 주사위

    /** 눈 f 가 위(+Y)로 오는 회전. 그림의 배치: +Y 1, −Y 6, +Z 2, −Z 5, +X 3, −X 4 (마주 보는 눈의 합은 7). */
    private static final Quaternionf[] FACE_UP = {null, new Quaternionf(), new Quaternionf().rotateX(Mth.HALF_PI * -1), new Quaternionf().rotateZ(Mth.HALF_PI),
            new Quaternionf().rotateZ(-Mth.HALF_PI), new Quaternionf().rotateX(Mth.HALF_PI), new Quaternionf().rotateX(Mth.PI)};
    /** 면마다 {눈, 법선, 가로축} (세로축 = 법선 × 가로축). */
    private static final float[][] SIDES = {{1, 0, 1, 0, 1, 0, 0}, {6, 0, -1, 0, 1, 0, 0}, {2, 0, 0, 1, 1, 0, 0}, {5, 0, 0, -1, -1, 0, 0}, {3, 1, 0, 0, 0, 0, -1}, {4, -1, 0, 0, 0, 0, 1}};

    /** 가운데 (x, y, z) 에 q 만큼 돈 주사위 한 개. row = 0 상아, 1 얼음. */
    private static void die(VertexConsumer vc, PoseStack m, double x, double y, double z, Quaternionf q, int row, int argb, float size, int light) {
        m.pushPose();
        m.translate(x, y, z);
        m.rotate(q);
        PoseStack.Pose e = m.last();
        float h = size / 2;
        for (float[] s : SIDES) {
            float nx = s[1], ny = s[2], nz = s[3], ux = s[4], uy = s[5], uz = s[6];
            float vx = ny * uz - nz * uy, vy = nz * ux - nx * uz, vz = nx * uy - ny * ux;
            float u0 = (s[0] - 1) / 6f, u1 = s[0] / 6f, v0 = row / 2f, v1 = (row + 1) / 2f;
            corner(vc, e, h * (nx - ux - vx), h * (ny - uy - vy), h * (nz - uz - vz), u0, v1, argb, light, nx, ny, nz);
            corner(vc, e, h * (nx + ux - vx), h * (ny + uy - vy), h * (nz + uz - vz), u1, v1, argb, light, nx, ny, nz);
            corner(vc, e, h * (nx + ux + vx), h * (ny + uy + vy), h * (nz + uz + vz), u1, v0, argb, light, nx, ny, nz);
            corner(vc, e, h * (nx - ux + vx), h * (ny - uy + vy), h * (nz - uz + vz), u0, v0, argb, light, nx, ny, nz);
        }
        m.popPose();
    }

    private static void corner(VertexConsumer vc, PoseStack.Pose e, float x, float y, float z, float u, float v, int argb, int light, float nx, float ny, float nz) {
        vc.addVertex(e, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, nx, ny, nz);
    }

    /** 던질 때 주사위가 나오는 컵 입 {x, z}. */
    private static double[] mouth(int seat) {
        return FarkleTable.seatPoint(seat, FarkleTable.CUP_ALONG * 0.6, -0.16);
    }

    /** 멈춘 주사위가 보는 쪽: 굴러온 방향에서 조금 틀어진다. */
    private static double restYaw(int seat, double[] spot) {
        double[] c = mouth(seat);
        return Math.atan2(spot[0] - c[0], spot[1] - c[1]) + spot[2] * 0.45;
    }

    /** 튀는 높이: 떨어지고, 두 번 튀고, 구른다. */
    private static double hop(double u) {
        if (u < 0.28) return 0.17 * (1 - sq(u / 0.28));
        if (u < 0.56) return 0.075 * 4 * ((u - 0.28) / 0.28) * (1 - (u - 0.28) / 0.28);
        if (u < 0.76) return 0.028 * 4 * ((u - 0.56) / 0.2) * (1 - (u - 0.56) / 0.2);
        return 0;
    }

    private static double sq(double v) {
        return v * v;
    }

    private static double smooth(double u) {
        u = Mth.clamp(u, 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** 돈 주사위의 가장 낮은 모서리가 바닥에 닿는 가운데 높이. */
    private static double rest(Quaternionf q, double size) {
        Vector3f a = q.transform(new Vector3f(1, 0, 0)), b = q.transform(new Vector3f(0, 1, 0)), c = q.transform(new Vector3f(0, 0, 1));
        return size / 2 * (Math.abs(a.y) + Math.abs(b.y) + Math.abs(c.y));
    }

    private static void drawDice(GeoBuffers buffers, PoseStack m, int light, FarkleBlockEntity be, double time, FarkleClient.Hover hover) {
        if (!be.inGame() || be.turn < 0 || be.rolls == 0 || be.phase == FarkleBlockEntity.WAIT) return;
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(DICE));
        VertexConsumer flat = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        int row = be.turn == FarkleTable.SNOW ? 1 : 0;
        boolean mine = FarkleClient.isMine(be, be.turn), choosing = be.phase == FarkleBlockEntity.CHOOSE;
        int usable = be.usable();
        boolean valid = be.pickedScore() > 0;
        float pulse = (float) (0.5 + 0.5 * Math.sin(time / 4.0));
        double size = FarkleTable.DIE, e = time - be.rollAt - FarkleBlockEntity.SHAKE;
        double[] cup = FarkleTable.cup(be.turn);
        // 차례가 끝나면 주사위가 컵으로 돌아간다
        double back = be.phase == FarkleBlockEntity.FARKLE || be.phase == FarkleBlockEntity.BANKED ? smooth((time - be.phaseEnd + 9) / 8) : 0;
        if (be.phase == FarkleBlockEntity.RESULT) return;
        for (int i = 0, rank = 0; i < FarkleRules.DICE; i++) {
            boolean thrown = (be.rolled >> i & 1) != 0;
            int k = rank;
            if (thrown) rank++;
            double[] spot = be.spot(i);
            double x, y, z;
            Quaternionf q;
            int tint = 0xFFFFFFFF;
            double shadow = 1;
            if (be.phase == FarkleBlockEntity.ROLLING && thrown) {
                double lag = k * 0.45, u = (e - lag) / (FarkleBlockEntity.FLY - 3.2);
                if (u < 0) {
                    // 흔드는 동안: 앞서 놓여 있던 주사위는 컵으로 모인다
                    double[] from = be.before[i];
                    double g = (time - be.rollAt) / 4.0;
                    if (from == null || g >= 1) continue;
                    double s = smooth(g);
                    q = new Quaternionf().rotateY((float) (g * 2)).mul(FACE_UP[1 + (be.face[i] + 2) % 6]);
                    die(vc, m, from[0] + (cup[0] - from[0]) * s, FarkleTable.TOP + size / 2 + 0.22 * s, from[1] + (cup[1] - from[1]) * s, q, row, 0xFFFFFFFF, (float) (size * (1 - 0.4 * s)), light);
                    continue;
                }
                u = Math.min(1, u);
                double[] c = mouth(be.turn);
                double dx = spot[0] - c[0], dz = spot[1] - c[1], d = Math.max(1e-6, Math.hypot(dx, dz));
                double gone = 1 - sq(1 - u), left = d * (1 - gone);
                // 남은 거리만큼 네모난 몸이 굴러야 한다: 한 면(90°)에 한 변씩, 면이 바닥에 닿을 때마다 잠깐 머문다
                double turns = left / size, whole = Math.floor(turns), tip = (whole + smooth(turns - whole)) * Math.PI / 2;
                double tumble = u < 0.6 ? sq(1 - u / 0.6) * (k % 2 == 0 ? 2.6 : -2.2) : 0;
                double spin = sq(1 - u) * (k % 3 - 1) * 1.4;
                q = new Quaternionf().rotateAxis((float) -tip, (float) (dz / d), 0, (float) (-dx / d)).rotateAxis((float) tumble, (float) (dx / d), 0, (float) (dz / d))
                        .rotateY((float) (restYaw(be.turn, spot) + spin)).mul(FACE_UP[be.face[i]]);
                double hop = hop(u);
                x = c[0] + dx * gone;
                z = c[1] + dz * gone;
                y = FarkleTable.TOP + rest(q, size) + hop;
                shadow = 1 - Math.min(0.8, hop * 5);
            } else {
                boolean kept = be.state[i] != FarkleBlockEntity.FREE;
                if (!kept && spot == null) continue;
                double[] row0 = kept ? FarkleTable.keptPos(be.turn, be.kept.indexOf(i)) : null;
                double rowYaw = FarkleTable.yaw(be.turn), spotYaw = spot == null ? rowYaw : restYaw(be.turn, spot);
                double move = Mth.clamp((time - be.movedAt[i]) / 4.5, 0, 1), s = smooth(move);
                double[] a = kept ? spot == null ? row0 : spot : FarkleTable.keptPos(be.turn, be.kept.size()), b = kept ? row0 : spot;
                double ya = kept ? spotYaw : rowYaw, yb = kept ? rowYaw : spotYaw;
                x = a[0] + (b[0] - a[0]) * s;
                z = a[1] + (b[1] - a[1]) * s;
                double lift = Math.sin(Math.PI * move) * 0.09;
                boolean hot = hover != null && hover.zone() == FarkleBlockEntity.DIE && hover.a() == i && mine;
                if (hot && move >= 1 && (kept || (usable >> i & 1) != 0)) lift += 0.014;
                q = new Quaternionf().rotateY((float) (ya + Mth.wrapDegrees((yb - ya) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * s)).mul(FACE_UP[be.face[i]]);
                y = FarkleTable.TOP + size / 2 + lift + 0.0006;
                if (be.phase == FarkleBlockEntity.FARKLE) tint = LOST;
                else if (choosing && !kept && (usable >> i & 1) == 0) tint = DIM;
                if (choosing && move >= 1) {
                    // 고를 수 있는 주사위는 옅은 금 테, 이번에 고른 주사위는 또렷한 테 (점수가 안 되는 조합이면 붉게)
                    if (be.state[i] == FarkleBlockEntity.PICKED) frame(flat, m, x, z, rowYaw, size, 0xE0000000 | (valid ? 0xFFD54F : 0xFF5A5A));
                    else if (!kept && (usable >> i & 1) != 0 && mine) frame(flat, m, x, z, spotYaw, size, (int) (70 + 90 * pulse) << 24 | 0xFFE9A8);
                }
            }
            float sz = (float) size;
            if (back > 0) {
                x += (cup[0] - x) * back;
                z += (cup[1] - z) * back;
                y += Math.sin(Math.PI * Math.min(1, back * 0.75)) * 0.24;
                sz *= (float) (1 - 0.45 * back);
                shadow *= 1 - back;
                if (back >= 1) continue;
            }
            if (shadow > 0.05) BlackjackRenderer.box(flat, m, x - size * 0.56, FarkleTable.TOP + 0.0009, z - size * 0.56, x + size * 0.56, FarkleTable.TOP + 0.0011, z + size * 0.56,
                    (int) (70 * shadow) << 24, light);
            die(vc, m, x, y, z, q, row, tint, sz, light);
        }
    }

    /** 주사위 둘레의 네모 테 (펠트 위). */
    private static void frame(VertexConsumer vc, PoseStack m, double x, double z, double yaw, double size, int argb) {
        m.pushPose();
        m.translate(x, FarkleTable.TOP + 0.0014, z);
        m.rotate(Axis.YP.rotation((float) yaw));
        double a = size / 2 + 0.004, b = a + 0.009;
        BlackjackRenderer.box(vc, m, -b, 0, -b, b, 0.001, -a, argb, FULL_BRIGHT);
        BlackjackRenderer.box(vc, m, -b, 0, a, b, 0.001, b, argb, FULL_BRIGHT);
        BlackjackRenderer.box(vc, m, -b, 0, -a, -a, 0.001, a, argb, FULL_BRIGHT);
        BlackjackRenderer.box(vc, m, a, 0, -a, b, 0.001, a, argb, FULL_BRIGHT);
        m.popPose();
    }

    // ------------------------------------------------------------------ 버튼·강조

    static Component buttonText(FarkleBlockEntity be, int s, int action) {
        String k = "casino.newyearcountdown.farkle.btn.";
        return switch (action) {
            case FarkleBlockEntity.READY -> Component.translatable(be.seats[s].ready ? k + "done" : be.seats[s].paid > 0 ? k + "ready" : k + "again", CasinoChips.format(be.stake));
            case FarkleBlockEntity.SOLO -> Component.translatable(be.seats[s].paid > 0 ? k + "solo" : k + "solo_again");
            case FarkleBlockEntity.ROLL -> Component.translatable(k + "roll", be.nextDice());
            default -> Component.translatable(k + "bank", CasinoChips.format(be.turnPts + be.pickedScore()));
        };
    }

    private void drawButtons(GeoBuffers buffers, PoseStack m, FarkleBlockEntity be, double time, FarkleClient.Hover hover) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        VertexConsumer glow = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        float pulse = (float) (0.5 + 0.5 * Math.sin(time / 4.0));
        for (int s = 0; s < FarkleTable.SEATS; s++) {
            int[] b = be.buttons(s);
            boolean mine = FarkleClient.isMine(be, s);
            for (int k = 0; k < b.length; k++) {
                double[] c = FarkleTable.buttonPos(s, k, b.length);
                boolean hot = hover != null && hover.zone() == FarkleBlockEntity.BUTTON && hover.a() == s && hover.b() == b[k];
                boolean off = b[k] == FarkleBlockEntity.READY && be.seats[s].ready || be.phase == FarkleBlockEntity.CHOOSE && be.pickedScore() == 0;
                int color = off ? 0xFF4A5560 : BUTTON[b[k]];
                if (!mine) color = BlackjackRenderer.mix(color, 0xFF404448, 0.35);
                if (hot && !off) color = BlackjackRenderer.mix(color, 0xFFFFFFFF, 0.28);
                m.pushPose();
                m.translate(c[0], FarkleTable.TOP, c[1]);
                m.rotate(Axis.YP.rotation((float) FarkleTable.yaw(s)));
                double hw = FarkleTable.BTN_W / 2, hd = FarkleTable.BTN_D / 2, up = hot ? 0.004 : 0.008;
                BlackjackRenderer.box(vc, m, -hw, 0.0008, -hd, hw, 0.003, hd, 0xFF120E1E, FULL_BRIGHT);
                BlackjackRenderer.box(vc, m, -hw + 0.006, 0.003, -hd + 0.006, hw - 0.006, 0.003 + up, hd - 0.006, color, FULL_BRIGHT);
                if (mine && !off) {
                    BlackjackRenderer.box(glow, m, -hw - 0.006, 0.0014, -hd - 0.006, hw + 0.006, 0.0018, hd + 0.006, (int) (60 + 70 * pulse) << 24 | 0xFFE9A8, FULL_BRIGHT);
                }
                Component t = buttonText(be, s, b[k]);
                float scale = 0.0052f, w = GeoBuffers.width(font, t) * scale;
                if (w > FarkleTable.BTN_W - 0.024) scale *= (float) ((FarkleTable.BTN_W - 0.024) / w);
                m.translate(0, 0.0036 + up, -4 * scale);
                m.rotate(Axis.XP.rotationDegrees(90));
                m.scale(scale, scale, scale);
                buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, off ? 0xFFB0B8C0 : BUTTON_INK[b[k]], false, 0, FULL_BRIGHT);
                m.popPose();
            }
        }
    }

    private static void drawHover(GeoBuffers buffers, PoseStack m, FarkleBlockEntity be, FarkleClient.Hover h, double time) {
        VertexConsumer glow = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        int a = (int) (90 + 80 * (0.5 + 0.5 * Math.sin(time / 3.0)));
        switch (h.zone()) {
            case FarkleBlockEntity.SEAT -> {
                if (be.inGame()) return;
                boolean mine = FarkleClient.isMine(be, h.a());
                boolean ok = mine || !be.seats[h.a()].taken() && FarkleClient.mySeat(be) < 0;
                double[] c = FarkleTable.seat(h.a());
                if (!mine) BlackjackRenderer.ringGlow(glow, m, c[0], c[1], 0.15, (a << 24) | (ok ? 0xFFE9A8 : 0xFF6A6A));
            }
            case FarkleBlockEntity.CUP -> {
                if (h.a() != be.deciding() || !FarkleClient.isMine(be, h.a())) return;
                double[] c = FarkleTable.cup(h.a());
                BlackjackRenderer.ringGlow(glow, m, c[0], c[1], FarkleTable.CUP_R + 0.02, (a << 24) | 0xFFE9A8);
            }
            case FarkleBlockEntity.TRAY -> {
                if (be.phase == FarkleBlockEntity.WAIT && FarkleClient.isMine(be, be.turn)) BlackjackRenderer.ringGlow(glow, m, 0, 0, FarkleTable.TRAY_R - 0.03, (a << 24) | 0xFFE9A8);
            }
            case FarkleBlockEntity.RACK -> BlackjackRenderer.box(glow, m, FarkleTable.RACK_X0 - 0.01, FarkleTable.TOP + FarkleTable.RACK_H + 0.001, FarkleTable.RACK_Z0 - 0.01,
                    FarkleTable.RACK_X1 + 0.01, FarkleTable.TOP + FarkleTable.RACK_H + 0.004, FarkleTable.RACK_Z1 + 0.01, (a / 2 << 24) | 0xFFE9A8, FULL_BRIGHT);
            case FarkleBlockEntity.SIGN -> {
                double y = FarkleTable.SIGN_Y1 - 0.175;
                if (!be.inGame()) BlackjackRenderer.box(glow, m, FarkleTable.SIGN_X0 + 0.05, y, FarkleTable.SIGN_Z + 0.0006, FarkleTable.SIGN_X1 - 0.05, y + 0.07, FarkleTable.SIGN_Z + 0.0012,
                        (a / 2 << 24) | 0xFFE9A8, FULL_BRIGHT);
            }
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ 글

    private static final int[][] SIGN_ROWS = {{1}, {5}, {1, 1, 1}, {4, 4, 4}, {4, 4, 4, 4}, {1, 2, 3, 4, 5, 6}, {2, 2, 3, 3, 6, 6}};

    /** 점수판: 제목, 목표 점수(누르면 바뀐다), 주사위 그림으로 그린 점수표. */
    private void drawSign(GeoBuffers buffers, PoseStack m, FarkleBlockEntity be) {
        double x0 = FarkleTable.SIGN_X0 + 0.05, x1 = FarkleTable.SIGN_X1 - 0.05, z = FarkleTable.SIGN_Z + 0.0018, y = FarkleTable.SIGN_Y1 - 0.04;
        sign(buffers, m, Component.translatable("casino.newyearcountdown.farkle.sign.title").withStyle(ChatFormatting.BOLD), (x0 + x1) / 2, y, z, 0.0075f, 0xFFE8C46A, 0, 0.7);
        y -= 0.08;
        sign(buffers, m, Component.translatable("casino.newyearcountdown.farkle.sign.target", CasinoChips.format(be.targetScore())), (x0 + x1) / 2, y, z, 0.0068f, 0xFFFFFFFF, 0, 0.72);
        y -= 0.08;
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(DICE));
        double s = 0.07;
        for (int r = 0; r < SIGN_ROWS.length; r++) {
            for (int k = 0; k < SIGN_ROWS[r].length; k++) {
                int f = SIGN_ROWS[r][k];
                float xa = (float) (x0 + k * (s + 0.006)), xb = (float) (xa + s), ya = (float) (y - s), yb = (float) y, u0 = (f - 1) / 6f, u1 = f / 6f;
                PoseStack.Pose e = m.last();
                corner(vc, e, xa, ya, (float) z, u0, 0.5f, 0xFFFFFFFF, FULL_BRIGHT, 0, 0, 1);
                corner(vc, e, xb, ya, (float) z, u1, 0.5f, 0xFFFFFFFF, FULL_BRIGHT, 0, 0, 1);
                corner(vc, e, xb, yb, (float) z, u1, 0, 0xFFFFFFFF, FULL_BRIGHT, 0, 0, 1);
                corner(vc, e, xa, yb, (float) z, u0, 0, 0xFFFFFFFF, FULL_BRIGHT, 0, 0, 1);
            }
            double room = x1 - x0 - SIGN_ROWS[r].length * (s + 0.006) - 0.01;
            sign(buffers, m, Component.translatable("casino.newyearcountdown.farkle.sign.row." + (r + 1)), x1, y - s / 2 + 0.027, z, 0.0068f, 0xFFFFE9A8, 1, room);
            y -= 0.092;
        }
    }

    /** 점수판 글 한 줄. align 0 = 가운데, 1 = 오른쪽 맞춤. y 는 글 윗변. */
    private void sign(GeoBuffers buffers, PoseStack m, Component t, double x, double y, double z, float scale, int color, int align, double room) {
        float w = GeoBuffers.width(font, t) * scale;
        if (w > room) {
            y -= 4 * scale * (1 - room / w);
            scale *= (float) (room / w);
        }
        m.pushPose();
        m.translate(x, y, z);
        m.scale(scale, -scale, scale);
        buffers.text(m, t, -GeoBuffers.width(font, t) * (align == 0 ? 0.5f : 1f), 0, color, false, 0, FULL_BRIGHT);
        m.popPose();
    }

    /** 난간 위: 자리마다 이름과 점수 (차례면 금색). */
    private void drawNames(GeoBuffers buffers, PoseStack m, FarkleBlockEntity be) {
        for (int s = 0; s < FarkleTable.SEATS; s++) {
            FarkleBlockEntity.Seat seat = be.seats[s];
            Component t = seat.taken() ? Component.literal(seat.name) : Component.translatable("casino.newyearcountdown.farkle.seat");
            boolean out = be.inGame() && seat.taken() && !seat.playing;
            int color = !seat.taken() || out ? 0x90D9C9A8 : s == be.turn && be.inGame() ? 0xFFFFD54F : 0xFF000000 | RouletteRenderer.ownerColor(seat.player);
            rail(buffers, m, s, t, 0.475, 0.0042f, color);
            if (be.inGame() && seat.taken()) {
                rail(buffers, m, s, out ? Component.translatable("casino.newyearcountdown.farkle.out") : Component.literal(CasinoChips.format(seat.total)), 0.395, 0.0052f, out ? 0x90D9C9A8 : 0xFFE8C46A);
            } else if (seat.paid > 0) {
                rail(buffers, m, s, Component.translatable("casino.newyearcountdown.farkle.stake", CasinoChips.format(seat.paid)), 0.4, 0.0036f, 0xFFE8C46A);
            }
        }
    }

    private void rail(GeoBuffers buffers, PoseStack m, int s, Component t, double out, float scale, int color) {
        double[] p = FarkleTable.seatPoint(s, 0, out);
        float w = GeoBuffers.width(font, t) * scale;
        if (w > 0.6) scale *= (float) (0.6 / w);
        m.pushPose();
        m.translate(p[0], FarkleTable.RAIL_TOP + 0.0015, p[1]);
        m.rotate(Axis.YP.rotation((float) FarkleTable.yaw(s)));
        m.translate(0, 0, -4 * scale);
        m.rotate(Axis.XP.rotationDegrees(90));
        m.scale(scale, scale, scale);
        buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, color, false, 0, FULL_BRIGHT);
        m.popPose();
    }

    private void drawLabels(GeoBuffers buffers, PoseStack m, CameraRenderState camera, float yaw, FarkleBlockEntity be, double time) {
        long now = (long) time;
        int me = FarkleClient.mySeat(be);
        if (be.inGame()) {
            // 판 위: 이번 차례에 모은 점수
            Component t = FarkleClient.turnText(be);
            if (t != null) {
                boolean bust = be.phase == FarkleBlockEntity.FARKLE;
                double pop = bust || be.phase == FarkleBlockEntity.BANKED ? 1 + 0.5 * Math.pow(1 - Mth.clamp((time - be.seats[be.turn].gainAt) / 6, 0, 1), 2) : 1;
                int color = bust ? 0xFFFF7A6E : be.phase == FarkleBlockEntity.BANKED ? 0xFF8FE89A : be.hot && be.phase == FarkleBlockEntity.ROLLING ? 0xFFFFA94F : 0xFFFFE9A8;
                label(buffers, m, camera, yaw, t, 0, FarkleTable.TOP + 0.38, -0.1, (float) (0.0125 * pop), color, 0x60000000);
            }
            for (int s = 0; s < FarkleTable.ALL; s++) {
                FarkleBlockEntity.Seat seat = be.seats[s];
                if (s == me || !seat.playing) continue;
                double[] p = FarkleTable.seatPoint(s, 0, s == FarkleTable.SNOW ? 0.05 : 0.4);
                double y = FarkleTable.TOP + (s == FarkleTable.SNOW ? 0.3 : 0.32);
                if (be.phase == FarkleBlockEntity.RESULT && seat.won >= 0) {
                    long net = seat.won - seat.paid;
                    label(buffers, m, camera, yaw, Component.literal((net > 0 ? "+" : net < 0 ? "−" : "±") + CasinoChips.format(Math.abs(net))), p[0], y + 0.12, p[1], 0.011f,
                            net > 0 ? 0xFFFFD54F : net < 0 ? 0xFFFF8A80 : 0xFFFFFFFF, 0x60000000);
                }
                label(buffers, m, camera, yaw, Component.literal(CasinoChips.format(seat.total)), p[0], y, p[1], 0.0105f, s == be.turn ? 0xFFFFD54F : 0xFFFFFFFF, 0x60000000);
            }
        }
        Component line = FarkleClient.status(be, now);
        int color = be.phase == FarkleBlockEntity.RESULT ? 0xFFFFD54F : be.deciding() >= 0 || be.phase == FarkleBlockEntity.OPEN ? 0xFFFFE9A8 : 0xFFFFFFFF;
        label(buffers, m, camera, yaw, line, FarkleTable.SNOW_X, FarkleTable.HAT_TOP + 0.22, FarkleTable.SNOW_Z, be.phase == FarkleBlockEntity.RESULT ? 0.018f : 0.015f, color, 0x60000000);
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
