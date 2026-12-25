package dev.newyear.countdown.decor;

import net.minecraft.world.item.BlockItem;
import net.minecraft.server.level.ServerLevel;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.CasinoData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * 건축·인테리어 꾸미기 블록 모음. 블록 목록·속성·모양은 decor_blocks.json 한 곳에 있고 여기서는 읽어서 등록만 한다.
 * 카지노 게임의 규칙·칩은 건드리지 않는다: 캐셔는 기존 칩 교환소를 열고, 잭팟 전광판은 기존 잭팟 값을 읽기만 한다.
 */
public final class Decor {
    private Decor() {}

    private static final Map<String, DecorBlock> BLOCKS = new LinkedHashMap<>();

    static {
        for (DecorDef d : DecorDef.load()) register(d);
    }

    public static final BlockEntityType<DecorEntity> DECOR_BE = ModReg.blockEntity("decor", DecorEntity::new, of("sign"));
    public static final BlockEntityType<DecorLinkEntity> LINK_BE = ModReg.blockEntity("decor_link", DecorLinkEntity::new, of("link"));
    public static final BlockEntityType<DecorStorageEntity> STORAGE_BE = ModReg.blockEntity("decor_storage", DecorStorageEntity::new, of("storage"));
    public static final EntityType<DecorSeat> SEAT = ModReg.entity("decor_seat",
            EntityType.Builder.<DecorSeat>of(DecorSeat::new, MobCategory.MISC).sized(0.1f, 0.1f).noSummon());

