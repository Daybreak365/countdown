package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * 카지노 플레이어 기록 (월드 저장 데이터): 처음 칩을 받았는지, 마지막으로 하루 칩을 받은 날, 접속하지 않은 동안 쌓인 당첨금,
 * 누적 베팅·회수액·최고 당첨·판 수. 플레이어는 UUID 로 구분하고, 순위표에 쓸 이름을 함께 남긴다.
 */
public class CasinoData extends SavedData {
    public static final class Account {
        public String name = "";
        public boolean starter;
        public long lastDaily = Long.MIN_VALUE;
        public long pending;
        public long wagered, returned, biggest;
        public int rounds;

        public long net() {
            return returned - wagered;
        }
    }

    private static final SavedDataType<CasinoData> TYPE = new SavedDataType<>(ModReg.id("casino"), CasinoData::new,
            CompoundTag.CODEC.xmap(CasinoData::fromNbt, CasinoData::toNbt), null);

    private final Map<UUID, Account> accounts = new HashMap<>();

    public static CasinoData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public Account account(UUID id) {
        return accounts.computeIfAbsent(id, k -> new Account());
    }

    public Map<UUID, Account> all() {
        return accounts;
    }

    public void touch() {
        setDirty();
    }

    private CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Account> e : accounts.entrySet()) {
            Account a = e.getValue();
            CompoundTag c = new CompoundTag();
            c.store("Id", UUIDUtil.CODEC, e.getKey());
            c.putString("Name", a.name);
            c.putBoolean("Starter", a.starter);
            c.putLong("Daily", a.lastDaily);
            c.putLong("Pending", a.pending);
            c.putLong("Wagered", a.wagered);
            c.putLong("Returned", a.returned);
            c.putLong("Biggest", a.biggest);
            c.putInt("Rounds", a.rounds);
            list.add(c);
        }
        nbt.put("Accounts", list);
        return nbt;
    }

    private static CasinoData fromNbt(CompoundTag nbt) {
        CasinoData data = new CasinoData();
        ListTag list = nbt.getListOrEmpty("Accounts");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompoundOrEmpty(i);
            UUID id = c.read("Id", UUIDUtil.CODEC).orElse(null);
            if (id == null) continue;
            Account a = new Account();
            a.name = c.getStringOr("Name", "");
            a.starter = c.getBooleanOr("Starter", false);
            a.lastDaily = c.getLongOr("Daily", Long.MIN_VALUE);
            a.pending = Math.max(0, c.getLongOr("Pending", 0));
            a.wagered = c.getLongOr("Wagered", 0);
            a.returned = c.getLongOr("Returned", 0);
            a.biggest = c.getLongOr("Biggest", 0);
            a.rounds = c.getIntOr("Rounds", 0);
            data.accounts.put(id, a);
        }
        return data;
    }
}
