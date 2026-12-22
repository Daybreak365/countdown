package dev.newyear.countdown.client.decor;

import com.mojang.blaze3d.platform.Transparency;
import dev.newyear.countdown.ModReg;
import java.util.List;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

/** 위치와 이웃을 보고 면을 직접 내보내는 블록 모델들의 공통 부분. */
abstract class Baked implements BlockStateModel {
    private final Material.Baked particle;
    private final int flags;

    Baked(Material.Baked particle, boolean animated) {
        this.particle = particle;
        this.flags = animated ? 2 : 0;
    }

    static Material.Baked sprite(ModelBaker baker, String path) {
        return baker.materials().get(new Material(ModReg.id("block/decor/" + path)), () -> "newyearcountdown decor " + path);
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> output) {}

    @Override
    public Material.Baked particleMaterial() {
        return particle;
    }

    @Override
    public int materialFlags() {
        return flags;
    }

    /** 판 좌표(1/16 칸)의 네 점. 왼쪽 위 → 왼쪽 아래 → 오른쪽 아래 → 오른쪽 위 차례이고 uv 는 스프라이트의 0~1. */
    static void quad(QuadEmitter e, Material.Baked m, float[] p, float u0, float v0, float u1, float v1, Direction cull, int color, boolean glow) {
        e.pos(0, p[0], p[1], p[2]).pos(1, p[3], p[4], p[5]).pos(2, p[6], p[7], p[8]).pos(3, p[9], p[10], p[11]);
        e.uv(0, u0, v0).uv(1, u0, v1).uv(2, u1, v1).uv(3, u1, v0);
        e.color(color, color, color, color);
        e.cullFace(cull);
        e.nominalFace(cull);
        e.materialBake(m, MutableQuadView.BAKE_NORMALIZED);
        if (glow) e.emissive(true);
        e.emit();
    }

    /**
     * 판 좌표계의 상자 (1/16 칸). 뒷면은 빼고 그린다. 텍스처는 16×16 재질 한 장을 자리 그대로 대어, 이웃 상자와 결이 이어진다.
     */
    static void box(QuadEmitter e, Frame f, Material.Baked m, float x0, float y0, float z0, float x1, float y1, float z1, int color, boolean glow) {
        face(e, f, m, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, 16 - y1, x1, 16 - y0, color, glow);   // 앞
        face(e, f, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, z0, x1, z1, color, glow);             // 위
        face(e, f, m, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, z0, x1, z1, color, glow);             // 아래
        face(e, f, m, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, z0, 16 - y1, z1, 16 - y0, color, glow);   // 왼쪽
        face(e, f, m, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, z0, 16 - y1, z1, 16 - y0, color, glow);   // 오른쪽
    }

    static void face(QuadEmitter e, Frame f, Material.Baked m, float ax, float ay, float az, float bx, float by, float bz,
                     float cx, float cy, float cz, float dx, float dy, float dz, float u0, float v0, float u1, float v1, int color, boolean glow) {
        float[] p = new float[12], q = {ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz};
        for (int i = 0; i < 4; i++) {
            float x = q[i * 3] / 16, y = q[i * 3 + 1] / 16, z = q[i * 3 + 2] / 16;
            p[i * 3] = f.px(x, y, z);
            p[i * 3 + 1] = f.py(x, y, z);
            p[i * 3 + 2] = f.pz(x, y, z);
        }
        float[] u = wrap(u0, u1), v = wrap(v0, v1);
        quad(e, m, p, u[0], v[0], u[1], v[1], null, color, glow);
    }

    /** 재질 텍스처 범위(0~16)를 벗어나지 않게 통째로 옮긴다. */
    static float[] wrap(float a, float b) {
        float w = Math.min(16, b - a), s = a - (float) Math.floor(a / 16) * 16;
        if (s + w > 16) s = 16 - w;
        return new float[]{s / 16, (s + w) / 16};
    }
}
