package dev.newyear.countdown.client;

import dev.newyear.countdown.SetTargetPayload;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;

/**
 * 설정 화면. 왼쪽에서 갈래를 고르면 오른쪽에 그 갈래의 항목만 이름·값 한 줄씩 보인다.
 * 숨김 디버그: 화면 위 제목을 7번 연속 클릭하면 비밀번호 입력창이 뜨고, 통과하면 '디버그' 갈래가 생긴다.
 * 목표 시각을 임의의 시점으로 바꿔 카운트다운과 종료 연출을 즉시 테스트할 수 있다.
 */
public class SettingsScreen extends Screen {
    private static final DateTimeFormatter INPUT_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int UNLOCK_CLICKS = 7;
    private static final long CLICK_WINDOW_MS = 3000;
    private static final int TOP = 32, FOOT = 34, NAME = 0xFFE8E8EC, NOTE = 0xFFA0A4B0, HEAD = 0xFFFFD27A;
    private static final String K = "screen.newyearcountdown.";

    private enum Tab { HUD, GRAPHICS, FIREWORKS, SOUND, MEDIA, DEBUG }

    /** 마지막에 본 갈래 (게임을 켜 둔 동안). */
    private static Tab tab = Tab.HUD;

    private final Screen parent;
    private final ClientConfig cfg = ClientConfig.get();
    private Rows rows;
    private EditBox dateField;
    private Component message = Component.empty();
    private int titleClicks = 0;
    private long lastTitleClick = 0;

    public SettingsScreen(Screen parent) {
        super(Component.translatable(K + "title"));
        this.parent = parent;
    }

    // ------------------------------------------------------------------ 짜임

    @Override
    protected void init() {
        if (tab == Tab.DEBUG && !DebugAccess.unlocked()) tab = Tab.HUD;
        int side = Math.clamp(width / 5, 74, 110), total = Math.min(width - 16, side + 330), left = (width - total) / 2;
        int y = TOP + 2;
        for (Tab t : Tab.values()) {
            if (t == Tab.DEBUG && !DebugAccess.unlocked()) continue;
            Button b = Button.builder(Component.translatable(K + "tab." + t.name().toLowerCase(java.util.Locale.ROOT)), x -> {
                tab = t;
                message = Component.empty();
                rebuildWidgets();
            }).bounds(left, y, side, 20).build();
            b.active = t != tab;
            addRenderableWidget(b);
            y += 23;
        }
        dateField = null;
        rows = new Rows(left + side + 6, total - side - 6, height - TOP - FOOT);
        switch (tab) {
            case HUD -> hud();
            case GRAPHICS -> graphics();
            case FIREWORKS -> fireworks();
            case SOUND -> sound();
            case MEDIA -> media();
            case DEBUG -> debug();
        }
        addRenderableWidget(rows);
        addRenderableWidget(Button.builder(Component.translatable(K + "done"), b -> onClose()).bounds(width / 2 - 100, height - 27, 200, 20).build());
    }

    private void hud() {
        toggle("hud", () -> cfg.enabled, v -> cfg.enabled = v);
        cycle("position", ClientConfig.Position.values().length, () -> cfg.position.ordinal(), i -> cfg.position = ClientConfig.Position.values()[i],
                i -> Component.translatable(ClientConfig.Position.values()[i].key()));
        cycle("scale", ClientConfig.SCALES.length, () -> Math.floorMod(cfg.scaleIndex, ClientConfig.SCALES.length), i -> cfg.scaleIndex = i,
                i -> percent(Math.round(ClientConfig.SCALES[i] * 100)));
        cycle("theme", HudTheme.values().length, () -> cfg.theme.ordinal(), i -> cfg.theme = HudTheme.values()[i], i -> Component.translatable(HudTheme.values()[i].key()));
    }

    private void graphics() {
        head("level");
        levels();
        slider("render_scale", 50, 100, 5, cfg.renderScale, v -> cfg.renderScale = v, SettingsScreen::percent);
        head("casino");
        named("machine_detail", 3, () -> cfg.machineDetail, v -> cfg.machineDetail = v);
        slider("machine_distance", 16, 96, 8, cfg.machineDistance, v -> cfg.machineDistance = v, v -> Component.translatable(K + "blocks", v));
        head("decor");
        slider("decor_distance", 25, 100, 5, cfg.decorDistance, v -> cfg.decorDistance = v, SettingsScreen::percent);
        toggle("decor_glow", () -> cfg.decorGlow, v -> cfg.decorGlow = v);
        named("decor_effects", 3, () -> cfg.decorEffects, v -> cfg.decorEffects = v);
        head("vanilla");
        wide(Button.builder(Component.translatable(K + "video"), b -> {
            ClientConfig.save();
            minecraft.gui.setScreen(new VideoSettingsScreen(this, minecraft, minecraft.options));
        }).build());
    }

