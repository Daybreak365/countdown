package dev.newyear.countdown.client;

import dev.newyear.countdown.jjan.JjanBlackout;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * 블랙아웃 자세: 비틀거리다 앞이나 뒤로 쓰러짐 → 누워 있음 → 고개를 들었다 떨구고 → 앉거나(뒤) 엎드려 짚고(앞) 일어섬.
 * 발은 그 자리에 두고 엉덩이 자리와 상체 각도만 정하면 무릎은 두 마디 다리가 닿게 접힌다. 내 화면에는 눈꺼풀을 그린다.
 * 좌표는 모델 픽셀 (+y 아래, −z 앞, 바닥 y=24).
 */
public final class BlackoutPose {
    private record Out(long start, boolean back, float yaw, float from) {}

    private static final Map<UUID, Out> OUT = new HashMap<>();
    private static final float W = JjanBlackout.WAKE, PX = 0.9375f / 16f, FLAT = Mth.HALF_PI;

    private BlackoutPose() {}

    public static void receive(JjanBlackout.StateS2C msg) {
        Minecraft mc = Minecraft.getInstance();
        if (msg.age() < 0 || mc.level == null) {
            OUT.remove(msg.player());
            return;
        }
        Player p = mc.level.getPlayerByUUID(msg.player());
        OUT.put(msg.player(), new Out(mc.level.getGameTime() - msg.age(), msg.back(), msg.yaw(), p == null ? msg.yaw() : p.yBodyRot));
        if (p != null && p == mc.player && mc.gui.screen() != null && !(mc.gui.screen() instanceof ChatScreen) && !(mc.gui.screen() instanceof PauseScreen)) mc.gui.setScreen(null);
    }

    public static void clear() {
        OUT.clear();
    }

    private static float age(Out o) {
        Minecraft mc = Minecraft.getInstance();
        return (mc.level.getGameTime() - o.start) + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
    }

    private static Out of(UUID id) {
        Out o = OUT.get(id);
        if (o == null || Minecraft.getInstance().level == null) return null;
        float a = age(o);
        return a < 0 || a >= JjanBlackout.TOTAL ? null : o;
    }

    public static boolean isOut(UUID id) {
        return of(id) != null;
    }

