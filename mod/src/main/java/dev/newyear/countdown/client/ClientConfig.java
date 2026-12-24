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
    /**
     * 불꽃 품질: 0 낮음, 1 보통, 2 높음, 3 최고, 4 광선 추적. 단계마다 한 프레임에 그리는 양의 상한이 다르고,
     * 보통부터는 HDR·블룸, 높음부터 물 반사, 최고부터 방향 있는 조명·그림자, 광선 추적은 빛마다 그림자를 추적한다.
     */
    public int fireworksQuality = 2;
    /** 프레임이 떨어지면 별·꼬리·연기를 알아서 줄인다. */
    public boolean fireworksAuto = true;
    /** 불꽃이 땅과 하늘을 그 색으로 비춘다. */
    public boolean fireworksLight = true;
    /** 터진 자리에 남는 연기. */
    public boolean fireworksSmoke = true;
    /** 불꽃 쇼 동안 구름을 걷는다 (쇼 15초 전부터 천천히, 끝나고 10초 뒤 다시 덮임). */
    public boolean fireworksClearClouds = true;
    /** 시가 연기의 세밀함 (0 낮음 ~ 4 시네마틱). -1 = 아직 정하지 않음: 고른 그래픽 단계를 따른다. */
    public int cigarQuality = -1;
    /** 시가 연기를 그린다 (끄면 시가와 손만). */
    public boolean cigarSmoke = true;
    /** 게임이 느려지면 연기를 스스로 가볍게 한다. */
    public boolean cigarAuto = true;
    /** 3D 화면 해상도 (%, 50~100). 글자와 메뉴는 늘 원래 해상도다. */
    public int renderScale = 100;
    /** 노트북 수준이 낮춘 마인크래프트 비디오 설정의 원래 값 (GraphicsLevel). */
    java.util.Map<String, GraphicsLevel.Saved> vanillaBefore;
    /** 내장 그래픽에서 노트북 수준을 권했는지 (한 번만 알린다). */
    boolean laptopSuggested;
    /** 카지노 기기·탁자의 세부: 2 자세히, 1 보통, 0 간단히 (작은 조각·작은 글자·먼 곳의 움직임을 얼마나 일찍 빼는지). */
    public int machineDetail = 2;
    /** 카지노 기기·탁자가 보이는 거리 (칸, 최대 96). */
    public int machineDistance = 96;
    /** 꾸미기 블록이 보이는 거리 (%, 25~100). */
    public int decorDistance = 100;
    /** 꾸미기 조명 둘레의 불빛 번짐. */
    public boolean decorGlow = true;
    /** 꾸미기 조명·시계의 움직임: 2 모두, 1 깜빡임을 줄임, 0 깜빡임과 입자 없음. */
    public int decorEffects = 2;
    /** 음악이 붙은 불꽃 쇼(/fireworks music)의 곡을 튼다 (음량은 fireworksMusicVolume). */
    public boolean fireworksMusic = true;
    /** '음악 및 소리'의 불꽃놀이 소리·불꽃놀이 음악 음량 (0~1). 불꽃 소리는 원래 갈래 음량 대신 이 값과 주 음량을 따른다. */
    public double fireworksSoundVolume = 1.0;
    public double fireworksMusicVolume = 1.0;
    /** 영상 만들기용으로 최근 3분을 늘 기록해 둔다 (둘레 엔티티의 움직임만, 메모리 수십 MB 이하). */
    public boolean replayRecord = true;
    /** 영상: 길이(초), 초당 프레임, 시네마 비율 띠, 가장 볼만한 구간을 고를지. */
    public int replaySeconds = 60;
    public int replayFps = 60;
    public boolean replayLetterbox = true;
    public boolean replayHighlight = true;
    /** 영상 장면을 나(기록한 사람) 위주로: 어깨 너머·얼굴·낮은 자리 장면과, 내가 화면에 들어오는 장면을 더 고른다. */
    public boolean replayFocusMe = false;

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
        instance.cigarQuality = GraphicsLevel.cigarFor(instance);
        if (!Files.exists(path())) return;
        try (Reader r = Files.newBufferedReader(path(), StandardCharsets.UTF_8)) {
            ClientConfig loaded = GSON.fromJson(r, ClientConfig.class);
            if (loaded != null) {
                if (loaded.position == null) loaded.position = Position.TOP_LEFT;
                if (loaded.theme == null) loaded.theme = HudTheme.CHRISTMAS;
                loaded.renderScale = Math.clamp(loaded.renderScale, 50, 100);
                loaded.machineDetail = Math.clamp(loaded.machineDetail, 0, 2);
                loaded.machineDistance = Math.clamp(loaded.machineDistance, 16, 96);
                loaded.decorDistance = Math.clamp(loaded.decorDistance, 25, 100);
                loaded.decorEffects = Math.clamp(loaded.decorEffects, 0, 2);
                loaded.fireworksQuality = Math.clamp(loaded.fireworksQuality, 0, 4);
                loaded.cigarQuality = loaded.cigarQuality < 0 ? GraphicsLevel.cigarFor(loaded) : Math.min(loaded.cigarQuality, 4);
                loaded.fireworksSoundVolume = unit(loaded.fireworksSoundVolume);
                loaded.fireworksMusicVolume = unit(loaded.fireworksMusicVolume);
                instance = loaded;
            }
        } catch (Exception ignored) {
        }
    }

    private static double unit(double v) {
        return Double.isFinite(v) ? Math.max(0, Math.min(1, v)) : 1.0;
    }

    public static void save() {
        try (Writer w = Files.newBufferedWriter(path(), StandardCharsets.UTF_8)) {
            GSON.toJson(instance, w);
        } catch (Exception ignored) {
        }
    }
}
