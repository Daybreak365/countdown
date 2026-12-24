package dev.newyear.countdown.client.cigar;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.nio.ByteBuffer;
import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.lwjgl.system.MemoryUtil;

/**
 * 가장 넓은 연기 격자(L0)에 맞춘 벽 지도. 칸마다 r = 막힘, g = 하늘이 트인 정도, b = 블록 빛.
 * 블록의 실제 충돌 모양(계단·반 블록·탁자·열린 문)을 격자 칸으로 새긴다. 격자가 블록 단위로 옮겨 가거나 블록이 바뀔 때만 다시 만든다.
 */
final class SmokeWalls implements AutoCloseable {
    final int nx, ny, nz, per, tiles;
    private final int bx, by, bz;
    private final BlockState[] states;
    private final byte[] sky, block;
    private final byte[] data;
    private final ByteBuffer upload;
    private final Reference2ObjectOpenHashMap<BlockState, boolean[]> masks = new Reference2ObjectOpenHashMap<>();
    private static final boolean[] EMPTY = {};
    final Gpu.Tex tex;
    private int ox = Integer.MIN_VALUE, oy, oz;
    private boolean dirty = true;
    private int age;
    /** 격자 안에서 하늘이 트인 칸의 몫 (바깥이면 1 에 가깝다). */
    float open;
    /** 둘레의 뜨거운 블록: 자리와 세기. 그 위로 오르는 공기가 연기를 끌어 올린다. */
    final java.util.List<float[]> heats = new java.util.ArrayList<>();

