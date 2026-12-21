package dev.newyear.countdown.client.fishing;

import com.mojang.blaze3d.platform.InputConstants;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.client.ChipExchangeScreen;
import dev.newyear.countdown.fishing.Catch;
import dev.newyear.countdown.fishing.FishItem;
import dev.newyear.countdown.fishing.FishMarket;
import dev.newyear.countdown.fishing.FishMarket.Held;
import dev.newyear.countdown.fishing.FishPackets.BookS2C;
import dev.newyear.countdown.fishing.FishPackets.MarketC2S;
import dev.newyear.countdown.fishing.FishPackets.Page;
import dev.newyear.countdown.fishing.FishRules;
import dev.newyear.countdown.fishing.FishRules.Kind;
import dev.newyear.countdown.fishing.FishRules.Rod;
import dev.newyear.countdown.fishing.Fishing;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * 어판장 화면: 팔기 · 낚싯대 · 도감. 낚싯대를 들고 웅크려 우클릭하면 도감만 열린다.
 *
 * <p>팔기: 가방과 살림망의 물고기가 모두 보인다. 물고기를 누르면 '남김' 표시가 붙고, 모두 팔기를 누르면 남긴 것을 뺀 나머지를 한꺼번에 판다.
 */
public final class FishMarketScreen extends Screen {
    private static final String K = "fishing.newyearcountdown.market.";
    private static final int W = 292, H = 204, CELL = 25, COLS = 10, ROWS = 5, BOOK_COLS = 7, BOOK_CELL = 23;
    private static final int INK = 0xFF2E3B4F, SHADE = 0xFF6F7E92, SEA = 0xFF1B4A66, SEA_DARK = 0xFF12364C, SEA_LIGHT = 0xFF2A6484, GOLD = 0xFFE8C46A,
            TEXT = 0xFFEFF5F8, MUTED = 0xFFA9C0CE;
    private static final int SELL = 0, RODS = 1, BOOK = 2;

    private final BookS2C data;
    private final Set<Integer> keep = new HashSet<>();
    private int tab, scroll, picked = -1;
    private int left, top;
    private List<Held> held = List.of();
    /** 방금 무엇을 팔았는지: 팔고 나면 남은 물고기의 자리가 당겨지므로 '남김' 표시를 옮긴다. */
    private boolean keepRest;
    private final List<Button> buys = new ArrayList<>();
    private @Nullable Button sellAll;

    public FishMarketScreen(BookS2C data) {
        super(Component.translatable(data.market() ? K + "title" : K + "tab.book"));
        this.data = data;
        this.tab = data.market() ? SELL : BOOK;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2 + 6;
        buys.clear();
        sellAll = null;
        refresh();
        if (data.market()) {
            for (int t = 0; t < 3; t++) {
                int to = t;
                Button b = Button.builder(Component.translatable(K + "tab." + (t == SELL ? "sell" : t == RODS ? "rods" : "book")), x -> {
                    tab = to;
                    scroll = 0;
                    rebuildWidgets();
                }).bounds(left + 8 + t * 66, top + 5, 64, 16).build();
                b.active = tab != t;
                addRenderableWidget(b);
            }
        }
        if (tab == SELL) {
            sellAll = addRenderableWidget(Button.builder(Component.empty(), b -> sellAll()).bounds(left + W - 158, top + H - 26, 150, 20).build());
        } else if (tab == RODS) {
            for (int i = 0; i < 4; i++) {
                int k = i;
                buys.add(addRenderableWidget(Button.builder(Component.empty(), b -> buy(k)).bounds(left + W - 92, top + 32 + i * 42, 78, 20).build()));
            }
        }
        labels();
    }

    /** 물고기를 팔고 나서 서버가 알려 주면 불린다. */
    public void refresh() {
        if (minecraft == null || minecraft.player == null) return;
        held = FishMarket.held(minecraft.player);
        if (keepRest) {
            keep.clear();
            for (Held h : held) keep.add(h.key());
            keepRest = false;
        }
        Set<Integer> now = new HashSet<>();
        for (Held h : held) now.add(h.key());
        keep.retainAll(now);
        scroll = Mth.clamp(scroll, 0, Math.max(0, (held.size() + COLS - 1) / COLS - ROWS));
    }

    @Override
    public void tick() {
        if (!keepRest) refresh();
        labels();
    }

    private long worth() {
        long v = 0;
        for (Held h : held) if (!keep.contains(h.key())) v += h.fish().value();
        return v;
    }

