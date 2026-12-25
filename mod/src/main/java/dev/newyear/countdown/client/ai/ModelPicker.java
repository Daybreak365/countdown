package dev.newyear.countdown.client.ai;

import dev.newyear.countdown.casino.CasinoChips;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 소원 창 아래의 모델 단추와, 누르면 뜨는 표(모델 × 추론 강도). 칸마다 대답 하나에 보통 드는 칩을 적어 비교하며 고르게 한다.
 * 값과 목록은 서버가 보낸다 ({@link AiClientState#models}).
 */
final class ModelPicker {
    private static final int NAME_W = 112, ROW_H = 24, HEAD_H = 34, FOOT_H = 28;
    private static final String CHIP = "\uE9A3 ";
    private boolean open;
    private int x, y, w, h;

    boolean isOpen() {
        return open && AiClientState.modelChoice;
    }

    void close() {
        open = false;
    }

    /** 지금 고른 모델을 적은 단추. 자리가 좁으면 모델 이름만. */
    void drawButton(GuiGraphicsExtractor g, Font font, Hits hits, int bx, int by, int maxW, int mx, int my, float a) {
        if (!AiClientState.modelChoice || AiClientState.modelNow < 0) return;
        String name = AiClientState.models.get(AiClientState.modelNow).name(), full = name + " · " + AiClientState.efforts.get(AiClientState.effortNow).name();
        String label = font.width(full) + 12 <= maxW ? full : name;
        int bw = Math.min(maxW, font.width(label) + 12);
        WishUi.button(g, font, label, bx, by, bw, 14, mx, my, true, WishUi.GOLD, a);
        hits.add(bx, by, bw, 14, () -> open = true);
    }

    /** 다른 칸보다 먼저 불러 클릭을 가로챈다. 표 밖을 누르면 닫힌다. */
    void layout(Hits hits, int x0, int x1, int bottom, int screenW, int screenH) {
        if (!isOpen()) return;
        w = Math.min(330, x1 - x0 - 12);
        h = HEAD_H + AiClientState.models.size() * ROW_H + FOOT_H;
        x = (x0 + x1 - w) / 2;
        y = bottom - 28 - h;
        int cols = AiClientState.efforts.size();
        for (int m = 0; m < AiClientState.models.size(); m++) for (int e = 0; e < cols; e++) {
            int mi = m, ei = e;
            hits.add(cellX(e, cols), rowY(m), cellW(cols), ROW_H - 3, () -> {
                AiClientState.chooseModel(mi, ei);
                open = false;
            });
        }
        hits.add(x, y, w, h, () -> { });
        hits.add(0, 0, screenW, screenH, () -> open = false);
    }

    private int nameW() {
        return Math.min(NAME_W, w * 2 / 5);
    }

    private int cellW(int cols) {
        return (w - nameW() - 14) / cols - 3;
    }

    private int cellX(int e, int cols) {
        return x + 8 + nameW() + e * (cellW(cols) + 3);
    }

    private int rowY(int m) {
        return y + HEAD_H + m * ROW_H;
    }

    void draw(GuiGraphicsExtractor g, Font font, int mx, int my) {
        if (!isOpen()) return;
        g.nextStratum();
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF0A1A14);   // 판이 살짝 비치므로 뒤의 글자를 가린다
        WishUi.panel(g, x, y, x + w, y + h, 1);
        g.text(font, "모델과 추론 강도", x + 10, y + 8, WishUi.textAlpha(WishUi.GOLD, 1), false);
        int cols = AiClientState.efforts.size(), cw = cellW(cols), shownM = AiClientState.modelNow, shownE = AiClientState.effortNow;
        for (int e = 0; e < cols; e++) {
            g.centeredText(font, AiClientState.efforts.get(e).name(), cellX(e, cols) + cw / 2, y + 22, WishUi.textAlpha(WishUi.TEXT_DIM, 1));
        }
        for (int m = 0; m < AiClientState.models.size(); m++) {
            AiClientState.ModelOption model = AiClientState.models.get(m);
            int ry = rowY(m);
            boolean last = m == AiClientState.models.size() - 1;   // 싼 것부터 오므로 마지막이 가장 비싸다
            g.text(font, model.name(), x + 10, ry + 1, WishUi.textAlpha(last ? WishUi.WARNING : WishUi.TEXT, 1), false);
            g.text(font, font.plainSubstrByWidth(model.note(), nameW() - 4), x + 10, ry + 11, WishUi.textAlpha(WishUi.TEXT_FAINT, 1), false);
            for (int e = 0; e < cols; e++) {
                int cx = cellX(e, cols);
                boolean now = m == AiClientState.modelNow && e == AiClientState.effortNow, hover = WishUi.inside(mx, my, cx, ry, cw, ROW_H - 3);
                if (hover) {
                    shownM = m;
                    shownE = e;
                }
                WishUi.well(g, cx, ry, cw, ROW_H - 3, now ? WishUi.TAB_SELECTED : hover ? WishUi.TAB_HOVER : WishUi.FIELD_BG,
                        now || hover ? WishUi.EDGE_GOLD : WishUi.EDGE_GOLD_DIM, 1);
                String price = AiClientState.chipsEnabled ? CasinoChips.format(AiClientState.price(m, e, 0)) : now ? "선택" : "";
                int icon = AiClientState.chipsEnabled ? font.width(CHIP) : 0, tx = cx + (cw - icon - font.width(price)) / 2;
                if (icon > 0) g.text(font, CHIP, tx, ry + 7, WishUi.textAlpha(0xFFFFFFFF, 1), false);
                g.text(font, price, tx + icon, ry + 7, WishUi.textAlpha(now ? WishUi.GOLD : last ? WishUi.WARNING : WishUi.TEXT, 1), false);
            }
        }
        int fy = y + h - FOOT_H + 2;
        if (AiClientState.chipsEnabled && shownM >= 0) {
            line(g, font, "대답 한 번에 보통 드는 칩이에요. 다음 대답부터 바뀌어요.", fy);
            line(g, font, "칩 " + CasinoChips.format(AiClientState.price(shownM, shownE, 1)) + "개부터, 한 번에 많아도 "
                    + CasinoChips.format(AiClientState.price(shownM, shownE, 2)) + "개", fy + 11);
        } else {
            line(g, font, "다음 대답부터 바뀌어요. 강도가 높을수록 오래 걸려요.", fy);
        }
    }

    private void line(GuiGraphicsExtractor g, Font font, String text, int ly) {
        g.text(font, font.plainSubstrByWidth(text, w - 20), x + 10, ly, WishUi.textAlpha(WishUi.TEXT_DIM, 1), false);
    }
}
