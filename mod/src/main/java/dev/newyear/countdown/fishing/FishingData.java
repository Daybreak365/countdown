package dev.newyear.countdown.fishing;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.fishing.FishPackets.CaughtS2C;
import dev.newyear.countdown.fishing.FishPackets.Page;
import dev.newyear.countdown.fishing.FishRules.Kind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/** 낚시 기록 (월드 저장 데이터): 사람마다 종류별 마릿수와 최고 길이, 종류별 서버 최고 기록, 어판장 게시판에 걸 최근의 귀한 물고기. */
public class FishingData extends SavedData {
    private static final class Best {
        int count, mm;
    }

    private static final class Angler {
        String name = "";
        long sold;
        final Map<String, Best> best = new HashMap<>();
    }

    private record Top(int mm, String name) {}

    /** 게시판에 걸 물고기. */
    public record Star(Catch fish, String name) {}

    private static final SavedDataType<FishingData> TYPE = new SavedDataType<>(ModReg.id("fishing"), FishingData::new,
            CompoundTag.CODEC.xmap(FishingData::fromNbt, FishingData::toNbt), null);

    private final Map<UUID, Angler> anglers = new LinkedHashMap<>();
    private final Map<String, Top> records = new HashMap<>();
    private @Nullable Star star;

    public static FishingData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    private Angler angler(UUID id) {
        return anglers.computeIfAbsent(id, k -> new Angler());
    }

    /** 낚은 것을 적고 카드에 붙일 표시(CaughtS2C 의 깃발)를 돌려준다. 물건은 기록하지 않는다. */
    int record(ServerPlayer p, Kind k, int mm) {
        if (k.junk()) return 0;
        Angler a = angler(p.getUUID());
        a.name = p.getGameProfile().name();
        Best b = a.best.computeIfAbsent(k.id, x -> new Best());
        int flags = b.count == 0 ? CaughtS2C.FIRST : mm > b.mm ? CaughtS2C.MINE : 0;
        b.count++;
        b.mm = Math.max(b.mm, mm);
        Top r = records.get(k.id);
        if (r == null || mm > r.mm) {
            // 서버에서 처음 잡힌 종류는 최고 기록이라고 알리지 않는다
            if (r != null) flags |= CaughtS2C.SERVER;
            records.put(k.id, new Top(mm, a.name));
        }
        setDirty();
        return flags;
    }

    void sold(ServerPlayer p, long value) {
        Angler a = angler(p.getUUID());
        a.name = p.getGameProfile().name();
        a.sold += value;
        setDirty();
    }

    /** 이 사람이 도감에 채운 종류 수. */
    int kindsOf(UUID id) {
        Angler a = anglers.get(id);
        if (a == null) return 0;
        int n = 0;
        for (Kind k : FishRules.KINDS) if (!k.junk() && a.best.containsKey(k.id)) n++;
        return n;
    }

    void star(ServerPlayer p, Catch c) {
        star = new Star(c, p.getGameProfile().name());
        setDirty();
    }

    public @Nullable Star star() {
        return star;
    }

    List<Page> pages(UUID id) {
        Angler a = anglers.get(id);
        List<Page> out = new ArrayList<>();
        for (Kind k : FishRules.KINDS) {
            if (k.junk()) continue;
            Best b = a == null ? null : a.best.get(k.id);
            Top r = records.get(k.id);
            out.add(new Page(k.id, b == null ? 0 : b.count, b == null ? 0 : b.mm, r == null ? 0 : r.mm, r == null ? "" : r.name));
        }
        return out;
    }

    // ------------------------------------------------------------------ 저장

    private CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Angler> e : anglers.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.store("Id", UUIDUtil.CODEC, e.getKey());
            c.putString("Name", e.getValue().name);
            c.putLong("Sold", e.getValue().sold);
            CompoundTag best = new CompoundTag();
            for (Map.Entry<String, Best> b : e.getValue().best.entrySet()) best.putIntArray(b.getKey(), new int[] {b.getValue().count, b.getValue().mm});
            c.put("Best", best);
            list.add(c);
        }
        nbt.put("Anglers", list);
        CompoundTag rec = new CompoundTag();
        for (Map.Entry<String, Top> e : records.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putInt("mm", e.getValue().mm);
            c.putString("name", e.getValue().name);
            rec.put(e.getKey(), c);
        }
        nbt.put("Records", rec);
        if (star != null) {
            CompoundTag c = new CompoundTag();
            c.putString("kind", star.fish.id());
            c.putInt("mm", star.fish.mm());
            c.putString("name", star.name);
            nbt.put("Star", c);
        }
        return nbt;
    }

    private static FishingData fromNbt(CompoundTag nbt) {
        FishingData d = new FishingData();
        ListTag list = nbt.getListOrEmpty("Anglers");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompoundOrEmpty(i);
            UUID id = c.read("Id", UUIDUtil.CODEC).orElse(null);
            if (id == null) continue;
            Angler a = d.angler(id);
            a.name = c.getStringOr("Name", "");
            a.sold = c.getLongOr("Sold", 0);
            CompoundTag best = c.getCompoundOrEmpty("Best");
            for (String k : best.keySet()) {
                int[] v = best.getIntArray(k).orElse(new int[0]);
                if (v.length < 2) continue;
                Best b = new Best();
                b.count = v[0];
                b.mm = v[1];
                a.best.put(k, b);
            }
        }
        CompoundTag rec = nbt.getCompoundOrEmpty("Records");
        for (String k : rec.keySet()) {
            CompoundTag c = rec.getCompoundOrEmpty(k);
            d.records.put(k, new Top(c.getIntOr("mm", 0), c.getStringOr("name", "")));
        }
        CompoundTag s = nbt.getCompoundOrEmpty("Star");
        if (!s.isEmpty()) d.star = new Star(new Catch(s.getStringOr("kind", ""), s.getIntOr("mm", 0)), s.getStringOr("name", ""));
        return d;
    }
}