    private void labels() {
        if (sellAll != null) {
            long v = worth();
            sellAll.active = v > 0 && !keepRest;
            sellAll.setMessage(v > 0 ? Component.translatable(K + (keep.isEmpty() ? "sell.all" : "sell.rest"), CasinoChips.format(v)) : Component.translatable(K + "sell.empty"));
        }
        if (minecraft == null || minecraft.player == null) return;
        long money = CasinoBank.chipValue(minecraft.player);
        for (int i = 0; i < buys.size(); i++) {
            Item item = item(i);
            boolean owned = FishMarket.has(minecraft.player, item);
            long price = i < 3 ? FishRules.RODS[i].price : owned ? FishMarket.KEEPNET_PRICE : 0;
            Button b = buys.get(i);
            b.active = price == 0 ? !owned : money >= price;
            b.setMessage(price == 0 ? Component.translatable(owned ? K + "owned" : K + "free") : Component.translatable(K + "buy", CasinoChips.format(price)));
        }
    }

    private static Item item(int i) {
        return i < 3 ? Fishing.RODS[i] : Fishing.KEEPNET;
    }

    private void sellAll() {
        if (keepRest) return;
        ClientPlayNetworking.send(new MarketC2S(data.pos(), MarketC2S.SELL_ALL, 0, 0, List.copyOf(keep)));
        keepRest = true;
    }

    private void buy(int i) {
        ClientPlayNetworking.send(new MarketC2S(data.pos(), i < 3 ? MarketC2S.BUY : MarketC2S.KEEPNET, i, 0, List.of()));
    }

