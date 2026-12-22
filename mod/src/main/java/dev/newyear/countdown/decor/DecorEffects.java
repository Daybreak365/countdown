package dev.newyear.countdown.decor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** 불 있는 블록의 불씨·연기·장작 소리 (클라이언트의 animateTick 에서만). */
public final class DecorEffects {
    private DecorEffects() {}

    /** 입자를 내도 되는지 (클라이언트의 접근성 설정). */
    public static java.util.function.BooleanSupplier particles = () -> true;

    static void tick(String id, BlockState s, Level world, BlockPos pos, RandomSource r) {
        if (id.equals("fire_pit") && DecorBlock.get(s, "lit").equals("true")) {
            double x = pos.getX() + 0.5, y = pos.getY() + 0.55, z = pos.getZ() + 0.5;
            if (r.nextInt(12) == 0) world.playLocalSound(x, y, z, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.5f + r.nextFloat() * 0.5f, r.nextFloat() * 0.6f + 0.7f, false);
            for (int i = 0; i < 3; i++) world.addParticle(ParticleTypes.FLAME, x + (r.nextDouble() - 0.5) * 0.45, y, z + (r.nextDouble() - 0.5) * 0.45, 0, 0.01 + r.nextDouble() * 0.03, 0);
            if (r.nextInt(3) == 0) world.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y + 0.5, z, 0, 0.05, 0);
            if (r.nextInt(4) == 0) world.addParticle(ParticleTypes.LAVA, x, y, z, 0, 0, 0);
        }
        if (!(world.getBlockEntity(pos) instanceof DecorEntity e) || !e.flag("Particles") || !particles.getAsBoolean()) return;
        double x = pos.getX() + 0.5, y = pos.getY(), z = pos.getZ() + 0.5, n = e.number("Size");
        if (id.equals("tree_topper") && r.nextInt(3) == 0) {
            double a = r.nextDouble() * Math.PI * 2, q = n * 0.45 * Math.sqrt(r.nextDouble());
            world.addParticle(ParticleTypes.END_ROD, x + Math.cos(a) * q, y + n * 0.5 + Math.sin(a) * q, z + (r.nextDouble() - 0.5) * 0.4, 0, -0.01, 0);
        }
        if (id.equals("fountain") && !e.flag("Frozen") && e.number("Flow") > 0) for (int i = 0; i < 2 + e.number("Flow"); i++) {
            double a = r.nextDouble() * Math.PI * 2, q = (n / 2 - 0.5) * Math.sqrt(r.nextDouble());
            world.addParticle(ParticleTypes.SPLASH, x + Math.cos(a) * q, y + 0.62, z + Math.sin(a) * q, 0, 0.08, 0);
        }
    }
}
