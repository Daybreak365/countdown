package dev.newyear.countdown.client;

import dev.newyear.countdown.jjan.JjanTableEntity;
import dev.newyear.countdown.jjan.JjanTables;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 짠 시점의 내 몸: 카메라가 눈에서 떨어져 있어 보이고, 탁자에 따라 내 잔을 가리면 반투명해진다. */
class JjanSelfTest {
    private static final double EYE = 1.62, ASPECT = 16 / 9.0, GLASS_H = 0.5;

    private static Vec3 eye(JjanTables.Seat s) {
        return new Vec3(s.chairX(), s.seatTop() + 0.01 - JjanTableEntity.SIT_DROP + EYE, s.chairZ());
    }

    /** 이 자리의 짠 카메라에서 내 잔(받침 자리, 높이 GLASS_H)을 내 몸이 가리는지. */
    private static boolean coversMyGlass(JjanTables.Def d, JjanTables.Seat s) {
        double[] g = JjanCamera.goal(d, s.index(), ASPECT);
        Vec3 cam = new Vec3(g[0], g[1], g[2]);
        for (double k : new double[]{0.4, 0.75, 1.0}) {   // 밑동이 조금 가리는 건 괜찮다: 잔의 위쪽을 본다
            if (JjanSelf.blocks(eye(s), EYE, cam, new Vec3(s.homeX(), d.top + GLASS_H * k, s.homeZ()))) return true;
        }
        return false;
    }

    @Test
    void cameraIsFarEnoughFromMyHeadToShowMe() {
        for (JjanTables.Def d : JjanTables.ALL) {
            for (JjanTables.Seat s : d.seats) {
                double[] g = JjanCamera.goal(d, s.index(), ASPECT);
                double dist = eye(s).distanceTo(new Vec3(g[0], g[1], g[2]));
                assertTrue(dist > 1.4, d.id + " #" + s.index() + ": 카메라가 내 눈에서 " + dist);
            }
        }
    }

    @Test
    void myBodyCoversMyGlassOnlyWhereTheCameraIsLow() {
        for (String id : new String[]{"bar", "square"}) {
            JjanTables.Def d = JjanTables.byId(id);
            for (JjanTables.Seat s : d.seats) assertTrue(coversMyGlass(d, s), id + " #" + s.index() + ": 머리가 잔을 가린다 → 반투명");
        }
        for (String id : new String[]{"round", "biground"}) {
            JjanTables.Def d = JjanTables.byId(id);
            for (JjanTables.Seat s : d.seats) assertFalse(coversMyGlass(d, s), id + " #" + s.index() + ": 잔이 머리 위로 보인다 → 그대로");
        }
    }

    @Test
    void lookingFromMyOwnEyesNeverCountsAsCovering() {
        JjanTables.Def d = JjanTables.byId("round");
        JjanTables.Seat s = d.seats.get(0);
        // 카메라가 머리 위 멀리 있으면 몸은 잔과 상관없다
        assertFalse(JjanSelf.blocks(eye(s), EYE, eye(s).add(0, 5, 0), new Vec3(s.homeX(), d.top, s.homeZ())));
        // 카메라와 잔 사이에 머리가 끼면 가린다
        Vec3 behind = eye(s).add(eye(s).subtract(new Vec3(s.homeX(), eye(s).y, s.homeZ())).normalize().scale(2));
        assertTrue(JjanSelf.blocks(eye(s), EYE, behind, new Vec3(s.homeX(), eye(s).y, s.homeZ())));
    }
}
