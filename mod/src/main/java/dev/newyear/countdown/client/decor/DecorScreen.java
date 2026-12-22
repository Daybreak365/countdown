package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.decor.DecorBlock;
import dev.newyear.countdown.decor.DecorDef;
import dev.newyear.countdown.decor.DecorEntity;
import dev.newyear.countdown.decor.DecorField;
import dev.newyear.countdown.decor.DecorItem;
import dev.newyear.countdown.decor.DecorLinkItem;
import dev.newyear.countdown.decor.DecorPackets;
import dev.newyear.countdown.decor.DecorTool;
import dev.newyear.countdown.decor.NeonText;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 꾸미기 블록 설정 창. 블록 정의(DecorDef)의 속성과 설정을 줄줄이 보여 주고, 바꾸는 즉시 서버로 보내 옆의 실제 블록이 바뀐다.
 * 화면 왼쪽만 차지해서 바뀌는 모습을 보면서 고를 수 있다.
 */
final class DecorScreen extends Screen {
    private static final int W = 214, ROW = 22;
    private static final int[] PALETTE = {0xFFD694, 0xFFFFFF, 0xDCEBFF, 0xFF3B30, 0xFF8A2A, 0xFFC93C, 0xE8C46A, 0x3DDC6A, 0x1F7A5C, 0x45D8FF, 0x3B82FF, 0x22356B, 0xA45CFF, 0xFF4FA3, 0x7A1F2B, 0x17130F};
    /** 네온 프리셋: 글자, 글자색, 테두리색, 폭, 높이. */
    private static final Object[][] PRESETS = {
            {"CASINO", "#ff3b30", "#ffc93c", 5, 2}, {"JACKPOT", "#ffc93c", "#ff3b30", 5, 2}, {"777", "#ff3b30", "#ffc93c", 3, 2}, {"BLACKJACK", "#ffffff", "#3ddc6a", 5, 2},
            {"BACCARAT", "#45d8ff", "#ffc93c", 5, 2}, {"POKER", "#3ddc6a", "#ff3b30", 4, 2}, {"ROULETTE", "#ff3b30", "#3ddc6a", 5, 2}, {"FARKLE", "#a45cff", "#ffc93c", 4, 2},
            {"CHINCHIRO", "#ff8a2a", "#ff3b30", 5, 2}, {"BAR\n{cocktail}", "#ff4fa3", "#45d8ff", 2, 2}, {"VIP", "#ffc93c", "#a45cff", 3, 2}, {"CASHIER", "#ffc93c", "#3ddc6a", 4, 1},
            {"HAPPY\nNEW YEAR", "#ffd694", "#ff3b30", 5, 3}, {"2027", "#45d8ff", "#ffc93c", 4, 2}, {"{spade}{heart}{club}{diamond}", "#ffffff", "#ffc93c", 5, 2}, {"새해 복\n많이 받으세요", "#ff3b30", "#ffc93c", 5, 3}};
    private static CompoundTag clipState, clipData;

    private final BlockPos pos;
    private final DecorDef def;
    private final BlockState state;
    /** 바꾼 값들. 속성은 바꾼 것만, 설정은 전부. */
    private final CompoundTag props = new CompoundTag(), data;
    private final boolean item;
    private boolean dirty, presets, icons;
    private int scroll, content;
    private final List<Row> rows = new ArrayList<>();

    /** 한 줄: 이름표와 조작 위젯들. */
    private record Row(Component label, int height, List<AbstractWidget> widgets, List<int[]> at) {}

    private DecorScreen(BlockPos pos, DecorDef def, BlockState state, CompoundTag data, boolean item) {
        super(state.getBlock().getName());
        this.pos = pos;
        this.def = def;
        this.state = state;
        this.data = data;
        this.item = item;
    }

