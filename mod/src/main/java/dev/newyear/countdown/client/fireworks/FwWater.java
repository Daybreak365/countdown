package dev.newyear.countdown.client.fireworks;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.system.MemoryUtil;

/**
 * 물 반사용 수면 지도. 카메라 둘레 512×512 칸의 맨 위 블록 높이와 그 블록이 물인지를 모은다.
 *
 * <p>반사면(한 높이)은 '지금 보이는 물'로 고른다: 화면 아래쪽으로 시선을 고르게 쏘아 높이 지도 위에서
 * 처음 닿는 칸이 물이면 그 수면 높이에 한 표. 화면을 많이 차지하는 물일수록 표가 많고, 발판·언덕에 가린 물은
 * 닿지 않으니 표가 없다. 물이 안 보이면(하늘을 올려다볼 때) 지금 반사면을 그대로 둔다.
 * 반사면 높이의 물인 칸만 마스크에 1.
 *
 * <p>셰이더는 시선이 반사면과 만나는 점이 마스크 위면, 거울에 비친 불꽃을 그 자리에 더한다.
 * 텍스처 주소는 세계 좌표를 512 로 나눈 나머지(고리 모양)라 카메라가 움직여도 새 청크만 다시 읽는다.
 */
final class FwWater {
    static final int N = 512;
    private static final int C = N / 16;
    private static final short NO_DATA = Short.MIN_VALUE;
    private static final int MISS = Integer.MIN_VALUE;
    /** 물 블록 위쪽 면의 높이(원천 물, 위가 공기일 때 8/9). */
    private static final float SURFACE = 8f / 9f;
    /** 반사면을 고르는 시선 (가로 × 세로). */
    private static final int RAYS_X = 16, RAYS_Y = 12;

    /** 칸마다 맨 위 블록 높이 (NO_DATA = 아직 모름) 와 그 블록이 물인지. */
    private final short[] top = new short[N * N];
    private final byte[] wet = new byte[N * N];
    private final byte[] mask = new byte[N * N];
    private final long[] chunkKey = new long[C * C];
    /** 아직 읽지 못한 청크로 비워 둔 자리 (같은 청크를 매번 다시 비우지 않게). */
    private final long[] clearedKey = new long[C * C];
    private final int[] votes = new int[4096];
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private int originX, originZ;
    private int plane = Integer.MIN_VALUE;
    private boolean dirty, maskStale;
    private int uploadWait, sinceVote, refresh;
    private GpuTexture tex;
    private GpuTextureView view;
    private ByteBuffer upload;
    private ClientLevel lastLevel;

    FwWater() {
        reset();
    }

    private void reset() {
        Arrays.fill(top, NO_DATA);
        Arrays.fill(wet, (byte) 0);
        Arrays.fill(mask, (byte) 0);
        Arrays.fill(chunkKey, Long.MIN_VALUE);
        Arrays.fill(clearedKey, Long.MIN_VALUE);
        plane = Integer.MIN_VALUE;
        dirty = true;
    }

    /** 반사면이 있는지(보이는 물을 찾았는지). */
    boolean active() {
        return plane != Integer.MIN_VALUE && view != null;
    }

    /** 반사면의 세계 높이. */
    float planeY() {
        return plane + SURFACE;
    }

    int originX() {
        return originX;
    }

    int originZ() {
        return originZ;
    }

    GpuTextureView view() {
        return view;
    }

