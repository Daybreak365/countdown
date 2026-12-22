package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/**
 * 카지노 순위. /casino top 과 순위 전광판이 함께 쓴다. 정산 기록(CasinoData)만 읽고 따로 저장하지 않는다.
 * 한 판이라도 한 사람만 들어가며, 접속하지 않은 사람도 남는다. 무료 칩·광물 교환·관리자 지급은 정산 기록에 없으므로 섞이지 않는다.
 */
public final class CasinoRanking {
    private CasinoRanking() {}

    /** 전광판이 가질 수 있는 가장 많은 줄. */
    public static final int MAX = 20;

    public enum Mode {
        /** 누적 순손익 (받은 칩 − 건 칩). */
        NET_PROFIT,
        /** 한 판에서 가장 크게 번 칩. */
        BIGGEST_WIN,
        /** 건 칩의 합. */
        TOTAL_WAGERED,
        /** 놀이한 판 수. */
        TOTAL_ROUNDS;

        public static final List<Mode> ALL = List.of(values());

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Mode of(String id) {
            for (Mode m : ALL) if (m.id().equalsIgnoreCase(id)) return m;
            return NET_PROFIT;
        }

        long value(CasinoData.Account a) {
            return switch (this) {
                case NET_PROFIT -> a.net();
                case BIGGEST_WIN -> a.biggest;
                case TOTAL_WAGERED -> a.wagered;
                case TOTAL_ROUNDS -> a.rounds;
            };
        }
    }

    public record Row(UUID id, String name, long value) {}

    /** 값이 큰 순서. 같으면 이름, 그래도 같으면 UUID 순이라 다시 계산해도 차례가 흔들리지 않는다. */
    public static List<Row> rank(Map<UUID, CasinoData.Account> accounts, Mode mode, int limit) {
        List<Row> out = new ArrayList<>();
        accounts.forEach((id, a) -> {
            if (a.rounds > 0) out.add(new Row(id, a.name, mode.value(a)));
        });
        out.sort(Comparator.comparingLong(Row::value).reversed().thenComparing(r -> r.name.toLowerCase(Locale.ROOT)).thenComparing(Row::id));
        return List.copyOf(out.subList(0, Math.min(limit, out.size())));
    }

    // 정산 기록이 바뀐 뒤 처음 물어볼 때만 다시 센다 (서버 스레드 전용)
    private static CasinoData source;
    private static long version = -1;
    private static final Map<Mode, List<Row>> CACHE = new EnumMap<>(Mode.class);

    /** 위에서부터 최대 {@link #MAX} 명. */
    public static List<Row> top(MinecraftServer server, Mode mode) {
        CasinoData d = CasinoData.get(server);
        if (d != source || d.version() != version) {
            source = d;
            version = d.version();
            CACHE.clear();
        }
        return CACHE.computeIfAbsent(mode, m -> rank(d.all(), m, MAX));
    }

    public static void forget() {
        source = null;
        CACHE.clear();
    }
}
