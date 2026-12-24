package dev.newyear.countdown.client.cigar;

import dev.newyear.countdown.client.fireworks.FireworksClient;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;

/** 연기를 비추는 빛: 둘레의 빛나는 블록(색은 블록 종류나 네온의 색 설정에서)과 터지는 불꽃. */
final class SmokeLights {
    static final int MAX = 32;

    /** 세계 좌표의 빛 하나. rgb 는 흰 벽에 1 을 주는 밝기 기준의 선형 색 × 세기. */
    record Light(double x, double y, double z, float r, float g, float b, float size, float reach) {
        float power() {
            return Math.max(r, Math.max(g, b)) * size * size;
        }
    }

    private final List<Light> blocks = new ArrayList<>();
    private int age = 1000;
    private long at = Long.MIN_VALUE;

    /** 둘레 블록을 다시 훑는다 (10틱에 한 번 또는 카메라가 두 블록 넘게 움직였을 때). */
    void update(ClientLevel level, double cx, double cy, double cz) {
        BlockPos c = BlockPos.containing(cx, cy, cz);
        long key = BlockPos.asLong(c.getX() >> 1, c.getY() >> 1, c.getZ() >> 1);
        if (++age < 40 && key == at) return;
        age = 0;
        at = key;
        blocks.clear();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int r = 11, ry = 8;
        for (int sy = SectionPos.blockToSectionCoord(c.getY() - ry); sy <= SectionPos.blockToSectionCoord(c.getY() + ry); sy++)
            for (int sx = SectionPos.blockToSectionCoord(c.getX() - r); sx <= SectionPos.blockToSectionCoord(c.getX() + r); sx++)
                for (int sz = SectionPos.blockToSectionCoord(c.getZ() - r); sz <= SectionPos.blockToSectionCoord(c.getZ() + r); sz++) {
                    LevelChunk ch = level.getChunkSource().getChunk(sx, sz, false);
                    int si = level.getSectionIndexFromSectionY(sy);
                    if (ch == null || si < 0 || si >= ch.getSectionsCount()) continue;
                    var sec = ch.getSection(si);
                    if (sec.hasOnlyAir() || !sec.maybeHas(s -> s.getLightEmission() > 0)) continue;
                    for (int i = 0; i < 4096; i++) {
                        BlockState s = sec.getBlockState(i & 15, i >> 8, i >> 4 & 15);
                        int e = s.getLightEmission();
                        if (e <= 3) continue;
                        p.set((sx << 4) + (i & 15), (sy << 4) + (i >> 8), (sz << 4) + (i >> 4 & 15));
                        if (Math.abs(p.getX() - c.getX()) > r || Math.abs(p.getZ() - c.getZ()) > r || Math.abs(p.getY() - c.getY()) > ry) continue;
                        add(level, p, s, e);
                    }
                }
        merge();
        // 가까이서 많이 비추는 것부터
        blocks.sort((a, b) -> Double.compare(weight(b, cx, cy, cz), weight(a, cx, cy, cz)));
    }

    private static double weight(Light l, double x, double y, double z) {
        double d = (l.x - x) * (l.x - x) + (l.y - y) * (l.y - y) + (l.z - z) * (l.z - z);
        return l.power() / (d + 1);
    }

    private void add(ClientLevel level, BlockPos p, BlockState s, int e) {
        float[] c = color(level, p, s);
        // 눈은 방의 등불 색에 얼마쯤 익는다: 채도를 조금 낮춘다
        float y = c[0] * 0.3f + c[1] * 0.6f + c[2] * 0.1f;
        c = new float[]{c[0] + (y - c[0]) * 0.35f, c[1] + (y - c[1]) * 0.35f, c[2] + (y - c[2]) * 0.35f};
        float k = (float) Math.pow(e / 15.0, 1.4) * 6.5f;
        blocks.add(new Light(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, c[0] * k, c[1] * k, c[2] * k, 1.5f, e * 0.8f + 1));
    }

