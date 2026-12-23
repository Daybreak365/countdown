package dev.newyear.countdown.casino;

import java.util.Arrays;

/**
 * 섯다 한 판의 베팅 (순수 계산): 누가 얼마를 냈고, 누구 차례이고, 무엇을 할 수 있는지.
 * 가장 적게 가진 사람의 칩에 맞춘 한도(cap)가 있어, 칩이 모자라 따로 나누는 판이 생기지 않는다.
 */
public final class SeotdaBets {
    /** 다이, 체크, 콜, 삥(판돈만큼), 따당(앞 사람의 두 배), 하프(판의 절반), 올인(한도까지). */
    public static final int DIE = 0, CHECK = 1, CALL = 2, PPING = 3, DDADANG = 4, HALF = 5, ALLIN = 6;
    /** 한 번의 베팅에서 올릴 수 있는 횟수. */
    public static final int RAISES = 4;

    public final int n;
    public final boolean[] live, acted;
    /** 이번 판에 낸 칩, 이번 베팅에서 낸 칩. */
    public final long[] paid, street;
    public long ante, cap, pot;
    public int raises, turn = -1;

    public SeotdaBets(int n) {
        this.n = n;
        live = new boolean[n];
        acted = new boolean[n];
        paid = new long[n];
        street = new long[n];
    }

    public void start(boolean[] in, long ante, long cap) {
        this.ante = ante;
        this.cap = Math.max(ante, cap);
        pot = 0;
        for (int i = 0; i < n; i++) {
            live[i] = in[i];
            paid[i] = in[i] ? ante : 0;
            pot += paid[i];
        }
        turn = -1;
    }

    public int alive() {
        int c = 0;
        for (boolean b : live) if (b) c++;
        return c;
    }

    private long top() {
        long t = 0;
        for (int i = 0; i < n; i++) if (live[i]) t = Math.max(t, paid[i]);
        return t;
    }

    public long toCall(int i) {
        return top() - paid[i];
    }

    /** 새 베팅을 first 부터 시작한다. 모두 한도까지 냈으면 베팅할 것이 없다 (turn = -1). */
    public void street(int first) {
        Arrays.fill(street, 0);
        Arrays.fill(acted, false);
        raises = 0;
        turn = alive() < 2 || top() >= cap ? -1 : live[first] ? first : next(first);
    }

    private int next(int from) {
        for (int k = 1; k <= n; k++) {
            int i = (from + k) % n;
            if (live[i]) return i;
        }
        return -1;
    }

    /** 이 동작으로 자리 i 가 더 내는 칩, 할 수 없으면 -1. */
    public long cost(int i, int action) {
        if (i < 0 || i != turn) return -1;
        long call = toCall(i), left = cap - paid[i], raise;
        switch (action) {
            case DIE -> {
                return 0;
            }
            case CHECK -> {
                return call == 0 ? 0 : -1;
            }
            case CALL -> {
                return call > 0 ? call : -1;
            }
            case PPING -> raise = call == 0 && raises == 0 ? ante : -1;
            case DDADANG -> raise = call > 0 ? call * 2 : -1;
            case HALF -> raise = call + (pot + call) / 2;
            case ALLIN -> raise = left;
            default -> {
                return -1;
            }
        }
        if (raise <= call || raises >= RAISES || call >= left) return -1;
        return action != ALLIN && raise >= left ? -1 : raise;   // 한도에 닿는 만큼 올리는 것은 올인 하나로
    }

    /** 할 수 있는 동작 (다이는 늘 처음). */
    public int[] actions(int i) {
        int[] out = new int[7];
        int c = 0;
        for (int a = DIE; a <= ALLIN; a++) if (cost(i, a) >= 0) out[c++] = a;
        return Arrays.copyOf(out, c);
    }

    /** 자리 i 가 action 을 한다: 낸 칩을 더하고 다음 차례로. 베팅이 끝나면 turn = -1. */
    public long act(int i, int action) {
        long cost = cost(i, action);
        if (cost < 0) return -1;
        acted[i] = true;
        if (action == DIE) live[i] = false;
        paid[i] += cost;
        street[i] += cost;
        pot += cost;
        if (action >= PPING) {
            raises++;
            for (int k = 0; k < n; k++) if (k != i) acted[k] = false;
        }
        int nx = alive() < 2 ? -1 : next(i);
        turn = -1;
        for (int k = 0; k < n && nx >= 0; k++) {
            if (!acted[nx] || toCall(nx) > 0) {
                turn = nx;
                break;
            }
            nx = next(nx);
        }
        return cost;
    }
}