    private void fireworks() {
        named("fw_quality", 5, () -> cfg.fireworksQuality, v -> cfg.fireworksQuality = v);
        toggle("fw_auto", () -> cfg.fireworksAuto, v -> cfg.fireworksAuto = v);
        toggle("fw_light", () -> cfg.fireworksLight, v -> cfg.fireworksLight = v);
        toggle("fw_smoke", () -> cfg.fireworksSmoke, v -> cfg.fireworksSmoke = v);
        toggle("fw_clouds", () -> cfg.fireworksClearClouds, v -> cfg.fireworksClearClouds = v);
        head("cigar");
        named("cigar_quality", 5, () -> cfg.cigarQuality, v -> cfg.cigarQuality = v);
        toggle("cigar_smoke", () -> cfg.cigarSmoke, v -> cfg.cigarSmoke = v);
        toggle("cigar_auto", () -> cfg.cigarAuto, v -> cfg.cigarAuto = v);
    }

    private void sound() {
        toggle("tick", () -> cfg.tickSound, v -> cfg.tickSound = v);
        slider("fw_sound_volume", 0, 100, 1, (int) Math.round(cfg.fireworksSoundVolume * 100), v -> {
            cfg.fireworksSoundVolume = v / 100.0;
            minecraft.getSoundManager().refreshCategoryVolume(SoundSource.MASTER);
        }, SettingsScreen::percent);
        toggle("fw_music", () -> cfg.fireworksMusic, v -> cfg.fireworksMusic = v);
        slider("fw_music_volume", 0, 100, 1, (int) Math.round(cfg.fireworksMusicVolume * 100), v -> {
            cfg.fireworksMusicVolume = v / 100.0;
            minecraft.getSoundManager().refreshCategoryVolume(SoundSource.MASTER);
        }, SettingsScreen::percent);
    }

    private void media() {
        toggle("discord_media", () -> cfg.discordMedia, v -> cfg.discordMedia = v);
        toggle("replay_record", () -> cfg.replayRecord, v -> {
            cfg.replayRecord = v;
            if (!v) dev.newyear.countdown.client.replay.ReplayRecorder.clear();
        });
        toggle("jjan_self", () -> cfg.jjanShowSelf, v -> cfg.jjanShowSelf = v);
    }

    private void debug() {
        rows.add(new Text(Component.translatable("debug.newyearcountdown.field_hint", ClientCountdown.zone().getId()), NOTE));
        dateField = new EditBox(font, 0, 0, rows.getRowWidth() - 4, 20, Component.empty());
        dateField.setMaxLength(19);
        dateField.setValue(INPUT_FORMAT.format(Instant.ofEpochMilli(ClientCountdown.targetMs()).atZone(ClientCountdown.zone())));
        dateField.moveCursorToStart(false);
        wide(dateField);
        wide(Button.builder(Component.translatable("debug.newyearcountdown.apply"), b -> applyDateField()).build(),
                Button.builder(Component.translatable("debug.newyearcountdown.reset"), b -> {
                    message = Component.empty();
                    send(SetTargetPayload.RESET, 0, -1);
                }).build());
        wide(quick("in10s", 10), quick("in1m", 60));
        wide(quick("in10m", 600), quick("in1h", 3600));
    }

    // ------------------------------------------------------------------ 줄 만들기

    private static Component percent(int v) {
        return Component.literal(v + "%");
    }

    private void head(String key) {
        rows.add(new Text(Component.translatable(K + "head." + key), HEAD));
    }

    private void wide(AbstractWidget... w) {
        rows.add(new Line(null, w));
    }

    /** 이름은 왼쪽에, 고르는 단추나 막대는 오른쪽에. 설명은 둘 중 어디에 올려도 보인다. */
    private void row(String key, AbstractWidget w) {
        w.setTooltip(Tooltip.create(Component.translatable(K + key + ".tip")));
        rows.add(new Line(Component.translatable(K + key), w));
    }

    private void toggle(String key, BooleanSupplier get, Consumer<Boolean> set) {
        cycle(key, 2, () -> get.getAsBoolean() ? 1 : 0, i -> set.accept(i == 1), i -> Component.translatable(K + (i == 1 ? "on" : "off")));
    }

    private void named(String key, int count, IntSupplier get, IntConsumer set) {
        cycle(key, count, get, set, i -> Component.translatable(K + key + "." + i));
    }

