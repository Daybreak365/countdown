package dev.newyear.countdown.client;

import dev.newyear.countdown.omikuji.Fortunes;
import dev.newyear.countdown.omikuji.OmikujiAdmin;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * 오미쿠지 관리자 콘솔: 서버의 모든 유저 목록이 뜨고, 유저마다 뽑은 오미쿠지 전부를 PDF 나 한 장의 PNG 로 저장할 수 있다. 모두를 한 PDF 로 묶을 수도 있다.
 * 서버가 관리자에게만 기록을 보내며, 기록을 받으면 열린다.
 */
public class OmikujiAdminScreen extends Screen {
    private static final int ROW_H = 22, PANEL_W = 340;
    private final List<OmikujiAdmin.UserRecord> users;
    private final Screen parent;
    private final List<Button> pdfButtons = new ArrayList<>();
    private Component message = Component.empty();
    private int page;

    public OmikujiAdminScreen(Screen parent, List<OmikujiAdmin.UserRecord> users) {
        super(Component.translatable("omikuji.newyearcountdown.admin.title"));
        this.parent = parent;
        this.users = users;
    }

    @Override
    protected void init() {
        pdfButtons.clear();
        int cx = width / 2;
        int top = listTop();
        int from = page * rows();
        for (int i = from; i < Math.min(users.size(), from + rows()); i++) {
            OmikujiAdmin.UserRecord u = users.get(i);
            int y = top + (i - from) * ROW_H;
            pdf(Button.builder(Component.literal("PDF"), b -> OmikujiPdfJob.start(List.of(person(u)), u.name())).bounds(cx + PANEL_W / 2 - 96, y, 38, 20).build());
            addRenderableWidget(Button.builder(Component.translatable("omikuji.newyearcountdown.admin.export"), b -> Minecraft.getInstance().gui.setScreen(
                    new OmikujiExportScreen(this, u.id(), u.name(), entries(u)))).bounds(cx + PANEL_W / 2 - 56, y, 50, 20).build());
        }
        int pages = Math.max(1, (users.size() + rows() - 1) / rows());
        int by = height - 26;
        Button prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> { page--; rebuildWidgets(); })
                .bounds(cx - PANEL_W / 2 + 6, by, 20, 20).build());
        Button next = addRenderableWidget(Button.builder(Component.literal(">"), b -> { page++; rebuildWidgets(); })
                .bounds(cx - PANEL_W / 2 + 30, by, 20, 20).build());
        prev.active = page > 0;
        next.active = page < pages - 1;
        pdf(Button.builder(Component.translatable("omikuji.newyearcountdown.admin.export_all"), b -> OmikujiPdfJob.start(users.stream().map(OmikujiAdminScreen::person).toList(), "omikuji_all"))
                .bounds(cx - PANEL_W / 2 + 102, by, 68, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("omikuji.newyearcountdown.admin.open_folder"),
                b -> OmikujiExportScreen.openFolder()).bounds(cx + PANEL_W / 2 - 166, by, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("omikuji.newyearcountdown.ui.close"), b -> onClose())
                .bounds(cx + PANEL_W / 2 - 62, by, 56, 20).build());
    }

    private void pdf(Button b) {
        pdfButtons.add(addRenderableWidget(b));
        tick();
    }

    /** PDF 는 한 번에 하나씩 만든다. */
    @Override
    public void tick() {
        for (Button b : pdfButtons) b.active = !users.isEmpty() && !OmikujiPdfJob.busy();
    }

    /** 목록 시작 y (제목·메시지 아래). */
    private int listTop() {
        return 34;
    }

    /** 화면 높이에 맞는 한 쪽의 줄 수. */
    private int rows() {
        return Math.max(3, Math.min(10, (height - listTop() - 32) / ROW_H));
    }

    private static OmikujiPdfJob.Person person(OmikujiAdmin.UserRecord u) {
        return new OmikujiPdfJob.Person(u.id(), u.name(), entries(u));
    }

    private static List<OmikujiBook.Entry> entries(OmikujiAdmin.UserRecord u) {
        List<OmikujiBook.Entry> entries = new ArrayList<>();
        for (int i = 0; i < u.results().size(); i++) {
            entries.add(new OmikujiBook.Entry(u.results().get(i), u.numbers().get(i), u.times().get(i), u.seeds().get(i)));
        }
        return entries;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        super.extractRenderState(ctx, mouseX, mouseY, delta);
        int cx = width / 2;
        int top = listTop();
        int x0 = cx - PANEL_W / 2, x1 = cx + PANEL_W / 2;
        ctx.centeredText(font, Component.translatable("omikuji.newyearcountdown.admin.list", users.size()), cx, 8, 0xFFFFE08A);
        if (users.isEmpty()) {
            ctx.centeredText(font, Component.translatable("omikuji.newyearcountdown.admin.empty"), cx, top + 20, 0xFFAAAAAA);
        }
        int from = page * rows();
        for (int i = from; i < Math.min(users.size(), from + rows()); i++) {
            OmikujiAdmin.UserRecord u = users.get(i);
            int y = top + (i - from) * ROW_H;
            ctx.fill(x0, y - 1, x1, y + 21, (i % 2 == 0) ? 0x50000000 : 0x30000000);

            Fortunes.Fortune first = Fortunes.get(u.results().get(0));
            Component info = Component.translatable("omikuji.newyearcountdown.admin.row", u.results().size(),
                    Component.translatable("omikuji.newyearcountdown.fortune." + first.key()));
            int maxW = PANEL_W - 110 - 98;
            FormattedCharSequence line = font.split(info, maxW).isEmpty() ? FormattedCharSequence.EMPTY : font.split(info, maxW).get(0);
            ctx.text(font, line, x0 + 104, y + 6, OmikujiPaper.fortuneColor(u.results().get(0)));
            PlayerFaceExtractor.extractRenderState(ctx, ResolvableProfile.createUnresolved(u.id()), x0 + 4, y + 2, 16);
            ctx.text(font, font.plainSubstrByWidth(u.name(), 76), x0 + 24, y + 6, 0xFFFFFFFF);
        }
        int pages = Math.max(1, (users.size() + rows() - 1) / rows());
        ctx.text(font, (page + 1) + " / " + pages, x0 + 56, height - 20, 0xFFAAAAAA);
        Component making = OmikujiPdfJob.progress(), line = making == null ? message : making;
        if (!line.getString().isEmpty()) ctx.centeredText(font, line, cx, 20, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    /** 저장이 끝나면 결과를 알려 준다. */
    void setMessage(Component m) {
        message = m;
    }
}
