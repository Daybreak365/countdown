package dev.newyear.countdown.protect;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

/** 보호 구역 하나: 차원, 이름, 양 끝 칸(둘 다 포함), 허용 목록. */
public record Zone(String name, String dim, BlockPos min, BlockPos max, Map<ZoneFlag, Boolean> flags) {
    public static final int NAME_MAX = 24;

    public static Zone of(String name, String dim, BlockPos a, BlockPos b) {
        return new Zone(name, dim, new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ())),
                new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ())), new EnumMap<>(ZoneFlag.class));
    }

    public boolean contains(int x, int y, int z) {
        return x >= min.getX() && x <= max.getX() && y >= min.getY() && y <= max.getY() && z >= min.getZ() && z <= max.getZ();
    }

    public boolean allows(ZoneFlag f) {
        return flags.getOrDefault(f, f.def);
    }

    public Zone with(ZoneFlag f, boolean allow) {
        Map<ZoneFlag, Boolean> m = new EnumMap<>(ZoneFlag.class);
        m.putAll(flags);
        m.put(f, allow);
        return new Zone(name, dim, min, max, m);
    }

    public Zone resized(BlockPos a, BlockPos b) {
        Zone z = of(name, dim, a, b);
        z.flags.putAll(flags);
        return z;
    }

    public CompoundTag toNbt() {
        CompoundTag t = new CompoundTag(), f = new CompoundTag();
        t.putString("Name", name);
        t.putString("Dim", dim);
        t.putIntArray("Min", new int[]{min.getX(), min.getY(), min.getZ()});
        t.putIntArray("Max", new int[]{max.getX(), max.getY(), max.getZ()});
        flags.forEach((k, v) -> f.putBoolean(k.key(), v));
        t.put("Allow", f);
        return t;
    }

    /** 이름이나 좌표가 없으면 null. Allow 에 적지 않은 것은 기본값. */
    public static Zone fromNbt(CompoundTag t) {
        int[] a = t.getIntArray("Min").orElse(new int[0]), b = t.getIntArray("Max").orElse(new int[0]);
        String name = name(t.getStringOr("Name", ""));
        if (name.isEmpty() || a.length != 3 || b.length != 3) return null;
        Zone z = of(name, t.getStringOr("Dim", "minecraft:overworld"), new BlockPos(a[0], a[1], a[2]), new BlockPos(b[0], b[1], b[2]));
        CompoundTag f = t.getCompoundOrEmpty("Allow");
        for (ZoneFlag k : ZoneFlag.values()) f.getBoolean(k.key()).ifPresent(v -> z.flags.put(k, v));
        return z;
    }

    /** 이름에 쓸 수 있는 글자만 (한글·영문·숫자·_-). 빈칸은 밑줄로. */
    public static String name(String s) {
        StringBuilder b = new StringBuilder();
        s.strip().replace(' ', '_').codePoints().filter(c -> Character.isLetterOrDigit(c) || c == '_' || c == '-').limit(NAME_MAX).forEach(b::appendCodePoint);
        return b.toString();
    }
}
