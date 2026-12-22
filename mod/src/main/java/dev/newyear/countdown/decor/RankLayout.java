package dev.newyear.countdown.decor;

import java.util.Locale;

/**
 * 순위 전광판의 자리 배치 (칸 단위, 판의 왼쪽 아래가 원점). 폭·높이·줄 수만으로 정해지고, 어떤 크기에서도 칸들이 겹치지 않는다.
 * 왼쪽부터: 순위 · 변동 표시 · 얼굴 · 이름 · 금액 · 단위 그림.
 */
public final class RankLayout {
    /** 글자 한 점의 기준: 줄 높이의 이만큼이 글자 높이(8점)다. */
    private static final double TEXT = 0.6;
    /** 이보다 줄여야 들어가면 이름은 … 으로 자르고 금액은 만·억으로 줄여 쓴다. */
    public static final double TIGHT = 0.7;

    public final double w, h, pad, head, pitch, card, left, right;
    /** 글자 한 점의 크기. */
    public final double px;
    public final double rankX, markX, markW, faceX, nameX, iconX, icon, amountR;
    public final int rows;

    public RankLayout(double w, double h, int rows, boolean faces, boolean marks) {
        this.w = w;
        this.h = h;
        this.rows = rows;
        pad = Math.clamp(Math.min(w, h) * 0.05, 0.08, 0.4);
        head = Math.clamp(Math.min(h * 0.165, w * 0.17), 0.36, 1.6);
        pitch = (h - pad * 2 - head) / rows;
        card = Math.min(pitch * 0.88, w * 0.095);
        px = card * TEXT / 8;
        left = pad;
        right = w - pad;
        double g = card * 0.16;
        rankX = left + g + card * 0.5;
        double x = rankX + card * 0.5 + g;
        markW = marks ? card * 0.56 : 0;
        markX = x + markW / 2;
        if (marks) x += markW + g;
        faceX = x + card * 0.39;
        nameX = faces ? x + card * 0.78 + card * 0.2 : x;
        icon = card * 0.62;
        iconX = right - g * 1.4 - icon / 2;
        amountR = iconX - icon / 2 - g;
    }

    /** 이 자리(줄 번호, 옮기는 중이면 소수)에 놓인 줄의 아래 끝. */
    public double y(double pos) {
        return h - pad - head - (pos + 0.5) * pitch - card / 2;
    }

    /** 금액이 쓸 수 있는 가장 넓은 폭. 나머지가 이름의 몫이다. */
    public double amountRoom() {
        return (amountR - nameX) * 0.56;
    }

    /** 금액을 실제로 이만큼 썼을 때 이름이 쓸 수 있는 폭. */
    public double nameRoom(double amount) {
        return Math.max(0, amountR - amount - card * 0.3 - nameX);
    }

    /** 글자 폭(점)이 room 안에 들어가게 하는 배율 (1 이 기준 크기). */
    public double fit(double dots, double room) {
        return dots <= 0 ? 1 : Math.min(1, room / (dots * px));
    }

    // ------------------------------------------------------------------ 틀

    /** 테두리 틀의 폭. */
    public static double frame(double w, double h) {
        return Math.clamp(Math.min(w, h) * 0.04, 0.12, 0.32);
    }

    /** 틀 위로 솟는 왕관 장식의 높이. */
    public static double crest(double w, boolean crown) {
        return crown ? Math.clamp(w * 0.12, 0.4, 1.5) : 0;
    }

    /** 판의 아래 끝 (놓은 칸 바닥 = 0). 천장에 달면 장식까지, 바닥에 세우면 아래 틀까지 공간 안에 들어온다. */
    public static double bottom(String mount, double w, double h, double drop, boolean crown) {
        return switch (mount) {
            case "ceiling" -> 1 - drop - h - frame(w, h) - crest(w, crown);
            case "floor" -> drop + frame(w, h) + 0.1;
            default -> 0.5 - h / 2;
        };
    }

    // ------------------------------------------------------------------ 숫자

    /** +12,450 · 0 · -3,420. signed 가 아니면 부호 없이. */
    public static String number(long v, boolean signed) {
        return (signed && v > 0 ? "+" : "") + String.format(Locale.ROOT, "%,d", v);
    }

    /** 아주 긴 수를 만·억·조로 (소수 한 자리). 줄여도 짧아지지 않으면 그대로. */
    public static String brief(long v, boolean signed) {
        double a = Math.abs((double) v);
        String[] unit = {"조", "억", "만"};
        double[] size = {1e12, 1e8, 1e4};
        for (int i = 0; i < 3; i++) if (a >= size[i] * 10) return (v < 0 ? "-" : signed ? "+" : "") + String.format(Locale.ROOT, "%,.1f", Math.floor(a / size[i] * 10) / 10) + unit[i];
        return number(v, signed);
    }
}
