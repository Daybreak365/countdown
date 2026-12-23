package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.MatchTableEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 둘레의 포켓볼·다트 기계들과, 거기서 겨루는 사람들의 몸짓에 함께 쓰는 것. */
final class MatchTables {
    private static final List<MatchTableEntity> LIST = new ArrayList<>();

    private MatchTables() {}

    static void init() {
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, level) -> {
            if (be instanceof MatchTableEntity m) LIST.add(m);
        });
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((be, level) -> LIST.remove(be));
    }

    static void clear() {
        LIST.clear();
    }

    /** 이 사람이 겨루고 있는 (또는 막 끝낸) 기계. */
    static <T extends MatchTableEntity> T of(UUID id, Class<T> type) {
        for (int i = LIST.size() - 1; i >= 0; i--) {
            MatchTableEntity m = LIST.get(i);
            if (m.isRemoved() || !type.isInstance(m) || m.phase == MatchTableEntity.OPEN) continue;
            MatchTableEntity.Seat s = m.seat(id);
            if (s != null && !s.out) return type.cast(m);
        }
        return null;
    }

    static double time() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() + (double) partial();
    }

    static float partial() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /** 기계의 로컬 방향이 월드에서 몇 도인지 (플레이어 yaw 와 같은 셈). */
    static float yaw(MatchTableEntity be, double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz)) + be.facing().toYRot();
    }

    static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    // ------------------------------------------------------------------ 몸

    /** 발 자리 feet, 몸 방향 yaw 인 사람의 (오른쪽, 위, 앞) 을 월드로. */
    static Vec3 world(Vec3 feet, float yaw, double right, double up, double fwd) {
        double a = Math.toRadians(yaw), s = Math.sin(a), c = Math.cos(a);
        return new Vec3(feet.x - c * right - s * fwd, feet.y + up, feet.z - s * right + c * fwd);
    }

    /** 월드의 자리를 그 사람의 모델 px 로. */
    static double[] model(AvatarRenderState st, Vec3 w) {
        double a = Math.toRadians(st.bodyRot), s = Math.sin(a), c = Math.cos(a), dx = w.x - st.x, dz = w.z - st.z;
        return ArmIk.px(-c * dx - s * dz, w.y - st.y, -s * dx + c * dz);
    }

    static Vec3 feet(Player p) {
        return p.getPosition(partial());
    }

    static float bodyYaw(Player p) {
        return net.minecraft.util.Mth.rotLerp(partial(), p.yBodyRotO, p.yBodyRot);
    }

    /** 팔을 k 만큼 a 자세로 (0 = 원래 자세). */
    static void arm(ModelPart arm, float[] a, float k) {
        arm.xRot = turn(arm.xRot, a[0], k);
        arm.yRot = turn(arm.yRot, a[1], k);
        arm.zRot = turn(arm.zRot, a[2], k);
        Limbs.bend(arm, a[3] * k);
    }

    private static float turn(float from, float to, float k) {
        float d = to - from;
        while (d > Math.PI) d -= (float) (Math.PI * 2);
        while (d < -Math.PI) d += (float) (Math.PI * 2);
        return from + d * k;
    }

    /** 손에 든 것을 치운다 (큐나 다트를 쥐므로). */
    static void emptyHands(AvatarRenderState st) {
        st.rightHandItemState.clear();
        st.leftHandItemState.clear();
        st.rightHandItemStack = st.leftHandItemStack = ItemStack.EMPTY;
        st.rightArmPose = st.leftArmPose = HumanoidModel.ArmPose.EMPTY;
    }

    /** 이기면 두 팔을 들고 기뻐하고, 지면 고개를 떨군다. t = 끝난 뒤의 틱. 오른손은 큐를 쥐고 있으면 그대로 둔다. */
    static void ending(HumanoidModel<?> model, boolean won, double t, boolean rightHand) {
        float k = (float) (smooth(t / 6) * smooth((70 - t) / 10));
        if (k <= 0) return;
        if (!won) {
            model.head.xRot += (0.55f - model.head.xRot) * k;
            model.body.xRot += 0.10f * k;
            return;
        }
        float pump = (float) Math.sin(t * 0.75) * 0.22f;
        if (rightHand) arm(model.rightArm, new float[]{-2.85f + pump, 0f, -0.42f, -0.35f - pump}, k);
        arm(model.leftArm, new float[]{-2.85f + pump, 0f, 0.42f, -0.35f - pump}, k);
        model.head.xRot += (-0.25f - model.head.xRot) * k;
    }
}