    /**
     * 새 청크를 budget 개까지 읽고, 가끔 반사면을 다시 고른다.
     *
     * @param v 카메라 앞·오른쪽·위 단위 벡터(9개)와 화면 가로·세로 반각의 탄젠트(2개)
     */
    void update(ClientLevel level, double camX, double camY, double camZ, float[] v, int budget) {
        if (level != lastLevel) {
            reset();
            lastLevel = level;
        }
        int ccx = (int) Math.floor(camX) >> 4, ccz = (int) Math.floor(camZ) >> 4;
        int cx0 = ccx - C / 2, cz0 = ccz - C / 2;
        originX = cx0 << 4;
        originZ = cz0 << 4;
        int done = 0;
        for (int ring = 0; ring <= C / 2 && done < budget; ring++) {
            for (int dx = -ring; dx <= ring && done < budget; dx++) {
                for (int dz = -ring; dz <= ring && done < budget; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int cx = ccx + dx, cz = ccz + dz;
                    if (cx < cx0 || cx >= cx0 + C || cz < cz0 || cz >= cz0 + C) continue;
                    int slot = (cx & (C - 1)) * C + (cz & (C - 1));
                    long key = (long) cx << 32 | (cz & 0xffffffffL);
                    if (chunkKey[slot] != key) {
                        if (scan(level, cx, cz)) {
                            chunkKey[slot] = key;
                            done++;
                        } else if (clearedKey[slot] != key) {
                            // 이 자리에 남은 것은 512칸 떨어진 다른 청크다: 비워 둔다
                            clearSlot(slot);
                            clearedKey[slot] = key;
                            chunkKey[slot] = Long.MIN_VALUE;
                        }
                    }
                }
            }
        }
        // 한 프레임에 한 청크씩 다시 읽어 바뀐 물(새로 판 연못 등)을 따라간다
        refresh = (refresh + 1) % (C * C);
        long rk = chunkKey[refresh];
        if (rk != Long.MIN_VALUE) scan(level, (int) (rk >> 32), (int) rk);

        if (++sinceVote >= 10 || plane == Integer.MIN_VALUE && done > 0) {
            sinceVote = 0;
            vote(camX, camY, camZ, v);
        }
        if (maskStale) rebuildMask();
    }

