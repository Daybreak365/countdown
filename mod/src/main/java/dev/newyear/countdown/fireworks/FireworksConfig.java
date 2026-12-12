package dev.newyear.countdown.fireworks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** 서버 설정 config/newyearcountdown-fireworks.json. 명령어로 바꾸면 바로 저장한다. */
public final class FireworksConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static FireworksConfig instance = new FireworksConfig();

    /** 발사장. hasSite 가 false 면 명령을 쓴 사람 앞쪽(testDistance)에서 쏜다. */
    public boolean hasSite = false;
    public String siteDimension = "minecraft:overworld";
    public double siteX, siteY, siteZ;
    public float siteYaw;

    /** 자정 쇼로 쓸 대본 이름(config/newyearcountdown-fireworks/이름.json). 빈 문자열이면 없음. */
    public String midnightShow = "";
    /** 대본의 0초를 카운트다운 0초에서 몇 초 뒤로 둘지(음수면 앞당김). */
    public double midnightOffset = 0;

    /** 쇼 전에 하늘을 밤으로 돌린다(시간을 빠르게 흘려 해가 지는 모습). */
    public boolean nightBeforeShow = true;
    /** 첫 발사보다 몇 초 앞서 밤으로 돌리기 시작할지. */
    public double nightLead = 45;
    /** 밤으로 넘어가는 데 걸리는 시간(초). */
    public double nightTransition = 15;
    /** 쇼 전에 날씨를 맑게. */
    public boolean clearWeather = true;
    /** 발사장이 없을 때 시험 발사 거리(블록). */
    public double testDistance = 150;

    /** 음악 쇼(/fireworks music): yt-dlp 가 없으면 공식 GitHub 릴리스에서 config/newyearcountdown-fireworks/tools/ 로 받는다. */
    public boolean musicAutoInstall = true;
    /** 음악 쇼에 쓸 수 있는 가장 긴 곡(분). */
    public double musicMaxMinutes = 12;
    /** 곡을 모두에게 나눠 주고 기다리는 가장 긴 시간(초). 모두 받으면 곧바로 시작한다. */
    public double musicWaitSeconds = 25;

    public static FireworksConfig get() {
        return instance;
    }

    public Site site() {
        return new Site(siteX, siteY, siteZ, siteYaw);
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("newyearcountdown-fireworks.json");
    }

    public static Path scriptDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("newyearcountdown-fireworks");
    }

    public static void load() {
        Path p = path();
        if (Files.exists(p)) {
            try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                FireworksConfig c = GSON.fromJson(r, FireworksConfig.class);
                if (c != null) instance = c;
            } catch (Exception e) {
                dev.newyear.countdown.NewYearCountdown.LOGGER.warn("[불꽃] 설정을 읽지 못했습니다: {}", e.toString());
            }
        }
        if (instance.midnightShow == null) instance.midnightShow = "";
        if (instance.siteDimension == null) instance.siteDimension = "minecraft:overworld";
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(path().getParent());
            try (Writer w = Files.newBufferedWriter(path(), StandardCharsets.UTF_8)) {
                GSON.toJson(instance, w);
            }
        } catch (Exception e) {
            dev.newyear.countdown.NewYearCountdown.LOGGER.warn("[불꽃] 설정을 저장하지 못했습니다: {}", e.toString());
        }
    }
}