    // ------------------------------------------------------------------ 누르기

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (tab == SELL) {
            Held h = cell(event.x(), event.y());
            if (h != null && !keepRest) {
                if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
                    // 이 한 마리만 판다: 같은 살림망에서 뒤에 있던 것들은 자리가 하나씩 당겨진다
                    ClientPlayNetworking.send(new MarketC2S(data.pos(), MarketC2S.SELL_ONE, h.slot(), h.index(), List.of()));
                    Set<Integer> moved = new HashSet<>();
                    for (Held o : held) {
                        if (!keep.contains(o.key()) || o.key() == h.key()) continue;
                        moved.add(o.slot() == h.slot() && o.index() > h.index() ? MarketC2S.key(o.slot(), o.index() - 1) : o.key());
                    }
                    keep.clear();
                    keep.addAll(moved);
                } else if (!keep.remove(h.key())) keep.add(h.key());
                FishingClient.play(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.3f, 0.2f);
                labels();
                return true;
            }
        } else if (tab == BOOK) {
            int k = page(event.x(), event.y());
            if (k >= 0) {
                picked = k;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (tab != SELL) return super.mouseScrolled(x, y, dx, dy);
        scroll = Mth.clamp(scroll - (int) Math.signum(dy), 0, Math.max(0, (held.size() + COLS - 1) / COLS - ROWS));
        return true;
    }

    private @Nullable Held cell(double mx, double my) {
        int cx = (int) Math.floor((mx - gridX()) / CELL), cy = (int) Math.floor((my - gridY()) / CELL);
        if (cx < 0 || cx >= COLS || cy < 0 || cy >= ROWS) return null;
        int i = (cy + scroll) * COLS + cx;
        return i < held.size() ? held.get(i) : null;
    }

    private int gridX() {
        return left + (W - COLS * CELL) / 2;
    }

    private int gridY() {
        return top + 40;
    }

    private int page(double mx, double my) {
        int cx = (int) Math.floor((mx - left - 12) / BOOK_CELL), cy = (int) Math.floor((my - bookY()) / BOOK_CELL);
        if (cx < 0 || cx >= BOOK_COLS || cy < 0) return -1;
        int i = cy * BOOK_COLS + cx;
        return i < data.pages().size() ? i : -1;
    }

    private int bookY() {
        return top + 40;
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        super.extractBackground(ctx, mouseX, mouseY, delta);
        ChipExchangeScreen.panel(ctx, left, top, W, H);
        ChipExchangeScreen.snowCap(ctx, left, top, W);
        int y1 = tab == SELL ? top + H - 30 : top + H - 7;
        ctx.fill(left + 6, top + 23, left + W - 6, y1 + 1, SHADE);
        ctx.fill(left + 7, top + 24, left + W - 7, y1, SEA);
        ctx.fill(left + 9, top + 26, left + W - 9, top + 27, GOLD);
        ctx.fill(left + 9, y1 - 3, left + W - 9, y1 - 2, GOLD);
        if (tab == RODS) drawRods(ctx);   // 단추보다 뒤에
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        super.extractRenderState(ctx, mouseX, mouseY, delta);
        if (minecraft == null || minecraft.player == null) return;
        if (!data.market()) ctx.text(font, title, left + 10, top + 9, INK, false);
        if (data.market()) {
            Component money = Component.translatable("casino.newyearcountdown.exchange.balance", CasinoChips.format(CasinoBank.chipValue(minecraft.player)));
            ctx.text(font, money, left + W - 10 - font.width(money), top + 9, INK, false);
        }
        switch (tab) {
            case SELL -> drawSell(ctx, mouseX, mouseY);
            case BOOK -> drawBook(ctx, mouseX, mouseY);
            default -> {
            }
        }
    }

    private void drawSell(GuiGraphicsExtractor ctx, int mx, int my) {
        int gx = gridX(), gy = gridY();
        ctx.text(font, Component.translatable(held.isEmpty() ? K + "sell.none" : K + "sell.how"), gx, gy - 12, held.isEmpty() ? MUTED : TEXT, false);
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int x = gx + c * CELL, y = gy + r * CELL, i = (r + scroll) * COLS + c;
                ctx.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, SEA_DARK);
                if (i >= held.size()) continue;
                Held h = held.get(i);
                Kind k = h.fish().kind();
                if (k == null) continue;
                boolean kept = keep.contains(h.key());
                ctx.fill(x + 1, y + CELL - 3, x + CELL - 1, y + CELL - 1, kept ? 0xFF55697A : k.tier.color);
                item(ctx, FishItem.of(h.fish()), x + CELL / 2f, y + CELL / 2f - 1, 1.3f);
                if (kept) {
                    ctx.nextStratum();
                    ctx.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 3, 0xA0101C28);
                    lock(ctx, x + CELL / 2, y + CELL / 2 - 1);
                }
            }
        }
        int rows = (held.size() + COLS - 1) / COLS;
        if (rows > ROWS) {
            int bar = ROWS * CELL, h = Math.max(10, bar * ROWS / rows), y = gy + (bar - h) * scroll / (rows - ROWS);
            ctx.fill(gx + COLS * CELL + 2, gy, gx + COLS * CELL + 5, gy + bar, SEA_DARK);
            ctx.fill(gx + COLS * CELL + 2, y, gx + COLS * CELL + 5, y + h, GOLD);
        }
        Component n = Component.translatable(K + "sell.count", held.size() - keep.size(), keep.size());
        ctx.text(font, n, left + 12, top + H - 20, INK, false);
        Held over = cell(mx, my);
        if (over != null) {
            List<Component> lines = new ArrayList<>();
            lines.add(over.fish().name());
            FishItem.describe(over.fish(), lines::add);
            lines.add(Component.translatable(keep.contains(over.key()) ? K + "tip.unkeep" : K + "tip.keep").withStyle(ChatFormatting.AQUA));
            ctx.setTooltipForNextFrame(font, lines, Optional.empty(), mx, my);
        }
    }

    /** 남김 표시: 작은 자물쇠. */
    private static void lock(GuiGraphicsExtractor ctx, int cx, int cy) {
        ctx.fill(cx - 3, cy - 5, cx + 3, cy - 4, 0xFFFFFFFF);
        ctx.fill(cx - 4, cy - 4, cx - 2, cy, 0xFFFFFFFF);
        ctx.fill(cx + 2, cy - 4, cx + 4, cy, 0xFFFFFFFF);
        ctx.fill(cx - 5, cy, cx + 5, cy + 6, GOLD);
        ctx.fill(cx - 1, cy + 2, cx + 1, cy + 4, 0xFF5A4216);
    }

    private void drawRods(GuiGraphicsExtractor ctx) {
        for (int i = 0; i < 4; i++) {
            int x = left + 12, y = top + 30 + i * 42;
            ctx.fill(x, y, left + W - 12, y + 39, i % 2 == 0 ? SEA_DARK : 0xFF163F58);
            item(ctx, new ItemStack(item(i)), x + 20, y + 19, 1.8f);
            Component name = new ItemStack(item(i)).getHoverName();
            ctx.text(font, name, x + 42, y + 5, i == 2 ? GOLD : TEXT, true);
            int w = W - 24 - 42 - 86;
            if (i < 3) {
                Rod r = FishRules.RODS[i];
                Component line = Component.translatable(K + "rod.grace", seconds(r.grace));
                if (r.bite > 0) line = Component.empty().append(line).append(" · ").append(Component.translatable(K + "rod.bite", seconds(r.bite)));
                wrap(ctx, Component.translatable(K + "rod.stats", r.cast, Math.round(r.reel / Rod.WINTER.reel * 100)), x + 42, y + 17, w, MUTED, 1);
                wrap(ctx, line, x + 42, y + 27, w, MUTED, 1);
            } else wrap(ctx, Component.translatable("item.newyearcountdown.keepnet.desc"), x + 42, y + 17, w, MUTED, 2);
        }
    }

    /** 틱을 초로. */
    private static String seconds(int ticks) {
        return String.format(java.util.Locale.ROOT, "%.2f", ticks / 20f);
    }

    private void drawBook(GuiGraphicsExtractor ctx, int mx, int my) {
        List<Page> pages = data.pages();
        int seen = 0;
        for (Page p : pages) if (p.count() > 0) seen++;
        ctx.text(font, Component.translatable(K + "book.count", seen, pages.size()), left + 12, top + 30, TEXT, false);
        int over = page(mx, my);
        for (int i = 0; i < pages.size(); i++) {
            Kind k = Kind.byId(pages.get(i).kind());
            if (k == null) continue;
            int x = left + 12 + i % BOOK_COLS * BOOK_CELL, y = bookY() + i / BOOK_COLS * BOOK_CELL;
            boolean known = pages.get(i).count() > 0;
            ctx.fill(x, y, x + BOOK_CELL - 1, y + BOOK_CELL - 1, i == over || i == picked ? SEA_LIGHT : SEA_DARK);
            ctx.fill(x, y + BOOK_CELL - 3, x + BOOK_CELL - 1, y + BOOK_CELL - 1, known ? k.tier.color : 0xFF33475A);
            item(ctx, FishItem.of(new Catch(k.id, known ? k.length : 0)), x + BOOK_CELL / 2f - 0.5f, y + BOOK_CELL / 2f - 1.5f, 1.15f);
        }
        int show = over >= 0 ? over : picked;
        int px = left + 12 + BOOK_COLS * BOOK_CELL + 6, pw = left + W - 12 - px, y = bookY();
        ctx.fill(px, y, px + pw, y + BOOK_CELL * 5 + 34, SEA_DARK);
        if (show < 0) {
            wrap(ctx, Component.translatable(K + "book.pick"), px + 6, y + 8, pw - 12, MUTED, 6);
            return;
        }
        Page p = pages.get(show);
        Kind k = Kind.byId(p.kind());
        if (k == null) return;
        boolean known = p.count() > 0;
        ctx.fill(px, y, px + pw, y + 2, known ? k.tier.color : 0xFF33475A);
        item(ctx, FishItem.of(new Catch(k.id, known ? k.length : 0)), px + pw / 2f, y + 26, 2.6f);
        int ty = y + 50;
        Component name = known ? Catch.kindName(k) : Component.translatable("fish.newyearcountdown.unknown");
        ctx.centeredText(font, name, px + pw / 2, ty, known ? k.tier.color : MUTED);
        ty += 12;
        if (known) ty = wrap(ctx, Component.translatable("fish.newyearcountdown." + k.id + ".desc"), px + 6, ty, pw - 12, TEXT, 4) + 3;
        ty = wrap(ctx, where(k), px + 6, ty, pw - 12, 0xFF9FD4EE, 3) + 3;
        if (known) {
            ty = wrap(ctx, Component.translatable(K + "book.mine", p.count(), FishRules.cm(p.best())), px + 6, ty, pw - 12, TEXT, 2);
        }
        if (p.record() > 0) wrap(ctx, Component.translatable(K + "book.record", FishRules.cm(p.record()), p.holder()), px + 6, ty, pw - 12, GOLD, 2);
    }

    /** "강 · 얼음 구멍 (밤에만)" */
    private static Component where(Kind k) {
        List<Component> places = new ArrayList<>();
        for (FishRules.Place p : FishRules.Place.values()) if (k.lives(p)) places.add(Component.translatable(K + "place." + p.id));
        Component all = places.size() == 3 ? Component.translatable(K + "place.any") : places.size() == 1 ? places.getFirst()
                : Component.empty().append(places.get(0)).append(" · ").append(places.get(1));
        return k.nightOnly() ? Component.translatable(K + "place.night", all) : k.dayOnly() ? Component.translatable(K + "place.day", all) : all;
    }

    private int wrap(GuiGraphicsExtractor ctx, Component t, int x, int y, int w, int color, int max) {
        List<FormattedCharSequence> l = font.split(t, w);
        for (int i = 0; i < Math.min(max, l.size()); i++, y += 10) ctx.text(font, l.get(i), x, y, color, false);
        return y;
    }

    /** (cx, cy) 를 가운데로 하는 아이템 그림. */
    private static void item(GuiGraphicsExtractor ctx, ItemStack stack, float cx, float cy, float scale) {
        ctx.pose().pushMatrix();
        ctx.pose().translate(cx, cy);
        ctx.pose().scale(scale, scale);
        ctx.fakeItem(stack, -8, -8);
        ctx.pose().popMatrix();
    }
}
