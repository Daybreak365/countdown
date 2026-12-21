package dev.newyear.countdown.client.fishing;

import dev.newyear.countdown.fishing.FloatEntity;
import dev.newyear.countdown.fishing.WinterRodItem;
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

/** 낚시꾼마다 낚싯대의 자세(든 각도·눕힘·휨·릴)와, 그려진 낚싯대 끝의 자리. */
public final class FishingAnim {
    /**
     * @param pitch 수평에서 든 각도(도), yaw 왼쪽으로 돌린 각도(도), bend 휨 (0 곧음 ~ 1 활처럼, 음수는 뒤로), side 끝이 끌려가는 쪽(도, + 오른쪽), reel 릴 손잡이 각
     */
    public record Pose(float pitch, float yaw, float bend, float side, float reel) {}

    private static final class State {
        float pitch = 40, yaw, bend, side, reel;
        double time = Double.NaN;
        /** 마지막으로 힘을 모으던 때와 그때의 힘. */
        double chargedAt = -100;
        float power;
        // 그려진 끝 자리: 1인칭이면 카메라 축 기준, 아니면 월드 좌표
        double tx, ty, tz;
        boolean hand;
        double tipAt = -100;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static final Quaternionf INV = new Quaternionf();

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

    /** 지금 자세. 부를 때마다 흐른 시간만큼 목표 자세로 다가간다. */
    static Pose pose(int holder) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(holder) instanceof Player p)) return new Pose(40, 0, 0.05f, 0, 0);
        State s = state(holder);
        double now = now(), dt = Double.isNaN(s.time) ? 100 : Mth.clamp(now - s.time, 0, 10);
        s.time = now;
        float pitch = 38, yaw = 0, bend = 0.06f, side = 0, rate = 0.28f, spin = 0;
        FloatEntity f = FloatEntity.of(p);
        boolean charging = p.isUsingItem() && p.getUseItem().getItem() instanceof WinterRodItem;
        double t = now;
        if (charging) {
            s.power = WinterRodItem.power(p.getTicksUsingItem());
            s.chargedAt = now;
            pitch = 44 + 62 * s.power;
            yaw = -4 * s.power;
            bend = -0.18f * s.power;
            rate = 0.35f;
        } else if (now - s.chargedAt < 4.5) {
            // 휘두름: 앞으로 확 숙이고 대는 뒤로 휘었다 펴진다
            pitch = 6;
            bend = now - s.chargedAt < 1.8 ? -0.75f : 0.35f;
            rate = 0.75f;
        } else if (f != null) {
            float into = f.phaseTicks + (float) (now - Math.floor(now));
            switch (f.phase()) {
                case FloatEntity.APPROACH -> {
                    pitch = 34;
                    float k = Math.max(0, 1 - f.nibbleTicks / 5f);
                    bend = 0.08f + 0.34f * k;
                    rate = 0.6f;
                }
                case FloatEntity.BITE -> {
                    pitch = 26;
                    bend = 0.55f + 0.18f * (float) Math.sin(t * 2.4);
                    rate = 0.7f;
                }
                case FloatEntity.FIGHT -> {
                    FishingClient.Tug g = FishingClient.tug(f, p);
                    pitch = into < 4 ? 78 : 58 - 8 * Math.min(1, g.tension());
                    yaw = -24 * g.lean();
                    side = 34 * g.side();
                    bend = 0.22f + 0.62f * Math.min(1.15f, g.tension()) + (g.tension() > 0.9f ? 0.05f * (float) Math.sin(t * 5.1) : 0);
                    spin = g.reeling() ? 0.85f : g.running() ? -0.5f : 0;
                    rate = 0.45f;
                }
                default -> {
                    pitch = 32;
                    bend = 0.07f + 0.015f * (float) Math.sin(t * 0.09);
                }
            }
        } else if (FishingClient.lifting(holder)) {
            pitch = 82;
            bend = 0.30f;
            rate = 0.4f;
        }
        float k = 1 - (float) Math.exp(-dt * rate);
        s.pitch += (pitch - s.pitch) * k;
        s.yaw += (yaw - s.yaw) * k;
        s.bend += (bend - s.bend) * k;
        s.side += (side - s.side) * k;
        s.reel = (float) ((s.reel + spin * Math.min(dt, 2)) % (Math.PI * 2));
        return new Pose(s.pitch, s.yaw, s.bend, s.side, s.reel);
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
        return p.getPosition(pt).add(-fz * side + fx * 1.35, p.isCrouching() ? 2.0 : 2.3, fx * side + fz * 1.35);
    }

    static HumanoidArm arm(Player p) {
        InteractionHand h = WinterRodItem.hand(p);
        return h == InteractionHand.OFF_HAND ? p.getMainArm().getOpposite() : p.getMainArm();
    }

    // ------------------------------------------------------------------ 3인칭 팔

    /** 낚싯대를 든 팔을 든 각도만큼 올리고, 줄다리기 때는 다른 손으로 릴을 돌린다. */
    public static void applyPose(HumanoidModel<?> model, Player p) {
        if (WinterRodItem.hand(p) == null || p.isSwimming() || p.isSleeping()) return;
        Pose a = pose(p.getId());
        boolean right = arm(p) == HumanoidArm.RIGHT;
        ModelPart rod = right ? model.rightArm : model.leftArm, other = right ? model.leftArm : model.rightArm;
        float sign = right ? 1 : -1;
        rod.xRot = -(a.pitch() + 5) * Mth.DEG_TO_RAD;
        rod.yRot = -0.12f * sign - a.yaw() * Mth.DEG_TO_RAD;
        rod.zRot = 0;
        FloatEntity f = FloatEntity.of(p);
        if (f != null && f.phase() == FloatEntity.FIGHT) {
            other.xRot = -0.95f + 0.10f * Mth.sin(a.reel());
            other.yRot = 0.62f * sign + 0.08f * Mth.cos(a.reel());
            other.zRot = 0;
        }
    }
}
