package dev.newyear.countdown.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.newyear.countdown.omikuji.OmikujiPile;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OmikujiHeapTest {
    private static final float DT = 1 / 60f;

    /** 상자 안을 이리저리 쓸어 본다. */
    private static void rummage(OmikujiHeap heap, Random r, int strokes) {
        float x = 160, y = 90;
        for (int i = 0; i < strokes; i++) {
            float dx = (r.nextFloat() - 0.5f) * 60, dy = (r.nextFloat() - 0.5f) * 60;
            x = Math.max(0, Math.min(OmikujiHeap.W, x + dx));
            y = Math.max(0, Math.min(OmikujiHeap.H, y + dy));
            heap.stir(x, y, dx, dy, DT);
            heap.step(DT);
        }
    }

    @Test
    void slipsStayInTheBoxAndNoneIsLost() {
        OmikujiHeap heap = new OmikujiHeap(4, OmikujiPile.SIZE);
        rummage(heap, new Random(5), 3000);
        Set<Integer> seen = new HashSet<>();
        for (OmikujiHeap.Slip s : heap.slips) {
            seen.add(s.index);
            for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) {
                float px = sx * OmikujiHeap.SLIP_W / 2, py = sy * OmikujiHeap.SLIP_H / 2;
                double c = Math.cos(s.angle), n = Math.sin(s.angle), x = s.x + px * c - py * n, y = s.y + px * n + py * c, e = 0.01;
                assertTrue(x >= OmikujiHeap.RIM - e && x <= OmikujiHeap.W - OmikujiHeap.RIM + e, "x " + x);
                assertTrue(y >= OmikujiHeap.RIM - e && y <= OmikujiHeap.H - OmikujiHeap.RIM + e, "y " + y);
            }
        }
        assertEquals(OmikujiPile.SIZE, seen.size());
    }

    /** 손 가까이의 종이는 손이 가는 쪽으로 밀리고, 먼 종이는 그대로다. 손을 멈추면 곧 멎는다. */
    @Test
    void stirringPushesNearbySlips() {
        OmikujiHeap heap = new OmikujiHeap(6, OmikujiPile.SIZE);
        float before = 0, after = 0;
        Set<OmikujiHeap.Slip> near = new HashSet<>();
        for (OmikujiHeap.Slip s : heap.slips) if (Math.hypot(s.x - 160, s.y - 90) < OmikujiHeap.HAND * 0.8) near.add(s);
        assertTrue(near.size() >= 4);
        for (OmikujiHeap.Slip s : near) before += s.x;
        float[] far = heap.slips.stream().filter(s -> s.x < 60).map(s -> new float[] {s.x, s.y}).findFirst().orElseThrow();
        OmikujiHeap.Slip farSlip = heap.slips.stream().filter(s -> s.x == far[0] && s.y == far[1]).findFirst().orElseThrow();
        assertTrue(heap.stir(168, 90, 8, 0, DT) >= near.size());
        for (int i = 0; i < 90; i++) heap.step(DT);
        for (OmikujiHeap.Slip s : near) {
            after += s.x;
            assertTrue(Math.hypot(s.vx, s.vy) < 2, "멎는다");
        }
        assertTrue(after / near.size() > before / near.size() + 5, "밀린 거리 " + (after - before) / near.size());
        assertEquals(far[0], farSlip.x);
        assertEquals(far[1], farSlip.y);
    }

    /** 뒤적이면 밑에 깔려 있던 종이도 드러나 집을 수 있게 된다. */
    @Test
    void rummagingUncoversBuriedSlips() {
        OmikujiHeap heap = new OmikujiHeap(7, OmikujiPile.SIZE);
        Set<Integer> first = visible(heap), all = new HashSet<>(first);
        Random r = new Random(8);
        for (int i = 0; i < 60; i++) {
            rummage(heap, r, 40);
            all.addAll(visible(heap));
        }
        assertTrue(first.size() < OmikujiPile.SIZE, "처음엔 가려진 종이가 있다");
        assertEquals(OmikujiPile.SIZE, all.size());
    }

    private static Set<Integer> visible(OmikujiHeap heap) {
        Set<Integer> out = new HashSet<>();
        for (float x = 0; x < OmikujiHeap.W; x += 2) for (float y = 0; y < OmikujiHeap.H; y += 2) {
            OmikujiHeap.Slip s = heap.at(x, y);
            if (s != null) out.add(s.index);
        }
        return out;
    }

    @Test
    void theTopSlipIsPickedAndCanGoBack() {
        OmikujiHeap heap = new OmikujiHeap(9, OmikujiPile.SIZE);
        OmikujiHeap.Slip top = heap.slips.getLast();
        assertSame(top, heap.at(top.x, top.y));
        heap.take(top);
        assertEquals(OmikujiPile.SIZE - 1, heap.slips.size());
        heap.putBack(top);
        assertSame(top, heap.at(top.x, top.y));
        assertNull(heap.at(2, 2), "테두리에는 종이가 없다");
    }
}
