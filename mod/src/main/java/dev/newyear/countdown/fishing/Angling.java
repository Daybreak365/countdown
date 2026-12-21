package dev.newyear.countdown.fishing;

import dev.newyear.countdown.ModSounds;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.fishing.FishPackets.CaughtS2C;
import dev.newyear.countdown.fishing.FishRules.Kind;
import dev.newyear.countdown.fishing.FishRules.Tier;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;

/** 낚은 순간의 일: 살림망(가방)에 넣기, 기록, 소리와 볼거리, 귀한 물고기 알림. */
final class Angling {
    private Angling() {}

    static void caught(ServerLevel level, ServerPlayer p, FloatEntity f, Catch c) {
        Kind k = c.kind();
        if (k == null) return;
        int flags = 0;
        if (KeepnetItem.store(p, c)) flags |= CaughtS2C.NETTED;
        else p.getInventory().placeItemBackInInventory(FishItem.of(c), Prediction.SERVER_ONLY);
        FishingData data = FishingData.get(level.getServer());
        flags |= data.record(p, k, c.mm());
        ServerPlayNetworking.send(p, new CaughtS2C(c, flags, data.kindsOf(p.getUUID())));

        SoundEvent s = switch (k.tier) {
            case LEGEND, RARE -> Fishing.CATCH_LEGEND;
            case FINE -> Fishing.CATCH_FINE;
            default -> c.trophy() ? Fishing.CATCH_FINE : Fishing.CATCH_COMMON;
        };
        level.playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundSource.PLAYERS, k.tier == Tier.LEGEND ? 1f : 0.7f, k.tier == Tier.RARE ? 1.12f : 1f);
        show(level, f, k);
        if (k.tier.rank() >= Tier.RARE.rank() || k.tier == Tier.FINE && c.trophy()) {
            data.star(p, c);
            String key = k.tier == Tier.LEGEND ? "legend" : c.trophy() ? "trophy" : "rare";
            Component line = Component.translatable("fishing.newyearcountdown.news." + key, p.getDisplayName(), c.name(), c.length(), CasinoChips.format(c.value()))
                    .withStyle(k.tier == Tier.LEGEND ? ChatFormatting.GOLD : ChatFormatting.WHITE);
            level.getServer().getPlayerList().broadcastSystemMessage(line, false);
        }
    }

    /** 이 세상에 없는 물고기들의 등장 볼거리. */
    private static void show(ServerLevel level, FloatEntity f, Kind k) {
        double x = f.getX(), y = f.getY(), z = f.getZ();
        switch (k) {
            case FIREWORK_GOLDFISH -> firework(level, x, y, z, List.of(0xFFD76E, 0xFF78BE, 0x6ED2FF, 0xAAFF96));
            case SUNRISE_BREAM -> firework(level, x, y, z, List.of(0xFF8246, 0xFFF096));
            case RED_SHEEP -> firework(level, x, y, z, List.of(0xE03A3A, 0xFFD25A));
            case BELL_PUFFER -> level.playSound(null, x, y, z, ModSounds.BELL_STRIKE, SoundSource.PLAYERS, 0.5f, 1.7f);
            case HOPPANG, TTEOKGUK_WHALE -> level.sendParticles(ParticleTypes.CLOUD, x, y + 1.2, z, 14, 0.2, 0.3, 0.2, 0.02);
            case SNOWFLAKE, ICICLE -> level.sendParticles(ParticleTypes.SNOWFLAKE, x, y + 0.8, z, 22, 0.3, 0.4, 0.3, 0.03);
            case STAR_SMELT, MOON_SQUID, AURORA, MOON_SUNFISH -> level.sendParticles(ParticleTypes.END_ROD, x, y + 0.8, z, 18, 0.3, 0.5, 0.3, 0.05);
            case IMUGI, GOLDEN_CARP -> level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y + 0.8, z, 50, 0.4, 0.6, 0.4, 0.35);
            default -> {
            }
        }
    }

    private static void firework(ServerLevel level, double x, double y, double z, List<Integer> colors) {
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(new FireworkExplosion(
                FireworkExplosion.Shape.LARGE_BALL, new IntArrayList(colors), new IntArrayList(List.of(0xFFFFFF)), true, true))));
        level.addFreshEntity(new FireworkRocketEntity(level, x, y + 0.6, z, rocket));
    }
}
