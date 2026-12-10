package dev.newyear.countdown.fireworks;

/**
 * 발사장. (x, y, z) 는 발사대 가운데 바닥, yaw 는 관객이 발사장을 바라보는 방향(마인크래프트 yaw, 0 = 남쪽 +Z).
 * 대본 좌표: 오른쪽 = 관객이 볼 때 오른쪽, 먼 쪽 = 관객에게서 멀어지는 쪽.
 */
public record Site(double x, double y, double z, float yaw) {
    /** 먼 쪽 단위 벡터 (x, z). */
    public double fwdX() {
        return -Math.sin(Math.toRadians(yaw));
    }

    public double fwdZ() {
        return Math.cos(Math.toRadians(yaw));
    }

    /** 오른쪽 단위 벡터 (x, z) = forward × up. */
    public double rightX() {
        return -fwdZ();
    }

    public double rightZ() {
        return fwdX();
    }

    /** 발사장 좌표(오른쪽, 위, 먼 쪽) → 세계 좌표. */
    public void toWorld(double right, double up, double far, double[] out) {
        out[0] = x + rightX() * right + fwdX() * far;
        out[1] = y + up;
        out[2] = z + rightZ() * right + fwdZ() * far;
    }

    /** 발사장 기준 방향 벡터 → 세계 방향 (위치 이동 없음). */
    public void dirToWorld(double right, double up, double far, double[] out) {
        out[0] = rightX() * right + fwdX() * far;
        out[1] = up;
        out[2] = rightZ() * right + fwdZ() * far;
    }
}
