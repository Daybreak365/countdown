package dev.newyear.countdown.omikuji;

import java.util.Random;

/**
 * 상자에 담긴 종이 더미. 종이마다 운세·번호·글(seed)이 손을 넣기 전에 이미 적혀 있고, 고른 종이가 그대로 펼쳐진다.
 * 내용은 서버만 안다: 클라이언트에는 장수와 놓인 모습의 시드만 보낸다.
 * 종이는 한 장 한 장 따로 정하므로, 어느 종이를 고르든 등급 확률은 {@link Fortunes#pick} 그대로다.
 */
public final class OmikujiPile {
    public static final int SIZE = 120;

    /** @param seed 종이에 적힌 글을 정하는 값 ({@link OmikujiTexts}). 0 은 이 값이 없던 옛 기록이라 쓰지 않는다. */
    public record Slip(int result, int number, int seed) {}

    private final Slip[] slips = new Slip[SIZE];

    public OmikujiPile(Random random) {
        for (int i = 0; i < SIZE; i++) {
            int seed = random.nextInt();
            slips[i] = new Slip(Fortunes.pick(random), 1 + random.nextInt(100), seed == 0 ? 1 : seed);
        }
    }

    public boolean has(int index) {
        return index >= 0 && index < SIZE;
    }

    public Slip get(int index) {
        return slips[index];
    }
}
