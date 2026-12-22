package dev.newyear.countdown.ai.script;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.ai.script.api.McUtil;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * 소원이 놓은 값나가는 블록(광물 블록·광석·원목)과 소원이 파서 드러난 광석의 자리 (차원마다 하나, 저장된다).
 * 짓는 데는 마음껏 쓰되, 캐도 칩으로 바꿀 재료가 나오지 않는다. 원목은 판자로 떨어진다.
 */
public final class WishBlocks extends SavedData {
    private static final SavedDataType<WishBlocks> TYPE = new SavedDataType<>(ModReg.id("wish_blocks"), WishBlocks::new,
            CompoundTag.CODEC.xmap(WishBlocks::fromNbt, WishBlocks::toNbt), null);
    private static final int VEIN = 64;

    /** 표시된 칸이 하나라도 있는 서버인지 (없으면 블록이 바뀔 때마다 찾아보지 않는다). */
    private static boolean any;
    /** 스크립트의 폭발이 도는 동안. */
    private static boolean blasting;
    private static final Map<UUID, Long> TOLD = new HashMap<>();

    private final LongOpenHashSet at = new LongOpenHashSet();
    /** 이번 틱에 부서진 칸: 게임은 블록을 치운 다음에 떨어질 물건을 정한다. */
    private final LongOpenHashSet broken = new LongOpenHashSet();
    private long brokenAt;

    static WishBlocks fromNbt(CompoundTag t) {
        WishBlocks b = new WishBlocks();
        for (long p : t.getLongArray("at").orElse(new long[0])) b.at.add(p);
        return b;
    }

    CompoundTag toNbt() {
        CompoundTag t = new CompoundTag();
        t.putLongArray("at", at.toLongArray());
        return t;
    }

    private static WishBlocks of(ServerLevel l) {
        return l.getDataStorage().computeIfAbsent(TYPE);
    }

    /** 서버가 켜질 때: 저장된 표시를 읽는다. */
    public static void start(MinecraftServer server) {
        any = false;
        blasting = false;
        TOLD.clear();
        for (ServerLevel l : server.getAllLevels()) any |= !of(l).at.isEmpty();
    }

    public static void mark(ServerLevel l, BlockPos p) {
        WishBlocks b = of(l);
        if (b.at.add(p.asLong())) b.setDirty();
        any = true;
    }

    public static boolean marked(Level level, BlockPos p) {
        if (!any || !(level instanceof ServerLevel l)) return false;
        WishBlocks b = of(l);
        return b.at.contains(p.asLong()) || b.brokenAt == l.getGameTime() && b.broken.contains(p.asLong());
    }

    /** 칸이 바뀐 뒤 (모든 setBlock). 값나가는 블록이 사라졌으면 표시를 지운다. */
    public static void changed(Level level, BlockPos p, BlockState now) {
        if (!any || !(level instanceof ServerLevel l)) return;
        WishBlocks b = of(l);
        long key = p.asLong();
        if (b.at.contains(key)) {
            if (WishValue.valued(now)) return;      // 껍질을 벗긴 원목
            b.at.remove(key);
            b.setDirty();
            if (b.brokenAt != l.getGameTime()) { b.broken.clear(); b.brokenAt = l.getGameTime(); }
            b.broken.add(key);
        } else if (!b.broken.isEmpty() && WishValue.valued(now)) {
            b.broken.remove(key);                   // 같은 틱에 다른 것이 새로 놓였다
        }
    }

    /** 스크립트가 칸을 바꿨다. */
    static void placed(ServerLevel l, BlockPos p, BlockState before, BlockState now) {
        if (WishValue.valued(now)) mark(l, p);
        if (before.canOcclude() && !now.canOcclude()) expose(l, p);
    }

    /** 소원이 파낸 자리에 드러난 광맥. */
    static void expose(ServerLevel l, BlockPos p) {
        for (Direction d : Direction.values()) {
            BlockPos n = p.relative(d);
            if (!l.isLoaded(n) || !WishValue.ore(l.getBlockState(n)) || marked(l, n)) continue;
            ArrayDeque<BlockPos> todo = new ArrayDeque<>(List.of(n));
            mark(l, n);
            for (int k = 0; k < VEIN && !todo.isEmpty(); k++) {
                BlockPos c = todo.poll();
                for (BlockPos q : BlockPos.betweenClosed(c.offset(-1, -1, -1), c.offset(1, 1, 1))) {
                    if (!l.isLoaded(q) || !WishValue.ore(l.getBlockState(q)) || marked(l, q)) continue;
                    mark(l, q);
                    todo.add(q.immutable());
                }
            }
        }
    }

    static void blasting(boolean on) {
        blasting = on;
    }

    /** 스크립트에게 보이는 블록: 아직 묻혀 있는 광석은 둘레의 돌로 보인다 (광석 찾는 소원 막기). */
    public static String seen(Level l, BlockPos p, BlockState s) {
        String id = McUtil.blockId(s);
        if (!WishValue.ore(id)) return id;
        for (Direction d : Direction.values()) {
            BlockPos n = p.relative(d);
            if (l.isLoaded(n) && !l.getBlockState(n).canOcclude()) return id;
        }
        return WishValue.disguise(id);
    }

    /** 블록에서 떨어질 물건을 거른다. */
    public static List<ItemStack> drops(BlockState state, LootParams.Builder params, List<ItemStack> drops) {
        if (!any && !blasting || drops.isEmpty()) return drops;
        var origin = params.getOptionalParameter(LootContextParams.ORIGIN);
        if (origin == null) return drops;
        ServerLevel l = params.getLevel();
        if (!(blasting && WishValue.ore(state)) && !marked(l, BlockPos.containing(origin))) return drops;
        List<ItemStack> out = new ArrayList<>();
        boolean cut = false;
        for (ItemStack s : drops) {
            if (WishValue.of(s) <= 0) { out.add(s); continue; }
            cut = true;
            ItemStack planks = planks(s);
            if (!planks.isEmpty()) out.add(planks);
        }
        if (cut && params.getOptionalParameter(LootContextParams.THIS_ENTITY) instanceof ServerPlayer p) tell(p);
        return out;
    }

    /** 원목 → 같은 나무의 판자 네 장씩. */
    private static ItemStack planks(ItemStack log) {
        Identifier id = BuiltInRegistries.ITEM.getKey(log.getItem());
        String path = id.getPath().replaceFirst("^stripped_", "");
        String wood = path.replaceFirst("_(log|wood|stem|hyphae)$", "");
        if (wood.equals(path)) return ItemStack.EMPTY;
        return BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath(id.getNamespace(), wood + "_planks"))
                .map(i -> new ItemStack(i, Math.min(64, log.getCount() * 4))).orElse(ItemStack.EMPTY);
    }

    /** 왜 안 나오는지 가끔 알려 준다. */
    private static void tell(ServerPlayer p) {
        long now = System.currentTimeMillis();
        Long last = TOLD.get(p.getUUID());
        if (last != null && now - last < 300_000) return;
        TOLD.put(p.getUUID(), now);
        p.sendSystemMessage(Component.translatable("wish.newyearcountdown.no_material").withStyle(ChatFormatting.GRAY));
    }
}
