package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 유럽식(싱글 제로) 룰렛 규칙과 베팅판 배치. Minecraft 없이 쓰는 순수 로직이라 단위 테스트로 검증한다.
 *
 * 베팅판 좌표는 "펠트 픽셀"(1px = 1/32 블록) 단위의 (u, v) 다. u 는 휠 쪽(0)에서 멀어지는 방향(테이블 로컬 +X),
 * v 는 딜러 쪽(0)에서 플레이어 쪽(테이블 로컬 +Z)으로 커진다. 배치는 실제 카지노 판과 같다:
 * 0 이 휠 쪽 끝에 세로로 길게 있고, 그 옆으로 12줄 x 3칸의 숫자판(먼 줄 3·6·9…, 가운데 2·5·8…, 가까운 줄 1·4·7…),
 * 맨 끝에 줄 베팅(2:1) 세 칸, 숫자판 앞(플레이어 쪽)에 다즌 띠와 짝수배(1:1) 띠가 있다.
 * 칸의 경계선 근처를 누르면 스플릿·코너·스트리트·식스라인처럼 경계에 걸친 베팅이 된다 (EDGE 픽셀 안쪽).
 */
public final class RouletteRules {
    private RouletteRules() {}

    // ------------------------------------------------------------------ 휠

    /** 유럽식 휠의 칸 순서 (위에서 볼 때 반시계 방향으로 칸 번호가 커진다). */
    public static final int[] WHEEL = {0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5,
            24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26};
    public static final int POCKETS = WHEEL.length;
    private static final boolean[] RED = new boolean[37];
    private static final int[] POCKET_OF = new int[37];

    static {
        for (int n : new int[]{1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36}) RED[n] = true;
        for (int i = 0; i < WHEEL.length; i++) POCKET_OF[WHEEL[i]] = i;
    }

    public static final int GREEN = 0, RED_COLOR = 1, BLACK_COLOR = 2;

    public static int color(int n) {
        return n == 0 ? GREEN : RED[n] ? RED_COLOR : BLACK_COLOR;
    }

    public static boolean isRed(int n) {
        return n > 0 && n <= 36 && RED[n];
    }

    /** 숫자가 휠의 몇 번째 칸인지. */
    public static int pocketOf(int number) {
        return POCKET_OF[number];
    }

    // ------------------------------------------------------------------ 베팅판 크기 (펠트 픽셀)

    /** 숫자 칸 폭(u)·깊이(v). */
    public static final int CW = 9, CH = 13;
    public static final int ZERO_W = 12, COL_W = 14, DOZ_H = 12, EVEN_H = 13;
    public static final int GRID_U0 = ZERO_W;
    public static final int GRID_U1 = ZERO_W + 12 * CW;
    public static final int LAYOUT_W = GRID_U1 + COL_W;
    public static final int GRID_V1 = 3 * CH;
    public static final int DOZ_V1 = GRID_V1 + DOZ_H;
    public static final int LAYOUT_H = DOZ_V1 + EVEN_H;
    /** 경계선에서 이만큼(px) 안쪽이면 경계 베팅으로 본다. */
    public static final double EDGE = 2.0;

    // ------------------------------------------------------------------ 베팅 종류

    public enum Kind {
        STRAIGHT("straight", 35), SPLIT("split", 17), STREET("street", 11), TRIO("trio", 11), CORNER("corner", 8),
        FIRST_FOUR("first_four", 8), LINE("line", 5), COLUMN("column", 2), DOZEN("dozen", 2),
        LOW("low", 1), EVEN("even", 1), RED("red", 1), BLACK("black", 1), ODD("odd", 1), HIGH("high", 1);

        /** 번역 키 꼬리 (casino.newyearcountdown.bet.<key>). */
        public final String key;
        /** 배당 (건 돈의 몇 배를 더 주는지). */
        public final int payout;

        Kind(String key, int payout) {
            this.key = key;
            this.payout = payout;
        }