    /** 청크 하나의 맨 위 블록을 읽는다. 아직 받지 않은 청크면 false (다음에 다시). */
    private boolean scan(ClientLevel level, int cx, int cz) {
        LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
        if (chunk == null) return false;
        int bx = (cx & (C - 1)) << 4, bz = (cz & (C - 1)) << 4;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
                pos.set((cx << 4) + lx, y, (cz << 4) + lz);
                byte w = chunk.getFluidState(pos).is(FluidTags.WATER) ? (byte) 1 : 0;
                short t = (short) Math.max(-2048, Math.min(2047, y));
                int i = (bx + lx) + N * (bz + lz);
                top[i] = t;
                wet[i] = w;
                byte m = w != 0 && plane != Integer.MIN_VALUE && t == plane ? (byte) 255 : 0;
                if (mask[i] != m) {
                    mask[i] = m;
                    dirty = true;
                }
            }
        }
        return true;
    }

    private void clearSlot(int slot) {
        int bx = (slot / C) << 4, bz = (slot % C) << 4;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int i = (bx + lx) + N * (bz + lz);
                top[i] = NO_DATA;
                wet[i] = 0;
                if (mask[i] != 0) {
                    mask[i] = 0;
                    dirty = true;
                }
            }
        }
    }

    /**
     * 화면(과 그 조금 아래, 곧 내려다볼 곳)으로 시선을 고르게 쏘아 처음 닿는 물의 높이에 표를 준다.
     * 지금 반사면은 새 후보의 3/4 이상 표를 얻는 동안 유지해 두 높이 사이를 오가며 깜빡이지 않게 한다.
     */
    private void vote(double camX, double camY, double camZ, float[] v) {
        Arrays.fill(votes, 0);
        int total = 0;
        for (int j = 0; j < RAYS_Y; j++) {
            float sy = -1.6f + 2.6f * (j + 0.5f) / RAYS_Y;
            for (int i = 0; i < RAYS_X; i++) {
                float sx = -1f + 2f * (i + 0.5f) / RAYS_X;
                float dx = v[0] + v[3] * sx * v[9] + v[6] * sy * v[10];
                float dy = v[1] + v[4] * sx * v[9] + v[7] * sy * v[10];
                float dz = v[2] + v[5] * sx * v[9] + v[8] * sy * v[10];
                float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len < 1e-6f || dy / len > -0.02f) continue;
                int h = march(camX, camY, camZ, dx / len, dy / len, dz / len);
                if (h != MISS) {
                    votes[h + 2048]++;
                    total++;
                }
            }
        }
        if (total < 3) return;   // 물이 거의 안 보인다: 지금 반사면 그대로
        int best = MISS, bestV = 0;
        for (int k = 0; k < votes.length; k++) {
            if (votes[k] > bestV) {
                bestV = votes[k];
                best = k - 2048;
            }
        }
        if (plane != MISS && best != plane && votes[plane + 2048] * 4 >= bestV * 3) return;
        if (best != plane) {
            plane = best;
            maskStale = true;
        }
    }

    /**
     * 높이 지도 위를 칸 단위로 걸어(2차원 DDA) 시선이 처음 닿는 칸을 찾는다.
     * 그 칸 윗면에 닿았고 물이면 그 높이, 땅·벽·창 밖이면 MISS.
     * 카메라 바로 둘레에서 카메라보다 높은 칸은 지붕·나무 그늘로 보고 건너뛴다(높이 지도는 처마 밑을 모른다).
     */
    private int march(double ox, double oy, double oz, float dx, float dy, float dz) {
        double hl = Math.sqrt(dx * dx + dz * dz);
        double slope = hl < 1e-6 ? -1e6 : dy / hl;   // 가로 한 칸마다 높이 변화
        double ndx = hl < 1e-6 ? 0 : dx / hl, ndz = hl < 1e-6 ? 0 : dz / hl;
        int x = (int) Math.floor(ox), z = (int) Math.floor(oz);
        int stepX = ndx > 0 ? 1 : -1, stepZ = ndz > 0 ? 1 : -1;
        double tDX = Math.abs(ndx) < 1e-9 ? Double.MAX_VALUE : 1 / Math.abs(ndx);
        double tDZ = Math.abs(ndz) < 1e-9 ? Double.MAX_VALUE : 1 / Math.abs(ndz);
        double tMX = Math.abs(ndx) < 1e-9 ? Double.MAX_VALUE : (stepX > 0 ? x + 1 - ox : ox - x) * tDX;
        double tMZ = Math.abs(ndz) < 1e-9 ? Double.MAX_VALUE : (stepZ > 0 ? z + 1 - oz : oz - z) * tDZ;
        double s0 = 0;
        for (int n = 0; n < 2 * N; n++) {
            int lx = x - originX, lz = z - originZ;
            if (lx < 0 || lz < 0 || lx >= N || lz >= N) return MISS;
            double s1 = Math.min(Math.min(tMX, tMZ), 1e5);
            int i = (x & (N - 1)) + N * (z & (N - 1));
            short t = top[i];
            if (t != NO_DATA && !(s0 < 8 && t + 1 > oy + 0.5)) {
                boolean w = wet[i] != 0;
                double surf = t + (w ? SURFACE : 1.0);
                double yOut = oy + slope * s1;
                if (yOut <= surf) {
                    double yIn = oy + slope * s0;
                    return w && yIn >= surf - 0.02 ? t : MISS;
                }
            }
            if (s1 >= 1e5 || oy + slope * s1 < -2048) return MISS;
            s0 = s1;
            if (tMX < tMZ) {
                tMX += tDX;
                x += stepX;
            } else {
                tMZ += tDZ;
                z += stepZ;
            }
        }
        return MISS;
    }

    private void rebuildMask() {
        for (int i = 0; i < mask.length; i++) mask[i] = plane != MISS && wet[i] != 0 && top[i] == plane ? (byte) 255 : 0;
        maskStale = false;
        dirty = true;
    }

    void upload(CommandEncoder enc) {
        if (tex == null) {
            tex = RenderSystem.getDevice().createTexture("newyearcountdown fireworks water",
                    GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, GpuFormat.R8_UNORM, N, N, 1, 1);
            view = RenderSystem.getDevice().createTextureView(tex);
            upload = MemoryUtil.memAlloc(mask.length);
            dirty = true;
        }
        if (uploadWait > 0) uploadWait--;
        if (!dirty || uploadWait > 0) return;
        upload.clear();
        upload.put(mask).flip();
        enc.writeToTexture(tex, upload, 0, 0, 0, 0, N, N);
        dirty = false;
        uploadWait = 6;
    }

    void close() {
        if (view != null) view.close();
        if (tex != null) tex.close();
        if (upload != null) MemoryUtil.memFree(upload);
        view = null;
        tex = null;
        upload = null;
        Arrays.fill(chunkKey, Long.MIN_VALUE);
        Arrays.fill(clearedKey, Long.MIN_VALUE);
    }
}
