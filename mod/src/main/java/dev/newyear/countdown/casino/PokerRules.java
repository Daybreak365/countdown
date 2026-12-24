package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * 포커 규칙 (순수 계산, 서버·클라이언트·테스트 공용): 족보 판정, 텍사스 홀덤 노리밋 베팅, 사이드 팟과 나누기, 카지노 홀덤 배당, 테이블 규칙.
 *
 * 카드는 블랙잭과 같은 0 ~ 51 정수 (끗수 c % 13: 0 = A, 1 = 2 … 12 = K, 무늬 c / 13). 엎은 카드는 HIDDEN.
 * 족보 점수는 int 하나: 족보 종류 << 20 | 비교할 끗수 다섯 (4 비트씩, 2 ~ 14). 점수가 크면 이긴다.
 */
public final class PokerRules {
    private PokerRules() {}

    public static final int HIDDEN = -1;
    public static final int DECK = 52;

    /** 족보 종류. 로열 플러시는 A 가 가장 높은 스트레이트 플러시라 점수로는 STRAIGHT_FLUSH 와 같은 종류다. */
    public static final int HIGH = 0, PAIR = 1, TWO_PAIR = 2, TRIPS = 3, STRAIGHT = 4, FLUSH = 5, FULL_HOUSE = 6, QUADS = 7, STRAIGHT_FLUSH = 8, ROYAL = 9;

    /** 끗수 값 2 ~ 14 (A = 14). */
    public static int value(int card) {
        int r = card % 13;
        return r == 0 ? 14 : r + 1;
    }

    public static int suit(int card) {
        return card / 13;
    }

    public static String rankName(int v) {
        return switch (v) {
            case 14, 1 -> "A";
            case 13 -> "K";
            case 12 -> "Q";
            case 11 -> "J";
            default -> String.valueOf(v);
        };
    }

    // ------------------------------------------------------------------ 족보

    /** 다섯 장의 점수. */
    public static int score5(int[] c) {
        int[] count = new int[15];
        boolean flush = true;
        for (int i = 0; i < 5; i++) {
            count[value(c[i])]++;
            if (suit(c[i]) != suit(c[0])) flush = false;
        }
        int straightTop = 0;
        for (int top = 14; top >= 5; top--) {
            boolean run = true;
            for (int k = 0; k < 5; k++) {
                int v = top - k;
                if (count[v == 1 ? 14 : v] != 1) {
                    run = false;
                    break;
                }
            }
            if (run) {
                straightTop = top;
                break;
            }
        }
        if (straightTop > 0) return pack(flush ? STRAIGHT_FLUSH : STRAIGHT, straightTop);
        // 장 수가 많은 끗수부터, 같으면 높은 끗수부터
        int[] order = new int[5];
        int n = 0;
        for (int need = 4; need >= 1; need--) for (int v = 14; v >= 2; v--) if (count[v] == need) order[n++] = v;
        int top = count[order[0]];
        int second = n > 1 ? count[order[1]] : 0;
        int cat;
        if (top == 4) cat = QUADS;
        else if (top == 3 && second == 2) cat = FULL_HOUSE;
        else if (flush) cat = FLUSH;
        else if (top == 3) cat = TRIPS;
        else if (top == 2 && second == 2) cat = TWO_PAIR;
        else if (top == 2) cat = PAIR;
        else cat = HIGH;
        return pack(cat, Arrays.copyOf(order, n));
    }

    private static int pack(int cat, int... kickers) {
        int s = cat << 20;
        for (int i = 0; i < 5; i++) s |= (i < kickers.length ? kickers[i] : 0) << (16 - 4 * i);
        return s;
    }

    public static int category(int score) {
        return score >>> 20;
    }

    /** 점수의 i 번째 비교 끗수 (0 이 가장 중요). */
    public static int kicker(int score, int i) {
        return score >> (16 - 4 * i) & 15;
    }

    /** 보여 줄 족보 이름 종류: 로열 플러시를 따로 센다. */
    public static int named(int score) {
        int cat = category(score);
        return cat == STRAIGHT_FLUSH && kicker(score, 0) == 14 ? ROYAL : cat;
    }

    /** 가장 좋은 다섯 장: 점수와 그 다섯 장. */
    public record Best(int score, int[] five) {}

