package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * 복권 장부 (월드 저장 데이터, 서버 전체 공용). 판매대가 여럿이어도 같은 회차를 판다.
 *
 * <ul>
 *   <li>회차: 복권 종류마다 지금 회차 번호, 섞어 둔 등수 순서, 판 장수, 아직 긁지 않은(=모르는) 등수별 장수.</li>
 *   <li>발행 장부: 판 복권마다 번호 → 종류·회차·등수·다 긁었는지. 정산하면 지운다 (같은 복권을 두 번 정산할 수 없다).</li>
 * </ul>
 */
public class LotteryData extends SavedData {
    public static final class Series {
        public int no;
        public int[] pool = new int[0];
        public int sold;
        /** 이 회차에서 아직 아무도 긁어 보지 않은 등수별 장수 (판매대 전광판의 "1등 남음"). */
        public final int[] hidden = new int[LotteryRules.TIERS];

        public int left() {
            return Math.max(0, pool.length - sold);
        }
    }

    public static final class Ticket {
        public int type, series, tier;
        public boolean done;
        /** 판 판매대의 기준 블록 위치 (BlockPos.asLong). 1등이 나오면 그 판매대가 "명당"이 된다. */
        public long booth;
    }

    private static final SavedDataType<LotteryData> TYPE = new SavedDataType<>(ModReg.id("casino_lottery"), LotteryData::new,
            CompoundTag.CODEC.xmap(LotteryData::fromNbt, LotteryData::toNbt), null);

    public final Series[] series = new Series[LotteryRules.TYPES];
    public long nextId = 1;
    public final Map<Long, Ticket> tickets = new HashMap<>();
    /** 판매대(기준 블록 위치)별 1등 당첨 횟수: 간판의 "1등 당첨 명당 ★n". */
    public final Map<Long, Integer> boothWins = new HashMap<>();

    public LotteryData() {
        for (int t = 0; t < LotteryRules.TYPES; t++) series[t] = new Series();
    }

    public static LotteryData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public void touch() {
        setDirty();
    }

    /** 지금 회차 (다 팔렸거나 처음이면 새 회차를 연다). 새로 열었으면 true 를 opened[0] 에. */
    public Series current(int type, Random rng, boolean[] opened) {
        Series s = series[type];
        if (s.pool.length == 0 || s.sold >= s.pool.length) {
            s.no++;
            s.pool = LotteryRules.newSeries(type, rng);
            s.sold = 0;
            System.arraycopy(LotteryRules.COUNT[type], 0, s.hidden, 0, LotteryRules.TIERS);
            if (opened != null && opened.length > 0) opened[0] = true;
            setDirty();
        }
        return s;
    }

    private CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        ListTag ss = new ListTag();
        for (Series s : series) {
            CompoundTag c = new CompoundTag();
            c.putInt("No", s.no);
            c.putIntArray("Pool", s.pool.clone());
            c.putInt("Sold", s.sold);
            c.putIntArray("Hidden", s.hidden.clone());
            ss.add(c);
        }
        nbt.put("Series", ss);
        nbt.putLong("NextId", nextId);
        ListTag ts = new ListTag();
        for (Map.Entry<Long, Ticket> e : tickets.entrySet()) {
            Ticket t = e.getValue();
            CompoundTag c = new CompoundTag();
            c.putLong("Id", e.getKey());
            c.putInt("Type", t.type);
            c.putInt("Series", t.series);
            c.putInt("Tier", t.tier);
            c.putBoolean("Done", t.done);
            c.putLong("Booth", t.booth);
            ts.add(c);
        }
        nbt.put("Tickets", ts);
        ListTag bw = new ListTag();
        for (Map.Entry<Long, Integer> e : boothWins.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putLong("Pos", e.getKey());
            c.putInt("Wins", e.getValue());
            bw.add(c);
        }
        nbt.put("BoothWins", bw);
        return nbt;
    }

    private static LotteryData fromNbt(CompoundTag nbt) {
        LotteryData d = new LotteryData();
        ListTag ss = nbt.getListOrEmpty("Series");
        for (int i = 0; i < Math.min(ss.size(), LotteryRules.TYPES); i++) {
            CompoundTag c = ss.getCompoundOrEmpty(i);
            Series s = d.series[i];
            s.no = Math.max(0, c.getIntOr("No", 0));
            int[] pool = c.getIntArray("Pool").orElse(new int[0]);
            boolean ok = pool.length == LotteryRules.SERIES[i];
            for (int v : pool) if (v < 0 || v > LotteryRules.LOSE) ok = false;
            s.pool = ok ? pool : new int[0];
            s.sold = ok ? Math.max(0, Math.min(pool.length, c.getIntOr("Sold", 0))) : 0;
            int[] hidden = c.getIntArray("Hidden").orElse(new int[0]);
            for (int t = 0; t < LotteryRules.TIERS; t++) s.hidden[t] = t < hidden.length ? Math.max(0, hidden[t]) : 0;
        }
        d.nextId = Math.max(1, nbt.getLongOr("NextId", 1));
        ListTag ts = nbt.getListOrEmpty("Tickets");
        for (int i = 0; i < ts.size(); i++) {
            CompoundTag c = ts.getCompoundOrEmpty(i);
            Ticket t = new Ticket();
            t.type = c.getIntOr("Type", 0);
            if (t.type < 0 || t.type >= LotteryRules.TYPES) continue;
            t.series = c.getIntOr("Series", 0);
            t.tier = Math.max(0, Math.min(LotteryRules.LOSE, c.getIntOr("Tier", LotteryRules.LOSE)));
            t.done = c.getBooleanOr("Done", false);
            t.booth = c.getLongOr("Booth", 0);
            d.tickets.put(c.getLongOr("Id", 0), t);
        }
        ListTag bw = nbt.getListOrEmpty("BoothWins");
        for (int i = 0; i < bw.size(); i++) {
            CompoundTag c = bw.getCompoundOrEmpty(i);
            d.boothWins.put(c.getLongOr("Pos", 0), Math.max(0, c.getIntOr("Wins", 0)));
        }
        return d;
    }
}
