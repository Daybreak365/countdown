package dev.newyear.countdown.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.newyear.countdown.jjan.JjanCatalog;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 받침 접시가 있는 찻잔: 잔과 받침을 따로 그릴 수 있어서, 잔을 들어도 받침은 탁자에 남는다. */
class JjanSaucerTest {
    private static final JjanCatalog CAT = JjanCatalog.load();

    private static Vertices draw(JjanGlassMesh mesh, int part) {
        Vertices out = new Vertices();
        mesh.shell(out, new PoseStack().last(), 0, 1f, 0, true, -1, 1f, part);
        return out;
    }

    @Test
    void teacupSplitsIntoCupAndSaucer() {
        JjanCatalog.Glass tea = CAT.glass("teacup");
        assertEquals(2, tea.saucer());
        JjanGlassMesh mesh = JjanGlassMesh.of(tea);
        Vertices all = draw(mesh, JjanGlassMesh.ALL), cup = draw(mesh, JjanGlassMesh.CUP), plate = draw(mesh, JjanGlassMesh.PLATE);
        assertTrue(plate.quads() > 0, "받침이 있다");
        assertEquals(0, plate.minY(), 1e-6);
        assertEquals(tea.saucer(), plate.maxY(), 1e-6, "받침은 아래 두 층 안에만");
        assertEquals(1, cup.minY(), 1e-6, "잔 굽은 받침 바닥 위에 얹혀 있다 (굽까지 잔과 함께 들린다)");
        assertEquals(tea.height(), cup.maxY(), 1e-6);
        // 따로 그릴 때만 생기는 면: 잔 굽 바닥과 그 아래 받침 윗면, 굽 칸마다 한 쌍
        int foot = 0;
        int[] v = tea.voxels();
        for (int i = 0; i + 3 < v.length; i += 4) if (v[i + 1] == 1 && Math.hypot(v[i] + 0.5, v[i + 2] + 0.5) < 3) foot++;
        assertTrue(foot > 0);
        assertEquals(2 * foot, cup.quads() + plate.quads() - all.quads());
    }

    @Test
    void glassesWithoutSaucerAreDrawnWhole() {
        for (JjanCatalog.Glass g : CAT.glasses()) {
            if (g.saucer() > 0) continue;
            JjanGlassMesh mesh = JjanGlassMesh.of(g);
            assertEquals(draw(mesh, JjanGlassMesh.ALL).quads(), draw(mesh, JjanGlassMesh.CUP).quads(), g.id());
            assertEquals(0, draw(mesh, JjanGlassMesh.PLATE).quads(), g.id());
        }
    }

    private static final class Vertices implements VertexConsumer {
        final List<Float> y = new ArrayList<>();

        int quads() {
            return y.size() / 4;
        }

        float minY() {
            return (float) y.stream().mapToDouble(Float::doubleValue).min().orElse(Double.NaN);
        }

        float maxY() {
            return (float) y.stream().mapToDouble(Float::doubleValue).max().orElse(Double.NaN);
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { this.y.add(y); return this; }
        @Override public VertexConsumer setColor(int color) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setUv3(float u, float v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
        @Override public VertexConsumer setLineWidth(float width) { return this; }
    }
}
