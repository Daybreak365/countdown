package dev.newyear.countdown.client;

import dev.newyear.countdown.jjan.JjanTables;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 짠 시점 구도: 내 잔이 아래 버튼 줄에 가리지 않고, 탁자 건너편도 화면에 들어온다. */
class JjanCameraTest {
    private static final double[] ASPECTS = {1.0, 4 / 3.0, 16 / 10.0, 16 / 9.0, 21 / 9.0};

    @Test
    void myGlassIsAboveButtonRow() {
        for (JjanTables.Def d : JjanTables.ALL) {
            for (double aspect : ASPECTS) {
                for (JjanTables.Seat s : d.seats) {
                    double[] g = JjanCamera.goal(d, s.index(), aspect);
                    double y = JjanCamera.screenY(g, s.homeX(), d.top, s.homeZ());
                    String at = d.id + " #" + s.index() + " aspect " + String.format("%.2f", aspect);
                    assertTrue(y <= JjanCamera.GLASS_MAX_Y + 1e-9, at + ": 잔이 화면 " + y + " (버튼 줄에 가린다)");
                    assertTrue(y > 0.5, at + ": 잔이 화면 아래쪽에 온다 " + y);
                }
            }
        }
    }

    @Test
    void ushapeStillSeesEveryGlass() {
        JjanTables.Def d = JjanTables.byId("ushape");
        for (double aspect : ASPECTS) {
            for (JjanTables.Seat s : d.seats) {
                double[] g = JjanCamera.goal(d, s.index(), aspect);
                for (JjanTables.Seat o : d.seats) {
                    double y = JjanCamera.screenY(g, o.homeX(), d.top, o.homeZ());
                    assertTrue(y > 0.02, "ushape #" + s.index() + " 에서 #" + o.index() + " 잔이 화면 위로 벗어난다: " + y);
                }
            }
        }
    }
}
