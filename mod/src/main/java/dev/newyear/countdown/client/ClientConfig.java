package dev.newyear.countdown.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** 개인 HUD 설정 (config/newyearcountdown-client.json). */
public final class ClientConfig {
    public enum Position {
        TOP_CENTER, TOP_LEFT, TOP_RIGHT, BOTTOM_CENTER;

        public Position next() {
            return values()[(ordinal() + 1) % values().length];
        }
        public String key() {
            return "position.newyearcountdown." + name().toLowerCase();
        }
    }

    public static final float[] SCALES = {0.6f, 0.75f, 1.0f, 1.25f, 1.5f};

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientConfig instance = new ClientConfig();

    public boolean enabled = true;
    public Position position = Position.TOP_LEFT;
    public int scaleIndex = 1;
    public HudTheme theme = HudTheme.CHRISTMAS;
    /** 마지막 30초 째깍 소리. */
    public boolean tickSound = true;
    /** 디스코드 채팅 미디어 미리보기. false면 텍스트만 표시하고 다운로드하지 않는다. */
    public boolean discordMedia = true;
    /** 짠 시점에서 앉은 내 모습을 그린다 (짠 화면 왼쪽 위 버튼으로 켜고 끈다). */
    public boolean jjanShowSelf = true;
    /** 불꽃 품질: 0 낮음, 1 보통, 2 높음, 3 최고. 단계마다 한 프레임에 그리는 양의 상한이 다르다. */
    public int fireworksQuality = 2;
    /** 프레임이 떨어지면 별·꼬리·연기를 알아서 줄인다. */
    public boolean fireworksAuto = true;
    /** 불꽃이 땅과 하늘을 그 색으로 비춘다. */
    public boolean fireworksLight = true;
    /** 터진 자리에 남는 연기. */
    public boolean fireworksSmoke = true;

    public static ClientConfig get() {
        return instance;
    }

    public float scale() {
        return SCALES[Math.floorMod(scaleIndex, SCALES.length)];
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("newyearcountdown-client.json");
    }

    public static void load() {
        if (!Files.exists(path())) return;
        try (Reader r = Files.newBufferedReader(path(), StandardCharsets.UTF_8)) {
            ClientConfig loaded = GSON.fromJson(r, ClientConfig.class);
            if (loaded != null) {
                if (loaded.position == null) loaded.position = Position.TOP_LEFT;
                if (loaded.theme == null) loaded.theme = HudTheme.CHRISTMAS;
                instance = loaded;
            }
        } catch (Exception ignored) {
        }
    }

    public static void save() {
        try (Writer w = Files.newBufferedWriter(path(), StandardCharsets.UTF_8)) {
            GSON.toJson(instance, w);
        } catch (Exception ignored) {
        }
    }
}
