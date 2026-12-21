package dev.newyear.countdown.fishing;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.fishing.FishRules.Rod;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * 겨울 낚시: 낚싯대 셋, 복셀 물고기, 살림망, 찌와 물고기 떼(엔티티), 어판장(블록)의 등록과 패킷.
 *
 * <p>흐름: 우클릭을 눌러 힘을 모았다 놓으면 찌가 날아간다(FloatEntity) → 물고기 그림자가 다가와 툭툭 건드리다 문다 → 채면 줄다리기(FishFight)
 * → 물고기가 물 밖으로 뛰어올라 살림망(없으면 가방)으로 들어온다 → 어판장에서 칩으로 바꾼다.
 */
public final class Fishing {
    /** 물고기 아이템 하나가 담는 값. */
    public static final DataComponentType<Catch> CATCH = component("catch",
            DataComponentType.<Catch>builder().persistent(Catch.CODEC).networkSynchronized(Catch.STREAM_CODEC).build());
    /** 살림망에 든 물고기들 (먼저 낚은 것부터). */
    public static final DataComponentType<List<Catch>> NET = component("keepnet",
            DataComponentType.<List<Catch>>builder().persistent(Catch.LIST_CODEC).networkSynchronized(Catch.LIST_STREAM_CODEC).build());

    public static final Item[] RODS = new Item[FishRules.RODS.length];

    static {
        for (Rod r : FishRules.RODS) {
            RODS[r.ordinal()] = ModReg.item(r.id, p -> new WinterRodItem(r, p), new Item.Properties().stacksTo(1)
                    .component(DataComponents.USE_EFFECTS, new UseEffects(true, false, 0.75f)));
        }
    }

    public static final Item FISH = ModReg.item("fish", FishItem::new, new Item.Properties().stacksTo(1));
    public static final Item KEEPNET = ModReg.item("keepnet", KeepnetItem::new, new Item.Properties().stacksTo(1));

    public static final EntityType<FloatEntity> FLOAT = ModReg.entity("fishing_float", EntityType.Builder.<FloatEntity>of(FloatEntity::new, MobCategory.MISC)
            .sized(0.2f, 0.2f).clientTrackingRange(6).updateInterval(1).noSave().noSummon().fireImmune());
    public static final EntityType<SchoolEntity> SCHOOL = ModReg.entity("fish_school", EntityType.Builder.<SchoolEntity>of(SchoolEntity::new, MobCategory.MISC)
            .sized(0.5f, 0.2f).clientTrackingRange(6).updateInterval(20).noSave().fireImmune());

    public static final FishMarketBlock MARKET = ModReg.block("fish_market", FishMarketBlock::new, market());
    public static final FishMarketPartBlock MARKET_PART = ModReg.block("fish_market_part", FishMarketPartBlock::new, market());
    public static final Item MARKET_ITEM = ModReg.blockItem("fish_market", p -> new FishMarketItem(MARKET, p), new Item.Properties().stacksTo(1));
    public static final BlockEntityType<FishMarketBlockEntity> MARKET_BE = ModReg.blockEntity("fish_market", FishMarketBlockEntity::new, MARKET);

    // 소리 (tools/sounds/fishing.py)
    public static final SoundEvent CAST = sound("fish_cast"), PLOP = sound("fish_plop"), NIBBLE = sound("fish_nibble"), BITE = sound("fish_bite"),
            HOOK = sound("fish_hook"), REEL = sound("fish_reel"), DRAG = sound("fish_drag"), CREAK = sound("fish_creak"), SNAP = sound("fish_snap"),
            SPLASH = sound("fish_splash"), FLOP = sound("fish_flop"), CATCH_COMMON = sound("fish_catch"), CATCH_FINE = sound("fish_catch_fine"),
            CATCH_LEGEND = sound("fish_catch_legend"), SELL = sound("fish_sell");

    private Fishing() {}

    private static BlockBehaviour.Properties market() {
        // 다른 놀이 기구와 같이 크리에이티브 모드에서만 부술 수 있다
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(-1.0f, 3600000.0f).sound(SoundType.WOOD)
                .noOcclusion().noLootTable().dynamicShape().pushReaction(PushReaction.IMMOVEABLE);
    }

    private static <T> DataComponentType<T> component(String name, DataComponentType<T> type) {
        return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, ModReg.id(name), type);
    }

    private static SoundEvent sound(String name) {
        return Registry.register(BuiltInRegistries.SOUND_EVENT, ModReg.id(name), SoundEvent.createVariableRangeEvent(ModReg.id(name)));
    }

    public static void init() {
        PayloadTypeRegistry.serverboundPlay().register(FishPackets.ChargeC2S.ID, FishPackets.ChargeC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(FishPackets.CastC2S.ID, FishPackets.CastC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(FishPackets.StrikeC2S.ID, FishPackets.StrikeC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(FishPackets.InputC2S.ID, FishPackets.InputC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(FishPackets.BookC2S.ID, FishPackets.BookC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(FishPackets.MarketC2S.ID, FishPackets.MarketC2S.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FishPackets.BiteS2C.ID, FishPackets.BiteS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FishPackets.LostS2C.ID, FishPackets.LostS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FishPackets.CaughtS2C.ID, FishPackets.CaughtS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FishPackets.BookS2C.ID, FishPackets.BookS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FishPackets.SoldS2C.ID, FishPackets.SoldS2C.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(FishPackets.ChargeC2S.ID, (payload, ctx) -> WinterRodItem.charge(ctx.player()));
        ServerPlayNetworking.registerGlobalReceiver(FishPackets.CastC2S.ID, (payload, ctx) -> WinterRodItem.cast(ctx.player(), payload.power()));
        ServerPlayNetworking.registerGlobalReceiver(FishPackets.StrikeC2S.ID, (payload, ctx) -> {
            FloatEntity f = FloatEntity.of(ctx.player());
            if (f != null) f.strike(payload.reaction());
        });
        ServerPlayNetworking.registerGlobalReceiver(FishPackets.InputC2S.ID, (payload, ctx) -> {
            FloatEntity f = FloatEntity.of(ctx.player());
            if (f != null && f.getId() == payload.floatId()) f.input(payload.input());
        });
        ServerPlayNetworking.registerGlobalReceiver(FishPackets.BookC2S.ID, (payload, ctx) -> FishMarket.openBook(ctx.player()));
        ServerPlayNetworking.registerGlobalReceiver(FishPackets.MarketC2S.ID, (payload, ctx) -> FishMarket.act(ctx.player(), payload));
        ServerTickEvents.END_SERVER_TICK.register(SchoolEntity::spawnNearAnglers);
    }
}
