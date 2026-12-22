package dev.newyear.countdown.decor;

import dev.newyear.countdown.protect.Zones;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * 한 칸에 놓고 크게 그리는 장식 가운데 몸이 부딪혀야 하는 것(창·분수·큰 조각상)의 채움 칸(piece=fill).
 * 설정에서 언제나 다시 계산되므로 따로 저장하지 않는다. 크기를 바꾸거나 본체를 없애면 함께 바뀌고,
 * 채움 칸을 부수면 본체까지 사라진다. 월드 편집기로 본체만 놓아도 청크가 불린 뒤 빈칸이 저절로 채워진다.
 */
public final class DecorFill {
    private DecorFill() {}

    /** 이 거리 안의 본체만 찾는다. */
    private static final int REACH = 16;
    private static final Set<DecorEntity> UNCHECKED = new HashSet<>();

    /** 조각상 높이 1 일 때의 폭과 깊이 (decor_shapes/*.json 의 size 와 같다). */
    public static double[] statue(String kind) {
        return switch (kind) {
            case "lion_sitting" -> new double[]{0.593, 0.774};
            case "lion_standing" -> new double[]{0.606, 1.567};
            case "horse_rearing" -> new double[]{0.255, 0.733};
            case "eagle" -> new double[]{1.873, 0.447};
            case "goddess" -> new double[]{0.405, 0.266};
            case "victory" -> new double[]{1.242, 0.425};
            case "angel" -> new double[]{1.392, 0.292};
            case "deer" -> new double[]{0.321, 0.733};
            case "reindeer" -> new double[]{0.367, 0.671};
            default -> new double[]{0.926, 0.625};
        };
    }

    /** 받침대 높이 (칸). */
    public static double pedestal(CompoundTag d) {
        double tall = d.getIntOr("Tall", 4) / 2.0;
        return switch (d.getStringOr("Pedestal", "low")) {
            case "none" -> 0;
            case "high" -> Math.max(0.6, tall * 0.35);
            default -> Math.max(0.2, tall * 0.09);
        };
    }

    /** 폭 n 칸이 놓일 때 마주 보는 사람 왼쪽 끝 칸의 자리 (기준 칸 = 0, 오른쪽이 +). 짝수면 오른쪽으로 반 칸 치우친다. */
    public static int left(int n) {
        return -(n - 1) / 2;
    }

