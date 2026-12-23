package dev.newyear.countdown.client;

import dev.newyear.countdown.protect.Zone;
import dev.newyear.countdown.protect.ZoneFlag;
import dev.newyear.countdown.protect.ZonePackets;
import dev.newyear.countdown.protect.Zones;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** 보호 구역 창: 왼쪽에 구역 목록과 새 구역, 오른쪽에 고른 구역에서 허용할 일들. */
final class ZoneScreen extends Screen {
    private static final int W = 420, SIDE = 126, PANEL = 0xF0101216, LINE = 0x40FFFFFF, GOLD = 0xFFF4CB3C, TEXT = 0xFFE4E8EE, DIM = 0xFFA9B2BD;
    private final Screen parent;
    private String chosen = "", typed = "";
    private boolean tall = true, sure;
    private int left, top, bottom, page;
    private EditBox name;

    ZoneScreen(Screen parent) {
        super(t("title"));
        this.parent = parent;
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("zone.newyearcountdown." + key, args);
    }

    private List<Zone> zones() {
        return minecraft.level == null ? List.of() : Zones.clientZones(Zones.dim(minecraft.level));
    }

    private Zone zone() {
        for (Zone z : zones()) if (z.name().equals(chosen)) return z;
        return null;
    }

    /** 서버에서 목록이 새로 왔다. */
    void synced() {
        rebuildWidgets();
    }

