package dev.newyear.countdown.gacha;

import java.util.ArrayList;
import java.util.List;

/**
 * 윷놀이 규칙과 "지금 판의 여기를 누르면 무슨 일이 일어나는지" 판정. 게임 클래스에 기대지 않아 단위 시험으로 확인한다.
 * 서버(YutBoardBlockEntity.interact)와 클라이언트(YutClient 안내 · YutBoardRenderer 강조)가 같은 판정을 쓴다.
 *
 * <p>점 번호: 0~19 바깥 둘레(0 = 출발/도착 모서리, 5·10·15 모서리), 20·21 = 0번에서 방 쪽, 22·23 = 5번에서 방 쪽,
 * 24·25 = 10번에서 방 쪽, 26·27 = 15번에서 방 쪽, 28 = 방(가운데).
 * 판 좌표: 3x3 판 전체를 0~1 (x 오른쪽, z 앞쪽 = 던지는 자리 쪽).
 *
 * <p>말 8개: 빨강 0~3, 파랑 4~7. 위치는 점 번호, HOME(대기), DONE(골인).
 */
public final class YutRules {
    public static final int HOME = -1, DONE = -2, FIN = -2;
    /** 선택: 말 번호 0~7, 또는 SEL_HOME(대기 중인 새 말). */
    public static final int SEL_NONE = -1, SEL_HOME = 8;

    /** 이 값보다 앞(+z)이면 던지는 자리(붉은 양털). */
    public static final double THROW_Z = 34.0 / 48.0;
    /** 판 양옆의 대기 자리: 왼쪽 빨강, 오른쪽 파랑. */
    public static final double SIDE_L = 8.0 / 48.0, SIDE_R = 40.0 / 48.0;
    /** 대기 자리 말의 x(빨강·파랑), 첫 말의 z, 말 사이 간격, 골인한 말 더미의 첫 z, 골인 표시의 z. */
    public static final float SIDE_X_RED = 0.085f, SIDE_X_BLUE = 0.915f, HOME_Z = 0.10f, HOME_GAP = 0.115f, DONE_Z = 0.54f, FIN_Z = 0.62f;
    /** 누른 곳에서 이만큼(판 좌표) 안의 후보(내 말·갈 칸)를 누른 것으로 본다. 점 사이가 0.125 라 넉넉하게. */
    public static final double REACH = 0.09;

    /** 29점의 좌표 {lx, lz}. tools/modelgen/yut_board.py 의 points() 와 같은 공식. */
    public static final float[][] POINTS = buildPoints();

    private static final String[] NAMES = {"", "do", "gae", "geol", "yut", "mo"};

    private YutRules() {}

    private static float[][] buildPoints() {
        float x0 = 9f / 48, x1 = 39f / 48, z0 = 3f / 48, z1 = 33f / 48;
        float[][] corners = {{x1, z1}, {x1, z0}, {x0, z0}, {x0, z1}};
        List<float[]> l = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            float[] a = corners[i], b = corners[(i + 1) % 4];
            for (int k = 0; k < 5; k++) {
                float t = k / 5f;
                l.add(new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
            }
        }
        float cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
        for (float[] c : corners) {
            for (float f : new float[]{1f / 3f, 2f / 3f}) l.add(new float[]{c[0] + (cx - c[0]) * f, c[1] + (cz - c[1]) * f});
        }
        l.add(new float[]{cx, cz});
        return l.toArray(new float[0][]);
    }

    /** 칸 수(1 도 ~ 5 모)의 이름 번역 키. */
    public static String nameKey(int steps) {
        return "yut.newyearcountdown.name." + NAMES[Math.max(1, Math.min(steps, 5))];
    }

    public static float sideX(int team) {
        return team == 0 ? SIDE_X_RED : SIDE_X_BLUE;
    }

    // ------------------------------------------------------------------ 길

    /** 갈림길(첫·둘째 모서리와 방)에 멈춘 말이 고르는 길: 지름길로 꺾기, 또는 돌아가기. 다른 점에서는 길이 하나라 늘 WAY_SHORT. */
    public static final int WAY_SHORT = 0, WAY_LONG = 1;

