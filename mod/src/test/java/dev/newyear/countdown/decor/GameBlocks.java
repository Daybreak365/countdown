package dev.newyear.countdown.decor;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/** 단위 테스트에서 진짜 꾸미기 블록을 쓴다: 게임을 띄우지 않고 등록만 한다. */
final class GameBlocks {
    private GameBlocks() {}

    private static boolean ready;

    static synchronized void init() throws Exception {
        if (ready) return;
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (Object r : new Object[]{BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM, BuiltInRegistries.BLOCK_ENTITY_TYPE, BuiltInRegistries.ENTITY_TYPE, BuiltInRegistries.SOUND_EVENT}) {
            set(r, "frozen", false);
            if (r != BuiltInRegistries.SOUND_EVENT) set(r, "unregisteredIntrusiveHolders", new IdentityHashMap<>());   // 소리는 미리 만들어 둔 자리가 없는 등록부
        }
        Decor.block("grand_stair");
        ready = true;
    }

    private static void set(Object r, String name, Object v) throws Exception {
        Field f = MappedRegistry.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(r, v);
    }

    static BlockState state(String id, String... kv) {
        BlockState s = Decor.block(id).defaultBlockState();
        for (int i = 0; i < kv.length; i += 2) s = DecorBlock.with(s, kv[i], kv[i + 1]);
        return s;
    }

    /** 칸 몇 개로 된 세상. */
    record World(Map<BlockPos, BlockState> cells) implements BlockGetter {
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return cells.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return 384;
        }

        @Override
        public int getMinY() {
            return -64;
        }
    }
}
