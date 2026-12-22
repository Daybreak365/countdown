package dev.newyear.countdown.decor;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 카지노 카펫. 얇은 카펫 위에 이 모드의 테이블을 놓으면 테이블이 그 칸을 차지하는데, 그때 바닥 블록을
 * 같은 색·무늬의 카펫 블록으로 바꿔 다리 아래도 무늬가 이어지게 한다 (바닥이 평범한 블록일 때만).
 */
public class CarpetBlock extends DecorBlock {
    public CarpetBlock(Properties settings) {
        super(settings);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel world, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state, world, pos, moved);
        if (!def.full) carry(world, pos, state);
    }

    /** 놓기 전의 얇은 카펫들. 테이블의 나머지 칸은 이웃 갱신 없이 놓여서 카펫이 스스로 알 수 없다. */
    private record Seen(ServerLevel world, BlockPos pos, BlockState state) {
    }

    private static final List<Seen> SEEN = new ArrayList<>();
    private static final int REACH = 10;   // 가장 큰 테이블도 누른 칸에서 이 안이다

    /** 이 모드의 테이블을 놓으려는 클릭: 둘레의 카펫을 기억해 두고 틱 끝에 덮인 칸만 바닥을 바꾼다. */
    static void watch(ServerLevel world, BlockPos at) {
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-REACH, -1, -REACH), at.offset(REACH, 1, REACH))) {
            if (!world.isLoaded(p)) continue;
            BlockState s = world.getBlockState(p);
            if (s.getBlock() instanceof CarpetBlock b && !b.def.full) SEEN.add(new Seen(world, p.immutable(), s));
        }
    }

    static void settle() {
        if (SEEN.isEmpty()) return;
        for (Seen s : SEEN) ((CarpetBlock) s.state.getBlock()).carry(s.world, s.pos, s.state);
        SEEN.clear();
    }

    static void forget() {
        SEEN.clear();
    }

    private void carry(ServerLevel world, BlockPos pos, BlockState state) {
        if (!isTable(world.getBlockState(pos).getBlock())) return;
        BlockPos below = pos.below();
        BlockState floor = world.getBlockState(below);
        if (!floor.isCollisionShapeFullBlock(world, below) || world.getBlockEntity(below) != null || floor.getBlock() instanceof CarpetBlock) return;
        DecorBlock full = Decor.block(def.id + "_block");
        if (full == null) return;
        BlockState to = full.defaultBlockState();
        for (String k : def.props.keySet()) to = with(to, k, get(state, k));
        world.setBlock(below, to, Block.UPDATE_ALL);
    }
}
