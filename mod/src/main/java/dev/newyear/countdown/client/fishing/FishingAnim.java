package dev.newyear.countdown.client.fishing;

import dev.newyear.countdown.fishing.Angling;
import dev.newyear.countdown.fishing.FishFight.Move;
import dev.newyear.countdown.fishing.FloatEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 낚시꾼마다 낚싯대의 자세(치켜듦·눕힘·휨)와, 그려진 낚싯대 끝의 자리. */
public final class FishingAnim {
    /**
     * @param lift 바닐라 자세보다 치켜든 각도(도), yaw 옆으로 눕힌 각도(도, + 왼쪽), bend 휨 (0 곧음 ~ 1 활처럼, 음수는 뒤로), side 끝이 끌려가는 쪽(도, + 오른쪽)
     */
    public record Pose(float lift, float yaw, float bend, float side) {}

    private static final class State {
        float lift, yaw, bend, side;
        double time = Double.NaN;
        // 그려진 끝 자리: 1인칭이면 카메라 축 기준, 아니면 월드 좌표
        double tx, ty, tz;
        boolean hand;
        double tipAt = -100;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static final Quaternionf INV = new Quaternionf();
    /** 당긴 뒤 낚싯대가 채여 올라갔다 돌아오는 틱. */
    private static final float WHIP = 7;

    private FishingAnim() {}

    static void clear() {
        STATES.clear();
    }

    static double now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
    }

    private static State state(int id) {
        if (STATES.size() > 256) STATES.clear();
        return STATES.computeIfAbsent(id, k -> new State());
    }

    /** 휘는 모형을 쓸 때: 줄을 던져 두었거나 방금 낚아 올렸을 때. */
    static boolean bends(Player p) {
        return Angling.hand(p) != null && (FloatEntity.of(p) != null || FishingClient.lifting(p.getId()));
    }

    static InteractionHand hand(Player p) {
        InteractionHand h = Angling.hand(p);
        return h == null ? InteractionHand.MAIN_HAND : h;
    }

    /** 당긴 뒤 t 틱: 0 → 1 (두 틱 만에) → 0. */
    static float whip(float t) {
        if (t < 0 || t > WHIP) return 0;
        return t < 1.6f ? Mth.sin(t / 1.6f * Mth.HALF_PI) : 0.5f + 0.5f * Mth.cos((t - 1.6f) / (WHIP - 1.6f) * Mth.PI);
    }

    /** 지금 자세. 부를 때마다 흐른 시간만큼 목표 자세로 다가간다. */
    static Pose pose(int holder) {
        return pose(holder, false);
    }

