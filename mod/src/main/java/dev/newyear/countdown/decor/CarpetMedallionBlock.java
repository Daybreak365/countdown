package dev.newyear.countdown.decor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 큰 원형 무늬 카펫: 누른 칸을 가운데로 5×5 나 7×7 칸을 한 번에 깐다. 칸마다 x·z 가 무늬의 조각 번호(북서쪽이 0). */
public class CarpetMedallionBlock extends CarpetBlock {
    public CarpetMedallionBlock(Properties settings) {
        super(settings);
    }

    boolean placeAll(BlockPlaceContext ctx, BlockState state) {
        Level world = ctx.getLevel();
        int n = Integer.parseInt(get(state, "size")), h = n / 2;
        BlockPos c = ctx.getClickedPos();
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) {
            BlockPos p = c.offset(x - h, 0, z - h);
            BlockState s = with(with(state, "x", String.valueOf(x)), "z", String.valueOf(z));
            BlockState old = world.getBlockState(p);
            if (!old.canBeReplaced() && !(old.getBlock() instanceof CarpetBlock)) continue;
            if (!def.full && !world.getBlockState(p.below()).isFaceSturdy(world, p.below(), Direction.UP)) continue;
            world.setBlock(p, s, Block.UPDATE_ALL_IMMEDIATE);
        }
        return true;
    }
}
