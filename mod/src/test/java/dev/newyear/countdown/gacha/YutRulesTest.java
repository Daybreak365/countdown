package dev.newyear.countdown.gacha;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

import static dev.newyear.countdown.gacha.YutRules.*;
import static org.junit.jupiter.api.Assertions.*;

/** 윷놀이 길·옮기기와, 판을 누르면 무엇을 하는지(서버 실행과 클라이언트 안내가 같이 쓰는 판정). */
class YutRulesTest {
    private static final int RED = 0, BLUE = 1;

    private static int[] home() {
        int[] p = new int[8];
        Arrays.fill(p, HOME);
        return p;
    }

    private static List<Integer> moves(Integer... v) {
        return new ArrayList<>(List.of(v));
    }

    private static Pick at(int[] pieces, List<Integer> pending, int selected, int turn, boolean canThrow, double lx, double lz) {
        return pick(pieces, pending, selected, turn, canThrow, -1, false, false, lx, lz);
    }

    /** point 에서 앞쪽(+z)으로 dz 만큼 빗겨 누르기. */
    private static Pick atPoint(int[] pieces, List<Integer> pending, int selected, int turn, boolean canThrow, int point, double dz) {
        return at(pieces, pending, selected, turn, canThrow, POINTS[point][0], POINTS[point][1] + dz);
    }

    @Test
    void pathsFollowTheBoardAndTakeShortcutsFromCorners() {
        assertEquals(20, pathFrom(HOME).size());
        assertEquals(5, destination(HOME, 5));
        assertEquals(22, destination(5, 1));      // 첫 모서리에서 방 쪽으로
        assertEquals(28, destination(5, 3));
        assertEquals(28, destination(10, 3));
        assertEquals(21, destination(28, 1));     // 방에서는 참먹이 쪽 지름길
        assertEquals(0, destination(19, 1));
        assertEquals(FIN, destination(19, 2));
        assertEquals(FIN, destination(0, 1));     // 참먹이에 선 말은 다음 이동에 골인
        assertEquals(15, destination(27, 2));
    }

    @Test
    void freshBoardThrowsWhereverYouClick() {
        int[] p = home();
        assertEquals(THROW, at(p, moves(), SEL_NONE, RED, true, 0.5, 0.4).kind());
        assertEquals(THROW, at(p, moves(), SEL_NONE, RED, true, 0.05, 0.3).kind());      // 대기 자리도
        assertEquals(THROW, at(p, moves(), SEL_NONE, RED, true, 0.5, 0.9).kind());       // 붉은 양털
        assertEquals(RESET, pick(p, moves(), SEL_NONE, RED, true, -1, false, true, 0.5, 0.9).kind());
        assertEquals(BUSY, pick(p, moves(), SEL_NONE, RED, false, -1, true, false, 0.5, 0.4).kind());
        assertEquals(MOVE_FIRST, at(p, moves(3), SEL_NONE, RED, false, 0.5, 0.9).kind());
    }

    @Test
    void finishedGameStartsOverOnlyFromTheWool() {
        int[] p = home();
        assertEquals(NEW_GAME, pick(p, moves(), SEL_NONE, RED, false, RED, false, false, 0.5, 0.9).kind());
        assertEquals(OVER, pick(p, moves(), SEL_NONE, RED, false, RED, false, false, 0.5, 0.4).kind());
    }

    @Test
    void obviousMovesAreForced() {
        int[] p = home();
        // 처음: 대기 말뿐이고 결과 하나 → 새 말이 그 칸으로
        assertArrayEquals(new int[]{SEL_HOME, 3}, forced(p, moves(3), RED, false, -1));
        // 결과가 둘이면 새 말을 미리 골라 갈 칸만 보여 준다
        assertArrayEquals(new int[]{SEL_HOME, 0}, forced(p, moves(4, 1), RED, false, -1));
        // 아직 더 던질 수 있으면(윷·모) 기다린다
        assertNull(forced(p, moves(4), RED, true, -1));
        // 고를 것이 둘(판 위 말 + 대기 말)이면 사람이 고른다
        p[0] = 3;
        assertNull(forced(p, moves(2), RED, false, -1));
        // 남은 말이 하나뿐(나머지 골인)이면 그 말
        int[] q = home();
        q[0] = q[1] = q[2] = DONE;
        q[3] = 7;
        assertArrayEquals(new int[]{3, 2}, forced(q, moves(2), RED, false, -1));
        // 업힌 말 둘은 하나로 친다
        int[] s = home();
        s[0] = s[1] = 6;
        s[2] = s[3] = DONE;
        assertArrayEquals(new int[]{1, 1}, forced(s, moves(1), RED, false, -1));
    }