    /** 다섯 ~ 일곱 장 중 가장 좋은 다섯 장 (엎은 카드는 뺀다). 다섯 장이 안 되면 null. */
    public static Best best(List<Integer> cards) {
        List<Integer> known = new ArrayList<>();
        for (int c : cards) if (c >= 0 && c < DECK) known.add(c);
        int n = known.size();
        if (n < 5) return null;
        int bestScore = -1;
        int[] bestFive = null;
        int[] pick = new int[5];
        for (int a = 0; a < n; a++)
            for (int b = a + 1; b < n; b++)
                for (int c = b + 1; c < n; c++)
                    for (int d = c + 1; d < n; d++)
                        for (int e = d + 1; e < n; e++) {
                            pick[0] = known.get(a);
                            pick[1] = known.get(b);
                            pick[2] = known.get(c);
                            pick[3] = known.get(d);
                            pick[4] = known.get(e);
                            int s = score5(pick);
                            if (s > bestScore) {
                                bestScore = s;
                                bestFive = pick.clone();
                            }
                        }
        return new Best(bestScore, bestFive);
    }

    /** 개인 카드와 공용 카드를 합친 가장 좋은 점수 (다섯 장이 안 되면 -1). */
    public static int score(List<Integer> hole, List<Integer> board) {
        List<Integer> all = new ArrayList<>(hole);
        all.addAll(board);
        Best b = best(all);
        return b == null ? -1 : b.score();
    }

    /**
     * 플랍 전에도 쓰는 지금 패의 이름 점수: 두 장이면 원 페어나 하이 카드, 다섯 장 이상이면 가장 좋은 다섯 장.
     * 화면에 "지금 내 패" 를 보여 주는 데 쓴다.
     */
    public static int partialScore(List<Integer> cards) {
        List<Integer> known = new ArrayList<>();
        for (int c : cards) if (c >= 0 && c < DECK) known.add(c);
        if (known.size() >= 5) return best(known).score();
        int[] count = new int[15];
        for (int c : known) count[value(c)]++;
        int[] order = new int[known.size()];
        int n = 0;
        for (int need = 4; need >= 1; need--) for (int v = 14; v >= 2; v--) if (count[v] == need) order[n++] = v;
        if (n == 0) return -1;
        int top = count[order[0]], second = n > 1 ? count[order[1]] : 0;
        int cat = top == 4 ? QUADS : top == 3 ? TRIPS : top == 2 && second == 2 ? TWO_PAIR : top == 2 ? PAIR : HIGH;
        return pack(cat, Arrays.copyOf(order, n));
    }

    // ------------------------------------------------------------------ 카지노 홀덤 (딜러 상대)

    /** 딜러가 자격을 얻는지: 4 원 페어 이상. */
    public static boolean qualifies(int dealerScore) {
        int cat = category(dealerScore);
        return cat > PAIR || cat == PAIR && kicker(dealerScore, 0) >= 4;
    }

    /** 앤티 배당 (몇 배): 로열 100 · 스트레이트 플러시 20 · 포카드 10 · 풀하우스 3 · 플러시 2 · 그 밖 1. */
    public static int antePays(int playerScore) {
        return switch (named(playerScore)) {
            case ROYAL -> 100;
            case STRAIGHT_FLUSH -> 20;
            case QUADS -> 10;
            case FULL_HOUSE -> 3;
            case FLUSH -> 2;
            default -> 1;
        };
    }

    /** 배당표 줄 (안내판·규칙 글): {족보 종류, 배당}. */
    public static final int[][] PAYTABLE = {{ROYAL, 100}, {STRAIGHT_FLUSH, 20}, {QUADS, 10}, {FULL_HOUSE, 3}, {FLUSH, 2}, {STRAIGHT, 1}};

    /** 카지노 홀덤 결과. */
    public static final int C_FOLD = 0, C_NO_QUALIFY = 1, C_WIN = 2, C_PUSH = 3, C_LOSE = 4;

    public static int casinoOutcome(boolean called, int player, int dealer) {
        if (!called) return C_FOLD;
        if (!qualifies(dealer)) return C_NO_QUALIFY;
        return player > dealer ? C_WIN : player == dealer ? C_PUSH : C_LOSE;
    }