    static void open(Minecraft mc, BlockPos pos, CompoundTag data) {
        if (mc.player == null || mc.level == null) return;
        if (mc.player.getMainHandItem().getItem() instanceof DecorLinkItem i && pos.equals(DecorLinkItem.IN_HAND)) {
            mc.gui.setScreen(new DecorScreen(pos, i.def(), dev.newyear.countdown.decor.Decor.block(i.def().id).defaultBlockState(), data, true));
        } else if (mc.level.getBlockState(pos).getBlock() instanceof DecorBlock b) {
            mc.gui.setScreen(new DecorScreen(pos, b.def, mc.level.getBlockState(pos), data, false));
        }
    }

    // ------------------------------------------------------------------ 줄 만들기

    private int x0() {
        return 8;
    }

    private void row(Component label, int height, AbstractWidget... w) {
        List<int[]> at = new ArrayList<>();
        for (AbstractWidget v : w) {
            at.add(new int[]{v.getX(), v.getY()});
            addRenderableWidget(v);
        }
        rows.add(new Row(label, height, List.of(w), at));
    }

    private String prop(String k) {
        return props.getStringOr(k, DecorBlock.get(state, k));
    }

    private boolean shown(DecorField f) {
        if (f.when().isEmpty()) return true;
        String[] kv = f.when().split("=");
        String now = data.getString(kv[0]).orElseGet(() -> data.getBoolean(kv[0]).map(String::valueOf).orElseGet(() -> prop(kv[0])));
        return List.of(kv[1].split("\\|")).contains(now);
    }

