package dev.newyear.countdown.client;

import dev.newyear.countdown.jjan.Jjan;
import dev.newyear.countdown.jjan.JjanCatalog;
import dev.newyear.countdown.jjan.JjanLayout;
import dev.newyear.countdown.jjan.JjanPackets;
import dev.newyear.countdown.jjan.JjanPhysics;
import dev.newyear.countdown.jjan.JjanRules;
import dev.newyear.countdown.jjan.JjanSeatEntity;
import dev.newyear.countdown.jjan.JjanSession;
import dev.newyear.countdown.jjan.JjanTableEntity;
import dev.newyear.countdown.jjan.JjanTables;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 짠 클라이언트. 웹 원작의 조작을 그대로 옮겼다:
 * 앉으면 화면이 원작 시점(자리 뒤 위에서 탁자를 내려다봄, {@link JjanCamera})으로 옮겨 가고 마우스 커서가 나온다({@link JjanTableScreen}).
 * 잔을 꾹 누른 채 끌면 잔이 들려 커서를 따라오고, 놓으면 제자리로 돌아간다. 친구 잔에 부딪히면 짠.
 * 내 잔은 원작처럼 이 클라이언트가 프레임마다 물리로 움직이고({@link JjanPhysics}), 부딪힘도 여기서 알아내 소리를 바로 낸 뒤 서버에 알린다.
 * 서버는 잔량·취기·횟수를 확정하고, 남의 잔 위치는 스냅숏을 0.11초 늦게 보간해 그린다(원작 interpolate).
 */
public final class JjanClient {
    public record Seated(BlockPos pos, JjanPackets.SeatSnap snap) {}

    private static final Map<UUID, Float> INTOX = new HashMap<>();
    private static final Map<UUID, Seated> SEATED = new HashMap<>();
    private static final Map<BlockPos, List<UUID>> BY_TABLE = new HashMap<>();
    private static final int[] STAGE_COLORS = {0xFFFFFF, 0xFFE9A8, 0xFFB36B, 0xFF8A5C, 0xFF5A5A};

    public static boolean reduced;

    // ------------------------------------------------------------------ 남의 잔: 스냅숏 기록과 보간
    private record Stamp(long nanos, JjanPackets.TableS2C msg) {}

    private static final Map<BlockPos, ArrayDeque<Stamp>> HISTORY = new HashMap<>();
    /** 원작 interpolate: 받은 위치를 이만큼 늦게 그려 사이를 매끄럽게 잇는다. */
    private static final long INTERP_NANOS = 110_000_000L;

    // ------------------------------------------------------------------ 내 잔
    private static final JjanPhysics PHYS = new JjanPhysics();
    private static BlockPos physTable;
    private static int physSeat = -1, physGlass = -1;
    private static UUID physPlayer;
    private static long physServe = Long.MIN_VALUE;
    private static boolean physLive;
    /** 잡고 있는지, 잡은 커서 자리(GUI 좌표)와 잡은 점에서 잔까지의 거리(로컬). */
    private static boolean grabbing;
    private static double cursorX, cursorY, grabOffX, grabOffZ, targetX, targetZ;
    private static boolean grabFresh;
    /** 마지막으로 보낸 위치. */
    private static float sentX = Float.NaN, sentY, sentZ;
    private static boolean sentHeld;
    private static int sendCountdown;
    /** 프레임 시각(나노초)과 앞 프레임과의 간격(초). 렌더러가 연출을 프레임마다 한 번만 진행하는 데 쓴다. */
    static long frameNanos;
    static double frameDt;
    private static long lastFrame;
    /** 같은 잔 쌍의 짠 소리를 다시 내지 않는 간격 (원작 onRemoteClink: 350ms). */
    private static final Map<Long, Long> CLINK_MEMO = new HashMap<>();
    private static final Map<Long, Long> HICCUPS = new HashMap<>();

    /** 취기에서 나온 화면 어지러움(바닐라 멀미 세기 0..1): 지난 틱과 이번 틱 값. 앉아 있지 않을 때만 쓴다(앉으면 원작처럼 카메라가 흔들린다). */
    private static float nausea, nauseaPrev;
    private static boolean wasSeated;
    private static CameraType savedCamera;

    /** 해피아워가 끝나는 시각 (System.nanoTime, 0 = 닫힘). 서버가 알려 준다. */
    private static long happyEnds;

    private JjanClient() {}

    private static int happySeconds() {
        return happyEnds == 0 ? 0 : (int) Math.max(0, (happyEnds - System.nanoTime() + 999_999_999L) / 1_000_000_000L);
    }

    /** 지금 해피아워인지: 술과 채우기가 모두 공짜. */
    static boolean happy() {
        return happySeconds() > 0;
    }