    private static final int[] ROUTE_A = {5, 22, 23, 28, 27, 26, 15, 16, 17, 18, 19, 0};   // 첫 모서리에서 꺾기
    private static final int[] ROUTE_B = {10, 24, 25, 28, 21, 20, 0};                      // 둘째 모서리에서 꺾기
    private static final int[] ROUTE_C = {28, 21, 20, 0};                                  // 방에서 멈췄을 때

    /** 멈춘 말이 다음 길을 고를 수 있는 점인지 (마지막 모서리 15 는 길이 하나). */
    public static boolean branches(int pos) {
        return pos == 5 || pos == 10 || pos == 28;
    }

    /** pos 에서 way 길로 출발할 때 지나는 점들 (pos 제외, 마지막 다음은 골인). 모서리에서 돌아가면 바깥 둘레, 방에서 돌아가면 15번 모서리 쪽. */
    public static List<Integer> pathFrom(int pos, int way) {
        List<Integer> out = new ArrayList<>();
        int[] route = null;
        int at = -1;
        boolean around = way == WAY_LONG && branches(pos);
        if (around && pos == 28) { route = ROUTE_A; at = indexOf(ROUTE_A, 28); }
        else if (around) { /* 바깥 둘레: 아래의 1~19 */ }
        else if (pos == 28) { route = ROUTE_C; at = 0; }
        else if (pos == 5 || pos == 22 || pos == 23 || pos == 27 || pos == 26) { route = ROUTE_A; at = indexOf(ROUTE_A, pos); }
        else if (pos == 10 || pos == 24 || pos == 25 || pos == 21 || pos == 20) { route = ROUTE_B; at = indexOf(ROUTE_B, pos); }
        if (route != null) {
            for (int i = at + 1; i < route.length; i++) out.add(route[i]);
        } else if (pos == HOME) {
            for (int i = 1; i <= 19; i++) out.add(i);
            out.add(0);
        } else if (pos >= 1 && pos <= 19) {
            for (int i = pos + 1; i <= 19; i++) out.add(i);
            out.add(0);
        }
        // pos == 0 (한 바퀴 돌아 참먹이에 선 말): 다음 이동이면 바로 골인
        return out;
    }

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return -1;
    }

    /** pos 에서 way 길로 steps 칸 갔을 때의 점 (FIN = 골인). */
    public static int destination(int pos, int steps, int way) {
        List<Integer> path = pathFrom(pos, way);
        return steps <= path.size() ? path.get(steps - 1) : FIN;
    }

    // ------------------------------------------------------------------ 상태 읽기

    /** 선택(말 번호 또는 SEL_HOME)의 현재 위치. */
    public static int selectionPos(int[] pieces, int sel) {
        return sel == SEL_HOME ? HOME : (sel >= 0 && sel < pieces.length ? pieces[sel] : DONE);
    }

    /** 남은 이동 중 서로 다른 칸 수 (작은 것부터). */
    public static List<Integer> distinctMoves(List<Integer> pending) {
        List<Integer> d = new ArrayList<>();
        for (int v : pending) if (!d.contains(v)) d.add(v);
        d.sort(Integer::compare);
        return d;
    }

    public static int count(int[] pieces, int team, int where) {
        int n = 0;
        for (int i = team * 4; i < team * 4 + 4; i++) if (pieces[i] == where) n++;
        return n;
    }

    /** point 에 선 team 의 말 중 맨 위(번호가 가장 큰) 말, 없으면 -1. */
    public static int topPieceAt(int[] pieces, int point, int team) {
        for (int i = team * 4 + 3; i >= team * 4; i--) if (pieces[i] == point) return i;
        return -1;
    }

    /** 고를 수 있는 것: 대기 중인 새 말(SEL_HOME, 몇 개든 하나로 친다)과 판 위 점마다 맨 위 말. */
    public static List<Integer> options(int[] pieces, int team) {
        List<Integer> out = new ArrayList<>();
        if (count(pieces, team, HOME) > 0) out.add(SEL_HOME);
        for (int pt = 0; pt < POINTS.length; pt++) {
            int top = topPieceAt(pieces, pt, team);
            if (top >= 0) out.add(top);
        }
        return out;
    }

    /**
     * from 에서 남은 이동으로 갈 수 있는 칸 {도착 점, 칸 수, 길}. 갈림길에 선 말은 지름길과 돌아가는 길의 칸이 모두 나온다
     * (두 길의 도착 점은 겹치지 않는다). 골인은 하나로 모으고 가장 작은 칸 수를 쓴다 (큰 끗은 다른 말에 남겨 두는 편이 낫다).
     */
    public static List<int[]> targets(int from, List<Integer> pending) {
        List<int[]> out = new ArrayList<>();
        boolean fin = false;
        int ways = branches(from) ? 2 : 1;
        for (int s : distinctMoves(pending)) {
            for (int way = 0; way < ways; way++) {
                int to = destination(from, s, way);
                if (to == FIN) {
                    if (fin) continue;
                    fin = true;
                }
                out.add(new int[]{to, s, way});
            }
        }
        return out;
    }

    /**
     * 남은 이동을 써야 하고(더 던질 수 없고) 고를 것이 하나뿐이면 {선택, 칸 수}. 칸 수도 하나뿐이 아니면 칸 수는 0
     * (그 말을 미리 골라 갈 칸만 보여 준다). 갈림길에 선 말은 갈 칸이 늘 둘 이상이라 저절로 옮기지 않는다.
     * 할 일이 정해져 있지 않으면 null.
     */
    public static int[] forced(int[] pieces, List<Integer> pending, int turn, boolean canThrow, int winner) {
        if (winner >= 0 || canThrow || pending.isEmpty()) return null;
        List<Integer> opts = options(pieces, turn);
        if (opts.size() != 1) return null;
        List<int[]> t = targets(selectionPos(pieces, opts.get(0)), pending);
        return new int[]{opts.get(0), t.size() == 1 ? t.get(0)[1] : 0};
    }

    // ------------------------------------------------------------------ 옮기기

    /** 옮긴 결과: 출발 점, 도착 점(FIN 골인), 함께 간 말 수, 상대 말을 잡았는지. */
    public record Moved(int from, int to, int count, boolean captured) {}

    /** sel 의 말(새 말이면 하나, 판 위면 같은 점의 우리 말 전부 = 업은 말)을 way 길로 steps 만큼 옮긴다. 잡힌 상대 말은 대기로. */
    public static Moved applyMove(int[] pieces, int turn, int sel, int steps, int way) {
        int from = selectionPos(pieces, sel);
        int to = destination(from, steps, way);
        List<Integer> group = new ArrayList<>();
        if (sel == SEL_HOME) {
            for (int i = turn * 4; i < turn * 4 + 4; i++) if (pieces[i] == HOME) { group.add(i); break; }
        } else {
            for (int i = turn * 4; i < turn * 4 + 4; i++) if (pieces[i] == from) group.add(i);
        }
        boolean captured = false;
        if (to != FIN) {
            int other = 1 - turn;
            for (int i = other * 4; i < other * 4 + 4; i++) {
                if (pieces[i] == to) {
                    pieces[i] = HOME;
                    captured = true;
                }
            }
        }
        for (int i : group) pieces[i] = to;
        return new Moved(from, to, group.size(), captured);
    }

    // ------------------------------------------------------------------ 누르기 판정

    public static final int NONE = 0, THROW = 1, NEW_GAME = 2, RESET = 3, PIECE = 4, HOME_PICK = 5, MOVE = 6, CANCEL = 7,
            OTHER_SIDE = 8, BUSY = 9, MOVE_FIRST = 10, OVER = 11;

    /**
     * 누른 결과. value: PIECE·CANCEL 이면 말 번호(대기 자리면 -1), MOVE 면 도착 점(FIN 골인).
     * steps: MOVE 의 칸 수, PIECE·HOME_PICK 은 누르면 바로 옮겨지는 칸 수(갈 칸이 여럿이면 0).
     * way: MOVE 의 길(갈림길에서 WAY_SHORT·WAY_LONG, 그 밖에는 WAY_SHORT).
     * x, z: 강조할 자리(판 좌표, 없으면 NaN).
     */
    public record Pick(int kind, int value, int steps, int way, float x, float z) {
        Pick(int kind, int value, int steps, float x, float z) {
            this(kind, value, steps, WAY_SHORT, x, z);
        }

        static Pick of(int kind) {
            return new Pick(kind, -1, 0, Float.NaN, Float.NaN);
        }

        public boolean hasSpot() {
            return !Float.isNaN(x);
        }
    }

    /**
     * 판 기준 (lx, lz) 를 누르면 일어날 일. 차례인 편의 말과 고른 말이 갈 칸만 후보로 보고, REACH 안에서 가장 가까운 것을 고른다
     * (같은 점이면 갈 칸이 먼저: 내 말 위로 가서 업기).
     * <ul>
     *   <li>던지는 자리: 던지기 (웅크리면 새 판 요청, 끝난 판이면 새 판).</li>
     *   <li>던질 차례이고 남은 이동이 없으면 판 어디를 눌러도 던진다.</li>
     *   <li>차례인 편의 대기 자리: 새 말 고르기. 아래쪽(골인 표시)은 고른 말이 골인할 수 있을 때 골인.</li>
     *   <li>고른 말을 다시 누르거나 웅크리고 누르면 고르기 취소.</li>
     * </ul>
     */
    public static Pick pick(int[] pieces, List<Integer> pending, int selected, int turn, boolean canThrow, int winner,
                            boolean busy, boolean shift, double lx, double lz) {
        boolean wool = lz > THROW_Z;
        if (winner >= 0) return Pick.of(wool ? NEW_GAME : OVER);
        if (wool && shift) return Pick.of(RESET);
        if (busy) return Pick.of(BUSY);
        if (wool) return Pick.of(canThrow ? THROW : MOVE_FIRST);
        if (shift) return Pick.of(selected != SEL_NONE ? CANCEL : NONE);
        if (pending.isEmpty()) return Pick.of(canThrow ? THROW : NONE);

        int from = selected == SEL_NONE ? Integer.MIN_VALUE : selectionPos(pieces, selected);
        List<int[]> selTargets = selected == SEL_NONE ? List.of() : targets(from, pending);

        // 판 옆: 차례인 편의 대기 말(새 말)과 골인 자리
        if (lx < SIDE_L || lx > SIDE_R) {
            int side = lx < SIDE_L ? 0 : 1;
            if (side != turn) return Pick.of(OTHER_SIDE);
            float sx = sideX(turn);
            int finSteps = 0;
            for (int[] t : selTargets) if (t[0] == FIN) finSteps = t[1];
            boolean home = count(pieces, turn, HOME) > 0;
            if (finSteps > 0 && (lz >= 0.5 || !home)) return new Pick(MOVE, FIN, finSteps, sx, FIN_Z);
            if (home) {
                if (selected == SEL_HOME) return new Pick(CANCEL, -1, 0, sx, HOME_Z);
                return new Pick(HOME_PICK, -1, single(targets(HOME, pending)), sx, HOME_Z);
            }
            return Pick.of(NONE);
        }

        // 판 위: 고른 말의 갈 칸, 그다음 우리 말
        Pick best = null;
        double bestD = REACH * REACH;
        for (int[] t : selTargets) {
            if (t[0] == FIN) continue;
            double d = dist2(t[0], lx, lz);
            if (d <= bestD) {
                bestD = d;
                best = new Pick(MOVE, t[0], t[1], t[2], POINTS[t[0]][0], POINTS[t[0]][1]);
            }
        }
        for (int pt = 0; pt < POINTS.length; pt++) {
            int top = topPieceAt(pieces, pt, turn);
            if (top < 0) continue;
            double d = dist2(pt, lx, lz);
            if (d < bestD - 1e-9) {
                bestD = d;
                boolean isSel = selected != SEL_NONE && selected != SEL_HOME && pt == from;
                best = new Pick(isSel ? CANCEL : PIECE, top, isSel ? 0 : single(targets(pt, pending)), POINTS[pt][0], POINTS[pt][1]);
            }
        }
        return best != null ? best : Pick.of(NONE);
    }

    /** 갈 칸이 하나뿐이면 그 칸 수, 아니면 0. */
    private static int single(List<int[]> targets) {
        return targets.size() == 1 ? targets.get(0)[1] : 0;
    }

    private static double dist2(int point, double lx, double lz) {
        double dx = POINTS[point][0] - lx, dz = POINTS[point][1] - lz;
        return dx * dx + dz * dz;
    }
}
