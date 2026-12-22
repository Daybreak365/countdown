package dev.newyear.countdown.casino;

import java.util.UUID;

/** 사람들의 칩이 올라가는 테이블·기계 (블록 엔티티). */
public interface ChipHolder {
    /** 아직 정산되지 않아 이 사람에게 돌아갈 수 있는 칩 (걸어 둔 칩, 포커 자리의 칩). */
    long chipsOf(UUID id);
}
