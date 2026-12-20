package dev.newyear.countdown.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.newyear.countdown.gacha.YutBoardBlock;
import dev.newyear.countdown.gacha.YutBoardBlockEntity;
import dev.newyear.countdown.gacha.YutRules;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * 윷판 위의 말과 윷가락. 말판은 블록 모델(yut_board)이 그리고, 여기서는 움직이는 것들만 그린다.
 * 던지기: 던지는 자리 위로 가락 4개가 포물선으로 날며 회전하다가 앞/뒷면(평평한 밝은 면/둥근 어두운 면)이 정해져 내려앉고, 결과를 크게 띄운다.
 * 안내: 차례인 편의 대기 자리를 은은하게 밝히고, 조준점이 가리키는 곳(YutClient.hover)을 고리로 강조한다.
 * 말을 가리키면 그 말이 갈 칸을 옅게 미리 보여 주고, 고른 말의 갈 칸에는 이름과 잡기·업기·골인을 띄운다.
 */
public class YutBoardRenderer implements BlockEntityRenderer<YutBoardBlockEntity, BeState<YutBoardBlockEntity>> {
    private static final Identifier T_FLAT = mc("birch_planks");
    private static final Identifier T_ROUND = mc("dark_oak_planks");
    private static final Identifier T_RED = mc("red_concrete");
    private static final Identifier T_BLUE = mc("blue_concrete");
    private static final Identifier T_WHITE = mc("white_concrete");
    private static final Identifier T_GOLD = mc("gold_block");
    private static final int WHITE = 0xFFFFFFFF;
    private static final int FULL = 0xF000F0;
    private static final float TOP = 2f / 16f;
    private static final double REACH = 4;

    public YutBoardRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    private static Identifier mc(String n) {
        return Identifier.withDefaultNamespace("textures/block/" + n + ".png");
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public BeState<YutBoardBlockEntity> createRenderState() {
        return new BeState<>();
    }

    @Override
    public void extractRenderState(YutBoardBlockEntity be, BeState<YutBoardBlockEntity> state, float partialTicks, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, camera, breakProgress);
        state.be = be;
        state.partialTicks = partialTicks;
    }