    /** 신문지 자리에 앉으면 흐르는 노래 (클라이언트가 튼다). */
    public static final net.minecraft.sounds.SoundEvent NEWSPAPER_SONG = net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT,
            ModReg.id("newspaper_seat"), net.minecraft.sounds.SoundEvent.createVariableRangeEvent(ModReg.id("newspaper_seat")));

    public static final DecorTool TOOL = ModReg.item("decor_tool", DecorTool::new, new Item.Properties().stacksTo(1));
    public static final DecorLinkItem STRING_LIGHTS = ModReg.item("string_lights", p -> new DecorLinkItem("light_hook", "lights", p), new Item.Properties().stacksTo(1));
    public static final DecorLinkItem GARLAND = ModReg.item("pine_garland_line", p -> new DecorLinkItem("light_hook", "garland", p), new Item.Properties().stacksTo(1));
    public static final DecorLinkItem ROPE = ModReg.item("velvet_rope", p -> new DecorLinkItem("rope_stanchion", "", p), new Item.Properties().stacksTo(1));

    private static void register(DecorDef d) {
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of()
                .mapColor(map(d.map))
                .strength(-1.0f, 3600000.0f)          // 이 모드의 다른 설치물과 같다: 크리에이티브에서만 부술 수 있다
                .sound(sound(d.sound))
                .noLootTable()
                .pushReaction(PushReaction.IMMOVEABLE)
                .lightLevel(s -> DecorBlock.light(d, s));
        if (!d.full) p.noOcclusion().isViewBlocking((s, w, pos, box) -> false).isSuffocating((s, w, pos) -> false).isRedstoneConductor((s, w, pos) -> false);
        if (d.kind.equals("carpet") && !d.full) p.replaceable();   // 테이블이 밀어내고 놓일 수 있게 (다른 블록은 DecorBlock.canBeReplaced 가 막는다)
        DecorBlock.building = d;
        DecorBlock b = ModReg.block(d.id, q -> switch (d.kind) {
            case "carpet" -> d.props.containsKey("size") ? new CarpetMedallionBlock(q) : new CarpetBlock(q);
            case "ornament" -> new OrnamentBlock(q);
            case "railing" -> new RailingBlock(q);
            case "sign", "link", "storage" -> new DecorEntityBlock(q);
            default -> new DecorBlock(q);
        }, p);
        DecorBlock.building = null;
        BLOCKS.put(d.id, b);
        ModReg.blockItem(d.id, q -> new DecorItem(b, q), new Item.Properties());
    }

    private static Block[] of(String kind) {
        return BLOCKS.values().stream().filter(b -> b.def.kind.equals(kind)).toArray(Block[]::new);
    }

    public static DecorBlock block(String id) {
        return BLOCKS.get(id);
    }

    public static Map<String, DecorBlock> blocks() {
        return BLOCKS;
    }

    private static SoundType sound(String s) {
        return switch (s) {
            case "metal" -> SoundType.METAL;
            case "glass" -> SoundType.GLASS;
            case "wool" -> SoundType.WOOL;
            case "stone" -> SoundType.STONE;
            case "chain" -> SoundType.CHAIN;
            case "lantern" -> SoundType.LANTERN;
            case "leaves" -> SoundType.CHERRY_LEAVES;
            case "snow" -> SoundType.SNOW;
            default -> SoundType.WOOD;
        };
    }

    private static MapColor map(String s) {
        return switch (s) {
            case "red" -> MapColor.COLOR_RED;
            case "gold" -> MapColor.GOLD;
            case "black" -> MapColor.COLOR_BLACK;
            case "white" -> MapColor.QUARTZ;
            case "green" -> MapColor.PLANT;
            case "metal" -> MapColor.METAL;
            case "none" -> MapColor.NONE;
            case "snow" -> MapColor.SNOW;
            case "stone" -> MapColor.STONE;
            default -> MapColor.WOOD;
        };
    }

    /** 크리에이티브 탭 한 갈래에 넣을 물건들. */
    public static void fill(String tab, CreativeModeTab.Output out) {
        out.accept(TOOL);
        if (tab.equals("decor_lights")) {
            out.accept(STRING_LIGHTS);
        } else if (tab.equals("decor_christmas")) {
            out.accept(GARLAND);
            out.accept(STRING_LIGHTS);
        } else if (tab.equals("decor_casino")) {
            out.accept(ROPE);
        }
        for (DecorBlock b : BLOCKS.values()) if (b.def.tab.equals(tab)) for (ItemStack s : stacks(b)) out.accept(s);
    }

    public static List<ItemStack> stacks(DecorBlock b) {
        List<ItemStack> l = new ArrayList<>();
        if (b.def.items.isEmpty()) l.add(new ItemStack(b));
        for (Map<String, String> v : b.def.items) {
            BlockState s = b.defaultBlockState();
            for (Map.Entry<String, String> e : v.entrySet()) s = DecorBlock.with(s, e.getKey(), e.getValue());
            l.add(DecorItem.stack(b, s));
        }
        if (b.def.id.equals("chandelier")) for (int size : new int[]{11, 13, 15}) {      // 대형은 놓기 전에 범위를 볼 수 있게 따로 꺼낸다
            net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
            t.putString("Design", "grand");
            t.putInt("Size", size);
            l.add(DecorItem.with(b, t));
        }
        return l;
    }

    // ------------------------------------------------------------------ 잭팟 전광판

    private static DecorPackets.JackpotS2C sent;

    private static DecorPackets.JackpotS2C jackpot(MinecraftServer server) {
        CasinoData d = CasinoData.get(server);
        return new DecorPackets.JackpotS2C(d.slotJackpotCents / 100, d.jackpotWinner, d.jackpotAmount, d.jackpotTime);
    }

    public static void init() {
        DecorPackets.register();
        DecorLights.init();
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (ServerPlayNetworking.canSend(handler.player, DecorPackets.JackpotS2C.ID)) ServerPlayNetworking.send(handler.player, jackpot(server));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> RankBoards.forget(handler.player.getUUID()));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 == 0) {
                DecorPackets.JackpotS2C now = jackpot(server);
                if (!now.equals(sent)) {
                    sent = now;
                    for (ServerPlayer p : server.getPlayerList().getPlayers()) if (ServerPlayNetworking.canSend(p, DecorPackets.JackpotS2C.ID)) ServerPlayNetworking.send(p, now);
                }
                RankBoards.tick(server);
            }
            if (server.getTickCount() % 100 == 0) DecorLinks.tick();
            if (server.getTickCount() % 20 == 0) DecorFill.tick();
            CarpetBlock.settle();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            sent = null;
            DecorLinks.clear();
            DecorFill.clear();
            RankBoards.clear();
            CarpetBlock.forget();
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world instanceof ServerLevel w && player.getItemInHand(hand).getItem() instanceof BlockItem i && DecorBlock.isTable(i.getBlock())) CarpetBlock.watch(w, hit.getBlockPos());
            return InteractionResult.PASS;
        });
        // 도구를 든 좌클릭 = 붙여넣기 (블록은 부서지지 않는다)
        AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) -> {
            if (hand != InteractionHand.MAIN_HAND || !(player.getMainHandItem().getItem() instanceof DecorTool) || !(world.getBlockState(pos).getBlock() instanceof DecorBlock)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p) DecorTool.paste(p, p.getMainHandItem(), pos);
            return InteractionResult.SUCCESS;
        });
    }
}