    @Override
    protected void init() {
        rows.clear();
        int cw = 116, cx = x0() + W - cw - 10;
        if (def.id.equals("neon_sign")) presetRows();
        if (!item) for (var e : def.props.entrySet()) {
            String k = e.getKey();
            if (DecorTool.FIXED.contains(k) || !def.parts.isEmpty() && k.equals("facing") || def.kind.equals("ornament") && List.of("up", "down", "north", "south", "east", "west").contains(k)) continue;
            Component label = Component.translatable("decor.newyearcountdown.prop." + k);
            if (e.getValue() instanceof int[] r) {
                row(label, ROW, new Slider(cx, cw, r[0], r[1], Integer.parseInt(prop(k)), v -> setProp(k, String.valueOf(v))));
                continue;
            }
            List<String> values = new ArrayList<>();
            if (e.getValue() instanceof List<?> l) for (Object o : l) values.add((String) o);
            else if (e.getValue().equals("bool")) values.addAll(List.of("true", "false"));
            else {
                values.addAll(List.of("north", "east", "south", "west"));
                if (e.getValue().equals("facing_all")) values.addAll(List.of("up", "down"));
            }
            row(label, ROW, CycleButton.<String>builder(v -> DecorItem.value(k, v), prop(k)).withValues(values).displayOnlyValue().create(cx, 0, cw, 20, label, (b, v) -> setProp(k, v)));
        }
        for (DecorField f : def.data) {
            if (!shown(f)) continue;
            String k = f.key();
            Component label = own("field", k);
            switch (f.type()) {
                case INT -> row(label, ROW, new Slider(cx, cw, f.min(), f.max(), data.getIntOr(k, (Integer) f.def()), v -> {
                    data.putInt(k, v);
                    dirty = true;
                }));
                case BOOL -> row(label, ROW, CycleButton.<String>builder(v -> DecorItem.value(k, v), String.valueOf(data.getBooleanOr(k, false))).withValues("true", "false").displayOnlyValue()
                        .create(cx, 0, cw, 20, label, (b, v) -> {
                            data.putBoolean(k, v.equals("true"));
                            changed(k);
                        }));
                case ENUM -> row(label, ROW, CycleButton.<String>builder(v -> own(k, v), data.getStringOr(k, (String) f.def())).withValues(f.values()).displayOnlyValue()
                        .create(cx, 0, cw, 20, label, (b, v) -> {
                            data.putString(k, v);
                            changed(k);
                        }));
                case COLOR -> {
                    EditBox hex = new EditBox(font, cx, 1, 50, 18, label);
                    hex.setMaxLength(7);
                    hex.setValue(data.getStringOr(k, (String) f.def()));
                    hex.setResponder(s -> {
                        int c = DecorField.color(s);
                        if (c < 0) return;
                        data.putString(k, DecorField.hex(c));
                        dirty = true;
                    });
                    row(label, ROW, hex, new Swatches(cx + 52, cw - 52, c -> hex.setValue(DecorField.hex(c))));
                }
                case STRING -> {
                    boolean many = f.max() > 24;
                    Consumer<String> set = s -> {
                        data.putString(k, s);
                        dirty = true;
                    };
                    if (many) {
                        MultiLineEditBox box = MultiLineEditBox.builder().setX(x0() + 8).setY(11).build(font, W - 18, 46, label);
                        box.setCharacterLimit(f.max());
                        box.setValue(data.getStringOr(k, ""));
                        box.setValueListener(set);
                        row(label, 60, box);
                    } else {
                        EditBox box = new EditBox(font, cx, 1, cw, 18, label);
                        box.setMaxLength(f.max());
                        box.setValue(data.getStringOr(k, ""));
                        box.setResponder(set);
                        row(label, ROW, box);
                    }
                }
            }
        }
        // 블록 엔티티가 없는 조명의 그룹: 서버의 조명 명단에 적힌다
        if (!item && def.field("Group") == null && data.contains("Group")) {
            EditBox box = new EditBox(font, cx, 1, cw, 18, Component.empty());
            box.setMaxLength(24);
            box.setValue(data.getStringOr("Group", ""));
            box.setResponder(s -> {
                data.putString("Group", s);
                dirty = true;
            });
            row(Component.translatable("decor.newyearcountdown.field.Group"), ROW, box);
            row(Component.translatable("decor.newyearcountdown.field.Order"), ROW, new Slider(cx, cw, 0, 127, data.getIntOr("Order", 0), v -> {
                data.putInt("Order", v);
                dirty = true;
            }));
        }
        if (data.contains("Group")) row(Component.empty(), ROW, Button.builder(Component.translatable("decor.newyearcountdown.gui.next_group"), b -> {
            // 있는 그룹을 차례로 고른다
            List<String> names = new ArrayList<>(ClientLights.groups().keySet());
            names.add("");
            data.putString("Group", names.get((names.indexOf(data.getStringOr("Group", "")) + 1) % names.size()));
            dirty = true;
            rebuildWidgets();
        }).bounds(x0() + 8, 0, (W - 20) / 2, 20).build(), Button.builder(Component.translatable("decor.newyearcountdown.gui.groups"), b -> {
            send();
            minecraft.gui.setScreen(new LightGroupScreen(this, data.getStringOr("Group", "")));
        }).bounds(x0() + 10 + (W - 20) / 2, 0, (W - 20) / 2, 20).build());
        content = rows.stream().mapToInt(Row::height).sum();
        int y = height - 28, bw = (W - 12) / 3;
        int y2 = y - 22, hw = (W - 8) / 2;
        addRenderableWidget(Button.builder(Component.translatable("decor.newyearcountdown.gui.reset"), b -> {
            if (!item) for (String k : def.props.keySet()) if (!DecorTool.FIXED.contains(k) && !DecorTool.PLACE.contains(k)) props.putString(k, DecorBlock.get(state.getBlock().defaultBlockState(), k));
            CompoundTag fresh = DecorEntity.clean(def, new CompoundTag());
            for (String k : List.of("Group", "Order")) fresh.remove(k);   // 소속은 남긴다
            data.merge(fresh);
            dirty = true;
            rebuildWidgets();
        }).bounds(x0() + 2, y2, item ? W - 4 : hw, 20).build());
        if (!item) addRenderableWidget(Button.builder(Component.translatable("decor.newyearcountdown.gui.all"), b -> {
            dirty = false;
            ClientPlayNetworking.send(new DecorPackets.EditC2S(pos, props.copy(), data.copy(), true));
        }).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("decor.newyearcountdown.gui.all_tip"))).bounds(x0() + 6 + hw, y2, hw, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("decor.newyearcountdown.gui.copy"), b -> {
            clipState = new CompoundTag();
            if (!item) for (String k : def.props.keySet()) if (!DecorTool.FIXED.contains(k) && !DecorTool.PLACE.contains(k)) clipState.putString(k, prop(k));
            clipData = data.copy();
        }).bounds(x0() + 2, y, bw, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("decor.newyearcountdown.gui.paste"), b -> {
            if (clipData == null) return;
            if (!item) for (String k : clipState.keySet()) if (def.props.containsKey(k)) props.putString(k, clipState.getStringOr(k, ""));
            CompoundTag merged = data.copy();
            merged.merge(clipData);
            data.merge(DecorEntity.clean(def, merged));
            dirty = true;
            rebuildWidgets();
        }).bounds(x0() + 6 + bw, y, bw, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(x0() + 10 + bw * 2, y, bw, 20).build());
        layout();
    }

    private void presetRows() {
        int w = W - 18, x = x0() + 8;
        row(Component.empty(), ROW, Button.builder(Component.translatable("decor.newyearcountdown.gui.presets").append(presets ? " ▾" : " ▸"), b -> {
            presets = !presets;
            rebuildWidgets();
        }).bounds(x, 0, w / 2 - 1, 20).build(), Button.builder(Component.translatable("decor.newyearcountdown.gui.icons").append(icons ? " ▾" : " ▸"), b -> {
            icons = !icons;
            rebuildWidgets();
        }).bounds(x + w / 2 + 1, 0, w / 2 - 1, 20).build());
        if (presets) grid(PRESETS.length, 3, i -> Component.literal(((String) PRESETS[i][0]).replace('\n', ' ').replace("{cocktail}", "").replace("{spade}{heart}{club}{diamond}", "♠♥♣♦")), i -> {
            Object[] p = PRESETS[i];
            data.putString("Text", (String) p[0]);
            data.putString("Color", (String) p[1]);
            data.putString("BorderColor", (String) p[2]);
            data.putInt("Width", (Integer) p[3]);
            data.putInt("Height", (Integer) p[4]);
            dirty = true;
            rebuildWidgets();
        });
        if (icons) {
            List<String> names = new ArrayList<>(NeonText.ICONS.keySet());
            grid(names.size(), 4, i -> Component.translatable("decor.newyearcountdown.icon." + names.get(i)), i -> {
                String t = data.getStringOr("Text", "") + "{" + names.get(i) + "}";
                if (t.length() <= def.field("Text").max()) data.putString("Text", t);
                dirty = true;
                rebuildWidgets();
            });
        }
    }

    private void grid(int n, int cols, java.util.function.IntFunction<Component> name, IntConsumer press) {
        int w = (W - 18) / cols;
        for (int i = 0; i < n; i += cols) {
            AbstractWidget[] b = new AbstractWidget[Math.min(cols, n - i)];
            for (int k = 0; k < b.length; k++) {
                int at = i + k;
                b[k] = Button.builder(name.apply(at), q -> press.accept(at)).bounds(x0() + 8 + k * w, 0, w - 1, 17).build();
            }
            row(Component.empty(), 18, b);
        }
    }

    private void setProp(String k, String v) {
        props.putString(k, v);
        changed(k);
    }

    /** 다른 줄을 보이거나 숨기는 값이면 창을 다시 짠다. */
    private void changed(String k) {
        dirty = true;
        for (DecorField f : def.data) if (f.when().startsWith(k + "=")) {
            rebuildWidgets();
            return;
        }
    }

    // ------------------------------------------------------------------ 배치와 그리기

    private int top() {
        return 30;
    }

    private int room() {
        return height - 56 - top();
    }

    private void layout() {
        scroll = Math.max(0, Math.min(scroll, content - room()));
        int y = top() - scroll;
        for (Row r : rows) {
            for (int i = 0; i < r.widgets.size(); i++) {
                AbstractWidget w = r.widgets.get(i);
                w.setX(r.at.get(i)[0]);
                w.setY(y + r.at.get(i)[1]);
                w.visible = w.getY() >= top() && w.getBottom() <= top() + room();
            }
            y += r.height;
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (x > x0() + W) return false;
        scroll -= (int) (dy * ROW);
        layout();
        return true;
    }

    @Override
    public void tick() {
        if (dirty) send();
    }

    private void send() {
        dirty = false;
        if (item) ClientPlayNetworking.send(new DecorPackets.ItemC2S(data.copy()));
        else ClientPlayNetworking.send(new DecorPackets.EditC2S(pos, props.copy(), data.copy(), false));
    }

    /** 지금 설정으로 그려질 범위. */
    void preview() {
        if (item || minecraft.level == null || !(minecraft.level.getBlockState(pos).getBlock() instanceof DecorBlock)) return;
        BlockState s = state;
        for (String k : props.keySet()) s = DecorBlock.with(s, k, props.getStringOr(k, ""));
        RangePreview.show(minecraft, pos, s, data);
    }

    @Override
    public void removed() {
        if (dirty) send();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = x0();
        g.fill(x, 8, x + W, height - 4, 0xF4141A22);
        g.outline(x, 8, W, height - 12, 0xFFB8913A);
        g.text(font, title, x + 8, 14, 0xFFE8C46A);
        g.fill(x + 6, 26, x + W - 6, 27, 0xFF5C1D24);
        int y = top() - scroll;
        for (Row r : rows) {
            int ty = r.height > 40 ? y + 1 : y + 6;
            if (ty >= top() && ty + 8 <= top() + room()) g.text(font, r.label, x + 8, ty, 0xFFE4E0D8);
            y += r.height;
        }
        if (content > room()) {
            int h = Math.max(12, room() * room() / content), at = top() + (room() - h) * scroll / Math.max(1, content - room());
            g.fill(x + W - 5, top(), x + W - 3, top() + room(), 0xFF2A1A10);
            g.fill(x + W - 5, at, x + W - 3, at + h, 0xFFB8913A);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ 위젯

    /** 이 블록에만 쓰는 이름이 있으면 그것, 없으면 함께 쓰는 이름. */
    private Component own(String kind, String v) {
        String key = "decor.newyearcountdown." + def.id + "." + kind + "." + v;
        if (net.minecraft.locale.Language.getInstance().has(key)) return Component.translatable(key);
        return kind.equals("field") ? Component.translatable("decor.newyearcountdown.field." + v) : DecorItem.value(kind, v);
    }

    static final class Slider extends AbstractSliderButton {
        private final int min, max;
        private final IntConsumer set;

        Slider(int x, int w, int min, int max, int now, IntConsumer set) {
            super(x, 0, w, 20, Component.literal(String.valueOf(now)), max == min ? 0 : (now - min) / (double) (max - min));
            this.min = min;
            this.max = max;
            this.set = set;
        }

        private int now() {
            return min + (int) Math.round(value * (max - min));
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(String.valueOf(now())));
        }

        @Override
        protected void applyValue() {
            set.accept(now());
        }

        @Override
        public boolean mouseScrolled(double x, double y, double dx, double dy) {
            return false;   // 휠은 목록을 넘긴다
        }
    }

    /** 자주 쓰는 색 열여섯. */
    private static final class Swatches extends AbstractWidget {
        private final IntConsumer pick;

        Swatches(int x, int w, IntConsumer pick) {
            super(x, 2, w, 16, Component.empty());
            this.pick = pick;
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            for (int i = 0; i < 16; i++) g.fill(getX() + i % 8 * 8, getY() + i / 8 * 8, getX() + i % 8 * 8 + 7, getY() + i / 8 * 8 + 7, 0xFF000000 | PALETTE[i]);
        }

        @Override
        public void onClick(MouseButtonEvent e, boolean twice) {
            int i = (int) (e.x() - getX()) / 8, k = (int) (e.y() - getY()) / 8;
            if (i >= 0 && i < 8 && k >= 0 && k < 2) pick.accept(PALETTE[k * 8 + i]);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {}
    }
}
