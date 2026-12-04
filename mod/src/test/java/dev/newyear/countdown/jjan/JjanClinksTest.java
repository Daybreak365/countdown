package dev.newyear.countdown.jjan;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 짠 확정 (서버): 클라이언트가 알려 온 짠을 받아들일지, 셀지. 두 사람이 같은 짠을 함께 알려 와도 한 번만 세고,
 * 멀리 있거나 바쁜 잔, 아무도 들지 않은 잔, 높이가 안 맞는 잔은 받지 않는다.
 */
class JjanClinksTest {
    private static final JjanCatalog CAT = JjanCatalog.load();
    private static final JjanTables.Def SQUARE = JjanTables.byId("square");

    private final Map<Long, JjanClinks.Pair> pairs = new HashMap<>();

    private static JjanSession glass(int seat, double x, double z, boolean held) {
        JjanSession s = new JjanSession(UUID.randomUUID(), seat, 1000 + seat);
        s.ordered = true;
        s.state = JjanSession.ACTIVE;
        s.drink = CAT.drink("lager");
        s.glass = CAT.glass("pint");
        s.fill = 1;
        s.x = x;
        s.z = z;
        s.pose = held ? JjanSession.RAISED : JjanSession.RESTING;
        s.y = held ? SQUARE.top + JjanRules.LIFT - s.glass.contactMid() * JjanRules.GLASS_SCALE : SQUARE.top;
        return s;
    }

    /** 닿아 있는 두 잔 (하나는 들고 있다). */
    private static JjanSession[] touching() {
        JjanSession a = glass(0, 0, 0, true), b = glass(1, 0, 0, true);
        b.x = a.radius() + b.radius() - 0.01;
        return new JjanSession[]{a, b};
    }

    @Test
    void bothSidesReportingTheSameClinkCountsOnce() {
        JjanSession[] g = touching();
        assertEquals(JjanClinks.Result.COUNT, JjanClinks.judge(g[0], g[1], true, pairs, 100));
        assertEquals(JjanClinks.Result.REJECT, JjanClinks.judge(g[1], g[0], true, pairs, 101), "상대가 같은 짠을 알려 왔다");
    }

    @Test
    void bounceWithinCountCooldownOnlySounds() {
        JjanSession[] g = touching();
        assertEquals(JjanClinks.Result.COUNT, JjanClinks.judge(g[0], g[1], true, pairs, 100));
        assertEquals(JjanClinks.Result.SOUND, JjanClinks.judge(g[0], g[1], true, pairs, 100 + JjanRules.SOUND_COOLDOWN));
        assertEquals(JjanClinks.Result.COUNT, JjanClinks.judge(g[0], g[1], true, pairs, 100 + JjanRules.COUNT_COOLDOWN));
    }

    @Test
    void notCountableIsSoundOnly() {
        JjanSession[] g = touching();
        assertEquals(JjanClinks.Result.SOUND, JjanClinks.judge(g[0], g[1], false, pairs, 100));
        assertEquals(JjanClinks.Result.COUNT, JjanClinks.judge(g[0], g[1], true, pairs, 100 + JjanRules.SOUND_COOLDOWN), "센 적이 없으면 다음 셀 만한 짠은 센다");
    }

    @Test
    void farApartIsRejected() {
        JjanSession a = glass(0, -0.7, 0, true), b = glass(1, 0.7, 0, true);
        assertEquals(JjanClinks.Result.REJECT, JjanClinks.judge(a, b, true, pairs, 100));
        b.x = a.x + a.radius() + b.radius() + JjanClinks.REACH_SLACK - 0.01;
        assertEquals(JjanClinks.Result.COUNT, JjanClinks.judge(a, b, true, pairs, 100), "전송 지연만큼은 봐준다");
    }

    @Test
    void busyUnorderedOrSelfIsRejected() {
        JjanSession[] g = touching();
        g[1].action = JjanSession.SIPPING;
        assertEquals(JjanClinks.Result.REJECT, JjanClinks.judge(g[0], g[1], true, pairs, 100));
        g[1].action = JjanSession.IDLE;
        g[1].ordered = false;
        assertEquals(JjanClinks.Result.REJECT, JjanClinks.judge(g[0], g[1], true, pairs, 100));
        assertEquals(JjanClinks.Result.REJECT, JjanClinks.judge(g[0], g[0], true, pairs, 100));
        assertEquals(JjanClinks.Result.REJECT, JjanClinks.judge(g[0], null, true, pairs, 100));
    }

    @Test
    void someoneMustHoldOrJustHaveReleased() {
        JjanSession a = glass(0, 0, 0, false), b = glass(1, 0, 0, false);
        b.x = a.radius() + b.radius() - 0.01;
        assertEquals(JjanClinks.Result.REJECT, JjanClinks.judge(a, b, true, pairs, 100), "둘 다 탁자에 놓인 잔");
        a.heldTick = 100 - JjanClinks.HELD_GRACE;
        assertEquals(JjanClinks.Result.COUNT, JjanClinks.judge(a, b, true, pairs, 100), "휘두르며 놓은 순간의 짠");
    }

    @Test
    void glassesAtDifferentHeightsAreRejected() {
        JjanSession a = glass(0, 0, 0, true), b = glass(1, 0, 0, false);
        b.x = a.radius() + b.radius() - 0.01;
        a.y = SQUARE.top + 1.5;   // 하나는 한참 위
        assertEquals(JjanClinks.Result.REJECT, JjanClinks.judge(a, b, true, pairs, 100));
    }

    @Test
    void eachPairIsJudgedSeparately() {
        JjanSession a = glass(0, 0, 0, true), b = glass(1, 0, 0, true), c = glass(2, 0, 0, true);
        b.x = a.radius() + b.radius() - 0.01;
        c.x = -(a.radius() + c.radius() - 0.01);
        assertEquals(JjanClinks.Result.COUNT, JjanClinks.judge(a, b, true, pairs, 100));
        assertEquals(JjanClinks.Result.COUNT, JjanClinks.judge(a, c, true, pairs, 100), "A 가 B, C 와 한 번씩이면 A 는 2회");
    }
}
