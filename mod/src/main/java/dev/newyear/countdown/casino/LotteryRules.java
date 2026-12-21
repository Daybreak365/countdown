package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * 긁는 복권 규칙 (서버·클라이언트·에셋 생성기·테스트 공용, 마인크래프트에 기대지 않는다).
 *
 * <p>복권은 세 가지다.
 * <ul>
 *   <li>눈꽃 맞추기 (20칩): 은박 칸 아홉. 같은 금액이 세 번 나오면 그 금액.</li>
 *   <li>붉은 양 (100칩, 2027 정미년 띠 복권): 행운 번호 둘과 내 번호 여덟(번호 밑에 상금). 내 번호가 행운 번호와 같으면 그 칸 상금,
 *       번호 대신 양이 나오면 그 칸 상금의 두 배. 여러 칸이면 더한다.</li>
 *   <li>제야의 종 빙고 (400칩): 보이는 5×5 빙고판(가운데는 종 = 무료 칸)과 은박 밑의 종소리 번호 스물. 번호를 긁으면 판에 도장이 찍히고
 *       가로·세로·대각선으로 완성한 줄 수(1~5)만큼 상금.</li>
 * </ul>
 *
 * <p>복권은 회차로 찍는다. 한 회차는 정해진 장수(SERIES)에 등수별 장수(COUNT)가 정해져 있고, 회차가 시작할 때 서버가 순서를 섞어 둔다.
 * 그래서 환급률은 회차 하나를 다 팔면 정확히 {@link #rtp(int)} 이고, 끝물에 1등이 남아 있으면 마지막 몇 장의 기댓값이 올라간다.
 * 등수가 먼저 정해지고, 그 등수가 나오도록 칸 배치를 만든다(진짜 즉석 복권과 같은 방식). {@link #tierOf} 가 배치에서 등수를 다시 읽는다.
 */
public final class LotteryRules {
    private LotteryRules() {}

    public static final int SNOW = 0, SHEEP = 1, BELL = 2, TYPES = 3;
    public static final String[] IDS = {"snow", "sheep", "bell"};
    /** 한 장 값 (칩). */
    public static final long[] PRICE = {20, 100, 400};
    /** 한 회차에 찍는 장수. */
    public static final int[] SERIES = {150, 100, 60};
    /** 등수(1등부터 5등)별 상금. 5등은 본전. */
    public static final long[][] PRIZE = {
            {1000, 200, 100, 40, 20},
            {4000, 1000, 500, 200, 100},
            {10_000, 3000, 1400, 800, 400},
    };
    /** 한 회차의 등수별 장수. 나머지는 꽝. */
    public static final int[][] COUNT = {
            {1, 2, 4, 9, 30},
            {1, 1, 2, 5, 23},
            {1, 1, 3, 4, 6},
    };
    public static final int TIERS = 5;
    /** 꽝의 등수 번호. */
    public static final int LOSE = TIERS;

    /** 긁는 칸 수: 눈꽃 9, 붉은 양 10 (행운 번호 2 + 내 번호 8), 빙고 20 (종소리 번호). */
    public static final int[] CELLS = {9, 10, 20};

    public static int fullMask(int type) {
        return (1 << CELLS[type]) - 1;
    }

    /** 한 회차의 등수별 장수를 모두 더한 것 (꽝 제외). */
    public static int winners(int type) {
        int n = 0;
        for (int c : COUNT[type]) n += c;
        return n;
    }

    /** 회차 하나를 다 팔았을 때의 환급률. */
    public static double rtp(int type) {
        long paid = 0;
        for (int t = 0; t < TIERS; t++) paid += PRIZE[type][t] * COUNT[type][t];
        return paid / (double) (PRICE[type] * SERIES[type]);
    }

    /** 새 회차의 등수 순서: 등수별 장수만큼 넣고 나머지는 꽝으로 채워 섞는다. */
    public static int[] newSeries(int type, Random r) {
        int[] pool = new int[SERIES[type]];
        Arrays.fill(pool, LOSE);
        int k = 0;
        for (int t = 0; t < TIERS; t++) for (int c = 0; c < COUNT[type][t]; c++) pool[k++] = t;
        for (int i = pool.length - 1; i > 0; i--) {
            int j = r.nextInt(i + 1), tmp = pool[i];
            pool[i] = pool[j];
            pool[j] = tmp;
        }
        return pool;
    }

    public static long prizeOfTier(int type, int tier) {
        return tier >= 0 && tier < TIERS ? PRIZE[type][tier] : 0;
    }

    /** 상금이 이 금액인 등수 (없으면 -1). */
    static int tierOfPrize(int type, long prize) {
        for (int t = 0; t < TIERS; t++) if (PRIZE[type][t] == prize) return t;
        return -1;
    }

    // ------------------------------------------------------------------ 칸 배치 만들기

    /** 이 등수가 나오는 칸 배치. 배치 형식은 타입마다 다르다 (각 generate 함수 설명). */
    public static int[] generate(int type, int tier, Random r) {
        return switch (type) {
            case SNOW -> snow(tier, r);
            case SHEEP -> sheep(tier, r);
            default -> bell(tier, r);
        };
    }

    /** 배치에서 다시 읽은 등수 (꽝이면 LOSE, 배치가 잘못됐으면 -1). */
    public static int tierOf(int type, int[] layout) {
        if (layout == null) return -1;
        return switch (type) {
            case SNOW -> snowTier(layout);
            case SHEEP -> sheepTier(layout);
            case BELL -> bellTier(layout);
            default -> -1;
        };
    }

    public static long prizeOf(int type, int[] layout) {
        return prizeOfTier(type, tierOf(type, layout));
    }

    // ---- 눈꽃 맞추기: 배치 = 칸 아홉, 값은 SNOW_AMOUNTS 의 번호

    public static final long[] SNOW_AMOUNTS = {20, 40, 100, 200, 1000};

    static int[] snow(int tier, Random r) {
        List<Integer> cells = new ArrayList<>();
        int win = tier < TIERS ? indexOf(SNOW_AMOUNTS, PRIZE[SNOW][tier]) : -1;
        List<Integer> pool = new ArrayList<>();
        for (int j = 0; j < SNOW_AMOUNTS.length; j++) if (j != win) { pool.add(j); pool.add(j); }
        shuffle(pool, r);
        int top = SNOW_AMOUNTS.length - 1;
        if (win >= 0) {
            for (int i = 0; i < 3; i++) cells.add(win);
            // 반쯤은 1,000 두 개를 일부러 넣는다 (아깝게 하나 모자란 칸)
            if (win != top && r.nextInt(2) == 0) {
                pool.remove(Integer.valueOf(top));
                pool.remove(Integer.valueOf(top));
                cells.add(top);
                cells.add(top);
            }
        }
        while (cells.size() < CELLS[SNOW]) cells.add(pool.remove(pool.size() - 1));
        shuffle(cells, r);
        return cells.stream().mapToInt(Integer::intValue).toArray();
    }

    static int snowTier(int[] l) {
        if (l.length != CELLS[SNOW]) return -1;
        int[] count = new int[SNOW_AMOUNTS.length];
        for (int v : l) {
            if (v < 0 || v >= SNOW_AMOUNTS.length) return -1;
            count[v]++;
        }
        int tier = LOSE;
        for (int j = 0; j < count.length; j++) {
            if (count[j] > 3) return -1;
            if (count[j] == 3) {
                if (tier != LOSE) return -1;     // 셋이 둘이면 잘못 만든 배치
                tier = tierOfPrize(SNOW, SNOW_AMOUNTS[j]);
            }
        }
        return tier;
    }

    // ---- 붉은 양: 배치 = [행운 번호 둘, 내 칸 여덟]. 내 칸 = 번호 << 4 | 상금 번호(SHEEP_AMOUNTS), 번호 0 = 양

    public static final long[] SHEEP_AMOUNTS = {100, 200, 500, 1000, 2000, 4000, 10_000};
    public static final int SHEEP_MAX_NUMBER = 30, SHEEP_MY = 8;
    /** 꽝 칸에 적는 상금의 무게 (큰 금액도 자주 보이게). */
    private static final int[] SHEEP_TEASE = {4, 4, 3, 3, 2, 2, 1};
    /** 등수별로 상금을 만드는 당첨 칸 묶음들 {양인지(0/1), 상금 번호, ...} 과 그 무게. */
    private static final List<List<int[]>> SHEEP_COMBOS = new ArrayList<>();
    private static final List<List<Integer>> SHEEP_WEIGHTS = new ArrayList<>();

    static {
        for (int t = 0; t < TIERS; t++) {
            List<int[]> combos = new ArrayList<>();
            List<Integer> weights = new ArrayList<>();
            int items = SHEEP_AMOUNTS.length * 2;   // (양 아님, a), (양, a)
            for (int a = 0; a < items; a++) {
                tryCombo(t, new int[]{a}, combos, weights);
                for (int b = a; b < items; b++) {
                    tryCombo(t, new int[]{a, b}, combos, weights);
                    for (int c = b; c < items; c++) tryCombo(t, new int[]{a, b, c}, combos, weights);
                }
            }
            SHEEP_COMBOS.add(combos);
            SHEEP_WEIGHTS.add(weights);
        }
    }

    private static void tryCombo(int tier, int[] items, List<int[]> out, List<Integer> weights) {
        long sum = 0;
        int sheep = 0;
        for (int it : items) {
            boolean s = it >= SHEEP_AMOUNTS.length;
            long a = SHEEP_AMOUNTS[it % SHEEP_AMOUNTS.length];
            sum += s ? a * 2 : a;
            if (s) sheep++;
        }
        if (sheep > 1 || sum != PRIZE[SHEEP][tier]) return;
        out.add(items);
        int w = items.length == 1 ? 12 : items.length == 2 ? 6 : 3;
        weights.add(sheep > 0 ? w / 2 + 1 : w);
    }

    static int[] sheep(int tier, Random r) {
        int[] l = new int[2 + SHEEP_MY];
        l[0] = 1 + r.nextInt(SHEEP_MAX_NUMBER);
        do l[1] = 1 + r.nextInt(SHEEP_MAX_NUMBER); while (l[1] == l[0]);
        List<int[]> wins = new ArrayList<>();       // {번호, 상금 번호}
        if (tier < TIERS) {
            List<int[]> combos = SHEEP_COMBOS.get(tier);
            List<Integer> weights = SHEEP_WEIGHTS.get(tier);
            int total = 0;
            for (int w : weights) total += w;
            int pick = r.nextInt(total), k = 0;
            while (pick >= weights.get(k)) pick -= weights.get(k++);
            for (int it : combos.get(k)) {
                boolean s = it >= SHEEP_AMOUNTS.length;
                wins.add(new int[]{s ? 0 : l[r.nextInt(2)], it % SHEEP_AMOUNTS.length});
            }
        }
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < SHEEP_MY; i++) slots.add(i);
        shuffle(slots, r);
        boolean[] used = new boolean[SHEEP_MAX_NUMBER + 2];
        used[l[0]] = used[l[1]] = true;
        for (int i = 0; i < SHEEP_MY; i++) {
            int slot = slots.get(i);
            int num, amt;
            if (i < wins.size()) {
                num = wins.get(i)[0];
                amt = wins.get(i)[1];
            } else {
                num = -1;
                // 열에 셋쯤은 행운 번호 바로 옆 번호 (아깝다!)
                if (r.nextInt(10) < 3) {
                    int near = l[r.nextInt(2)] + (r.nextBoolean() ? 1 : -1);
                    if (near >= 1 && near <= SHEEP_MAX_NUMBER && !used[near]) num = near;
                }
                while (num < 0) {
                    int n = 1 + r.nextInt(SHEEP_MAX_NUMBER);
                    if (!used[n]) num = n;
                }
                used[num] = true;
                amt = weighted(SHEEP_TEASE, r);
            }
            l[2 + slot] = num << 4 | amt;
        }
        return l;
    }

    public static int sheepNumber(int cell) {
        return cell >> 4;
    }

    public static long sheepAmount(int cell) {
        return SHEEP_AMOUNTS[Math.floorMod(cell & 15, SHEEP_AMOUNTS.length)];
    }

    /** 내 칸 하나가 받는 상금 (꽝이면 0). */
    public static long sheepCellWin(int[] l, int i) {
        int c = l[2 + i], n = sheepNumber(c);
        if (n == 0) return sheepAmount(c) * 2;
        return n == l[0] || n == l[1] ? sheepAmount(c) : 0;
    }

    static int sheepTier(int[] l) {
        if (l.length != 2 + SHEEP_MY || l[0] == l[1]) return -1;
        long sum = 0;
        int sheep = 0;
        for (int i = 0; i < SHEEP_MY; i++) {
            if ((l[2 + i] & 15) >= SHEEP_AMOUNTS.length) return -1;
            if (sheepNumber(l[2 + i]) == 0) sheep++;
            sum += sheepCellWin(l, i);
        }
        if (sheep > 1) return -1;
        if (sum == 0) return LOSE;
        return tierOfPrize(SHEEP, sum);
    }

    // ---- 제야의 종 빙고: 배치 = [빙고판 25 (가로줄부터, 가운데 = 0 무료 칸), 종소리 번호 20]

    public static final int BINGO_CALLS = 20, CARD = 25, FREE = 12;
    /** 가로 다섯, 세로 다섯, 대각선 둘. */
    public static final int[][] BINGO_LINES = new int[12][5];
    /** k 줄을 정확히 만드는 줄 묶음 (12비트 마스크). */
    private static final List<List<Integer>> BINGO_SETS = new ArrayList<>();

    static {
        for (int i = 0; i < 5; i++) {
            for (int j = 0; j < 5; j++) {
                BINGO_LINES[i][j] = i * 5 + j;
                BINGO_LINES[5 + i][j] = j * 5 + i;
            }
            BINGO_LINES[10][i] = i * 5 + i;
            BINGO_LINES[11][i] = i * 5 + (4 - i);
        }
        for (int k = 0; k <= 5; k++) BINGO_SETS.add(new ArrayList<>());
        for (int set = 1; set < 1 << 12; set++) {
            int k = Integer.bitCount(set);
            if (k > 5) continue;
            int cells = 0;
            for (int li = 0; li < 12; li++) if ((set >> li & 1) != 0) for (int c : BINGO_LINES[li]) cells |= 1 << c;
            int onCard = Integer.bitCount(cells & ~(1 << FREE));
            if (onCard > BINGO_CALLS - 2) continue;
            if (bingoLines(cells) == k) BINGO_SETS.get(k).add(set);
        }
    }

    /** 표시된 칸(25비트, 가운데 무료 칸은 늘 표시된 셈)으로 완성된 줄 수. */
    public static int bingoLines(int marked) {
        marked |= 1 << FREE;
        int n = 0;
        for (int[] line : BINGO_LINES) {
            boolean all = true;
            for (int c : line) if ((marked >> c & 1) == 0) { all = false; break; }
            if (all) n++;
        }
        return n;
    }

    /** 줄 수 → 등수: 5줄 1등 … 1줄 5등, 0줄 꽝. */
    public static int bingoTierOfLines(int lines) {
        return lines <= 0 ? LOSE : lines > 5 ? -1 : 5 - lines;
    }

    static int[] bell(int tier, Random r) {
        int lines = tier < TIERS ? 5 - tier : 0;
        int[] l = new int[CARD + BINGO_CALLS];
        // 빙고판: 세로줄 c 에 c*15+1 .. c*15+15 중 다섯 (가운데 칸 빼고)
        for (int c = 0; c < 5; c++) {
            List<Integer> col = new ArrayList<>();
            for (int n = c * 15 + 1; n <= c * 15 + 15; n++) col.add(n);
            shuffle(col, r);
            for (int row = 0; row < 5; row++) l[row * 5 + c] = row * 5 + c == FREE ? 0 : col.get(row);
        }
        int marked = 0;
        if (lines > 0) {
            List<Integer> sets = BINGO_SETS.get(lines);
            int set = sets.get(r.nextInt(sets.size()));
            for (int li = 0; li < 12; li++) if ((set >> li & 1) != 0) for (int c : BINGO_LINES[li]) marked |= 1 << c;
            marked &= ~(1 << FREE);
        }
        // 미끼 칸: 줄 수가 늘지 않게 더 찍는다. 한 칸만 더 있으면 되는 줄을 만드는 칸을 더 좋아한다.
        int onCard = Integer.bitCount(marked);
        int maxOn = BINGO_CALLS - 3;
        int want = lines > 0 ? Math.min(maxOn, onCard + 2 + r.nextInt(4)) : 6 + r.nextInt(6);
        for (int guard = 0; guard < 200 && Integer.bitCount(marked) < want; guard++) {
            List<Integer> cand = new ArrayList<>();
            List<Integer> weight = new ArrayList<>();
            for (int c = 0; c < CARD; c++) {
                if (c == FREE || (marked >> c & 1) != 0) continue;
                int next = marked | 1 << c;
                if (bingoLines(next) != lines) continue;
                cand.add(c);
                weight.add(nearMisses(next) > nearMisses(marked) ? 4 : 1);
            }
            if (cand.isEmpty()) break;
            int total = 0;
            for (int w : weight) total += w;
            int pick = r.nextInt(total), k = 0;
            while (pick >= weight.get(k)) pick -= weight.get(k++);
            marked |= 1 << cand.get(k);
        }
        // 종소리 번호 = 찍힌 칸의 번호 + 판에 없는 번호, 섞어서
        List<Integer> calls = new ArrayList<>();
        boolean[] onBoard = new boolean[76];
        for (int c = 0; c < CARD; c++) {
            onBoard[l[c]] = true;
            if ((marked >> c & 1) != 0) calls.add(l[c]);
        }
        List<Integer> off = new ArrayList<>();
        for (int n = 1; n <= 75; n++) if (!onBoard[n]) off.add(n);
        shuffle(off, r);
        while (calls.size() < BINGO_CALLS) calls.add(off.remove(off.size() - 1));
        shuffle(calls, r);
        for (int i = 0; i < BINGO_CALLS; i++) l[CARD + i] = calls.get(i);
        return l;
    }

    /** 한 칸만 더 있으면 완성되는 줄 수. */
    public static int nearMisses(int marked) {
        marked |= 1 << FREE;
        int n = 0;
        for (int[] line : BINGO_LINES) {
            int have = 0;
            for (int c : line) if ((marked >> c & 1) != 0) have++;
            if (have == 4) n++;
        }
        return n;
    }

    /** 긁어 드러난 종소리 번호(revealed 비트)로 도장이 찍힌 빙고판 칸 (25비트, 무료 칸 포함). */
    public static int bingoMarked(int[] l, int revealed) {
        int marked = 1 << FREE;
        for (int i = 0; i < BINGO_CALLS; i++) {
            if ((revealed >> i & 1) == 0) continue;
            int n = l[CARD + i];
            for (int c = 0; c < CARD; c++) if (c != FREE && l[c] == n) marked |= 1 << c;
        }
        return marked;
    }

    static int bellTier(int[] l) {
        if (l.length != CARD + BINGO_CALLS || l[FREE] != 0) return -1;
        boolean[] seen = new boolean[76];
        for (int c = 0; c < CARD; c++) {
            if (c == FREE) continue;
            int n = l[c], col = c % 5;
            if (n < col * 15 + 1 || n > col * 15 + 15 || seen[n]) return -1;
            seen[n] = true;
        }
        boolean[] called = new boolean[76];
        for (int i = 0; i < BINGO_CALLS; i++) {
            int n = l[CARD + i];
            if (n < 1 || n > 75 || called[n]) return -1;
            called[n] = true;
        }
        return bingoTierOfLines(bingoLines(bingoMarked(l, (1 << BINGO_CALLS) - 1)));
    }

    // ------------------------------------------------------------------ 복권 그림의 칸 자리 (복권 단위 좌표: 왼쪽 위 0,0)

    /** 복권 크기 (복권 단위). 그림과 은박은 단위당 RES 픽셀. */
    public static final int[] W = {176, 200, 240}, H = {120, 128, 144};
    public static final int RES = 2;

    /** 긁는 칸 i 의 자리 {x, y, w, h}. */
    public static int[] cell(int type, int i) {
        return switch (type) {
            case SNOW -> new int[]{18 + i % 3 * 48, 40 + i / 3 * 24, 44, 20};
            case SHEEP -> i < 2 ? new int[]{130 + i * 32, 22, 28, 20} : new int[]{6 + (i - 2) % 4 * 48, 52 + (i - 2) / 4 * 34, 44, 30};
            default -> new int[]{112 + i % 5 * 25, 36 + i / 5 * 21, 22, 18};
        };
    }

    /** 빙고판 칸 c (가로줄부터) 의 자리 {x, y, w, h}. 판 위에 B I N G O 머리줄이 있다. */
    public static int[] bingoCell(int c) {
        return new int[]{8 + c % 5 * 20, 36 + c / 5 * 18, 18, 16};
    }

    // ------------------------------------------------------------------ 도움

    private static int indexOf(long[] a, long v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return -1;
    }

    private static int weighted(int[] w, Random r) {
        int total = 0;
        for (int x : w) total += x;
        int pick = r.nextInt(total), k = 0;
        while (pick >= w[k]) pick -= w[k++];
        return k;
    }

    private static <T> void shuffle(List<T> l, Random r) {
        for (int i = l.size() - 1; i > 0; i--) {
            int j = r.nextInt(i + 1);
            T tmp = l.get(i);
            l.set(i, l.get(j));
            l.set(j, tmp);
        }
    }
}
