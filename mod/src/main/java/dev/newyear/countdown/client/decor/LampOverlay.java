package dev.newyear.countdown.client.decor;

import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 블록 엔티티가 없는 조명(마키·벽등·가로등·바 조명·고드름·간접조명…)의 행사 색. 블록 모델에서 빛나는 면만 골라 아주 조금 부풀려 덧칠하고,
 * 가운데에 번지는 빛을 하나 단다. 블록 상태와 실제 광원은 바꾸지 않는다.
 */
final class LampOverlay {
    private LampOverlay() {}

    private static final float OUT = 0.004f;

    static void build(DecorMesh m, ClientLevel level, BlockPos p, BlockState s) {
        if (s.isAir()) return;
        MutableMesh mesh = Renderer.get().mutableMesh();
        Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(s).emitQuads(mesh.emitter(), level, p, s, RandomSource.create(s.getSeed(p)), d -> false);
        int index = p.getX() + p.getY() + p.getZ() & 0x7FFF;
        long anim = DecorMesh.anim(DecorMesh.OVERLAY, 3, false, index);
        float[] box = {9, 9, 9, -9, -9, -9};
        mesh.forEach(q -> {
            if (!q.emissive() && q.lightmap(0) < 0xE0) return;
            var n = q.faceNormal();
            float[] pos = new float[12], u = new float[4], v = new float[4];
            for (int i = 0; i < 4; i++) {
                float x = q.x(i), y = q.y(i), z = q.z(i);
                pos[i * 3] = x + n.x() * OUT;
                pos[i * 3 + 1] = y + n.y() * OUT;
                pos[i * 3 + 2] = z + n.z() * OUT;
                u[i] = q.u(i);
                v[i] = q.v(i);
                box[0] = Math.min(box[0], x);
                box[1] = Math.min(box[1], y);
                box[2] = Math.min(box[2], z);
                box[3] = Math.max(box[3], x);
                box[4] = Math.max(box[4], y);
                box[5] = Math.max(box[5], z);
            }
            m.raw(DecorMesh.GLASS, pos, u, v, -1, anim, 0);
        });
        if (box[3] < box[0]) return;
        float w = Math.max(box[3] - box[0], Math.max(box[4] - box[1], box[5] - box[2]));
        m.glow((box[0] + box[3]) / 2, (box[1] + box[4]) / 2, (box[2] + box[5]) / 2, 0.3f + w * 0.5f, 0xFFFFFF, 0.4f, anim);
    }
}