    private static float heat(BlockState s) {
        var b = s.getBlock();
        if (b instanceof net.minecraft.world.level.block.CampfireBlock) return s.getValue(net.minecraft.world.level.block.CampfireBlock.LIT) ? 1 : 0;
        if (b instanceof net.minecraft.world.level.block.BaseFireBlock) return 1.1f;
        if (b instanceof net.minecraft.world.level.block.AbstractFurnaceBlock) return s.getValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT) ? 0.3f : 0;
        if (b instanceof net.minecraft.world.level.block.TorchBlock) return 0.12f;
        return s.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) ? 0.8f : 0;
    }

    SmokeWalls(int nx, int ny, int nz, int per, int tiles) {
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
        this.per = per;
        this.tiles = tiles;
        bx = nx / per;
        by = ny / per;
        bz = nz / per;
        states = new BlockState[bx * by * bz];
        sky = new byte[(bx + 2) * (by + 2) * (bz + 2)];
        block = new byte[sky.length];
        int rows = (nz + tiles - 1) / tiles;
        data = new byte[nx * tiles * ny * rows * 4];
        upload = MemoryUtil.memAlloc(data.length);
        tex = new Gpu.Tex("walls", GpuFormat.RGBA8_UNORM, nx * tiles, ny * rows);
    }

    private boolean[] mask(BlockState s) {
        boolean[] m = masks.get(s);
        if (m != null) return m;
        VoxelShape shape;
        try {
            shape = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
        } catch (RuntimeException e) {
            shape = net.minecraft.world.phys.shapes.Shapes.empty();
        }
        // 시가 소품은 놓인 시가의 연기가 나는 자리라 벽이 아니고, 바닥에 깔린 얇은 것(카펫·접시)은 바닥과 같다
        if (s.getBlock() instanceof dev.newyear.countdown.cigar.CigarBlock || !shape.isEmpty() && shape.min(net.minecraft.core.Direction.Axis.Y) < 0.01 && shape.max(net.minecraft.core.Direction.Axis.Y) < 0.5 / per)
            shape = net.minecraft.world.phys.shapes.Shapes.empty();
        // 물과 용암의 겉은 연기에게 바닥이다
        var fluid = s.getFluidState();
        if (!fluid.isEmpty()) shape = net.minecraft.world.phys.shapes.Shapes.or(shape, net.minecraft.world.phys.shapes.Shapes.box(0, 0, 0, 1, Math.max(0.1, fluid.getOwnHeight()), 1));
        if (shape.isEmpty()) m = EMPTY;
        else {
            m = new boolean[per * per * per];
            for (AABB b : shape.toAabbs()) {
                // 칸보다 얇은 판(문·유리판·탁자 윗면)도 한 겹은 막는다
                int[] lo = {lo(b.minX, b.maxX), lo(b.minY, b.maxY), lo(b.minZ, b.maxZ)}, hi = {hi(b.minX, b.maxX, lo[0]), hi(b.minY, b.maxY, lo[1]), hi(b.minZ, b.maxZ, lo[2])};
                for (int z = lo[2]; z < hi[2]; z++) for (int y = lo[1]; y < hi[1]; y++) for (int x = lo[0]; x < hi[0]; x++) m[(z * per + y) * per + x] = true;
            }
        }
        masks.put(s, m);
        return m;
    }

    private int lo(double a, double b) {
        return Math.clamp((int) Math.round(a * per), 0, per - 1);
    }

    private int hi(double a, double b, int lo) {
        return Math.clamp((int) Math.round(b * per), lo + 1, per);
    }

    /** 격자 모서리 블록이 (x, y, z) 일 때의 지도로 맞춘다. */
    void update(ClientLevel level, int x, int y, int z) {
        boolean moved = x != ox || y != oy || z != oz;
        if (!moved && ++age < 8) return;
        age = 0;
        ox = x;
        oy = y;
        oz = z;
        boolean changed = moved;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0, i = 0; k < bz; k++) for (int j = 0; j < by; j++) for (int a = 0; a < bx; a++, i++) {
            BlockState s = level.getBlockState(p.set(x + a, y + j, z + k));
            if (states[i] != s) {
                states[i] = s;
                changed = true;
            }
        }
        if (changed) {
            heats.clear();
            for (int k = 0, i = 0; k < bz; k++) for (int j = 0; j < by; j++) for (int a = 0; a < bx; a++, i++) {
                float q = heat(states[i]);
                if (q > 0 && heats.size() < 6) heats.add(new float[]{x + a + 0.5f, y + j + 0.6f, z + k + 0.5f, q});
            }
        }
        int seen = 0, n = 0;
        for (int k = -1, i = 0; k <= bz; k++) for (int j = -1; j <= by; j++) for (int a = -1; a <= bx; a++, i++) {
            p.set(x + a, y + j, z + k);
            byte s, b;
            if (level.getBlockState(p).isSolidRender()) s = b = -1;
            else {
                s = (byte) level.getBrightness(LightLayer.SKY, p);
                b = (byte) level.getBrightness(LightLayer.BLOCK, p);
                n++;
                if (s >= 14) seen++;
            }
            if (sky[i] != s || block[i] != b) {
                sky[i] = s;
                block[i] = b;
                changed = true;
            }
        }
        open = n == 0 ? 0 : (float) seen / n;
        if (changed) fill();
    }

    private void fill() {
        Arrays.fill(data, (byte) 0);
        int row = nx * tiles * 4;
        // 빛은 두 칸에 한 번만 재서 채운다 (블록 가운데 사이를 부드럽게 잇는다)
        int half = Math.max(1, per / 4);
        for (int z = 0; z < nz; z += half) for (int y = 0; y < ny; y += half) for (int x = 0; x < nx; x += half) {
            float fx = (x + half * 0.5f) / per + 0.5f, fy = (y + half * 0.5f) / per + 0.5f, fz = (z + half * 0.5f) / per + 0.5f;
            int ix = (int) fx, iy = (int) fy, iz = (int) fz;
            fx -= ix;
            fy -= iy;
            fz -= iz;
            float s = 0, b = 0, w = 0;
            for (int c = 0; c < 8; c++) {
                int dx = c & 1, dy = c >> 1 & 1, dz = c >> 2;
                int i = ((iz + dz) * (by + 2) + iy + dy) * (bx + 2) + ix + dx;
                if (sky[i] < 0) continue;
                float k = (dx == 1 ? fx : 1 - fx) * (dy == 1 ? fy : 1 - fy) * (dz == 1 ? fz : 1 - fz);
                s += sky[i] * k;
                b += block[i] * k;
                w += k;
            }
            byte sb = w > 0.01f ? (byte) (int) (s / w * 17) : 0, bb = w > 0.01f ? (byte) (int) (b / w * 17) : 0;
            for (int c = 0; c < half * half * half; c++) {
                int px = x + c % half, py = y + c / half % half, pz = z + c / (half * half);
                if (px >= nx || py >= ny || pz >= nz) continue;
                int o = (py + pz / tiles * ny) * row + (px + pz % tiles * nx) * 4;
                data[o + 1] = sb;
                data[o + 2] = bb;
                data[o + 3] = -1;
            }
        }
        for (int k = 0, i = 0; k < bz; k++) for (int j = 0; j < by; j++) for (int a = 0; a < bx; a++, i++) {
            boolean[] m = mask(states[i]);
            if (m.length == 0) continue;
            for (int c = 0; c < m.length; c++) if (m[c]) {
                int px = a * per + c % per, py = j * per + c / per % per, pz = k * per + c / (per * per);
                data[(py + pz / tiles * ny) * row + (px + pz % tiles * nx) * 4] = -1;
            }
        }
        dirty = true;
    }

    /** 막힌 칸인지 (CPU 쪽 빛·재가 쓴다). 격자 밖이면 false. */
    boolean solid(double x, double y, double z) {
        int px = (int) Math.floor((x - ox) * per), py = (int) Math.floor((y - oy) * per), pz = (int) Math.floor((z - oz) * per);
        if (px < 0 || py < 0 || pz < 0 || px >= nx || py >= ny || pz >= nz) return false;
        return data[((py + pz / tiles * ny) * nx * tiles + px + pz % tiles * nx) * 4] != 0;
    }

    void upload(CommandEncoder enc) {
        if (!dirty) return;
        upload.clear();
        upload.put(data).flip();
        enc.writeToTexture(tex.tex, upload, 0, 0, 0, 0, tex.w, tex.h);
        dirty = false;
    }

    @Override
    public void close() {
        tex.close();
        MemoryUtil.memFree(upload);
    }
}