        /** 숫자판 밖(다즌·줄·짝수배)의 상자 베팅인지. */
        public boolean outside() {
            return ordinal() >= COLUMN.ordinal();
        }
    }

    /**
     * 베팅 자리. numbers 는 오름차순, (u, v) 는 칩을 쌓는 기준점(펠트 픽셀).
     * box 는 바깥 베팅의 상자 {u0, v0, u1, v1} (안쪽 베팅은 null).
     */
    public record Spot(int id, Kind kind, int[] numbers, double u, double v, int[] box) {
        public boolean wins(int result) {
            return Arrays.binarySearch(numbers, result) >= 0;
        }

        /** 이겼을 때 돌려받는 칩(원금 포함). 지면 0. */
        public long returnFor(long stake, int result) {
            return wins(result) ? stake * (kind.payout + 1L) : 0L;
        }

        /** 숫자 목록 표시 (예: "17·18", 연속이면 "13~18"). */
        public String numbersLabel() {
            if (kind.outside()) return "";
            boolean run = numbers.length >= 3;
            for (int i = 1; i < numbers.length && run; i++) run = numbers[i] == numbers[i - 1] + 1;
            if (run) return numbers[0] + "~" + numbers[numbers.length - 1];
            StringBuilder b = new StringBuilder();
            for (int n : numbers) {
                if (b.length() > 0) b.append('·');
                b.append(n);
            }
            return b.toString();
        }

        /** 바깥 베팅의 순번 (줄: 1~3번째 줄, 다즌: 1~3번째 12). 그 밖은 0. */
        public int ordinalLabel() {
            if (kind == Kind.COLUMN) return numbers[0];             // 1·2·3 번째 줄 = 첫 숫자
            if (kind == Kind.DOZEN) return numbers[0] / 12 + 1;     // 1, 13, 25 → 1, 2, 3
            return 0;
        }
    }

    public static final List<Spot> SPOTS;
    private static final Map<String, Integer> INDEX = new HashMap<>();

    /** (i 번째 숫자 줄, r 번째 행) 의 숫자. i = 0..11 (휠 쪽부터), r = 0 먼 행 ~ 2 가까운 행. */
    public static int number(int i, int r) {
        return 3 * i + (3 - r);
    }

    public static int colOf(int n) {
        return (n - 1) / 3;
    }

    public static int rowOf(int n) {
        return 2 - (n - 1) % 3;
    }