    public static boolean mine() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && isOut(mc.player.getUUID());
    }

    /** 매 틱: 몸은 넘어지는 쪽으로 돌아가 있고, 쓰러진 동안 누른 키는 버린다 (깨어나서 한꺼번에 눌리지 않게). */
    public static void tick(Minecraft mc) {
        if (mc.level == null) return;
        OUT.values().removeIf(o -> mc.level.getGameTime() - o.start > JjanBlackout.TOTAL + 40);
        for (Map.Entry<UUID, Out> e : OUT.entrySet()) {
            Out o = of(e.getKey());
            Player p = mc.level.getPlayerByUUID(e.getKey());
            if (o == null || p == null) continue;
            float was = p.yBodyRot, t = mc.level.getGameTime() - o.start;
            p.yBodyRot = Mth.rotLerp(SebaePose.smooth(t / 9f), o.from, o.yaw);
            p.yBodyRotO = t < 1 ? was : Mth.rotLerp(SebaePose.smooth((t - 1) / 9f), o.from, o.yaw);
        }
    }

    public static void dropKeys(Minecraft mc) {
        for (KeyMapping k : mc.options.keyMappings) {
            while (k.consumeClick()) { }
        }
    }

    /** 한 순간: 엉덩이(y, z), 발목 높이, 상체·고개 각도, 고개 기울기·젓기, 팔 각도와 벌림, 다리 벌림. */
    private record Frame(float hipY, float hipZ, float footY, float spine, float head, float roll, float shake, float arm, float spread, float splay, float lie) {}

    private static Frame frame(float t, boolean back) {
        float s = back ? 1 : -1, land = JjanBlackout.LAND;
        if (t < W) {
            float k = Mth.clamp((t - 5f) / (land - 5f), 0f, 1f), phi = FLAT * k * k;
            float r = SebaePose.track(t, 0, 12, 6, 10.6f, land, 12);
            float footY = 24f - 2f * k * k;
            float flex = 0.45f * Mth.sin(Mth.PI * k);
            float bounce = t > land && t < land + 6 ? 0.10f * Mth.sin((t - land) / 6f * Mth.PI) : 0f;
            float breath = t > land + 6 ? 0.012f * Mth.sin((t - land) * 0.16f) : 0f;
            float sway = 0.22f * Mth.sin(t * 0.75f) * (1f - k) * SebaePose.smooth(t / 4f);
            float spine = -s * (phi - bounce - Math.abs(breath)) + flex * (back ? 1 : -0.4f) + sway;
            float arm = back ? SebaePose.track(t, 0, 0, 5, -0.5f, 10, -2.3f, land, -1.75f, land + 5, -FLAT) : SebaePose.track(t, 0, 0, 5, 0.3f, 10, -1.1f, land, -1.7f, land + 4, -FLAT);
            return new Frame(footY - r * Mth.cos(phi), s * r * Mth.sin(phi), footY, spine, spine + (1 - k) * (0.35f + sway) + (back ? -0.3f : 0.2f) * Mth.sin(Mth.PI * k),
                    SebaePose.track(t, 0, 0, land, 0.5f, land + 7, 1.15f), 0, arm, SebaePose.track(t, 0, 0.1f, land, 0.6f), 0.16f * k, k * k);
        }
        float u = t - W;   // 0 .. 42
        float lie = SebaePose.track(u, 12, 1, 20, 0), roll = SebaePose.track(u, 0, 1.15f, 5, 0.5f, 8, 1.0f, 16, 0);
        float shake = 0.4f * Mth.sin((u - 20f) * 1.1f) * SebaePose.track(u, 18, 0, 21, 1, 27, 1, 31, 0);
        float footY = SebaePose.track(u, 16, 22, 28, 24), splay = SebaePose.track(u, 10, 0.16f, 22, 0);
        if (back) {
            float spine = SebaePose.track(u, 0, -FLAT, 5, -1.38f, 9, -FLAT, 19, 0.12f, 27, 0.55f, 34, 0.7f, 42, 0);
            return new Frame(SebaePose.track(u, 20, 22, 27, 21, 34, 17, 42, 12), SebaePose.track(u, 19, 12, 27, 8, 34, 3.5f, 42, 0), footY, spine,
                    spine + SebaePose.track(u, 0, 0, 5, 0.55f, 9, 0.05f, 15, 0.5f, 22, 0.45f, 34, 0.1f, 42, 0), roll, shake,
                    SebaePose.track(u, 8, -FLAT, 18, 0.55f, 24, 0.35f, 30, -0.75f, 36, -0.5f, 42, 0), SebaePose.track(u, 8, 0.6f, 18, 0.15f, 42, 0), splay, lie);
        }
        float spine = SebaePose.track(u, 0, FLAT, 5, 1.42f, 9, FLAT, 18, 1.32f, 26, 0.9f, 34, 0.65f, 42, 0);
        return new Frame(SebaePose.track(u, 8, 22, 18, 16, 26, 17, 34, 15.5f, 42, 12), SebaePose.track(u, 8, -12, 18, -7, 26, -5.5f, 34, -2.5f, 42, 0), footY, spine,
                spine + SebaePose.track(u, 0, 0, 5, -0.4f, 9, 0, 18, 0.25f, 26, -0.2f, 42, 0), roll, shake,
                SebaePose.track(u, 8, -FLAT, 17, -0.05f, 25, -0.1f, 31, -0.7f, 42, 0), SebaePose.track(u, 8, 0.6f, 17, 0.1f, 42, 0), splay, lie);
    }

    public static void apply(HumanoidModel<?> m, Player player) {
        Out o = of(player.getUUID());
        if (o == null) return;
        Frame f = frame(age(o), o.back);
        float a = f.spine, s = o.back ? 1 : -1;
        float neckY = f.hipY - 12f * Mth.cos(a), neckZ = f.hipZ - 12f * Mth.sin(a);
        m.body.y = neckY;
        m.body.z = neckZ;
        m.body.xRot = a;
        m.body.yRot = m.body.zRot = 0f;
        m.head.y = neckY - 2f * f.lie;   // 머리는 몸통보다 두꺼워 바닥에서 조금 들린다
        m.head.z = neckZ;
        m.head.xRot = f.head;
        m.head.yRot = f.shake;
        m.head.zRot = f.roll;
        for (int side = -1; side <= 1; side += 2) {
            ModelPart arm = side < 0 ? m.rightArm : m.leftArm;
            arm.x = 5f * side;
            arm.y = neckY + 2f * Mth.cos(a);
            arm.z = neckZ + 2f * Mth.sin(a);
            arm.xRot = f.arm;
            arm.yRot = -side * f.spread * (side < 0 ? 1f : 1.4f);
            arm.zRot = 0f;
            Limbs.bend(arm, -0.25f * (1f - f.lie));

            // 다리: 발에서 엉덩이까지를 정강이·허벅지(6px 씩)로 잇는다. 무릎은 늘 앞으로 접힌다
            ModelPart leg = side < 0 ? m.rightLeg : m.leftLeg;
            float dy = f.footY - f.hipY, dz = -f.hipZ;
            float dist = Math.min(12f, (float) Math.sqrt(dy * dy + dz * dz));
            float line = (float) Mth.atan2(dz, dy), fold = (float) Math.acos(dist / 12f);
            leg.x = 1.9f * side;
            leg.y = f.hipY;
            leg.z = f.hipZ;
            leg.xRot = line - fold;
            leg.yRot = -s * side * f.splay;
            leg.zRot = 0f;
            Limbs.bend(leg, 2f * fold);
        }
    }

    /** 1인칭 카메라 (선 눈 자리에서): {앞으로, 아래로 (블록), yaw, pitch, 기울기(라디안)}. 아니면 null. */
    public static float[] camera(UUID id, float yRot, float xRot) {
        Out o = of(id);
        if (o == null) return null;
        float t = age(o);
        Frame f = frame(t, o.back);
        float eyeY = f.hipY - 12f * Mth.cos(f.spine) - 2f * f.lie - 4f * Mth.cos(f.head), eyeZ = f.hipZ - 12f * Mth.sin(f.spine) - 4f * Mth.sin(f.head);
        float w = SebaePose.track(t, 0, 0, 10, 1, W + 28, 1, JjanBlackout.TOTAL, 0);
        return new float[]{-eyeZ * PX, (eyeY + 4f) * PX, Mth.rotLerp(w, yRot, o.yaw), Mth.clamp(Mth.lerp(w, xRot, f.head * Mth.RAD_TO_DEG), -89f, 89f),
                (f.roll * 0.35f + f.shake * 0.12f) * (JjanClient.reduced ? 0.4f : 1f)};
    }

    /** 이름표를 내릴 양(블록). */
    public static float drop(UUID id) {
        Out o = of(id);
        if (o == null) return 0f;
        Frame f = frame(age(o), o.back);
        return Math.max(0f, (f.hipY - 12f * Mth.cos(f.spine) - 4f * f.lie) * PX);
    }

    /** 눈이 감긴 정도 0..1: 쓰러지며 감기고, 깰 때 세 번 깜빡인다. */
    private static float closed(float t) {
        return SebaePose.track(t, 2, 0, 9, 0.45f, JjanBlackout.LAND, 0.7f, JjanBlackout.LAND + 4, 1,
                W, 1, W + 5, 0.62f, W + 9, 1, W + 14, 0.4f, W + 18, 1, W + 24, 0.2f, W + 27, 0.85f, W + 33, 0);
    }

    public static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Out o = mc.player == null ? null : of(mc.player.getUUID());
        if (o == null) return;
        float c = closed(age(o));
        if (c <= 0.001f) return;
        int w = ctx.guiWidth(), h = ctx.guiHeight();
        ctx.fill(0, 0, w, h, (int) (c * 150) << 24);
        for (int x = 0; x < w; x += 2) {
            float u = 2f * x / w - 1f;
            float open = (1f - c) * h * 1.1f * (float) Math.sqrt(1f - 0.75f * u * u);
            int top = Math.round(h / 2f - open), bottom = Math.round(h / 2f + open);
            for (int k = 0; k < 3; k++) {   // 속눈썹처럼 번지는 가장자리
                int soft = (k + 1) * 5, col = (150 - k * 45) << 24;
                if (top + soft > 0) ctx.fill(x, Math.max(0, top), x + 2, Math.min(h, top + soft), col);
                if (bottom - soft < h) ctx.fill(x, Math.max(0, bottom - soft), x + 2, Math.min(h, bottom), col);
            }
            if (top > 0) ctx.fill(x, 0, x + 2, top, 0xFF000000);
            if (bottom < h) ctx.fill(x, bottom, x + 2, h, 0xFF000000);
        }
    }
}
