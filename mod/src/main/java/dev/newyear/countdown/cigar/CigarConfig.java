package dev.newyear.countdown.cigar;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** 서버 설정: 타는 빠르기 (실제의 몇 배). config/newyearcountdown-cigar.properties */
public final class CigarConfig {
    private CigarConfig() {}

    /** 빨지 않고 두면 꺼지는 시간(초). 재떨이에 두면 더 빨리 꺼진다. */
    static final int IDLE_OUT = 300, TRAY_OUT = 200;
    private static float speed = 3;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("newyearcountdown-cigar.properties");
    }

    static void load() {
        Properties p = new Properties();
        try (var in = Files.newInputStream(file())) {
            p.load(in);
            speed = Math.clamp(Float.parseFloat(p.getProperty("burn_speed", "3")), 0.25f, 60f);
        } catch (IOException | NumberFormatException e) {
            speed = 3;
        }
    }

    static float speed() {
        return speed;
    }

    static void setSpeed(float v) {
        speed = v;
        Properties p = new Properties();
        p.setProperty("burn_speed", String.valueOf(v));
        try (var out = Files.newOutputStream(file())) {
            p.store(out, "cigar burn speed, 1 = real time");
        } catch (IOException e) {
            dev.newyear.countdown.NewYearCountdown.LOGGER.warn("[시가] 설정을 저장하지 못했습니다", e);
        }
    }
}
