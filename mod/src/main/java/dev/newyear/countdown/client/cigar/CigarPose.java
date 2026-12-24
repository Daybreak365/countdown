package dev.newyear.countdown.client.cigar;

import dev.newyear.countdown.cigar.CigarCaseItem;
import dev.newyear.countdown.cigar.CigarItem;
import dev.newyear.countdown.client.ArmIk;
import dev.newyear.countdown.client.Limbs;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 3인칭 몸: 네모난 팔이 시가·라이터·커터를 쥔 자리로 뻗는다. */
public final class CigarPose {
    private CigarPose() {}

    /** 손에 그려지던 납작한 아이콘은 치운다 (진짜 시가를 따로 그린다). */
    public static void extract(Player p, AvatarRenderState st) {
        Actor a = CigarReplay.now().actors.get(p.getId());
        if (a == null || a.gone && !a.leaving()) {
            if (p.getMainHandItem().getItem() instanceof CigarItem) clear(st, p);
            return;
        }
        if (p.getMainHandItem().getItem() instanceof CigarItem || p.getMainHandItem().getItem() instanceof CigarCaseItem) clear(st, p);
    }

    private static void clear(AvatarRenderState st, Player p) {
        if (p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) {
            st.rightHandItemState.clear();
            st.rightHandItemStack = ItemStack.EMPTY;
            st.rightArmPose = HumanoidModel.ArmPose.EMPTY;
        } else {
            st.leftHandItemState.clear();
            st.leftHandItemStack = ItemStack.EMPTY;
            st.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        }
    }

    public static void apply(HumanoidModel<?> model, Player p, AvatarRenderState st) {
        Actor a = CigarReplay.now().actors.get(p.getId());
        if (a == null || a.first || a.cig == null) return;
        float k = a.leaving() ? Math.min(1, (a.act.len - a.t) / 0.35f) : a.gone ? Math.max(0, 1 - a.goneT / 0.35f) : Math.min(1, a.age / 0.3f);
        bow(model, p, a, k);
        arm(model.rightArm, a, a.right, st, k, new double[]{-0.5, 1, 0.35}, -1);
        arm(model.leftArm, a, a.left, st, k, new double[]{0.5, 1, 0.35}, 1);
        // 빨 때 고개를 조금 숙이고, 내뿜을 때 살짝 든다
        model.head.xRot += 0.06f * a.drawing - 0.10f * a.breath;
    }

    /** 재떨이가 팔보다 멀면 허리를 굽힌다: 골반(y = 12)을 축으로 몸통·팔·머리를 함께 앞으로. 잔을 들고 있으면 굽히지 않는다. */
    private static void bow(HumanoidModel<?> model, Player p, Actor a, float k) {
        float n = a.leaning() * k * (1 - a.aside);
        if (n <= 0) return;
        Vec3 t = Vec3.atBottomCenterOf(a.st.tray());
        double d = Math.hypot(t.x - p.getX(), t.z - p.getZ());
        float th = n * (float) Math.clamp((d - 0.55) * 1.25, 0, 0.95), c = (float) Math.cos(th), s = (float) Math.sin(th);
        for (ModelPart m : new ModelPart[]{model.body, model.head, model.rightArm, model.leftArm}) {
            float y = m.y - 12, z = m.z;
            m.y = 12 + y * c + z * s;
            m.z = y * s + z * c;
        }
        model.body.xRot += th;
        model.head.xRot += th * 0.35f;
    }

    private static void arm(ModelPart part, Actor a, Actor.HandOut h, AvatarRenderState st, float k, double[] pole, double side) {
        if (!h.shown || k <= 0) return;
        // 네모난 주먹이 물건을 삼키지 않게, 쥔 자리가 팔 끝면 바로 바깥에 온다
        Vec3 w = CigarReplay.now().at(a, h.at), t = w.add(CigarReplay.now().dir(a, h.at, 0, -0.03f, -0.16f));
        double near = 0.30;
        for (Pose o : new Pose[]{a.cigarShown ? a.cigar : null, a.lighterShown ? a.lighter : null, a.cutterShown ? a.cutter : null}) {
            Vec3 g = o == null ? null : CigarReplay.now().at(a, o);
            if (g != null && g.distanceTo(w) < near) {
                near = g.distanceTo(w);
                t = g;
            }
        }
        double r = Math.toRadians(st.bodyRot), s = Math.sin(r), c = Math.cos(r), dx = t.x - st.x, dz = t.z - st.z;
        double[] px = ArmIk.px(-c * dx - s * dz, t.y - st.y, -s * dx + c * dz);
        double[] s0 = {part.x, part.y, part.z};
        float[] q = ArmIk.solve(s0, px, pole, side);
        for (int i = 0; i < 4; i++) {
            double[] f = ArmIk.fore(q);
            q = ArmIk.solve(s0, new double[]{px[0] - f[0] * 2.3, px[1] - f[1] * 2.3, px[2] - f[2] * 2.3}, pole, side);
        }
        part.xRot = turn(part.xRot, q[0], k);
        part.yRot = turn(part.yRot, q[1], k);
        part.zRot = turn(part.zRot, q[2], k);
        Limbs.bend(part, q[3] * k);
    }

    private static float turn(float from, float to, float k) {
        return from + (float) Math.IEEEremainder(to - from, Math.PI * 2) * k;
    }
}
