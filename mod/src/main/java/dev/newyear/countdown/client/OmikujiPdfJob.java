package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * 오미쿠지를 뒤에서 PDF 로 만든다. 화면을 쓰지 않고 메모리에 그리며, 가장 낮은 순위의 스레드 하나만 써서 게임을 방해하지 않는다.
 * 한 유저가 한 쪽이다. 종이가 많으면 쪽이 커진다. 쪽 위에 얼굴(2D)과 이름, 2027 카운트다운 로고가 있고 바탕은 겨울밤이다.
 * 유저가 여럿이면 맨 앞에 모두의 첫 운세를 적은 큰 종이를 둔다(스무 명이 넘으면 여러 쪽에 고르게). 칸을 누르면 그 유저의 쪽으로 간다.
 */
public final class OmikujiPdfJob {
    public record Person(UUID id, String name, List<OmikujiBook.Entry> entries) {}

    private static final int SCALE = 3;                     // pt 당 픽셀
    /** 가장 작은 쪽: A4 가로. 가장자리 여백, 얼굴과 로고가 있는 머리의 높이. */
    static final int W = 842, H = 595, MARGIN = 24, HEAD = 100;
    /** 종이의 높이와 너비, 종이 사이. 넷이 A4 가로에 꼭 찬다. */
    private static final float TALL = 471, WIDE = TALL * OmikujiPaper.W / OmikujiPaper.H, BETWEEN = 8;
    private static final int LOGO_W = 159, LOGO_H = 66, YEAR_X = 45, FACE = 64, NAME_X = MARGIN + FACE + 14;     // 로고는 tools/omikuji/textures.py
    /** 표: 한 단에 몇 명, 한 쪽에 몇 단, 한 사람의 너비, 이름표 줄의 너비, 물결 테두리의 자리. */
    private static final int PER_TIER = 10, TIERS = 2, CELL = 72, LABEL = 26, EDGE = 10, TOP = 34;
    /** 한 단의 세 층의 높이: 얼굴과 닉네임, 등급, 시. */
    private static final int NAME_H = 156, GRADE_H = 28, POEM_H = 98, TIER = NAME_H + GRADE_H + POEM_H;

    /** 지금 만드는 것. 한 번에 하나만 만든다. 없으면 null. */
    private static volatile OmikujiPdfJob running;

    private final List<Person> people;
    private final String fileName;
    /** 유저마다 얼굴 두 겹 (8×8). 못 받았으면 null. */
    private final AtomicReferenceArray<OmikujiCanvas.Image[]> faces;
    private final CountDownLatch skins;
    private final int total;
    private volatile int drawn;

    private OmikujiFont font;
    private OmikujiPdf pdf;
    /** 빈 종이 둘(첫 뽑기, 추가 뽑기)과 PDF 안의 번호. 잔무늬가 많아 무거우니 한 번만 담고, 종이마다 글과 도장만 그 위에 얹는다. */
    private final OmikujiCanvas[] blanks = new OmikujiCanvas[2];
    private final int[] blankIds = new int[2];
    /** 얹는 그림에서 비치는 색. 줄여 볼 때 글자 둘레에 섞여도 티가 나지 않게 종이와 비슷한 색이다. */
    private static final int[] CLEAR = {0xF3EBD8, 0xDBE4E2};

    private OmikujiPdfJob(List<Person> people, String fileName) {
        this.people = people;
        this.fileName = fileName;
        faces = new AtomicReferenceArray<>(people.size());
        skins = new CountDownLatch(people.size());
        total = people.stream().mapToInt(p -> p.entries().size()).sum();
    }

