package dev.newyear.countdown.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 상자 안에 겹겹이 쌓인 접힌 종이들. 손으로 쓸면 가까운 종이가 밀리고 돌아가며, 위에 있던 종이가 비켜서 밑에 깔린 종이가 드러난다.
 * 좌표는 상자 그림의 단위(왼쪽 위가 0,0). 그리기와 상관없는 계산만 한다.
 */
final class OmikujiHeap {
    static final float W = 320, H = 184, RIM = 12;
    static final float SLIP_W = 40, SLIP_H = 14;
    /** 손바닥이 닿는 반지름. */
    static final float HAND = 30;
    private static final float MAX_SPEED = 420;

    static final class Slip {
        final int index;      // 서버가 아는 종이 번호
        final int look;       // 종이 생김새
        float x, y, angle;
        float vx, vy, spin;

        Slip(int index, int look) {
            this.index = index;
            this.look = look;
        }
    }

    /** 아래에 깔린 것부터 위에 있는 것까지. */
    final List<Slip> slips = new ArrayList<>();
    private final Random random;
    private float stirred;

    OmikujiHeap(int seed, int count) {
        random = new Random(seed);
        for (int i = 0; i < count; i++) {
            Slip s = new Slip(i, random.nextInt(1 << 16));
            s.x = RIM + SLIP_W / 2 + random.nextFloat() * (W - 2 * RIM - SLIP_W);
            s.y = RIM + SLIP_W / 2 + random.nextFloat() * (H - 2 * RIM - SLIP_W);
            s.angle = (float) (random.nextFloat() * Math.PI * 2);
            slips.add(s);
            keepInside(s);
        }
        java.util.Collections.shuffle(slips, random);
    }

    /** (x, y) 에서 손을 (dx, dy) 만큼 쓸었다. dt 는 그동안 걸린 초. 돌려주는 값은 움직인 종이 수. */
    int stir(float x, float y, float dx, float dy, float dt) {
        float dist = (float) Math.hypot(dx, dy);
        if (dist < 0.01f) return 0;
        float speed = Math.min(MAX_SPEED, dist / Math.max(dt, 1f / 240)), ux = dx / dist, uy = dy / dist;
        int moved = 0, n = slips.size();
        for (int i = 0; i < n; i++) {
            Slip s = slips.get(i);
            // 손이 지나간 선분에서 종이까지
            float t = Math.max(0, Math.min(dist, (s.x - (x - dx)) * ux + (s.y - (y - dy)) * uy));
            float ox = s.x - (x - dx + ux * t), oy = s.y - (y - dy + uy * t);
            float d = (float) Math.hypot(ox, oy);
            if (d >= HAND) continue;
            float near = 1 - d / HAND;
            float depth = 0.25f + 0.75f * i / Math.max(1, n - 1);    // 밑에 깔린 종이는 덜 밀린다
            float push = speed * near * depth;
            float side = ux * oy - uy * ox;                           // 손의 왼쪽·오른쪽으로 갈라진다
            float away = push * 0.55f / Math.max(4, d);
            s.vx = mix(s.vx, ux * push * 0.8f + ox * away, 0.6f);
            s.vy = mix(s.vy, uy * push * 0.8f + oy * away, 0.6f);
            s.spin = mix(s.spin, Math.signum(side) * push / 34, 0.5f);
            moved++;
        }
        // 뒤적일수록 위아래가 섞인다
        stirred += dist * 0.12f;
        while (stirred >= 1) {
            stirred -= 1;
            churn(x, y);
        }
        return moved;
    }

    /** 손 밑의 종이 하나를 더미 속 다른 깊이로 옮긴다. */
    private void churn(float x, float y) {
        for (int tries = 0; tries < 6; tries++) {
            int i = random.nextInt(slips.size());
            Slip s = slips.get(i);
            if (Math.hypot(s.x - x, s.y - y) > HAND) continue;
            slips.remove(i);
            slips.add(random.nextInt(slips.size() + 1), s);
            return;
        }
    }

    void step(float dt) {
        float keep = (float) Math.pow(0.004, dt);
        for (Slip s : slips) {
            s.x += s.vx * dt;
            s.y += s.vy * dt;
            s.angle += s.spin * dt;
            s.vx *= keep;
            s.vy *= keep;
            s.spin *= keep;
            keepInside(s);
        }
    }

    /** 기울어진 종이의 네 귀퉁이까지 상자 안에 있게 한다. */
    private static void keepInside(Slip s) {
        float c = (float) Math.abs(Math.cos(s.angle)), n = (float) Math.abs(Math.sin(s.angle));
        float hx = (SLIP_W * c + SLIP_H * n) / 2, hy = (SLIP_W * n + SLIP_H * c) / 2;
        float x = Math.max(RIM + hx, Math.min(W - RIM - hx, s.x)), y = Math.max(RIM + hy, Math.min(H - RIM - hy, s.y));
        if (x != s.x) s.vx *= -0.3f;
        if (y != s.y) s.vy *= -0.3f;
        s.x = x;
        s.y = y;
    }

    /** (x, y) 에서 맨 위에 보이는 종이. 없으면 null. */
    Slip at(float x, float y) {
        for (int i = slips.size() - 1; i >= 0; i--) {
            Slip s = slips.get(i);
            float dx = x - s.x, dy = y - s.y, c = (float) Math.cos(s.angle), n = (float) Math.sin(s.angle);
            if (Math.abs(dx * c + dy * n) <= SLIP_W / 2 && Math.abs(dy * c - dx * n) <= SLIP_H / 2) return s;
        }
        return null;
    }

    void take(Slip s) {
        slips.remove(s);
    }

    /** 도로 넣은 종이는 더미 맨 위에 놓인다. */
    void putBack(Slip s) {
        s.vx = s.vy = 0;
        s.spin = (random.nextFloat() - 0.5f) * 5;
        keepInside(s);
        slips.add(s);
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