    /** 해피아워 남은 시간 "4:32". */
    static String happyClock() {
        int s = happySeconds();
        return String.format("%d:%02d", s / 60, s % 60);
    }

    public static void init(KeyMapping.Category category) {
        BlockEntityRenderers.register(Jjan.TABLE_BE, JjanTableRenderer::new);
        EntityRendererRegistry.register(Jjan.SEAT, NoopRenderer::new);

        ClientPlayNetworking.registerGlobalReceiver(JjanPackets.TableS2C.ID, (payload, context) -> onTable(context.client(), payload));
        ClientPlayNetworking.registerGlobalReceiver(JjanPackets.ClinkS2C.ID, (payload, context) -> onRemoteClink(context.client(), payload));
        ClientPlayNetworking.registerGlobalReceiver(JjanPackets.IntoxS2C.ID, (payload, context) -> {
            INTOX.clear();
            int n = Math.min(payload.players().size(), payload.levels().size());
            for (int i = 0; i < n; i++) INTOX.put(payload.players().get(i), payload.levels().get(i));
            reduced = payload.reduced();
            // 술이 깼으면(우유 등으로 한 번에, 또는 저절로 끝까지) 화면 어지러움도 천천히 잦아들지 않고 바로 끝난다
            LocalPlayer me = context.client().player;
            if (me != null && intox(me.getUUID()) <= 0f) nausea = nauseaPrev = 0f;
        });
        ClientPlayNetworking.registerGlobalReceiver(JjanPackets.HappyS2C.ID, (payload, context) -> {
            happyEnds = payload.leftMs() <= 0 ? 0 : System.nanoTime() + payload.leftMs() * 1_000_000L;
            // 해피아워가 열렸다: 딩 동 댕
            if (payload.opened()) for (int i = 0; i < 3; i++) {
                context.client().getSoundManager().playDelayed(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL, new float[]{1f, 1.26f, 1.5f}[i]), 1 + i * 4);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(JjanPackets.OpenS2C.ID, (payload, context) -> {
            Minecraft mc = context.client();
            if (payload.screen() == 0) mc.gui.setScreen(new JjanSelectScreen(payload.drink(), payload.variant(), payload.glass()));
            else if (!(mc.gui.screen() instanceof JjanTableScreen)) mc.gui.setScreen(new JjanTableScreen());
        });
        ClientPlayNetworking.registerGlobalReceiver(JjanPackets.CloseS2C.ID, (payload, context) -> {
            Minecraft mc = context.client();
            if (mc.gui.screen() instanceof JjanSelectScreen || mc.gui.screen() instanceof JjanTableScreen) mc.gui.setScreen(null);
        });

        ClientTickEvents.END_CLIENT_TICK.register(JjanClient::tick);
        // 짠 시점에서는 원작처럼 화면을 비운다: 핫바·체력·경험치·조준점·상태 효과는 숨긴다 (채팅·알림은 그대로).
        // 취기는 앉아 있으면 짠 화면이 원작 칸으로, 아니면 바닐라 상태 효과(기분 좋음·알딸딸·어질어질·만취)로 보인다
        for (Identifier id : new Identifier[]{VanillaHudElements.HOTBAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR,
                VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR,
                VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.CROSSHAIR, VanillaHudElements.HELD_ITEM_TOOLTIP,
                VanillaHudElements.MOB_EFFECTS}) {
            HudElementRegistry.replaceElement(id, JjanClient::hideInJjanView);
        }
    }

    private static HudElement hideInJjanView(HudElement original) {
        return (ctx, tick) -> {
            if (!JjanCamera.hidesHud() && !MatchSession.isActive()) original.extractRenderState(ctx, tick);
        };
    }

    public static void clear() {
        JjanFx.clear();
        JjanAnjuFx.clear();
        JjanMotion.clear();
        JjanCamera.reset();
        nausea = nauseaPrev = 0f;
        INTOX.clear();
        happyEnds = 0;
        SEATED.clear();
        BY_TABLE.clear();
        HISTORY.clear();
        CLINK_MEMO.clear();
        HICCUPS.clear();
        physLive = false;
        grabbing = false;
        reduced = false;
    }

    // ------------------------------------------------------------------ 상태

    private static void onTable(Minecraft mc, JjanPackets.TableS2C msg) {
        if (mc.level == null) return;
        BlockPos pos = msg.pos().immutable();
        if (mc.level.getBlockEntity(pos) instanceof JjanTableEntity be) {
            if (be.clientSnap != null && msg.tick() < be.clientSnap.tick()) return;   // 늦게 온 오래된 것
            be.clientSnap = msg;
            JjanAnjuFx.observe(mc.level, be, msg);
            hiccups(be, msg);
        }
        long now = System.nanoTime();
        ArrayDeque<Stamp> h = HISTORY.computeIfAbsent(pos, k -> new ArrayDeque<>());
        // 한동안 멈춰 있다가 다시 움직이면, 멈춘 자리를 바로 앞 순간에 한 번 더 넣어 둔다 (1초에 걸쳐 늘어지지 않게)
        Stamp last = h.peekLast();
        if (last != null && now - last.nanos() > 100_000_000L) h.addLast(new Stamp(now - 50_000_000L, last.msg()));
        h.addLast(new Stamp(now, msg));
        while (h.size() > 24) h.pollFirst();

        List<UUID> old = BY_TABLE.remove(pos);
        if (old != null) for (UUID id : old) {
            Seated s = SEATED.get(id);
            if (s != null && s.pos().equals(pos)) SEATED.remove(id);
        }
        List<UUID> now2 = new ArrayList<>();
        for (JjanPackets.SeatSnap s : msg.seats()) {
            SEATED.put(s.player(), new Seated(pos, s));
            now2.add(s.player());
        }
        if (!now2.isEmpty()) BY_TABLE.put(pos, now2);
    }

    /** 딸꾹질하면 잔도 움찔한다 (원작 hiccup: me.hit(0.25, 0, 1)). */
    private static void hiccups(JjanTableEntity be, JjanPackets.TableS2C msg) {
        for (JjanPackets.SeatSnap s : msg.seats()) {
            if (s.say() != 20 || s.seat() < 0 || s.seat() >= be.def().seats.size()) continue;
            long key = ((long) be.getBlockPos().hashCode() << 8) ^ s.seat();
            Long seen = HICCUPS.put(key, s.sayTick());
            if (seen == null || seen == s.sayTick()) continue;
            JjanMotion.Glass g = JjanMotion.peek(new JjanMotion.Key(be.getBlockPos(), s.seat(), s.player()));
            if (g != null) JjanMotion.hit(g, 0.25, Math.sin(be.def().seats.get(s.seat()).angle()), Math.cos(be.def().seats.get(s.seat()).angle()), be.def().seats.get(s.seat()).angle(), 0, false);
        }
    }

    public static Seated seated(UUID id) {
        return SEATED.get(id);
    }

    /** 내가 지금 짠 의자에 앉아 있는지. */
    public static boolean seated() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getVehicle() instanceof JjanSeatEntity;
    }

    public static Seated mine() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null || !seated() ? null : SEATED.get(mc.player.getUUID());
    }