    /**
     * 카지노 홀덤에서 돌려받는 금액 (건 금액 포함). 콜은 앤티의 두 배.
     * 딜러가 자격이 없으면 앤티는 배당표대로, 콜은 그대로 돌려준다. 자격이 있고 이기면 앤티는 배당표, 콜은 1:1. 비기면 둘 다 돌려준다.
     */
    public static long casinoReturn(long ante, boolean called, int player, int dealer) {
        long call = ante * 2;
        return switch (casinoOutcome(called, player, dealer)) {
            case C_NO_QUALIFY -> ante + ante * antePays(player) + call;
            case C_WIN -> ante + ante * antePays(player) + call * 2;
            case C_PUSH -> ante + call;
            default -> 0;
        };
    }

    /** 늘 콜하는 경우를 포함한 최선의 전략에서 카지노 이익: 앤티의 약 2.16%. */
    public static final double CASINO_EDGE = 2.16;

    // ------------------------------------------------------------------ 팟

    /** 팟 하나: 금액과 가져갈 수 있는 자리들. */
    public record Pot(long amount, int[] eligible) {}

    /**
     * 판에 낸 칩(total)으로 메인 팟과 사이드 팟을 만든다. live 는 아직 폴드하지 않은 자리.
     * 폴드한 사람의 칩도 팟에 들어가지만 가져갈 수는 없다. 아무도 따라오지 않은 베팅은 낸 사람 혼자의 팟이 된다 (돌려받는다).
     */
    public static List<Pot> pots(long[] total, boolean[] live) {
        List<Pot> out = new ArrayList<>();
        long[] levels = new long[total.length];
        int n = 0;
        for (int i = 0; i < total.length; i++) if (live[i] && total[i] > 0) levels[n++] = total[i];
        long[] sorted = Arrays.stream(Arrays.copyOf(levels, n)).distinct().sorted().toArray();
        long prev = 0;
        for (long level : sorted) {
            long amount = 0;
            for (long t : total) amount += Math.max(0, Math.min(t, level) - prev);
            List<Integer> el = new ArrayList<>();
            for (int i = 0; i < total.length; i++) if (live[i] && total[i] >= level) el.add(i);
            out.add(new Pot(amount, el.stream().mapToInt(Integer::intValue).toArray()));
            prev = level;
        }
        long rest = 0;
        for (long t : total) rest += Math.max(0, t - prev);
        if (rest > 0) {
            if (out.isEmpty()) {
                // 모두 폴드한 판 (있을 수 없지만): 낸 만큼 돌려준다
                for (int i = 0; i < total.length; i++) if (total[i] > 0) out.add(new Pot(total[i], new int[]{i}));
            } else {
                // 가장 많이 건 사람이 일어나 버렸다: 아무도 따라오지 않은 몫은 그 사람에게 돌아간다 (남은 사람에게 덤으로 주지 않는다)
                for (int i = 0; i < total.length; i++) if (total[i] > prev) out.add(new Pot(total[i] - prev, new int[]{i}));
            }
        }
        return out;
    }

    /**
     * 팟을 나눠 자리마다 받는 금액. scores 는 자리마다 족보 점수 (겨루지 않는 자리는 아무 값). 한 팟에 가져갈 사람이 한 명뿐이면 그 사람.
     * 똑같으면 나누고, 남는 칩은 버튼 왼쪽(first 부터 시계 방향)에 가까운 사람부터 한 개씩.
     */
    public static long[] award(List<Pot> pots, int[] scores, int first) {
        long[] won = new long[scores.length];
        for (Pot p : pots) {
            if (p.eligible().length == 0) continue;
            int bestScore = Integer.MIN_VALUE;
            for (int s : p.eligible()) bestScore = Math.max(bestScore, p.eligible().length == 1 ? Integer.MAX_VALUE : scores[s]);
            List<Integer> winners = new ArrayList<>();
            for (int k = 0; k < scores.length; k++) {
                int s = Math.floorMod(first + k, scores.length);
                for (int e : p.eligible()) if (e == s && (p.eligible().length == 1 || scores[s] == bestScore)) winners.add(s);
            }
            long share = p.amount() / winners.size(), odd = p.amount() - share * winners.size();
            for (int w : winners) {
                won[w] += share + (odd > 0 ? 1 : 0);
                if (odd > 0) odd--;
            }
        }
        return won;
    }