    @Test
    void finishingUsesTheSmallestResultAndShowsOneTarget() {
        List<int[]> t = targets(19, moves(3, 2, 5));
        assertEquals(1, t.size());
        assertEquals(FIN, t.get(0)[0]);
        assertEquals(2, t.get(0)[1]);
        List<int[]> u = targets(17, moves(1, 4));
        assertEquals(2, u.size());
        assertEquals(18, u.get(0)[0]);
        assertEquals(FIN, u.get(1)[0]);
    }

    @Test
    void clickingNearAPieceOrTargetPicksIt() {
        int[] p = home();
        p[0] = 3;
        // 내 말 근처(조금 빗겨도)를 누르면 그 말
        Pick k = atPoint(p, moves(2, 1), SEL_NONE, RED, false, 3, 0.05);
        assertEquals(PIECE, k.kind());
        assertEquals(0, k.value());
        assertEquals(0, k.steps());                          // 갈 칸이 둘이라 바로 옮기지 않는다
        // 갈 칸이 하나면 누르면 바로 옮겨지는 칸 수를 알려 준다
        assertEquals(2, atPoint(p, moves(2), SEL_NONE, RED, false, 3, 0).steps());
        // 상대 말·빈 점은 후보가 아니다
        assertEquals(NONE, atPoint(p, moves(2), SEL_NONE, BLUE, false, 3, 0).kind());
        assertEquals(NONE, atPoint(p, moves(2), SEL_NONE, RED, false, 12, 0).kind());
        // 고른 말의 갈 칸
        Pick m = atPoint(p, moves(2, 1), 0, RED, false, 5, 0.04);
        assertEquals(MOVE, m.kind());
        assertEquals(5, m.value());
        assertEquals(2, m.steps());
        // 고른 말을 다시 누르면 취소, 웅크리고 누르면 취소
        assertEquals(CANCEL, atPoint(p, moves(2, 1), 0, RED, false, 3, 0).kind());
        assertEquals(CANCEL, pick(p, moves(2, 1), 0, RED, false, -1, false, true, 0.5, 0.4).kind());
    }

    @Test
    void landingOnYourOwnPieceStacksInsteadOfReselecting() {
        int[] p = home();
        p[0] = 3;
        p[1] = 5;
        Pick k = atPoint(p, moves(2, 1), 0, RED, false, 5, 0);
        assertEquals(MOVE, k.kind());
        assertEquals(5, k.value());
    }

    @Test
    void sideSlotsPickNewPiecesAndFinish() {
        int[] p = home();
        p[0] = 19;
        double left = SIDE_X_RED, right = SIDE_X_BLUE;
        assertEquals(OTHER_SIDE, at(p, moves(2), SEL_NONE, RED, false, right, 0.3).kind());
        Pick h = at(p, moves(2), SEL_NONE, RED, false, left, 0.2);
        assertEquals(HOME_PICK, h.kind());
        assertEquals(2, h.steps());
        // 고른 말이 골인할 수 있으면 대기 자리 아래쪽(골인 표시)이 골인
        Pick f = at(p, moves(2, 1), 0, RED, false, left, FIN_Z);
        assertEquals(MOVE, f.kind());
        assertEquals(FIN, f.value());
        assertEquals(2, f.steps());
        // 위쪽은 여전히 새 말
        assertEquals(HOME_PICK, at(p, moves(2, 1), 0, RED, false, left, 0.2).kind());
        // 대기 말이 없으면 옆 자리 어디든 골인
        int[] q = home();
        q[0] = 19;
        q[1] = q[2] = q[3] = DONE;
        assertEquals(FIN, at(q, moves(2, 1), 0, RED, false, left, 0.2).value());
        // 새 말을 고른 채 대기 자리를 다시 누르면 취소
        assertEquals(CANCEL, at(p, moves(2, 1), SEL_HOME, RED, false, left, 0.2).kind());
    }

    @Test
    void movesCaptureAndCarryStacks() {
        int[] p = home();
        p[0] = 3;                                            // 빨강
        Moved mv = applyMove(p, BLUE, SEL_HOME, 3);
        assertTrue(mv.captured());
        assertEquals(HOME, p[0]);
        assertEquals(3, p[4]);

        int[] q = home();
        q[0] = q[1] = 5;
        Moved st = applyMove(q, RED, 1, 3);
        assertEquals(2, st.count());
        assertEquals(28, q[0]);
        assertEquals(28, q[1]);

        int[] r = home();
        r[2] = 0;
        assertEquals(FIN, applyMove(r, RED, 2, 1).to());
        assertEquals(DONE, r[2]);
    }
}
