package dev.newyear.countdown.client.fireworks;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap;
import java.nio.ByteBuffer;
import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.lwjgl.system.MemoryUtil;

/**
 * 광선 추적 그림자용 블록 점유 격자. 카메라 둘레 128×64×128 칸을 한 칸에 1비트로 담는다(128 KB).
 *
 * <p>칸은 세계 좌표를 격자 크기로 나눈 나머지 자리에 둔다(고리 모양 주소). 그래서 카메라가 움직여도 전체를 옮기지 않고,
 * 새로 들어온 구역(16³ 섹션)만 다시 채운다. 블록이 바뀐 것은 섹션을 차례로 다시 읽어 몇 초 안에 따라잡는다.
 *
 * <p>텍스처는 R8 한 장(가로 128 = x, 세로 128×8 = z + 128·(y/8)), 바이트의 비트 (y mod 8) 가 그 칸이다.
 * 셰이더 {@code fw_frame.glsl} 의 {@code fwSolid} 와 같은 배치.
 */
final class FwVoxels {
    static final int SX = 128, SY = 64, SZ = 128;
    private static final int SEC_X = SX / 16, SEC_Y = SY / 16, SEC_Z = SZ / 16;
    private static final int ROWS = SY / 8;
    private static final long NONE = Long.MIN_VALUE;

    private final byte[] data = new byte[SX * SZ * ROWS];
    private final long[] slotKey = new long[SEC_X * SEC_Y * SEC_Z];
    private final Reference2ByteOpenHashMap<BlockState> occ = new Reference2ByteOpenHashMap<>();
    private int originX, originY, originZ;
    private int refresh;
    private boolean dirty, ready;
    private int uploadWait;
    private GpuTexture tex;
    private GpuTextureView view;
    private ByteBuffer upload;
    private ClientLevel lastLevel;

    FwVoxels() {
        Arrays.fill(slotKey, NONE);
    }

    int originX() {
        return originX;
    }

    int originY() {
        return originY;
    }

    int originZ() {
        return originZ;
    }

    /** 지금 창 안의 섹션을 모두 한 번 이상 채웠는지. */
    boolean ready() {
        return ready && view != null;
    }

    GpuTextureView view() {
        return view;
    }

    /** 카메라에 맞춰 창을 옮기고, 비었거나 낡은 섹션을 budget 개까지 채운다. */
    void update(ClientLevel level, double camX, double camY, double camZ, int budget) {
        if (level != lastLevel) {
            Arrays.fill(slotKey, NONE);
            occ.clear();
            lastLevel = level;
        }
        int csx = (int) Math.floor(camX) >> 4, csy = (int) Math.floor(camY) >> 4, csz = (int) Math.floor(camZ) >> 4;
        int sx0 = csx - SEC_X / 2, sy0 = csy - 1, sz0 = csz - SEC_Z / 2;
        originX = sx0 << 4;
        originY = sy0 << 4;
        originZ = sz0 << 4;

        // 창 안에서 아직 이 섹션을 담지 않은 자리: 가까운 것부터
        int done = 0;
        boolean missing = false;
        for (int ring = 0; ring <= SEC_X / 2 && done < budget; ring++) {
            for (int dx = -ring; dx <= ring && done < budget; dx++) {
                for (int dz = -ring; dz <= ring && done < budget; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int sx = csx + dx, sz = csz + dz;
                    if (sx < sx0 || sx >= sx0 + SEC_X || sz < sz0 || sz >= sz0 + SEC_Z) continue;
                    for (int sy = sy0; sy < sy0 + SEC_Y && done < budget; sy++) {
                        int slot = slot(sx, sy, sz);
                        long key = SectionPos.asLong(sx, sy, sz);
                        if (slotKey[slot] != key) {
                            missing = true;
                            fill(level, sx, sy, sz);
                            slotKey[slot] = key;
                            done++;
                        }
                    }
                }
            }
        }
        if (done >= budget) missing = true;
        ready = !missing;
        // 남는 몫으로 바뀐 블록 따라잡기 (섹션을 차례로 다시 읽는다)
        if (done == 0) {
            int n = SEC_X * SEC_Y * SEC_Z;
            for (int k = 0; k < Math.max(1, budget / 3); k++) {
                int i = refresh++ % n;
                int ix = i / (SEC_Y * SEC_Z), iy = (i / SEC_Z) % SEC_Y, iz = i % SEC_Z;
                fill(level, sx0 + ix, sy0 + iy, sz0 + iz);
            }
        }
    }

    private static int slot(int sx, int sy, int sz) {
        return ((sx & (SEC_X - 1)) * SEC_Y + (sy & (SEC_Y - 1))) * SEC_Z + (sz & (SEC_Z - 1));
    }

    private void fill(ClientLevel level, int sx, int sy, int sz) {
        LevelChunk chunk = level.getChunkSource().getChunk(sx, sz, ChunkStatus.FULL, false);
        LevelChunkSection sec = null;
        if (chunk != null) {
            int idx = chunk.getSectionIndexFromSectionY(sy);
            if (idx >= 0 && idx < chunk.getSectionsCount()) sec = chunk.getSection(idx);
        }
        boolean empty = sec == null || sec.hasOnlyAir();
        int bx = (sx & (SEC_X - 1)) << 4, bz = (sz & (SEC_Z - 1)) << 4, by = (sy & (SEC_Y - 1)) << 4;
        for (int ly = 0; ly < 16; ly++) {
            int wy = by + ly;
            int row = wy >> 3;
            int bit = 1 << (wy & 7);
            for (int lz = 0; lz < 16; lz++) {
                int base = SX * ((bz + lz) + SZ * row) + bx;
                for (int lx = 0; lx < 16; lx++) {
                    int i = base + lx;
                    boolean solid = !empty && occludes(sec.getBlockState(lx, ly, lz));
                    data[i] = (byte) (solid ? data[i] | bit : data[i] & ~bit);
                }
            }
        }
        dirty = true;
    }

    /** 불꽃 빛을 가리는 블록: 꽉 찬 블록, 단단한 블록(계단·반 블록 포함), 잎. 유리·물은 빛을 통과시킨다. */
    private boolean occludes(BlockState s) {
        byte v = occ.getOrDefault(s, (byte) -1);
        if (v < 0) {
            boolean o = !s.isAir() && ((s.canOcclude() || s.isSolid()) && !s.is(BlockTags.IMPERMEABLE) || s.is(BlockTags.LEAVES));
            v = (byte) (o ? 1 : 0);
            occ.put(s, v);
        }
        return v == 1;
    }

    /** 바뀐 것이 있으면 몇 프레임에 한 번 통째로 올린다(128 KB). */
    void upload(CommandEncoder enc) {
        if (tex == null) {
            tex = RenderSystem.getDevice().createTexture("newyearcountdown fireworks voxels",
                    GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, GpuFormat.R8_UNORM, SX, SZ * ROWS, 1, 1);
            view = RenderSystem.getDevice().createTextureView(tex);
            upload = MemoryUtil.memAlloc(data.length);
            dirty = true;
            uploadWait = 0;
        }
        if (uploadWait > 0) uploadWait--;
        if (!dirty || uploadWait > 0) return;
        upload.clear();
        upload.put(data).flip();
        enc.writeToTexture(tex, upload, 0, 0, 0, 0, SX, SZ * ROWS);
        dirty = false;
        uploadWait = 3;
    }

    void close() {
        if (view != null) view.close();
        if (tex != null) tex.close();
        if (upload != null) MemoryUtil.memFree(upload);
        view = null;
        tex = null;
        upload = null;
        Arrays.fill(slotKey, NONE);
    }
}