    /** 수수료: 플랍을 본 판에서만 (pct %, 큰 블라인드 cap 배까지). 메인 팟부터 뺀다. 뺀 금액을 돌려준다. */
    public static long rake(List<Pot> pots, int pct, long cap) {
        if (pct <= 0 || pots.isEmpty()) return 0;
        long sum = 0;
        for (Pot p : pots) if (p.eligible().length > 1) sum += p.amount();
        long r = Math.min(cap, sum * pct / 100);
        long left = r;
        for (int i = 0; i < pots.size() && left > 0; i++) {
            Pot p = pots.get(i);
            if (p.eligible().length < 2) continue;
            long take = Math.min(left, p.amount());
            pots.set(i, new Pot(p.amount() - take, p.eligible()));
            left -= take;
        }
        return r - left;
    }

    // ------------------------------------------------------------------ 노리밋 베팅

    /** 동작. */
    public static final int FOLD = 0, CHECK = 1, CALL = 2, RAISE = 3, ALL_IN = 4;

    /**
     * 텍사스 홀덤 한 판의 베팅 상태 (노리밋). 자리 번호는 시계 방향으로 늘어난다.
     * 모자란 올인 레이즈(최소 레이즈보다 적게 올린 올인)는 이미 움직인 사람에게 다시 레이즈할 권리를 주지 않는다 (콜·폴드만).
     */
    public static final class Betting {
        public final int n;
        public final boolean[] live, allIn, acted, canRaise;
        public final long[] stack, bet, total;
        public long current, minRaise, bb;
        public int button, sbSeat = -1, bbSeat = -1, toAct = -1;
        /** 0 플랍 전, 1 플랍, 2 턴, 3 리버. */
        public int street;

        public Betting(int seats) {
            n = seats;
            live = new boolean[n];
            allIn = new boolean[n];
            acted = new boolean[n];
            canRaise = new boolean[n];
            stack = new long[n];
            bet = new long[n];
            total = new long[n];
        }

        /** 판을 시작한다: dealt 자리가 판에 들고 스택은 stacks, 블라인드를 낸다. 같이 할 사람이 둘 이상이어야 한다. */
        public void start(int buttonSeat, long smallBlind, long bigBlind, boolean[] dealt, long[] stacks) {
            Arrays.fill(bet, 0);
            Arrays.fill(total, 0);
            Arrays.fill(acted, false);
            Arrays.fill(canRaise, true);
            for (int i = 0; i < n; i++) {
                live[i] = dealt[i] && stacks[i] > 0;
                stack[i] = live[i] ? stacks[i] : 0;
                allIn[i] = false;
            }
            button = buttonSeat;
            bb = bigBlind;
            street = 0;
            int players = liveCount();
            sbSeat = players == 2 ? button : nextLive(button);
            bbSeat = nextLive(sbSeat);
            post(sbSeat, smallBlind);
            post(bbSeat, bigBlind);
            current = bigBlind;
            minRaise = bigBlind;
            toAct = findNext(bbSeat);
        }

        private void post(int s, long amount) {
            long a = Math.min(amount, stack[s]);
            stack[s] -= a;
            bet[s] += a;
            total[s] += a;
            if (stack[s] == 0) allIn[s] = true;
        }

        public int liveCount() {
            int c = 0;
            for (boolean l : live) if (l) c++;
            return c;
        }

        /** 아직 움직일 수 있는(폴드도 올인도 아닌) 사람 수. */
        public int activeCount() {
            int c = 0;
            for (int i = 0; i < n; i++) if (live[i] && !allIn[i]) c++;
            return c;
        }

        public int nextLive(int from) {
            for (int k = 1; k <= n; k++) {
                int s = Math.floorMod(from + k, n);
                if (live[s]) return s;
            }
            return from;
        }

        /** 이 자리가 이번 베팅 줄에서 더 움직여야 하는지. */
        public boolean needsAction(int s) {
            if (!live[s] || allIn[s]) return false;
            if (bet[s] < current) return true;
            if (acted[s]) return false;
            for (int j = 0; j < n; j++) if (j != s && live[j] && !allIn[j]) return true;
            return false;
        }

        /** from 다음 자리부터 시계 방향으로 움직일 사람 (없으면 -1). 한 명만 남았으면 -1. */
        public int findNext(int from) {
            if (liveCount() <= 1) return -1;
            for (int k = 1; k <= n; k++) {
                int s = Math.floorMod(from + k, n);
                if (needsAction(s)) return s;
            }
            return -1;
        }

