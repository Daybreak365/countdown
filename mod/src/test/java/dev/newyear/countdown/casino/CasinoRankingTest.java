package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CasinoRankingTest {
    private static CasinoData.Account account(String name, int rounds, long wagered, long returned, long biggest) {
        CasinoData.Account a = new CasinoData.Account();
        a.name = name;
        a.rounds = rounds;
        a.wagered = wagered;
        a.returned = returned;
        a.biggest = biggest;
        return a;
    }

    private static List<String> names(Map<UUID, CasinoData.Account> m, CasinoRanking.Mode mode, int n) {
        return CasinoRanking.rank(m, mode, n).stream().map(CasinoRanking.Row::name).toList();
    }

    @Test
    void ordersProfitZeroAndLossAndSkipsThoseWhoNeverPlayed() {
        Map<UUID, CasinoData.Account> m = new HashMap<>();
        m.put(new UUID(0, 1), account("loser", 4, 9000, 5580, 100));
        m.put(new UUID(0, 2), account("even", 1, 100, 100, 0));
        m.put(new UUID(0, 3), account("winner", 9, 1000, 13450, 9000));
        CasinoData.Account gift = account("gifted", 0, 0, 0, 0);
        gift.starter = true;
        gift.pending = 1_000_000;      // 놀이하지 않고 받은 칩
        m.put(new UUID(0, 4), gift);
        assertEquals(List.of("winner", "even", "loser"), names(m, CasinoRanking.Mode.NET_PROFIT, 10));
        assertEquals(List.of(12450L, 0L, -3420L), CasinoRanking.rank(m, CasinoRanking.Mode.NET_PROFIT, 10).stream().map(CasinoRanking.Row::value).toList());
        assertEquals(List.of("winner", "loser", "even"), names(m, CasinoRanking.Mode.BIGGEST_WIN, 10));
        assertEquals(List.of("loser", "winner", "even"), names(m, CasinoRanking.Mode.TOTAL_WAGERED, 10));
        assertEquals(List.of("winner", "loser"), names(m, CasinoRanking.Mode.TOTAL_ROUNDS, 2));
        // 소원에 맡기거나 낸 칩, 나중에 받을 칩은 순위에 영향을 주지 않는다
        m.get(new UUID(0, 2)).pending = 9_999_999;
        m.get(new UUID(0, 2)).wishSpent = 9_999_999;
        assertEquals(List.of("winner", "even", "loser"), names(m, CasinoRanking.Mode.NET_PROFIT, 10));
    }

    @Test
    void tiesAlwaysComeOutInTheSameOrder() {
        Map<UUID, CasinoData.Account> a = new LinkedHashMap<>(), b = new LinkedHashMap<>();
        for (int i = 0; i < 30; i++) a.put(new UUID(0, i), account(i % 3 == 0 ? "Same" : "p" + i, 1, 100, 200, 100));
        a.entrySet().stream().sorted((x, y) -> y.getKey().compareTo(x.getKey())).forEach(e -> b.put(e.getKey(), e.getValue()));
        assertEquals(CasinoRanking.rank(a, CasinoRanking.Mode.NET_PROFIT, 20), CasinoRanking.rank(b, CasinoRanking.Mode.NET_PROFIT, 20));
        assertEquals(20, CasinoRanking.rank(a, CasinoRanking.Mode.NET_PROFIT, 20).size());
    }

    @Test
    void everyRecordRaisesTheVersion() {
        CasinoData d = new CasinoData();
        long v = d.version();
        d.touch();
        assertNotEquals(v, d.version());
        assertEquals(CasinoRanking.Mode.BIGGEST_WIN, CasinoRanking.Mode.of("BIGGEST_WIN"));
        assertEquals(CasinoRanking.Mode.TOTAL_ROUNDS, CasinoRanking.Mode.of("total_rounds"));
        assertEquals(CasinoRanking.Mode.NET_PROFIT, CasinoRanking.Mode.of("?"));
    }
}
