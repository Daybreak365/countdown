package dev.newyear.countdown.client.fireworks;

import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.client.ClientConfig;
import java.util.function.DoubleConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

/**
 * '음악 및 소리'의 불꽃놀이 소리·불꽃놀이 음악 음량.
 * 불꽃 소리(fw_*)는 원래 갈래(주변 환경·플레이어·음반) 음량 대신 이 값을 따르고, 주 음량은 그대로 곱한다 (SoundEngineMixin).
 */
public final class FireworksVolume {
    private FireworksVolume() {
    }

    /** 불꽃 소리면 그 음량(0~1), 아니면 -1. 곡은 fw_music, 나머지 fw_ 소리(터짐·올라감·손 불꽃…)는 불꽃놀이 소리. */
    public static float of(SoundInstance sound) {
        Identifier id = sound.getIdentifier();
        if (!kind(id.getNamespace(), id.getPath()).isEmpty()) {
            ClientConfig c = ClientConfig.get();
            return (float) (id.getPath().equals("fw_music") ? c.fireworksMusicVolume : c.fireworksSoundVolume);
        }
        return -1;
    }

    /** "music", "sound", 또는 불꽃 소리가 아니면 "". */
    static String kind(String namespace, String path) {
        if (!namespace.equals(NewYearCountdown.MOD_ID) || !path.startsWith("fw_")) return "";
        return path.equals("fw_music") ? "music" : "sound";
    }

    public static OptionInstance<Double> soundOption() {
        return option("sound", ClientConfig.get().fireworksSoundVolume, v -> ClientConfig.get().fireworksSoundVolume = v);
    }

    public static OptionInstance<Double> musicOption() {
        return option("music", ClientConfig.get().fireworksMusicVolume, v -> ClientConfig.get().fireworksMusicVolume = v);
    }

    private static OptionInstance<Double> option(String name, double initial, DoubleConsumer set) {
        String key = "options.newyearcountdown.fw_" + name;
        return new OptionInstance<>(key, OptionInstance.cachedConstantTooltip(Component.translatable(key + ".tip")),
                FireworksVolume::label, OptionInstance.UnitDouble.INSTANCE, initial, v -> {
                    set.accept(v);
                    ClientConfig.save();
                    // 이미 나고 있는 소리(곡·손 불꽃 지글거림)도 바로 바뀐 음량으로
                    Minecraft.getInstance().getSoundManager().refreshCategoryVolume(SoundSource.MASTER);
                });
    }

    /** 바닐라 음량 슬라이더와 같은 표기: "이름: 70%", 0이면 "이름: 끔". */
    private static Component label(Component caption, Double value) {
        return value == 0.0 ? Options.genericValueLabel(caption, CommonComponents.OPTION_OFF)
                : Component.translatable("options.percent_value", caption, (int) (value * 100.0));
    }
}
