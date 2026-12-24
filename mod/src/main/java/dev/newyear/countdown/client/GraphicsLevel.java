package dev.newyear.countdown.client;

import com.google.gson.JsonElement;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.DeviceType;
import com.mojang.serialization.JsonOps;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BinaryOperator;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ParticleStatus;

/**
 * 그래픽 설정을 한 번에 맞추는 다섯 수준. HIGH 가 처음 값이고, 항목을 따로 바꾸면 어느 수준도 아닌 '직접' 이 된다.
 * LAPTOP(LG 그램처럼 내장 그래픽만 있는 노트북)은 마인크래프트의 비디오 설정까지 낮추고, 다른 수준을 고르면 그 전 값으로 되돌린다.
 */
public enum GraphicsLevel {
    LAPTOP(60, 0, 32, 50, false, 1, 0, false, false, 0),
    LOW(75, 1, 48, 75, false, 1, 0, true, false, 0),
    MEDIUM(90, 1, 64, 100, true, 2, 1, true, true, 1),
    HIGH(100, 2, 96, 100, true, 2, 2, true, true, 2),
    BEST(100, 2, 96, 100, true, 2, 3, true, true, 3);

    private final int scale, machineDetail, machineDistance, decorDistance, effects, fireworks, cigar;
    private final boolean glow, light, smoke;

    GraphicsLevel(int scale, int machineDetail, int machineDistance, int decorDistance, boolean glow, int effects, int fireworks, boolean light, boolean smoke, int cigar) {
        this.scale = scale;
        this.machineDetail = machineDetail;
        this.machineDistance = machineDistance;
        this.decorDistance = decorDistance;
        this.glow = glow;
        this.effects = effects;
        this.fireworks = fireworks;
        this.light = light;
        this.smoke = smoke;
        this.cigar = cigar;
    }

    public String key() {
        return "screen.newyearcountdown.level." + name().toLowerCase(Locale.ROOT);
    }

    /** 지금 설정과 똑같은 수준, 없으면 null (직접). */
    static GraphicsLevel of(ClientConfig c) {
        GraphicsLevel l = like(c);
        return l != null && (c.cigarQuality < 0 || c.cigarQuality == l.cigar) ? l : null;
    }

    /** 시가 말고 나머지가 같은 단계. */
    private static GraphicsLevel like(ClientConfig c) {
        for (GraphicsLevel l : values()) {
            if (c.renderScale == l.scale && c.machineDetail == l.machineDetail && c.machineDistance == l.machineDistance && c.decorDistance == l.decorDistance
                    && c.decorGlow == l.glow && c.decorEffects == l.effects && c.fireworksQuality == l.fireworks && c.fireworksLight == l.light && c.fireworksSmoke == l.smoke) return l;
        }
        return null;
    }

    /** 시가 설정이 생기기 전의 설정 파일이면 고른 단계에 맞는 연기 품질. */
    static int cigarFor(ClientConfig c) {
        GraphicsLevel l = like(c);
        return l == null ? Math.clamp(c.fireworksQuality, 0, 2) : l.cigar;
    }

    void put(ClientConfig c) {
        c.renderScale = scale;
        c.machineDetail = machineDetail;
        c.machineDistance = machineDistance;
        c.decorDistance = decorDistance;
        c.decorGlow = glow;
        c.decorEffects = effects;
        c.fireworksQuality = fireworks;
        c.fireworksLight = light;
        c.fireworksSmoke = smoke;
        c.cigarQuality = cigar;
        if (this == LAPTOP) c.fireworksAuto = c.cigarAuto = true;
    }

    /** 단추를 눌렀을 때: 모드 설정을 맞추고, 노트북 수준이면 마인크래프트 비디오 설정도 낮춘다. */
    void choose(Minecraft mc) {
        ClientConfig c = ClientConfig.get();
        put(c);
        if (this == LAPTOP) lowerVanilla(mc.options, c);
        else restoreVanilla(mc.options, c);
        ClientConfig.save();
    }

    // ------------------------------------------------------------------ 마인크래프트 비디오 설정

    /** 낮출 항목. 이미 더 가벼운 값이면 건드리지 않는다. */
    private record Vanilla<T>(String name, OptionInstance<T> option, T light, BinaryOperator<T> lighter) {
        private T target() {
            return lighter.apply(option.get(), light);
        }

        void lower(Map<String, Saved> before) {
            T now = option.get(), to = target();
            if (Objects.equals(now, to)) return;
            Saved s = new Saved();
            s.before = json(now);
            s.lowered = json(to);
            before.put(name, s);
            option.set(to);
        }

        /** 그동안 직접 바꾼 항목은 그대로 둔다. */
        void restore(Map<String, Saved> before) {
            Saved s = before.get(name);
            if (s == null || s.before == null || !json(option.get()).equals(s.lowered)) return;
            option.codec().parse(JsonOps.INSTANCE, s.before).result().ifPresent(option::set);
        }

