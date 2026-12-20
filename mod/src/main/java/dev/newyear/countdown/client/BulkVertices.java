package dev.newyear.countdown.client;

/** 엔티티 형식(36바이트) 정점 여러 개를 한 번에 써넣을 수 있는 정점 버퍼. BufferBuilderMixin 이 바닐라 BufferBuilder 에 붙인다. */
public interface BulkVertices {
    /** 엔티티 형식 정점 하나의 바이트 수: 위치 12, 색 4, uv 8, 오버레이 4, 밝기 4, 법선 4. */
    int BYTES = 36;

    /** 정점 count 개 자리를 잡고 그 주소를 준다. 부르는 쪽이 모두 채워야 한다. 엔티티 형식이 아니면 0 (하나씩 넣어야 한다). */
    long newyearcountdown$reserve(int count);
}
