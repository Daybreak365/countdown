package dev.newyear.countdown.decor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** 불 있는 블록의 불씨·연기·장작 소리 (클라이언트의 animateTick 에서만). */
final class DecorEffects {
    private DecorEffects() {}

    static void tick(String id, BlockState s, Level world, BlockPos pos, RandomSource r) {
        if (id.equals("fire_pit") && DecorBlock.get(s, "lit").equals("true")) {
            double x = pos.getX() + 0.5, y = pos.getY() + 0.55, z = pos.getZ() + 0.5;
            if (r.nextInt(12) == 0) world.playLocalSound(x, y, z, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.5f + r.nextFloat() * 0.5f, r.nextFloat() * 0.6f + 0.7f, false);
            for (int i = 0; i < 3; i++) world.addParticle(ParticleTypes.FLAME, x + (r.nextDouble() - 0.5) * 0.45, y, z + (r.nextDouble() - 0.5) * 0.45, 0, 0.01 + r.nextDouble() * 0.03, 0);
            if (r.nextInt(3) == 0) world.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y + 0.5, z, 0, 0.05, 0);
            if (r.nextInt(4) == 0) world.addParticle(ParticleTypes.LAVA, x, y, z, 0, 0, 0);
        }
    }
}
