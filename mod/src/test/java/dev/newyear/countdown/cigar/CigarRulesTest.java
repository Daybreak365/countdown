package dev.newyear.countdown.cigar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.newyear.countdown.jjan.JjanTables;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CigarRulesTest {
    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void vitolasAreDistinctAndWellFormed() {
        Set<String> ids = new HashSet<>();
        Set<String> looks = new HashSet<>();
        assertEquals(8, Vitola.values().length);
        for (Vitola v : Vitola.values()) {
            assertTrue(ids.add(v.id));
            assertTrue(looks.add(v.length + "/" + v.diameter + "/" + v.wrapper));
            assertTrue(v.cut() < v.bandAt() - Vitola.BAND / 2, v + ": 자르는 자리가 밴드에 닿는다");
            assertTrue(v.stub() < v.length / 2);
            for (float s = 1; s < v.length; s++) assertTrue(v.radius(s) > 0 && v.radius(s) <= v.diameter / 2 + 1e-3, v + " " + s);
        }
    }

    @Test
    void dataSurvivesSavingAndSending() {
        CigarData d = new CigarData(5, 0x123456789ABCDEFL, 33.5f, 12.25f, true, true);
        JsonElement j = CigarData.CODEC.encodeStart(JsonOps.INSTANCE, d).getOrThrow();
        assertEquals(d, CigarData.CODEC.parse(JsonOps.INSTANCE, j).getOrThrow());
        assertEquals(CigarData.FRESH, CigarData.CODEC.parse(JsonOps.INSTANCE, new com.google.gson.JsonObject()).getOrThrow());
        ByteBuf b = Unpooled.buffer();
        CigarData.LIST_STREAM.encode(b, List.of(d, CigarData.FRESH));
        assertEquals(List.of(d, CigarData.FRESH), CigarData.LIST_STREAM.decode(b));
        assertEquals(0, b.readableBytes());
        assertTrue(new CigarData(0, 1, 500, 0, true, false).spent());
        assertFalse(CigarData.FRESH.spent());
    }

    /** 배속 1 이면 로부스토 한 개비가 30~60분 간다 (30초에 한 번, 2.5초씩 빤다). */
    @Test
    void robustoLastsAboutFortyMinutesInRealTime() {
        Vitola v = Vitola.ROBUSTO;
        float per = CigarSession.rate(v, true) / CigarConfig.speed() * 2.5f + CigarSession.rate(v, false) / CigarConfig.speed() * 27.5f;
        float minutes = (v.length - v.stub()) / per * 0.5f;
        assertTrue(minutes > 20 && minutes < 60, "분: " + minutes);
        assertTrue(CigarSession.rate(v, true) > 5 * CigarSession.rate(v, false));
    }

    @Test
    void ashHoldsWhenStillAndFallsWhenShaken() {
        SplittableRandom r = new SplittableRandom(7);
        int still = 0, shaken = 0, stub = 0;
        for (int i = 0; i < 20_000; i++) {
            if (CigarSession.snap((float) r.nextDouble(), 14, 1.1f, 0)) still++;
            if (CigarSession.snap((float) r.nextDouble(), 14, 1.1f, 1.2f)) shaken++;
            if (CigarSession.snap((float) r.nextDouble(), 3, 1.1f, 2)) stub++;
        }
        assertTrue(still < 8, "가만히 있어도 떨어진다 " + still);
        assertTrue(shaken > 100, "흔들어도 안 떨어진다 " + shaken);
        assertEquals(0, stub);
    }

    /** 짠 테이블 위의 재떨이는 어느 칸에 놓아도 잔 자리와 겹치지 않는다. */
    @Test
    void traysOnJjanTablesKeepClearOfGlasses() {
        for (JjanTables.Def d : JjanTables.ALL) for (JjanTables.Seat s : d.seats) {
            double x = Math.round(s.homeX()), z = Math.round(s.homeZ());
            double[] at = CigarBlock.clear(d, x, z);
            assertTrue(Math.abs(at[0]) <= 0.45 && Math.abs(at[1]) <= 0.45);
            double near = 9;
            for (JjanTables.Seat o : d.seats) near = Math.min(near, Math.hypot(x + at[0] - o.homeX(), z + at[1] - o.homeZ()));
            assertTrue(near > 0.2, d.id + " #" + s.index() + " " + near);
        }
    }

    @Test
    void actsHappenInsideTheirOwnLength() {
        assertTrue(Act.TAKE_OUT < Act.TAKE.len && Act.CUT_AT < Act.CUT.len && Act.FLAME_OFF < Act.LIGHT.len);
        assertTrue(Act.FLAME_ON < Act.FLAME_AT_FOOT && Act.FLAME_AT_FOOT < Act.FLAME_OFF);
        assertTrue(Act.TAP_HIT < Act.TAP.len && Act.TRAY_HIT < Act.TAP_TRAY.len && Act.BAND_OFF < Act.BAND.len);
        assertTrue(Act.SET_DOWN < Act.TO_TRAY.len && Act.PICK < Act.FROM_TRAY.len && Act.STUB_AT < Act.STUB.len && Act.THROW_AT < Act.THROW.len);
        assertEquals(Act.NONE, Act.of(-3));
    }
}