    static {
        List<Spot> l = new ArrayList<>();
        add(l, Kind.STRAIGHT, new int[]{0}, ZERO_W / 2.0, GRID_V1 / 2.0, null);
        for (int n = 1; n <= 36; n++) add(l, Kind.STRAIGHT, new int[]{n}, GRID_U0 + colOf(n) * CW + CW / 2.0, rowOf(n) * CH + CH / 2.0, null);
        for (int n = 1; n <= 33; n++) add(l, Kind.SPLIT, new int[]{n, n + 3}, GRID_U0 + (colOf(n) + 1) * CW, rowOf(n) * CH + CH / 2.0, null);
        for (int n = 1; n <= 35; n++) if (n % 3 != 0) add(l, Kind.SPLIT, new int[]{n, n + 1}, GRID_U0 + colOf(n) * CW + CW / 2.0, rowOf(n) * CH, null);
        for (int n = 1; n <= 3; n++) add(l, Kind.SPLIT, new int[]{0, n}, GRID_U0, rowOf(n) * CH + CH / 2.0, null);
        for (int n = 1; n <= 34; n += 3) add(l, Kind.STREET, new int[]{n, n + 1, n + 2}, GRID_U0 + colOf(n) * CW + CW / 2.0, GRID_V1, null);
        add(l, Kind.TRIO, new int[]{0, 1, 2}, GRID_U0, 2 * CH, null);
        add(l, Kind.TRIO, new int[]{0, 2, 3}, GRID_U0, CH, null);
        for (int n = 1; n <= 32; n++) if (n % 3 != 0) add(l, Kind.CORNER, new int[]{n, n + 1, n + 3, n + 4}, GRID_U0 + (colOf(n) + 1) * CW, rowOf(n) * CH, null);
        add(l, Kind.FIRST_FOUR, new int[]{0, 1, 2, 3}, GRID_U0, GRID_V1, null);
        for (int n = 1; n <= 31; n += 3) add(l, Kind.LINE, new int[]{n, n + 1, n + 2, n + 3, n + 4, n + 5}, GRID_U0 + (colOf(n) + 1) * CW, GRID_V1, null);
        for (int r = 2; r >= 0; r--) {   // 1번째 줄(1,4,7…)이 가까운 행
            int[] nums = new int[12];
            for (int i = 0; i < 12; i++) nums[i] = number(i, r);
            add(l, Kind.COLUMN, nums, GRID_U1 + COL_W / 2.0, r * CH + CH / 2.0, new int[]{GRID_U1, r * CH, LAYOUT_W, (r + 1) * CH});
        }
        for (int d = 0; d < 3; d++) {
            int[] nums = new int[12];
            for (int k = 0; k < 12; k++) nums[k] = d * 12 + k + 1;
            int u0 = GRID_U0 + d * 4 * CW;
            add(l, Kind.DOZEN, nums, u0 + 2 * CW, GRID_V1 + DOZ_H / 2.0, new int[]{u0, GRID_V1, u0 + 4 * CW, DOZ_V1});
        }
        Kind[] even = {Kind.LOW, Kind.EVEN, Kind.RED, Kind.BLACK, Kind.ODD, Kind.HIGH};
        for (int k = 0; k < 6; k++) {
            List<Integer> nums = new ArrayList<>();
            for (int n = 1; n <= 36; n++) {
                boolean in = switch (even[k]) {
                    case LOW -> n <= 18;
                    case EVEN -> n % 2 == 0;
                    case RED -> RED[n];
                    case BLACK -> !RED[n];
                    case ODD -> n % 2 == 1;
                    default -> n >= 19;
                };
                if (in) nums.add(n);
            }
            int u0 = GRID_U0 + k * 2 * CW;
            add(l, even[k], nums.stream().mapToInt(Integer::intValue).toArray(), u0 + CW, DOZ_V1 + EVEN_H / 2.0,
                    new int[]{u0, DOZ_V1, u0 + 2 * CW, LAYOUT_H});
        }
        SPOTS = List.copyOf(l);
    }

    private static void add(List<Spot> l, Kind kind, int[] numbers, double u, double v, int[] box) {
        int[] sorted = numbers.clone();
        Arrays.sort(sorted);
        Spot s = new Spot(l.size(), kind, sorted, u, v, box);
        l.add(s);
        INDEX.put(key(kind, sorted), s.id());
    }

    private static String key(Kind kind, int[] sortedNumbers) {
        return kind.name() + Arrays.toString(sortedNumbers);
    }

    /** 종류와 숫자로 자리 번호를 찾는다 (없으면 -1). */
    public static int find(Kind kind, int... numbers) {
        int[] sorted = numbers.clone();
        Arrays.sort(sorted);
        Integer id = INDEX.get(key(kind, sorted));
        return id == null ? -1 : id;
    }

    public static Spot spot(int id) {
        return id >= 0 && id < SPOTS.size() ? SPOTS.get(id) : null;
    }

    // ------------------------------------------------------------------ 누른 자리 → 베팅