    /** 왼쪽 단추는 다음, SHIFT 를 누른 채면 이전 값. */
    private void cycle(String key, int count, IntSupplier get, IntConsumer set, IntFunction<Component> label) {
        row(key, Button.builder(label.apply(Math.clamp(get.getAsInt(), 0, count - 1)), b -> {
            set.accept(Math.floorMod(get.getAsInt() + (minecraft.hasShiftDown() ? -1 : 1), count));
            b.setMessage(label.apply(get.getAsInt()));
        }).build());
    }

    private void slider(String key, int min, int max, int step, int now, IntConsumer set, IntFunction<Component> label) {
        row(key, new Slider(min, max, step, now, set, label));
    }

    private void levels() {
        GraphicsLevel now = GraphicsLevel.of(cfg);
        List<AbstractWidget> all = new ArrayList<>();
        for (GraphicsLevel l : GraphicsLevel.values()) {
            Button b = Button.builder(Component.translatable(l.key()), x -> {
                l.choose(minecraft);
                double at = rows.scrollAmount();
                rebuildWidgets();
                rows.setScrollAmount(at);
            }).tooltip(Tooltip.create(Component.translatable(l.key() + ".tip"))).build();
            all.add(b);
        }
        rows.add(new Levels(all));
        String note = now == null ? K + "level.custom.tip" : now.key() + ".tip";
        if (GraphicsLevel.weakDevice() && now != GraphicsLevel.LAPTOP) note = K + "level.weak";
        for (FormattedCharSequence s : font.split(Component.translatable(note), rows.getRowWidth() - 4)) rows.add(new Text(s, NOTE));
    }

    private Button quick(String key, int seconds) {
        return Button.builder(Component.translatable("debug.newyearcountdown." + key), b -> {
            message = Component.empty();
            send(SetTargetPayload.RELATIVE_SECONDS, seconds, System.currentTimeMillis() + seconds * 1000L);
        }).build();
    }

    // ------------------------------------------------------------------ 디버그

    private void applyDateField() {
        try {
            long ms = LocalDateTime.parse(dateField.getValue().trim(), INPUT_FORMAT)
                    .atZone(ClientCountdown.zone()).toInstant().toEpochMilli();
            message = Component.empty();
            send(SetTargetPayload.ABSOLUTE, ms, ms);
        } catch (Exception e) {
            message = Component.translatable("debug.newyearcountdown.bad_format").withStyle(s -> s.withColor(0xFF6B6B));
        }
    }

    /** 서버로 보낼 수 있으면 서버에 요청(전원에게 반영), 아니면 내 화면에만 로컬 적용. */
    private void send(int mode, long value, long localTargetMs) {
        if (ClientPlayNetworking.canSend(SetTargetPayload.ID)) {
            ClientPlayNetworking.send(new SetTargetPayload(mode, value));
        } else if (mode == SetTargetPayload.RESET) {
            ClientCountdown.reset();
        } else {
            ClientCountdown.setLocalDebug(localTargetMs);
            message = Component.translatable("debug.newyearcountdown.local_only").withStyle(s -> s.withColor(0xFFC857));
        }
    }

    private static String formatRemaining(long ms) {
        if (ms <= 0) return "0";
        Duration d = Duration.ofMillis(ms);
        return String.format("%dd %02d:%02d:%02d", d.toDays(), d.toHoursPart(), d.toMinutesPart(), d.toSecondsPart());
    }