        public long toCall(int s) {
            return Math.max(0, Math.min(current - bet[s], stack[s]));
        }

        public boolean canCheck(int s) {
            return bet[s] >= current;
        }

        /** 레이즈(베팅)할 수 있는지: 레이즈 권리가 있고 콜하고도 칩이 남아야 한다. */
        public boolean mayRaise(int s) {
            return live[s] && !allIn[s] && canRaise[s] && stack[s] > current - bet[s];
        }

        /** 레이즈 목표 금액 (이번 줄에 낸 총액) 의 최소: 올인이 그보다 적으면 올인 금액. */
        public long minRaiseTo(int s) {
            return Math.min(current + minRaise, maxRaiseTo(s));
        }

        public long maxRaiseTo(int s) {
            return bet[s] + stack[s];
        }

        /** 팟 크기 레이즈 목표: 콜한 뒤의 팟만큼 더. pot 은 앞 줄까지 모인 팟. */
        public long potRaiseTo(int s, long pot) {
            long onTable = 0;
            for (long b : bet) onTable += b;
            long after = pot + onTable + (current - bet[s]);
            return Math.max(minRaiseTo(s), Math.min(maxRaiseTo(s), current + after));
        }

        /**
         * 자리 s 의 동작. RAISE 는 to 가 이번 줄에 낼 총액, 나머지는 to 를 쓰지 않는다. 할 수 없는 동작이면 false (상태는 그대로).
         * 끝나면 toAct 가 다음 사람 (이번 줄이 끝났으면 -1).
         */
        public boolean act(int s, int action, long to) {
            if (s != toAct || !live[s] || allIn[s]) return false;
            switch (action) {
                case FOLD -> live[s] = false;
                case CHECK -> {
                    if (!canCheck(s)) return false;
                }
                case CALL -> {
                    long a = toCall(s);
                    if (a <= 0) break;
                    move(s, a);
                }
                case RAISE, ALL_IN -> {
                    long target = action == ALL_IN ? maxRaiseTo(s) : to;
                    if (target <= current) {
                        if (action != ALL_IN) return false;
                        move(s, stack[s]);   // 콜할 만큼도 없는 올인 = 올인 콜
                        break;
                    }
                    if (!mayRaise(s) || target > maxRaiseTo(s)) return false;
                    boolean allInTarget = target == maxRaiseTo(s);
                    if (target < current + minRaise && !allInTarget) return false;
                    long inc = target - current;
                    if (inc >= minRaise) {
                        minRaise = inc;
                        for (int j = 0; j < n; j++) if (j != s) {
                            acted[j] = false;
                            canRaise[j] = true;
                        }
                    } else {
                        for (int j = 0; j < n; j++) if (j != s) {
                            if (acted[j]) canRaise[j] = false;
                            acted[j] = false;
                        }
                    }
                    current = target;
                    move(s, target - bet[s]);
                }
                default -> {
                    return false;
                }
            }
            acted[s] = true;
            toAct = findNext(s);
            return true;
        }

        private void move(int s, long a) {
            a = Math.min(a, stack[s]);
            stack[s] -= a;
            bet[s] += a;
            total[s] += a;
            if (stack[s] == 0) allIn[s] = true;
        }

        /** 자리를 떠나거나 접속이 끊긴 사람: 차례가 아니어도 폴드. 차례였으면 다음 사람으로. */
        public void forceFold(int s) {
            if (!live[s]) return;
            live[s] = false;
            acted[s] = true;
            if (toAct == s || liveCount() <= 1) toAct = findNext(s);
            else if (toAct >= 0 && !needsAction(toAct)) toAct = findNext(toAct);
        }

        /** 이번 줄이 끝났는지 (차례가 없다). */
        public boolean streetDone() {
            return toAct < 0;
        }

        /** 더 베팅할 수 없는지: 한 명만 남았거나, 움직일 수 있는 사람이 한 명 이하이고 모두 맞췄다. */
        public boolean closed() {
            if (liveCount() <= 1) return true;
            if (activeCount() >= 2) return false;
            for (int i = 0; i < n; i++) if (needsAction(i)) return false;
            return true;
        }

        /** 다음 줄 (플랍·턴·리버): 베팅을 팟으로 모으고 버튼 왼쪽부터. 더 베팅할 수 없으면 toAct = -1. */
        public void nextStreet() {
            Arrays.fill(bet, 0);
            Arrays.fill(acted, false);
            Arrays.fill(canRaise, true);
            current = 0;
            minRaise = bb;
            street++;
            toAct = activeCount() >= 2 ? findNext(button) : -1;
        }