        private JsonElement json(T v) {
            return option.codec().encodeStart(JsonOps.INSTANCE, v).getOrThrow();
        }
    }

    /** 낮추기 전 값과 낮춘 값 (설정 파일에 남는다). */
    static final class Saved {
        JsonElement before, lowered;
    }

    private static List<Vanilla<?>> vanilla(Options o) {
        BinaryOperator<Integer> min = Math::min;
        BinaryOperator<Boolean> both = (a, b) -> a && b;
        return List.of(
                new Vanilla<>("renderDistance", o.renderDistance(), 8, min),
                new Vanilla<>("simulationDistance", o.simulationDistance(), 6, min),
                new Vanilla<>("framerateLimit", o.framerateLimit(), 60, min),
                new Vanilla<>("entityDistanceScaling", o.entityDistanceScaling(), 0.75, Math::min),
                new Vanilla<>("cloudRange", o.cloudRange(), 32, min),
                new Vanilla<>("weatherRadius", o.weatherRadius(), 5, min),
                new Vanilla<>("biomeBlendRadius", o.biomeBlendRadius(), 1, min),
                new Vanilla<>("menuBackgroundBlurriness", o.menuBackgroundBlurriness(), 1, min),
                new Vanilla<>("cloudStatus", o.cloudStatus(), CloudStatus.FAST, (a, b) -> a == CloudStatus.OFF ? a : b),
                new Vanilla<>("particles", o.particles(), ParticleStatus.DECREASED, (a, b) -> a == ParticleStatus.MINIMAL ? a : b),
                new Vanilla<>("textureFiltering", o.textureFiltering(), TextureFilteringMethod.NONE, (a, b) -> b),
                new Vanilla<>("entityShadows", o.entityShadows(), false, both),
                new Vanilla<>("cutoutLeaves", o.cutoutLeaves(), false, both),
                new Vanilla<>("improvedTransparency", o.improvedTransparency(), false, both));
    }

    private static void lowerVanilla(Options o, ClientConfig c) {
        Map<String, Saved> before = new LinkedHashMap<>();
        // 이미 낮춰 둔 채 다시 누르면 처음 값을 잃지 않는다
        if (c.vanillaBefore != null) before.putAll(c.vanillaBefore);
        for (Vanilla<?> v : vanilla(o)) {
            Saved first = before.get(v.name);
            v.lower(before);
            Saved now = before.get(v.name);
            if (first != null && now != first && first.lowered != null && first.lowered.equals(now.lowered)) now.before = first.before;
        }
        c.vanillaBefore = before;
        o.save();
    }

    private static void restoreVanilla(Options o, ClientConfig c) {
        if (c.vanillaBefore == null || c.vanillaBefore.isEmpty()) return;
        for (Vanilla<?> v : vanilla(o)) v.restore(c.vanillaBefore);
        c.vanillaBefore = null;
        o.save();
    }

    // ------------------------------------------------------------------ 내장 그래픽 알아보기

    /** 노트북의 내장 그래픽인가. OpenGL 은 종류를 알려 주지 않을 때가 있어 이름으로도 본다. */
    static boolean weak(DeviceType type, String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.contains("apple") || n.contains("nvidia") || n.contains("geforce")) return false;
        if (type == DeviceType.INTEGRATED) return true;
        if (type == DeviceType.DISCRETE) return false;
        // 'Arc A770' 처럼 따로 꽂는 인텔 그래픽 카드는 뺀다 ('Arc 140V' 는 내장)
        if (n.contains("intel")) return !n.matches(".*arc(\\(tm\\))? ?(pro )?[ab]\\d{2,3}.*");
        return n.matches(".*radeon(\\(tm\\))?( vega \\d+| rx vega \\d+| \\d{3}m)? graphics.*") || n.matches(".*radeon(\\(tm\\))? \\d{3}m.*");
    }

    static boolean weakDevice() {
        DeviceInfo d = RenderSystem.getDevice().getDeviceInfo();
        return weak(d.type(), d.vendorName() + " " + d.name());
    }

    /** 내장 그래픽이면 처음 한 번만 노트북 수준이 있다고 알린다. 설정은 스스로 바꾸지 않는다. */
    public static void suggest(Minecraft mc) {
        ClientConfig c = ClientConfig.get();
        if (c.laptopSuggested || !weakDevice()) return;
        c.laptopSuggested = true;
        ClientConfig.save();
        if (of(c) != LAPTOP) {
            SystemToast.add(mc.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                    Component.translatable("toast.newyearcountdown.laptop.title"), Component.translatable("toast.newyearcountdown.laptop.text"));
        }
    }
}
