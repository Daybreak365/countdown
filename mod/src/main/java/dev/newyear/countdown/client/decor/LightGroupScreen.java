package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.decor.DecorField;
import dev.newyear.countdown.decor.DecorLights;
import dev.newyear.countdown.decor.DecorPackets;
import dev.newyear.countdown.decor.LightGroup;
import dev.newyear.countdown.decor.LightRehearsal;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** 카운트다운 조명 그룹 창: 왼쪽에 그룹 목록, 오른쪽에 고른 그룹의 설정, 아래에 리허설. */
public final class LightGroupScreen extends Screen {
    private static final int W = 420, SIDE = 126, PANEL = 0xF0101216, LINE = 0x40FFFFFF, GOLD = 0xFFF4CB3C, TEXT = 0xFFE4E8EE, DIM = 0xFFA9B2BD;
    private static final int[] FROM = {310, 65, 18, 0};
    private final Screen parent;
    private String chosen, typed = "";
    private LightGroup edit;
    private boolean dirty, sure;
    private int left, top, bottom, page, quiet;
    private final List<Object[]> labels = new ArrayList<>();

    public LightGroupScreen(Screen parent) {
        this(parent, "");
    }

    LightGroupScreen(Screen parent, String chosen) {
        super(t("title"));
        this.parent = parent;
        this.chosen = chosen;
        if (!chosen.isEmpty() && !ClientLights.groups().containsKey(chosen)) typed = chosen;
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("lights.newyearcountdown." + key, args);
    }

    static Component value(String key, String v) {
        return Component.translatableWithFallback("lights.newyearcountdown." + (key.equals("preset") ? "preset." : "value.") + v, v);
    }

    private static void send(String op, String name, int number, CompoundTag t) {
        ClientPlayNetworking.send(new DecorPackets.GroupC2S(op, name, number, t));
    }

    /** 서버에서 새로 왔다. 내가 고치는 중이면 그대로 둔다. */
    void synced() {
        LightGroup g = ClientLights.groups().get(chosen);
        if (dirty || quiet > 0 && g != null && edit != null) return;
        rebuildWidgets();
    }

    private void set(String key, String v) {
        LightGroup g = edit.with(key, v);
        if (g == null) return;
        edit = g;
        dirty = true;
        quiet = 20;
    }

    private void flush() {
        if (dirty && edit != null) send("put", edit.name(), 0, edit.toNbt());
        dirty = false;
    }

    @Override
    protected void init() {
        labels.clear();
        left = (width - W) / 2;
        top = Math.max(22, height / 2 - 112);
        bottom = Math.min(height - 6, top + 226);
        List<String> all = new ArrayList<>(ClientLights.groups().keySet());
        if (!all.contains(chosen)) chosen = all.isEmpty() ? "" : all.getFirst();
        if (!dirty || edit == null || !edit.name().equals(chosen)) edit = ClientLights.groups().get(chosen);
        int y = top + 20, rows = Math.max(1, (bottom - 72 - y) / 18), pages = Math.max(1, (all.size() + rows - 1) / rows);
        page = Math.min(page, pages - 1);
        for (String n : all.subList(page * rows, Math.min(all.size(), page * rows + rows))) {
            Button b = Button.builder(Component.literal(n), q -> {
                flush();
                chosen = n;
                sure = false;
                rebuildWidgets();
            }).bounds(left + 6, y, SIDE - 12, 17).build();
            b.active = !n.equals(chosen);
            addRenderableWidget(b);
            y += 18;
        }
        if (pages > 1) addRenderableWidget(Button.builder(Component.literal((page + 1) + " / " + pages + " ▸"), b -> {
            page = (page + 1) % pages;
            rebuildWidgets();
        }).bounds(left + SIDE - 50, top + 3, 44, 14).build());
        EditBox name = new EditBox(font, left + 6, bottom - 46, SIDE - 12, 16, t("name"));
        name.setMaxLength(24);
        name.setValue(typed);
        name.setHint(t("name").copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        Button make = Button.builder(t("make"), b -> {
            flush();
            chosen = LightGroup.name(name.getValue());
            typed = "";
            name.setValue("");
            quiet = 0;
            send("put", chosen, 0, LightGroup.of(chosen).with("enabled", "true").toNbt());
        }).bounds(left + 6, bottom - 26, SIDE - 12, 18).build();
        name.setResponder(s -> {
            typed = s;
            make.active = !LightGroup.name(s).isEmpty() && !ClientLights.groups().containsKey(LightGroup.name(s));
        });
        make.active = !LightGroup.name(typed).isEmpty() && !all.contains(LightGroup.name(typed));
        addRenderableWidget(name);
        addRenderableWidget(make);
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(left + W - 42, top - 18, 42, 16).build());
        settings();
    }

