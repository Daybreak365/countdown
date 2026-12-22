package dev.newyear.countdown.jjan;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.entity.event.v1.effect.ServerMobEffectEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * 짠(술자리 건배): 테이블 6종의 블록·아이템, 좌석 엔티티, 소리, 패킷, 서버 이벤트 등록.
 * 웹 원작(jjan)의 규칙을 서버 권위로 옮긴 것으로, 인벤토리 아이템은 지급하지 않는다(잔·술은 테이블 위 연출).
 */
public final class Jjan {
    public static final List<Block> MASTERS = new ArrayList<>();
    public static final List<Block> PARTS = new ArrayList<>();
    public static final List<Item> ITEMS = new ArrayList<>();

    private static BlockBehaviour.Properties settings() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.WOOD)
                .strength(-1.0f, 3600000.0f)            // 크리에이티브 모드에서만 부술 수 있다 (서바이벌·폭발로는 안 부서짐)
                .sound(SoundType.WOOD)
                .noOcclusion()
                .noLootTable()
                .dynamicShape()
                .pushReaction(PushReaction.IMMOVEABLE);
    }

    static {
        for (JjanTables.Def def : JjanTables.ALL) {
            Block master = ModReg.block("jjan_table_" + def.id, p -> new JjanTableBlock(p, def), settings());
            Block part = ModReg.block("jjan_table_" + def.id + "_part", p -> new JjanPartBlock(p, def), settings());
            MASTERS.add(master);
            PARTS.add(part);
            ITEMS.add(ModReg.blockItem("jjan_table_" + def.id, p -> new JjanTableItem(master, p, def), new Item.Properties()));
        }
    }

    public static final BlockEntityType<JjanTableEntity> TABLE_BE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ModReg.id("jjan_table"), new BlockEntityType<>(JjanTableEntity::new, Set.copyOf(new HashSet<>(MASTERS))));

    public static final EntityType<JjanSeatEntity> SEAT = ModReg.entity("jjan_seat",
            EntityType.Builder.<JjanSeatEntity>of(JjanSeatEntity::new, MobCategory.MISC)
                    .sized(0.1f, 0.1f).noSummon()   // noSave 를 붙이면 바닐라 startRiding 이 거부한다 (canSerialize 검사). 남은 좌석은 tick 에서 스스로 정리한다
.passengerAttachments(0f).clientTrackingRange(8).updateInterval(20));

    public static final SoundEvent POUR = sound("jjan_pour");
    public static final SoundEvent FIZZ = sound("jjan_fizz");
    public static final SoundEvent GULP = sound("jjan_gulp");
    public static final SoundEvent HICCUP = sound("jjan_hiccup");
    private static final String[] MATERIALS = {"glass", "thick", "crystal", "metal", "ceramic", "wood"};
    private static final SoundEvent[] CLINKS = new SoundEvent[MATERIALS.length];

    static {
        for (int i = 0; i < MATERIALS.length; i++) CLINKS[i] = sound("jjan_clink_" + MATERIALS[i]);
    }

    /** 취기 단계 1..4 를 보여 주는 상태 효과 (newyearcountdown:jjan_good · jjan_tipsy · jjan_dizzy · jjan_drunk). [0] 말짱은 없다. */
    private static final int[] DRUNK_COLORS = {0, 0xF2A08E, 0xEC7C74, 0xDE5A54, 0xC8323A};
    private static final List<Holder<MobEffect>> DRUNK = new ArrayList<>();

    static {
        DRUNK.add(null);
        for (int s = 1; s < JjanRules.STAGE_KEYS.length; s++) {
            DRUNK.add(Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, ModReg.id("jjan_" + JjanRules.STAGE_KEYS[s]), new JjanDrunkEffect(DRUNK_COLORS[s])));
        }
    }

    private Jjan() {}

    private static SoundEvent sound(String name) {
        Identifier id = Identifier.fromNamespaceAndPath(NewYearCountdown.MOD_ID, name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    /** 잔 재질별 짠 소리 (모르는 재질은 유리). */
    public static SoundEvent clink(String material) {
        for (int i = 0; i < MATERIALS.length; i++) if (MATERIALS[i].equals(material)) return CLINKS[i];
        return CLINKS[0];
    }

    /** 취기 단계 stage(1..4)의 상태 효과. */
    public static Holder<MobEffect> drunkEffect(int stage) {
        return DRUNK.get(stage);
    }

    /** 이 효과가 취기 단계 효과면 그 단계(1..4), 아니면 0. */
    public static int drunkStage(Holder<MobEffect> effect) {
        for (int s = 1; s < DRUNK.size(); s++) if (DRUNK.get(s).value() == effect.value()) return s;
        return 0;
    }

    public static void init() {
        JjanCatalog.get();   // 잘못된 카탈로그는 시작할 때 바로 드러나게

        PayloadTypeRegistry.serverboundPlay().register(JjanPackets.ActionC2S.ID, JjanPackets.ActionC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(JjanPackets.OrderC2S.ID, JjanPackets.OrderC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(JjanPackets.PoseC2S.ID, JjanPackets.PoseC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(JjanPackets.ClinkC2S.ID, JjanPackets.ClinkC2S.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(JjanPackets.ClinkS2C.ID, JjanPackets.ClinkS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(JjanPackets.OpenS2C.ID, JjanPackets.OpenS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(JjanPackets.CloseS2C.ID, JjanPackets.CloseS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(JjanPackets.TableS2C.ID, JjanPackets.TableS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(JjanPackets.IntoxS2C.ID, JjanPackets.IntoxS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(JjanPackets.HappyS2C.ID, JjanPackets.HappyS2C.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(JjanPackets.ActionC2S.ID,
                (payload, context) -> JjanService.action(context.player(), payload.action(), payload.arg()));
        ServerPlayNetworking.registerGlobalReceiver(JjanPackets.PoseC2S.ID,
                (payload, context) -> JjanService.pose(context.player(), payload.x(), payload.y(), payload.z(), payload.held()));
        ServerPlayNetworking.registerGlobalReceiver(JjanPackets.ClinkC2S.ID,
                (payload, context) -> JjanService.clink(context.player(), payload.seat(), payload.strength(), payload.countable()));
        ServerPlayNetworking.registerGlobalReceiver(JjanPackets.OrderC2S.ID,
                (payload, context) -> JjanService.order(context.player(), payload.drink(), payload.variant(), payload.glass()));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            JjanService.join(handler.player);
            JjanHappyHour.join(handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> JjanService.disconnect(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(JjanService::tick);
        ServerTickEvents.END_SERVER_TICK.register(JjanHappyHour::tick);
        ServerLifecycleEvents.SERVER_STARTING.register(server -> JjanHappyHour.reset());
        ServerMobEffectEvents.AFTER_REMOVE.register((effect, entity, ctx) -> JjanService.effectRemoved(effect, entity));
        ServerLifecycleEvents.SERVER_STOPPING.register(JjanService::stopAll);
        JjanBlackout.init();
        JjanCommands.register();
    }
}
