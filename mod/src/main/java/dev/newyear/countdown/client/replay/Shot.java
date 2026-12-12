package dev.newyear.countdown.client.replay;

/**
 * 장면 하나의 카메라: 시작~끝 동안 어디서 어디를 보는지.
 * 세 가지 움직임이 있다: 두 점 사이를 부드럽게 미는 달리, 한 점을 도는 궤도, 사람을 따라가는 팔로.
 * 보는 곳은 고정 점, 오르는 포탄, 사람 중 하나. 땅에 선 카메라는 손으로 든 듯 살짝 흔들린다.
 */
final class Shot {
    enum Kind {
        /** 관중 뒤에서 하늘을 보며 천천히 밀고 들어감. */
        WIDE,
        /** 사람 옆 무릎 높이에서 올려다봄. */
        LOW,
        /** 하늘의 큰 불꽃 둘레를 천천히 돎. */
        SKY_ORBIT,
        /** 관중 뒤 땅에서 높이 솟으며 물러나 전체를 드러냄. */
        RISE,
        /** 사람 어깨 너머로 하늘. */
        OTS,
        /** 스파클러를 든 사람 앞(인물). */
        PORTRAIT,
        /** 발사대 옆에서 오르는 포탄을 따라 올려다봄. */
        TRACK,
        /** 높이서 관중을 내려다봄. */
        TOP,
        /** 발사대 아래에서 머리 위로 터지는 불꽃. */
        SITE
    }

    final Kind kind;
    double start, end;

    // 달리
    final double[] p0 = new double[3], p1 = new double[3];
    final double[] l0 = new double[3], l1 = new double[3];
    float fov0 = 70, fov1 = 70;

    // 궤도
    boolean orbit;
    double cx, cy, cz, radius, height, a0, w;

    // 팔로: 사람 기준 상대 자리
    ReplayScene.Puppet subject;
    final double[] rel0 = new double[3], rel1 = new double[3], look = new double[3];

    // 오르는 포탄을 보며
    ReplayScene.ShellAt follow;

    double shake;
    private final double ph1, ph2, ph3, ph4;

    Shot(Kind kind, double start, double end, java.util.Random rng) {
        this.kind = kind;
        this.start = start;
        this.end = end;
        ph1 = rng.nextDouble() * 6.283;
        ph2 = rng.nextDouble() * 6.283;
        ph3 = rng.nextDouble() * 6.283;
        ph4 = rng.nextDouble() * 6.283;
    }

    private static double smooth(double u) {
        u = Math.max(0, Math.min(1, u));
        return u * u * (3 - 2 * u);
    }

    private final double[] tmp = new double[4];
    private final double[] head = new double[3];

    /** 시각 t 의 카메라. out: x y z yaw pitch fov */
    void pose(double t, ReplayScene scene, double[] out) {
        double span = Math.max(0.1, end - start);
        double u = (t - start) / span;
        double e = smooth(u);
        double x, y, z, lx, ly, lz;
        if (orbit) {
            double a = a0 + w * (t - start);
            x = cx + Math.cos(a) * radius;
            y = height;
            z = cz + Math.sin(a) * radius;
            lx = l0[0];
            ly = l0[1];
            lz = l0[2];
        } else if (subject != null) {
            scene.where(subject, t, tmp);
            x = tmp[0] + rel0[0] + (rel1[0] - rel0[0]) * e;
            y = tmp[1] + rel0[1] + (rel1[1] - rel0[1]) * e;
            z = tmp[2] + rel0[2] + (rel1[2] - rel0[2]) * e;
            lx = tmp[0] + look[0];
            ly = tmp[1] + look[1];
            lz = tmp[2] + look[2];
            if (kind == Kind.OTS) {
                // 어깨 너머: 보는 곳은 하늘의 점(l0) 쪽
                lx = l0[0];
                ly = l0[1];
                lz = l0[2];
            }
        } else {
            x = p0[0] + (p1[0] - p0[0]) * e;
            y = p0[1] + (p1[1] - p0[1]) * e;
            z = p0[2] + (p1[2] - p0[2]) * e;
            lx = l0[0] + (l1[0] - l0[0]) * e;
            ly = l0[1] + (l1[1] - l0[1]) * e;
            lz = l0[2] + (l1[2] - l0[2]) * e;
        }
        if (follow != null) {
            // 오르는 포탄을 조금 앞서 보다가, 터지면 터진 자리
            double s = t - follow.start();
            follow.shell().liftPos(Math.min(s + 0.15, follow.shell().tBreak), head);
            double k = Math.max(0, Math.min(1, (t - follow.burst() + 0.2) / 0.6));
            lx = head[0] + (follow.shell().burstX() - head[0]) * k;
            ly = head[1] + (follow.shell().burstY() - head[1]) * k;
            lz = head[2] + (follow.shell().burstZ() - head[2]) * k;
        }
        double fov = fov0 + (fov1 - fov0) * e;
        double dx = lx - x, dy = ly - y, dz = lz - z;
        double h = Math.sqrt(dx * dx + dz * dz);
        double yaw = Math.toDegrees(Math.atan2(-dx, dz));
        double pitch = -Math.toDegrees(Math.atan2(dy, Math.max(1e-6, h)));
        if (shake > 0) {
            // 손으로 든 카메라: 주기가 겹치지 않는 느린 사인 몇 개
            yaw += shake * (0.32 * Math.sin(1.13 * t + ph1) + 0.17 * Math.sin(2.71 * t + ph2));
            pitch += shake * (0.24 * Math.sin(1.37 * t + ph3) + 0.12 * Math.sin(3.07 * t + ph4));
            y += shake * 0.02 * Math.sin(0.9 * t + ph2);
        }
        out[0] = x;
        out[1] = y;
        out[2] = z;
        out[3] = yaw;
        out[4] = Math.max(-89.5, Math.min(89.5, pitch));
        out[5] = fov;
    }
}