    /** 베팅판 위의 점(펠트 픽셀)에 해당하는 베팅 자리. 베팅할 수 없는 곳이면 -1. */
    public static int spotAt(double u, double v) {
        if (u < 0 || v < 0 || u > LAYOUT_W || v > LAYOUT_H) return -1;
        // 숫자판 앞의 띠 (스트리트 경계 띠 아래)
        if (v >= GRID_V1 + EDGE) {
            if (u < GRID_U0 || u >= GRID_U1) return -1;
            int i = Math.min(11, (int) ((u - GRID_U0) / CW));
            if (v < DOZ_V1) return find(Kind.DOZEN, dozenNumbers(i / 4));
            Kind[] even = {Kind.LOW, Kind.EVEN, Kind.RED, Kind.BLACK, Kind.ODD, Kind.HIGH};
            return firstOf(even[i / 2]);
        }
        // 줄 베팅 (2:1)
        if (u >= GRID_U1) {
            if (v >= GRID_V1) return -1;
            int r = Math.min(2, (int) (v / CH));
            return SPOTS.stream().filter(s -> s.kind() == Kind.COLUMN && s.numbers()[0] == number(0, r)).findFirst().map(Spot::id).orElse(-1);
        }
        // 0 칸
        if (u < GRID_U0 - EDGE) {
            return v < GRID_V1 ? 0 : -1;
        }
        // 숫자판과 그 경계 띠
        double gu = u - GRID_U0;
        int i = Math.max(0, Math.min(11, (int) Math.floor(gu / CW)));
        double fu = gu - i * CW;
        int vb = -1;                          // 세로 경계: 0 = 0과의 경계, 1..11 = i-1 과 i 사이
        if (fu < EDGE) vb = i;
        else if (fu > CW - EDGE && i < 11) vb = i + 1;

        int r;
        int hb = -1;                          // 가로 경계: 1 = 0행/1행 사이, 2 = 1행/2행 사이, 3 = 앞쪽 가장자리(스트리트)
        if (v >= GRID_V1) {
            r = 2;
            hb = 3;
        } else {
            r = Math.min(2, (int) Math.floor(v / CH));
            double fv = v - r * CH;
            if (fv < EDGE && r > 0) hb = r;
            else if (fv > CH - EDGE) hb = r < 2 ? r + 1 : 3;
        }

        if (vb == 0) {
            if (hb == -1) return find(Kind.SPLIT, 0, number(0, r));
            if (hb == 1) return find(Kind.TRIO, 0, 2, 3);
            if (hb == 2) return find(Kind.TRIO, 0, 1, 2);
            return find(Kind.FIRST_FOUR, 0, 1, 2, 3);
        }
        if (vb > 0) {
            int a = vb - 1, b = vb;
            if (hb == -1) return find(Kind.SPLIT, number(a, r), number(b, r));
            if (hb == 3) return find(Kind.LINE, lineNumbers(a));
            return find(Kind.CORNER, number(a, hb - 1), number(a, hb), number(b, hb - 1), number(b, hb));
        }
        if (hb == -1) return find(Kind.STRAIGHT, number(i, r));
        if (hb == 3) return find(Kind.STREET, number(i, 0), number(i, 1), number(i, 2));
        return find(Kind.SPLIT, number(i, hb - 1), number(i, hb));
    }

    private static int[] dozenNumbers(int d) {
        int[] nums = new int[12];
        for (int k = 0; k < 12; k++) nums[k] = d * 12 + k + 1;
        return nums;
    }

    private static int[] lineNumbers(int col) {
        int n = 3 * col + 1;
        return new int[]{n, n + 1, n + 2, n + 3, n + 4, n + 5};
    }

    private static int firstOf(Kind kind) {
        for (Spot s : SPOTS) if (s.kind() == kind) return s.id();
        return -1;
    }

    /** 숫자 칸의 사각형 {u0, v0, u1, v1} (0 은 세로로 긴 칸). */
    public static int[] cellRect(int n) {
        if (n == 0) return new int[]{0, 0, ZERO_W, GRID_V1};
        int u0 = GRID_U0 + colOf(n) * CW, v0 = rowOf(n) * CH;
        return new int[]{u0, v0, u0 + CW, v0 + CH};
    }

    // ------------------------------------------------------------------ 정산

    /** 한 사람의 이번 판 정산: 돌려받는 칩 합계 (이긴 베팅의 원금 + 배당). */
    public static long settle(int[] spots, long[] stakes, int result) {
        long back = 0;
        for (int k = 0; k < spots.length; k++) {
            Spot s = spot(spots[k]);
            if (s != null) back += s.returnFor(stakes[k], result);
        }
        return back;
    }
}
