package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * 카지노(온라인 도박장): 가상의 칩과 게임 테이블. 룰렛 테이블, 바닥에 세우는 돌림판(일반·복불복 셋), 눈사람 딜러의 블랙잭·포커·바카라 테이블, 주사위 파클·친치로 테이블, 슬롯머신,
 * 긁는 복권 판매대가 있다.
 * 칩은 아이템이지만 조합법이 없는 가상의 돈이다. 테이블의 칩 받침을 누르면 칩 교환소(ChipExchangeMenu)가 열려
 * 처음 한 번 무료 칩을 받거나 원목·철·금·다이아몬드·네더라이트를 칩으로 바꾼다.
 * 게임 진행·정산은 모두 서버(RouletteBlockEntity·WheelBlockEntity·BlackjackBlockEntity·PokerBlockEntity·FarkleBlockEntity·BaccaratBlockEntity·ChinchiroBlockEntity·SlotBlockEntity)가 확정하고, 클라이언트는 동기화된 상태로 휠·카드·칩을 그린다.
 */
public final class Casino {
    private static BlockBehaviour.Properties tableSettings() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLUE)
                .strength(-1.0f, 3600000.0f)            // 크리에이티브 모드에서만 부술 수 있다 (서바이벌·폭발로는 안 부서짐)
                .sound(SoundType.WOOD)
                .noOcclusion()
                .noLootTable()
                .dynamicShape()
                .pushReaction(PushReaction.IMMOVEABLE);
    }

    public static final Block ROULETTE = ModReg.block("roulette_table", RouletteBlock::new, tableSettings());
    public static final Block ROULETTE_PART = ModReg.block("roulette_table_part", RoulettePartBlock::new, tableSettings());
    public static final BlockEntityType<RouletteBlockEntity> ROULETTE_BE = ModReg.blockEntity("roulette_table", RouletteBlockEntity::new, ROULETTE);
    public static final Item ROULETTE_ITEM = ModReg.blockItem("roulette_table", p -> new RouletteTableItem(ROULETTE, p), new Item.Properties().stacksTo(1));

    /**
     * 일반 돌림판(휠의 칸을 눌러 그 배수에 거는 휠)과 복불복 돌림판 셋(위험 낮음·보통·높음, 휠 어디를 눌러도 걸리고 휠이 배수를 정한다).
     * 부속 블록·블록 엔티티는 같이 쓴다. 순서는 WheelGame 과 같다.
     */
    public static final Block WHEEL = ModReg.block("fortune_wheel", p -> new WheelBlock(WheelGame.FORTUNE, p), tableSettings().mapColor(MapColor.COLOR_RED));
    public static final Block LUCK_WHEEL_LOW = ModReg.block("luck_wheel_low", p -> new WheelBlock(WheelGame.LUCK_LOW, p), tableSettings().mapColor(MapColor.COLOR_BLUE));
    public static final Block LUCK_WHEEL_MID = ModReg.block("luck_wheel_mid", p -> new WheelBlock(WheelGame.LUCK_MID, p), tableSettings().mapColor(MapColor.COLOR_GREEN));
    public static final Block LUCK_WHEEL_HIGH = ModReg.block("luck_wheel_high", p -> new WheelBlock(WheelGame.LUCK_HIGH, p), tableSettings().mapColor(MapColor.CRIMSON_NYLIUM));
    public static final Block[] WHEELS = {WHEEL, LUCK_WHEEL_LOW, LUCK_WHEEL_MID, LUCK_WHEEL_HIGH};
    public static final Block WHEEL_PART = ModReg.block("fortune_wheel_part", WheelPartBlock::new, tableSettings().mapColor(MapColor.COLOR_RED));
    public static final BlockEntityType<WheelBlockEntity> WHEEL_BE = ModReg.blockEntity("fortune_wheel", WheelBlockEntity::new, WHEELS);
    public static final Item WHEEL_ITEM = ModReg.blockItem("fortune_wheel", p -> new WheelItem(WHEEL, p), new Item.Properties().stacksTo(1));
    public static final Item LUCK_WHEEL_LOW_ITEM = ModReg.blockItem("luck_wheel_low", p -> new WheelItem(LUCK_WHEEL_LOW, p), new Item.Properties().stacksTo(1));
    public static final Item LUCK_WHEEL_MID_ITEM = ModReg.blockItem("luck_wheel_mid", p -> new WheelItem(LUCK_WHEEL_MID, p), new Item.Properties().stacksTo(1));
    public static final Item LUCK_WHEEL_HIGH_ITEM = ModReg.blockItem("luck_wheel_high", p -> new WheelItem(LUCK_WHEEL_HIGH, p), new Item.Properties().stacksTo(1));
    public static final Item[] WHEEL_ITEMS = {WHEEL_ITEM, LUCK_WHEEL_LOW_ITEM, LUCK_WHEEL_MID_ITEM, LUCK_WHEEL_HIGH_ITEM};

    /** 블랙잭 테이블 (5 자리, 눈사람 딜러). 규칙은 테이블마다 관리자가 규칙 화면에서 정한다. */
    public static final Block BLACKJACK = ModReg.block("blackjack_table", BlackjackBlock::new, tableSettings().mapColor(MapColor.COLOR_GREEN));
    public static final Block BLACKJACK_PART = ModReg.block("blackjack_table_part", BlackjackPartBlock::new, tableSettings().mapColor(MapColor.COLOR_GREEN));
    public static final BlockEntityType<BlackjackBlockEntity> BLACKJACK_BE = ModReg.blockEntity("blackjack_table", BlackjackBlockEntity::new, BLACKJACK);
    public static final Item BLACKJACK_ITEM = ModReg.blockItem("blackjack_table", p -> new BlackjackTableItem(BLACKJACK, p), new Item.Properties().stacksTo(1));

    /** 포커 테이블 (6 자리, 눈사람 딜러): 둘 이상이면 텍사스 홀덤, 혼자면 딜러와 카지노 홀덤. 규칙은 관리자가 규칙판에서 정한다. */
    public static final Block POKER = ModReg.block("poker_table", PokerBlock::new, tableSettings().mapColor(MapColor.COLOR_CYAN));
    public static final Block POKER_PART = ModReg.block("poker_table_part", PokerPartBlock::new, tableSettings().mapColor(MapColor.COLOR_CYAN));
    public static final BlockEntityType<PokerBlockEntity> POKER_BE = ModReg.blockEntity("poker_table", PokerBlockEntity::new, POKER);
    public static final Item POKER_ITEM = ModReg.blockItem("poker_table", p -> new PokerTableItem(POKER, p), new Item.Properties().stacksTo(1));

    /** 파클 테이블 (둥근 4 자리, 눈사람 상대): 주사위 여섯을 굴려 목표 점수를 먼저 넘기는 내기. 혼자면 눈사람과 겨룬다. */
    public static final Block FARKLE = ModReg.block("farkle_table", FarkleBlock::new, tableSettings().mapColor(MapColor.COLOR_PURPLE));
    public static final Block FARKLE_PART = ModReg.block("farkle_table_part", FarklePartBlock::new, tableSettings().mapColor(MapColor.COLOR_PURPLE));
    public static final BlockEntityType<FarkleBlockEntity> FARKLE_BE = ModReg.blockEntity("farkle_table", FarkleBlockEntity::new, FARKLE);
    public static final Item FARKLE_ITEM = ModReg.blockItem("farkle_table", p -> new FarkleTableItem(FARKLE, p), new Item.Properties().stacksTo(1));

    /** 바카라 테이블 (자리 없이 모두가 같은 칸에 건다, 눈사람 딜러). */
    public static final TableKind<BaccaratBlockEntity> BACCARAT = new TableKind<>("baccarat_table", BaccaratTable.SHAPE, BaccaratBlockEntity.class, BaccaratBlockEntity::new,
            () -> tableSettings().mapColor(MapColor.COLOR_LIGHT_BLUE));

    /** 다이사이 테이블 (자리 없이 모두가 같은 칸에 건다): 눈사람이 통을 흔들어 연 주사위 셋을 맞힌다. */
    public static final TableKind<SicboBlockEntity> SICBO = new TableKind<>("sicbo_table", SicboTable.SHAPE, SicboBlockEntity.class, SicboBlockEntity::new,
            () -> tableSettings().mapColor(MapColor.TERRACOTTA_MAGENTA));

    /** 크랩스 테이블 (자리 없이 모두가 같은 칸에 건다): 한 사람이 벽에 튕겨 던진 주사위 둘에 모두가 건다. */
    public static final TableKind<CrapsBlockEntity> CRAPS = new TableKind<>("craps_table", CrapsTable.SHAPE, CrapsBlockEntity.class, CrapsBlockEntity::new,
            () -> tableSettings().mapColor(MapColor.COLOR_BLUE));

    /** 친치로 테이블 (둥근 6 자리): 주사위 셋을 사발에 던져 부모(눈사람이나 사람)와 겨룬다. */
    public static final TableKind<ChinchiroBlockEntity> CHINCHIRO = new TableKind<>("chinchiro_table", ChinchiroTable.SHAPE, ChinchiroBlockEntity.class, ChinchiroBlockEntity::new,
            () -> tableSettings().mapColor(MapColor.TERRACOTTA_GREEN));

    /** 불꽃 크래시 (3×3, 높이 4): 유리 돔 속에서 오르는 작은 불꽃이 터지기 전에 내리는 내기. 자리 없이 둘러서서 함께 건다. */
    public static final TableKind<CrashBlockEntity> CRASH = new TableKind<>("crash_dome", CrashTable.SHAPE, CrashBlockEntity.class, CrashBlockEntity::new,
            () -> tableSettings().mapColor(MapColor.COLOR_RED));

    /** 섯다 (둥근 테이블, 자리 여섯과 눈사람): 화투 두 장으로 겨루고, 혼자면 눈사람이 상대한다. */
    public static final TableKind<SeotdaBlockEntity> SEOTDA = new TableKind<>("seotda_table", SeotdaTable.SHAPE, SeotdaBlockEntity.class, SeotdaBlockEntity::new,
            () -> tableSettings().mapColor(MapColor.COLOR_GREEN));

    /** 핀볼 (1칸 폭·깊이 2·높이 3): 당긴 세기로 공을 쏘고, 맞힌 것마다 배수가 쌓인다. 플리퍼는 기계가 친다. */
    public static final TableKind<PinballBlockEntity> PINBALL = new TableKind<>("pinball_machine", PinballTable.SHAPE, PinballBlockEntity.class, PinballBlockEntity::new,
            () -> tableSettings().mapColor(MapColor.COLOR_BLUE));

    /** 포켓볼 (3×2 칸): 8볼. 둘이면 판돈을 걸고 겨루고, 혼자면 눈사람이 칩 없이 상대한다. */
    public static final TableKind<PoolBlockEntity> POOL = new TableKind<>("pool_table", PoolTable.SHAPE, PoolBlockEntity.class, PoolBlockEntity::new,
            () -> tableSettings().mapColor(MapColor.COLOR_LIGHT_BLUE));

    /** 다트 (1칸, 높이 3): 네 명까지 카운트업이나 301. 혼자면 칩 없이 기록에 도전한다. */
    public static final TableKind<DartsBlockEntity> DARTS = new TableKind<>("dart_machine", DartsTable.SHAPE, DartsBlockEntity.class, DartsBlockEntity::new,
            () -> tableSettings().mapColor(MapColor.COLOR_RED));

    /** 볼링 (3×13 칸, 높이 3): 핀 열 개를 강체로 푸는 레인. 네 명까지 5프레임이나 10프레임. 혼자면 칩 없이 기록에 도전한다. */
    public static final TableKind<BowlBlockEntity> BOWL = new TableKind<>("bowling_lane", BowlTable.SHAPE, BowlBlockEntity.class, BowlBlockEntity::new,
            () -> tableSettings().mapColor(MapColor.COLOR_ORANGE));

    /** 슬롯머신 (1칸 폭·높이 3): 릴 셋·당첨 줄 다섯, 서버 전체가 함께 쌓는 잭팟. 한 번에 한 사람이 돌린다. */
    public static final Block SLOT = ModReg.block("slot_machine", SlotBlock::new, tableSettings().mapColor(MapColor.COLOR_RED));
    public static final Block SLOT_PART = ModReg.block("slot_machine_part", SlotPartBlock::new, tableSettings().mapColor(MapColor.COLOR_RED));
    public static final BlockEntityType<SlotBlockEntity> SLOT_BE = ModReg.blockEntity("slot_machine", SlotBlockEntity::new, SLOT);
    public static final Item SLOT_ITEM = ModReg.blockItem("slot_machine", p -> new SlotMachineItem(SLOT, p), new Item.Properties().stacksTo(1));

    /** 복권 판매대 (2×2, 높이 3, 눈사람 점원): 긁는 복권 세 가지를 회차로 팔고, 당첨금을 준다. */
    public static final Block LOTTERY = ModReg.block("lottery_booth", LotteryBlock::new, tableSettings().mapColor(MapColor.COLOR_RED));
    public static final Block LOTTERY_PART = ModReg.block("lottery_booth_part", LotteryPartBlock::new, tableSettings().mapColor(MapColor.COLOR_RED));
    public static final BlockEntityType<LotteryBlockEntity> LOTTERY_BE = ModReg.blockEntity("lottery_booth", LotteryBlockEntity::new, LOTTERY);
    public static final Item LOTTERY_ITEM = ModReg.blockItem("lottery_booth", p -> new LotteryBoothItem(LOTTERY, p), new Item.Properties().stacksTo(1));
    /** 긁는 복권 (종류 순서는 LotteryRules: 눈꽃 맞추기 · 붉은 양 · 제야의 종 빙고). 한 장마다 번호가 달라 쌓이지 않는다. */
    public static final Item[] LOTTERY_TICKETS = new Item[LotteryRules.TYPES];

    static {
        Rarity[] r = {Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE};
        for (int t = 0; t < LotteryRules.TYPES; t++) {
            int type = t;
            LOTTERY_TICKETS[t] = ModReg.item("lottery_" + LotteryRules.IDS[t], p -> new LotteryTicketItem(p, type), new Item.Properties().stacksTo(1).rarity(r[t]));
        }
    }

    private static final Item[] CHIPS = new Item[CasinoChips.TIERS];

    static {
        Rarity[] rarity = {Rarity.COMMON, Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE, Rarity.EPIC, Rarity.EPIC};
        for (int t = 0; t < CasinoChips.TIERS; t++) {
            int tier = t;
            CHIPS[t] = ModReg.item("chip_" + CasinoChips.IDS[t], p -> new ChipItem(p, tier), new Item.Properties().stacksTo(64).rarity(rarity[t]));
        }
    }

    public static final MenuType<ChipExchangeMenu> EXCHANGE_MENU = Registry.register(BuiltInRegistries.MENU, ModReg.id("chip_exchange"),
            new MenuType<>(ChipExchangeMenu::new, FeatureFlags.VANILLA_SET));
    public static final MenuType<BlackjackRulesMenu> BLACKJACK_MENU = Registry.register(BuiltInRegistries.MENU, ModReg.id("blackjack_rules"),
            new MenuType<>(BlackjackRulesMenu::new, FeatureFlags.VANILLA_SET));
    public static final MenuType<PokerRulesMenu> POKER_MENU = Registry.register(BuiltInRegistries.MENU, ModReg.id("poker_rules"),
            new MenuType<>(PokerRulesMenu::new, FeatureFlags.VANILLA_SET));

    public static final SoundEvent CHIP = sound("casino_chip");
    public static final SoundEvent SPIN = sound("roulette_spin");
    public static final SoundEvent WIN = sound("casino_win");
    /** 순위 전광판: 1위가 바뀌었을 때의 짧은 팡파르 (클라이언트가 튼다). */
    public static final SoundEvent RANK_FIRST = sound("leaderboard_first");
    /** 돌림판 바늘이 못에 걸리는 딸깍 (클라이언트가 못이 지날 때마다 튼다). */
    public static final SoundEvent WHEEL_TICK = sound("fortune_wheel_tick");
    /** 돌림판 레버를 당기는 소리 (톱니 드르륵 + 덜컥 + 용수철). */
    public static final SoundEvent WHEEL_LEVER = sound("wheel_lever");
    /** 블랙잭: 슈에서 카드를 뽑아 펠트에 미끄러뜨리는 소리, 카드를 뒤집는 소리, 카드를 섞는 소리. */
    public static final SoundEvent CARD_DEAL = sound("card_deal");
    public static final SoundEvent CARD_FLIP = sound("card_flip");
    public static final SoundEvent CARD_SHUFFLE = sound("card_shuffle");
    /** 파클: 컵을 흔들어 던지는 소리 (주사위 넷 이상 / 셋 이하), 주사위 하나를 옮겨 놓는 소리, 파클(꽝), 핫 다이스. */
    public static final SoundEvent DICE_ROLL = sound("dice_roll");
    public static final SoundEvent DICE_ROLL_FEW = sound("dice_roll_few");
    public static final SoundEvent DICE_SET = sound("dice_set");
    public static final SoundEvent DICE_FARKLE = sound("dice_farkle");
    public static final SoundEvent DICE_HOT = sound("dice_hot");
    /** 다이사이: 옻칠한 통을 흔드는 소리 (SHAKE_TICKS 동안), 뚜껑을 드는 소리. */
    public static final SoundEvent SICBO_SHAKE = sound("sicbo_shake");
    public static final SoundEvent SICBO_LID = sound("sicbo_lid");
    /** 크랩스: 던진 주사위 둘이 펠트에 튀고 벽을 때리고 되돌아와 멈추는 소리 (ROLL_TICKS 동안). */
    public static final SoundEvent CRAPS_ROLL = sound("craps_roll");
    /** 친치로: 손안에서 주사위를 흔드는 소리, 사발에 던져 도는 소리 (친치로링), 한 개가 사발 밖으로 튀어나가는 소리. */
    public static final SoundEvent CHINCHIRO_SHAKE = sound("chinchiro_shake");
    public static final SoundEvent CHINCHIRO_ROLL = sound("chinchiro_roll");
    public static final SoundEvent CHINCHIRO_OUT = sound("chinchiro_out");
    /** 불꽃 크래시: 불꽃이 오르는 동안 이어지는 소리 (클라이언트가 틀고 배수만큼 높인다). */
    public static final SoundEvent CRASH_RISE = sound("crash_rise");
    public static final SoundEvent PINBALL_LAUNCH = sound("pinball_launch"), PINBALL_BUMPER = sound("pinball_bumper"), PINBALL_FLIP = sound("pinball_flip"),
            PINBALL_LANE = sound("pinball_lane"), PINBALL_BONUS = sound("pinball_bonus"), PINBALL_DRAIN = sound("pinball_drain");
    /** 포켓볼: 큐로 치는 소리, 공끼리, 쿠션, 구멍에 떨어지는 소리 (클라이언트가 부딪친 세기로 튼다). */
    public static final SoundEvent POOL_CUE = sound("pool_cue"), POOL_BALL = sound("pool_ball"), POOL_RAIL = sound("pool_rail"), POOL_POCKET = sound("pool_pocket");
    /** 다트: 던지는 바람, 판에 꽂힘, 벽에 맞음, 트리플, 불. */
    public static final SoundEvent DART_THROW = sound("dart_throw"), DART_HIT = sound("dart_hit"), DART_MISS = sound("dart_miss"), DART_TRIPLE = sound("dart_triple"), DART_BULL = sound("dart_bull");
    /** 볼링: 공이 레인에 닿음, 구르는 소리, 핀(클라이언트가 부딪친 세기로 튼다), 거터, 피트, 핀 세우는 기계, 스트라이크, 스페어. */
    public static final SoundEvent BOWL_DROP = sound("bowl_drop"), BOWL_ROLL = sound("bowl_roll"), BOWL_PIN = sound("bowl_pin"), BOWL_CRASH = sound("bowl_crash"), BOWL_GUTTER = sound("bowl_gutter"),
            BOWL_PIT = sound("bowl_pit"), BOWL_MACHINE = sound("bowl_machine"), BOWL_STRIKE = sound("bowl_strike"), BOWL_SPARE = sound("bowl_spare");
    /** 슬롯머신: 릴 셋이 도는 소리 (멈출 때마다 한 릴씩 끊긴다), 릴 하나가 멈추는 철컥. */
    public static final SoundEvent SLOT_SPIN = sound("slot_spin");
    public static final SoundEvent SLOT_STOP = sound("slot_stop");
    /** 복권: 은박 긁는 사각사각 (짧은 낱소리, 긁는 빠르기로 높이를 바꿔 이어 튼다), 칸이 드러나는 딸랑, 하나만 더! 두근, 당첨 작은·큰 팡파르,
     *  계산대 탁상 종, 복권을 뜯어 건네는 소리, 빙고 도장. */
    public static final SoundEvent LOTTERY_SCRATCH = sound("lottery_scratch");
    public static final SoundEvent LOTTERY_REVEAL = sound("lottery_reveal");
    public static final SoundEvent LOTTERY_HEART = sound("lottery_heart");
    public static final SoundEvent LOTTERY_WIN = sound("lottery_win");
    public static final SoundEvent LOTTERY_BIG = sound("lottery_big");
    public static final SoundEvent LOTTERY_BELL = sound("lottery_bell");
    public static final SoundEvent LOTTERY_TEAR = sound("lottery_tear");
    public static final SoundEvent LOTTERY_STAMP = sound("lottery_stamp");

    private Casino() {}

    private static SoundEvent sound(String name) {
        Identifier id = Identifier.fromNamespaceAndPath(NewYearCountdown.MOD_ID, name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    public static Item chip(int tier) {
        return CHIPS[tier];
    }

    public static Component chipName(int tier) {
        return CHIPS[tier].getName(new ItemStack(CHIPS[tier]));
    }

    /** 이 아이템이 칩이면 그 단계, 아니면 -1. */
    public static int tierOf(ItemStack stack) {
        return stack.getItem() instanceof ChipItem c ? c.tier : -1;
    }

    public static void init() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            CasinoBank.deliverPending(handler.player);
            CasinoRescue.joined(server, handler.player.getUUID());
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old, p, alive) -> CasinoBank.deliverPending(p));
        CasinoRescue.init();
        CrashBlockEntity.init();
        ChipGuide.init();
        ChipPouch.init();
        CasinoCommands.register();
        PokerPackets.register();
        PinballPackets.register();
        SeotdaPackets.register();
        PoolPackets.register();
        BowlPackets.register();
        Lottery.init();
    }
}
