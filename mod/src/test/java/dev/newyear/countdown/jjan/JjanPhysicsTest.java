package dev.newyear.countdown.jjan;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 내 잔 물리 (원작 stepMe · collide): 잡으면 들려서 목표점으로 따라가고 놓으면 받침으로 돌아간다. 다른 잔에 닿으면 밀려나고
 * 충분히 빨리 다가갔을 때만 짠이 나며, 붙어서 밀고 있는 동안에는 다시 나지 않는다. 떼었다가 다시 오면 또 난다.
 */
class JjanPhysicsTest {
    private static final JjanCatalog CAT = JjanCatalog.load();
    private static final JjanTables.Def SQUARE = JjanTables.byId("square");
    private static final double DT = 1 / 60.0;

    private static JjanPhysics.Dims dims(String glass) {
        JjanCatalog.Glass g = CAT.glass(glass);
        double k = JjanRules.GLASS_SCALE;
        return new JjanPhysics.Dims(g.contactR() * k, g.contactLow() * k, g.height() * k, g.contactMid() * k);
    }

    private static double liftY(JjanPhysics.Dims d) {
        return SQUARE.top + JjanRules.LIFT - d.contactMid();
    }

    /** 든 높이에 멈춰 있는 다른 잔. */
    private static JjanPhysics.Other held(int seat, String glass, double x, double z, boolean clinkable) {
        JjanPhysics.Dims d = dims(glass);
        double y = liftY(d);
        return new JjanPhysics.Other(seat, x, y, z, 0, 0, d.radius(), y + d.contactLow(), y + d.height(), clinkable);
    }

    private static final class Run {
        final JjanPhysics p = new JjanPhysics();
        final JjanPhysics.Dims me;
        final List<JjanPhysics.Other> others = new ArrayList<>();
        final List<JjanPhysics.Hit> hits = new ArrayList<>();
        final double homeX, homeZ;

        Run(String glass, double x, double z) {
            me = dims(glass);
            homeX = x;
            homeZ = z;
            p.reset(x, liftY(me), z);
        }

        void hold(double tx, double tz, double seconds) {
            for (double t = 0; t < seconds; t += DT) p.step(SQUARE, DT, true, tx, tz, homeX, homeZ, SQUARE.top, me, others, hits);
        }

        void letGo(double seconds) {
            for (double t = 0; t < seconds; t += DT) p.step(SQUARE, DT, false, 0, 0, homeX, homeZ, SQUARE.top, me, others, hits);
        }
    }

    @Test
    void heldGlassRisesAndFollowsTheCursorThenSettles() {
        Run r = new Run("pint", 0, 0.55);
        r.p.reset(0, SQUARE.top, 0.55);
        r.hold(-0.3, 0.1, 1.5);
        assertEquals(-0.3, r.p.x, 0.01);
        assertEquals(0.1, r.p.z, 0.01);
        assertEquals(liftY(r.me), r.p.y, 0.01, "몸통 가운데가 상판 위 LIFT 높이");
        assertTrue(r.p.speed() < 0.02, "출렁이다 멈춘다");
    }

    @Test
    void releasedGlassReturnsToItsCoasterAndLands() {
        Run r = new Run("pint", 0, 0.55);
        r.hold(-0.4, -0.2, 1.0);
        r.letGo(1.5);
        assertEquals(0, r.p.x, 0.01);
        assertEquals(0.55, r.p.z, 0.01);
        assertEquals(SQUARE.top, r.p.y, 1e-3);
    }

    @Test
    void neverLeavesTheTable() {
        Run r = new Run("pint", 0, 0.55);
        r.hold(5, 5, 1.5);
        assertTrue(SQUARE.inRegion(r.p.x, r.p.z));
    }

