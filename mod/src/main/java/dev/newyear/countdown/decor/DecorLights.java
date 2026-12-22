package dev.newyear.countdown.decor;

import dev.newyear.countdown.ModReg;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * 조명 그룹의 저장소 (data/newyearcountdown/decor_lights.dat, 오버월드에 하나).
 * <ul>
 *   <li>그룹 설정은 모두 여기에 있다.</li>
 *   <li>어느 조명이 어느 그룹인지: 블록 엔티티가 있는 조명(네온·샹들리에·줄조명·시계…)은 제 NBT 의 Group·Order 에,
 *       블록 엔티티가 없는 조명(마키·벽등·가로등·고드름…)은 여기의 lights 에 칸 위치로 적는다.</li>
 * </ul>
 * 청크가 불리고 내려가는 것과는 상관없다: 클라이언트가 불린 칸만 골라 그린다. 블록이 사라지면 그 칸도 지운다.
 */
public final class DecorLights extends SavedData {
    private static final SavedDataType<DecorLights> TYPE = new SavedDataType<>(ModReg.id("decor_lights"), DecorLights::new, CompoundTag.CODEC.xmap(DecorLights::fromNbt, DecorLights::toNbt), null);
    public static final int MAX_GROUPS = 64, MAX_LIGHTS = 20000;

    /** 블록 엔티티가 없는 조명 하나의 소속. */
    public record Member(String group, int order) {}

    private final Map<String, LightGroup> groups = new TreeMap<>();
    private final Map<String, Map<Long, Member>> lights = new HashMap<>();
    /** 서버의 리허설 (저장하지 않는다). */
    private static final LightRehearsal REHEARSAL = new LightRehearsal();
    private static final Set<String> CHANGED = new HashSet<>();
    private static boolean settingsChanged;

    static DecorLights fromNbt(CompoundTag t) {
        DecorLights d = new DecorLights();
        for (var e : t.getListOrEmpty("groups")) if (e instanceof CompoundTag g) {
            LightGroup v = LightGroup.fromNbt(g);
            if (!v.name().isEmpty() && d.groups.size() < MAX_GROUPS) d.groups.put(v.name(), v);
        }
        CompoundTag dims = t.getCompoundOrEmpty("lights");
        for (String dim : dims.keySet()) {
            d.lights.put(dim, members(dims.getListOrEmpty(dim)));
        }
        return d;
    }

    /** {@link #members(Map)} 로 적은 것을 되읽는다. */
    public static Map<Long, Member> members(ListTag l) {
        Map<Long, Member> m = new HashMap<>();
        for (var e : l) if (e instanceof CompoundTag g) {
            String name = g.getStringOr("group", "");
            long[] at = g.getLongArray("at").orElse(new long[0]);
            int[] order = g.getIntArray("order").orElse(new int[0]);
            for (int i = 0; i < at.length; i++) m.put(at[i], new Member(name, i < order.length ? Math.clamp(order[i], 0, 127) : 0));
        }
        return m;
    }

    CompoundTag toNbt() {
        CompoundTag t = new CompoundTag(), dims = new CompoundTag();
        ListTag l = new ListTag();
        for (LightGroup g : groups.values()) l.add(g.toNbt());
        t.put("groups", l);
        lights.forEach((dim, m) -> {
            if (!m.isEmpty()) dims.put(dim, members(m));
        });
        t.put("lights", dims);
        return t;
    }

    /** 그룹마다 한 줄: {group, at:[L; 칸…], order:[I; 순번…]}. */
    private static ListTag members(Map<Long, Member> m) {
        Map<String, List<Map.Entry<Long, Member>>> by = new TreeMap<>();
        m.entrySet().forEach(e -> by.computeIfAbsent(e.getValue().group, k -> new ArrayList<>()).add(e));
        ListTag l = new ListTag();
        by.forEach((name, list) -> {
            list.sort(Map.Entry.comparingByKey());
            CompoundTag g = new CompoundTag();
            g.putString("group", name);
            g.putLongArray("at", list.stream().mapToLong(Map.Entry::getKey).toArray());
            g.putIntArray("order", list.stream().mapToInt(e -> e.getValue().order).toArray());
            l.add(g);
        });
        return l;
    }

