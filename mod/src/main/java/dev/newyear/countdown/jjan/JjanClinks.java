package dev.newyear.countdown.jjan;

import java.util.Map;

/**
 * 짠 확정 (서버). 잔을 움직이고 부딪힘을 알아내는 건 원작처럼 각자의 클라이언트({@link JjanPhysics})가 하고,
 * 서버는 알려 온 짠이 그럴듯한지 보고 소리를 퍼뜨릴지, 횟수를 셀지만 정한다:
 * 같은 테이블의 서로 다른 두 잔, 둘 다 짠할 수 있는 상태(술이 있고 아무 동작도 하지 않음), 적어도 한쪽은 들고 있었음,
 * 서버가 아는 두 잔의 자리가 닿을 만큼 가까움(전송 지연만큼 여유를 둔다), 같은 쌍의 쿨다운.
 * 두 사람이 서로를 향해 움직이면 양쪽이 같은 짠을 알려 오는데, 쿨다운 안의 두 번째 알림은 버려서 한 번만 센다.
 * Minecraft 월드와 무관해서 단위 테스트로 검증한다.
 */
public final class JjanClinks {
    /** 알려 온 위치와 서버가 아는 위치가 다를 수 있는 여유 (블록). 빠르게 흔든 잔은 한 틱에 0.5블록 넘게 움직인다. */
    public static final double REACH_SLACK = 0.75, HEIGHT_SLACK = 0.3;
    /** 잔을 놓은 뒤에도 이만큼(틱)은 든 것으로 본다 (휘두르며 놓은 순간의 짠). */
    public static final int HELD_GRACE = 10;

    public enum Result { REJECT, SOUND, COUNT }

    /** 두 잔 사이의 쿨다운 상태. */
    public static final class Pair {
        long lastSound = Long.MIN_VALUE / 2, lastCount = Long.MIN_VALUE / 2;
    }

    private JjanClinks() {}

    static long pairKey(long a, long b) {
        long lo = Math.min(a, b), hi = Math.max(a, b);
        return lo * 1_000_003L ^ Long.rotateLeft(hi, 29);
    }

    static boolean heldRecently(JjanSession s, long now) {
        return s.pose == JjanSession.RAISED || now - s.heldTick <= HELD_GRACE;
    }

    /**
     * from 이 to 와 부딪혔다고 알려 왔다. countable 은 알려 온 쪽이 원작 규칙(떨어졌다 다시 왔다)으로 셀 만하다고 본 것.
     * 결과: REJECT(무시), SOUND(소리·연출만), COUNT(소리 + 두 사람 모두 1회).
     */
    public static Result judge(JjanSession from, JjanSession to, boolean countable, Map<Long, Pair> pairs, long now) {
        if (from == null || to == null || from == to || from.sessionId == to.sessionId) return Result.REJECT;
        if (!from.canClink() || !to.canClink()) return Result.REJECT;
        if (!heldRecently(from, now) && !heldRecently(to, now)) return Result.REJECT;
        double d = Math.hypot(from.x - to.x, from.z - to.z);
        if (d > from.radius() + to.radius() + REACH_SLACK) return Result.REJECT;
        if (Math.max(from.low(), to.low()) > Math.min(from.high(), to.high()) + HEIGHT_SLACK) return Result.REJECT;
        Pair pr = pairs.computeIfAbsent(pairKey(from.sessionId, to.sessionId), k -> new Pair());
        if (now - pr.lastSound < JjanRules.SOUND_COOLDOWN) return Result.REJECT;   // 같은 짠을 상대도 알려 왔다
        pr.lastSound = now;
        if (countable && now - pr.lastCount >= JjanRules.COUNT_COOLDOWN) {
            pr.lastCount = now;
            return Result.COUNT;
        }
        return Result.SOUND;
    }
}