    @Test
    void oneHitWhilePushingAgainstAGlass() {
        Run r = new Run("pint", -0.5, 0);
        JjanPhysics.Other o = held(1, "pint", 0.2, 0, true);
        r.others.add(o);
        r.hold(0.6, 0, 2.0);   // 상대 잔 너머를 계속 밀어붙인다
        assertEquals(1, r.hits.size(), "붙어서 밀고 있는 동안에는 다시 울리지 않는다");
        JjanPhysics.Hit h = r.hits.get(0);
        assertEquals(1, h.seat());
        assertTrue(h.countable());
        assertTrue(h.strength() >= 0.05 && h.strength() <= 1);
        assertTrue(h.nx() < -0.99, "내 잔은 왼쪽으로 밀려난다");
        double gap = Math.hypot(r.p.x - o.x(), r.p.z - o.z());
        assertTrue(gap >= r.me.radius() + o.radius() - 1e-6, "겹치지 않는다");
    }

    @Test
    void pullingAwayAndComingBackClinksAgain() {
        Run r = new Run("pint", -0.5, 0);
        r.others.add(held(1, "pint", 0.2, 0, true));
        r.hold(0.6, 0, 0.8);
        r.hold(-0.5, 0, 0.8);
        r.hold(0.6, 0, 0.8);
        assertEquals(2, r.hits.size());
        assertTrue(r.hits.get(1).countable(), "충분히 떨어졌다 0.65초 뒤에 다시 오면 또 센다");
    }

    @Test
    void quickBounceSoundsButIsNotCountedAgain() {
        Run r = new Run("pint", -0.5, 0);
        r.others.add(held(1, "pint", 0.2, 0, true));
        r.hold(0.6, 0, 0.3);     // 닿고
        r.hold(-0.5, 0, 0.12);   // 살짝 뗐다가
        r.hold(0.6, 0, 0.12);    // 곧바로 다시
        assertEquals(2, r.hits.size(), "소리는 다시 난다");
        assertFalse(r.hits.get(1).countable(), "0.65초 안의 재접촉은 세지 않는다");
    }

    @Test
    void slowTouchIsNotAClink() {
        Run r = new Run("pint", -0.5, 0);
        JjanPhysics.Other o = held(1, "pint", 0.2, 0, true);
        r.others.add(o);
        double contact = o.x() - (r.me.radius() + o.radius());
        r.p.reset(contact - 0.004, liftY(r.me), 0);
        r.hold(contact + 0.01, 0, 1.0);   // 거의 닿은 자리에서 살살
        assertTrue(r.hits.isEmpty());
    }

    @Test
    void busyGlassPushesButDoesNotClink() {
        Run r = new Run("pint", -0.5, 0);
        JjanPhysics.Other o = held(1, "pint", 0.2, 0, false);
        r.others.add(o);
        r.hold(0.6, 0, 1.0);
        assertTrue(r.hits.isEmpty());
        assertTrue(Math.hypot(r.p.x - o.x(), r.p.z - o.z()) >= r.me.radius() + o.radius() - 1e-6);
    }

    @Test
    void liftedGlassPassesOverAGlassOnTheTable() {
        Run r = new Run("soju", -0.5, 0);
        JjanPhysics.Dims d = dims("pint");
        r.others.add(new JjanPhysics.Other(1, 0, SQUARE.top, 0, 0, 0, d.radius(), SQUARE.top + d.contactLow(), SQUARE.top + d.height(), true));
        r.hold(0.5, 0, 1.5);
        assertTrue(r.hits.isEmpty(), "든 높이가 달라 닿지 않는다");
        assertEquals(0.5, r.p.x, 0.02);
    }

