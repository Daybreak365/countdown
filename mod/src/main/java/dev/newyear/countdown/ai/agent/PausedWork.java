package dev.newyear.countdown.ai.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 한도(맡긴 칩, 도구 횟수, 출력 토큰)에 걸리거나 오류로 끊긴 대답이 그때까지 한 일. 대화 기록에는 말만 남으므로, 이어서 할 때
 * 이미 한 일을 처음부터 다시 하지 않도록 도구 호출을 줄여 적어 소원에 남긴다. (순수 계산)
 */
final class PausedWork {
    /** 다음 대답에 다시 보내는 글자 수의 한도: 이어 하기의 값이 처음부터 다시 하는 것보다 훨씬 싸야 한다. */
    static final int MAX = 12_000;
    /** 스크립트 본문은 이어서 고쳐야 하므로 길게, 나머지는 짧게. */
    private static final int CODE = 4_000, ARGS = 300, OUT = 500;

    private PausedWork() {}

    static final String INTRO = "[paused work — your previous reply to this wish was cut off before it was finished. These are the tool calls you already made "
            + "(oldest first, shortened). They really happened: do not repeat them, check ids with get_active_content when unsure, and continue from where you stopped "
            + "unless the player now asks for something else.]\n";

    /** 이미 적어 둔 것(before) 뒤에 이번에 한 일을 더한다. 넘치면 오래된 것부터 버린다. 한 일이 없으면 before 그대로. */
    static String add(String before, List<AgentRunner.ToolTrace> trace) {
        List<String> kept = new ArrayList<>();
        int room = MAX;
        for (int i = trace.size() - 1; i >= 0 && room > 0; i--) {
            String s = line(trace.get(i));
            if (s.length() > room) break;
            kept.add(s);
            room -= s.length();
        }
        Collections.reverse(kept);
        String now = String.join("", kept), old = before == null ? "" : before;
        if (old.length() > room) {
            int cut = old.indexOf("\n- ", old.length() - room);   // 줄 가운데를 자르지 않는다
            old = cut < 0 || room <= 0 ? "" : old.substring(cut + 1);
        }
        return old + now;
    }

    private static String line(AgentRunner.ToolTrace t) {
        return "- " + t.name() + " " + clip(t.arguments(), t.name().contains("script") ? CODE : ARGS) + " => " + clip(t.result(), OUT) + "\n";
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        s = s.replace('\n', ' ');
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
