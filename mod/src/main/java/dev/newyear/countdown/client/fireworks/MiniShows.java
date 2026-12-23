package dev.newyear.countdown.client.fireworks;

import dev.newyear.countdown.fireworks.FwLod;
import dev.newyear.countdown.fireworks.FwSink;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;

/**
 * 실내 기계 속의 작은 불꽃 쇼 (불꽃 크래시의 유리 돔). 하늘의 불꽃과 같은 엔진으로 같은 때에 그리되, {@link Scaled} 로 크기만 줄인다.
 * 기계의 렌더러가 보이는 동안 프레임마다 show 를 부르고, 부르지 않으면 곧 그리지 않는다.
 */
public final class MiniShows {
    /** 한 기계의 쇼. ticks = 월드 시각 (소수). */
    public interface Scene {
        void light(FwSink s, double ticks);

        void draw(FwSink s, FwLod lod, double ticks);
    }

    private static final long KEEP_NS = 120_000_000L;
    private static final Map<Scene, Long> SEEN = new IdentityHashMap<>();

    private MiniShows() {}

    public static void show(Scene s) {
        SEEN.put(s, System.nanoTime());
    }

    static List<Scene> live() {
        if (SEEN.isEmpty()) return List.of();
        long now = System.nanoTime();
        SEEN.values().removeIf(t -> now - t > KEEP_NS);
        return new ArrayList<>(SEEN.keySet());
    }

    static double ticks(Minecraft mc) {
        return mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /**
     * 큰 불꽃의 좌표(원점 = 발사대)를 k 배로 줄여 (ox, oy, oz) 에 놓는다. 별 하나하나는 줄인 크기보다 조금 굵고 밝게, 빛은 멀리 닿게 한다
     * (코앞에서 보는 작은 불꽃이라, 그대로 줄이면 실처럼 가늘고 방 안이 밝아지지 않는다).
     */
    public record Scaled(FwSink to, double ox, double oy, double oz, double k) implements FwSink {
        private static final float STAR = 1.7f, BRIGHT = 1.35f, REACH = 2.2f;

        @Override
        public void glow(double x, double y, double z, float r, float g, float b, float intensity, float size) {
            to.glow(ox + x * k, oy + y * k, oz + z * k, r, g, b, size > 20 ? intensity : intensity * BRIGHT, (float) (size * k * (size > 20 ? 1 : STAR)));
        }

        @Override
        public void streak(double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float b, float i0, float i1, float width) {
            to.streak(ox + x0 * k, oy + y0 * k, oz + z0 * k, ox + x1 * k, oy + y1 * k, oz + z1 * k, r, g, b, i0 * BRIGHT, i1 * BRIGHT, (float) (width * k * STAR));
        }

        @Override
        public void light(double x, double y, double z, float r, float g, float b, float intensity, float radius) {
            to.light(ox + x * k, oy + y * k, oz + z * k, r, g, b, intensity * BRIGHT, (float) (radius * k * REACH));
        }

        @Override
        public void smoke(double x, double y, double z, float radius, float alpha, float shade, int seed) {
            to.smoke(ox + x * k, oy + y * k, oz + z * k, (float) (radius * k), alpha, shade, seed);
        }
    }
}
