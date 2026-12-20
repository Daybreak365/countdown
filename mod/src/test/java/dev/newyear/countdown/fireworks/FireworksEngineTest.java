package dev.newyear.countdown.fireworks;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 불꽃 엔진: 해석적 운동, 결정성(모든 클라이언트가 같은 쇼), 대본 읽기, 종류별 생성, 소리 사건. */
class FireworksEngineTest {
    private static final Site SITE = new Site(100, 64, -50, 30f);

    private static Cue cue(ShellType type, double t) {
        Cue c = new Cue();
        c.type = type;
        c.t = t;
        if (type == ShellType.SHAPE) c.text = "2027";
        return c;
    }

    /** 무엇을 내보냈는지 세고, NaN·무한대를 잡는다. */
    static final class Recorder implements FwSink {
        int glows, streaks, lights, smokes;
        /** 경계 구 밖으로 가장 멀리 나간 거리(0 이하면 모두 안). */
        double worst = -1e9;
        double cx, cy, cz, R;
        final List<String> bad = new ArrayList<>();

        private void check(String what, double... v) {
            for (double d : v) {
                if (!Double.isFinite(d)) {
                    bad.add(what + " @" + new Throwable().getStackTrace()[2] + " " + java.util.Arrays.toString(v));
                    return;
                }
            }
        }

