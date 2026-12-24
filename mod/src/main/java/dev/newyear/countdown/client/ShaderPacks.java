package dev.newyear.countdown.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.newyear.countdown.NewYearCountdown;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fStack;

/**
 * 친구가 Iris 로 쉐이더 팩을 쓸 때 (선택 모드, 없으면 아무 일도 하지 않는다).
 * <p>
 * Iris 는 월드를 그리는 동안 제가 모르는 파이프라인을 모두 건너뛴다. 그래서 기기는 바닐라 렌더 타입으로 돌려 그리고 (MeshGpu),
 * 제 셰이더가 꼭 필요한 것(꾸미기 조명·불꽃)은 Iris 가 화면을 다 만든 뒤, 손을 그리기 전에 그 위에 그린다.
 */
public final class ShaderPacks {
    private static Object api;
    private static Method inUse;
    private static boolean active;
    private static final List<Consumer<CameraRenderState>> LATE = new ArrayList<>();
    private static GpuBufferSlice fog;

    private ShaderPacks() {}

    public static void init() {
        try {
            Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            api = c.getMethod("getInstance").invoke(null);
            inUse = c.getMethod("isShaderPackInUse");
            Class<?> program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
            Method assign = c.getMethod("assignPipeline", RenderPipeline.class, program);
            for (Object p : program.getEnumConstants()) if (p.toString().equals("EMISSIVE_ENTITIES")) assign.invoke(api, GlowLayer.PIPELINE, p);
        } catch (ClassNotFoundException e) {
            // Iris 가 없다
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            NewYearCountdown.LOGGER.warn("[그리기] Iris 와 맞추지 못했습니다. 쉐이더를 켜면 일부가 보이지 않을 수 있습니다", e);
        }
    }

    /** 월드를 그리기 시작할 때 한 번: 한 프레임 안에서는 값이 바뀌지 않는다. */
    public static void frame() {
        active = inUse();
    }

    /** 쉐이더 팩이 켜져 있는가 (바로 물어본다). */
    static boolean inUse() {
        if (inUse == null) return false;
        try {
            return (Boolean) inUse.invoke(api);
        } catch (ReflectiveOperationException | RuntimeException e) {
            inUse = null;
            return false;
        }
    }

    /** 지금 쉐이더 팩으로 그리는 중인가. */
    public static boolean active() {
        return active;
    }

    /** 쉐이더 팩을 쓸 때만, 월드가 끝난 뒤에 그릴 것. */
    public static void late(Consumer<CameraRenderState> draw) {
        LATE.add(draw);
    }

    /** END_MAIN: 월드 안개를 기억해 둔다. */
    public static void remember() {
        if (active) fog = RenderSystem.getShaderFog();
    }

    /** 월드를 다 그린 뒤, 깊이를 지우고 손을 그리기 전 (GameRendererMixin). */
    public static void drawLate(CameraRenderState cam) {
        if (!active) return;
        GpuBufferSlice before = RenderSystem.getShaderFog();
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.mul(cam.viewRotationMatrix);
        if (fog != null) RenderSystem.setShaderFog(fog);
        try {
            for (Consumer<CameraRenderState> d : LATE) d.accept(cam);
        } finally {
            if (before != null) RenderSystem.setShaderFog(before);
            view.popMatrix();
            fog = null;
        }
    }
}
