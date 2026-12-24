package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.BellCamera;
import dev.newyear.countdown.client.JjanCamera;
import dev.newyear.countdown.client.JjanClient;
import dev.newyear.countdown.client.SebaePose;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 타종 중에는 카메라를 우리가 계산한 위치/방향으로 덮어쓴다. 1인칭 세배 중에는 눈 높이를 절하는 머리 위치로 내린다.
 * 짠 의자에 앉아 있으면 웹 원작 시점(JjanCamera: 자리 뒤 위에서 탁자를 내려다봄, 취하면 기울고 흔들림)으로 덮어쓰고, 그다음 내 잔 물리를 한 프레임 진행한다.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private Entity entity;

    @Shadow
    private boolean detached;

    @Shadow
    @Final
    private Quaternionf rotation;

    @Shadow
    @Final
    private Vector3f forwards;

    @Shadow
    @Final
    private Vector3f up;

    @Shadow
    @Final
    private Vector3f left;

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void newyearcountdown$overrideCamera(float partialTicks, CallbackInfo ci) {
        Camera self = (Camera) (Object) this;
        double[] film = dev.newyear.countdown.client.replay.ReplayExport.camera();
        if (film != null) {
            // 영상 만들기: 감독이 고른 카메라 (몸에서 떨어진 카메라라 1인칭 손을 그리지 않는다)
            detached = true;
            setRotation((float) film[3], (float) film[4]);
            setPosition(film[0], film[1], film[2]);
            return;
        }
        double[] pool = entity == null ? null : dev.newyear.countdown.client.MatchSession.camera(self.position(), self.yRot(), self.xRot());
        if (pool != null) {   // 당구: 큐볼 뒤, 위, 비스듬히 지켜보는 자리
            JjanClient.frame();
            setRotation((float) pool[3], (float) pool[4]);
            setPosition(pool[0], pool[1], pool[2]);
            return;
        }
        if (!BellCamera.isActive()) {
            if (!detached && entity != null) {
                double[] jj = JjanCamera.compute(self.position(), self.yRot(), self.xRot());
                if (jj != null) {
                    setRotation((float) jj[3], (float) jj[4]);
                    if (jj[5] != 0) {
                        // 취해서 기운 화면: 바닐라 회전(YXZ)에 기울기만 더한다
                        rotation.rotationYXZ(Mth.PI - (float) jj[3] * Mth.DEG_TO_RAD, -(float) jj[4] * Mth.DEG_TO_RAD, (float) jj[5]);
                        forwards.set(0, 0, -1).rotate(rotation);
                        up.set(0, 1, 0).rotate(rotation);
                        left.set(-1, 0, 0).rotate(rotation);
                    }
                    setPosition(jj[0], jj[1], jj[2]);
                    JjanClient.frame();
                    return;
                }
            }
            JjanClient.frame();
            if (detached || entity == null) return;
            float[] out = dev.newyear.countdown.client.BlackoutPose.camera(entity.getUUID(), self.yRot(), self.xRot());
            if (out != null) {   // 블랙아웃: 쓰러지는 머리를 따라간다
                Vec3 e = self.position();
                setRotation(out[2], out[3]);
                rotation.rotationYXZ(Mth.PI - out[2] * Mth.DEG_TO_RAD, -out[3] * Mth.DEG_TO_RAD, out[4]);
                forwards.set(0, 0, -1).rotate(rotation);
                up.set(0, 1, 0).rotate(rotation);
                left.set(-1, 0, 0).rotate(rotation);
                setPosition(e.x - Mth.sin(out[2] * Mth.DEG_TO_RAD) * out[0], e.y - out[1], e.z + Mth.cos(out[2] * Mth.DEG_TO_RAD) * out[0]);
                return;
            }
            double[] lean = dev.newyear.countdown.client.cigar.CigarClient.lean(self.position(), self.xRot(), rotation);
            if (lean != null) {   // 시가를 재떨이에 두거나 집을 때 몸을 숙인다
                Vec3 e = self.position();
                setRotation(self.yRot(), self.xRot() + (float) lean[3]);
                setPosition(e.x + lean[0], e.y + lean[1], e.z + lean[2]);
            }
            float[] off = SebaePose.cameraOffset(entity.getUUID());
            if (off == null) return;
            float yaw = self.yRot();
            Vec3 p = self.position();
            double fx = -Mth.sin(yaw * Mth.DEG_TO_RAD) * off[1];
            double fz = Mth.cos(yaw * Mth.DEG_TO_RAD) * off[1];
            setRotation(yaw, Mth.lerp(off[2] * 0.8f, self.xRot(), 75f));
            setPosition(p.x + fx, p.y - off[0], p.z + fz);
            return;
        }
        double[] pose = BellCamera.compute(self.position(), self.yRot(), self.xRot(), partialTicks);
        if (pose == null) return;
        setRotation((float) pose[3], (float) pose[4]);
        setPosition(pose[0], pose[1], pose[2]);
    }

    /** 영상 장면: 시야 비율을 창이 아닌 영상 크기로 잡는다 (화면 밖 버퍼에 그리므로). */
    @org.spongepowered.asm.mixin.injection.Redirect(method = {"update", "createProjectionMatrixForCulling"},
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;getWidth()I"))
    private int newyearcountdown$filmWidth(com.mojang.blaze3d.platform.Window window) {
        int w = dev.newyear.countdown.client.replay.ReplayExport.passWidth();
        return w > 0 ? w : window.getWidth();
    }

    @org.spongepowered.asm.mixin.injection.Redirect(method = {"update", "createProjectionMatrixForCulling"},
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;getHeight()I"))
    private int newyearcountdown$filmHeight(com.mojang.blaze3d.platform.Window window) {
        int h = dev.newyear.countdown.client.replay.ReplayExport.passHeight();
        return h > 0 ? h : window.getHeight();
    }

    /** 포토부스 미리보기: 화면의 촬영 틀이 사진 한 컷의 화각이 되도록 시야각을 넓힌다. 짠 시점은 원작 화각(45도)으로 좁힌다. */
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void newyearcountdown$photoFov(float partialTicks, CallbackInfoReturnable<Float> cir) {
        double[] film = dev.newyear.countdown.client.replay.ReplayExport.camera();
        if (film != null) {
            cir.setReturnValue((float) film[5]);
        } else if (dev.newyear.countdown.client.PhotoBoothSession.isViewing()) {
            cir.setReturnValue(dev.newyear.countdown.client.PhotoBoothSession.fov(cir.getReturnValue()));
        } else if (JjanCamera.active()) {
            cir.setReturnValue(JjanCamera.fov(cir.getReturnValue()));
        } else if (dev.newyear.countdown.client.MatchSession.viewing()) {
            cir.setReturnValue(dev.newyear.countdown.client.MatchSession.fov(cir.getReturnValue()));
        } else {
            float zoom = dev.newyear.countdown.client.DartsClient.zoom();   // 다트를 겨누면 다가가 보인다
            if (zoom < 1f) cir.setReturnValue(cir.getReturnValue() * zoom);
        }
    }
}
