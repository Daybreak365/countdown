package dev.newyear.countdown.client.decor;

import net.minecraft.core.Direction;
import org.joml.Vector3f;

/** 판의 좌표계: x = 보는 사람 오른쪽, y = 판의 위쪽, z = 보는 사람 쪽. 벽·천장·바닥에 붙는 것을 같은 코드로 그린다. */
record Frame(float ox, float oy, float oz, Vector3f right, Vector3f up, Vector3f out) {
    /** 블록 한 칸에서 face 를 보는 판. 원점은 판의 왼쪽 아래 뒤 구석 (블록 단위 0~1). */
    static Frame block(Direction face) {
        Vector3f o = new Vector3f(face.getUnitVec3f()), u, r;
        if (face.getAxis().isVertical()) {
            r = new Vector3f(1, 0, 0);
            u = new Vector3f(0, 0, face == Direction.UP ? -1 : 1);
        } else {
            r = new Vector3f(face.getCounterClockWise().getUnitVec3f());
            u = new Vector3f(0, 1, 0);
        }
        // 각 축이 음수 쪽이면 원점은 그 축의 1 자리
        float x = neg(r.x, u.x, o.x), y = neg(r.y, u.y, o.y), z = neg(r.z, u.z, o.z);
        return new Frame(x, y, z, r, u, o);
    }

    private static float neg(float a, float b, float c) {
        return a + b + c < 0 ? 1 : 0;
    }

    Frame at(float x, float y, float z) {
        return new Frame(px(x, y, z), py(x, y, z), pz(x, y, z), right, up, out);
    }

    /** 판을 수직 축으로 뒤집는다 (양면 간판의 뒷면). */
    Frame back() {
        return new Frame(ox, oy, oz, new Vector3f(right).negate(), up, new Vector3f(out).negate());
    }

    float px(float x, float y, float z) {
        return ox + right.x * x + up.x * y + out.x * z;
    }

    float py(float x, float y, float z) {
        return oy + right.y * x + up.y * y + out.y * z;
    }

    float pz(float x, float y, float z) {
        return oz + right.z * x + up.z * y + out.z * z;
    }
}