    @Test
    void cursorPastTheEdgeGlidesToTheNearestEdgePointAndStops() {
        JjanTables.Def round = JjanTables.byId("round");
        JjanPhysics p = new JjanPhysics();
        JjanPhysics.Dims d = dims("pint");
        p.reset(1.3, round.top, 0);
        List<JjanPhysics.Hit> hits = new ArrayList<>();
        double[] want = round.clampRegion(0.3, 5);
        double maxSpeedAtEnd = 0;
        for (double t = 0; t < 1.5; t += DT) {
            p.step(round, DT, true, 0.3, 5, 1.3, 0, round.top, d, List.of(), hits);   // 커서는 탁자 밖 멀리
            assertTrue(round.inRegion(p.x, p.z), "탁자 밖으로 나가지 않는다");
            if (t > 1.0) maxSpeedAtEnd = Math.max(maxSpeedAtEnd, p.speed());
        }
        assertEquals(want[0], p.x, 0.01, "커서에 가장 가까운 끝으로 간다");
        assertEquals(want[1], p.z, 0.01);
        assertTrue(maxSpeedAtEnd < 0.05, "끝에 붙어 떨거나 미끄러지지 않고 멈춘다");
    }

    @Test
    void ushapeHeldGlassCrossesTheMiddleToTheOppositeArm() {
        JjanTables.Def u = JjanTables.byId("ushape");
        JjanTables.Seat a = u.seats.get(0), b = u.seats.get(15);   // 서로 마주 보는 양 팔
        JjanPhysics p = new JjanPhysics();
        JjanPhysics.Dims d = dims("pint");
        p.reset(a.homeX(), u.top, a.homeZ());
        double y = u.top + JjanRules.LIFT - d.contactMid();
        List<JjanPhysics.Other> others = List.of(new JjanPhysics.Other(15, b.homeX(), y, b.homeZ(), 0, 0, d.radius(), y + d.contactLow(), y + d.height(), true));
        List<JjanPhysics.Hit> hits = new ArrayList<>();
        double lowestOverGap = Double.MAX_VALUE, lowestMidway = Double.MAX_VALUE;
        for (double t = 0; t < 2.5; t += DT) {
            p.step(u, DT, true, b.homeX(), b.homeZ(), a.homeX(), a.homeZ(), u.top, d, others, hits);
            if (!u.inRegion(p.x, p.z)) lowestOverGap = Math.min(lowestOverGap, p.y);
            if (Math.abs(p.x) < 0.5) lowestMidway = Math.min(lowestMidway, p.y);
        }
        assertFalse(hits.isEmpty(), "가운데 빈 곳을 가로질러 맞은편 잔과 짠");
        assertEquals(15, hits.get(0).seat());
        assertTrue(lowestOverGap >= u.top, "빈 곳 위에서 상판 높이 밑으로 떨어지지 않는다");
        assertTrue(lowestMidway > y - 0.05, "가운데쯤에서는 든 높이에 있다");
        // 놓으면 공중으로 날아 제자리에 내려앉는다
        lowestOverGap = Double.MAX_VALUE;
        for (double t = 0; t < 2.5; t += DT) {
            p.step(u, DT, false, 0, 0, a.homeX(), a.homeZ(), u.top, d, List.of(), hits);
            if (!u.inRegion(p.x, p.z)) lowestOverGap = Math.min(lowestOverGap, p.y);
        }
        assertTrue(lowestOverGap > u.top + 0.2, "돌아가는 길에도 빈 곳 위에서 떨어지지 않는다");
        assertEquals(a.homeX(), p.x, 0.01);
        assertEquals(a.homeZ(), p.z, 0.01);
        assertEquals(u.top, p.y, 1e-3);
    }

    @Test
    void fastSmallGlassesDoNotTunnel() {
        Run r = new Run("shot", -0.7, 0);
        JjanPhysics.Other o = held(1, "shot", 0, 0, true);
        r.others.add(o);
        for (int i = 0; i < 40; i++) r.p.step(SQUARE, 0.05, true, 0.7, 0, -0.7, 0, SQUARE.top, r.me, r.others, r.hits);   // 느린 프레임
        assertFalse(r.hits.isEmpty());
        assertTrue(r.p.x < o.x(), "통과하지 않고 앞에서 멈춘다");
    }
}