        private void dist(double x, double y, double z) {
            worst = Math.max(worst, Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz)) - R);
        }

        @Override
        public void glow(double x, double y, double z, float r, float g, float b, float intensity, float size) {
            glows++;
            check("glow", x, y, z, r, g, b, intensity, size);
            dist(x, y, z);
        }

        @Override
        public void streak(double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float b, float i0, float i1, float width) {
            streaks++;
            check("streak", x0, y0, z0, x1, y1, z1, r, g, b, i0, i1, width);
        }

        @Override
        public void light(double x, double y, double z, float r, float g, float b, float intensity, float radius) {
            lights++;
            check("light", x, y, z, r, g, b, intensity, radius);
        }

        @Override
        public void smoke(double x, double y, double z, float radius, float alpha, float shade, int seed) {
            smokes++;
            check("smoke", x, y, z, radius, alpha, shade);
        }
    }

    @Test
    void analyticMotionMatchesNumericIntegration() {
        Shell s = Shell.build(cue(ShellType.PEONY, 5), SITE, 42, 2.0, 0.5);
        assertTrue(s.starCount() > 50);
        Shell.Group g = s.groups.get(0);
        for (int i : new int[]{0, 7, s.starCount() / 2}) {
            if (i < g.from || i >= g.to) continue;
            double x = s.p0[i * 3], y = s.p0[i * 3 + 1], z = s.p0[i * 3 + 2];
            double vx = s.v0[i * 3], vy = s.v0[i * 3 + 1], vz = s.v0[i * 3 + 2];
            double dt = 1e-4;
            // 선형 끌림: dv/dt = (v∞ - v) / τ
            for (double e = 0; e < 1.5 - 1e-9; e += dt) {
                vx += (g.vix - vx) / g.tau * dt;
                vy += (g.viy - vy) / g.tau * dt;
                vz += (g.viz - vz) / g.tau * dt;
                x += vx * dt;
                y += vy * dt;
                z += vz * dt;
            }
            double[] p = s.starPos(i, 1.5);
            assertEquals(x, p[0], 0.05, "x 별 " + i);
            assertEquals(y, p[1], 0.05, "y 별 " + i);
            assertEquals(z, p[2], 0.05, "z 별 " + i);
        }
    }

    @Test
    void sameSeedSameShow() {
        for (ShellType t : ShellType.values()) {
            Shell a = Shell.build(cue(t, 6), SITE, 777, 1, 0);
            Shell b = Shell.build(cue(t, 6), SITE, 777, 1, 0);
            assertEquals(a.starCount(), b.starCount(), t.id());
            assertEquals(a.puffCount(), b.puffCount(), t.id());
            for (int i = 0; i < a.starCount(); i++) {
                assertArrayEquals(a.starPos(i, 0.8), b.starPos(i, 0.8), 1e-12, t.id() + " 별 " + i);
            }
            assertEquals(a.events, b.events, t.id());
        }
        Shell c = Shell.build(cue(ShellType.PEONY, 6), SITE, 778, 1, 0);
        Shell d = Shell.build(cue(ShellType.PEONY, 6), SITE, 777, 1, 0);
        assertFalse(java.util.Arrays.equals(c.starPos(3, 0.8), d.starPos(3, 0.8)), "시드가 다르면 다른 모양");
    }

    @Test
    void everyTypeBuildsAndDrawsWithoutNaN() {
        for (ShellType t : ShellType.values()) {
            Cue q = cue(t, 6);
            q.crackle = t == ShellType.PEONY;
            q.strobe = t == ShellType.CHRYSANTHEMUM;
            q.whistle = true;
            Shell s = Shell.build(q, SITE, 99, 1.5, 0.3);
            Recorder r = new Recorder();
            int drawn = 0;
            for (double t1 = s.tLaunch - 0.5; t1 < s.tEnd + 1; t1 += 0.1) {
                boolean lift = s.lifting(t1);
                r.cx = lift ? s.liftX : s.cx;
                r.cy = lift ? s.liftY : s.cy;
                r.cz = lift ? s.liftZ : s.cz;
                r.R = lift ? s.liftR : s.boundR;
                int before = r.glows + r.streaks;
                s.collect(t1, r, FwLod.full());
                s.collectLight(t1, r);
                s.collectSmoke(t1, r, FwLod.full());
                drawn += (r.glows + r.streaks) - before;
            }
            assertTrue(r.bad.isEmpty(), t.id() + " NaN: " + r.bad.subList(0, Math.min(5, r.bad.size())));
            assertTrue(drawn > 0, t.id() + " 아무것도 안 그림");
            assertTrue(r.lights > 0, t.id() + " 빛이 없음");
            assertTrue(r.smokes > 0, t.id() + " 연기가 없음");
            // 경계 구 안에 그린다 (시야 컬링이 보이는 것을 잘라 먹지 않도록)
            assertTrue(r.worst <= 2, t.id() + " 경계 밖으로 " + r.worst + "블록");
        }
    }

    @Test
    void temperatureAndLingeringSmokeStayFinite() {
        FwLod lod = FwLod.full();
        lod.temperature = true;
        lod.smokeFade = 0.9f;
        lod.smokeGrow = 1.15f;
        for (ShellType t : ShellType.values()) {
            Cue q = cue(t, 6);
            q.crackle = t == ShellType.PEONY;
            Shell s = Shell.build(q, SITE, 7, 1.5, 0.3);
            Recorder r = new Recorder();
            for (double t1 = s.tLaunch; t1 < s.tEnd + 1; t1 += 0.1) {
                s.collect(t1, r, lod);
                s.collectSmoke(t1, r, lod);
            }
            assertTrue(r.bad.isEmpty(), t.id() + " NaN: " + r.bad.subList(0, Math.min(5, r.bad.size())));
        }
    }

    /** 색 온도: 켜지는 순간은 흰빛(초록·파랑이 높다), 다 탈 무렵엔 주황·빨간 불씨(초록·파랑이 낮다). */
    @Test
    void starsBurnWhiteHotThenCoolToEmbers() {
        Cue q = cue(ShellType.PEONY, 6);
        q.color = new float[]{0.2f, 0.4f, 1f};
        Shell s = Shell.build(q, SITE, 11, 0, 0);
        FwLod lod = FwLod.full();
        lod.temperature = true;
        float[] early = meanColor(s, s.tBreak + 0.02, lod);
        float[] mid = meanColor(s, s.tBreak + q.burnSeconds() * 0.4, lod);
        float[] late = meanColor(s, s.tBreak + q.burnSeconds() * 0.95, lod);
        assertTrue(early[0] > mid[0] + 0.3f, "켜지는 순간 흰빛이 아님: " + java.util.Arrays.toString(early) + " / " + java.util.Arrays.toString(mid));
        assertTrue(late[0] > late[2], "다 탈 무렵 불씨색이 아님: " + java.util.Arrays.toString(late));
        // 끄면 예전처럼 한 색
        FwLod plain = FwLod.full();
        float[] flat = meanColor(s, s.tBreak + 0.02, plain);
        assertEquals(0.2f, flat[0], 0.05f);
    }

    /** 시각 t 의 별 머리(가장 큰 둥근 빛들) 색 평균. */
    private static float[] meanColor(Shell s, double t, FwLod lod) {
        float[] sum = new float[4];
        s.collect(t, new FwSink() {
            @Override
            public void glow(double x, double y, double z, float r, float g, float b, float intensity, float size) {
                if (size < 0.5f) return;
                sum[0] += r;
                sum[1] += g;
                sum[2] += b;
                sum[3]++;
            }

            @Override
            public void streak(double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float b, float i0, float i1, float width) {}

            @Override
            public void light(double x, double y, double z, float r, float g, float b, float intensity, float radius) {}

            @Override
            public void smoke(double x, double y, double z, float radius, float alpha, float shade, int seed) {}
        }, lod);
        float n = Math.max(1, sum[3]);
        return new float[]{sum[0] / n, sum[1] / n, sum[2] / n};
    }

    @Test
    void burstRadiusIsAboutTheSize() {
        for (ShellType t : new ShellType[]{ShellType.PEONY, ShellType.CHRYSANTHEMUM, ShellType.WILLOW, ShellType.RING}) {
            Shell s = Shell.build(cue(t, 6), SITE, 5, 0, 0);
            double e = 3 * s.groups.get(0).tau;
            double bx = 0, by = 0, bz = 0;
            for (int i = 0; i < s.starCount(); i++) {
                double[] p = s.starPos(i, e);
                bx += p[0];
                by += p[1];
                bz += p[2];
            }
            bx /= s.starCount();
            by /= s.starCount();
            bz /= s.starCount();
            // 모두 같이 처지고 바람에 흐르므로 무게중심에서 잰다
            double far = 0;
            for (int i = 0; i < s.starCount(); i++) {
                double[] p = s.starPos(i, e);
                far = Math.max(far, Math.sqrt((p[0] - bx) * (p[0] - bx) + (p[1] - by) * (p[1] - by) + (p[2] - bz) * (p[2] - bz)));
            }
            double want = t.size;
            assertTrue(far > want * 0.6 && far < want * 1.8, t.id() + " 반지름 " + far + " (기대 " + want + ")");
        }
    }

    @Test
    void eventsAreOrderedAndBurstFollowsLift() {
        for (ShellType t : ShellType.values()) {
            Cue q = cue(t, 6);
            q.whistle = !t.ground;
            Shell s = Shell.build(q, SITE, 3, 0, 0);
            assertFalse(s.events.isEmpty(), t.id());
            for (int i = 1; i < s.events.size(); i++) {
                assertTrue(s.events.get(i).time() >= s.events.get(i - 1).time(), t.id() + " 사건 순서");
            }
            if (!t.ground) {
                assertEquals(FwEvent.Kind.LIFT, s.events.get(0).kind(), t.id());
                assertEquals(s.tLaunch, s.events.get(0).time(), 1e-9);
                boolean burst = s.events.stream().anyMatch(e -> (e.kind() == FwEvent.Kind.BURST || e.kind() == FwEvent.Kind.SALUTE) && Math.abs(e.time() - 6) < 1e-9);
                assertTrue(burst, t.id() + " 터지는 소리가 터지는 시각에 없음");
            }
        }
    }

    @Test
    void lodDropsStarsButKeepsShape() {
        Shell s = Shell.build(cue(ShellType.PEONY, 2), SITE, 1, 0, 0);
        Recorder full = new Recorder(), low = new Recorder();
        s.collect(2.5, full, FwLod.full());
        FwLod l = FwLod.full();
        l.detail = 0.3f;
        s.collect(2.5, low, l);
        assertTrue(low.glows < full.glows * 0.6, "세밀도를 낮추면 별이 준다: " + low.glows + " / " + full.glows);
        assertTrue(low.glows > full.glows * 0.15, "그래도 모양은 남는다");
    }

    @Test
    void scriptParsesRepeatAndMirror() throws Exception {
        ShowScript s = ShowScript.parse("""
                {"name":"t","wind":[2,1],"cues":[
                  {"t":3,"type":"peony","x":10,"color":"red"},
                  {"t":1,"type":"willow","repeat":{"count":3,"dt":0.5,"dx":20,"mirror":true,"colors":["gold","silver"]}}
                ]}""");
        assertEquals("t", s.name);
        assertEquals(2, s.windX, 1e-9);
        // willow 0 (x=0, 거울 없음) + 1, 2 (거울 포함) = 5, + peony 1
        assertEquals(6, s.cues.size());
        for (int i = 1; i < s.cues.size(); i++) {
            assertTrue(s.cues.get(i).launchTime() >= s.cues.get(i - 1).launchTime(), "발사 순서로 정렬");
            assertEquals(i, s.cues.get(i).index);
        }
        long mirrored = s.cues.stream().filter(c -> c.type == ShellType.WILLOW && c.x < 0).count();
        assertEquals(2, mirrored);
        assertTrue(s.visualEnd() > 3);
        assertEquals(s.visualEnd() + ShowScript.SMOKE_TAIL, s.end(), 1e-9);
    }

    @Test
    void scriptErrorsAreReported() {
        String[] bad = {
                "not json",
                "{\"cues\": 3}",
                "{\"cues\":[{\"type\":\"peony\"}]}",
                "{\"cues\":[{\"t\":1,\"type\":\"banana\"}]}",
                "{\"cues\":[{\"t\":1,\"color\":\"notacolor\"}]}",
                "{\"cues\":[{\"t\":1,\"count\":9999}]}",
                // 한글 글자는 서버가 dots 로 구워 보내므로 오류가 아니다. 깨진 dots 는 오류
                "{\"cues\":[{\"t\":1,\"type\":\"shape\",\"dots\":\"!!!\"}]}",
        };
        for (String b : bad) {
            ShowScript.ScriptException e = assertThrows(ShowScript.ScriptException.class, () -> ShowScript.parse(b), b);
            assertFalse(e.getMessage().isBlank());
        }
    }

    @Test
    void builtInScriptsAreValid() throws Exception {
        for (String json : new String[]{FireworksCatalog.catalog(), FireworksCatalog.stress(), FireworksCatalog.example()}) {
            ShowScript s = ShowScript.parse(json);
            assertFalse(s.cues.isEmpty());
            for (Cue c : s.cues) {
                Shell sh = Shell.build(c, SITE, 11, s.windX, s.windZ);
                assertTrue(Double.isFinite(sh.boundR) && sh.boundR > 0, s.name + " #" + c.index);
            }
        }
    }

    @Test
    void colorsAndFont() {
        assertArrayEquals(new float[]{1f, 0f, 0f}, FwColor.parse("#ff0000"), 1e-6f);
        float[] dim = FwColor.parse("#400000");
        assertEquals(1f, dim[0], 1e-6, "가장 밝은 채널을 1로 맞춘다");
        assertNotNull(FwColor.parse("gold"));
        assertNull(FwColor.parse("nope"));
        assertTrue(FwFont.points("2027").size() > 30);
        assertTrue(FwFont.supports('7'));
        assertFalse(FwFont.supports('가'));
        assertNotNull(ShellType.byId("peony"));
    }
}
