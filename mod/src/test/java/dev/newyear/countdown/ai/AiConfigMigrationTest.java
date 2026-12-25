package dev.newyear.countdown.ai;

import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AiConfigMigrationTest {
    private static AiConfig migrated(String json) {
        AiConfig c = AiConfig.readConfig(new StringReader(json));
        c.migrate();
        return c;
    }

    @Test
    void untouchedLegacySpiritNameMovesToTheNewDefaultOnce() {
        AiConfig c = migrated("{\"configVersion\":2,\"spiritName\":\"새벽별\"}");
        assertEquals("첫눈", c.spiritName);
        assertEquals(5, c.configVersion);

        // 관리자가 예전 이름으로 되돌린 뒤에는 다시 옮기지 않는다
        c.spiritName = AiConfig.LEGACY_SPIRIT_NAME;
        c.migrate();
        assertEquals("새벽별", c.spiritName);
    }

    @Test
    void customSpiritNameIsKept() {
        AiConfig c = migrated("{\"configVersion\":2,\"spiritName\":\"루돌프\"}");
        assertEquals("루돌프", c.spiritName);
        assertEquals(5, c.configVersion);
    }

    @Test
    void wishPricesDoubleOnceWithTheChipEconomy() {
        AiConfig c = migrated("{\"configVersion\":3,\"wishChipsPerUsd\":1000,\"wishChipHold\":600,\"wishChipMinimum\":60,\"dailyBudgetUsd\":100.0}");
        assertEquals(2000, c.wishChipsPerUsd);
        assertEquals(1200, c.wishChipHold);
        assertEquals(120, c.wishChipMinimum);
        assertEquals(100.0, c.dailyBudgetUsd);

        // 새 설정에서 관리자가 일부러 1000 으로 낮춘 값은 다시 올리지 않는다
        c.wishChipsPerUsd = 1000;
        c.migrate();
        assertEquals(1000, c.wishChipsPerUsd);
    }

    @Test
    void customWishPricesAreKept() {
        AiConfig c = migrated("{\"configVersion\":3,\"wishChipsPerUsd\":700,\"wishChipHold\":900,\"wishChipMinimum\":10}");
        assertEquals(700, c.wishChipsPerUsd);
        assertEquals(900, c.wishChipHold);
        assertEquals(10, c.wishChipMinimum);
    }

    @Test
    void versionOneConfigStillGetsTheEarlierMigrations() {
        AiConfig c = migrated("{\"configVersion\":1,\"scriptMaxBlocks\":512,\"approvalBlockThreshold\":128,\"spiritName\":\"새벽별\"}");
        assertEquals(4096, c.scriptMaxBlocks);
        assertEquals(1024, c.approvalBlockThreshold);
        assertEquals("첫눈", c.spiritName);
    }

    @Test
    void currentVersionBlockLimitsAreNotRewritten() {
        AiConfig c = migrated("{\"configVersion\":2,\"scriptMaxBlocks\":512}");
        assertEquals(512, c.scriptMaxBlocks);
    }

    @Test
    void oldConfigFilesUseTheSharedPromptCache() {
        AiConfig c = migrated("{\"configVersion\":4,\"model\":\"gpt-6.3-astra\"}");
        assertEquals("shared", c.promptCacheMode);
        assertEquals("30m", c.promptCacheTtl);
        assertEquals("legacy", migrated("{\"configVersion\":4,\"promptCacheMode\":\"legacy\"}").promptCacheMode);
    }

    @Test
    void astraStopsBeingEveryonesDefaultOnce() {
        AiConfig c = migrated("{\"configVersion\":4,\"model\":\"gpt-6.3-astra\",\"reasoningEffort\":\"low\"}");
        assertEquals(WishModels.SOL, c.model);
        assertEquals("low", c.reasoningEffort);

        // 관리자가 일부러 되돌린 뒤에는 다시 바꾸지 않는다
        c.model = WishModels.ASTRA;
        c.migrate();
        assertEquals(WishModels.ASTRA, c.model);
        assertEquals("gpt-6.1-sol", migrated("{\"configVersion\":4,\"model\":\"gpt-6.1-sol\"}").model);
    }
}
