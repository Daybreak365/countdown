package dev.newyear.countdown.client.fireworks;

import net.minecraft.client.renderer.state.LightmapRenderState;
import org.joml.Vector3f;

/**
 * 불꽃이 땅·눈밭·얼굴을 그 색으로 비추게 한다.
 * 라이트맵의 하늘빛 세기와 색을 잠깐 올려, 하늘이 트인 곳(하늘빛이 닿는 곳)만 물든다. 실내는 그대로 어둡다.
 * 번개가 칠 때 바닐라가 하늘빛을 올리는 방법과 같다.
 */
public final class FireworksLight {
    private FireworksLight() {}

    private static volatile float r, g, b;
    private static boolean wasActive;

    static void set(float nr, float ng, float nb) {
        r = nr;
        g = ng;
        b = nb;
    }

    private static boolean active() {
        return r + g + b > 0.004f;
    }

    /** 이번 프레임에 라이트맵을 다시 그려야 하는지 (빛이 있거나, 방금 꺼져서 되돌려야 할 때). */
    public static boolean needsUpdate() {
        return active() || wasActive;
    }

    public static void apply(LightmapRenderState s) {
        if (!active()) {
            wasActive = false;
            return;
        }
        wasActive = true;
        float lr = r, lg = g, lb = b;
        float lum = Math.min(1.2f, Math.max(lr, Math.max(lg, lb)));
        s.skyFactor = Math.min(1f, s.skyFactor + lum * 0.55f);
        float m = Math.max(1e-4f, lum);
        Vector3f tint = new Vector3f(lr / m, lg / m, lb / m);
        Vector3f sky = new Vector3f(s.skyLightColor.x(), s.skyLightColor.y(), s.skyLightColor.z());
        sky.lerp(tint, Math.min(0.8f, lum * 1.2f));
        s.skyLightColor = sky;
        s.ambientColor = new Vector3f(s.ambientColor.x() + lr * 0.04f, s.ambientColor.y() + lg * 0.04f, s.ambientColor.z() + lb * 0.04f);
        s.needsUpdate = true;
    }
}