    /** 본체를 뺀 채움 칸들 (기준 칸에서의 상대 위치). */
    public static List<BlockPos> cells(DecorDef def, BlockState s, CompoundTag d) {
        List<BlockPos> out = new ArrayList<>();
        if (!def.props.containsKey("piece") || !DecorBlock.get(s, "piece").equals("main")) return out;
        Direction right = DecorBlock.facing(s).getCounterClockWise();
        switch (def.id) {
            case "arched_window" -> {
                int w = d.getIntOr("Width", 3) * d.getIntOr("Count", 1), h = d.getIntOr("Height", 5), x0 = left(w);
                for (int x = x0; x < x0 + w; x++) for (int y = 0; y < h; y++) if (x != 0 || y != 0) out.add(BlockPos.ZERO.relative(right, x).above(y));
            }
            case "fountain" -> {
                double r = d.getIntOr("Size", 7) / 2.0;
                int n = (int) Math.ceil(r);
                for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) if ((x != 0 || z != 0) && Math.hypot(x, z) < r - 0.1) out.add(new BlockPos(x, 0, z));
            }
            case "decorative_statue" -> {
                double tall = d.getIntOr("Tall", 4) / 2.0, base = pedestal(d);
                if (tall < 3) return out;
                double[] z = statue(d.getStringOr("Kind", ""));
                int n = (int) Math.floor(Math.min(z[0], z[1]) * tall * 0.36), h = (int) Math.floor(base + tall * 0.62);
                for (int y = 0; y < Math.max(1, h); y++) for (int x = -n; x <= n; x++) for (int k = -n; k <= n; k++) if (x != 0 || y != 0 || k != 0) out.add(new BlockPos(x, y, k));
            }
            default -> {}
        }
        return out;
    }

    private static boolean isFill(BlockState s, Block b) {
        return s.is(b) && DecorBlock.get(s, "piece").equals("fill");
    }

    /** 본체의 설정이 was → now 로 바뀌었다. now 가 null 이면 사라졌다. */
    static void sync(ServerLevel world, BlockPos pos, BlockState s, CompoundTag was, CompoundTag now) {
        if (!(s.getBlock() instanceof DecorBlock b) || !b.def.props.containsKey("piece")) return;
        Set<BlockPos> keep = new HashSet<>(now == null ? List.of() : cells(b.def, s, now));
        BlockState fill = DecorBlock.with(DecorBlock.with(s, "piece", "fill"), "light", "0");
        Zones.enter();
        try {
            for (BlockPos c : cells(b.def, s, was)) {
                BlockPos p = pos.offset(c);
                if (!keep.contains(c) && world.isLoaded(p) && isFill(world.getBlockState(p), b) && owner(world, p, b, pos) == null) world.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            for (BlockPos c : keep) {
                BlockPos p = pos.offset(c);
                if (world.isLoaded(p) && !world.isOutsideBuildHeight(p) && world.getBlockState(p).canBeReplaced() && world.getFluidState(p).isEmpty()) world.setBlock(p, fill, Block.UPDATE_ALL);
            }
        } finally {
            Zones.exit();
        }
    }

    /** 이 채움 칸의 본체 (except 는 빼고 찾는다). */
    private static BlockPos owner(ServerLevel world, BlockPos p, Block b, BlockPos except) {
        for (int x = p.getX() - REACH >> 4; x <= p.getX() + REACH >> 4; x++) for (int z = p.getZ() - REACH >> 4; z <= p.getZ() + REACH >> 4; z++) {
            LevelChunk c = world.getChunkSource().getChunkNow(x, z);
            if (c == null) continue;
            for (var be : c.getBlockEntities().values()) {
                if (be instanceof DecorEntity e && !e.isRemoved() && e.getBlockState().is(b) && !e.getBlockPos().equals(except) && cells(e.def(), e.getBlockState(), e.data()).contains(p.subtract(e.getBlockPos()))) return e.getBlockPos();
            }
        }
        return null;
    }

    /** 채움 칸의 본체. 없으면 그 자리 그대로. */
    public static BlockPos main(ServerLevel world, BlockPos p, BlockState s) {
        if (!isFill(s, s.getBlock())) return p;
        BlockPos o = owner(world, p, s.getBlock(), null);
        return o == null ? p : o;
    }

    /** 채움 칸이 부서졌다: 본체도 없앤다 (그러면 나머지도 사라진다). */
    static void broken(ServerLevel world, BlockPos p, BlockState s) {
        if (world.getBlockState(p).is(s.getBlock())) return;
        if (!isFill(s, s.getBlock())) {
            if (s.getBlock() instanceof DecorBlock b && b.def.props.containsKey("piece")) orphans(world, p, b);
            return;
        }
        BlockPos o = owner(world, p, s.getBlock(), null);
        if (o == null) return;
        Zones.enter();
        try {
            world.setBlock(o, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        } finally {
            Zones.exit();
        }
    }

    /** 명령(/setblock·/fill)은 블록 엔티티의 뒷정리를 건너뛴다: 이어진 채움 칸 가운데 주인을 잃은 것을 치운다. */
    private static void orphans(ServerLevel world, BlockPos from, DecorBlock b) {
        java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>(List.of(from));
        Set<BlockPos> seen = new HashSet<>(todo);
        List<BlockPos> gone = new ArrayList<>();
        while (!todo.isEmpty() && seen.size() < 4096) {
            BlockPos p = todo.poll();
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                if (q.distManhattan(from) > REACH * 2 || !seen.add(q) || !world.isLoaded(q) || !isFill(world.getBlockState(q), b) || owner(world, q, b, from) != null) continue;
                gone.add(q);
                todo.add(q);
            }
        }
        Zones.enter();
        try {
            for (BlockPos q : gone) world.setBlock(q, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        } finally {
            Zones.exit();
        }
    }

    /** 막 불린 본체: 채움 칸이 다 있는지 나중에 본다. */
    static void check(DecorEntity e) {
        if (e.def().props.containsKey("piece") && e.def().props.get("piece") instanceof List<?> l && l.contains("fill")) synchronized (UNCHECKED) {
            UNCHECKED.add(e);
        }
    }

    static void tick() {
        List<DecorEntity> batch;
        synchronized (UNCHECKED) {
            if (UNCHECKED.isEmpty()) return;
            batch = List.copyOf(UNCHECKED);
        }
        for (DecorEntity e : batch) {
            boolean done = e.isRemoved();
            if (!done && e.getLevel() instanceof ServerLevel w && w.isLoaded(e.getBlockPos())) {
                done = true;
                for (BlockPos c : cells(e.def(), e.getBlockState(), e.data())) done &= w.isLoaded(e.getBlockPos().offset(c));
                if (done) sync(w, e.getBlockPos(), e.getBlockState(), e.data(), e.data());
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
