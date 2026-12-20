package dev.newyear.countdown.client.ai;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextSelectionTest {
    private static TextSelection.Caret at(int line, int offset) {
        return new TextSelection.Caret(line, offset);
    }

    @Test void wrappedRowsMapBackToTheOriginalText() {
        String text = "흑요권을 제외한 활성화된 것들\n삭제해줘";
        // 줄바꿈이 공백과 개행을 뺀 줄들
        int[] starts = TextSelection.rowStarts(text, List.of("흑요권을 제외한", "활성화된 것들", "삭제해줘"));
        assertArrayEquals(new int[]{0, 9, 17}, starts);
        assertEquals("활성화된", text.substring(starts[1], starts[1] + 4));
    }

    @Test void rowsMissingFromTheTextFollowThePreviousRow() {
        assertArrayEquals(new int[]{0, 5, 5}, TextSelection.rowStarts("hello", List.of("hello", "§x", "")));
    }

    @Test void selectionKeepsTheOriginalSpacingAndSeparatesBubbles() {
        List<String> lines = List.of("첫 번째 말풍선 글", "두 번째", "세 번째 말풍선");
        assertEquals("말풍선 글\n두 번째\n세 번째", TextSelection.selected(lines, at(0, 5), at(2, 4)));
        assertEquals("번째", TextSelection.selected(lines, at(1, 4), at(1, 2)), "dragging backwards");
        assertEquals("", TextSelection.selected(lines, at(1, 3), at(1, 3)));
        assertEquals("세 번째 말풍선", TextSelection.selected(lines, at(2, 0), at(2, 999)), "offsets are clamped");
    }

    @Test void highlightCoversOnlyTheSelectedPartOfEachRow() {
        TextSelection.Caret a = at(0, 12), b = at(2, 3);
        assertArrayEquals(new int[]{2, 10}, TextSelection.rowRange(0, 10, 10, a, b), "first row from the anchor");
        assertNull(TextSelection.rowRange(0, 0, 10, a, b), "rows before the anchor");
        assertArrayEquals(new int[]{0, 7}, TextSelection.rowRange(1, 0, 7, b, a), "whole middle bubble");
        assertArrayEquals(new int[]{0, 3}, TextSelection.rowRange(2, 0, 9, a, b));
        assertNull(TextSelection.rowRange(3, 0, 5, a, b));
    }
}