    private static void send(String op, String name, CompoundTag zone) {
        ClientPlayNetworking.send(new ZonePackets.EditC2S(op, name, zone));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = Math.max(22, height / 2 - 112);
        bottom = Math.min(height - 6, top + 224);
        List<Zone> all = zones();
        if (zone() == null) chosen = all.isEmpty() ? "" : all.getFirst().name();
        int y = top + 20, rows = Math.max(1, (bottom - 92 - y) / 18), pages = Math.max(1, (all.size() + rows - 1) / rows);
        page = Math.min(page, pages - 1);
        for (Zone z : all.subList(page * rows, Math.min(all.size(), page * rows + rows))) {
            Button b = Button.builder(Component.literal("■ ").withColor(ZoneView.color(all.indexOf(z))).append(Component.literal(z.name()).withStyle(net.minecraft.ChatFormatting.WHITE)), q -> {
                chosen = z.name();
                sure = false;
                rebuildWidgets();
            }).bounds(left + 6, y, SIDE - 12, 17).build();
            b.active = !z.name().equals(chosen);
            addRenderableWidget(b);
            y += 18;
        }
        if (pages > 1) addRenderableWidget(Button.builder(Component.literal((page + 1) + " / " + pages + " ▸"), b -> {
            page = (page + 1) % pages;
            rebuildWidgets();
        }).bounds(left + SIDE - 50, top + 3, 44, 14).build());

        // 새 구역: 도구로 고른 범위로
        Optional<Zone> pick = ZoneClient.selection(minecraft);
        int ny = bottom - 82;
        name = new EditBox(font, left + 6, ny + 12, SIDE - 12, 16, t("name"));
        name.setMaxLength(Zone.NAME_MAX);
        name.setValue(typed);
        name.setHint(t("name").copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        addRenderableWidget(name);
        Button make = Button.builder(t("make"), b -> pick.ifPresent(s -> {
            CompoundTag q = range(Zone.name(name.getValue()), s).toNbt();
            chosen = Zone.name(name.getValue());
            typed = "";
            send("put", "", q);
        })).bounds(left + 6, ny + 52, SIDE - 12, 18).build();
        addRenderableWidget(Button.builder(t(tall ? "height_all" : "height_box"), b -> {
            tall = !tall;
            b.setMessage(t(tall ? "height_all" : "height_box"));
        }).bounds(left + 6, ny + 31, SIDE - 12, 18).tooltip(Tooltip.create(t("height_tip"))).build());
        name.setResponder(s -> {
            typed = s;
            make.active = pick.isPresent() && !Zone.name(s).isEmpty() && zones().stream().noneMatch(z -> z.name().equalsIgnoreCase(Zone.name(s)));
        });
        make.active = pick.isPresent() && !Zone.name(typed).isEmpty();
        addRenderableWidget(make);

        // 허용할 일들
        Zone z = zone();
        int x = left + SIDE + 8, w = W - SIDE - 14, cw = (w - 6) / 2;
        if (z != null) {
            int fy = top + 34, i = 0;
            for (ZoneFlag f : ZoneFlag.values()) {
                addRenderableWidget(Button.builder(label(z, f), b -> send("put", "", z.with(f, !z.allows(f)).toNbt()))
                        .tooltip(Tooltip.create(t("flag." + f.key() + ".tip"))).bounds(x + (i % 2) * (cw + 6), fy + i / 2 * 21, cw, 19).build());
                i++;
            }
            int by = bottom - 24;
            Button resize = Button.builder(t("resize"), b -> pick.ifPresent(s -> {
                Zone r = range(z.name(), s);
                send("put", "", z.resized(r.min(), r.max()).toNbt());
            })).bounds(x, by, cw, 19).tooltip(Tooltip.create(t("resize_tip"))).build();
            resize.active = pick.isPresent();
            addRenderableWidget(resize);
            addRenderableWidget(Button.builder(t(sure ? "remove_sure" : "remove"), b -> {
                if (sure) send("remove", z.name(), new CompoundTag());
                sure = !sure;
                rebuildWidgets();
            }).bounds(x + cw + 6, by, cw, 19).build());
        }
        boolean on = minecraft.player != null && Zones.editing(minecraft.player);
        addRenderableWidget(Button.builder(t(on ? "gui_edit_on" : "gui_edit_off"), b -> send("edit", "", new CompoundTag()))
                .bounds(left + W - 150, top - 18, 104, 16).tooltip(Tooltip.create(t("edit_tip"))).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(left + W - 42, top - 18, 42, 16).build());
    }

    private Zone range(String n, Zone s) {
        BlockPos a = s.min(), b = s.max();
        if (tall && minecraft.level != null) {
            a = a.atY(minecraft.level.getMinY());
            b = b.atY(minecraft.level.getMaxY());
        }
        return Zone.of(n, "", a, b);
    }

    private static Component label(Zone z, ZoneFlag f) {
        boolean on = z.allows(f);
        return ZoneView.mark(on).append(t("flag." + f.key()).copy().withColor(0xFFFFFF)).append("  ").append(t(on ? "on" : "off").copy().withColor(0xFFFFFF & (on ? ZoneView.OK : ZoneView.NO)));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0xB0000000);
        g.fill(left, top, left + W, bottom, PANEL);
        g.outline(left, top, W, bottom - top, LINE);
        g.fill(left + SIDE, top, left + SIDE + 1, bottom, LINE);
        g.text(font, title, left + 2, top - 13, GOLD);
        g.text(font, t("zones"), left + 7, top + 7, DIM);
        int ny = bottom - 82;
        g.fill(left + 6, ny - 3, left + SIDE - 6, ny - 2, LINE);
        Optional<Zone> pick = ZoneClient.selection(minecraft);
        g.text(font, pick.<Component>map(s -> t("picked", s.max().getX() - s.min().getX() + 1, s.max().getY() - s.min().getY() + 1, s.max().getZ() - s.min().getZ() + 1)).orElse(t("pick_first")), left + 7, ny + 1, pick.isPresent() ? GOLD : DIM);
        Zone z = zone();
        int x = left + SIDE + 8;
        if (z == null) {
            int y = top + 40;
            for (var line : font.split(t("empty"), W - SIDE - 20)) {
                g.text(font, line, x, y, DIM);
                y += 12;
            }
            return;
        }
        g.fill(x, top + 7, x + 8, top + 15, 0xFF000000 | ZoneView.color(zones().indexOf(z)));
        g.text(font, z.name(), x + 12, top + 7, TEXT);
        List<String> at = new ArrayList<>(List.of(z.min().toShortString(), z.max().toShortString()));
        g.text(font, String.join("  ~  ", at), x, top + 19, DIM);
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
