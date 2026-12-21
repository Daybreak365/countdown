package dev.newyear.countdown.casino;

/**
 * 슬롯머신 규칙 (서버·클라이언트·테스트 공용, 마인크래프트에 기대지 않는다).
 *
 * 릴 3개, 창에 보이는 줄 3개, 당첨 줄 5개(가운데·위·아래 가로줄, 두 대각선). 한 판 판돈 = 줄 베팅 × 5.
 * 줄마다 왼쪽부터 같은 무늬 셋이면 그 배당, 호랑가시 열매는 왼쪽 두 칸만 같아도 ×2. 배당은 줄 베팅의 배수(건 칩 포함해 돌려받는 양).
 * 눈꽃 셋은 고정 배당 ×250 에 더해 서버 전체가 함께 쌓는 잭팟을 줄 베팅만큼(최대 줄 베팅이면 전부) 받는다.
 * 릴은 칸마다 같은 확률로 멈추고 결과를 조작하지 않는다. 기본 환급률은 {@link #rtp()} (약 92.6%), 잭팟 적립 2% 를 더하면 약 94.6%.
 */
public final class SlotRules {
    private SlotRules() {}

    public static final int BERRY = 0, MANDARIN = 1, BELL = 2, BAR = 3, SEVEN = 4, FLAKE = 5, SYMBOLS = 6;
    public static final String[] IDS = {"berry", "mandarin", "bell", "bar", "seven", "flake"};
    public static final int REELS = 3, ROWS = 3;
    /** 당첨 줄: 릴마다 몇 번째 줄(0 위, 1 가운데, 2 아래)을 지나는지. 0 = 가운데 가로줄. */
    public static final int[][] LINES = {{1, 1, 1}, {0, 0, 0}, {2, 2, 2}, {0, 1, 2}, {2, 1, 0}};
    /** 같은 무늬 셋의 배당 (줄 베팅 배수). */
    public static final int[] PAY3 = {8, 10, 25, 50, 100, 250};
    /** 호랑가시 열매가 왼쪽 두 칸에 있을 때의 배당. */
    public static final int BERRY2 = 2;
    /** 고를 수 있는 줄 베팅 (한 판 판돈은 × LINES). */
    public static final int[] LINE_BETS = {2, 5, 10, 20, 50, 100, 200};
    public static final int MAX_LINE_BET = LINE_BETS[LINE_BETS.length - 1];
    /** 한 판 판돈 중 잭팟에 쌓이는 비율 (%). 잭팟은 1/100 칩 단위로 쌓는다. */
    public static final int JACKPOT_PERCENT = 2;
    /** 잭팟이 터진 뒤 다시 시작하는 금액 (칩). */
    public static final long JACKPOT_SEED = 4_000;

    /** 릴 띠 (위에서 아래로 흐른다): B 열매, M 귤, L 금종, R BAR, S 7, F 눈꽃. 같은 무늬가 이웃하지 않게 흩었다. */
    static final String[] STRIPS = {
            "RMLMBSMFMLMBSLBLMRMRLB",
            "MBRBMSMLBMRLSLMLBMBFML",
            "BLRLRMBMRMLMFLBMLMSBMS",
    };
    public static final int[][] STRIP = new int[REELS][];

    static {
        for (int r = 0; r < REELS; r++) {
            String s = STRIPS[r];
            STRIP[r] = new int[s.length()];
            for (int i = 0; i < s.length(); i++) STRIP[r][i] = "BMLRSF".indexOf(s.charAt(i));
        }
    }

    public static int stops(int reel) {
        return STRIP[reel].length;
    }

    /** 릴이 stop 에 멈췄을 때 row 줄(0 위, 1 가운데, 2 아래)의 무늬. 가운데 줄이 STRIP[stop], 위 줄이 그다음 칸 (릴이 아래로 돈다). */
    public static int symbol(int reel, int stop, int row) {
        int[] s = STRIP[reel];
        return s[Math.floorMod(stop + 1 - row, s.length)];
    }

    /** 한 줄 (왼쪽부터 a, b, c) 의 배당 (줄 베팅 배수). */
    public static int linePay(int a, int b, int c) {
        if (a == b && b == c) return PAY3[a];
        if (a == BERRY && b == BERRY) return BERRY2;
        return 0;
    }

    /** 멈춘 자리들의 줄마다 배당 (줄 베팅 배수). */
    public static int[] lineMultipliers(int[] stops) {
        int[] out = new int[LINES.length];
        for (int k = 0; k < LINES.length; k++) {
            int[] l = LINES[k];
            out[k] = linePay(symbol(0, stops[0], l[0]), symbol(1, stops[1], l[1]), symbol(2, stops[2], l[2]));
        }
        return out;
    }

    /** 눈꽃 셋이 선 줄 (없으면 -1). 릴마다 눈꽃이 한 칸뿐이라 한 판에 많아야 한 줄. */
    public static int jackpotLine(int[] stops) {
        for (int k = 0; k < LINES.length; k++) {
            int[] l = LINES[k];
            if (symbol(0, stops[0], l[0]) == FLAKE && symbol(1, stops[1], l[1]) == FLAKE && symbol(2, stops[2], l[2]) == FLAKE) return k;
        }
        return -1;
    }

    /** 고정 배당 합계 (칩). */
    public static long fixedWin(int[] stops, int lineBet) {
        long sum = 0;
        for (int m : lineMultipliers(stops)) sum += m;
        return sum * lineBet;
    }

    /** 잭팟(1/100 칩 단위 금액) 중 이 줄 베팅이 가져가는 몫 (칩). 최대 줄 베팅이면 전부. */
    public static long jackpotShare(long poolCents, int lineBet) {
        return poolCents / 100 * Math.min(lineBet, MAX_LINE_BET) / MAX_LINE_BET;
    }

    /** 한 판 판돈 (칩). */
    public static long totalBet(int lineBet) {
        return (long) lineBet * LINES.length;
    }

    /** 고정 배당의 정확한 환급률 (모든 멈춤 조합을 센다). */
    public static double rtp() {
        long sum = 0, n = 0;
        int[] st = new int[REELS];
        for (st[0] = 0; st[0] < stops(0); st[0]++)
            for (st[1] = 0; st[1] < stops(1); st[1]++)
                for (st[2] = 0; st[2] < stops(2); st[2]++) {
                    sum += fixedWin(st, 1);
                    n++;
                }
        return sum / (double) (n * LINES.length);
    }

    /** 한 판이 무엇이든 따는 확률. */
    public static double hitRate() {
        long hits = 0, n = 0;
        int[] st = new int[REELS];
        for (st[0] = 0; st[0] < stops(0); st[0]++)
            for (st[1] = 0; st[1] < stops(1); st[1]++)
                for (st[2] = 0; st[2] < stops(2); st[2]++) {
                    if (fixedWin(st, 1) > 0) hits++;
                    n++;
                }
        return hits / (double) n;
    }
}
