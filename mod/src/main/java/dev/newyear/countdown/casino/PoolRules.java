package dev.newyear.countdown.casino;

/** 8볼 규칙 (한 번 친 결과의 판정). 처음 온 사람도 바로 할 수 있게 구멍을 미리 부르지 않고, 쿠션에 꼭 닿아야 하는 반칙도 없다. */
public final class PoolRules {
    private PoolRules() {}

    /** 공 무리: 아직 안 정함, 단색 1 ~ 7, 줄무늬 9 ~ 15. */
    public static final int OPEN = 0, SOLID = 1, STRIPE = 2;
    /** 반칙의 까닭: 없음, 큐볼이 빠짐, 아무 공도 못 맞힘, 남의 공이나 8번을 먼저 맞힘, 시간이 다 됨. */
    public static final int CLEAN = 0, SCRATCH = 1, MISSED = 2, WRONG = 3, TIME = 4;

    /** foul = 반칙, again = 이어서 친다, group = 친 사람의 무리 (이번에 정해졌으면 새 값), won = 친 사람이 이김, lost = 짐, spot = 8번을 다시 놓는다. */
    public record Verdict(int foul, boolean again, int group, boolean won, boolean lost, boolean spot) {}

    public static int group(int ball) {
        return ball == PoolSim.CUE || ball == PoolSim.EIGHT ? OPEN : ball < PoolSim.EIGHT ? SOLID : STRIPE;
    }

    /** 이 무리의 공이 테이블에 몇 개 남았는지. */
    public static int left(boolean[] on, int group) {
        int n = 0;
        for (int b = 1; b < PoolSim.BALLS; b++) if (on[b] && group(b) == group) n++;
        return n;
    }

    /** 지금 이 공을 먼저 맞혀도 되는지. */
    public static boolean legal(boolean[] on, int group, int ball) {
        if (ball == PoolSim.CUE) return false;
        if (group == OPEN) return ball != PoolSim.EIGHT;
        return left(on, group) == 0 ? ball == PoolSim.EIGHT : group(ball) == group;
    }

    /** @param on 치기 전 테이블에 있던 공, group 친 사람의 무리, breaking 처음 치기 */
    public static Verdict judge(boolean[] on, int group, boolean breaking, PoolSim.Run run) {
        boolean scratch = run.sunk.contains(PoolSim.CUE), eight = run.sunk.contains(PoolSim.EIGHT);
        int foul = scratch ? SCRATCH : run.first < 0 ? MISSED : !breaking && !legal(on, group, run.first) ? WRONG : CLEAN;
        if (eight) {
            if (breaking) return new Verdict(foul, foul == CLEAN, OPEN, false, false, true);
            boolean won = foul == CLEAN && group != OPEN && left(on, group) == 0;
            return new Verdict(foul, false, group, won, !won, false);
        }
        int next = group, mine = 0;
        for (int b : run.sunk) {
            if (b == PoolSim.CUE) continue;
            // 무리는 처음 치기 뒤에, 반칙 없이 처음 넣은 공으로 정한다
            if (next == OPEN && !breaking && foul == CLEAN) next = group(b);
            if (breaking || next == OPEN || group(b) == next) mine++;
        }
        return new Verdict(foul, foul == CLEAN && mine > 0, next, false, false, false);
    }
}