    public static DecorLights get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    static String dim(Level l) {
        return l.dimension().identifier().toString();
    }

    // ------------------------------------------------------------------ 그룹

    public Map<String, LightGroup> groups() {
        return groups;
    }

    /** 그룹을 만들거나 고친다. 너무 많으면 false. */
    public boolean put(LightGroup g) {
        if (g.name().isEmpty() || !groups.containsKey(g.name()) && groups.size() >= MAX_GROUPS) return false;
        groups.put(g.name(), g);
        settings();
        return true;
    }

    /** 그룹과, 블록 엔티티가 없는 조명들의 소속을 지운다. NBT 에 이름을 적은 조명은 그대로 두며, 같은 이름의 그룹을 다시 만들면 되살아난다. */
    public boolean delete(String name) {
        if (groups.remove(name) == null) return false;
        lights.forEach((dim, m) -> {
            if (m.values().removeIf(v -> v.group.equals(name))) CHANGED.add(dim);
        });
        REHEARSAL.runs().remove(name);
        settings();
        return true;
    }

    private void settings() {
        settingsChanged = true;
        setDirty();
    }

    // ------------------------------------------------------------------ 칸

    /** 이 칸의 소속. 없으면 null. */
    public Member at(Level l, BlockPos p) {
        Map<Long, Member> m = lights.get(dim(l));
        return m == null ? null : m.get(p.asLong());
    }

    public Map<Long, Member> members(Level l) {
        return lights.getOrDefault(dim(l), Map.of());
    }

    /** 블록 엔티티가 없는 조명을 그룹에 넣는다. 이름이 비면 뺀다. */
    public boolean assign(Level l, BlockPos p, String group, int order) {
        Map<Long, Member> m = lights.computeIfAbsent(dim(l), k -> new HashMap<>());
        Member to = group.isEmpty() ? null : new Member(group, Math.clamp(order, 0, 127)), was = to == null ? m.remove(p.asLong()) : m.size() >= MAX_LIGHTS && !m.containsKey(p.asLong()) ? to : m.put(p.asLong(), to);
        if (java.util.Objects.equals(to, was)) return false;
        CHANGED.add(dim(l));
        setDirty();
        return true;
    }

    /** 조명 블록이 사라졌다. */
    static void removed(ServerLevel l, BlockPos p) {
        DecorLights d = get(l.getServer());
        if (d.at(l, p) != null) d.assign(l, p, "", 0);
    }

    /** 이 칸의 조명(어느 쪽에 적든)을 그룹에 넣는다. 조명이 아니면 false. */
    boolean set(ServerLevel l, BlockPos p, String group, int order) {
        if (!(l.getBlockState(p).getBlock() instanceof DecorBlock b) || !b.def.isLight()) return false;
        if (b.def.field("Group") == null) return assign(l, p, group, order);
        if (!(l.getBlockEntity(p) instanceof DecorEntity e)) return false;
        CompoundTag t = e.data().copy();
        if (t.getStringOr("Group", "").equals(group) && t.getIntOr("Order", 0) == order) return false;
        t.putString("Group", group);
        t.putInt("Order", order);
        e.apply(t);
        return true;
    }

    /** 그룹마다 조명 수: {블록 엔티티 없는 것, 불려 있는 청크의 블록 엔티티 있는 것}. */
    Map<String, int[]> count(MinecraftServer s) {
        Map<String, int[]> out = new LinkedHashMap<>();
        groups.keySet().forEach(k -> out.put(k, new int[2]));
        for (Map<Long, Member> m : lights.values()) for (Member v : m.values()) out.computeIfAbsent(v.group, k -> new int[2])[0]++;
        for (ServerPlayer p : s.getPlayerList().getPlayers()) scan(p, out);
        return out;
    }

