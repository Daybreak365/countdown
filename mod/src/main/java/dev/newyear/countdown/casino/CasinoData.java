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
 * 카지노 플레이어 기록 (월드 저장 데이터): 무료 칩을 받았는지, 접속하지 않은 동안 쌓인 당첨금,
 * 누적 베팅·회수액·최고 당첨·판 수. 플레이어는 UUID 로 구분하고, 순위표에 쓸 이름을 함께 남긴다.
 */
public class CasinoData extends SavedData {
    public static final class Account {
        public String name = "";
        public boolean starter;
        public long pending;
        public long wagered, returned, biggest;
        public int rounds;
        /** 처리 중인 소원에 맡겨 둔 칩. 서버가 꺼지면 다음 시작 때 돌려준다(pending). */
        public long wishHold;
        /** 소원 값으로 낸 칩 누계. */
        public long wishSpent;
        /** 파산했을 때 첫눈이 한 번 주는 칩 (CasinoRescue.NONE·TALKING·DONE). */
        public int rescue;
        /** 칩 쪼개기 안내(ChipGuide)를 이미 보았는지. */
        public boolean chipGuide;
        /** 칩 보관함(ChipPouch)에 든 칩: 단계마다 개수. */
        public final long[] pouch = new long[CasinoChips.TIERS];

        public long pouchValue() {
            long v = 0;
            for (int t = 0; t < pouch.length; t++) v += pouch[t] * CasinoChips.VALUES[t];
            return v;
        }

        public long net() {
            return returned - wagered;
        }
    }

    private static final SavedDataType<CasinoData> TYPE = new SavedDataType<>(ModReg.id("casino"), CasinoData::new,
            CompoundTag.CODEC.xmap(CasinoData::fromNbt, CasinoData::toNbt), null);

    private final Map<UUID, Account> accounts = new HashMap<>();
    /** 슬롯머신 잭팟 (서버 전체 공용, 1/100 칩 단위). */
    public long slotJackpotCents = SlotRules.JACKPOT_SEED * 100;
    /** 마지막 잭팟: 받은 사람 이름, 칩, 시각(ms). 잭팟 전광판이 보여 준다. 아직 없으면 빈 이름. */
    public String jackpotWinner = "";
    public long jackpotAmount, jackpotTime;

    public static CasinoData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public Account account(UUID id) {
        return accounts.computeIfAbsent(id, k -> new Account());
    }

    public Map<UUID, Account> all() {
        return accounts;
    }

    private long version;

    /** 기록이 바뀔 때마다 늘어난다. 순위는 이 값이 달라졌을 때만 다시 센다. */
    public long version() {
        return version;
    }

    public void touch() {
        version++;
        setDirty();
    }

    CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Account> e : accounts.entrySet()) {
            Account a = e.getValue();
            CompoundTag c = new CompoundTag();
            c.store("Id", UUIDUtil.CODEC, e.getKey());
            c.putString("Name", a.name);
            c.putBoolean("Starter", a.starter);
            c.putLong("Pending", a.pending);
            c.putLong("Wagered", a.wagered);
            c.putLong("Returned", a.returned);
            c.putLong("Biggest", a.biggest);
            c.putInt("Rounds", a.rounds);
            c.putLong("WishHold", a.wishHold);
            c.putLong("WishSpent", a.wishSpent);
            c.putInt("Rescue", a.rescue);
            c.putBoolean("ChipGuide", a.chipGuide);
            c.putLongArray("Pouch", a.pouch);
            list.add(c);
        }
        nbt.put("Accounts", list);
        nbt.putLong("SlotJackpot", slotJackpotCents);
        nbt.putString("JackpotWinner", jackpotWinner);
        nbt.putLong("JackpotAmount", jackpotAmount);
        nbt.putLong("JackpotTime", jackpotTime);
        return nbt;
    }

    static CasinoData fromNbt(CompoundTag nbt) {
        CasinoData data = new CasinoData();
        ListTag list = nbt.getListOrEmpty("Accounts");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompoundOrEmpty(i);
            UUID id = c.read("Id", UUIDUtil.CODEC).orElse(null);
            if (id == null) continue;
            Account a = new Account();
            a.name = c.getStringOr("Name", "");
            a.starter = c.getBooleanOr("Starter", false);
            a.pending = Math.max(0, c.getLongOr("Pending", 0));
            a.wagered = c.getLongOr("Wagered", 0);
            a.returned = c.getLongOr("Returned", 0);
            a.biggest = c.getLongOr("Biggest", 0);
            a.rounds = c.getIntOr("Rounds", 0);
            // 처리 중이던 소원은 서버가 꺼질 때 사라졌으므로 맡긴 칩은 다음 접속 때 돌려준다
            a.pending += Math.max(0, c.getLongOr("WishHold", 0));
            a.wishSpent = Math.max(0, c.getLongOr("WishSpent", 0));
            a.rescue = c.getIntOr("Rescue", CasinoRescue.NONE);
            a.chipGuide = c.getBooleanOr("ChipGuide", false);
            long[] pouch = c.getLongArray("Pouch").orElse(new long[0]);
            for (int t = 0; t < a.pouch.length && t < pouch.length; t++) a.pouch[t] = Math.max(0, pouch[t]);
            data.accounts.put(id, a);
        }
        data.slotJackpotCents = Math.max(SlotRules.JACKPOT_SEED * 100, nbt.getLongOr("SlotJackpot", SlotRules.JACKPOT_SEED * 100));
        data.jackpotWinner = nbt.getStringOr("JackpotWinner", "");
        data.jackpotAmount = nbt.getLongOr("JackpotAmount", 0);
        data.jackpotTime = nbt.getLongOr("JackpotTime", 0);
        return data;
    }
}
