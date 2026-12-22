package dev.newyear.countdown.decor;

import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;

/**
 * 조명 그룹 하나의 행사 설정. 그룹에 든 조명의 원래 설정은 건드리지 않고, 카운트다운에 맞춰 덧씌울 색과 밝기만 정한다.
 *
 * @param on       카운트다운과 연동할지 (새로 만든 그룹은 꺼져 있다)
 * @param preset   gold · christmas · winter · rainbow · elegant · custom
 * @param colorA   custom 의 두 색
 * @param normal   행사가 아닐 때의 색. -1 이면 조명의 원래 색
 * @param start    목표 몇 초 전부터 축제 색으로 바뀌는지
 * @param end      목표 뒤 몇 초 동안 축하하는지
 * @param sequence 목표 15초 전에 껐다가 차례로 켤지
 * @param delay    이 그룹이 켜지는 때: 15초 전에서 delay/10 초 뒤
 * @param step     그룹 안에서 순번(Order) 하나마다 더 늦추는 시간 (1/10초)
 * @param restore  행사가 끝나면 원래 모습으로 돌아갈지. 아니면 축제 색으로 남는다
 */
public record LightGroup(String name, boolean on, String preset, int colorA, int colorB, int normal, int start, int end, boolean sequence, int delay, int step, int strength, int speed, boolean restore) {
    public static final List<String> PRESETS = List.of("gold", "christmas", "winter", "rainbow", "elegant", "custom");
    /** 숫자 설정의 범위: {최소, 최대}. */
    public static final Map<String, int[]> RANGES = Map.of("start", new int[]{60, 3600}, "end", new int[]{10, 3600}, "delay", new int[]{0, 140}, "step", new int[]{0, 50}, "strength", new int[]{0, 100}, "speed", new int[]{1, 7});
    /** 명령어와 화면에서 쓰는 설정 이름 차례. */
    public static final List<String> KEYS = List.of("enabled", "preset", "color_a", "color_b", "normal", "start", "end", "sequence", "delay", "step", "strength", "speed", "restore");

    public static LightGroup of(String name) {
        return new LightGroup(name, false, "gold", 0xFFC247, 0xFFFFFF, -1, 300, 90, false, 0, 5, 80, 3, true);
    }

    /** 그룹 이름: 앞뒤 빈칸을 떼고 24자까지. */
    public static String name(String s) {
        String t = DecorField.text(s.replace('\n', ' ').strip(), 24).strip();
        return t.equals("*") ? "" : t;
    }

    public CompoundTag toNbt() {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        for (String k : KEYS) t.putString(k, get(k));
        return t;
    }

    public static LightGroup fromNbt(CompoundTag t) {
        LightGroup g = of(name(t.getStringOr("name", "")));
        for (String k : KEYS) {
            LightGroup n = g.with(k, t.getStringOr(k, g.get(k)));
            if (n != null) g = n;
        }
        return g;
    }

    public String get(String key) {
        return switch (key) {
            case "enabled" -> String.valueOf(on);
            case "preset" -> preset;
            case "color_a" -> DecorField.hex(colorA);
            case "color_b" -> DecorField.hex(colorB);
            case "normal" -> normal < 0 ? "none" : DecorField.hex(normal);
            case "start" -> String.valueOf(start);
            case "end" -> String.valueOf(end);
            case "sequence" -> String.valueOf(sequence);
            case "delay" -> String.valueOf(delay);
            case "step" -> String.valueOf(step);
            case "strength" -> String.valueOf(strength);
            case "speed" -> String.valueOf(speed);
            case "restore" -> String.valueOf(restore);
            default -> "";
        };
    }

    /** 설정 하나를 바꾼 것. 알 수 없는 이름이나 값이면 null. 숫자는 범위 안으로 넣는다. */
    public LightGroup with(String key, String v) {
        boolean flag = v.equals("true");
        if (List.of("enabled", "sequence", "restore").contains(key) && !flag && !v.equals("false")) return null;
        int n = 0;
        if (RANGES.containsKey(key)) {
            try {
                n = Math.clamp(Integer.parseInt(v), RANGES.get(key)[0], RANGES.get(key)[1]);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        int c = key.startsWith("color") || key.equals("normal") ? v.equals("none") && key.equals("normal") ? -1 : DecorField.color(v) : 0;
        if (c < 0 && !v.equals("none")) return null;
        if (key.equals("preset") && !PRESETS.contains(v)) return null;
        return switch (key) {
            case "enabled" -> new LightGroup(name, flag, preset, colorA, colorB, normal, start, end, sequence, delay, step, strength, speed, restore);
            case "preset" -> new LightGroup(name, on, v, colorA, colorB, normal, start, end, sequence, delay, step, strength, speed, restore);
            case "color_a" -> new LightGroup(name, on, preset, c, colorB, normal, start, end, sequence, delay, step, strength, speed, restore);
            case "color_b" -> new LightGroup(name, on, preset, colorA, c, normal, start, end, sequence, delay, step, strength, speed, restore);
            case "normal" -> new LightGroup(name, on, preset, colorA, colorB, c, start, end, sequence, delay, step, strength, speed, restore);
            case "start" -> new LightGroup(name, on, preset, colorA, colorB, normal, n, end, sequence, delay, step, strength, speed, restore);
            case "end" -> new LightGroup(name, on, preset, colorA, colorB, normal, start, n, sequence, delay, step, strength, speed, restore);
            case "sequence" -> new LightGroup(name, on, preset, colorA, colorB, normal, start, end, flag, delay, step, strength, speed, restore);
            case "delay" -> new LightGroup(name, on, preset, colorA, colorB, normal, start, end, sequence, n, step, strength, speed, restore);
            case "step" -> new LightGroup(name, on, preset, colorA, colorB, normal, start, end, sequence, delay, n, strength, speed, restore);
            case "strength" -> new LightGroup(name, on, preset, colorA, colorB, normal, start, end, sequence, delay, step, n, speed, restore);
            case "speed" -> new LightGroup(name, on, preset, colorA, colorB, normal, start, end, sequence, delay, step, strength, n, restore);
            case "restore" -> new LightGroup(name, on, preset, colorA, colorB, normal, start, end, sequence, delay, step, strength, speed, flag);
            default -> null;
        };
    }

    /** 이 그룹의 축제 색 둘. */
    public int[] colors() {
        return switch (preset) {
            case "christmas" -> new int[]{0xFF3A30, 0x2FD060};
            case "winter" -> new int[]{0x8FCBFF, 0xF4FAFF};
            case "elegant" -> new int[]{0xF0D49A, 0xFFF6E4};
            case "custom" -> new int[]{colorA, colorB};
            default -> new int[]{0xFFC247, 0xFFE7B4};
        };
    }
}
