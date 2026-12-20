package dev.newyear.countdown.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.newyear.countdown.photo.PhotoBooth;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/**
 * 포토부스 3D 모델: "겨울밤의 아르데코 사진관".
 * 바깥은 검은 옻칠 몸체에 금 몰딩·세로 홈 기둥, 눈 쌓인 지붕과 고드름, 지붕 위 전구 마키 간판(PHOTO), 정면 위의 소나무 가랜드(웜화이트 전구·
 * 금 구슬·벨벳 리본), 금 문틀과 촬영 표시 간판, 문 양옆 벽등과 견본 사진 띠 라이트박스, 옆면 리스와 2027 포스터, 뒷면 카운트다운 화면.
 * 실내는 흑백 대리석 체크 바닥, 짙은 남색 벽과 금 몰딩, 천장 소프트박스. 사진 배경(앞벽 안쪽)은 프레임 색 벨벳 커튼에 가랜드·인사말·
 * 양옆으로 늘어진 전구 줄, 위 모서리에 매달린 오너먼트.
 *
 * 좌표계: 마스터 칸 바닥 중심이 원점, 입구가 +Z, 키오스크가 -Z, 폭은 X, 단위는 블록. 구조물은 x, z 모두 -3.5..3.5, y 0..5(간판 꼭대기 5.6).
 * 촬영 카메라(0, 2.25, -3.2)는 (0, 1.2, 2.5)를 내려다보므로 사진에는 배경벽의 y 3.3 아래까지 찍힌다: 배경 장식은 그 안에 둔다.
 * 실제 블록 렌더러와 설치 홀로그램이 함께 쓴다.
 */
public final class PhotoBoothModel {
    private static final Identifier T_WHITE = mc("white_concrete");
    private static final Identifier T_WOOL = mc("white_wool");
    private static final Identifier T_PLINTH = mc("polished_blackstone");
    private static final Identifier T_GOLD = mc("gold_block");
    private static final Identifier T_CHROME = mc("iron_block");
    private static final Identifier T_SNOW = mc("snow");
    private static final Identifier T_PINE = mc("spruce_leaves");
    private static final Identifier T_MARBLE = mc("calcite");
    private static final Identifier T_LAMP = mc("snow");   // 등은 (거의) 하얀 바탕에 색을 입히고 최대 밝기로 그린다

    private static final int WHITE = 0xFFFFFFFF;
    private static final int LACQUER = 0xFF16181F, LACQUER_HI = 0xFF20232D;
    private static final int GOLD = 0xFFFFEDC2, GOLD_DIM = 0xFFC7A866;
    private static final int IVORY = 0xFFF3EEE2, MARBLE_DARK = 0xFF24262D;
    private static final int WALL_IN = 0xFF2A2F42;
    private static final int SNOW = 0xFFF6FAFF;
    private static final int PINE = 0xFF4C7A55, PINE_DARK = 0xFF335C3E;
    private static final int WARM = 0xFFFFE2A6, WARM_DIM = 0xFFB39465, WARM_HOT = 0xFFFFF6E2;
    private static final int BURGUNDY = 0xFF7E1F2E, CHAMPAGNE = 0xFFE7DABA, VELVET_RED = 0xFF9A1C2E;
    private static final int ICE = 0xC4DDEEFB;
    private static final int FULL = 0xF000F0;

    private static final float S = 3.5f;          // 바깥 반폭
    private static final float IN = 2.5f;         // 실내 반폭
    private static final float TOP = 4.0f;        // 천장(지붕 아랫면)
    private static final float ROOF = 4.3f;       // 지붕 윗면 (눈은 그 위)
    private static final float BASE = 0.22f;      // 받침 높이
    /** 몸체 앞면: 문틀·가랜드·벽등이 블록 경계(3.5) 안에서 튀어나오도록 들여 놓는다. */
    private static final float FRONT = 3.3f;
    /** 견본 사진 칸 배경색 (프레임 배경색 중에서). */
    private static final int[] SAMPLE_BG = {0xFFC22B36, 0xFFE6F0FA, 0xFFF2DDA0, 0xFF1F2756, 0xFF34343B, 0xFFF3E9D2};

    private PhotoBoothModel() {}

    private static Identifier mc(String n) {
        return Identifier.withDefaultNamespace("textures/block/" + n + ".png");
    }

    /**
     * @param age        촬영 시작 후 지난 틱 (촬영 중이 아니면 아주 큰 값)
     * @param time       월드 시간 (전구 반짝임·커튼 흔들림)
     * @param cameraView 이 부스의 촬영 시점으로 보는 중: 카메라가 뒷벽 안에 있으므로 뒷벽·키오스크를 그리지 않는다
     */
    public static void draw(GeoBuffers providers, PoseStack m, Font font, int light, int frame, float age, float time, boolean cameraView) {
        PhotoFrames.Frame f = PhotoFrames.get(frame);
        boolean shooting = age >= 0 && age < PhotoBooth.TOTAL;
        float flash = flash(age, shooting);
        // 전구 빛·커튼·고드름 같은 것만 매번 그리고, 나머지는 사진 프레임과 시점마다 한 번 만들어 둔다
        providers.mesh(STILL.computeIfAbsent(new Look(frame, cameraView), l -> GeoBuffers.Mesh.bake(p -> {
            p.pass = BellModel.Pass.STILL;
            draw(p, null, f, false, 0f, 1e6f, 0f, cameraView);
        })), m, light);
        BellModel.Painter p = new BellModel.Painter(providers, m, light, 0);
        p.pass = BellModel.Pass.MOVING;
        draw(p, font, f, shooting, flash, age, time, cameraView);
    }

    private record Look(int frame, boolean cameraView) {}

    private static final Map<Look, GeoBuffers.Mesh> STILL = new HashMap<>();

    /** p.pass 에 맞는 부분만 그린다. 움직이는 것은 p.moving 을 켜고 그린다. font 가 없으면 글자는 뺀다. */
    private static void draw(BellModel.Painter p, @Nullable Font font, PhotoFrames.Frame f, boolean shooting, float flash, float age, float time, boolean cameraView) {
        GeoBuffers providers = p.providers;
        PoseStack m = p.m;
        boolean still = p.pass != BellModel.Pass.MOVING;
        p.evenGlow = true;
        if (still) shell(p, m, !cameraView);
        roof(p, m, time);
        marquee(p, m, providers, font, time, shooting, flash);
        front(p, m, providers, font, time, shooting);
        sides(p, m, providers, font, time);
        if (!cameraView) backPanel(p, m, providers, font, age, shooting);
        if (still) floor(p);
        interior(p, m, time, !cameraView);
        backdrop(p, m, providers, font, f, time);
        if (still) ornaments(p, m);
        if (!cameraView) kiosk(p, m, providers, font, age, shooting, flash);
    }

