package dev.newyear.countdown.decor;

import dev.newyear.countdown.casino.CasinoRanking;
import dev.newyear.countdown.casino.CasinoRanking.Mode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 순위 전광판의 서버 쪽. 불려 있는 전광판이 쓰는 순위만, 그 가까이에 있는 사람에게만, 내용이 바뀌었을 때만 보낸다.
 * 순위 계산은 CasinoRanking 이 정산 기록이 바뀐 뒤 한 번만 하므로 전광판이 몇 개든 같은 결과를 나눠 쓴다.
 */
public final class RankBoards {
    private RankBoards() {}

    public static final String ID = "casino_leaderboard";
    /** 전광판에서 이만큼 안에 있는 사람에게 보낸다 (칸). */
    private static final double RANGE = 256;

    private static final Set<DecorEntity> LOADED = new HashSet<>();

    /** 순위마다의 지금 내용과, 바뀔 때마다 늘어나는 번호. */
    private static final Map<Mode, List<CasinoRanking.Row>> NOW = new HashMap<>();
    private static final int[] REVISION = new int[Mode.ALL.size()];
    /** 사람마다 마지막으로 보낸 번호 (0 = 보고 있지 않음). */
    private static final Map<UUID, int[]> SENT = new HashMap<>();

    /** 서버 월드에 올라온 전광판 (청크를 부르는 스레드에서도 불린다). */
    static void check(DecorEntity e) {
        if (e.def().id.equals(ID)) synchronized (LOADED) {
            LOADED.add(e);
        }
    }

    static void tick(MinecraftServer server) {
        List<DecorEntity> boards;
        synchronized (LOADED) {
            LOADED.removeIf(DecorEntity::isRemoved);
            if (LOADED.isEmpty() && SENT.isEmpty()) return;
            boards = List.copyOf(LOADED);
        }
        Set<Mode> used = new HashSet<>();
        for (DecorEntity e : boards) used.addAll(modes(e));
        for (Mode m : used) {
            List<CasinoRanking.Row> rows = CasinoRanking.top(server, m);
            if (rows.equals(NOW.put(m, rows)) && REVISION[m.ordinal()] > 0) continue;
            REVISION[m.ordinal()]++;
        }
        Set<UUID> here = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            here.add(p.getUUID());
            if (!ServerPlayNetworking.canSend(p, DecorPackets.RanksS2C.ID)) continue;
            Set<Mode> near = new HashSet<>();
            for (DecorEntity e : boards) {
                BlockPos b = e.getBlockPos();
                if (e.getLevel() == p.level() && p.distanceToSqr(b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5) < RANGE * RANGE) near.addAll(modes(e));
            }
            int[] sent = SENT.computeIfAbsent(p.getUUID(), k -> new int[REVISION.length]);
            for (Mode m : Mode.ALL) {
                int i = m.ordinal();
                if (!near.contains(m)) sent[i] = 0;
                else if (sent[i] != REVISION[i]) {
                    // 처음 보거나 다시 가까이 온 사람에게는 변동 효과 없이 (quiet)
                    ServerPlayNetworking.send(p, new DecorPackets.RanksS2C(i, sent[i] == 0, new ArrayList<>(NOW.get(m))));
                    sent[i] = REVISION[i];
                }
            }
        }
        SENT.keySet().retainAll(here);
    }

    /** 이 사람에게 보낸 것을 잊는다: 다시 접속하면 처음부터 조용히 받는다. */
    static void forget(UUID player) {
        SENT.remove(player);
    }

    static void clear() {
        synchronized (LOADED) {
            LOADED.clear();
        }
        NOW.clear();
        SENT.clear();
        CasinoRanking.forget();
    }

    private static List<Mode> modes(DecorEntity e) {
        return e.flag("AutoCycle") ? Mode.ALL : List.of(Mode.of(e.string("Mode")));
    }

    /** 지금 이 전광판에 보이는 순위. 넘기기를 켜면 고른 것부터 차례로 돈다 (모두 같은 때에 넘어간다). */
    public static Mode mode(DecorEntity e, long nowMs) {
        Mode m = Mode.of(e.string("Mode"));
        if (!e.flag("AutoCycle")) return m;
        long k = Math.floorDiv(nowMs, Math.max(5, e.number("CycleSeconds")) * 1000L);
        return Mode.ALL.get((int) Math.floorMod(m.ordinal() + k, (long) Mode.ALL.size()));
    }

    /** 이 순위로 넘어온 뒤 지난 시간 (초). 넘기기를 껐으면 아주 큰 값. */
    public static double sinceSwitch(DecorEntity e, long nowMs) {
        return e.flag("AutoCycle") ? Math.floorMod(nowMs, Math.max(5, e.number("CycleSeconds")) * 1000L) / 1000.0 : 1e9;
    }
}