    /** 게임 스레드에서 부른다. 이미 만드는 중이면 아무 일도 하지 않는다. */
    public static void start(List<Person> people, String fileName) {
        if (running != null) return;
        OmikujiPdfJob job = running = new OmikujiPdfJob(people, fileName);
        for (int i = 0; i < people.size(); i++) {
            int slot = i;
            OmikujiExportScreen.findSkin(people.get(i).id(), s -> {
                if (s != null) job.faces.set(slot, face(s));
                job.skins.countDown();
            });
        }
        Thread t = new Thread(job::run, "omikuji-pdf");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    public static boolean busy() {
        return running != null;
    }

    /** 만드는 중이면 얼마나 했는지, 아니면 null. */
    static Component progress() {
        OmikujiPdfJob job = running;
        return job == null ? null : Component.translatable("omikuji.newyearcountdown.admin.making", job.drawn, job.total);
    }

    /** 받아 둔 스킨에서 얼굴만. 게임에 든 기본 스킨이면 null. */
    private static OmikujiCanvas.Image[] face(PlayerSkin skin) {
        return skin.body() instanceof ClientAsset.DownloadedTexture t && Minecraft.getInstance().getTextureManager().getTexture(t.texturePath()) instanceof DynamicTexture d
                && d.getPixels() != null ? new OmikujiCanvas.Image[] {OmikujiCanvas.Image.of(d.getPixels(), 8, 8, 8, 8), OmikujiCanvas.Image.of(d.getPixels(), 40, 8, 8, 8)} : null;
    }

    private OmikujiCanvas.Image[] face(int who) throws IOException {
        OmikujiCanvas.Image[] face = faces.get(who);
        if (face != null) return face;
        OmikujiCanvas.Image skin = OmikujiCanvas.Image.load(DefaultPlayerSkin.get(people.get(who).id()).body().texturePath());
        face = new OmikujiCanvas.Image[] {crop(skin, 8, 8), crop(skin, 40, 8)};
        faces.set(who, face);
        return face;
    }

    private static OmikujiCanvas.Image crop(OmikujiCanvas.Image from, int x0, int y0) {
        int[] px = new int[64];
        for (int i = 0; i < 64; i++) px[i] = from.px()[(y0 + i / 8) * from.w() + x0 + i % 8];
        return new OmikujiCanvas.Image(px, 8, 8);
    }

    private void run() {
        Component message;
        try {
            skins.await(4, TimeUnit.SECONDS);
            File saved = write();
            message = Component.translatable("omikuji.newyearcountdown.admin.saved", saved.getName())
                    .withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.OpenFile(saved.getAbsoluteFile())));
        } catch (Exception | OutOfMemoryError e) {
            NewYearCountdown.LOGGER.warn("omikuji pdf failed", e);
            message = Component.translatable("omikuji.newyearcountdown.admin.failed", String.valueOf(e.getMessage())).withStyle(ChatFormatting.RED);
        }
        Component m = message;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            running = null;
            // 콘솔을 보고 있으면 거기에, 아니면 채팅으로 (누르면 파일이 열린다)
            if (mc.gui.screen() instanceof OmikujiAdminScreen console) console.setMessage(m);
            else if (mc.player != null) mc.player.sendSystemMessage(m);
        });
    }

    /** 임시 파일에 다 쓴 뒤에 저장 폴더로 옮긴다. */
    private File write() throws IOException {
        Path temp = Files.createTempFile("omikuji", ".pdf");
        try (OmikujiPdf p = new OmikujiPdf(new BufferedOutputStream(Files.newOutputStream(temp), 1 << 16))) {
            font = new OmikujiFont();
            pdf = p;
            if (people.size() > 1) table();
            for (int i = 0; i < 2; i++) {
                OmikujiCanvas blank = blanks[i] = paper();
                OmikujiPaper.drawBlank(blank, i);
                blankIds[i] = pdf.image(blank.w, blank.h, blank::row, -1);
            }
            OmikujiCanvas paper = paper();
            for (int i = 0; i < people.size(); i++) person(i, paper);
            pdf.finish();
            File out = OmikujiExportScreen.file(fileName, "pdf");
            out.getParentFile().mkdirs();
            Files.move(temp, out.toPath());
            return out;
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private OmikujiCanvas paper() {
        OmikujiCanvas c = new OmikujiCanvas(font, OmikujiPaper.W, OmikujiPaper.H, SCALE);
        c.pose().translate(OmikujiPaper.W / 2f, OmikujiPaper.H / 2f);
        return c;
    }

    // ------------------------------------------------------------------ 쪽

    /** 종이가 n 장일 때 한 줄에 몇 장: 넷부터, 많아지면 가로세로 장수가 비슷하게. */
    static int across(int n) {
        return Math.max(4, (int) Math.ceil(Math.sqrt(n)));
    }

    private static float span(int papers) {
        return papers * WIDE + (papers - 1) * BETWEEN;
    }

    private void person(int who, OmikujiCanvas paper) throws IOException {
        Person p = people.get(who);
        int n = p.entries().size(), across = across(n), down = (n + across - 1) / across;
        int w = Math.max(W, (int) Math.ceil(span(across)) + 2 * MARGIN), h = (int) Math.ceil(HEAD + down * TALL + (down - 1) * BETWEEN) + MARGIN;
        OmikujiCanvas head = open(p.name(), w, h, w - MARGIN - LOGO_W);
        head.fill(MARGIN + 3, 23, MARGIN + FACE + 3, 23 + FACE, 0x59000000);
        for (OmikujiCanvas.Image layer : face(who)) head.image(layer, MARGIN, 20, FACE, FACE, -1);
        head.name(p.name(), NAME_X, 20 + FACE / 2f, w - MARGIN - LOGO_W - 20 - NAME_X, 0xFFFBF3E2);
        pdf.picture(head.w, head.h, head::row, 0, 0, w, HEAD, false);

        float left = (w - span(Math.min(n, across))) / 2;   // 한 줄이 안 되면 가운데로
        for (int i = 0; i < n; i++) {
            OmikujiPaper.draw(paper, p.entries().get(i), 1f, i);
            int kind = Math.min(i, 1);
            float x = left + i % across * (WIDE + BETWEEN), y = HEAD + i / across * (TALL + BETWEEN);
            pdf.place(blankIds[kind], x, y, WIDE, TALL, true);
            pdf.place(pdf.image(paper.w, paper.h, (row, rgb) -> paper.row(row, rgb, blanks[kind], CLEAR[kind]), CLEAR[kind]), x, y, WIDE, TALL, false);
            drawn++;
        }
    }

    /** 첫 운세를 쪽마다 몇 명씩: 스무 명이 넘으면 여러 쪽에 고르게 (많아야 한 명 차이). */
    static int[] split(int n) {
        int[] out = new int[(n + PER_TIER * TIERS - 1) / (PER_TIER * TIERS)];
        for (int i = 0; i < out.length; i++) out[i] = n / out.length + (i < n % out.length ? 1 : 0);
        return out;
    }

    /** 가장 많은 쪽이 most 명일 때 한 단에 몇 명. 모든 쪽이 이 배치를 함께 쓴다. */
    static int perTier(int most) {
        int tiers = (most + PER_TIER - 1) / PER_TIER;
        return Math.max(3, (most + tiers - 1) / tiers);
    }

    /** 모두의 첫 운세. 쪽마다 인원과 배치, 높이가 비슷하다. */
    private void table() throws IOException {
        int[] sizes = split(people.size());
        int across = perTier(sizes[0]), from = 0;
        for (int page = 0; page < sizes.length; page++) {
            table(from, from + sizes[page], across, "모두 " + people.size() + "명" + (sizes.length > 1 ? "  " + (page + 1) + " / " + sizes.length : ""));
            from += sizes[page];
        }
    }

    /** 큰 종이 한 장에 오른쪽부터 한 사람이 세로 한 칸. 한 단이 차면 아래 단으로 넘어간다. from 번째부터 to 번째 앞까지. */
    private void table(int from, int to, int across, String count) throws IOException {
        int n = to - from, tiers = (n + across - 1) / across;
        int w = 2 * EDGE + LABEL + across * CELL, end = TOP + tiers * TIER, h = end + 15, right = w - EDGE - LABEL;
        int pageH = Math.max(H, HEAD + h + MARGIN);
        float x0 = (W - w) / 2f, y0 = HEAD + (pageH - HEAD - MARGIN - h) / 4f;
        OmikujiCanvas head = open(null, W, pageH, (W - LOGO_W) / 2);
        pdf.picture(head.w, head.h, head::row, 0, 0, W, HEAD, false);

        OmikujiSheet sheet = new OmikujiSheet(w, h, 0xFFF8EA);
        sheet.frame(EDGE, TOP, w - EDGE, end);
        for (int t = 0; t < tiers; t++) {
            int y = TOP + t * TIER;
            if (t > 0) sheet.wave(EDGE + 4, y, w - EDGE - 4, y);
            sheet.line(EDGE + 3, y + NAME_H, w - EDGE - 3, y + NAME_H);
            sheet.line(EDGE + 3, y + NAME_H + GRADE_H, w - EDGE - 3, y + NAME_H + GRADE_H);
            for (int i = 0; i < across; i++) sheet.line(right - i * CELL, y + 4, right - i * CELL, y + TIER - 4);
        }
        OmikujiCanvas.Image paper = sheet.image;
        pdf.picture(paper.w(), paper.h(), (y, rgb) -> {
            for (int x = 0, i = y * paper.w(), o = 0; x < paper.w(); x++) {
                int c = paper.px()[i++];
                rgb[o++] = (byte) (c >> 16);
                rgb[o++] = (byte) (c >> 8);
                rgb[o++] = (byte) c;
            }
        }, x0, y0, w, h, true);

        OmikujiCanvas ink = new OmikujiCanvas(font, w, TOP, SCALE);
        ink.clear(0xFF000000 | CLEAR[0]);
        OmikujiPaper.seal(ink, true, 1);
        OmikujiPaper.big(ink, "모두의 첫 운세", w / 2f, 9, 2, OmikujiPaper.INK);
        ink.text(count, w - 12 - ink.width(count), 17, OmikujiPaper.INK);
        write(ink, x0, y0);
        ink = new OmikujiCanvas(font, w, TIER, SCALE);
        for (int t = 0; t < tiers; t++) {
            ink.clear(0xFF000000 | CLEAR[0]);
            String[] labels = {"이름", "운세", "시"};
            int[] middles = {NAME_H / 2, NAME_H + GRADE_H / 2, NAME_H + GRADE_H + POEM_H / 2};
            for (int i = 0; i < 3; i++) for (int bold = 0; bold < 2; bold++) {
                OmikujiPaper.column(ink, labels[i], right + LABEL / 2 + bold, middles[i] - labels[i].length() * 9 / 2, OmikujiPaper.INK);
            }
            for (int i = 0; i < Math.min(across, n - t * across); i++) {
                int who = from + t * across + i, x = right - (i + 1) * CELL;
                cell(ink, who, x + CELL / 2);
                pdf.link(x0 + x, y0 + TOP + t * TIER, x0 + x + CELL, y0 + TOP + (t + 1) * TIER, who);
            }
            write(ink, x0, y0 + TOP + t * TIER);
        }
    }

    /** 표의 한 칸: 얼굴과 닉네임 / 등급 / 시. cx 는 칸의 가운데. */
    private void cell(OmikujiCanvas ink, int who, int cx) throws IOException {
        Person p = people.get(who);
        OmikujiBook.Entry e = p.entries().getFirst();
        ink.outline(cx - 15, 9, 30, 30, OmikujiPaper.INK);
        for (OmikujiCanvas.Image layer : face(who)) ink.image(layer, cx - 14, 10, 28, 28, -1);
        ink.nameDown(p.name(), cx, 46, CELL - 10, NAME_H - 5 - 46, OmikujiPaper.INK);
        for (int bold = 0; bold < 2; bold++) OmikujiPaper.big(ink, OmikujiPaper.spaced(OmikujiPaper.gradeName(e.result)), cx + bold, NAME_H + (GRADE_H - 16) / 2, 2, OmikujiPaper.fortuneColor(e.result));
        String[] poem = e.text().poem();                    // 종이에서처럼 세 층으로 어긋나게
        for (int i = 0; i < poem.length; i++) {
            OmikujiPaper.column(ink, poem[i], cx + 11 * (poem.length - 1) / 2 - 11 * i, NAME_H + GRADE_H + 9 + i % 3 * 4, OmikujiPaper.INK);
        }
    }

    /** 글만 있는 그림판을 이미 깔린 종이 위에 얹는다. */
    private void write(OmikujiCanvas ink, float x, float y) throws IOException {
        pdf.place(pdf.image(ink.w, ink.h, ink::row, CLEAR[0]), x, y, ink.w / (float) SCALE, ink.h / (float) SCALE, false);
    }

    /** 새 쪽을 열어 겨울밤을 깔고, 로고까지 그린 머리를 돌려준다. */
    private OmikujiCanvas open(String title, int w, int h, int logoX) throws IOException {
        pdf.page(title, w, h);
        int dot = OmikujiNight.DOT;
        OmikujiNight night = OmikujiNight.of((w + dot - 1) / dot, (h + dot - 1) / dot);
        pdf.picture(night.w() * SCALE, night.h() * SCALE, (y, rgb) -> {
            for (int x = 0, o = 0; x < night.w() * SCALE; x++) {
                int c = night.at(x / SCALE, y / SCALE);
                rgb[o++] = (byte) (c >> 16);
                rgb[o++] = (byte) (c >> 8);
                rgb[o++] = (byte) c;
            }
        }, 0, 0, night.w() * dot, night.h() * dot, false);

        OmikujiCanvas head = new OmikujiCanvas(font, w, HEAD, SCALE);
        head.image(new OmikujiCanvas.Image(night.dots(), night.w(), night.h()), 0, 0, night.w() * dot, night.h() * dot, -1);
        int y = 16;
        head.image(OmikujiCanvas.Image.load(ModReg.id("textures/gui/omikuji/pdf_logo.png")), logoX, y, LOGO_W, LOGO_H, -1);
        head.pose().pushMatrix();
        head.pose().translate(logoX + YEAR_X, y + 50);
        head.pose().scale(2, 2);
        head.shadowed("카운트다운", 0, 0, 0xFFFFD75E);
        head.pose().popMatrix();
        return head;
    }
}