    /** 설치 미리보기: 큰 덩어리만. */
    public static void drawGhost(GeoBuffers providers, PoseStack m, int argb) {
        BellModel.Painter p = new BellModel.Painter(providers, m, FULL, argb);
        shell(p, m, true);
        p.use(T_WHITE, LACQUER);
        p.box(-S - 0.06f, TOP, -S - 0.06f, S + 0.06f, ROOF, FRONT + 0.06f);
        p.use(T_SNOW, SNOW);
        p.box(-S, ROOF, -S, S, ROOF + 0.1f, FRONT);
        p.use(T_WHITE, LACQUER);
        p.box(-2.35f, ROOF + 0.1f, FRONT - 0.5f, 2.35f, ROOF + 1.0f, FRONT - 0.25f);
    }

    /** i 번째 컷을 찍는 틱 (PhotoBooth.captureTick 과 같다. 상수만 써서 렌더 코드가 블록 등록 클래스를 불러오지 않게). */
    private static int cap(int i) {
        return PhotoBooth.FIRST_SHOT + i * PhotoBooth.SHOT_GAP;
    }

    /** 찍는 순간 번쩍임 (0..1). */
    private static float flash(float age, boolean shooting) {
        if (!shooting) return 0f;
        float flash = 0f;
        for (int i = 0; i < PhotoBooth.SHOTS; i++) {
            float d = age - cap(i);
            if (d >= 0f && d < 6f) flash = Math.max(flash, 1f - d / 6f);
        }
        return flash;
    }

    // ------------------------------------------------------------------ 작은 도구

    /** 정수 하나로 정해지는 0..1 값 (장식 위치를 매번 같게 흩뜨린다). */
    private static float h(int i) {
        int x = i * 0x9E3779B1;
        x ^= x >>> 15;
        x *= 0x85EBCA6B;
        x ^= x >>> 13;
        return (x & 0xFFFF) / 65535f;
    }