    /** @param first 1인칭: 대가 앞으로 휘면 눈에 잘 띄지 않으므로 가운데 쪽으로 비스듬히 눕혀 휜 모양이 보이게 한다. */
    static Pose pose(int holder, boolean first) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(holder) instanceof Player p)) return new Pose(0, 0, 0, 0);
        State s = state(holder);
        double now = now(), dt = Double.isNaN(s.time) || now - s.time > 20 ? 100 : Mth.clamp(now - s.time, 0, 10);
        s.time = now;
        float lift = 0, yaw = 0, bend = 0, side = 0, rate = 0.4f, whip = 0, shiver = 0;
        FloatEntity f = FloatEntity.of(p);
        if (f != null) {
            float pt = (float) (now - Math.floor(now));
            switch (f.phase()) {
                case FloatEntity.APPROACH -> {
                    float k = Math.max(0, 1 - (f.nibbleTicks + pt) / 5f);
                    bend = 0.05f + 0.45f * k;
                    lift = -5 * k;
                    rate = 0.9f;
                }
                case FloatEntity.BITE -> {
                    bend = 0.75f;
                    lift = -14;
                    shiver = 0.12f;
                    rate = 0.9f;
                }
                case FloatEntity.FIGHT -> {
                    FishingClient.Tug g = FishingClient.tug(f, pt);
                    float in = f.phaseTicks + pt, t = Math.min(1.2f, g.tension());
                    whip = whip(g.heave());
                    lift = in < 4 ? 30 : 8 - 10 * t;
                    bend = 0.10f + 0.85f * t;
                    if (g.running()) {
                        // 달아나는 쪽으로 끝이 끌려가고, 버티는 만큼 대를 반대로 눕힌다
                        int d = g.move() == Move.LEFT ? -1 : g.move() == Move.RIGHT ? 1 : 0;
                        side = 48 * d;
                        yaw = 22 * d * Math.min(1.3f, g.resist());
                        lift += g.move() == Move.DIVE ? -16 + 20 * Math.min(1.3f, g.resist()) : 4;
                        shiver = 0.05f;
                    }
                    if (g.tension() > 0.85f) shiver = 0.10f;
                    rate = 0.55f;
                }
                default -> bend = 0.03f + 0.02f * (float) Math.sin(now * 0.09);
            }
        } else if (FishingClient.lifting(holder)) {
            lift = 34;
            bend = 0.35f;
            rate = 0.6f;
        }
        float k = 1 - (float) Math.exp(-dt * rate);
        s.lift += (lift - s.lift) * k;
        s.yaw += (yaw - s.yaw) * k;
        s.bend += (bend - s.bend) * k;
        s.side += (side - s.side) * k;
        float tremble = shiver * (float) (Math.sin(now * 4.3) + 0.6 * Math.sin(now * 7.1));
        float tilt = first ? Mth.clamp(s.bend, 0, 1) : 0;
        return new Pose(s.lift + 24 * whip + 14 * tilt, s.yaw + 20 * tilt, s.bend + 0.30f * whip + tremble, s.side - 50 * tilt);
    }

    // ------------------------------------------------------------------ 대 끝

    /** 낚싯대를 그린 변환으로 잰 끝 자리 (카메라 자리 기준, 월드 방향). */
    static void tip(int holder, Vector3f at, boolean hand) {
        State s = state(holder);
        var cam = Minecraft.getInstance().gameRenderer.mainCamera();
        s.hand = hand;
        s.tipAt = now();
        if (hand) {
            // 다음 프레임에 고개가 돌아가도 대 끝에 붙어 있도록 카메라 축 기준으로 적는다
            Vector3f v = INV.set(cam.rotation()).conjugate().transform(new Vector3f(at));
            s.tx = v.x;
            s.ty = v.y;
            s.tz = v.z;
        } else {
            Vec3 c = cam.position();
            s.tx = c.x + at.x;
            s.ty = c.y + at.y;
            s.tz = c.z + at.z;
        }
    }

    /** 줄이 시작하는 대 끝의 월드 좌표. 낚싯대가 그려지지 않았으면(화면 밖, F1) 몸 방향으로 어림한다. */
    static Vec3 tipOf(Player p, CameraRenderState cam, float pt) {
        State s = STATES.get(p.getId());
        if (s != null && now() - s.tipAt < 2.5 && now() >= s.tipAt - 0.01) {
            if (!s.hand) return new Vec3(s.tx, s.ty, s.tz);
            // 손은 화면 시야각(hudFov)으로 그리므로 같은 화면 자리에 오도록 월드 시야각으로 옮긴다
            float m11 = cam.projectionMatrix == null ? 1.4f : Math.abs(cam.projectionMatrix.m11());
            double k = (1.0 / Math.max(0.05f, m11)) / Math.tan(Math.toRadians(cam.hudFov) * 0.5);
            Vector3f v = cam.orientation.transform(new Vector3f((float) (s.tx * k), (float) (s.ty * k), (float) s.tz));
            return cam.pos.add(v.x, v.y, v.z);
        }
        float yaw = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot) * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw), side = arm(p) == HumanoidArm.RIGHT ? 0.35 : -0.35;
        return p.getEyePosition(pt).add(-fz * side + fx * 0.8, p.isCrouching() ? -0.64 : -0.45, fx * side + fz * 0.8);
    }

    static HumanoidArm arm(Player p) {
        return hand(p) == InteractionHand.OFF_HAND ? p.getMainArm().getOpposite() : p.getMainArm();
    }

    // ------------------------------------------------------------------ 3인칭 팔

    /** 줄다리기 때는 바닐라 자세에서 낚싯대를 든 팔을 들어 올리고 다른 손으로 받친다. */
    public static void applyPose(HumanoidModel<?> model, Player p) {
        FloatEntity f = FloatEntity.of(p);
        boolean fight = f != null && f.phase() == FloatEntity.FIGHT, up = FishingClient.lifting(p.getId());
        if (!fight && !up || Angling.hand(p) == null || p.isSwimming() || p.isSleeping()) return;
        Pose a = pose(p.getId());
        boolean right = arm(p) == HumanoidArm.RIGHT;
        ModelPart rod = right ? model.rightArm : model.leftArm, other = right ? model.leftArm : model.rightArm;
        float sign = right ? 1 : -1;
        rod.xRot = -0.85f - a.lift() * 0.6f * Mth.DEG_TO_RAD;
        rod.yRot = -0.12f * sign + a.yaw() * Mth.DEG_TO_RAD;
        rod.zRot = 0;
        if (!fight) return;
        other.xRot = -0.95f - a.lift() * 0.4f * Mth.DEG_TO_RAD;
        other.yRot = 0.62f * sign;
        other.zRot = 0;
    }
}
