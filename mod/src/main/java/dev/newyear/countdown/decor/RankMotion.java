package dev.newyear.countdown.decor;

import dev.newyear.countdown.casino.CasinoRanking;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 순위 전광판에 지금 보이는 모습: 줄마다의 자리와 금액, 왕관의 자리. 시각(초)만 넣으면 그때의 모습을 계산한다.
 * 움직이는 도중에 새 자료가 오면 그 순간 화면에 보이던 자리와 금액에서 이어 간다. 같은 순위를 쓰는 전광판은 이것 하나를 함께 쓴다.
 */
public final class RankMotion {
    /** 줄이 자리를 옮기는 시간, 금액이 구르는 시간, 화살표·NEW 가 보이는 시간, 왕관이 옮겨 가는 시간 (초). */
    public static final double MOVE = 0.7, ROLL = 0.5, MARK = 5, CROWN = 0.9;
    public static final int NONE = 0, UP = 1, DOWN = -1, NEW = 2;

    public static final class Row {
        public final UUID id;
        public String name;
        /** 지금 순위 (0 = 1위). */
        public int rank;
        private double from, at = -1e9, valueAt = -1e9, bornAt = -1e9;
        private double valueFrom;
        private boolean running;
        private long value;
        private int mark = NONE;
        private double markAt = -1e9;

        private Row(CasinoRanking.Row r, int rank) {
            id = r.id();
            name = r.name();
            this.rank = rank;
            from = rank;
            value = r.value();
            valueFrom = value;
        }

        /** 보이는 자리 (0 = 맨 윗줄). 옮기는 중이면 줄 사이의 값. */
        public double pos(double t) {
            double k = Math.clamp((t - at) / MOVE, 0, 1);
            return from + (rank - from) * (running ? 1 - Math.pow(1 - k, 3) : k * k * k * (k * (6 * k - 15) + 10));
        }

        /** 화면에 보이는 금액. */
        public long shown(double t) {
            double k = Math.clamp((t - valueAt) / ROLL, 0, 1);
            return k >= 1 ? value : Math.round(valueFrom + (value - valueFrom) * (1 - Math.pow(1 - k, 3)));
        }

        public long value() {
            return value;
        }

        /** 옮기는 중이면 떠오르는 정도 (0–1). 올라가는 줄 > 새로 들어온 줄 > 내려가는 줄 순으로 앞에 있어 겹쳐 지나가도 섞이지 않는다. */
        public double lift(double t) {
            double k = Math.clamp((t - at) / MOVE, 0, 1), b = Math.clamp((t - bornAt) / MOVE, 0, 1);
            if (k < 1 && from != rank) return Math.min(1, Math.sin(Math.PI * k) * 4) * (from > rank ? 1 : 0.2);
            return b < 1 ? Math.min(1, (1 - b) * 4) * 0.6 : 0;
        }

        /** 새로 들어온 줄이 펼쳐진 정도 (0–1). */
        public double grown(double t) {
            double k = Math.clamp((t - bornAt) / 0.45, 0, 1);
            return 1 - Math.pow(1 - k, 3);
        }

        /** 잠시 보여 줄 표시: UP · DOWN · NEW · NONE. */
        public int mark(double t) {
            return t - markAt < MARK ? mark : NONE;
        }

        public boolean moving(double t) {
            return t - at < MOVE && from != rank;
        }
    }

    private List<Row> rows = new ArrayList<>();
    private boolean loaded;
    private double crownFrom, crownAt = -1e9, firstAt = -1e9;

    public List<Row> rows() {
        return rows;
    }

    /** 자료를 한 번이라도 받았는지. */
    public boolean loaded() {
        return loaded;
    }

    /** 1위가 바뀐 때 (초). 아직 없으면 아주 먼 옛날. */
    public double firstAt() {
        return firstAt;
    }

    /** 왕관의 자리: 예전 1위 자리에서 새 1위의 줄로 옮겨 간다. */
    public double crown(double t) {
        double to = rows.isEmpty() ? 0 : rows.getFirst().pos(t), k = Math.clamp((t - crownAt) / CROWN, 0, 1), e = k * k * (3 - 2 * k);
        return crownFrom * (1 - e) + to * e;
    }

    /** 왕관이 떠 있는 정도 (0–1). */
    public double crownLift(double t) {
        double k = Math.clamp((t - crownAt) / CROWN, 0, 1);
        return k >= 1 ? 0 : Math.sin(Math.PI * k);
    }

    /**
     * 새 순위를 받는다. quiet 면 (처음 받았거나 다시 가까이 왔을 때) 움직임 없이 그대로 놓는다.
     * 결과가 true 면 1위가 바뀌었다.
     */
    public boolean set(List<CasinoRanking.Row> now, double t, boolean quiet) {
        quiet |= !loaded;
        loaded = true;
        double crown = crown(t);
        UUID first = rows.isEmpty() ? null : rows.getFirst().id;
        Map<UUID, Row> old = new HashMap<>();
        for (Row r : rows) old.put(r.id, r);
        List<Row> out = new ArrayList<>();
        for (int i = 0; i < now.size(); i++) {
            CasinoRanking.Row n = now.get(i);
            Row r = quiet ? null : old.get(n.id());
            if (r == null) {
                r = new Row(n, i);
                if (!quiet) {
                    r.bornAt = r.markAt = t;
                    r.mark = NEW;
                }
                out.add(r);
                continue;
            }
            r.name = n.name();
            if (r.value != n.value()) {
                r.valueFrom = r.shown(t);
                r.valueAt = t;
                r.value = n.value();
            }
            if (r.rank != i) {
                double at = r.pos(t);
                r.running = r.moving(t);
                r.from = at;
                r.at = t;
                r.mark = i < r.rank ? UP : DOWN;
                r.markAt = t;
                r.rank = i;
            }
            out.add(r);
        }
        rows = out;
        boolean changed = !quiet && first != null && !out.isEmpty() && !out.getFirst().id.equals(first);
        if (changed) {
            crownFrom = crown;
            crownAt = firstAt = t;
        } else if (quiet) crownAt = firstAt = -1e9;
        return changed;
    }
}