    private static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0f, 1f);
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** 웜화이트 전구 하나의 지금 색: 전구마다 다른 박자로 천천히 숨 쉬듯 반짝인다. */
    private static int twinkle(float time, int k) {
        float v = 0.5f + 0.5f * Mth.sin(time * (0.05f + 0.04f * h(k * 31 + 7)) + h(k) * Mth.TWO_PI);
        return v < 0.5f ? mix(WARM_DIM, WARM, v * 2f) : mix(WARM, WARM_HOT, (v - 0.5f) * 2f);
    }

    /** 앞을 보는 평면(+Z)에 얇은 금 테두리 사각형. */
    private static void goldFrame(BellModel.Painter p, float x0, float y0, float x1, float y1, float z, float t, float depth) {
        p.use(T_GOLD, GOLD);
        p.box(x0, y0, z, x1, y0 + t, z + depth);
        p.box(x0, y1 - t, z, x1, y1, z + depth);
        p.box(x0, y0, z, x0 + t, y1, z + depth);
        p.box(x1 - t, y0, z, x1, y1, z + depth);
    }

    /** 벽 평면 좌표로 옮긴다: 0 앞(+Z), 1 오른쪽(+X), 2 뒤(-Z), 3 왼쪽(-X). 평면 위 +z 가 바깥, +x 가 바깥에서 볼 때 오른쪽. */
    private static void toFace(PoseStack m, int face, float out) {
        m.pushPose();
        switch (face) {
            case 0 -> m.translate(0f, 0f, out);
            case 1 -> {
                m.translate(out, 0f, 0f);
                m.rotate(Axis.YP.rotationDegrees(90f));
            }
            case 2 -> {
                m.translate(0f, 0f, -out);
                m.rotate(Axis.YP.rotationDegrees(180f));
            }
            default -> {
                m.translate(-out, 0f, 0f);
                m.rotate(Axis.YP.rotationDegrees(-90f));
            }
        }
    }

    // ------------------------------------------------------------------ 몸체: 받침, 옻칠 벽, 금 몰딩, 모서리 기둥

    /** 아래는 검은 돌 받침, 위는 옻칠인 벽 덩어리. */
    private static void wall(BellModel.Painter p, float x0, float z0, float x1, float z1, float y0, float y1) {
        if (y0 < BASE) {
            p.use(T_PLINTH, WHITE);
            p.box(x0, y0, z0, x1, Math.min(BASE, y1), z1);
        }
        if (y1 > BASE) {
            p.use(T_WHITE, LACQUER);
            p.box(x0, Math.max(BASE, y0), z0, x1, y1, z1);
        }
    }

    private static void shell(BellModel.Painter p, PoseStack m, boolean back) {
        wall(p, -S, -S, -IN, FRONT, 0f, TOP);               // 왼벽
        wall(p, IN, -S, S, FRONT, 0f, TOP);                 // 오른벽
        if (back) wall(p, -IN, -S, IN, -IN, 0f, TOP);       // 뒷벽
        wall(p, -IN, IN, -1.5f, FRONT, 0f, TOP);            // 앞벽 (문 양옆)
        wall(p, 1.5f, IN, IN, FRONT, 0f, TOP);
        wall(p, -1.5f, IN, 1.5f, FRONT, 3.0f, TOP);         // 문 위
        // 문 안쪽 테두리 (짙은 안감)
        p.use(T_WHITE, 0xFF0E0F14);
        p.box(-1.5f, 0f, IN, -1.46f, 3.0f, FRONT);
        p.box(1.46f, 0f, IN, 1.5f, 3.0f, FRONT);
        p.box(-1.5f, 2.96f, IN, 1.5f, 3.0f, FRONT);

        // 받침 위 금 띠, 처마 금 띠 (네 면을 두른다)
        p.use(T_GOLD, GOLD);
        float e = 0.025f;
        for (float[] band : new float[][]{{BASE, BASE + 0.05f}, {3.6f, 3.67f}, {TOP - 0.06f, TOP}}) {
            boolean frontBand = band[0] > 1f;   // 처마 띠는 문 위까지 이어진다
            p.box(-S - e, band[0], -S - e, -S, band[1], FRONT + e);
            p.box(S, band[0], -S - e, S + e, band[1], FRONT + e);
            if (back) p.box(-S - e, band[0], -S - e, S + e, band[1], -S);
            if (frontBand) p.box(-S - e, band[0], FRONT, S + e, band[1], FRONT + e);
            else {
                p.box(-S - e, band[0], FRONT, -1.62f, band[1], FRONT + e);
                p.box(1.62f, band[0], FRONT, S + e, band[1], FRONT + e);
            }
        }
        // 모서리 기둥: 금 기둥에 세로 홈 둘, 위아래 머리·발
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                if (!back && sz < 0) continue;
                float x = sx * S, z = sz > 0 ? FRONT : -S;
                p.use(T_GOLD, GOLD);
                p.box(x - 0.09f, BASE, z - 0.09f, x + 0.09f, TOP, z + 0.09f);
                p.box(x - 0.13f, TOP - 0.16f, z - 0.13f, x + 0.13f, TOP, z + 0.13f);
                p.box(x - 0.12f, BASE, z - 0.12f, x + 0.12f, BASE + 0.14f, z + 0.12f);
                p.use(T_WHITE, LACQUER_HI);
                float fz0 = z + sz * 0.09f, fz1 = z + sz * 0.093f, fx0 = x + sx * 0.09f, fx1 = x + sx * 0.093f;
                for (int g = -1; g <= 1; g += 2) {
                    float o = g * 0.035f;
                    p.box(x + o - 0.008f, BASE + 0.2f, Math.min(fz0, fz1), x + o + 0.008f, TOP - 0.22f, Math.max(fz0, fz1));
                    p.box(Math.min(fx0, fx1), BASE + 0.2f, z + o - 0.008f, Math.max(fx0, fx1), TOP - 0.22f, z + o + 0.008f);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 지붕: 옻칠 덮개, 쌓인 눈, 고드름

    private static void roof(BellModel.Painter p, PoseStack m, float time) {
        float o = 0.08f;
        p.use(T_WHITE, LACQUER);
        p.box(-S - o, TOP, -S - o, S + o, ROOF, FRONT + o);
        p.use(T_GOLD, GOLD);
        p.box(-S - o - 0.01f, TOP, -S - o - 0.01f, S + o + 0.01f, TOP + 0.05f, FRONT + o + 0.01f);
        // 눈: 지붕을 덮는 두툼한 층 + 가장자리로 둥글게 흘러내린 덩어리
        p.use(T_SNOW, SNOW);
        p.box(-S - o + 0.02f, ROOF, -S - o + 0.02f, S + o - 0.02f, ROOF + 0.1f, FRONT + o - 0.02f);
        for (int face = 0; face < 4; face++) {
            float half = face % 2 == 0 ? S + o : (S + FRONT) / 2f + o;
            int n = (int) (half * 2 / 0.32f);
            toFace(m, face, face == 0 ? FRONT + o : face == 2 ? S + o : S + o);
            if (face % 2 == 1) m.translate(face == 1 ? (S - FRONT) / 2f : -(S - FRONT) / 2f, 0f, 0f);
            for (int k = 0; k < n; k++) {
                float x = -half + (k + 0.5f) * (half * 2 / n);
                float hh = h(face * 97 + k);
                float w = 0.2f + 0.16f * hh, drop = 0.03f + 0.1f * h(face * 53 + k * 3);
                p.use(T_SNOW, SNOW);
                p.box(x - w / 2, ROOF - drop, -0.06f, x + w / 2, ROOF + 0.1f + 0.04f * hh, 0.04f);
                // 고드름: 처마 아래로 가늘게 (군데군데, 가랜드가 걸린 정면은 빼고)
                if (face != 0 && hh > 0.35f) {
                    float len = 0.12f + 0.3f * h(face * 71 + k * 5);
                    p.setTranslucent(true);
                    p.use(T_WHITE, ICE);
                    p.box(x - 0.028f, TOP - len * 0.5f, -0.02f, x + 0.028f, TOP + 0.01f, 0.03f);
                    p.box(x - 0.014f, TOP - len, -0.007f, x + 0.014f, TOP - len * 0.5f, 0.017f);
                    p.setTranslucent(false);
                }
            }
            m.popPose();
        }
    }

    // ------------------------------------------------------------------ 지붕 위 마키 간판

    private static void marquee(BellModel.Painter p, PoseStack m, GeoBuffers providers, Font font, float time, boolean shooting, float flash) {
        float x = 2.35f, y0 = ROOF + 0.1f, y1 = ROOF + 1.0f, z0 = FRONT - 0.52f, z1 = FRONT - 0.26f;
        // 받침 다리 둘
        p.use(T_GOLD, GOLD_DIM);
        for (int s = -1; s <= 1; s += 2) p.box(s * 1.6f - 0.05f, ROOF, z0 - 0.3f, s * 1.6f + 0.05f, y0 + 0.4f, z0);
        p.use(T_WHITE, LACQUER);
        p.box(-x, y0, z0, x, y1, z1);
        goldFrame(p, -x, y0, x, y1, z1, 0.06f, 0.03f);
        // 눈 덮인 간판 머리 + 아르데코 계단 장식과 별
        p.use(T_SNOW, SNOW);
        p.box(-x - 0.02f, y1, z0 - 0.02f, x + 0.02f, y1 + 0.06f, z1 + 0.04f);
        p.use(T_GOLD, GOLD);
        float[][] steps = {{0.95f, 0.06f}, {0.62f, 0.07f}, {0.3f, 0.08f}};
        float yy = y1 + 0.06f;
        for (float[] st : steps) {
            p.box(-st[0], yy, z0 + 0.05f, st[0], yy + st[1], z1 - 0.02f);
            yy += st[1];
        }
        // 테두리 전구: 평소엔 천천히 도는 불빛, 촬영 중엔 빠르게, 찍는 순간 모두 하얗게
        p.lightOverride = FULL;
        int nTop = 17;
        int idx = 0;
        for (int row = 0; row < 2; row++) {
            float by = row == 0 ? y1 - 0.11f : y0 + 0.11f;
            for (int k = 0; k < nTop; k++, idx++) {
                float bx = -x + 0.2f + k * ((2 * x - 0.4f) / (nTop - 1));
                bulb(p, bx, by, z1 + 0.03f, idx, time, shooting, flash);
            }
        }
        for (int s = -1; s <= 1; s += 2) {
            for (int k = 0; k < 2; k++, idx++) bulb(p, s * (x - 0.13f), y0 + 0.37f + k * 0.26f, z1 + 0.03f, idx, time, shooting, flash);
        }
        p.lightOverride = -1;
        text(m, providers, font, "PHOTO", 0f, y0 + 0.55f, z1 + 0.035f, 0.058f, flash > 0f ? WARM_HOT : 0xFFFFE7B0);
        text(m, providers, font, "— NEW YEAR  2027 —", 0f, y0 + 0.24f, z1 + 0.035f, 0.016f, 0xFFE9C873);
        text(m, providers, font, "★", 0f, yy + 0.1f, z1 - 0.01f, 0.03f, 0xFFFFE08A);
        if (flash > 0f) {
            p.setTranslucent(true);
            p.lightOverride = FULL;
            p.use(T_WHITE, ((int) (flash * 120) << 24) | 0xFFFFFF);
            p.box(-x - 0.15f, y0 - 0.1f, z1 + 0.05f, x + 0.15f, y1 + 0.1f, z1 + 0.35f);
            p.lightOverride = -1;
            p.setTranslucent(false);
        }
    }

    private static void bulb(BellModel.Painter p, float x, float y, float z, int k, float time, boolean shooting, float flash) {
        int c;
        if (flash > 0f) c = WARM_HOT;
        else {
            int step = (int) (time / (shooting ? 1.5f : 4f));
            c = Math.floorMod(k - step, 3) == 0 ? WARM_HOT : mix(WARM_DIM, WARM, 0.45f);
        }
        p.use(T_GOLD, GOLD_DIM);
        p.box(x - 0.05f, y - 0.05f, z - 0.02f, x + 0.05f, y + 0.05f, z);
        p.moving = true;
        p.use(T_LAMP, c);
        p.box(x - 0.035f, y - 0.035f, z, x + 0.035f, y + 0.035f, z + 0.04f);
        p.moving = false;
    }

    // ------------------------------------------------------------------ 정면: 금 문틀, 촬영 간판, 벽등, 견본 사진, 가랜드

    private static void front(BellModel.Painter p, PoseStack m, GeoBuffers providers, Font font, float time, boolean shooting) {
        toFace(m, 0, FRONT);
        // 문틀: 금 기둥 둘과 상인방, 그 위 계단 장식
        p.use(T_GOLD, GOLD);
        p.box(-1.64f, 0f, 0f, -1.5f, 3.04f, 0.1f);
        p.box(1.5f, 0f, 0f, 1.64f, 3.04f, 0.1f);
        p.box(-1.7f, 3.0f, 0f, 1.7f, 3.12f, 0.12f);
        p.use(T_WHITE, LACQUER_HI);
        p.box(-1.6f, 0.3f, 0.1f, -1.58f, 2.9f, 0.105f);
        p.box(1.58f, 0.3f, 0.1f, 1.6f, 2.9f, 0.105f);
        // 촬영 표시 간판: 평소엔 금빛 "NEW YEAR 4CUT", 찍는 동안 붉게 깜빡이는 "● SHOOTING"
        p.use(T_WHITE, LACQUER);
        p.box(-1.05f, 3.17f, 0f, 1.05f, 3.52f, 0.06f);
        goldFrame(p, -1.05f, 3.17f, 1.05f, 3.52f, 0.06f, 0.03f, 0.015f);
        boolean blink = shooting && ((int) (time / 6f)) % 2 == 0;
        text(m, providers, font, shooting ? "● SHOOTING" : "NEW YEAR  4CUT", 0f, 3.345f, 0.078f, 0.017f,
                shooting ? (blink ? 0xFFFF4A4A : 0xFF7A2020) : 0xFFE9C873);
        // 문 양옆 금 벽등 (따뜻한 불빛)
        for (int s = -1; s <= 1; s += 2) {
            float x = s * 1.86f;
            p.use(T_GOLD, GOLD);
            p.box(x - 0.06f, 2.15f, 0f, x + 0.06f, 2.5f, 0.03f);
            p.box(x - 0.015f, 2.3f, 0.03f, x + 0.015f, 2.34f, 0.16f);
            p.box(x - 0.07f, 2.38f, 0.1f, x + 0.07f, 2.42f, 0.24f);
            p.lightOverride = FULL;
            p.use(T_LAMP, WARM);
            p.box(x - 0.055f, 2.42f, 0.11f, x + 0.055f, 2.6f, 0.23f);
            p.lightOverride = -1;
            p.use(T_GOLD, GOLD);
            p.box(x - 0.07f, 2.6f, 0.1f, x + 0.07f, 2.63f, 0.24f);
        }
        // 견본 사진 띠 라이트박스 (문 양옆)
        for (int s = -1; s <= 1; s += 2) {
            float cx = s * 2.6f;
            p.use(T_WHITE, LACQUER_HI);
            p.box(cx - 0.5f, 0.95f, 0f, cx + 0.5f, 3.3f, 0.04f);
            goldFrame(p, cx - 0.5f, 0.95f, cx + 0.5f, 3.3f, 0.04f, 0.045f, 0.02f);
            p.lightOverride = FULL;
            sampleStrip(p, cx, 1.13f, 3.12f, 0.05f, s < 0 ? 0xFF141418 : 0xFFF7F5F0, s < 0 ? 0 : 2);
            p.lightOverride = -1;
        }
        // 소나무 가랜드: 세 번 늘어진 줄 + 이음매마다 벨벳 리본
        float[] xs = {-3.3f, -1.15f, 1.15f, 3.3f};
        for (int i = 0; i < 3; i++) garland(p, xs[i], xs[i + 1], 3.88f, 0.3f, 0.16f, time, 11 + i * 40, 0.17f);
        for (float x : xs) bow(p, x, 3.86f, 0.28f);
        m.popPose();
    }

    /** 사진 띠 한 장: 띠 바탕색 위에 네 컷 (칸마다 배경색과 사람 둘의 실루엣). */
    private static void sampleStrip(BellModel.Painter p, float cx, float y0, float y1, float z, int paper, int seed) {
        float w = 0.38f;
        p.use(T_WHITE, paper);
        p.box(cx - w, y0, z, cx + w, y1, z + 0.01f);
        float cellH = (y1 - y0 - 0.32f) / 4f;
        for (int k = 0; k < 4; k++) {
            float top = y1 - 0.06f - k * (cellH + 0.04f);
            photoCell(p, cx - w + 0.06f, top - cellH, cx + w - 0.06f, top, z + 0.01f, SAMPLE_BG[(k + seed) % SAMPLE_BG.length], k + seed);
        }
        // 띠 아래 작은 금 글자 자리
        p.use(T_GOLD, GOLD);
        p.box(cx - 0.18f, y0 + 0.07f, z + 0.01f, cx + 0.18f, y0 + 0.1f, z + 0.015f);
    }

    /** 사진 한 컷: 배경색에 사람 둘(머리·어깨) 실루엣. 어두운 배경엔 밝게, 밝은 배경엔 어둡게. */
    private static void photoCell(BellModel.Painter p, float x0, float y0, float x1, float y1, float z, int bg, int k) {
        p.use(T_WHITE, bg);
        p.box(x0, y0, z, x1, y1, z + 0.004f);
        int lum = ((bg >> 16 & 255) * 3 + (bg >> 8 & 255) * 6 + (bg & 255)) / 10;
        int sil = lum > 128 ? mix(bg, 0xFF2A2C36, 0.55f) : mix(bg, 0xFFE8E0D0, 0.45f);
        p.use(T_WHITE, sil);
        float w = x1 - x0, hgt = y1 - y0;
        for (int s = 0; s < 2; s++) {
            float cx = x0 + w * (s == 0 ? 0.33f : 0.67f) + (h(k * 7 + s) - 0.5f) * w * 0.08f;
            float hy = y0 + hgt * (0.46f + 0.1f * h(k * 13 + s));
            float hw = w * 0.085f;
            p.box(cx - hw, hy, z + 0.004f, cx + hw, hy + hw * 2.1f, z + 0.007f);
            p.box(cx - hw * 2.1f, y0, z + 0.004f, cx + hw * 2.1f, hy - hw * 0.25f, z + 0.007f);
        }
    }

    /**
     * 늘어진 소나무 가랜드: 평면 좌표 (x0, y) → (x1, y) 사이를 sag 만큼 처지게. 솔잎 덩어리에 웜화이트 전구와 금·버건디 구슬.
     * z 는 벽에서 떨어진 거리, thick 은 솔잎 덩어리 크기.
     */
    private static void garland(BellModel.Painter p, float x0, float x1, float y, float sag, float z, float time, int seed, float thick) {
        float len = x1 - x0;
        int n = Math.max(2, (int) (len / 0.09f));
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, x = x0 + len * t, yy = y - sag * Mth.sin(t * Mth.PI);
            float j1 = (h(seed + i) - 0.5f) * 0.06f, j2 = (h(seed + i * 7 + 3) - 0.5f) * 0.05f;
            float w = thick * (0.8f + 0.35f * h(seed + i * 13));
            p.use(T_PINE, (i & 1) == 0 ? PINE : PINE_DARK);
            p.box(x - w * 0.6f, yy - w * 0.5f + j1, z - w * 0.5f + j2, x + w * 0.6f, yy + w * 0.5f + j1, z + w * 0.5f + j2);
        }
        p.lightOverride = FULL;
        int nl = Math.max(2, (int) (len / 0.22f));
        for (int k = 0; k < nl; k++) {
            float t = (k + 0.5f) / nl, x = x0 + len * t;
            float yy = y - sag * Mth.sin(t * Mth.PI) + (h(seed * 3 + k) - 0.5f) * thick * 0.6f;
            p.moving = true;
            p.use(T_LAMP, twinkle(time, seed * 5 + k));
            float b = 0.024f, zf = z + thick * 0.48f;
            p.box(x - b, yy - b, zf, x + b, yy + b, zf + 2 * b);
            p.moving = false;
        }
        p.lightOverride = -1;
        int no = Math.max(1, Math.round(len / 0.5f));
        for (int k = 0; k < no; k++) {
            float t = (k + 0.5f) / no, x = x0 + len * t;
            float yy = y - sag * Mth.sin(t * Mth.PI) - thick * 0.42f, zf = z + thick * 0.3f;
            boolean g = ((k + seed) & 1) == 0;
            p.use(g ? T_GOLD : T_WHITE, g ? GOLD : BURGUNDY);
            float r = 0.05f;
            p.box(x - r, yy - r * 0.75f, zf - r, x + r, yy + r * 0.75f, zf + r);
            p.box(x - r * 0.72f, yy - r * 1.15f, zf - r * 0.72f, x + r * 0.72f, yy + r * 1.15f, zf + r * 0.72f);
        }
    }

    /** 벨벳 리본: 고리 둘, 매듭, 늘어진 꼬리 둘. (x, y) 는 매듭 자리, z 는 벽에서 떨어진 거리. */
    private static void bow(BellModel.Painter p, float x, float y, float z) {
        p.use(T_WOOL, VELVET_RED);
        p.box(x - 0.2f, y - 0.06f, z - 0.03f, x - 0.04f, y + 0.08f, z + 0.03f);
        p.box(x + 0.04f, y - 0.06f, z - 0.03f, x + 0.2f, y + 0.08f, z + 0.03f);
        p.box(x - 0.11f, y - 0.32f, z - 0.025f, x - 0.04f, y - 0.04f, z + 0.025f);
        p.box(x + 0.04f, y - 0.36f, z - 0.025f, x + 0.11f, y - 0.04f, z + 0.025f);
        p.use(T_GOLD, GOLD);
        p.box(x - 0.045f, y - 0.04f, z - 0.035f, x + 0.045f, y + 0.05f, z + 0.04f);
    }

    /** 리스: 두 겹 솔잎 고리에 전구·금 구슬, 아래에 벨벳 리본. 평면 좌표. */
    private static void wreath(BellModel.Painter p, float cx, float cy, float z, float r, float time, int seed) {
        int n = 22;
        for (int k = 0; k < n; k++) {
            for (int ring = 0; ring < 2; ring++) {
                float a = k * Mth.TWO_PI / n + ring * 0.14f;
                float rr = r * (ring == 0 ? 1f : 0.76f) + (h(seed + k * 5 + ring) - 0.5f) * 0.05f;
                float x = cx + Mth.cos(a) * rr, y = cy + Mth.sin(a) * rr;
                float w = 0.17f + 0.06f * h(seed + k * 3 + ring);
                p.use(T_PINE, ring == 0 ? PINE : PINE_DARK);
                p.box(x - w / 2, y - w / 2, z, x + w / 2, y + w / 2, z + 0.13f + 0.04f * ring);
            }
        }
        p.lightOverride = FULL;
        for (int k = 0; k < 10; k++) {
            float a = (k + 0.3f) * Mth.TWO_PI / 10;
            float x = cx + Mth.cos(a) * r * 0.9f, y = cy + Mth.sin(a) * r * 0.9f;
            p.moving = true;
            p.use(T_LAMP, twinkle(time, seed + k * 17));
            p.box(x - 0.025f, y - 0.025f, z + 0.17f, x + 0.025f, y + 0.025f, z + 0.22f);
            p.moving = false;
        }
        p.lightOverride = -1;
        for (int k = 0; k < 6; k++) {
            float a = (k + 0.75f) * Mth.TWO_PI / 6;
            float x = cx + Mth.cos(a) * r * 0.86f, y = cy + Mth.sin(a) * r * 0.86f;
            p.use(T_GOLD, GOLD);
            p.box(x - 0.045f, y - 0.045f, z + 0.15f, x + 0.045f, y + 0.045f, z + 0.22f);
        }
        bow(p, cx, cy - r + 0.02f, z + 0.2f);
    }

    // ------------------------------------------------------------------ 옆면: 금 몰딩 패널, 리스, 2027 포스터

    private static void sides(BellModel.Painter p, PoseStack m, GeoBuffers providers, Font font, float time) {
        for (int face = 1; face <= 3; face += 2) {
            toFace(m, face, S);
            // 평면 x 범위: 앞쪽(입구 쪽)이 오른쪽 면에선 -, 왼쪽 면에선 +
            float shift = face == 1 ? (S - FRONT) / 2f : -(S - FRONT) / 2f;
            float frontSign = face == 1 ? -1f : 1f;
            float pa0 = 0.3f, pa1 = 3.0f, py0 = 0.55f, py1 = 3.42f;
            for (int k = 0; k < 2; k++) {
                float sgn = k == 0 ? frontSign : -frontSign;
                float a = shift + sgn * pa0, b = shift + sgn * pa1;
                goldFrame(p, Math.min(a, b), py0, Math.max(a, b), py1, 0f, 0.035f, 0.02f);
            }
            float fx = shift + frontSign * 1.65f, bx = shift - frontSign * 1.65f;
            wreath(p, fx, 2.15f, 0.02f, 0.5f, time, face * 100);
            // 2027 포스터: 남색 라이트박스에 금 숫자
            p.use(T_WHITE, 0xFF0F1530);
            p.lightOverride = FULL;
            p.box(bx - 0.85f, 1.15f, 0.02f, bx + 0.85f, 3.0f, 0.05f);
            p.lightOverride = -1;
            goldFrame(p, bx - 0.85f, 1.15f, bx + 0.85f, 3.0f, 0.05f, 0.04f, 0.015f);
            text(m, providers, font, "2027", bx, 2.3f, 0.07f, 0.06f, 0xFFF2CF79);
            text(m, providers, font, "HAPPY NEW YEAR", bx, 1.78f, 0.07f, 0.0135f, 0xFFE9DCC0);
            text(m, providers, font, "· 4 CUT PHOTO ·", bx, 1.5f, 0.07f, 0.011f, 0xFFB9A26A);
            m.popPose();
        }
    }

    // ------------------------------------------------------------------ 뒷면 화면 (바깥 사람도 카운트다운을 본다)

    private static void backPanel(BellModel.Painter p, PoseStack m, GeoBuffers providers, Font font, float age, boolean shooting) {
        toFace(m, 2, S);
        p.use(T_WHITE, 0xFF0B0E18);
        p.lightOverride = FULL;
        p.box(-2.1f, 1.05f, 0f, 2.1f, 3.05f, 0.03f);
        p.lightOverride = -1;
        goldFrame(p, -2.25f, 0.92f, 2.25f, 3.18f, 0f, 0.13f, 0.05f);
        String big, small;
        if (shooting) {
            int shot = 0;
            while (shot < PhotoBooth.SHOTS - 1 && age >= cap(shot) + 6) shot++;
            float left = (cap(shot) - age) / 20f;
            big = left > 0f && left <= 3f ? Integer.toString((int) Math.ceil(left)) : (left > 3f ? "●" : "★");
            small = "● REC   " + (shot + 1) + " / " + PhotoBooth.SHOTS;
        } else {
            big = "2027";
            small = "NEW YEAR  4CUT  PHOTO";
        }
        text(m, providers, font, big, 0f, 2.2f, 0.035f, 0.07f, 0xFFF2CF79);
        text(m, providers, font, small, 0f, 1.42f, 0.035f, 0.022f, shooting ? 0xFFFF6A6A : 0xFFE9DCC0);
        m.popPose();
    }

    // ------------------------------------------------------------------ 실내

    /** 흑백 대리석 체크 바닥. */
    private static void floor(BellModel.Painter p) {
        for (int i = 0; i < 10; i++) {
            for (int j = 0; j < 12; j++) {
                float x = -IN + i * 0.5f, z = -IN + j * 0.5f;
                if (z >= IN && (x < -1.5f || x + 0.5f > 1.5f)) continue;   // 문 밖 칸은 문 폭만
                boolean light = ((i + j) & 1) == 0;
                p.use(light ? T_MARBLE : T_WHITE, light ? IVORY : MARBLE_DARK);
                p.box(x, 0f, z, x + 0.5f, 0.125f, z + 0.5f);
            }
        }
    }

    private static void interior(BellModel.Painter p, PoseStack m, float time, boolean back) {
        // 벽: 아래는 옻칠 징두리, 금 몰딩, 위는 짙은 남색 천
        float t = 0.03f;
        for (int side = -1; side <= 1; side += 2) {
            float x0 = side < 0 ? -IN : IN - t, x1 = side < 0 ? -IN + t : IN;
            p.use(T_WHITE, LACQUER_HI);
            p.box(x0, 0.125f, -IN, x1, 1.05f, IN);
            p.use(T_WOOL, WALL_IN);
            p.box(x0, 1.09f, -IN, x1, TOP - 0.05f, IN);
            p.use(T_GOLD, GOLD);
            float gx0 = side < 0 ? -IN + t : IN - t - 0.012f, gx1 = gx0 + 0.012f;
            p.box(gx0, 1.05f, -IN, gx1, 1.09f, IN);
        }
        if (back) {
            p.use(T_WHITE, LACQUER_HI);
            p.box(-IN, 0.125f, -IN, IN, 1.05f, -IN + t);
            p.use(T_WOOL, WALL_IN);
            p.box(-IN, 1.09f, -IN, IN, TOP - 0.05f, -IN + t);
            p.use(T_GOLD, GOLD);
            p.box(-IN, 1.05f, -IN + t, IN, 1.09f, -IN + t + 0.012f);
        }
        // 천장과 소프트박스
        p.use(T_WHITE, 0xFF13151C);
        p.box(-IN, TOP - 0.05f, -IN, IN, TOP, IN);
        p.use(T_GOLD, GOLD);
        p.box(-1.7f, TOP - 0.08f, -1.8f, 1.7f, TOP - 0.05f, 1.5f);
        p.use(T_LAMP, 0xFFFFF3E0);
        p.lightOverride = FULL;
        p.box(-1.6f, TOP - 0.085f, -1.7f, 1.6f, TOP - 0.08f, 1.4f);
        p.lightOverride = -1;

        // 옆벽: 늘어진 웜화이트 전구 줄 + 금 액자 둘
        for (int side = -1; side <= 1; side += 2) {
            float x = side * (IN - 0.045f);
            p.use(T_WHITE, 0xFF2E2A24);
            for (int k = 0; k < 40; k++) {
                float z0 = -IN + k * 0.125f;
                float y0 = sag(z0, 3.62f);
                p.box(x - 0.006f, y0 - 0.006f, z0, x + 0.006f, y0 + 0.006f, z0 + 0.125f);
            }
            p.lightOverride = FULL;
            for (int k = 0; k < 14; k++) {
                float z = -IN + 0.18f + k * 0.35f;
                float y = sag(z, 3.62f) - 0.04f;
                p.moving = true;
                p.use(T_LAMP, twinkle(time, k * 3 + (side > 0 ? 50 : 0)));
                p.box(x - 0.028f, y - 0.05f, z - 0.028f, x + 0.028f, y + 0.01f, z + 0.028f);
                p.moving = false;
            }
            p.lightOverride = -1;
            for (int fr = 0; fr < 2; fr++) {
                float fz = (fr == 0 ? -1.25f : 0.55f) * (side < 0 ? 1 : -1);
                m.pushPose();
                m.translate(x, 0f, fz);
                m.rotate(Axis.YP.rotationDegrees(-side * 90f));   // 평면 +z 가 실내 쪽
                p.use(T_WHITE, 0xFF101218);
                p.box(-0.42f, 1.45f, -0.005f, 0.42f, 2.55f, 0.01f);
                goldFrame(p, -0.42f, 1.45f, 0.42f, 2.55f, 0.01f, 0.04f, 0.015f);
                for (int c = 0; c < 2; c++) {
                    photoCell(p, -0.34f + c * 0.36f, 1.55f, -0.04f + c * 0.36f + 0.02f, 2.45f, 0.012f, SAMPLE_BG[(fr * 2 + c + side + 2) % SAMPLE_BG.length], fr * 5 + c);
                }
                m.popPose();
            }
        }
    }

    private static float sag(float z, float base) {
        float t = (z + IN) / (2 * IN);
        return base - 0.18f * Mth.sin(t * Mth.PI * 3f) * Mth.sin(t * Mth.PI * 3f);
    }

    /**
     * 사진 배경 (앞벽 안쪽, 카메라를 향한다): 프레임 색 벨벳 벽과 문 커튼(주름), 맨 위 소나무 가랜드, 그 아래 인사말,
     * 양옆으로 늘어진 전구 줄. 사진 위 끝이 배경벽에서 y 3.3 쯤이라 모두 그 아래에 둔다.
     */
    private static void backdrop(BellModel.Painter p, PoseStack m, GeoBuffers providers, Font font, PhotoFrames.Frame f, float time) {
        float z = IN - 0.04f;
        p.use(T_WOOL, f.backdrop());
        p.box(-IN, 0.125f, z, -1.5f, TOP - 0.05f, IN);
        p.box(1.5f, 0.125f, z, IN, TOP - 0.05f, IN);
        p.box(-1.5f, 3.0f, z, 1.5f, TOP - 0.05f, IN);
        // 커튼 (문 안쪽, 셔터처럼): 금 봉 + 주름 6장
        p.use(T_GOLD, GOLD);
        p.box(-1.58f, 2.9f, IN + 0.02f, 1.58f, 2.96f, IN + 0.1f);
        for (int i = 0; i < 6; i++) {
            float x0 = -1.5f + i * 0.5f;
            float sway = 0.012f * Mth.sin(time * 0.05f + i * 1.3f);
            boolean deep = (i & 1) == 0;
            float z0 = (deep ? IN + 0.06f : IN + 0.01f) + sway;
            p.moving = true;
            p.use(T_WOOL, deep ? f.pleat() : f.backdrop());
            p.box(x0, 0.125f, z0, x0 + 0.5f, 2.92f, z0 + 0.1f);
            p.moving = false;
        }
        // 이 아래는 카메라 쪽(-Z)을 보도록 평면을 돌려 그린다
        m.pushPose();
        m.translate(0f, 0f, z);
        m.rotate(Axis.YP.rotationDegrees(180f));
        garland(p, -2.45f, 0f, 3.27f, 0.2f, 0.1f, time, 301, 0.15f);
        garland(p, 0f, 2.45f, 3.27f, 0.2f, 0.1f, time, 337, 0.15f);
        bow(p, 0f, 3.24f, 0.18f);
        bow(p, -2.4f, 3.24f, 0.18f);
        bow(p, 2.4f, 3.24f, 0.18f);
        // 양옆 전구 줄: 가랜드에서 늘어져 사람들을 감싼다 (가운데는 얼굴과 인사말 자리로 비운다)
        float[] xs = {-2.32f, -2.0f, -1.68f, -1.36f, 1.36f, 1.68f, 2.0f, 2.32f};
        for (int i = 0; i < xs.length; i++) {
            float x = xs[i], yTop = 3.1f, yBot = 0.95f + 0.9f * h(400 + i);
            p.use(T_WHITE, 0xFF2E2A24);
            p.box(x - 0.004f, yBot, 0.05f, x + 0.004f, yTop, 0.058f);
            p.lightOverride = FULL;
            int nb = (int) ((yTop - yBot) / 0.2f);
            for (int k = 0; k <= nb; k++) {
                float y = yTop - k * 0.2f - 0.05f * h(500 + i * 13 + k);
                p.moving = true;
                p.use(T_LAMP, twinkle(time, 600 + i * 31 + k));
                p.box(x - 0.022f, y - 0.022f, 0.05f, x + 0.022f, y + 0.022f, 0.09f);
                p.moving = false;
            }
            p.lightOverride = -1;
        }
        m.popPose();
        // 인사말: 가랜드 아래, 머리 위 (사진에 찍히는 높이)
        m.pushPose();
        m.translate(0f, 0f, z - 0.01f);
        m.rotate(Axis.YP.rotationDegrees(180f));
        int ink = f.text() == 0xFFF5F5F0 ? 0xFFE8C15A : f.text();
        text(m, providers, font, "HAPPY NEW YEAR", 0f, 2.84f, 0f, 0.02f, ink);
        text(m, providers, font, "2027", 0f, 2.6f, 0f, 0.026f, ink);
        m.popPose();
    }

    /** 사진 위 모서리에 매달린 오너먼트 (금·샴페인·버건디·은). 머리보다 높아 사람을 가리지 않는다. */
    private static void ornaments(BellModel.Painter p, PoseStack m) {
        float[][] spots = {{2.2f, 2.15f, 3.25f, 0.11f}, {1.9f, 2.3f, 3.0f, 0.085f}, {2.28f, 1.75f, 2.88f, 0.075f}, {1.6f, 2.2f, 3.35f, 0.065f}};
        for (int side = -1; side <= 1; side += 2) {
            for (int k = 0; k < spots.length; k++) {
                float[] s = spots[k];
                int kind = (k + (side > 0 ? 1 : 0)) % 4;
                Identifier tex = kind == 0 ? T_GOLD : kind == 3 ? T_CHROME : T_WHITE;
                int col = kind == 0 ? GOLD : kind == 1 ? CHAMPAGNE : kind == 2 ? BURGUNDY : 0xFFE6E9F0;
                bauble(p, m, side * s[0], s[1], s[2], s[3], tex, col);
            }
        }
    }

    private static void bauble(BellModel.Painter p, PoseStack m, float x, float z, float y, float r, Identifier tex, int color) {
        p.use(T_GOLD, GOLD_DIM);
        p.box(x - 0.005f, y + r, z - 0.005f, x + 0.005f, TOP - 0.08f, z + 0.005f);
        p.use(T_GOLD, GOLD);
        p.box(x - r * 0.3f, y + r * 0.85f, z - r * 0.3f, x + r * 0.3f, y + r + 0.03f, z + r * 0.3f);
        p.use(tex, color);
        octagonY(p, m, x, z, r, y - r * 0.6f, y + r * 0.6f);
        octagonY(p, m, x, z, r * 0.68f, y - r, y + r);
    }

    /** 세로로 선 정팔각 기둥 (윗면이 팔각형). a = 중심에서 면까지 거리. */
    private static void octagonY(BellModel.Painter p, PoseStack m, float cx, float cz, float a, float y0, float y1) {
        float b = a * 0.4142f;
        for (int k = 0; k < 4; k++) {
            m.pushPose();
            m.translate(cx, 0f, cz);
            m.rotate(Axis.YP.rotationDegrees(k * 45f));
            float e = k * 0.0006f;
            p.box(-a, y0 + e, -b, a, y1 - e, b);
            m.popPose();
        }
    }

    // ------------------------------------------------------------------ 키오스크 (뒷벽 안쪽)

    private static void kiosk(BellModel.Painter p, PoseStack m, GeoBuffers providers, Font font, float age, boolean shooting, float flash) {
        float z0 = -IN + 0.03f, z1 = -IN + 0.15f;
        p.use(T_WHITE, LACQUER);
        p.box(-0.9f, 0.125f, z0, 0.9f, 2.75f, z1);
        p.use(T_GOLD, GOLD);
        p.box(-0.95f, 2.75f, z0, 0.95f, 2.82f, z1 + 0.02f);
        p.box(-0.95f, 0.125f, z0, 0.95f, 0.2f, z1 + 0.02f);
        p.box(-0.95f, 0.2f, z1, -0.9f, 2.75f, z1 + 0.02f);
        p.box(0.9f, 0.2f, z1, 0.95f, 2.75f, z1 + 0.02f);

        // 화면 (스스로 빛난다): 남색 바탕에 금 글자
        p.use(T_WHITE, 0xFF13203F);
        p.lightOverride = FULL;
        p.box(-0.65f, 0.95f, z1, 0.65f, 1.6f, z1 + 0.01f);
        p.lightOverride = -1;
        goldFrame(p, -0.69f, 0.91f, 0.69f, 1.64f, z1, 0.04f, 0.014f);

        // 카메라 후드 + 렌즈 (실제 촬영 시점은 이 렌즈 뒤, 벽 속)
        float cy = (float) PhotoBooth.CAM_Y;
        p.use(T_WHITE, 0xFF0E0F13);
        p.box(-0.2f, cy - 0.17f, z1, 0.2f, cy + 0.17f, z1 + 0.07f);
        p.use(T_GOLD, GOLD);
        p.box(-0.12f, cy - 0.12f, z1 + 0.07f, 0.12f, cy + 0.12f, z1 + 0.074f);
        p.use(T_WHITE, 0xFF3A4A66);
        p.box(-0.09f, cy - 0.09f, z1 + 0.074f, 0.09f, cy + 0.09f, z1 + 0.078f);

        // 링 라이트 (따뜻한 흰빛, 찍는 순간 하얗게)
        p.moving = true;
        p.use(T_LAMP, flash > 0f ? WHITE : 0xFFFFEBCC);
        p.lightOverride = FULL;
        m.pushPose();
        m.translate(0f, cy, z1 + 0.02f);
        for (int k = 0; k < 12; k++) {
            m.pushPose();
            m.rotate(Axis.ZP.rotationDegrees(k * 30f));
            p.box(-0.085f, 0.33f, -0.02f, 0.085f, 0.4f, 0.02f);
            m.popPose();
        }
        m.popPose();
        p.lightOverride = -1;
        p.moving = false;

        // 출력구: 촬영이 끝나면 사진 띠가 스르륵 나온다
        p.use(T_GOLD, GOLD);
        p.box(-0.26f, 0.47f, z1, 0.26f, 0.59f, z1 + 0.012f);
        p.use(T_WHITE, 0xFF0C0C0E);
        p.box(-0.22f, 0.5f, z1, 0.22f, 0.56f, z1 + 0.014f);
        float out = age - (PhotoBooth.TOTAL - 20);
        if (out > 0f && out < 220f) {
            float slide = Mth.clamp(out / 30f, 0f, 1f) * (1f - Mth.clamp((out - 190f) / 30f, 0f, 1f));
            p.moving = true;
            p.use(T_WHITE, WHITE);
            p.box(-0.1f, 0.53f - 0.3f * slide, z1, 0.1f, 0.54f, z1 + 0.016f + 0.06f * slide);
            p.moving = false;
        }

        // 화면 글자 (실내 쪽 +Z 를 향한다)
        String big, small;
        if (shooting) {
            int shot = 0;
            while (shot < PhotoBooth.SHOTS - 1 && age >= cap(shot) + 6) shot++;
            float left = (cap(shot) - age) / 20f;
            big = left > 0f && left <= 3f ? Integer.toString((int) Math.ceil(left)) : (left > 3f ? "♥" : "★");
            small = (shot + 1) + " / " + PhotoBooth.SHOTS;
        } else {
            big = "2027";
            small = "PHOTO";
        }
        text(m, providers, font, big, 0f, 1.32f, z1 + 0.012f, 0.026f, 0xFFF2CF79);
        text(m, providers, font, small, 0f, 1.06f, z1 + 0.012f, 0.011f, 0xFFE9DCC0);
        text(m, providers, font, "SMILE", 0f, 2.68f, z1 + 0.025f, 0.013f, 0xFFF2CF79);
    }

    /** (x, y, z) 에 가운데 정렬 글자. +Z 를 향한다. */
    private static void text(PoseStack m, GeoBuffers providers, Font font, String s, float x, float y, float z, float scale, int color) {
        if (font == null) return;
        m.pushPose();
        m.translate(x, y, z);
        m.scale(scale, -scale, scale);
        Component c = Component.literal(s);
        providers.text(m, c, -GeoBuffers.width(font, c) / 2f, -4f, color, false, 0, FULL);
        m.popPose();
    }
}