    /** 고른 그룹의 설정. 두 줄로 나란히. */
    private void settings() {
        int x = left + SIDE + 8, w = W - SIDE - 14, cw = (w - 8) / 2, y0 = top + 22, i = 0;
        if (edit != null) {
            for (String k : LightGroup.KEYS) {
                if (k.startsWith("color") && !edit.preset().equals("custom") || (k.equals("delay") || k.equals("step")) && !edit.sequence()) continue;
                int cx = x + i % 2 * (cw + 8), y = y0 + i / 2 * 22, half = 74;
                i++;
                labels.add(new Object[]{t("key." + k), cx, y + 5});
                int[] r = LightGroup.RANGES.get(k);
                if (r != null) addRenderableWidget(new DecorScreen.Slider(cx + cw - half, half, r[0], r[1], Integer.parseInt(edit.get(k)), v -> set(k, String.valueOf(v)))).setY(y);
                else if (k.startsWith("color") || k.equals("normal")) {
                    EditBox hex = new EditBox(font, cx + cw - half, y + 1, half, 17, t("key." + k));
                    hex.setMaxLength(7);
                    hex.setValue(edit.get(k));
                    hex.setResponder(s -> {
                        if (k.equals("normal") && (s.isBlank() || s.equals("none"))) set(k, "none");
                        else if (DecorField.color(s) >= 0 && s.replace("#", "").length() == 6) set(k, s);
                    });
                    if (k.equals("normal")) hex.setTooltip(Tooltip.create(t("normal_tip")));
                    addRenderableWidget(hex);
                } else {
                    List<String> values = k.equals("preset") ? LightGroup.PRESETS : List.of("true", "false");
                    addRenderableWidget(CycleButton.<String>builder(v -> value(k, v), edit.get(k)).withValues(values).displayOnlyValue().create(cx + cw - half, y, half, 19, t("key." + k), (b, v) -> {
                        set(k, v);
                        if (k.equals("preset") || k.equals("sequence")) rebuildWidgets();
                    }));
                }
            }
        }
        // 리허설: 고른 그룹 / 모두
        int by = bottom - 48, bw = (w - 9) / 4;
        for (int k = 0; k < FROM.length; k++) {
            int from = FROM[k];
            addRenderableWidget(Button.builder(t("from." + k), b -> {
                flush();
                send("rehearse", all() ? LightRehearsal.ALL : chosen, from, new CompoundTag());
            }).bounds(x + k * (bw + 3), by, bw, 18).tooltip(Tooltip.create(t("from_tip"))).build()).active = !ClientLights.groups().isEmpty();
        }
        int b3 = (w - 6) / 3;
        addRenderableWidget(CycleButton.<String>builder(v -> t("target." + v), everyone ? "all" : "one").withValues("one", "all").displayOnlyValue().create(x, by + 21, b3, 18, t("target"), (b, v) -> everyone = v.equals("all")));
        Button stop = Button.builder(t("stop"), b -> send("stop", "", 0, new CompoundTag())).bounds(x + b3 + 3, by + 21, b3, 18).build();
        addRenderableWidget(stop);
        Button remove = Button.builder(t(sure ? "remove_sure" : "remove"), b -> {
            if (sure) {
                dirty = false;
                send("delete", chosen, 0, new CompoundTag());
            }
            sure = !sure;
            quiet = 0;
            rebuildWidgets();
        }).bounds(x + (b3 + 3) * 2, by + 21, b3, 18).build();
        remove.active = edit != null;
        addRenderableWidget(remove);
    }

    private boolean everyone = true;

    private boolean all() {
        return everyone || chosen.isEmpty();
    }

    @Override
    public void tick() {
        if (quiet > 0) quiet--;
        if (quiet % 4 == 0) flush();
    }

    @Override
    public void removed() {
        flush();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(left, top - 22, left + W, top, 0xB0000000);
        g.fill(left, top, left + W, bottom, PANEL);
        g.outline(left, top, W, bottom - top, LINE);
        g.fill(left + SIDE, top, left + SIDE + 1, bottom, LINE);
        g.text(font, title, left + 2, top - 13, GOLD);
        g.text(font, t("groups"), left + 7, top + 7, DIM);
        int x = left + SIDE + 8;
        if (edit == null) {
            int y = top + 30;
            for (var line : font.split(t("empty"), W - SIDE - 20)) {
                g.text(font, line, x, y, DIM);
                y += 12;
            }
        } else {
            g.text(font, edit.name(), x, top + 7, TEXT);
            String dim = minecraft.level == null ? "" : minecraft.level.dimension().identifier().toString();
            int n = 0;
            for (DecorLights.Member m : ClientLights.lights(dim).values()) if (m.group().equals(edit.name())) n++;
            Component count = t("count", n + DecorGpu.count(edit.name()));
            g.text(font, count, left + W - 8 - font.width(count), top + 7, DIM);
            for (Object[] l : labels) g.text(font, (Component) l[0], (Integer) l[1], (Integer) l[2], TEXT);
        }
        // 리허설 상태
        String group = all() ? LightRehearsal.ALL : chosen;
        LightRehearsal.Run run = ClientLights.rehearsal().runs().get(group);
        if (run == null) run = ClientLights.rehearsal().runs().get(LightRehearsal.ALL);
        int by = bottom - 60;
        if (run == null) g.text(font, t("rehearsal"), x, by, GOLD);
        else {
            double s = run.left(dev.newyear.countdown.client.ClientCountdown.now());
            g.text(font, t(s > 0 ? "running" : "running_after", (int) Math.ceil(Math.abs(s))), x, by, 0xFF6FE39A);
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
