package dev.newyear.countdown.protect;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.decor.DecorBlock;
import dev.newyear.countdown.decor.DecorLinkItem;
import dev.newyear.countdown.decor.DecorTool;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.Cushion;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 보호 구역 (스폰 등). 규칙은 서버와 클라이언트가 같은 코드로 판단한다: 클라이언트는 좌클릭·우클릭을 처음부터 걸러
 * 금이 가거나 놓였다 사라지는 일이 없고, 서버가 마지막으로 다시 막는다.
 * <p>
 * 블록이 다른 블록으로 바뀌는 일은 모두 {@link #vetoes} 를 거친다 (LevelZoneMixin). 허락된 사람이 하는 중({@link #enter})이거나
 * 구역이 자연 변화를 허용할 때만 지나간다. 같은 블록의 상태만 달라지는 것(문 열림, 놀이 테이블 등)은 우클릭 규칙이 맡는다.
 */
public final class Zones extends SavedData {
    private static final SavedDataType<Zones> TYPE = new SavedDataType<>(ModReg.id("zones"), Zones::new, CompoundTag.CODEC.xmap(Zones::fromNbt, Zones::toNbt), null);

    private final List<Zone> list = new ArrayList<>();

    /** 차원 → 구역들. 서버 쪽과 클라이언트 쪽을 따로 둔다 (싱글플레이는 둘이 같은 프로세스다). */
    private static volatile Map<String, List<Zone>> server = Map.of(), client = Map.of();
    /** 편집 모드를 켠 관리자. 켜 둔 동안만 구역 안을 고칠 수 있고, 나가면 꺼진다. */
    private static final Set<UUID> EDITING = ConcurrentHashMap.newKeySet();
    private static boolean clientEditing;

    /** 서버 스레드에서 지금 허락된 변경을 하는 중인 깊이. */
    private static int trusted;

    // ------------------------------------------------------------------ 저장

    private static Zones fromNbt(CompoundTag nbt) {
        Zones z = new Zones();
        ListTag l = nbt.getListOrEmpty("Zones");
        for (int i = 0; i < l.size(); i++) {
            Zone q = Zone.fromNbt(l.getCompoundOrEmpty(i));
            if (q != null && z.find(q.name()) == null) z.list.add(q);
        }
        return z;
    }

    private CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        ListTag l = new ListTag();
        for (Zone z : list) l.add(z.toNbt());
        nbt.put("Zones", l);
        return nbt;
    }

    public static Zones get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public List<Zone> all() {
        return List.copyOf(list);
    }

    public Zone find(String name) {
        for (Zone z : list) if (z.name().equalsIgnoreCase(name)) return z;
        return null;
    }

    /** 같은 이름이 있으면 바꾸고 없으면 더한다. */
    void put(MinecraftServer s, Zone z) {
        int i = 0;
        while (i < list.size() && !list.get(i).name().equalsIgnoreCase(z.name())) i++;
        if (i < list.size()) list.set(i, z);
        else list.add(z);
        changed(s);
    }

    boolean remove(MinecraftServer s, String name) {
        boolean gone = list.removeIf(z -> z.name().equalsIgnoreCase(name));
        if (gone) changed(s);
        return gone;
    }

    private void changed(MinecraftServer s) {
        setDirty();
        server = index(list);
        for (ServerPlayer p : s.getPlayerList().getPlayers()) sync(p);
    }

    private static Map<String, List<Zone>> index(List<Zone> l) {
        Map<String, List<Zone>> m = new java.util.HashMap<>();
        for (Zone z : l) m.computeIfAbsent(z.dim(), k -> new ArrayList<>()).add(z);
        return Map.copyOf(m);
    }

    static void sync(ServerPlayer p) {
        if (ServerPlayNetworking.canSend(p, ZonePackets.SyncS2C.ID)) ServerPlayNetworking.send(p, new ZonePackets.SyncS2C(get(p.level().getServer()).toNbt(), editing(p), canManage(p)));
    }

    /** 클라이언트: 서버가 알려 준 구역. */
    public static void receive(CompoundTag nbt, boolean editing) {
        client = index(fromNbt(nbt).list);
        clientEditing = editing;
    }

    public static void forgetClient() {
        client = Map.of();
        clientEditing = false;
    }

    public static List<Zone> clientZones(String dim) {
        return client.getOrDefault(dim, List.of());
    }

    // ------------------------------------------------------------------ 물음

    public static String dim(Level l) {
        return l.dimension().identifier().toString();
    }

    private static List<Zone> zones(Level l) {
        Map<String, List<Zone>> m = l.isClientSide() ? client : server;
        return m.isEmpty() ? List.of() : m.getOrDefault(dim(l), List.of());
    }

    /** 겹친 구역이 있으면 모두 허용해야 허용이다. 구역 밖은 언제나 허용. */
    public static boolean allows(Level l, BlockPos p, ZoneFlag f) {
        for (Zone z : zones(l)) if (z.contains(p.getX(), p.getY(), p.getZ()) && !z.allows(f)) return false;
        return true;
    }

    public static boolean canManage(Player p) {
        return p instanceof ServerPlayer s && Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(s.createCommandSourceStack());
    }

    public static boolean editing(Player p) {
        return p.level().isClientSide() ? clientEditing : EDITING.contains(p.getUUID());
    }

    static void setEditing(ServerPlayer p, boolean on) {
        if (on) EDITING.add(p.getUUID());
        else EDITING.remove(p.getUUID());
        sync(p);
    }

    /** 이 사람이 이 자리에서 이 일을 해도 되는지. 편집 모드인 관리자는 무엇이든. */
    public static boolean allows(Player p, Level l, BlockPos at, ZoneFlag f) {
        return allows(l, at, f) || editing(p);
    }

    // ------------------------------------------------------------------ 블록 변화

    /** 허락된 변경의 시작과 끝. 서버 스레드에서만 부른다. */
    public static void enter() {
        trusted++;
    }

    public static void exit() {
        trusted = Math.max(0, trusted - 1);
    }

    private static int distrusted;

    /** 소원처럼 서버 이름으로 돌지만 구역을 고쳐서는 안 되는 명령. */
    public static void untrusted(Runnable run) {
        distrusted++;
        try {
            run.run();
        } finally {
            distrusted--;
        }
    }

    /**
     * 소원 코드가 도는 동안: 허락된 사람이 블록을 놓거나 부수는 중({@link #enter})에 깨어났더라도 구역은 잠겨 있다.
     * 끝나면 그 사람의 허락을 되돌려 놓는다.
     */
    public static <T> T locked(java.util.function.Supplier<T> run) {
        int before = trusted;
        trusted = 0;
        distrusted++;
        try {
            return run.get();
        } finally {
            distrusted--;
            trusted = before;
        }
    }

    /** 명령어를 부른 이가 구역을 고쳐도 되는지: 서버 콘솔·명령 블록·함수는 되고, 사람은 편집 모드여야 한다. */
    public static boolean trusts(CommandSourceStack s) {
        if (distrusted > 0) return false;
        Entity e = s.getEntity();
        return e == null || e instanceof ServerPlayer p && EDITING.contains(p.getUUID());
    }

    /** 이 블록이 다른 블록으로 바뀌는 것을 막아야 하는지. */
    public static boolean vetoes(Level l, BlockPos p, BlockState to) {
        if (l.isClientSide() || server.isEmpty() || trusted > 0 || !l.getServer().isSameThread()) return false;
        return !allows(l, p, ZoneFlag.CHANGE) && !(to != null && l.getBlockState(p).is(to.getBlock()));
    }

    /** 이 자리의 블록 변화를 막는 구역 (없으면 null). 소원은 바꾸기 전에 물어보고 거절한다. */
    public static Zone lockedBy(Level l, BlockPos p) {
        for (Zone z : zones(l)) if (z.contains(p.getX(), p.getY(), p.getZ()) && !z.allows(ZoneFlag.CHANGE)) return z;
        return null;
    }

    /** 자연 변화(무작위 틱·폭발·물·피스톤)가 막힌 자리인지. */
    public static boolean frozen(Level l, BlockPos p) {
        return !l.isClientSide() && !server.isEmpty() && !allows(l, p, ZoneFlag.CHANGE);
    }

    // ------------------------------------------------------------------ 몹 스폰

    /** 왜 태어났는지 아는 몹 (MobZoneMixin). */
    public interface Born {
        EntitySpawnReason newyear$reason();

        void newyear$born(EntitySpawnReason reason);
    }

    /** 누가 일부러 부르거나 옮긴 것은 저절로 생긴 것이 아니다. */
    private static final Set<EntitySpawnReason> ON_PURPOSE = EnumSet.of(EntitySpawnReason.BREEDING, EntitySpawnReason.CONVERSION, EntitySpawnReason.BUCKET, EntitySpawnReason.SPAWN_ITEM_USE,
            EntitySpawnReason.COMMAND, EntitySpawnReason.DISPENSER, EntitySpawnReason.LOAD, EntitySpawnReason.DIMENSION_TRAVEL);

    /** 이 자리에 이 까닭으로 몹이 생기는 것을 막아야 하는지. 까닭을 모르면 막지 않는다. */
    public static boolean blocksSpawn(Level l, BlockPos p, EntitySpawnReason why) {
        return why != null && !server.isEmpty() && !l.isClientSide() && !ON_PURPOSE.contains(why) && !allows(l, p, ZoneFlag.MOBS);
    }

    // ------------------------------------------------------------------ 블록이 아닌데 놓이는 것 (보트·수레·거치대·액자·방석)

    /** 사람이나 발사기가 물건을 쓰는 중인 깊이. 그동안 구역에 놓이려던 것이 있었으면 refused. */
    private static int using;
    private static boolean refused;

    private static boolean placeable(Entity e) {
        return e instanceof VehicleEntity || e instanceof ArmorStand || e instanceof HangingEntity || e instanceof Cushion || e instanceof EndCrystal;
    }

    /** 물건을 써서 놓은 것이 세상에 들어오기 직전: 어디에 서서 어디를 눌렀든 구역 안에 생기는 것은 막는다. */
    public static boolean refusesPlaced(Level l, Entity e) {
        if (using == 0 || trusted > 0 || server.isEmpty() || l.isClientSide() || !placeable(e) || allows(l, e.blockPosition(), ZoneFlag.PLACE)) return false;
        return refused = true;
    }

    /** 사람이 물건을 쓰는 동안. 놓으려던 것이 막혔으면 쓴 물건을 돌려준다. */
    public static InteractionResult usingItem(ServerPlayer p, ItemStack stack, net.minecraft.world.InteractionHand hand, java.util.function.Supplier<InteractionResult> run) {
        int count = stack.getCount();
        boolean before = refused;
        refused = false;
        using++;
        try {
            InteractionResult r = run.get();
            if (!refused) return r;
            if (stack.getCount() != count) {
                stack.setCount(count);
                p.setItemInHand(hand, stack);
            }
            p.inventoryMenu.sendAllDataToRemote();
            return deny(p, p.level(), ZoneFlag.PLACE);
        } finally {
            using--;
            refused = before;
        }
    }

    /** 발사기가 쏘는 동안. 막힌 것은 {@link #refusesPlaced} 를 본 쪽이 물건으로 떨어뜨린다. */
    public static void dispensing(Runnable run) {
        boolean before = refused;
        using++;
        dispensing++;
        try {
            run.run();
        } finally {
            dispensing--;
            using--;
            refused = before;
        }
    }

    private static int dispensing;

    public static boolean isDispensing() {
        return dispensing > 0;
    }

    /** 구역 밖에서 타고 들어온 보트·수레의 표시. 처음부터 구역에 꾸며 둔 것과 가른다. */
    private static final String OUTSIDER = "newyear_zone_outsider";

    public static void boarded(ServerPlayer p, Entity vehicle) {
        if (vehicle instanceof VehicleEntity && !server.isEmpty() && allows(p.level(), vehicle.blockPosition(), ZoneFlag.PLACE)) vehicle.addTag(OUTSIDER);
    }

    /** 밖에서 타고 온 보트·수레를 구역 안에 버려 두지 못하게, 마지막 사람이 내리면 물건으로 돌려준다. */
    public static void left(ServerPlayer p, Entity vehicle) {
        if (!(vehicle instanceof VehicleEntity) || !(vehicle.level() instanceof net.minecraft.server.level.ServerLevel l) || vehicle.isRemoved() || p.hasDisconnected() || !vehicle.entityTags().contains(OUTSIDER)) return;
        if (allows(l, vehicle.blockPosition(), ZoneFlag.PLACE)) return;
        if (editing(p)) {
            vehicle.removeTag(OUTSIDER);
            return;
        }
        for (Entity e : vehicle.getPassengers()) if (e instanceof Player) return;
        ItemStack back = vehicle.getPickResult();
        if (back == null || back.isEmpty()) return;
        back = back.copyWithCount(1);
        if (vehicle.getCustomName() != null) back.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, vehicle.getCustomName());
        Component name = back.getHoverName();
        vehicle.discard();   // 짐칸에 든 것은 그 자리에 떨어진다
        if (!p.isAlive() || !p.getInventory().add(back)) vehicle.spawnAtLocation(l, back);
        p.sendOverlayMessage(Component.translatableWithFallback("zone.newyearcountdown.vehicle_back", "보호 구역 안이라 돌려드렸습니다: %s", name).withStyle(ChatFormatting.YELLOW));
    }

    // ------------------------------------------------------------------ 우클릭 갈래

    private static final Map<Class<?>, Boolean> CLICKS = new ConcurrentHashMap<>(), TOOLS = new ConcurrentHashMap<>();

    /** root 아래 어느 클래스에서든 이름이 같은 메서드를 고쳐 썼는지. */
    private static boolean overrides(Class<?> c, Class<?> root, Set<String> names) {
        for (; c != null && c != root && c != Object.class; c = c.getSuperclass()) for (var m : c.getDeclaredMethods()) if (names.contains(m.getName()) && !m.isBridge()) return c != Block.class;
        return false;
    }

    /** 이 블록을 우클릭하면 무슨 일인지. 아무 일도 없는 블록이면 null. */
    static ZoneFlag kind(Level l, BlockPos p, BlockState s, ItemStack held) {
        Block b = s.getBlock();
        if (b instanceof DecorBlock d) {
            if (held.getItem() instanceof DecorTool || held.getItem() instanceof DecorLinkItem) return d.def.isLight() ? ZoneFlag.LIGHTS : ZoneFlag.DECOR;
            if (d.def.kind.equals("storage")) return ZoneFlag.CONTAINERS;
            if (d.def.kind.equals("cashier")) return ZoneFlag.GAMES;
            if (!d.def.seats.isEmpty()) return ZoneFlag.SEATS;
            return d.def.toggle.isEmpty() ? null : d.def.toggle.equals("lit") ? ZoneFlag.LIGHTS : ZoneFlag.DOORS;
        }
        if (BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals(NewYearCountdown.MOD_ID)) return ZoneFlag.GAMES;
        if (b instanceof DoorBlock || b instanceof TrapDoorBlock || b instanceof FenceGateBlock) return ZoneFlag.DOORS;
        if (b instanceof ButtonBlock || b instanceof LeverBlock) return ZoneFlag.BUTTONS;
        if (b instanceof AbstractCandleBlock || b instanceof CampfireBlock) return ZoneFlag.LIGHTS;
        if (b instanceof DiodeBlock) return ZoneFlag.OTHER;
        if (l.getBlockEntity(p) instanceof Container) return ZoneFlag.CONTAINERS;
        if (!CLICKS.computeIfAbsent(b.getClass(), c -> overrides(c, BlockBehaviour.class, Set.of("useWithoutItem", "useItemOn")))) return null;
        boolean window = b instanceof EnderChestBlock || STATIONS.contains(BuiltInRegistries.BLOCK.getKey(b));
        return window ? ZoneFlag.STATIONS : ZoneFlag.OTHER;
    }

    private static final Set<Identifier> STATIONS = new HashSet<>();

    static {
        for (String s : new String[]{"crafting_table", "stonecutter", "cartography_table", "smithing_table", "grindstone", "loom", "enchanting_table", "ender_chest"}) STATIONS.add(Identifier.withDefaultNamespace(s));
    }

    /** 블록에 대고 써서 세상을 바꾸는 물건인지. */
    private static boolean alters(ItemStack s) {
        Item i = s.getItem();
        if (i instanceof BlockItem) return true;
        if (BuiltInRegistries.ITEM.getKey(i).getNamespace().equals(NewYearCountdown.MOD_ID)) return false;   // 이 모드의 물건은 제 규칙이 있다
        return !s.isEmpty() && TOOLS.computeIfAbsent(i.getClass(), c -> overrides(c, Item.class, Set.of("useOn")));
    }

    private static InteractionResult useBlock(Player p, Level l, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        ItemStack held = p.getItemInHand(hand);
        if (held.getItem() instanceof ZoneTool || zones(l).isEmpty() || editing(p)) return InteractionResult.PASS;
        BlockPos at = hit.getBlockPos();
        BlockState s = l.getBlockState(at);
        ZoneFlag kind = kind(l, at, s, held);
        boolean sneaking = p.isSecondaryUseActive() && !held.isEmpty() && !(held.getItem() instanceof DecorTool || held.getItem() instanceof DecorLinkItem);
        boolean clicks = kind != null && !sneaking;
        if (clicks && !allows(l, at, kind)) return deny(p, l, kind);
        if (clicks) return InteractionResult.PASS;   // 우클릭이 허락된 블록. 손에 든 블록이 놓이는 것은 변경 막기가 거른다
        if (alters(held) && (!allows(l, at, ZoneFlag.PLACE) || !allows(l, at.relative(hit.getDirection()), ZoneFlag.PLACE))) return deny(p, l, ZoneFlag.PLACE);
        return InteractionResult.PASS;
    }

    private static InteractionResult deny(Player p, Level l, ZoneFlag f) {
        p.sendOverlayMessage(Component.translatable("zone.newyearcountdown.denied").withStyle(ChatFormatting.YELLOW));
        return InteractionResult.FAIL;
    }

    /** 좌클릭으로 블록을 때릴 수 없는 자리인지 (클라이언트는 손짓과 금 가는 모습까지 없앤다). */
    public static boolean blocksPunch(Player p, Level l, BlockPos at) {
        return !allows(p, l, at, ZoneFlag.BREAK);
    }

    // ------------------------------------------------------------------ 등록

    public static void init() {
        ZonePackets.register();
        ZoneCommands.register();
        ServerLifecycleEvents.SERVER_STARTED.register(s -> server = index(get(s).list));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            server = Map.of();
            EDITING.clear();
            trusted = 0;
            using = dispensing = 0;
        });
        ServerPlayConnectionEvents.JOIN.register((h, sender, s) -> sync(h.player));
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> EDITING.remove(h.player.getUUID()));

        // 놀이 테이블·꾸미기 도구처럼 좌클릭을 직접 쓰는 것들이 먼저 듣고, 남은 좌클릭만 막는다
        Identifier last = ModReg.id("zones");
        AttackBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, last);
        AttackBlockCallback.EVENT.register(last, (p, l, hand, pos, dir) -> blocksPunch(p, l, pos) && !(p.getMainHandItem().getItem() instanceof ZoneTool) ? InteractionResult.FAIL : InteractionResult.PASS);
        PlayerBlockBreakEvents.BEFORE.register((l, p, pos, s, be) -> !blocksPunch(p, l, pos));
        AttackBlockCallback.EVENT.register((p, l, hand, pos, dir) -> {
            if (!(p.getMainHandItem().getItem() instanceof ZoneTool)) return InteractionResult.PASS;
            if (p instanceof ServerPlayer s) ZoneTool.pick(s, s.getMainHandItem(), pos, true);
            return InteractionResult.SUCCESS;
        });
        UseBlockCallback.EVENT.register(Zones::useBlock);
        UseItemCallback.EVENT.register((p, l, hand) -> {
            Item held = p.getItemInHand(hand).getItem();   // 블록이 아니라 허공·물에 대고 써서 놓는 것들
            if (!(held instanceof BucketItem || held instanceof BoatItem || held instanceof SpawnEggItem) || zones(l).isEmpty() || editing(p)) return InteractionResult.PASS;
            HitResult h = p.pick(p.blockInteractionRange(), 1, true);
            if (!(h instanceof BlockHitResult b) || h.getType() != HitResult.Type.BLOCK) return InteractionResult.PASS;
            return allows(l, b.getBlockPos(), ZoneFlag.PLACE) && allows(l, b.getBlockPos().relative(b.getDirection()), ZoneFlag.PLACE) ? InteractionResult.PASS : deny(p, l, ZoneFlag.PLACE);
        });
        AttackEntityCallback.EVENT.register((p, l, hand, e, hit) -> fixture(e) && !allows(p, l, e.blockPosition(), ZoneFlag.ENTITIES) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseEntityCallback.EVENT.register((p, l, hand, e, hit) -> fixture(e) && !allows(p, l, e.blockPosition(), ZoneFlag.ENTITIES) ? InteractionResult.FAIL : InteractionResult.PASS);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> !(e instanceof ArmorStand) || !protectsEntity(e, source.getEntity()));
    }

    private static boolean fixture(Entity e) {
        return e instanceof BlockAttachedEntity || e instanceof ArmorStand;
    }

    /** 액자·그림·갑옷 거치대가 화살·폭발·사람에게 부서지지 않게. */
    public static boolean protectsEntity(Entity e, Entity by) {
        if (e.level().isClientSide() || server.isEmpty() || trusted > 0) return false;
        return !allows(e.level(), e.blockPosition(), ZoneFlag.ENTITIES) && !(by instanceof ServerPlayer p && EDITING.contains(p.getUUID()));
    }
}
