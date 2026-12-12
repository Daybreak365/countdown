package dev.newyear.countdown.casino;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * 같은 받침대·휠 움직임·레버를 쓰는 돌림판 네 가지 (블록 하나에 하나씩).
 *
 * 넷 다 휠 앞 가운데 칸에 작은 베팅 테이블이 있고 칩은 그 위에 쌓인다.
 * FORTUNE (일반 돌림판): 42칸, 칸마다 배수 하나(×2 ~ ×40). 테이블의 배수 칸 여섯(또는 휠의 칸)을 눌러 그 배수에 걸고,
 * 휠이 그 배수의 칸에 서면 그 배수만큼 돌려받는다.
 * LUCK_LOW · LUCK_MID · LUCK_HIGH (복불복 돌림판, 위험 낮음·보통·높음): 20칸(높음은 32칸), 칸마다 배수(×0 ~ ×30, 1 보다 작을 수도 있음).
 * 테이블이나 휠 어디를 눌러도 이 휠에 걸리고, 휠이 선 칸의 배수만큼 돌려받는다(LuckRules).
 *
 * 베팅 자리(spot)는 일반 돌림판에서 배수 종류(WheelRules 의 0 ~ 5)이고, 복불복은 늘 0 이다. 결과는 휠 칸 번호.
 */
public enum WheelGame {
    FORTUNE("fortune_wheel", -1, WheelRules.SEGMENTS),
    LUCK_LOW("luck_wheel_low", LuckRules.LOW, LuckRules.segments(LuckRules.LOW)),
    LUCK_MID("luck_wheel_mid", LuckRules.MID, LuckRules.segments(LuckRules.MID)),
    LUCK_HIGH("luck_wheel_high", LuckRules.HIGH, LuckRules.segments(LuckRules.HIGH));

    /** 블록·아이템 id. */
    public final String id;
    /** 복불복 휠의 위험(LuckRules 의 줄), 일반 돌림판은 -1. */
    public final int ring;
    public final int segments;
    /** 칸 하나의 각도. */
    public final double seg;

    WheelGame(String id, int ring, int segments) {
        this.id = id;
        this.ring = ring;
        this.segments = segments;
        this.seg = WheelSpin.TAU / segments;
    }

    public boolean luck() {
        return ring >= 0;
    }

    /** 말(lang) 키: casino.newyearcountdown.<wheel|luck>.… */
    public String key(String suffix) {
        return "casino.newyearcountdown." + (luck() ? "luck" : "wheel") + "." + suffix;
    }

    public boolean validSpot(int spot) {
        return luck() ? spot >= 0 && spot < segments : WheelRules.validKind(spot);
    }

    /** 칸의 배수 종류(일반 돌림판) / 배수(복불복, 10분의 1 단위). */
    public int valueAt(int segment) {
        return luck() ? LuckRules.tenths(ring, segment) : WheelRules.kindAt(segment);
    }

    /** 이 자리에 건 칩이 이 결과 칸에서 돌려받는 양 (건 칩 포함). */
    public long returnFor(int spot, long stake, int segment) {
        return luck() ? LuckRules.returnFor(ring, stake, segment) : WheelRules.returnFor(spot, stake, segment);
    }

    /** 잔치 칸 (일반 ×40 / 위험 높음 ×30): 건 사람이 없어도 팡파르. */
    public boolean jackpot(int segment) {
        if (segment < 0) return false;
        return luck() ? LuckRules.tenths(ring, segment) == LuckRules.TOP : WheelRules.kindAt(segment) == WheelRules.JACKPOT;
    }

    /** 작은 축하를 할 만큼 큰 칸 (일반 ×20 이상 / 복불복은 ×5 이상이거나 그 휠의 최고 배수). */
    public boolean big(int segment) {
        if (segment < 0) return false;
        if (!luck()) return WheelRules.kindAt(segment) >= 4;
        int t = LuckRules.tenths(ring, segment);
        return t >= 5 * LuckRules.UNIT || (t > LuckRules.UNIT && t == LuckRules.best(ring));
    }

    /** 이 자리에 건 사람이 잔치 칸을 맞혔는지 (주변에 알린다). */
    public boolean hitsJackpot(int spot, int segment) {
        return jackpot(segment) && returnFor(spot, 1, segment) > 0;
    }

    // ------------------------------------------------------------------ 글자

    /** 휠 이름 (복불복은 위험 색으로): "위험 높음". 일반 돌림판은 건 배수 이름: "×10 적". */
    public Component spotText(int spot) {
        if (!luck()) return WheelBlockEntity.kindText(spot);
        ChatFormatting color = ring == LuckRules.LOW ? ChatFormatting.BLUE : ring == LuckRules.MID ? ChatFormatting.YELLOW : ChatFormatting.RED;
        return Component.translatable("casino.newyearcountdown.luck.spot", ringName(ring)).withStyle(color, ChatFormatting.BOLD);
    }

    /** 결과 이름: "×10 적" / "×1.2" / "꽝". */
    public Component resultText(int segment) {
        if (!luck()) return WheelBlockEntity.kindText(WheelRules.kindAt(segment));
        return luckValue(ring, LuckRules.tenths(ring, segment));
    }

    /** 칩을 놓았을 때 알림. */
    public Component placedText(int spot, long onSpot, long total) {
        if (!luck()) {
            return Component.translatable("casino.newyearcountdown.wheel.placed", spotText(spot), WheelRules.MULT[spot],
                    CasinoChips.format(onSpot), CasinoChips.format(total));
        }
        return Component.translatable("casino.newyearcountdown.luck.placed", spotText(spot), CasinoChips.format(onSpot), CasinoChips.format(total));
    }

    public static Component ringName(int ring) {
        return Component.translatable("casino.newyearcountdown.luck.ring." + LuckRules.IDS[ring]);
    }

    /** 복불복 배수 글자 (색): "×1.2", 꽝은 회색. */
    public static MutableComponent luckValue(int ring, int tenths) {
        if (tenths == 0) return Component.translatable("casino.newyearcountdown.luck.zero").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.BOLD);
        ChatFormatting c = tenths == LuckRules.TOP ? ChatFormatting.GOLD : tenths < LuckRules.UNIT ? ChatFormatting.GRAY
                : tenths == LuckRules.UNIT ? ChatFormatting.WHITE
                : ring == LuckRules.LOW ? ChatFormatting.BLUE : ring == LuckRules.MID ? ChatFormatting.YELLOW : ChatFormatting.RED;
        return Component.literal("×" + LuckRules.number(tenths)).withStyle(c, ChatFormatting.BOLD);
    }

    public static WheelGame byRing(int ring) {
        return ring == LuckRules.LOW ? LUCK_LOW : ring == LuckRules.MID ? LUCK_MID : LUCK_HIGH;
    }
}
