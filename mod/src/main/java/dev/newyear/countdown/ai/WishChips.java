package dev.newyear.countdown.ai;

import dev.newyear.countdown.ai.agent.TurnRequest;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.CasinoData;
import dev.newyear.countdown.casino.ChipPouch;
import dev.newyear.countdown.ai.usage.UsageTracker;
import dev.newyear.countdown.jjan.JjanHappyHour;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 소원 값을 카지노 칩으로 내기. 대답이 끝나기 전에는 얼마가 들지 모르므로 카드 가승인처럼 한다.
 *
 * <ol>
 * <li>말을 걸면 칩을 최대 {@link AiConfig#wishChipHold} 개까지 맡긴다(가방에서 빠진다). {@link AiConfig#wishChipMinimum} 보다 적으면 거절.</li>
 * <li>AI 가 요청할 때마다 실제 비용을 더해 가고, 다음 요청까지 하면 맡긴 칩을 넘길 것 같으면 도구를 끊고 마무리 대답을 하게 한다.</li>
 * <li>끝나면 쓴 비용만큼(올림, 맡긴 칩 이하)만 받고 나머지를 돌려준다. 서버가 그 사이 꺼지면 다음 시작 때 모두 돌려준다.</li>
 * </ol>
 * 해피아워에 말을 건 대답은 처음부터 끝까지 {@link JjanHappyHour#WISH_OFF}% 할인한다 ({@link #rate}). 받는 칩뿐 아니라 맡기는 칩과 최소도
 * 같은 비율로 줄이므로, 대답 하나에 쓸 수 있는 실제 AI 비용은 그대로다.
 * 모델과 추론 강도({@link WishModels.Choice})가 비쌀수록 맡기는 칩과 최소도 커진다.
 * 관리자가 정한 {@link AiConfig#wishPriceMultiplier} 도 할인처럼 받는 칩·맡기는 칩·최소에 똑같이 곱한다.
 */
public final class WishChips {
    private WishChips() {}

    /** 칩을 받는 대답: 플레이어가 말한 것, AI 창에 답한 것, 스크립트가 AI 를 부른 것 (자율 이벤트는 서버 몫). */
    public static boolean applies(TurnRequest req) {
        return AiConfig.get().wishChipsEnabled && req.player() != null && req.kind() != TurnRequest.Kind.AUTONOMOUS;
    }

    /** 해피아워 할인 비율: 보통 1, 해피아워면 0.7. */
    public static double rate(boolean happyHour) {
        return happyHour ? (100 - JjanHappyHour.WISH_OFF) / 100.0 : 1;
    }

    /** 모델과 상관없는 칩 값 비율: 해피아워 할인 × 관리자 배수. */
    private static double level(boolean happyHour) {
        return rate(happyHour) * AiConfig.get().wishPriceMultiplier;
    }

    /** 이 모델로 쓴 비용의 칩 값 비율: 해피아워 할인 × 관리자 배수 × Astra 배수. */
    public static double rate(WishModels.Choice c, boolean happyHour) {
        return level(happyHour) * WishModels.markup(AiConfig.get(), c.model());
    }

    /** 배수를 보여 주는 글: 1.5, 2, 0.25. */
    public static String multiplierText(double m) {
        return java.math.BigDecimal.valueOf(m).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /** 비용(달러) → 칩 (올림). rate = 이 대답의 칩 값 비율. */
    public static long chips(double usd, double rate) {
        if (!(usd > 0)) return 0;
        return (long) Math.ceil(usd * AiConfig.get().wishChipsPerUsd * rate - 1e-9);
    }

    /** 칩 → 달러. */
    public static double usd(long chips, double rate) {
        return chips / (AiConfig.get().wishChipsPerUsd * rate);
    }

    /** 할인도 관리자 배수도 넣지 않은, 이 조합의 예상 칩 (10개 단위 올림). 실제 기록에 따라 흔들리지 않게 예상값만 쓴다. */
    private static long expected(WishModels.Choice c) {
        return (chips(WishModels.estimateUsd(AiConfig.get(), c), WishModels.markup(AiConfig.get(), c.model())) + 9) / 10 * 10;
    }

    /** 말을 걸 수 있는 최소 칩: 설정값, 비싼 조합이면 보통 드는 만큼. */
    public static long minimum(WishModels.Choice c, boolean happyHour) {
        return Math.max(1, Math.round(Math.max(AiConfig.get().wishChipMinimum, expected(c)) * level(happyHour)));
    }

    /** 대답 하나에 맡기는 최대 칩: 설정값, 비싼 조합이면 보통 드는 것의 여섯 배 (일이 중간에 끊기지 않게). */
    public static long maxHold(WishModels.Choice c, boolean happyHour) {
        return Math.max(1, Math.round(Math.max(AiConfig.get().wishChipHold, expected(c) * 6) * level(happyHour)));
    }

    /** 말을 걸 수 없으면 플레이어에게 보여 줄 문장, 되면 null. */
    public static String refusal(TurnRequest req, ServerPlayer p, WishModels.Choice c) {
        if (!applies(req)) return null;
        if (p == null) return "칩을 낼 사람이 없구나. (소원 주인이 접속해 있어야 합니다)";
        long have = CasinoBank.chipValue(p);
        long min = minimum(c, JjanHappyHour.honored());
        if (have < min) {
            boolean cheaper = AiConfig.get().wishModelChoice && min > minimum(new WishModels.Choice(WishModels.TERRA, "low"), JjanHappyHour.honored());
            return "칩이 모자라는구나… 칩을 조금 더 모아 오거라. (" + (cheaper ? c.label() + "으로 " : "") + "말을 걸려면 칩 " + CasinoChips.format(min)
                    + "개 이상, 지금 " + CasinoChips.format(have) + "개" + (cheaper ? ". 소원 창 아래에서 더 싼 모델을 고를 수 있습니다" : "")
                    + (have + ChipPouch.value(p) >= min ? ". 칩 보관함에서 칩을 꺼내면 됩니다" : "") + ")";
        }
        return null;
    }

    /** 칩을 맡긴다 (가방에서 뺀다). 맡긴 개수, 못 맡겼으면 0. 서버 스레드에서. */
    public static long hold(ServerPlayer p, WishModels.Choice c, boolean happyHour) {
        MinecraftServer server = p.level().getServer();
        if (server == null) return 0;
        long amount = Math.min(maxHold(c, happyHour), CasinoBank.chipValue(p));
        if (amount <= 0 || !CasinoBank.pay(p, amount)) return 0;
        CasinoData data = CasinoData.get(server);
        CasinoData.Account a = data.account(p.getUUID());
        a.name = p.getGameProfile().name();
        a.wishHold += amount;
        data.touch();
        return amount;
    }

    /** 정산 결과: 받은 칩, 돌려준 칩. */
    public record Settled(long charged, long refunded) {}

    /** 쓴 비용만큼 받고 나머지를 돌려준다 (접속해 있지 않으면 다음 접속 때). 서버 스레드에서. */
    public static Settled settle(MinecraftServer server, UUID owner, String name, long held, double spentUsd, double rate) {
        long charged = Math.min(held, chips(spentUsd, rate));
        long refunded = held - charged;
        CasinoData data = CasinoData.get(server);
        CasinoData.Account a = data.account(owner);
        a.wishHold = Math.max(0, a.wishHold - held);
        a.wishSpent += charged;
        data.touch();
        CasinoBank.credit(server, owner, name == null ? "" : name, refunded);
        return new Settled(charged, refunded);
    }

    /** 다음 요청까지 하면 맡긴 칩을 넘길 것 같은지: 지금까지 쓴 비용 + 마지막 요청 비용의 1.5배. */
    public static boolean nearlySpent(long held, double spentUsd, double lastRequestUsd, double rate) {
        return spentUsd + lastRequestUsd * 1.5 >= usd(held, rate);
    }

    /** 이 조합으로 대답 하나에 보통 드는 칩 (실제 평균, 기록이 적으면 예상값). */
    public static long typical(UsageTracker usage, WishModels.Choice c, boolean happyHour) {
        return chips(WishModels.typicalUsd(AiConfig.get(), usage, c), rate(c, happyHour));
    }
}
