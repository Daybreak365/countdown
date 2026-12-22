package dev.newyear.countdown;

import java.util.EnumSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 비·눈을 막는 이 모드의 블록 (태그 newyearcountdown:rain_cover). 바닐라는 블록 모양이 아니라 태그로 비가 떨어질 높이를 정하므로,
 * 지붕 노릇을 하는 블록을 넣지 않으면 실내에도 비가 내린다. 태그에 넣기 전에 지은 곳은 저장된 높이표가 옛 값이라,
 * 그런 블록이 있는 청크를 불러올 때 높이표를 다시 잰다 (플레이어에게 보내기 전이라 화면도 함께 맞는다).
 */
public final class RainCover {
    private static final TagKey<Block> TAG = TagKey.create(Registries.BLOCK, ModReg.id("rain_cover"));

    private RainCover() {}

    public static void init() {
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
            if (generated) return;
            for (LevelChunkSection s : chunk.getSections()) {
                if (s.hasOnlyAir() || !s.maybeHas(b -> b.is(TAG))) continue;
                Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES));
                return;
            }
        });
    }
}