        /** 지금까지 모인 팟 (이번 줄 베팅 제외). */
        public long collected() {
            long p = 0;
            for (int i = 0; i < n; i++) p += total[i] - bet[i];
            return p;
        }

        public long potTotal() {
            long p = 0;
            for (long t : total) p += t;
            return p;
        }
    }

    // ------------------------------------------------------------------ 카드 묶음

    /** 새로 섞은 한 벌. */
    public static List<Integer> shuffled(Random rng) {
        List<Integer> out = new ArrayList<>(DECK);
        for (int c = 0; c < DECK; c++) out.add(c);
        for (int i = out.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int t = out.get(i);
            out.set(i, out.get(j));
            out.set(j, t);
        }
        return out;
    }

    // ------------------------------------------------------------------ 테이블 규칙

    public static final int OPT_BLINDS = 0, OPT_BUYIN_MIN = 1, OPT_BUYIN_MAX = 2, OPT_TURN = 3, OPT_RAKE = 4, OPT_CASINO = 5, OPT_ANTE_MIN = 6, OPT_ANTE_MAX = 7;
    public static final String[] OPT_IDS = {"blinds", "buyin_min", "buyin_max", "turn", "rake", "casino", "ante_min", "ante_max"};
    public static final int OPTIONS = OPT_IDS.length;
    /** 블라인드 10 / 20, 바이인 큰 블라인드 20 ~ 100 배, 차례 30초, 수수료 없음, 딜러 상대 허용, 앤티 10 ~ 1,000. */
    public static final int[] OPT_COUNT = {5, 3, 3, 5, 4, 2, 4, 4};
    public static final int[] DEFAULTS = {1, 1, 1, 2, 0, 0, 1, 1};
    public static final long[] SMALL = {2, 10, 50, 100, 200}, BIG = {4, 20, 100, 200, 400};
    public static final int[] BUYIN_MIN_BB = {10, 20, 40}, BUYIN_MAX_BB = {50, 100, 200};
    public static final int[] TURN_SECS = {15, 20, 30, 45, 60};
    public static final int[] RAKE_PCT = {0, 1, 3, 5};
    /** 수수료 한도: 큰 블라인드의 몇 배. */
    public static final int RAKE_CAP_BB = 5;
    public static final long[] ANTE_MIN = {2, 10, 50, 200}, ANTE_MAX = {200, 1000, 2000, 10_000};

    public static final class Config {
        private final int[] o;

        public Config(int[] values) {
            o = new int[OPTIONS];
            for (int i = 0; i < OPTIONS; i++) {
                int v = values != null && i < values.length ? values[i] : DEFAULTS[i];
                o[i] = v >= 0 && v < OPT_COUNT[i] ? v : DEFAULTS[i];
            }
        }

        public static Config defaults() {
            return new Config(DEFAULTS);
        }

        public int get(int opt) {
            return o[opt];
        }

        public int[] values() {
            return o.clone();
        }

        public Config with(int opt, int value) {
            int[] v = o.clone();
            v[opt] = Math.floorMod(value, OPT_COUNT[opt]);
            return new Config(v);
        }

        public long sb() {
            return SMALL[o[OPT_BLINDS]];
        }

        public long bb() {
            return BIG[o[OPT_BLINDS]];
        }

        public long minBuyIn() {
            return bb() * BUYIN_MIN_BB[o[OPT_BUYIN_MIN]];
        }

        public long maxBuyIn() {
            return Math.max(minBuyIn(), bb() * BUYIN_MAX_BB[o[OPT_BUYIN_MAX]]);
        }

        public int turnTicks() {
            return TURN_SECS[o[OPT_TURN]] * 20;
        }

        public int rakePct() {
            return RAKE_PCT[o[OPT_RAKE]];
        }

        public boolean casino() {
            return o[OPT_CASINO] == 0;
        }

        public long anteMin() {
            return ANTE_MIN[o[OPT_ANTE_MIN]];
        }

        public long anteMax() {
            return Math.max(anteMin(), ANTE_MAX[o[OPT_ANTE_MAX]]);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Config c && Arrays.equals(o, c.o);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(o);
        }
    }
}
