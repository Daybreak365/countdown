package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;

/**
 * 바카라 규칙 (순수 계산). 카드 번호는 블랙잭과 같다 (BlackjackRules.rank · suit).
 *
 * 끗수: A = 1, 2 ~ 9 = 그대로, 10 · J · Q · K = 0. 합의 일의 자리가 큰 쪽이 이긴다.
 * 처음 두 장이 8 · 9 (내추럴) 이면 거기서 끝. 아니면 플레이어는 0 ~ 5 에서 한 장 더 받고, 뱅커는 표(bankerDraws)대로 받는다.
 * 노 커미션: 뱅커가 이겨도 수수료가 없는 대신, 뱅커가 6 으로 이기면 절반만 준다.
 */
public final class BaccaratRules {
    private BaccaratRules() {}

    public static final int DECKS = 8;
    /** 슈에 이만큼 남으면 새로 섞는다. */
    public static final int CUT = 60;
    /** 이긴 쪽 (거는 자리의 앞 세 번호와 같다). */
    public static final int PLAYER = 0, BANKER = 1, TIE = 2, PLAYER_PAIR = 3, BANKER_PAIR = 4;
    public static final int ZONES = 5;
    public static final String[] ZONE_IDS = {"player", "banker", "tie", "player_pair", "banker_pair"};
    /** 배당 (건 칩의 몇 배를 더 받는지). */
    public static final int[] PAYOUT = {1, 1, 8, 11, 11};
    /** 뱅커가 이 수로 이기면 절반만 준다. */
    public static final int HALF = 6;

    public static int points(int card) {
        int r = BlackjackRules.rank(card) + 1;
        return r >= 10 ? 0 : r;
    }

    public static int total(List<Integer> cards) {
        int t = 0;
        for (int c : cards) t += points(c);
        return t % 10;
    }

    /** 처음 두 장이 8 이나 9. */
    public static boolean natural(List<Integer> cards) {
        return cards.size() == 2 && total(cards) >= 8;
    }

    /** 플레이어가 셋째 장을 받는지 (둘 다 내추럴이 아닐 때). */
    public static boolean playerDraws(List<Integer> player) {
        return total(player) <= 5;
    }

    /** 뱅커가 셋째 장을 받는지. player 는 이미 셋째 장까지 받은 플레이어의 카드. */
    public static boolean bankerDraws(List<Integer> banker, List<Integer> player) {
        int t = total(banker);
        if (player.size() < 3) return t <= 5;
        int third = points(player.get(2));
        return switch (t) {
            case 0, 1, 2 -> true;
            case 3 -> third != 8;
            case 4 -> third >= 2 && third <= 7;
            case 5 -> third >= 4 && third <= 7;
            case 6 -> third == 6 || third == 7;
            default -> false;
        };
    }

    /** 다음에 카드를 받을 쪽 (PLAYER · BANKER), 다 받았으면 -1. 두 장씩 받은 뒤에 부른다. */
    public static int next(List<Integer> player, List<Integer> banker) {
        if (natural(player) || natural(banker)) return -1;
        if (player.size() == 2 && banker.size() == 2 && playerDraws(player)) return PLAYER;
        if (banker.size() == 2 && bankerDraws(banker, player)) return BANKER;
        return -1;
    }

    public static int winner(List<Integer> player, List<Integer> banker) {
        int p = total(player), b = total(banker);
        return p > b ? PLAYER : b > p ? BANKER : TIE;
    }

    /** 처음 두 장의 끗수가 같은지 (K·K 는 페어, K·Q 는 아니다). */
    public static boolean pair(List<Integer> cards) {
        return cards.size() >= 2 && BlackjackRules.rank(cards.get(0)) == BlackjackRules.rank(cards.get(1));
    }

    /** zone 에 stake 를 걸었을 때 돌려받는 칩 (건 것 포함, 0 = 잃음). 타이면 플레이어·뱅커에 건 칩은 그대로 돌아온다. */
    public static long returned(int zone, long stake, List<Integer> player, List<Integer> banker) {
        int w = winner(player, banker);
        return switch (zone) {
            case PLAYER -> w == PLAYER ? stake * 2 : w == TIE ? stake : 0;
            case BANKER -> w == BANKER ? stake + (total(banker) == HALF ? stake / 2 : stake) : w == TIE ? stake : 0;
            case TIE -> w == TIE ? stake * (1 + PAYOUT[TIE]) : 0;
            case PLAYER_PAIR -> pair(player) ? stake * (1 + PAYOUT[PLAYER_PAIR]) : 0;
            case BANKER_PAIR -> pair(banker) ? stake * (1 + PAYOUT[BANKER_PAIR]) : 0;
            default -> 0;
        };
    }

    // ------------------------------------------------------------------ 전적

    /** 전적 한 판을 수 하나로: 이긴 쪽 | 플레이어 페어 << 2 | 뱅커 페어 << 3 | 이긴 끗수 << 4. */
    public static int record(List<Integer> player, List<Integer> banker) {
        int w = winner(player, banker);
        return w | (pair(player) ? 4 : 0) | (pair(banker) ? 8 : 0) | total(w == BANKER ? banker : player) << 4;
    }

    public static int recordWinner(int rec) {
        return Math.min(TIE, rec & 3);
    }

    public static boolean recordPair(int rec, int side) {
        return (rec & (side == PLAYER ? 4 : 8)) != 0;
    }

    public static int recordTotal(int rec) {
        return rec >> 4 & 15;
    }

    /** 큰길(빅 로드) 한 칸: 열·줄, 이긴 쪽, 그 뒤에 이어진 타이 수, 페어. */
    public record Cell(int col, int row, int winner, int ties, boolean playerPair, boolean bankerPair) {}

    /**
     * 큰길: 같은 쪽이 이기면 아래로 잇고, 바뀌면 다음 열로 간다. 밑이 막히거나 끝(rows)이면 오른쪽으로 꺾는다.
     * 타이는 칸을 쓰지 않고 앞 칸에 표시한다 (첫 판부터 타이면 다음에 나오는 칸에 붙인다). history 는 오래된 것부터.
     */
    public static List<Cell> road(List<Integer> history, int rows) {
        List<Cell> out = new ArrayList<>();
        java.util.Set<Long> used = new java.util.HashSet<>();
        int start = -1, col = 0, row = 0, last = -1, waiting = 0;
        for (int rec : history) {
            int w = recordWinner(rec);
            if (w == TIE) {
                if (out.isEmpty()) waiting++;
                else {
                    Cell c = out.get(out.size() - 1);
                    out.set(out.size() - 1, new Cell(c.col, c.row, c.winner, c.ties + 1, c.playerPair, c.bankerPair));
                }
                continue;
            }
            if (w != last) {
                start++;
                while (used.contains(key(start, 0))) start++;
                col = start;
                row = 0;
            } else if (row + 1 < rows && !used.contains(key(col, row + 1))) row++;
            else col++;
            last = w;
            used.add(key(col, row));
            out.add(new Cell(col, row, w, waiting, recordPair(rec, PLAYER), recordPair(rec, BANKER)));
            waiting = 0;
        }
        return out;
    }

    private static long key(int col, int row) {
        return (long) col << 8 | row;
    }
}