    /** 붙어 있는 같은 색 빛은 하나로 뭉친다 (마키 전구 줄·빛나는 천장). */
    private void merge() {
        for (int i = 0; i < blocks.size(); i++) {
            Light a = blocks.get(i);
            double w = 1, x = a.x, y = a.y, z = a.z;
            float r = a.r, g = a.g, b = a.b;
            for (int j = blocks.size() - 1; j > i; j--) {
                Light o = blocks.get(j);
                double d = Math.abs(o.x - a.x) + Math.abs(o.y - a.y) + Math.abs(o.z - a.z);
                if (d > 2.1) continue;
                x += o.x;
                y += o.y;
                z += o.z;
                r += o.r;
                g += o.g;
                b += o.b;
                w++;
                blocks.remove(j);
            }
            if (w > 1) {
                float k = (float) (Math.pow(w, 0.75) / w);
                blocks.set(i, new Light(x / w, y / w, z / w, r * k, g * k, b * k, a.size, a.reach + 1));
            }
        }
    }

    /** 빛의 색 (선형, 가장 밝은 성분이 1 쯤). */
    private static float[] color(ClientLevel level, BlockPos p, BlockState s) {
        BlockEntity be = s.hasBlockEntity() ? level.getBlockEntity(p) : null;
        if (be instanceof dev.newyear.countdown.decor.DecorEntity d) {
            for (String key : new String[]{"Color", "GlowColor"}) {
                var f = d.def().field(key);
                if (f != null) return lin(d.color(key));
            }
        }
        String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        if (id.contains("soul")) return new float[]{0.18f, 0.75f, 0.95f};
        if (id.contains("redstone")) return new float[]{1f, 0.12f, 0.06f};
        if (id.contains("sea_lantern") || id.contains("beacon")) return new float[]{0.72f, 0.95f, 1f};
        if (id.contains("end_rod")) return new float[]{0.95f, 0.9f, 1f};
        if (id.contains("amethyst") || id.contains("portal") || id.contains("crying")) return new float[]{0.6f, 0.3f, 1f};
        if (id.contains("verdant")) return new float[]{0.4f, 1f, 0.45f};
        if (id.contains("pearlescent")) return new float[]{0.95f, 0.5f, 0.95f};
        if (id.contains("snowflake") || id.contains("icicle")) return new float[]{0.6f, 0.82f, 1f};
        if (id.contains("fire") || id.contains("lava") || id.contains("magma") || id.contains("torch") || id.contains("candle") || id.contains("cheong")) return new float[]{1f, 0.42f, 0.12f};
        if (id.endsWith("_stained_glass") || id.contains("neon")) return lin(s.getMapColor(level, p).col);
        MapColor m = s.getMapColor(level, p);
        if (id.contains("lamp") || id.contains("lantern") || id.contains("glowstone") || id.contains("shroomlight") || m == MapColor.NONE) return new float[]{1f, 0.62f, 0.3f};
        return new float[]{1f, 0.68f, 0.38f};
    }

    static float[] lin(int rgb) {
        return new float[]{lin1(rgb >> 16 & 255), lin1(rgb >> 8 & 255), lin1(rgb & 255)};
    }

    private static float lin1(int v) {
        return (float) Math.pow(v / 255.0, 2.2);
    }

    /** 이번 프레임에 쓸 빛 (많아야 max 개): 블록 + 불꽃 + 넘겨준 가까운 빛. */
    List<Light> collect(int max, List<Light> extra) {
        List<Light> out = new ArrayList<>(extra);
        FireworksClient.smokeLights((x, y, z, r, g, b, i, radius) -> {
            if (out.size() < max) out.add(new Light(x, y, z, r * i, g * i, b * i, radius, 400f));
        });
        for (Light l : blocks) {
            if (out.size() >= max) break;
            out.add(l);
        }
        return out;
    }
}
