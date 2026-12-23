package dev.newyear.countdown.client;

import net.minecraft.world.phys.Vec3;

/** 카메라와 마우스를 가져가는 겨루기(포켓볼·볼링)를 믹스인과 다른 화면이 한곳에서 묻는다. 한 번에 하나만 켜진다. */
public final class MatchSession {
    private MatchSession() {}

    public static boolean isActive() {
        return PoolSession.isActive() || BowlSession.isActive();
    }

    /** 카메라를 덮어쓰는 중인지 (일어선 뒤 제자리로 돌아오는 동안까지). */
    public static boolean viewing() {
        return PoolSession.viewing() || BowlSession.viewing();
    }

    public static double[] camera(Vec3 eye, float yaw, float pitch) {
        return BowlSession.viewing() ? BowlSession.camera(eye, yaw, pitch) : PoolSession.camera(eye, yaw, pitch);
    }

    public static float fov(float vanilla) {
        return BowlSession.viewing() ? BowlSession.fov(vanilla) : PoolSession.fov(vanilla);
    }

    /** 마우스 움직임 (도). */
    public static void look(double dx, double dy) {
        if (BowlSession.isActive()) BowlSession.look(dx);
        else PoolSession.look(dx, dy);
    }

    public static boolean scroll(double amount) {
        return BowlSession.isActive() ? BowlSession.scroll(amount) : PoolSession.scroll(amount);
    }
}
