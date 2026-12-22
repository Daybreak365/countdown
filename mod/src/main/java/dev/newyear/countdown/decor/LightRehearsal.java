package dev.newyear.countdown.decor;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 조명 리허설: 조명만 다른 시각으로 본다. 카운트다운 목표·타종·불꽃·기록은 그대로다. 서버와 클라이언트가 같은 계산을 쓴다. */
public final class LightRehearsal {
    /** 모든 그룹. */
    public static final String ALL = "*";

    /** startedMs(서버 시계)에 목표 from 초 전이었던 것으로 친다. */
    public record Run(long startedMs, int from) {
        public double left(long nowMs) {
            return from - (nowMs - startedMs) / 1000.0;
        }
    }

    private final Map<String, Run> runs = new ConcurrentHashMap<>();

    public Map<String, Run> runs() {
        return runs;
    }

    /** 이 그룹이 볼 '목표까지 남은 초'. 리허설이 없으면 진짜 목표. 그룹 리허설이 전체 리허설보다 먼저다. */
    public double left(String group, long nowMs, long targetMs) {
        Run r = runs.isEmpty() ? null : runs.getOrDefault(group, runs.get(ALL));
        return r == null ? (targetMs - nowMs) / 1000.0 : r.left(nowMs);
    }

    public boolean active(String group) {
        return !runs.isEmpty() && (runs.containsKey(group) || runs.containsKey(ALL));
    }
}
