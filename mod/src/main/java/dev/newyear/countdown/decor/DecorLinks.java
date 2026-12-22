package dev.newyear.countdown.decor;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/** 줄 잇기의 규칙과 정리: 거리, 매다는 점, 끝 블록이 사라졌을 때 줄 치우기 (서버). */
public final class DecorLinks {
    /** 줄 하나의 가장 긴 거리(칸)와 한 끝에서 나갈 수 있는 줄 수. */
    public static final int MAX_LENGTH = 48, MAX_LINKS = 16;

    /** 끝 블록이 살아 있는지 아직 확인하지 못한 줄의 주인. 상대 청크가 불릴 때까지 기다린다. */
    private static final Set<DecorLinkEntity> UNCHECKED = new LinkedHashSet<>();

    private DecorLinks() {}

    static boolean inRange(int dx, int dy, int dz) {
        long d = (long) dx * dx + (long) dy * dy + (long) dz * dz;
        return d > 0 && d <= (long) MAX_LENGTH * MAX_LENGTH;
    }

    public static boolean inRange(BlockPos a, BlockPos b) {
        return inRange(b.getX() - a.getX(), b.getY() - a.getY(), b.getZ() - a.getZ());
    }

    public static boolean isAnchor(BlockState s) {
        return s.getBlock() instanceof DecorEntityBlock b && b.def.kind.equals("link");
    }

    /** 줄이 매달리는 점 (블록 안에서, 0~1). */
    public static Vec3 hook(BlockState s) {
        if (!(s.getBlock() instanceof DecorBlock b)) return new Vec3(0.5, 0.5, 0.5);
        if (b.def.id.equals("rope_stanchion")) return new Vec3(0.5, 14.2 / 16, 0.5);
        Direction f = DecorBlock.facing(s);
        double out = 0.5 - 2.6 / 16;   // 고리는 붙은 면에서 2.6/16 나와 있다
        return new Vec3(0.5 - f.getStepX() * out, 0.5 - f.getStepY() * out, 0.5 - f.getStepZ() * out);
    }

    public static LinkCurve curve(BlockPos a, BlockState as, BlockPos b, BlockState bs, int sag) {
        Vec3 p = hook(as), q = hook(bs);
        // 로프는 기둥 높이가 한 칸이 안 된다: 길어도 바닥에 끌리지 않게
        double flat = Math.hypot(b.getX() + q.x - a.getX() - p.x, b.getZ() + q.z - a.getZ() - p.z);
        if (((DecorBlock) as.getBlock()).def.id.equals("rope_stanchion") && flat > 0) sag = Math.min(sag, (int) (55 / flat));
        return new LinkCurve(a.getX() + p.x, a.getY() + p.y, a.getZ() + p.z, b.getX() + q.x, b.getY() + q.y, b.getZ() + q.z, sag);
    }

    /** 두 끝을 잇는다. 이미 이어져 있으면 끊는다. 결과: 1 이음, 0 끊음, -1 안 됨. */
    static int toggle(Level world, BlockPos from, BlockPos to, CompoundTag settings) {
        if (!inRange(from, to) || !(world.getBlockEntity(from) instanceof DecorLinkEntity a) || !(world.getBlockEntity(to) instanceof DecorLinkEntity b)
                || a.def() != b.def()) return -1;
        if (a.remove(to) | b.remove(from)) return 0;
        if (a.links().size() >= MAX_LINKS) return -1;
        a.add(to, settings);
        return 1;
    }

    /** 새로 놓은 로프 기둥을 3칸 안의 가장 가까운, 아직 줄이 둘 미만인 기둥과 잇는다. */
    static void joinNearest(ServerLevel world, BlockPos pos) {
        BlockPos best = null;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-3, -1, -3), pos.offset(3, 1, 3))) {
            if (p.equals(pos) || !world.getBlockState(p).is(world.getBlockState(pos).getBlock()) || degree(world, p) >= 2) continue;
            if (best == null || p.distSqr(pos) < best.distSqr(pos)) best = p.immutable();
        }
        if (best != null && world.getBlockEntity(best) instanceof DecorLinkEntity a) a.add(pos, a.data());
    }

    private static int degree(ServerLevel world, BlockPos p) {
        int n = world.getBlockEntity(p) instanceof DecorLinkEntity e ? e.links().size() : 0;
        for (DecorLinkEntity o : owners(world, p)) if (o.linkedTo(p)) n++;
        return n;
    }

    /** 이 칸까지 줄을 뻗을 수 있는 거리 안의, 불려 있는 줄 끝들. */
    static List<DecorLinkEntity> owners(ServerLevel world, BlockPos pos) {
        List<DecorLinkEntity> out = new java.util.ArrayList<>();
        int r = (MAX_LENGTH >> 4) + 1, cx = SectionPos.blockToSectionCoord(pos.getX()), cz = SectionPos.blockToSectionCoord(pos.getZ());
        for (int x = cx - r; x <= cx + r; x++) for (int z = cz - r; z <= cz + r; z++) {
            LevelChunk c = world.getChunkSource().getChunkNow(x, z);
            if (c == null) continue;
            for (BlockEntity be : c.getBlockEntities().values()) if (be instanceof DecorLinkEntity e && !e.isRemoved()) out.add(e);
        }
        return out;
    }

    /** 끝 블록이 부서졌다: 그리로 오던 줄을 모두 치운다. */
    static void endRemoved(ServerLevel world, BlockPos pos) {
        for (DecorLinkEntity e : owners(world, pos)) e.remove(pos);
    }

    static void check(DecorLinkEntity e) {
        if (!e.links().isEmpty()) synchronized (UNCHECKED) {
            UNCHECKED.add(e);
        }
    }

    /** 5초마다: 막 불린 줄의 상대 끝이 정말 있는지 본다 (서버가 꺼진 사이 월드 편집으로 사라졌을 수 있다). */
    static void tick() {
        List<DecorLinkEntity> batch;
        synchronized (UNCHECKED) {
            if (UNCHECKED.isEmpty()) return;
            batch = List.copyOf(UNCHECKED);
        }
        for (DecorLinkEntity e : batch) {
            boolean done = true;
            if (!e.isRemoved()) {
                if (!(e.getLevel() instanceof ServerLevel sl)) continue;
                for (DecorLinkEntity.Link l : List.copyOf(e.links())) {
                    BlockPos end = e.getBlockPos().offset(l.to());
                    if (sl.getChunkSource().getChunkNow(end.getX() >> 4, end.getZ() >> 4) == null) done = false;
                    else if (!isAnchor(sl.getBlockState(end))) e.remove(end);
                }
            }
            if (done) synchronized (UNCHECKED) {
                UNCHECKED.remove(e);
            }
        }
    }

    static void clear() {
        synchronized (UNCHECKED) {
            UNCHECKED.clear();
        }
    }
}
