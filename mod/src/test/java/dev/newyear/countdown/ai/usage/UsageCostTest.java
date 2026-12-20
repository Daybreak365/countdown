package dev.newyear.countdown.ai.usage;

import com.google.gson.JsonParser;
import dev.newyear.countdown.ai.openai.ApiResponse;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

/** 게임 안 비용이 OpenAI 청구액과 같은 규칙으로 계산되는지 (캐시 쓰기, 긴 문맥 할증). */
class UsageCostTest {
    private final UsageTracker usage = new UsageTracker(ZoneId.of("UTC"));
    private static final double[] ASTRA = {8, .4, 40};

    @Test void cacheWritesAreParsedAndBilledAboveUncachedInput() {
        ApiResponse r = ApiResponse.parse(JsonParser.parseString("""
                {"id":"r","status":"completed","model":"gpt-6.3-astra-2026-12-11","output":[],
                 "usage":{"input_tokens":10000,"output_tokens":500,
                  "input_tokens_details":{"cached_tokens":4000,"cache_write_tokens":5000,
                   "cache_write_tokens_details":{"ttl_30m_tokens":4000,"ttl_12h_tokens":1000}},
                  "output_tokens_details":{"reasoning_tokens":120}}}""").getAsJsonObject());
        ApiResponse.Usage u = r.usage;
        assertEquals(4000, u.cacheWrite30m());
        assertEquals(1000, u.cacheWrite12h());
        // 일반 1000·8 + 캐시 읽기 4000·0.4 + 쓰기 (4000·1.25 + 1000·2.5)·8 + 출력 500·40
        double expected = (1000 * 8 + 4000 * .4 + (4000 * 1.25 + 1000 * 2.5) * 8 + 500 * 40) / 1e6;
        assertEquals(expected, usage.cost(u, ASTRA), 1e-12);
        assertEquals(expected, usage.cost(u.plus(ApiResponse.Usage.ZERO), ASTRA), 1e-12);
    }

    @Test void cacheWriteTotalWithoutDetailsCountsAsThirtyMinutes() {
        ApiResponse r = ApiResponse.parse(JsonParser.parseString("""
                {"output":[],"usage":{"input_tokens":3000,"output_tokens":0,
                 "input_tokens_details":{"cached_tokens":0,"cache_write_tokens":2000}}}""").getAsJsonObject());
        assertEquals(2000, r.usage.cacheWrite30m());
        assertEquals((1000 * 8 + 2000 * 1.25 * 8) / 1e6, usage.cost(r.usage, ASTRA), 1e-12);
    }

    @Test void oldResponsesWithoutCacheWritesKeepThePlainFormula() {
        ApiResponse.Usage u = new ApiResponse.Usage(10000, 4000, 500, 0);
        assertEquals((6000 * 8 + 4000 * .4 + 500 * 40) / 1e6, usage.cost(u, ASTRA), 1e-12);
    }

    @Test void requestsAboveTheLongContextLimitAreSurchargedWhole() {
        long n = UsageTracker.LONG_CONTEXT_TOKENS;
        ApiResponse.Usage edge = new ApiResponse.Usage(n, 0, 1000, 0);
        ApiResponse.Usage over = new ApiResponse.Usage(n + 1, 0, 1000, 0);
        assertEquals((n * 8 + 1000 * 40) / 1e6, usage.cost(edge, ASTRA), 1e-9);
        assertEquals(((n + 1) * 8 * 2 + 1000 * 40 * 1.5) / 1e6, usage.cost(over, ASTRA), 1e-9);
    }
}
