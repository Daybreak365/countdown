package dev.newyear.countdown.client.replay;

import com.mojang.blaze3d.Blaze3D;
import dev.newyear.countdown.client.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 영상 만들기 화면. 고르기(길이·구간·프레임·시네마 띠) → 만들기를 누르면 뒤에서 만들고, 여기엔 작은 진행 창만 뜬다.
 * 최소화(또는 Esc)하면 게임을 계속하고 진행은 오른쪽 위에 작게 보인다. 이 창을 띄워 두면 더 빨리 만든다.
 */
public final class ReplayScreen extends Screen {
    private static final int[] LENGTHS = {30, 60, 120, 180};
    private boolean progress;
    private Button lengthB, rangeB, fpsB, barB, focusB, recB;

    public ReplayScreen() {
        super(Component.literal("새해 영상 만들기"));
        progress = ReplayExport.active();
    }

    @Override
    protected void init() {
        clearWidgets();
        if (progress) {
            initProgress();
            return;
        }
        ClientConfig cfg = ClientConfig.get();
        int cx = width / 2, y = height / 2 - 74;
        lengthB = addRenderableWidget(Button.builder(Component.empty(), b -> {
            int i = 0;
            while (i < LENGTHS.length && LENGTHS[i] != cfg.replaySeconds) i++;
            cfg.replaySeconds = LENGTHS[(i + 1) % LENGTHS.length];
            save();
        }).bounds(cx - 152, y, 150, 20).build());
        rangeB = addRenderableWidget(Button.builder(Component.empty(), b -> {
            cfg.replayHighlight = !cfg.replayHighlight;
            save();
        }).bounds(cx + 2, y, 150, 20).build());
        fpsB = addRenderableWidget(Button.builder(Component.empty(), b -> {
            cfg.replayFps = cfg.replayFps == 60 ? 30 : 60;
            save();
        }).bounds(cx - 152, y + 24, 150, 20).build());
        barB = addRenderableWidget(Button.builder(Component.empty(), b -> {
            cfg.replayLetterbox = !cfg.replayLetterbox;
            save();
        }).bounds(cx + 2, y + 24, 150, 20).build());
        focusB = addRenderableWidget(Button.builder(Component.empty(), b -> {
            cfg.replayFocusMe = !cfg.replayFocusMe;
            save();
        }).bounds(cx - 152, y + 48, 304, 20).build());
        recB = addRenderableWidget(Button.builder(Component.empty(), b -> {
            cfg.replayRecord = !cfg.replayRecord;
            if (!cfg.replayRecord) ReplayRecorder.clear();
            save();
        }).bounds(cx - 152, y + 72, 304, 20).build());
        addRenderableWidget(Button.builder(Component.literal("만들기"), b -> begin()).bounds(cx - 152, y + 152, 150, 20).build());
        addRenderableWidget(Button.builder(Component.literal("닫기"), b -> onClose()).bounds(cx + 2, y + 152, 150, 20).build());
        labels();
    }

    /** 진행 창 (가운데 아래쪽의 작은 판). */
    private static final int PW = 300, PH = 62;

    private int panelX() {
        return (width - PW) / 2;
    }

    private int panelY() {
        return height - PH - 24;
    }

    private void initProgress() {
        int x = panelX(), y = panelY() + PH - 26;
        ReplayExport.Job j = ReplayExport.current();
        boolean done = j == null || !j.running();
        if (!done) {
            addRenderableWidget(Button.builder(Component.literal("최소화"), b -> onClose()).bounds(x + 8, y, 138, 20).build());
            addRenderableWidget(Button.builder(Component.literal("그만두기"), b -> {
                ReplayExport.cancel();
                init();
            }).bounds(x + PW - 146, y, 138, 20).build());
        } else {
            if (j != null && j.state == ReplayExport.State.DONE) {
                addRenderableWidget(Button.builder(Component.literal("폴더 열기"), b -> Blaze3D.openPath(j.out.getParentFile().toPath()))
                        .bounds(x + 8, y, 138, 20).build());
            }
            addRenderableWidget(Button.builder(Component.literal("닫기"), b -> onClose()).bounds(x + PW - 146, y, 138, 20).build());
        }
    }

    private void save() {
        ClientConfig.save();
        labels();
    }

