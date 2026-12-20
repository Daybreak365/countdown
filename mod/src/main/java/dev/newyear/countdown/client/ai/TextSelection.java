package dev.newyear.countdown.client.ai;

import java.util.List;

/** 소원 대화 말풍선에서 드래그해 고른 글. 위치는 (말풍선 번호, 원문 속 글자 위치)로 센다. */
final class TextSelection {
    private TextSelection() {}

    record Caret(int line, int offset) implements Comparable<Caret> {
        @Override
        public int compareTo(Caret o) {
            return line != o.line ? Integer.compare(line, o.line) : Integer.compare(offset, o.offset);
        }

        static Caret min(Caret a, Caret b) {
            return a.compareTo(b) <= 0 ? a : b;
        }

        static Caret max(Caret a, Caret b) {
            return a.compareTo(b) <= 0 ? b : a;
        }
    }

    /**
     * 줄바꿈된 각 줄이 원문 어디서 시작하는지. 줄바꿈은 줄 끝 공백·개행을 빼므로 앞에서부터 차례로 찾는다.
     * 원문에서 못 찾는 줄(서식 코드가 빠진 경우 등)은 바로 앞 줄 끝에서 시작한다고 본다.
     */
    static int[] rowStarts(String text, List<String> rows) {
        int[] starts = new int[rows.size()];
        int pos = 0;
        for (int i = 0; i < rows.size(); i++) {
            String row = rows.get(i);
            int at = row.isEmpty() ? pos : text.indexOf(row, pos);
            if (at < 0) at = Math.min(pos, text.length());
            starts[i] = at;
            pos = Math.min(text.length(), at + row.length());
        }
        return starts;
    }

    /** 고른 글. 말풍선이 바뀌는 곳에는 줄바꿈을 넣는다. */
    static String selected(List<String> lines, Caret a, Caret b) {
        Caret from = Caret.min(a, b), to = Caret.max(a, b);
        StringBuilder out = new StringBuilder();
        for (int i = Math.max(0, from.line()); i <= to.line() && i < lines.size(); i++) {
            String text = lines.get(i);
            int s = i == from.line() ? clamp(from.offset(), text) : 0;
            int e = i == to.line() ? clamp(to.offset(), text) : text.length();
            if (i > from.line()) out.append('\n');
            if (e > s) out.append(text, s, e);
        }
        return out.toString();
    }

    /** 한 줄(원문 rowStart 부터 rowLength 글자) 안에서 칠할 범위 [시작, 끝) — 없으면 null. */
    static int[] rowRange(int line, int rowStart, int rowLength, Caret a, Caret b) {
        Caret from = Caret.min(a, b), to = Caret.max(a, b);
        if (line < from.line() || line > to.line()) return null;
        int s = line == from.line() ? from.offset() - rowStart : 0;
        int e = line == to.line() ? to.offset() - rowStart : rowLength;
        s = Math.max(0, Math.min(rowLength, s));
        e = Math.max(0, Math.min(rowLength, e));
        return e > s ? new int[]{s, e} : null;
    }

    private static int clamp(int offset, String text) {
        return Math.max(0, Math.min(text.length(), offset));
    }
}