    public static float intox(UUID id) {
        Float f = INTOX.get(id);
        return f == null ? 0f : f;
    }

    /** 이름표 색 (취기 단계). 말짱하면 -1. */
    public static int nameTint(UUID id) {
        int stage = JjanRules.stage(intox(id));
        return stage == 0 ? -1 : STAGE_COLORS[stage];
    }

    public static Component stageName(double level) {
        return Component.translatable("jjan.newyearcountdown.stage." + JjanRules.STAGE_KEYS[JjanRules.stage(level)]);
    }

    /** 이름 (탭 목록에 보이는 이름, 없으면 계정 이름). */
    static String nameOf(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(id);
            if (info != null) return info.getTabListDisplayName() != null ? info.getTabListDisplayName().getString() : info.getProfile().name();
        }
        Player p = mc.level == null ? null : mc.level.getPlayerByUUID(id);
        return p == null ? "?" : p.getName().getString();
    }

    public static void send(int action, int arg) {
        if (ClientPlayNetworking.canSend(JjanPackets.ActionC2S.ID)) ClientPlayNetworking.send(new JjanPackets.ActionC2S(action, arg));
    }

    // ------------------------------------------------------------------ 잔 위치

    /** 남의 잔 위치 (원작 interpolate): 0.11초 전 자리를 앞뒤 스냅숏 사이에서 잇는다. {x, y, z} 테이블 로컬, 없으면 null. */
    static double[] remote(BlockPos pos, int seat, UUID player, long nanos) {
        ArrayDeque<Stamp> h = HISTORY.get(pos);
        if (h == null || h.isEmpty()) return null;
        long rt = nanos - INTERP_NANOS;
        JjanPackets.SeatSnap a = null, b = null;
        long ta = 0, tb = 0;
        for (Iterator<Stamp> it = h.iterator(); it.hasNext(); ) {
            Stamp st = it.next();
            JjanPackets.SeatSnap s = find(st.msg(), seat, player);
            if (s == null) continue;
            if (st.nanos() <= rt) { a = s; ta = st.nanos(); }
            else { b = s; tb = st.nanos(); break; }
        }
        if (a == null && b == null) return null;
        if (a == null) return new double[]{b.x(), b.y(), b.z()};
        if (b == null) return new double[]{a.x(), a.y(), a.z()};
        double u = tb == ta ? 1 : Mth.clamp((rt - ta) / (double) (tb - ta), 0, 1);
        return new double[]{Mth.lerp(u, a.x(), b.x()), Mth.lerp(u, a.y(), b.y()), Mth.lerp(u, a.z(), b.z())};
    }

    private static JjanPackets.SeatSnap find(JjanPackets.TableS2C msg, int seat, UUID player) {
        for (JjanPackets.SeatSnap s : msg.seats()) if (s.seat() == seat && s.player().equals(player)) return s;
        return null;
    }

    /** 이 잔을 그릴 위치 (테이블 로컬, 잔 바닥): 내 잔은 물리, 남의 잔은 보간. */
    static double[] glassAt(JjanTableEntity be, JjanPackets.SeatSnap s) {
        if (isMine(be, s)) return new double[]{PHYS.x, PHYS.y, PHYS.z};
        double[] p = remote(be.getBlockPos(), s.seat(), s.player(), frameNanos == 0 ? System.nanoTime() : frameNanos);
        return p == null ? new double[]{s.x(), s.y(), s.z()} : p;
    }

    /** 이 잔이 지금 내 물리로 움직이는 내 잔인지. */
    static boolean isMine(JjanTableEntity be, JjanPackets.SeatSnap s) {
        return physLive && be.getBlockPos().equals(physTable) && s.seat() == physSeat && s.player().equals(physPlayer);
    }

    static JjanCatalog.Glass glassOf(JjanPackets.SeatSnap s) {
        JjanCatalog cat = JjanCatalog.get();
        return s.glass() >= 0 && s.glass() < cat.glasses().size() ? cat.glasses().get(s.glass()) : null;
    }

    static JjanPhysics.Dims dims(JjanCatalog.Glass g) {
        double k = JjanRules.GLASS_SCALE;
        return new JjanPhysics.Dims(g.contactR() * k, g.contactLow() * k, g.height() * k, g.contactMid() * k);
    }

    // ------------------------------------------------------------------ 잡기 (JjanTableScreen 이 부른다)

    /** 잔을 잡을 수 있는지: 술이 있고 아무 동작도 하지 않는다. */
    static boolean canHold() {
        Seated me = mine();
        return me != null && physLive && me.snap().glass() >= 0 && me.snap().action() == JjanSession.IDLE;
    }

    /** 누른 곳에서 잔을 잡는다 (원작 pointerdown: 누른 점과 잔 사이 거리를 기억해 둔다, 최대 48cm). */
    static boolean grab(double guiX, double guiY) {
        if (!canHold()) return false;
        cursorX = guiX;
        cursorY = guiY;
        grabbing = true;
        grabFresh = true;
        return true;
    }

    static void moveCursor(double guiX, double guiY) {
        cursorX = guiX;
        cursorY = guiY;
    }

    static void release() {
        grabbing = false;
    }

    static boolean holding() {
        return grabbing && canHold();
    }

    /** 커서 광선이 든 잔 높이 평면과 만나는 점 (테이블 로컬 {x, z}). 위를 보면 null. */
    private static double[] onLiftPlane(JjanTableEntity be, double guiX, double guiY) {
        double[] r = JjanCamera.ray(guiX, guiY);
        if (r == null) return null;
        double[] o = JjanLayout.toLocal(be.getBlockPos(), be.facing(), new Vec3(r[0], r[1], r[2]));
        double[] t1 = JjanLayout.toLocal(be.getBlockPos(), be.facing(), new Vec3(r[0] + r[3], r[1] + r[4], r[2] + r[5]));
        double dx = t1[0] - o[0], dy = t1[1] - o[1], dz = t1[2] - o[2];
        double plane = be.def().top + JjanRules.LIFT;
        if (dy > -1e-4) return null;
        double t = (plane - o[1]) / dy;
        if (t < 0) return null;
        return new double[]{o[0] + dx * t, o[2] + dz * t};
    }

    /** 커서 광선이 상판 위 높이 h 평면과 만나는 점 (테이블 로컬 {x, z}). 안주 접시 고르기에 쓴다. */
    static double[] onPlane(JjanTableEntity be, double guiX, double guiY, double h) {
        double[] r = JjanCamera.ray(guiX, guiY);
        if (r == null) return null;
        double[] o = JjanLayout.toLocal(be.getBlockPos(), be.facing(), new Vec3(r[0], r[1], r[2]));
        double[] t1 = JjanLayout.toLocal(be.getBlockPos(), be.facing(), new Vec3(r[0] + r[3], r[1] + r[4], r[2] + r[5]));
        double dy = t1[1] - o[1];
        if (dy > -1e-4) return null;
        double t = (be.def().top + h - o[1]) / dy;
        return t < 0 ? null : new double[]{o[0] + (t1[0] - o[0]) * t, o[2] + (t1[2] - o[2]) * t};
    }

    // ------------------------------------------------------------------ 매 프레임: 내 잔 물리

    /** 카메라를 정한 직후 프레임마다 한 번 (CameraMixin). 내 잔을 원작 물리로 움직이고 부딪힘을 알린다. */
    public static void frame() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        double dt = lastFrame == 0 ? 0 : Math.min(0.1, (now - lastFrame) / 1e9);
        lastFrame = now;
        frameNanos = now;
        frameDt = mc.isPaused() ? 0 : dt;
        JjanMotion.tick(frameDt);
        JjanMotion.prune(now, 5_000_000_000L);
        Seated me = mine();
        if (me == null || mc.level == null || !(mc.level.getBlockEntity(me.pos()) instanceof JjanTableEntity be)) {
            physLive = false;
            grabbing = false;
            return;
        }
        JjanPackets.SeatSnap s = me.snap();
        JjanTables.Def def = be.def();
        JjanCatalog.Glass glass = glassOf(s);
        if (glass == null || s.seat() < 0 || s.seat() >= def.seats.size()) {
            physLive = false;
            grabbing = false;
            return;
        }
        JjanTables.Seat seat = def.seats.get(s.seat());
        // 새 잔(주문)·자리 바뀜이면 받침에 새로 놓는다
        long serve = s.action() == JjanSession.PREPARING ? s.actionStart() : physServe;
        if (!physLive || !me.pos().equals(physTable) || physSeat != s.seat() || physGlass != s.glass() || !s.player().equals(physPlayer) || serve != physServe) {
            PHYS.reset(seat.homeX(), def.top, seat.homeZ());
            physTable = me.pos();
            physSeat = s.seat();
            physGlass = s.glass();
            physPlayer = s.player();
            physServe = serve;
            physLive = true;
            grabbing = false;
        }
        if (frameDt <= 0) return;
        boolean busy = s.action() != JjanSession.IDLE;
        boolean held = grabbing && !busy && mc.gui.screen() instanceof JjanTableScreen;
        if (grabbing && (busy || !(mc.gui.screen() instanceof JjanTableScreen))) grabbing = false;
        if (held) {
            double[] hit = onLiftPlane(be, cursorX, cursorY);
            if (hit != null) {
                if (grabFresh) {
                    // 누른 점은 들어 올릴 높이보다 낮아서 그대로 쓰면 잔이 앞으로 튄다. 잡은 자리를 기억해 둔다
                    grabOffX = PHYS.x - hit[0];
                    grabOffZ = PHYS.z - hit[1];
                    double d = Math.hypot(grabOffX, grabOffZ);
                    if (d > JjanRules.GRAB_REACH) { grabOffX *= JjanRules.GRAB_REACH / d; grabOffZ *= JjanRules.GRAB_REACH / d; }
                    grabFresh = false;
                }
                targetX = hit[0] + grabOffX;
                targetZ = hit[1] + grabOffZ;
            } else if (grabFresh) {
                targetX = PHYS.x;
                targetZ = PHYS.z;
                grabFresh = false;
            }
        }
        double t = (now % 3_600_000_000_000L) / 1e9;
        double[] w = JjanRules.heldWobble(t, intox(mc.player.getUUID()), reduced);
        List<JjanPhysics.Other> others = new ArrayList<>();
        for (JjanPackets.SeatSnap o : be.clientSnap == null ? List.<JjanPackets.SeatSnap>of() : be.clientSnap.seats()) {
            if (o.seat() == s.seat() || o.seat() < 0 || o.seat() >= def.seats.size()) continue;
            JjanCatalog.Glass og = glassOf(o);
            if (og == null || o.drink() < 0) continue;
            double[] p = remote(me.pos(), o.seat(), o.player(), now), q = remote(me.pos(), o.seat(), o.player(), now - 50_000_000L);
            if (p == null) continue;
            double vx = q == null ? 0 : (p[0] - q[0]) / 0.05, vz = q == null ? 0 : (p[2] - q[2]) / 0.05;
            JjanPhysics.Dims od = dims(og);
            others.add(new JjanPhysics.Other(o.seat(), p[0], p[1], p[2], vx, vz, od.radius(), p[1] + od.contactLow(), p[1] + od.height(),
                    o.action() == JjanSession.IDLE));
        }
        // 재떨이·시가 상자는 밀리지 않고 잔이 비켜 간다
        int prop = -100;
        for (double[] c : dev.newyear.countdown.client.cigar.CigarClient.props(Vec3.atCenterOf(be.getBlockPos()), 5)) {
            double[] l = JjanLayout.toLocal(be.getBlockPos(), be.facing(), new Vec3(c[0], c[1], c[2]));
            if (Math.abs(l[1] - def.top) < 0.12) others.add(new JjanPhysics.Other(prop--, l[0], l[1], l[2], 0, 0, c[3], l[1], l[1] + c[4], false));
        }
        List<JjanPhysics.Hit> hits = new ArrayList<>();
        PHYS.step(def, frameDt, held, targetX + w[0], targetZ + w[1], seat.homeX(), seat.homeZ(), def.top, dims(glass), others,
                busy ? new ArrayList<>() : hits);
        for (JjanPhysics.Hit hit : hits) {
            JjanPackets.SeatSnap o = null;
            for (JjanPackets.SeatSnap c : be.clientSnap.seats()) if (c.seat() == hit.seat()) o = c;
            if (o == null) continue;
            clinkFx(mc.level, be, s, o, new double[]{PHYS.x, PHYS.y, PHYS.z}, hit.strength(), hit.nx(), hit.nz(),
                    new double[]{hit.x(), hit.y(), hit.z()}, true);
            if (ClientPlayNetworking.canSend(JjanPackets.ClinkC2S.ID)) {
                ClientPlayNetworking.send(new JjanPackets.ClinkC2S(hit.seat(), (float) hit.strength(), hit.countable()));
            }
        }
    }

    // ------------------------------------------------------------------ 짠 연출 (내가 부딪힌 것, 남이 알려 온 것)

    private static long pairKey(BlockPos pos, int a, int b) {
        return ((long) pos.hashCode() << 16) ^ ((long) Math.min(a, b) << 8) ^ Math.max(a, b);
    }

    /**
     * 짠 소리·반짝임·흔들림 (원작 onLocalClink · onRemoteClink). a 는 부딪힌 쪽, (nx, nz) = a 가 밀려난 방향.
     * 재질마다 다른 소리를 잔 크기와 세기로 음높이·크기를 바꿔 낸다. 같은 쌍은 0.35초 안에 다시 울리지 않는다.
     */
    private static void clinkFx(Level level, JjanTableEntity be, JjanPackets.SeatSnap a, JjanPackets.SeatSnap b, double[] pa, double strength,
                                double nx, double nz, double[] contact, boolean local) {
        long key = pairKey(be.getBlockPos(), a.seat(), b.seat()), now = System.nanoTime();
        Long last = CLINK_MEMO.put(key, now);
        if (!local && last != null && now - last < 350_000_000L) return;
        if (CLINK_MEMO.size() > 256) CLINK_MEMO.clear();
        JjanCatalog cat = JjanCatalog.get();
        JjanCatalog.Glass ga = glassOf(a), gb = glassOf(b);
        if (ga == null || gb == null) return;
        Vec3 at = JjanLayout.toWorld(be.getBlockPos(), be.facing(), contact[0], contact[1], contact[2]);
        double size = (ga.contactR() + gb.contactR()) / 2;
        float pitch = (float) Mth.clamp(1.45 - size * 0.1, 0.75, 1.5) + (level.getRandom().nextFloat() - 0.5f) * 0.08f;
        float vol = (float) (0.35 + 0.65 * strength);
        level.playLocalSound(at.x, at.y, at.z, Jjan.clink(ga.material()), SoundSource.PLAYERS, vol, pitch, false);
        if (!gb.material().equals(ga.material())) level.playLocalSound(at.x, at.y, at.z, Jjan.clink(gb.material()), SoundSource.PLAYERS, vol * 0.7f, pitch, false);
        JjanMotion.sparks(be.getBlockPos(), level.getRandom(), contact[0], contact[1], contact[2], strength);
        JjanTables.Def def = be.def();
        shake(level, be, def, cat, a, strength * (local ? 1 : 0.8), nx, nz);
        shake(level, be, def, cat, b, strength * 0.8, -nx, -nz);
    }

    /** 한 잔이 부딪혀 흔들린다 (원작 hit): 기우뚱, 출렁, 거품·기포, 세면 테두리에서 방울. */
    private static void shake(Level level, JjanTableEntity be, JjanTables.Def def, JjanCatalog cat, JjanPackets.SeatSnap s, double strength, double nx, double nz) {
        if (s.seat() < 0 || s.seat() >= def.seats.size()) return;
        JjanCatalog.Look look = JjanFx.look(cat, s);
        JjanCatalog.Glass g = glassOf(s);
        if (look == null || g == null) return;
        double angle = def.seats.get(s.seat()).angle();
        JjanMotion.Glass m = JjanMotion.get(new JjanMotion.Key(be.getBlockPos(), s.seat(), s.player()));
        JjanMotion.hit(m, strength, nx, nz, angle, look.carb(), look.foamHeight() > 0);
        if (strength > 0.45 && s.fill() > 0.5) {
            double[] p = glassAt(be, s);
            double lv = g.level(look.fill(), s.fill()) * JjanRules.GLASS_SCALE;
            JjanMotion.splash(be.getBlockPos(), level.getRandom(), (int) Math.round(3 + strength * 8), p[0], p[1], p[2],
                    (g.rimR() - 0.5) * JjanRules.GLASS_SCALE, lv, -nx, -nz, strength, look.color() & 0xFFFFFF,
                    look.foamHeight() > 0 ? look.foamColor() & 0xFFFFFF : -1, def.top);
        }
    }

    private static void onRemoteClink(Minecraft mc, JjanPackets.ClinkS2C msg) {
        if (mc.level == null || !(mc.level.getBlockEntity(msg.pos()) instanceof JjanTableEntity be) || be.clientSnap == null) return;
        JjanPackets.SeatSnap a = null, b = null;
        for (JjanPackets.SeatSnap s : be.clientSnap.seats()) {
            if (s.seat() == msg.from()) a = s;
            if (s.seat() == msg.to()) b = s;
        }
        if (a == null || b == null) return;
        JjanCatalog.Glass ga = glassOf(a), gb = glassOf(b);
        if (ga == null || gb == null) return;
        double[] pa = glassAt(be, a), pb = glassAt(be, b);
        double dx = pb[0] - pa[0], dz = pb[2] - pa[2], d = Math.max(1e-6, Math.hypot(dx, dz));
        double nx = dx / d, nz = dz / d;
        double cy = (pa[1] + ga.contactMid() * JjanRules.GLASS_SCALE + pb[1] + gb.contactMid() * JjanRules.GLASS_SCALE) / 2;
        clinkFx(mc.level, be, a, b, pa, msg.strength(), -nx, -nz, new double[]{(pa[0] + pb[0]) / 2, cy, (pa[2] + pb[2]) / 2}, false);
    }

    // ------------------------------------------------------------------ 틱

    /** 취기에서 나온 화면 어지러움 (DrunkNauseaMixin). 앉아 있으면 원작처럼 카메라가 흔들리므로 바닐라 멀미는 쓰지 않는다. */
    public static float nausea(Object entity, float partialTicks) {
        if (nausea <= 0f && nauseaPrev <= 0f) return 0f;
        if (entity != Minecraft.getInstance().player || JjanCamera.active()) return 0f;
        return Mth.lerp(partialTicks, nauseaPrev, nausea);
    }

    /** 좌클릭: 앉아 있으면 공격·파괴를 막는다 (짠 화면이 열려 있으면 클릭은 화면이 받는다). */
    public static boolean onAttack() {
        return seated();
    }

    private static void tick(Minecraft mc) {
        JjanFx.tick(mc, SEATED.values());
        JjanAnjuFx.tick(mc, SEATED.values());
        nauseaPrev = nausea;
        float want = mc.player == null ? 0f : (float) JjanRules.nausea(intox(mc.player.getUUID()), reduced);
        nausea = want > nausea ? Math.min(want, nausea + 0.004f) : Math.max(want, nausea - 0.008f);
        if (mc.level == null) {
            if (!SEATED.isEmpty() || !HISTORY.isEmpty()) clear();
            return;
        }
        boolean seated = seated();
        if (seated != wasSeated) {
            wasSeated = seated;
            if (!seated && mc.gui.screen() instanceof JjanTableScreen) mc.gui.setScreen(null);
            // 앉아 있는 동안은 1인칭으로 둔다 (짠 시점에 내 몸이 끼지 않게). 일어나면 원래 시점으로
            if (seated) {
                if (savedCamera == null) savedCamera = mc.options.getCameraType();
                if (!savedCamera.isFirstPerson()) mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
        }
        if (seated && !mc.options.getCameraType().isFirstPerson()) mc.options.setCameraType(CameraType.FIRST_PERSON);
        // 일어난 뒤 카메라가 내 눈으로 다 돌아오면 원래 시점(3인칭 등)으로
        if (!seated && savedCamera != null && !JjanCamera.active()) {
            mc.options.setCameraType(savedCamera);
            savedCamera = null;
        }
        Seated me = mine();
        // 앉아 있는 동안은 짠 화면을 띄워 둔다 (다른 화면을 닫으면 다시 돌아온다)
        if (me != null && mc.gui.screen() == null && mc.gui.overlay() == null) mc.gui.setScreen(new JjanTableScreen());
        // 내 몸도 카메라가 보는 쪽을 본다 (둘러보면 고개가 돌아간다: 다른 사람에게 보인다)
        if (me != null && JjanCamera.active() && mc.player != null) {
            mc.player.setYRot(JjanCamera.yaw());
            mc.player.setXRot(Mth.clamp(JjanCamera.pitch(), -60f, 70f));
            mc.player.setYHeadRot(JjanCamera.yaw());
        }
        sendPose(me);
        // 멀어져서 더는 갱신되지 않는 테이블의 기록을 지운다
        if (mc.level.getGameTime() % 40 == 0 && (!BY_TABLE.isEmpty() || !HISTORY.isEmpty())) {
            for (BlockPos pos : new ArrayList<>(BY_TABLE.keySet())) {
                if (mc.level.getBlockEntity(pos) instanceof JjanTableEntity) continue;
                for (UUID id : BY_TABLE.remove(pos)) {
                    Seated s = SEATED.get(id);
                    if (s != null && s.pos().equals(pos)) SEATED.remove(id);
                }
            }
            HISTORY.keySet().removeIf(pos -> !(mc.level.getBlockEntity(pos) instanceof JjanTableEntity));
        }
    }

    /** 내 잔 자리를 초당 20회까지 알린다 (움직였거나 잡고 놓을 때, 그 밖에는 1초마다). */
    private static void sendPose(Seated me) {
        if (me == null || !physLive || me.snap().glass() < 0 || !ClientPlayNetworking.canSend(JjanPackets.PoseC2S.ID)) {
            sentX = Float.NaN;
            return;
        }
        boolean held = holding();
        float x = (float) PHYS.x, y = (float) PHYS.y, z = (float) PHYS.z;
        boolean moved = Float.isNaN(sentX) || Math.abs(x - sentX) > 0.002f || Math.abs(y - sentY) > 0.002f || Math.abs(z - sentZ) > 0.002f;
        if (!moved && held == sentHeld && --sendCountdown > 0) return;
        sendCountdown = 20;
        sentX = x;
        sentY = y;
        sentZ = z;
        sentHeld = held;
        ClientPlayNetworking.send(new JjanPackets.PoseC2S(x, y, z, held));
    }

    // ------------------------------------------------------------------ 연출 공용

    /** 마시는 동작의 진행(0..1) → 잔을 입으로 가져간 정도(0..1). (앉은 몸의 팔 자세) */
    public static float lift(float t) {
        if (t <= 0f || t >= 1f) return 0f;
        float up = Mth.clamp(t / 0.22f, 0f, 1f), down = Mth.clamp((1f - t) / 0.18f, 0f, 1f);
        float k = Math.min(up, down);
        return k * k * (3f - 2f * k);
    }

    /** 이 사람이 지금 잔을 든 정도 (0 = 내려놓음, 0.6 = 들고 있음, 1 = 입에 댐). 시가를 쥔 손이 비켜 준다. */
    public static float glassUp(Player player) {
        Seated s = SEATED.isEmpty() ? null : SEATED.get(player.getUUID());
        Minecraft mc = Minecraft.getInstance();
        if (s == null || s.snap().glass() < 0 || mc.level == null) return 0;
        JjanPackets.SeatSnap snap = s.snap();
        boolean drinking = snap.action() == JjanSession.SIPPING || snap.action() == JjanSession.CHUGGING;
        float k = drinking ? lift(progress(snap, mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true))) : 0;
        return Math.max(k, (player == mc.player ? holding() : snap.pose() == JjanSession.RAISED) ? 0.6f : 0);
    }

    public static float progress(JjanPackets.SeatSnap s, float time) {
        return s.actionLen() <= 0 ? 1f : Mth.clamp((time - s.actionStart()) / s.actionLen(), 0f, 1f);
    }

    /** 앉은 플레이어 팔 자세: 잔을 들면 오른팔을 앞으로, 마시면 입으로. */
    public static void applyPose(HumanoidModel<?> model, Player player) {
        if (SEATED.isEmpty()) return;
        Seated s = SEATED.get(player.getUUID());
        if (s == null || s.snap().glass() < 0 || !(player.getVehicle() instanceof JjanSeatEntity)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        JjanPackets.SeatSnap snap = s.snap();
        float time = mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        boolean drinking = snap.action() == JjanSession.SIPPING || snap.action() == JjanSession.CHUGGING;
        float k = drinking && !JjanFx.straw(snap) ? lift(progress(snap, time)) : 0f;
        boolean held = player == mc.player ? holding() : snap.pose() == JjanSession.RAISED;
        float raised = held ? 1f : 0f;
        if (k <= 0f && raised <= 0f) return;
        float x = Mth.lerp(k, -1.2f * raised, -2.05f), y = Mth.lerp(k, -0.12f * raised, -0.45f);
        model.rightArm.xRot = x;
        model.rightArm.yRot = y;
        model.rightArm.zRot = 0f;
        if (snap.action() == JjanSession.CHUGGING) model.head.xRot -= 0.4f * k;
    }

    /** 얼음 든 잔을 세게 흔들면 달그락 (원작 rattle). 렌더러가 내 잔의 움직임을 보고 부른다. */
    static void rattle(Level level, Vec3 at, double accel) {
        level.playLocalSound(at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_STEP, SoundSource.PLAYERS,
                (float) Mth.clamp((accel / JjanRules.CM - 1000) / 3000, 0.2, 0.8) * 0.5f, 1.5f + level.getRandom().nextFloat() * 0.4f, false);
    }
}