    // ------------------------------------------------------------------ 그리기와 입력

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        super.extractRenderState(ctx, mouseX, mouseY, delta);
        ctx.centeredText(font, title, width / 2, 13, 0xFFFFFFFF);
        if (tab == Tab.GRAPHICS && minecraft.level != null) {
            // 바꾸면서 바로 견줘 볼 수 있게
            Component fps = Component.translatable(K + "fps", minecraft.getFps());
            ctx.text(font, fps, rows.getRight() - font.width(fps), 13, NOTE);
        }
        if (tab == Tab.DEBUG) {
            long rem = ClientCountdown.targetMs() - ClientCountdown.now();
            int x = rows.getX() + rows.getWidth() / 2;
            ctx.centeredText(font, Component.translatable("debug.newyearcountdown.status", CountdownHud.formatTarget(), formatRemaining(rem)), x, height - 58, NOTE);
            if (!message.getString().isEmpty()) ctx.centeredText(font, message, x, height - 46, 0xFFFFFFFF);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // 제목 영역을 연속 클릭하면 디버그 해제
        boolean onTitle = event.y() >= 8 && event.y() <= 25 && Math.abs(event.x() - width / 2.0) <= font.width(title) / 2.0 + 6;
        if (onTitle && event.button() == 0 && !DebugAccess.unlocked()) {
            long now = System.currentTimeMillis();
            titleClicks = (now - lastTitleClick > CLICK_WINDOW_MS) ? 1 : titleClicks + 1;
            lastTitleClick = now;
            if (titleClicks >= UNLOCK_CLICKS) {
                titleClicks = 0;
                tab = Tab.DEBUG;
                Minecraft.getInstance().gui.setScreen(new PasswordScreen(this));
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void onClose() {
        ClientConfig.save();
        Minecraft.getInstance().gui.setScreen(parent);
    }

    // ------------------------------------------------------------------ 목록

    private abstract static class Row extends ContainerObjectSelectionList.Entry<Row> {
        final List<AbstractWidget> widgets = new ArrayList<>();

        int tall() {
            return 24;
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return widgets;
        }

        void place(GuiGraphicsExtractor g, AbstractWidget w, int x, int width, int mouseX, int mouseY, float delta) {
            w.setRectangle(width, 20, x, getContentY());
            w.extractRenderState(g, mouseX, mouseY, delta);
        }
    }

    private final class Rows extends ContainerObjectSelectionList<Row> {
        Rows(int x, int width, int height) {
            super(SettingsScreen.this.minecraft, width, height, TOP, 24);
            setX(x);
        }

        void add(Row r) {
            addEntry(r, r.tall());
        }

        @Override
        public int getRowWidth() {
            return width - 14;
        }

        @Override
        public int getRowLeft() {
            return getX() + 4;
        }

        @Override
        protected int scrollBarX() {
            return getRight() - 6;
        }
    }

    /** 이름 + 단추 하나, 또는 이름 없이 줄을 나눠 갖는 단추들. */
    private final class Line extends Row {
        private final Component name;

        Line(Component name, AbstractWidget... w) {
            this.name = name;
            widgets.addAll(List.of(w));
        }

        @Override
        public void extractContent(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean hovered, float delta) {
            int x = getContentX(), w = getContentWidth();
            if (name == null) {
                int n = widgets.size(), one = (w - 4 * (n - 1)) / n;
                for (int i = 0; i < n; i++) place(g, widgets.get(i), x + i * (one + 4), one, mouseX, mouseY, delta);
                return;
            }
            int button = Math.clamp(w * 45 / 100, 84, 150);
            List<FormattedCharSequence> lines = font.split(name, w - button - 6);
            int top = getContentY() + 6 - (Math.min(lines.size(), 2) - 1) * 5;
            for (int i = 0; i < Math.min(lines.size(), 2); i++) g.text(font, lines.get(i), x + 2, top + i * 10, NAME);
            place(g, widgets.getFirst(), x + w - button, button, mouseX, mouseY, delta);
        }
    }

    /** 전체 수준: 다섯 단추 중 지금 것이 밝게 둘러싸인다. */
    private final class Levels extends Row {
        Levels(List<AbstractWidget> all) {
            widgets.addAll(all);
        }

        @Override
        public void extractContent(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean hovered, float delta) {
            int n = widgets.size(), x = getContentX(), w = getContentWidth(), y = getContentY();
            GraphicsLevel now = GraphicsLevel.of(cfg);
            for (int i = 0; i < n; i++) {
                int a = x + i * (w + 2) / n, b = x + (i + 1) * (w + 2) / n - 2;
                place(g, widgets.get(i), a, b - a, mouseX, mouseY, delta);
                if (now != null && now.ordinal() == i) g.outline(a, y, b - a, 20, HEAD);
            }
        }
    }

    private final class Text extends Row {
        private final FormattedCharSequence text;
        private final int color;

        Text(Component text, int color) {
            this(text.getVisualOrderText(), color);
        }

        Text(FormattedCharSequence text, int color) {
            this.text = text;
            this.color = color;
        }

        @Override
        int tall() {
            return color == HEAD ? 18 : 12;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean hovered, float delta) {
            g.text(font, text, getContentX() + 2, getContentY() + (color == HEAD ? 5 : 0), color);
        }
    }

    private static final class Slider extends AbstractSliderButton {
        private final int min, max, step;
        private final IntConsumer set;
        private final IntFunction<Component> label;
        private int last;

        Slider(int min, int max, int step, int now, IntConsumer set, IntFunction<Component> label) {
            super(0, 0, 100, 20, label.apply(now), (now - min) / (double) (max - min));
            this.min = min;
            this.max = max;
            this.step = step;
            this.set = set;
            this.label = label;
            this.last = now;
        }

        private int now() {
            return Math.min(max, min + (int) Math.round(value * (max - min) / step) * step);
        }

        @Override
        protected void updateMessage() {
            setMessage(label.apply(now()));
        }

        @Override
        protected void applyValue() {
            if (now() != last) set.accept(last = now());
        }

        @Override
        public boolean mouseScrolled(double x, double y, double dx, double dy) {
            return false;   // 휠은 목록을 넘긴다
        }
    }
}
