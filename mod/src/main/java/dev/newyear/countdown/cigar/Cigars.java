package dev.newyear.countdown.cigar;

import com.mojang.brigadier.arguments.FloatArgumentType;
import dev.newyear.countdown.ModReg;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;

/**
 * 시가: 아이템·블록 등록과 서버 쪽 진행. 효과도 이익도 없는 즐길 거리다.
 * 서버는 누가 어떤 시가로 무엇을 언제 시작했는지, 얼마나 탔고 재가 언제 떨어졌는지만 정한다. 연기와 몸짓은 클라이언트가 만든다.
 */
public final class Cigars {
    private Cigars() {}

    public static final DataComponentType<CigarData> DATA = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, ModReg.id("cigar"),
            DataComponentType.<CigarData>builder().persistent(CigarData.CODEC).networkSynchronized(CigarData.STREAM).build());
    /** 케이스·상자에 든 시가들 (빈 자리는 vitola -1). */
    public static final DataComponentType<List<CigarData>> HELD = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, ModReg.id("cigars"),
            DataComponentType.<List<CigarData>>builder().persistent(CigarData.LIST).networkSynchronized(CigarData.LIST_STREAM).build());

    public static final CigarItem[] CIGARS = new CigarItem[Vitola.values().length];
    public static final Map<CigarBlock.Kind, CigarBlock> BLOCKS = new LinkedHashMap<>();
    public static final Map<CigarBlock.Kind, Item> BLOCK_ITEMS = new LinkedHashMap<>();
    public static final Item CASE, CUTTER, V_CUTTER, FLIP, TORCH;
    public static final BlockEntityType<AshtrayEntity> ASHTRAY_BE;
    public static final BlockEntityType<CigarRackEntity> RACK_BE;

    static {
        for (Vitola v : Vitola.values()) CIGARS[v.ordinal()] = ModReg.item("cigar_" + v.id, p -> new CigarItem(p, v), new Item.Properties().stacksTo(1));
        CASE = ModReg.item("cigar_case", CigarCaseItem::new, new Item.Properties().stacksTo(1));
        CUTTER = ModReg.item("cigar_cutter", Item::new, new Item.Properties().stacksTo(1));
        V_CUTTER = ModReg.item("cigar_v_cutter", Item::new, new Item.Properties().stacksTo(1));
        FLIP = ModReg.item("flip_lighter", Item::new, new Item.Properties().stacksTo(1));
        TORCH = ModReg.item("torch_lighter", Item::new, new Item.Properties().stacksTo(1));
        List<Block> trays = new ArrayList<>(), racks = new ArrayList<>();
        for (CigarBlock.Kind k : CigarBlock.Kind.values()) {
            SoundType snd = switch (k) {
                case ASHTRAY_CRYSTAL -> SoundType.GLASS;
                case ASHTRAY_CERAMIC -> SoundType.STONE;
                case ASHTRAY_BRASS, HYGROMETER -> SoundType.METAL;
                default -> SoundType.WOOD;
            };
            CigarBlock b = ModReg.block(k.id, p -> new CigarBlock(p, k), BlockBehaviour.Properties.of().strength(0.3f, 1).sound(snd).noOcclusion().pushReaction(PushReaction.POPPED));
            BLOCKS.put(k, b);
            Item.Properties ip = new Item.Properties().stacksTo(k.slots > 0 && !k.tray ? 1 : 16);
            BLOCK_ITEMS.put(k, ModReg.blockItem(k.id, p -> new net.minecraft.world.item.BlockItem(b, p), ip));
            (k.tray ? trays : racks).add(b);
        }
        ASHTRAY_BE = ModReg.blockEntity("cigar_ashtray", AshtrayEntity::new, trays.toArray(Block[]::new));
        RACK_BE = ModReg.blockEntity("cigar_rack", CigarRackEntity::new, racks.toArray(Block[]::new));
    }

    private static final Map<UUID, CigarSession> SESSIONS = new HashMap<>();

    public static ItemStack stack(CigarData d) {
        ItemStack s = new ItemStack(CIGARS[d.v().ordinal()]);
        s.set(DATA, d);
        return s;
    }

    /** 시가가 가득 든 상자·휴미더·케이스 (크리에이티브 탭). */
    public static ItemStack filled(Item item, int n, int first) {
        List<CigarData> l = new ArrayList<>();
        for (int i = 0; i < n; i++) l.add(new CigarData((first + i) % 8, 7919L * (i + 1) + first, 0, 0, false, false));
        ItemStack s = new ItemStack(item);
        s.set(HELD, l);
        return s;
    }

    public static void init() {
        CigarSounds.init();
        CigarConfig.load();
        CigarPackets.register();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) tick(p);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> end(h.player));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (CigarSession s : SESSIONS.values()) s.save();
            SESSIONS.clear();
        });
        // 늦게 다가온 사람에게도 지금 모습을 알린다
        EntityTrackingEvents.START_TRACKING.register((e, viewer) -> {
            CigarSession s = SESSIONS.get(e.getUUID());
            if (s != null) ServerPlayNetworking.send(viewer, s.state());
        });
        CommandRegistrationCallback.EVENT.register((d, ctx, env) -> d.register(Commands.literal("cigar").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("speed").executes(c -> {
                    c.getSource().sendSuccess(() -> Component.translatable("cigar.newyearcountdown.speed", CigarConfig.speed()), false);
                    return 1;
                }).then(Commands.argument("times", FloatArgumentType.floatArg(0.25f, 60)).executes(c -> {
                    CigarConfig.setSpeed(FloatArgumentType.getFloat(c, "times"));
                    c.getSource().sendSuccess(() -> Component.translatable("cigar.newyearcountdown.speed", CigarConfig.speed()), true);
                    return 1;
                })))));
    }

    static void broadcast(ServerPlayer p, CustomPacketPayload m) {
        ServerPlayNetworking.send(p, m);
        for (ServerPlayer q : PlayerLookup.tracking(p)) if (q != p) ServerPlayNetworking.send(q, m);
    }

    static AshtrayEntity tray(ServerLevel l, BlockPos pos) {
        return l.isLoaded(pos) && l.getBlockEntity(pos) instanceof AshtrayEntity a ? a : null;
    }

    static boolean lit(ServerPlayer p) {
        CigarSession s = SESSIONS.get(p.getUUID());
        return s != null && s.lit;
    }

    private static void tick(ServerPlayer p) {
        CigarSession s = SESSIONS.get(p.getUUID());
        if (s != null) {
            if (s.p != p || s.level() != p.level() || !s.tick()) {
                end(s.p);
                s = null;
            }
            return;
        }
        ItemStack held = p.getMainHandItem();
        if (!(held.getItem() instanceof CigarItem) || !p.isAlive() || p.isSpectator()) return;
        begin(p, held, Act.EQUIP);
    }

    /**
     * 번호(seed)로 시가를 알아보므로 같은 번호가 둘이면 안 된다. 크리에이티브로 베낀 시가나 같은 상자에서 나온 쌍둥이면 새 번호를 준다.
     */
    static CigarData unique(ServerPlayer p, ItemStack self, CigarData d) {
        boolean twin = d.seed() == 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && !twin; i++) {
            ItemStack s = inv.getItem(i);
            twin = s != self && s.getItem() instanceof CigarItem && CigarItem.data(s).seed() == d.seed();
        }
        for (CigarSession s : SESSIONS.values()) twin |= s.p != p && s.d.seed() == d.seed();
        return twin ? d.seed(p.getRandom().nextLong() | 1) : d;
    }

    private static CigarSession begin(ServerPlayer p, ItemStack held, Act a) {
        CigarData d = CigarItem.data(held);
        d = unique(p, held, d);
        held.set(DATA, d);
        CigarSession s = new CigarSession(p, d);
        s.kit = kit(p);
        SESSIONS.put(p.getUUID(), s);
        s.go(a);
        return s;
    }

    static int kit(ServerPlayer p) {
        int k = 0;
        var inv = p.getInventory();
        boolean flip = false, plain = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            Item it = inv.getItem(i).getItem();
            if (it == TORCH) k |= CigarPackets.TORCH;
            else if (it == V_CUTTER) k |= CigarPackets.VCUT;
            else if (it == FLIP) flip = true;
            else if (it == CUTTER) plain = true;
        }
        if (flip) k &= ~CigarPackets.TORCH;
        if (plain) k &= ~CigarPackets.VCUT;
        if (p.getVehicle() instanceof dev.newyear.countdown.jjan.JjanSeatEntity) k |= CigarPackets.LEFT;
        // 하늘이 트인 곳에서는 바람을 손으로 막으며 불을 붙인다
        if (p.level().canSeeSky(net.minecraft.core.BlockPos.containing(p.getEyePosition()))) k |= CigarPackets.SHIELD;
        return k;
    }

    private static void end(ServerPlayer p) {
        CigarSession s = SESSIONS.remove(p.getUUID());
        if (s == null) return;
        s.save();
        broadcast(p, new CigarPackets.StateS2C(p.getId(), s.d, false, Act.NONE.ordinal(), s.now(), 0, s.kit, s.tray, s.slot));
    }

    /** 몸을 숙여 손이 닿는 거리 (눈에서 재떨이까지, 블록). 앉은 사람은 자리를 옮길 수 없으니 조금 더 봐준다. */
    static boolean reaches(ServerPlayer p, BlockPos tray, double more) {
        double[] o = CigarBlock.shift(p.level(), tray);
        return Vec3.atBottomCenterOf(tray).add(o[0], 0, o[1]).distanceTo(p.getEyePosition()) < (p.isPassenger() ? 2.4 : 1.7) + more;
    }

    /** 내 앞의 재떨이 (손이 닿는 가장 가까운 것). */
    private static AshtrayEntity nearTray(ServerPlayer p, boolean seated) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        double r = seated ? 2.4 : 1.7, best = 1e9;
        AshtrayEntity found = null;
        BlockPos c = BlockPos.containing(eye);
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-2, -2, -2), c.offset(2, 1, 2))) {
            if (!(p.level().getBlockEntity(q) instanceof AshtrayEntity a)) continue;
            double[] o = CigarBlock.shift(p.level(), q);
            Vec3 d = Vec3.atBottomCenterOf(q).add(o[0], 0, o[1]).subtract(eye);
            double len = d.length(), side = seated ? 0 : 1 - d.dot(look) / Math.max(len, 0.01);
            if (len < r && side < 0.75 && len + side < best) {
                best = len + side;
                found = a;
            }
        }
        return found;
    }

    /** 잔을 입에 댄다: 물고 있던 시가는 손으로 옮기고, 빨던 것은 그만둔다. */
    public static void drinking(ServerPlayer p) {
        CigarSession s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        if (s.act == Act.DRAW || s.act == Act.MOUTH_DRAW) s.release();
        if (s.act == Act.MOUTH) s.go(Act.FROM_MOUTH);
    }

    /** 손이 비었을 때 재떨이에서 집거나, 든 시가를 걸치거나 비벼 끈다. */
    static void useTray(ServerPlayer p, AshtrayEntity a, Vec3 hit) {
        CigarSession s = SESSIONS.get(p.getUUID());
        double[] l = CigarBlock.local(a.getBlockState(), a.getBlockPos(), hit);
        boolean cigar = s != null && p.getMainHandItem().getItem() instanceof CigarItem;
        if (!reaches(p, a.getBlockPos(), 0) && (cigar ? !s.act.busy() : s == null && p.getMainHandItem().isEmpty())) {
            p.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("cigar.newyearcountdown.tray_far"));
            return;
        }
        if (s != null && p.getMainHandItem().getItem() instanceof CigarItem) {
            if (s.act.busy()) return;
            s.tray = a.getBlockPos().immutable();
            if (p.isShiftKeyDown() || s.d.spent()) {
                s.slot = 0;
                s.go(Act.STUB);
            } else {
                s.slot = a.nearest(l, false);
                if (s.slot >= 0) s.go(Act.TO_TRAY);
            }
            return;
        }
        if (s != null || !p.getMainHandItem().isEmpty()) return;
        if (p.isShiftKeyDown()) {
            if (a.empty()) p.level().playSound(null, a.getBlockPos(), CigarSounds.get("ash_floor"), SoundSource.BLOCKS, 0.8f, 0.9f);
            return;
        }
        pick(p, a, a.nearest(l, true));
    }

    private static void pick(ServerPlayer p, AshtrayEntity a, int slot) {
        if (slot < 0) return;
        AshtrayEntity.Rest r = a.take(slot);
        if (r == null) return;
        ItemStack st = stack(r.data());
        p.setItemInHand(InteractionHand.MAIN_HAND, st);
        CigarSession s = new CigarSession(p, r.data());
        s.kit = kit(p);
        s.lit = r.lit();
        s.tray = a.getBlockPos().immutable();
        s.slot = slot;
        SESSIONS.put(p.getUUID(), s);
        s.go(Act.FROM_TRAY);
    }

    static void act(ServerPlayer p, int what) {
        if (!p.isAlive() || p.isSpectator()) return;
        CigarSession s = SESSIONS.get(p.getUUID());
        ItemStack held = p.getMainHandItem();
        if (what == CigarPackets.UP) {
            if (s != null) s.release();
            return;
        }
        if (s == null) {
            if (what == CigarPackets.DOWN && held.getItem() instanceof CigarCaseItem && !CigarCaseItem.cigars(held).isEmpty()) {
                if (p.getInventory().getFreeSlot() < 0) {
                    p.sendOverlayMessage(Component.translatable("cigar.newyearcountdown.no_room"));
                    return;
                }
                int n = CigarCaseItem.cigars(held).size() - 1;
                CigarData d = CigarCaseItem.cigars(held).get(n);
                s = new CigarSession(p, unique(p, held, d));
                s.caseSlot = n;
                s.slot = n;
                s.kit = kit(p);
                SESSIONS.put(p.getUUID(), s);
                s.go(Act.TAKE);
            } else if (what == CigarPackets.TRAY && held.isEmpty()) {
                AshtrayEntity a = nearTray(p, p.isPassenger());
                if (a != null) for (int i = 0; i < a.kind().slots; i++) if (a.at(i) != null) {
                    pick(p, a, i);
                    return;
                }
            }
            return;
        }
        if (s.act == Act.TAKE) return;
        boolean busy = s.act.busy();
        switch (what) {
            case CigarPackets.DOWN -> {
                s.down = true;
                if (busy) return;
                if (s.d.spent()) {
                    p.sendOverlayMessage(Component.translatable("cigar.newyearcountdown.spent"));
                    s.down = false;
                } else if (s.lit) {
                    s.held = 0;
                    s.go(s.act.mouth() ? Act.MOUTH_DRAW : Act.DRAW);
                } else if (s.act.mouth()) s.go(Act.FROM_MOUTH);
                else {
                    s.down = false;
                    s.preparing = true;
                    s.next();
                }
            }
            case CigarPackets.TAP -> {
                if (busy || s.d.ash() < 0.5f || s.act.mouth()) return;
                AshtrayEntity a = nearTray(p, p.isPassenger());
                if (a != null) s.tray = a.getBlockPos().immutable();
                s.go(a != null ? Act.TAP_TRAY : Act.TAP);
            }
            case CigarPackets.INSPECT -> {
                if (!busy && !s.act.mouth()) s.go(Act.INSPECT);
            }
            case CigarPackets.MOUTH -> {
                if (busy) return;
                if (s.act.mouth()) {
                    if (held == s.stack()) s.go(Act.FROM_MOUTH);
                } else s.go(Act.TO_MOUTH);
            }
            case CigarPackets.BAND -> {
                // 불이 밴드에 가까워져야 풀이 녹아 잘 벗겨진다
                if (!busy && !s.act.mouth() && !s.d.bare()) s.go(Act.BAND);
            }
            case CigarPackets.STOP -> {
                if (busy) return;
                if (s.d.spent()) s.go(Act.THROW);
                else if (s.lit) s.extinguish(5);
            }
            case CigarPackets.TRAY -> {
                if (busy) return;
                AshtrayEntity a = nearTray(p, p.isPassenger());
                if (a == null) return;
                s.tray = a.getBlockPos().immutable();
                if (s.d.spent()) s.go(Act.STUB);
                else {
                    s.slot = a.nearest(new double[]{0, 0}, false);
                    if (s.slot >= 0) s.go(Act.TO_TRAY);
                }
            }
            case CigarPackets.DROP -> {
                if (!busy && !s.act.mouth()) s.go(Act.THROW);
            }
            default -> {}
        }
    }
}