    @Override
    public void submit(BeState<YutBoardBlockEntity> state, PoseStack m, SubmitNodeCollector collector, CameraRenderState camera) {
        GeoBuffers buffers = new GeoBuffers();
        render(state.be, state.partialTicks, m, buffers, camera, state.lightCoords);
        buffers.flush(collector);
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0f, 1f);
        return x * x * (3f - 2f * x);
    }

    private void render(YutBoardBlockEntity be, float tickDelta, PoseStack m, GeoBuffers providers, CameraRenderState camera, int light) {
        Level world = be.getLevel();
        if (world == null || !GeoBuffers.inView(camera, be.getBlockPos(), REACH)) return;
        float time = world.getGameTime() + tickDelta;
        long now = world.getGameTime();

        m.pushPose();
        m.translate(0.5, 0, 0.5);
        m.rotate(Axis.YP.rotationDegrees(-be.getBlockState().getValue(YutBoardBlock.FACING).toYRot()));
        BellModel.Painter p = new BellModel.Painter(providers, m, light, 0);
        float pulse = 0.5f + 0.5f * Mth.sin(time * 0.3f);

        // 조준점이 이 판을 가리키면 그곳을 누를 때 일어날 일 (YutClient)
        YutClient.Hover hov = YutClient.hover();
        YutRules.Pick hp = hov != null && hov.pos().equals(be.getBlockPos()) ? hov.pick() : null;

        // ---- 차례인 편의 대기 자리 아래 은은한 판 ----
        if (be.winner < 0) {
            float sx = (YutRules.sideX(be.turn) - 0.5f) * B;
            int a = (int) (55 + 45 * pulse);
            p.lightOverride = FULL;
            p.setTranslucent(true);
            p.use(T_WHITE, (a << 24) | (be.turn == 0 ? 0xFF4A3A : 0x4A8AFF));
            p.box(sx - 0.17f, TOP + 0.002f, (0.03f - 0.5f) * B, sx + 0.17f, TOP + 0.006f, (0.47f - 0.5f) * B);
            p.setTranslucent(false);
            p.lightOverride = -1;
        }

        // ---- 말 ----
        int selPos = be.selected == YutRules.SEL_NONE ? Integer.MIN_VALUE : be.selectionPos(be.selected);
        int selTeam = be.selected == YutRules.SEL_HOME ? be.turn : (be.selected >= 0 && be.selected < 8 ? be.selected / 4 : -1);
        int[] stack = new int[YutRules.POINTS.length];
        int[] homeN = new int[2], doneN = new int[2];
        boolean homeLit = false;
        for (int i = 0; i < be.pieces.length; i++) {
            int idx = be.pieces[i];
            int team = i / 4;
            float px, pz, y;
            boolean picked;
            float size = 1f;
            if (idx == YutRules.HOME) {
                // 판 옆 대기 자리 (빨강 왼쪽, 파랑 오른쪽)
                px = (YutRules.sideX(team) - 0.5f) * B;
                pz = (YutRules.HOME_Z + homeN[team]++ * YutRules.HOME_GAP - 0.5f) * B;
                y = TOP;
                picked = !homeLit && be.selected == YutRules.SEL_HOME && team == be.turn;
                if (picked) homeLit = true;
            } else if (idx == YutRules.DONE) {
                // 골인한 말: 대기 자리 아래쪽에 작게 (금빛 머리)
                px = (YutRules.sideX(team) - 0.5f) * B;
                pz = (YutRules.DONE_Z + doneN[team]++ * 0.05f - 0.5f) * B;
                y = TOP;
                picked = false;
                size = 0.7f;
            } else if (idx >= 0 && idx < stack.length) {
                px = (YutRules.POINTS[idx][0] - 0.5f) * B;
                pz = (YutRules.POINTS[idx][1] - 0.5f) * B;
                int k = stack[idx]++;
                picked = idx == selPos && team == selTeam;
                y = TOP + k * 0.15f;
            } else {
                continue;
            }
            if (picked) y += 0.14f + 0.03f * Mth.sin(time * 0.35f);
            Identifier tex = team == 0 ? T_RED : T_BLUE;
            if (picked) p.lightOverride = FULL;
            float r1 = 0.10f * size, r2 = 0.072f * size, r3 = 0.04f * size;
            p.use(tex, WHITE);
            p.box(px - r1, y, pz - r1, px + r1, y + 0.09f * size, pz + r1);
            p.box(px - r2, y + 0.09f * size, pz - r2, px + r2, y + 0.16f * size, pz + r2);
            boolean done = idx == YutRules.DONE;
            p.use(picked ? T_WHITE : (done ? T_GOLD : tex), picked ? 0xFFFFF0A0 : (done ? WHITE : 0xFFDDDDDD));
            p.box(px - r3, y + 0.16f * size, pz - r3, px + r3, y + 0.19f * size, pz + r3);
            p.lightOverride = -1;
        }

        if (be.winner < 0 && !be.busy(now)) {
            // ---- 고른 말이 갈 수 있는 칸 (남은 이동마다 하나, 잡기·업기·골인 표시) ----
            if (be.selected != YutRules.SEL_NONE) {
                int from = be.selectionPos(be.selected);
                for (int[] t : YutRules.targets(from, be.pending)) {
                    boolean aimed = hp != null && hp.kind() == YutRules.MOVE && hp.value() == t[0];
                    target(p, providers, m, camera, be, t[0], t[1], ((int) (110 + 100 * pulse) << 24) | wayColor(t[2]), aimed ? 0.026f : 0.022f, 0xFF000000 | wayColor(t[2]));
                }
            }
            // ---- 미리 보기: 고르지 않은 말·대기 자리를 가리키면 그 말이 갈 칸을 옅게 ----
            if (hp != null && (hp.kind() == YutRules.PIECE || hp.kind() == YutRules.HOME_PICK)) {
                int from = hp.kind() == YutRules.HOME_PICK ? YutRules.HOME : be.pieces[hp.value()];
                for (int[] t : YutRules.targets(from, be.pending)) {
                    target(p, providers, m, camera, be, t[0], t[1], 0x70FFFFFF, 0.017f, 0xE0FFFFFF);
                    if (hp.steps() > 0) path(p, from, t[1], t[2], 0x90FFFFFF);
                }
            }
            // ---- 가리킨 갈 칸까지 지나는 길 ----
            if (hp != null && hp.kind() == YutRules.MOVE) path(p, be.selectionPos(be.selected), hp.steps(), hp.way(), 0xB0000000 | wayColor(hp.way()));
            // ---- 가리킨 자리 강조 ----
            if (hp != null && hp.hasSpot()) {
                p.lightOverride = FULL;
                p.setTranslucent(true);
                ring(p, (hp.x() - 0.5f) * B, (hp.z() - 0.5f) * B, 0.21f + 0.015f * pulse, 0.025f, TOP + 0.012f, 0xE0FFFFFF);
                p.setTranslucent(false);
                p.lightOverride = -1;
            }
        }

        // ---- 차례·남은 이동 안내 (판 가운데 위) ----
        label(providers, m, camera, 0f, 1.05f, -0.1f, status(be, now), 0xFFFFFFFF, 0.016f);

        // ---- 윷가락 ----
        if (be.lastResult >= 1) {
            float age = (world.getGameTime() - be.animStart) + tickDelta;
            float t = Mth.clamp(age / YutBoardBlockEntity.THROW_TICKS, 0f, 1f);
            boolean flying = age >= 0 && age < YutBoardBlockEntity.THROW_TICKS + 8;
            for (int i = 0; i < 4; i++) {
                boolean flatUp = (be.sticks >> i & 1) != 0;
                // 착지 위치/방향: 가락마다 조금씩 다르게(결정적)
                float landX = (i * 7 % 5 - 2) * 0.05f;
                float landZ = (THROW_Z0 + i * 0.05f - 0.5f) * B;
                float yaw = (i * 11 % 5 - 2) * 4f;
                float x = landX, y = TOP + 0.03f, z = landZ, spin = 0f, ys = yaw;
                if (flying && t < 1f) {
                    float u = ease(t);
                    float turns = 1 + ((be.animStart + i * 3) % 3);
                    float arc = 4f * t * (1f - t);
                    x = Mth.lerp(u, (i - 1.5f) * 0.1f, landX);
                    z = Mth.lerp(u, 0.1f, landZ);        // 판 가운데 위쪽에서 던져 앞쪽 자리로
                    y = TOP + 0.03f + 1.1f * arc;
                    spin = (1f - u) * 360f * turns;
                    ys = yaw + (1f - u) * (i % 2 == 0 ? 90f : -70f);
                } else if (flying) {
                    float b = (age - YutBoardBlockEntity.THROW_TICKS) / 8f;   // 착지 후 짧은 통통 튐
                    y += 0.08f * Math.abs(Mth.sin(b * (float) Math.PI * 2f)) * (1f - b);
                }
                m.pushPose();
                m.translate(x, y, z);
                m.rotate(Axis.YP.rotationDegrees(ys));
                m.rotate(Axis.XP.rotationDegrees(spin + (flatUp ? 0f : 180f)));
                // 위쪽 절반 = 평평한 밝은 면, 아래쪽 절반 = 둥근 어두운 면 (뒤집히면 어두운 면이 위)
                p.use(T_ROUND, WHITE);
                p.box(-0.40f, -0.03f, -0.05f, 0.40f, 0f, 0.05f);
                p.use(T_FLAT, WHITE);
                p.box(-0.40f, 0f, -0.05f, 0.40f, 0.03f, 0.05f);
                m.popPose();
            }
            // ---- 내려앉으면 결과를 크게 (도! · 윷! 한 번 더) ----
            float shown = age - YutBoardBlockEntity.THROW_TICKS;
            if (shown >= 0 && shown < 50) {
                boolean again = be.lastResult >= 4;
                MutableComponent big = Component.translatable("yut.newyearcountdown.big", Component.translatable(YutRules.nameKey(be.lastResult)));
                if (again) big.append(Component.translatable("yut.newyearcountdown.again"));
                float pop = 1f + 0.35f * Math.max(0f, 1f - shown / 6f);
                label(providers, m, camera, 0f, TOP + 0.8f, (THROW_Z0 + 0.08f - 0.5f) * B, big.withStyle(ChatFormatting.BOLD),
                        again ? 0xFFFFD54F : 0xFFFFFFFF, 0.03f * pop);
            }
        }
        m.popPose();
    }

    /** 판 기준 3x3 블록 크기. */
    private static final float B = 3f;

    /** 갈 칸 하나: 고리와 이름 (잡기·업기·골인이면 덧붙인다). */
    private void target(BellModel.Painter p, GeoBuffers out, PoseStack m, CameraRenderState camera, YutBoardBlockEntity be,
                        int to, int steps, int ringArgb, float textScale, int textColor) {
        float mx, mz;
        if (to == YutRules.FIN) {
            mx = (YutRules.sideX(be.turn) - 0.5f) * B;
            mz = (YutRules.FIN_Z - 0.5f) * B;
        } else {
            mx = (YutRules.POINTS[to][0] - 0.5f) * B;
            mz = (YutRules.POINTS[to][1] - 0.5f) * B;
        }
        p.lightOverride = FULL;
        p.setTranslucent(true);
        ring(p, mx, mz, 0.16f, 0.03f, TOP + 0.005f, ringArgb);
        p.setTranslucent(false);
        p.lightOverride = -1;
        Component name = Component.translatable(YutRules.nameKey(steps));
        String key = to == YutRules.FIN ? "label.finish"
                : be.count(1 - be.turn, to) > 0 ? "label.capture"
                : be.count(be.turn, to) > 0 ? "label.join" : null;
        Component text = key == null ? name : Component.translatable("yut.newyearcountdown." + key, name);
        label(out, m, camera, mx, TOP + 0.55f, mz, text.copy().withStyle(ChatFormatting.BOLD), textColor, textScale);
    }

    /** 갈 칸의 색: 금빛, 갈림길에서 돌아가는 길은 하늘빛. */
    private static int wayColor(int way) {
        return way == YutRules.WAY_LONG ? 0x7FD8FF : 0xFFE066;
    }

    /** from 에서 way 길로 steps 칸 가는 길의 중간 점들(도착 칸 제외)에 작은 점. */
    private void path(BellModel.Painter p, int from, int steps, int way, int argb) {
        java.util.List<Integer> path = YutRules.pathFrom(from, way);
        p.lightOverride = FULL;
        p.setTranslucent(true);
        p.use(T_WHITE, argb);
        for (int i = 0; i < steps - 1 && i < path.size(); i++) {
            int pt = path.get(i);
            float x = (YutRules.POINTS[pt][0] - 0.5f) * B, z = (YutRules.POINTS[pt][1] - 0.5f) * B, r = 0.045f;
            p.box(x - r, TOP + 0.004f, z - r, x + r, TOP + 0.02f, z + r);
        }
        p.setTranslucent(false);
        p.lightOverride = -1;
    }

    /** 바닥에 납작한 네모 고리 (반지름 rr, 두께 w). */
    private static void ring(BellModel.Painter p, float x, float z, float rr, float w, float y, int argb) {
        p.use(T_WHITE, argb);
        p.box(x - rr, y, z - rr, x + rr, y + 0.02f, z - rr + w);
        p.box(x - rr, y, z + rr - w, x + rr, y + 0.02f, z + rr);
        p.box(x - rr, y, z - rr + w, x - rr + w, y + 0.02f, z + rr - w);
        p.box(x + rr - w, y, z - rr + w, x + rr, y + 0.02f, z + rr - w);
    }

    /** 지금 상태 한 줄: 누구 차례인지, 남은 이동, 지금 할 일. */
    private static Component status(YutBoardBlockEntity be, long now) {
        if (be.winner >= 0) {
            return Component.translatable("yut.newyearcountdown.status.win", YutClient.team(be.winner)).withStyle(ChatFormatting.GOLD);
        }
        MutableComponent c = Component.translatable("yut.newyearcountdown.status.turn", YutClient.team(be.turn));
        if (be.busy(now)) return c.append("  ").append(Component.translatable("yut.newyearcountdown.busy").withStyle(ChatFormatting.GRAY));
        if (!be.pending.isEmpty()) {
            MutableComponent moves = Component.empty();
            for (int i = 0; i < be.pending.size(); i++) {
                if (i > 0) moves.append(" ");
                moves.append(Component.translatable(YutRules.nameKey(be.pending.get(i))));
            }
            c.append("  ").append(Component.translatable("yut.newyearcountdown.status.moves", moves.withStyle(ChatFormatting.YELLOW)));
        }
        String next = be.canThrow ? (be.pending.isEmpty() ? "status.throw" : "status.again") : "status.move";
        return c.append("  ").append(Component.translatable("yut.newyearcountdown." + next).withStyle(ChatFormatting.GREEN));
    }

    /** 카메라를 향한 글자 (판 좌표계 기준 위치). */
    private static void label(GeoBuffers out, PoseStack m, CameraRenderState camera, float x, float y, float z, Component text, int color, float scale) {
        m.pushPose();
        m.translate(x, y, z);
        m.last().pose().set3x3(new org.joml.Matrix3f());   // 판 회전을 지우고
        m.rotate(camera.orientation);                      // 카메라를 향하게
        m.scale(scale, -scale, scale);
        var font = net.minecraft.client.Minecraft.getInstance().font;
        out.text(m, text, -GeoBuffers.width(font, text) / 2f, 0f, color, false, 0x60000000, FULL);
        m.popPose();
    }

    /** 던지는 자리 첫 가락의 z (판 기준 0~1). */
    private static final float THROW_Z0 = 0.79f;
}