    /** 보는 사람 둘레 12청크의 블록 엔티티 조명 (같은 칸을 두 번 세지 않게 위치로 모은다). */
    private static final Set<DecorEntity> COUNTED = new HashSet<>();

    private static void scan(ServerPlayer p, Map<String, int[]> out) {
        int cx = p.getBlockX() >> 4, cz = p.getBlockZ() >> 4;
        for (int x = cx - 12; x <= cx + 12; x++) for (int z = cz - 12; z <= cz + 12; z++) {
            LevelChunk c = p.level().getChunkSource().getChunkNow(x, z);
            if (c != null) for (var be : c.getBlockEntities().values()) if (be instanceof DecorEntity e && !e.group().isEmpty() && COUNTED.add(e)) out.computeIfAbsent(e.group(), k -> new int[2])[1]++;
        }
    }

    Map<String, int[]> counted(MinecraftServer s) {
        COUNTED.clear();
        try {
            return count(s);
        } finally {
            COUNTED.clear();
        }
    }

    // ------------------------------------------------------------------ 리허설

    static void rehearse(String group, int from) {
        REHEARSAL.runs().put(group, new LightRehearsal.Run(System.currentTimeMillis(), from));
        settingsChanged = true;
    }

    /** group 이 비면 모두 멈춘다. */
    static boolean stop(String group) {
        boolean had = group.isEmpty() ? !REHEARSAL.runs().isEmpty() : REHEARSAL.runs().containsKey(group);
        if (group.isEmpty()) REHEARSAL.runs().clear();
        else REHEARSAL.runs().remove(group);
        settingsChanged |= had;
        return had;
    }

    static LightRehearsal rehearsal() {
        return REHEARSAL;
    }

    // ------------------------------------------------------------------ 알리기

    private DecorPackets.GroupsS2C groupsPacket() {
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag(), r = new ListTag();
        for (LightGroup g : groups.values()) l.add(g.toNbt());
        REHEARSAL.runs().forEach((k, v) -> {
            CompoundTag x = new CompoundTag();
            x.putString("group", k);
            x.putLong("started", v.startedMs());
            x.putInt("from", v.from());
            r.add(x);
        });
        t.put("groups", l);
        t.put("rehearsals", r);
        return new DecorPackets.GroupsS2C(t);
    }

    private DecorPackets.LightsS2C lightsPacket(String dim) {
        CompoundTag t = new CompoundTag();
        t.put("lights", members(lights.getOrDefault(dim, Map.of())));
        return new DecorPackets.LightsS2C(dim, t);
    }

    static void init() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!ServerPlayNetworking.canSend(handler.player, DecorPackets.GroupsS2C.ID)) return;
            DecorLights d = get(server);
            ServerPlayNetworking.send(handler.player, d.groupsPacket());
            for (String dim : d.lights.keySet()) ServerPlayNetworking.send(handler.player, d.lightsPacket(dim));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 == 0 && !REHEARSAL.runs().isEmpty()) {
                // 끝난 리허설은 스스로 사라진다
                DecorLights d = get(server);
                long now = System.currentTimeMillis();
                if (REHEARSAL.runs().entrySet().removeIf(e -> e.getValue().left(now) < -5 - (d.groups.containsKey(e.getKey()) ? d.groups.get(e.getKey()).end() : d.groups.values().stream().mapToInt(LightGroup::end).max().orElse(90)))) settingsChanged = true;
            }
            if (!settingsChanged && CHANGED.isEmpty()) return;
            DecorLights d = get(server);
            List<net.minecraft.network.protocol.common.custom.CustomPacketPayload> out = new ArrayList<>();
            if (settingsChanged) out.add(d.groupsPacket());
            for (String dim : CHANGED) out.add(d.lightsPacket(dim));
            settingsChanged = false;
            CHANGED.clear();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) if (ServerPlayNetworking.canSend(p, DecorPackets.GroupsS2C.ID)) out.forEach(x -> ServerPlayNetworking.send(p, x));
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            REHEARSAL.runs().clear();
            CHANGED.clear();
            settingsChanged = false;
        });
        LightCommands.register();
    }
}
