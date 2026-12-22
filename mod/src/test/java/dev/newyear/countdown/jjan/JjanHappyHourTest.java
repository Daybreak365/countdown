package dev.newyear.countdown.jjan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.newyear.countdown.jjan.JjanHappyHour.Clock;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class JjanHappyHourTest {
    private static final long MIN = 60_000;

    /** 명령 권한이 게임 레지스트리를 쓴다. 다른 시험이 먼저 켜 두기를 기대하지 않는다. */
    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void opensForFiveMinutesAndEndsByItself() {
        Clock c = new Clock();
        assertFalse(c.honored(0), "처음에는 닫혀 있다");
        assertEquals(0, c.left(0));
        assertFalse(c.expired(500 * MIN), "열지 않으면 아무 일도 없다");
        c.start(1000, JjanHappyHour.MINUTES);
        assertEquals(5 * MIN, c.left(1000));
        assertTrue(c.honored(1000 + 5 * MIN - 1));
        assertFalse(c.expired(5 * MIN));
        assertTrue(c.expired(1000 + 5 * MIN));
        assertFalse(c.expired(2000 + 5 * MIN), "끝났다는 알림은 한 번");
        // 끝나기 직전에 누른 주문은 조금 늦게 닿아도 공짜. 화면에 보이는 남은 시간은 바로 0
        assertEquals(0, c.left(1000 + 5 * MIN));
        assertTrue(c.honored(1000 + 5 * MIN + JjanHappyHour.GRACE_MS - 1));
        assertFalse(c.honored(1000 + 5 * MIN + JjanHappyHour.GRACE_MS));
    }

    @Test
    void stopEndsItNowAndLengthStaysInRange() {
        Clock c = new Clock();
        assertFalse(c.stop(0), "닫혀 있으면 끝낼 것이 없다");
        c.start(0, 30);
        assertTrue(c.stop(MIN));
        assertEquals(0, c.left(MIN));
        assertFalse(c.honored(MIN + JjanHappyHour.GRACE_MS));
        assertFalse(c.expired(31 * MIN));
        c.start(0, 9999);
        assertEquals(JjanHappyHour.MAX_MINUTES * MIN, c.left(0));
        c.start(0, -3);
        assertEquals(MIN, c.left(0));
    }

    @Test
    void onlyAdminsSeeAndRunTheCommand() {
        var d = new CommandDispatcher<CommandSourceStack>();
        JjanCommands.commands(d);
        var jjan = d.getRoot().getChild("jjan");
        for (var set : java.util.List.of(LevelBasedPermissionSet.ALL, LevelBasedPermissionSet.MODERATOR, LevelBasedPermissionSet.GAMEMASTER)) {
            assertFalse(jjan.getChild("happy").canUse(source(set)), "ESC 메뉴의 관리자 도구도 이 명령이 보일 때만 나온다");
            assertTrue(d.parse("jjan happy start 5", source(set)).getReader().canRead(), "못 쓰는 명령");
            assertTrue(jjan.getChild("sip").canUse(source(set)));
        }
        for (var set : java.util.List.of(LevelBasedPermissionSet.ADMIN, LevelBasedPermissionSet.OWNER)) {
            assertTrue(jjan.getChild("happy").canUse(source(set)));
            for (String c : new String[]{"start", "start 5", "start 60", "stop", "status"}) {
                var parsed = d.parse("jjan happy " + c, source(set));
                assertTrue(!parsed.getReader().canRead() && parsed.getExceptions().isEmpty(), c);
            }
            assertTrue(d.parse("jjan happy start 61", source(set)).getReader().canRead(), "한 시간까지");
        }
    }

    private static CommandSourceStack source(PermissionSet permissions) {
        return new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, permissions, Component.literal("test"), null);
    }
}