    private void labels() {
        ClientConfig cfg = ClientConfig.get();
        int s = cfg.replaySeconds;
        lengthB.setMessage(Component.literal("길이: " + (s >= 60 ? s / 60 + "분" : s + "초")));
        rangeB.setMessage(Component.literal(cfg.replayHighlight ? "구간: 가장 볼만한 곳" : "구간: 마지막 " + (s >= 60 ? s / 60 + "분" : s + "초")));
        fpsB.setMessage(Component.literal("부드럽기: " + cfg.replayFps + "fps"));
        barB.setMessage(Component.literal("시네마 띠: " + (cfg.replayLetterbox ? "켜기" : "끄기")));
        focusB.setMessage(Component.literal("주인공: " + (cfg.replayFocusMe ? "나 (내 모습이 많이 나와요)" : "모두 (불꽃과 사람들 골고루)")));
        recB.setMessage(Component.literal("최근 3분 기록: " + (cfg.replayRecord ? "켜짐" : "꺼짐 (영상을 만들 수 없어요)")));
    }

    private String err;

    private void begin() {
        ClientConfig cfg = ClientConfig.get();
        err = ReplayExport.start(cfg.replaySeconds, cfg.replayFps, cfg.replayLetterbox, cfg.replayHighlight, cfg.replayFocusMe);
        if (err == null) {
            progress = true;
            init();
        }
    }

    @Override
    public boolean isPauseScreen() {
        // 뒤에서 만드는 동안 게임은 그대로 흘러간다 (고르는 동안만 멈춘다)
        return !progress;
    }

    /** 진행 창에서 닫기·Esc 는 최소화: 만들기는 계속된다 (그만두기는 단추로). */
    @Override
    public void onClose() {
        super.onClose();
    }

    @Override
    public void tick() {
        if (!progress) return;
        // 끝나면 단추를 바꾼다
        ReplayExport.Job j = ReplayExport.current();
        boolean running = j != null && j.running();
        if (running != wasRunning) {
            wasRunning = running;
            init();
        }
    }

    private boolean wasRunning = true;

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        if (!progress) super.extractBackground(ctx, mouseX, mouseY, delta);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        if (progress) {
            int x = panelX(), y = panelY();
            ctx.fill(x, y, x + PW, y + PH, 0xC0101018);
            ctx.fill(x, y, x + PW, y + 1, 0x40FFFFFF);
            double p = ReplayExport.progress();
            String st = ReplayExport.status();
            while (font.width(st) > PW - 16 && st.length() > 4) st = st.substring(0, st.length() - 2) + "…";
            ctx.text(font, st, x + 8, y + 7, 0xFFFFFFFF);
            int bw = PW - 16;
            ctx.fill(x + 8, y + 20, x + 8 + bw, y + 24, 0xFF3A3A44);
            ctx.fill(x + 8, y + 20, x + 8 + (int) (bw * p), y + 24, 0xFFFFC857);
            ReplayExport.Job j = ReplayExport.current();
            if (j != null && j.running()) {
                ctx.centeredText(font, "최소화해도 계속 만들어요 · 이 창을 띄워 두면 더 빨라요", width / 2, y - 12, 0xFFCFCFCF);
            }
            super.extractRenderState(ctx, mouseX, mouseY, delta);
            return;
        }
        super.extractRenderState(ctx, mouseX, mouseY, delta);
        int cx = width / 2, y = height / 2 - 74;
        ctx.centeredText(font, title, cx, y - 30, 0xFFFFFFFF);
        double rec = ReplayRecorder.recordedSeconds();
        ctx.centeredText(font, "지금까지 기록: " + (int) rec / 60 + "분 " + (int) rec % 60 + "초 (최대 3분)", cx, y - 16, 0xFFB8C0D0);
        String ff = VideoSink.findFfmpeg(Minecraft.getInstance().gameDirectory) != null
                ? "ffmpeg 이 있어 MP4 로 저장해요."
                : "ffmpeg 이 없어 AVI(720p·30fps)로 저장해요. ffmpeg 을 깔면 MP4 로 저장돼요.";
        int ly = y + 100;
        ctx.centeredText(font, "뒤에서 만드는 동안 계속 플레이할 수 있어요. 끝나면 replays 폴더에 저장돼요.", cx, ly, 0xFFCFCFCF);
        ctx.centeredText(font, ff, cx, ly + 12, 0xFFCFCFCF);
        ctx.centeredText(font, "영상 크기는 1920×1080 (창이 작으면 1280×720). 불꽃놀이를 본 곳 가까이에 있어 주세요.", cx, ly + 24, 0xFFCFCFCF);
        if (err != null) ctx.centeredText(font, err, cx, y + 176, 0xFFFF8080);
    }
}
