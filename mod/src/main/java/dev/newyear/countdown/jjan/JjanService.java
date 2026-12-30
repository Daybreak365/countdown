package dev.newyear.countdown.jjan;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/**
 * 짠 서비스: 플레이어 ↔ 테이블·세션 연결, 행동 요청 처리(GUI·명령어 공통), 취기 시간 감소·딸꾹질·동기화, 프로필 저장.
 * 모든 호출은 서버 스레드에서 일어난다(패킷 수신도 Fabric 이 서버 스레드로 넘긴다).
 */
public final class JjanService {
    public record Ref(JjanTableEntity table, JjanSession session) {}

    private static final Map<UUID, Ref> SESSIONS = new HashMap<>();
    /** 온라인 플레이어의 취기 {목표, 표시}. */
    private static final Map<UUID, double[]> INTOX = new HashMap<>();
    private static final Set<JjanTableEntity> TABLES = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<UUID, Double> SAVED = new HashMap<>();
    /** 앉은뱅이술: 다리가 풀려 일어날 수 없는 마지막 게임 틱, 그리고 마지막으로 알려 준 틱. */
    private static final Map<UUID, Long> LEGS = new HashMap<>();
    private static final Map<UUID, Long> LEGS_NOTICE = new HashMap<>();
    /** 취기 효과 시간의 여유(틱): 이만큼 길게 붙이고, 이보다 많이 어긋날 때만 고친다. 효과가 저절로 끝나기 전에 늘 다시 맞춘다. */
    private static final int EFFECT_SLACK = 60;
    /** 이 서비스가 취기 효과를 붙이고 떼는 중 (그때 지워지는 효과는 술을 깨게 하지 않는다). */
    private static boolean syncingEffects;

    private JjanService() {}

    // ------------------------------------------------------------------ 연결

    static void register(ServerPlayer p, JjanTableEntity be, JjanSession ses) {
        SESSIONS.put(p.getUUID(), new Ref(be, ses));
    }

    static void unregister(UUID id, JjanTableEntity be) {
        Ref r = SESSIONS.get(id);
        if (r != null && r.table() == be) SESSIONS.remove(id);
    }

    public static Ref ref(UUID id) {
        return SESSIONS.get(id);
    }

    static void track(JjanTableEntity be) {
        TABLES.add(be);
    }

    static void forget(JjanTableEntity be) {
        TABLES.remove(be);
    }

    public static List<JjanTableEntity> tables() {
        List<JjanTableEntity> out = new ArrayList<>();
        for (JjanTableEntity t : TABLES) if (!t.isRemoved()) out.add(t);
        return out;
    }

    /** 의자에서 내렸다(Shift·사망·텔레포트·접속 종료·철거 등 모든 경로). 위치는 바닐라 내리기가 이미 정했다. */
    static void onDismounted(ServerPlayer p, JjanSeatEntity seat) {
        Ref r = SESSIONS.get(p.getUUID());
        if (r != null && r.table().owns(seat)) r.table().close(r.session(), false);
    }

    // ------------------------------------------------------------------ 행동 (GUI·명령어가 같은 경로)

    public static boolean action(ServerPlayer p, int action, int arg) {
        Ref r = SESSIONS.get(p.getUUID());
        if (r == null) {
            if (action != JjanPackets.MENU_CLOSED) p.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.not_seated").withStyle(ChatFormatting.GRAY));
            return false;
        }
        JjanTableEntity t = r.table();
        JjanSession s = r.session();
        switch (action) {
            case JjanPackets.MENU -> t.openMenu(p, s);
            case JjanPackets.SELECT -> {
                if (s.busy()) p.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.busy").withStyle(ChatFormatting.GRAY));
                else t.openSelect(p, s);
            }
            case JjanPackets.SIP -> t.drink(p, s, false);
            case JjanPackets.SHOT -> t.drink(p, s, true);
            case JjanPackets.REFILL -> t.refill(p, s);
            case JjanPackets.EAT -> t.eat(p, s, arg);
            case JjanPackets.ANJU -> t.chooseAnju(s, arg);
            case JjanPackets.LEAVE -> {
                if (legsLocked(p)) legsNotice(p);
                else p.stopRiding();
            }
            case JjanPackets.SHARE -> t.share(p, s, arg);
            default -> { }
        }
        return true;
    }

    /** 내 잔의 자리 (클라이언트 물리). 앉아 있지 않으면 무시한다. */
    public static void pose(ServerPlayer p, double x, double y, double z, boolean held) {
        Ref r = SESSIONS.get(p.getUUID());
        if (r != null) r.table().pose(r.session(), x, y, z, held);
    }

    /** 내 잔이 seat 자리 잔과 부딪혔다는 알림. 앉아 있지 않으면 무시한다. */
    public static void clink(ServerPlayer p, int seat, double strength, boolean countable) {
        Ref r = SESSIONS.get(p.getUUID());
        if (r != null) r.table().clinked(p, r.session(), seat, strength, countable);
    }

    public static void order(ServerPlayer p, String drinkId, String variantId, String glassId) {
        Ref r = SESSIONS.get(p.getUUID());
        if (r == null) return;
        JjanCatalog cat = JjanCatalog.get();
        JjanCatalog.Drink d = cat.drink(drinkId);
        JjanCatalog.Glass g = cat.glass(glassId);
        if (d == null || g == null || g.hidden()) {
            p.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.bad_order").withStyle(ChatFormatting.RED));
            return;
        }
        JjanCatalog.Variant v = d.variant(variantId);
        if (variantId != null && !variantId.isEmpty() && v == null) {
            p.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.bad_order").withStyle(ChatFormatting.RED));
            return;
        }
        r.table().order(p, r.session(), d, v, g);
    }

    // ------------------------------------------------------------------ 취기

    static void addAlcohol(ServerPlayer p, double alcoholMl, double consumedMl) {
        double[] v = INTOX.computeIfAbsent(p.getUUID(), k -> new double[2]);
        if (p.getRandom().nextDouble() < JjanRules.blackoutChance(v[1], alcoholMl)) JjanBlackout.due(p);
        v[0] = JjanRules.addIntox(v[0], alcoholMl);
        JjanData data = JjanData.get(p.level().getServer());
        JjanData.Profile pr = data.profile(p.getUUID());
        pr.consumedMl += consumedMl;
        pr.target = v[0];
        pr.updatedAt = System.currentTimeMillis();
        data.touch();
    }

    /** 짠 테이블에서 마시거나 만드는 중인지. */
    static boolean busy(ServerPlayer p) {
        Ref r = SESSIONS.get(p.getUUID());
        return r != null && r.session().busy();
    }

    public static double displayed(UUID id) {
        double[] v = INTOX.get(id);
        return v == null ? 0 : v[1];
    }

    public static double target(UUID id) {
        double[] v = INTOX.get(id);
        return v == null ? 0 : v[0];
    }

    /** 꿀물·헛개수·숙취해소 음료: 마신 비율만큼 취기 목표를 내린다. 표시값은 원래처럼 천천히 따라 내려간다. */
    static void relieve(ServerPlayer p, double relief, double drankFraction) {
        double[] v = INTOX.get(p.getUUID());
        if (v == null || v[0] <= 0) return;
        double before = v[0];
        v[0] = JjanRules.relieve(v[0], relief, drankFraction);
        if (v[0] >= before) return;
        save(p.level().getServer(), p.getUUID());
        p.sendOverlayMessage(Component.translatable(v[0] <= 0 ? "jjan.newyearcountdown.relief_all" : "jjan.newyearcountdown.relief")
                .withStyle(ChatFormatting.GREEN));
    }

    // ------------------------------------------------------------------ 앉은뱅이술

    /** 남은 "다리 풀림" 시간(초). */
    static double legsLeft(ServerPlayer p) {
        Long until = LEGS.get(p.getUUID());
        return until == null ? 0 : Math.max(0, (until - p.level().getGameTime()) / 20.0);
    }

    /** 앉은뱅이술을 drankFraction 만큼 마셨다: 그만큼 더 오래 일어날 수 없다. */
    static void addLegs(ServerPlayer p, double drankFraction) {
        double left = JjanRules.legsAfter(legsLeft(p), drankFraction);
        if (left <= 0) return;
        LEGS.put(p.getUUID(), p.level().getGameTime() + Math.round(left * 20));
        p.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.legs_warn", (int) Math.ceil(left)).withStyle(ChatFormatting.GOLD));
    }

    /** 짠 의자에 앉아 있고 다리가 풀린 동안은 일어날 수 없다 (Shift·일어나기 버튼. 사망·텔레포트·접속 종료는 막지 않는다). */
    public static boolean legsLocked(net.minecraft.world.entity.player.Player p) {
        if (!(p instanceof ServerPlayer sp) || !(sp.getVehicle() instanceof JjanSeatEntity)) return false;
        Long until = LEGS.get(sp.getUUID());
        if (until == null) return false;
        if (sp.level().getGameTime() >= until) {
            LEGS.remove(sp.getUUID());
            return false;
        }
        return true;
    }

    /** "다리가 풀렸다" 안내 (Shift 를 누르고 있으면 매 틱 불리므로 0.5초에 한 번만). */
    public static void legsNotice(net.minecraft.world.entity.player.Player p) {
        if (!(p instanceof ServerPlayer sp)) return;
        long now = sp.level().getGameTime();
        Long last = LEGS_NOTICE.get(sp.getUUID());
        if (last != null && now - last < 10 && now >= last) return;
        LEGS_NOTICE.put(sp.getUUID(), now);
        sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.legs_locked", (int) Math.ceil(legsLeft(sp))).withStyle(ChatFormatting.GOLD));
    }

    static void addClink(MinecraftServer server, UUID id) {
        JjanData data = JjanData.get(server);
        data.profile(id).totalClinks++;
        data.touch();
    }

    /** 접속: 오프라인으로 지난 시간만큼 깬 값으로 시작한다(시계가 뒤로 갔으면 깎지 않는다). */
    public static void join(ServerPlayer p) {
        JjanData.Profile pr = JjanData.get(p.level().getServer()).profile(p.getUUID());
        long now = System.currentTimeMillis();
        double t = pr.updatedAt > 0 ? JjanRules.decay(pr.target, (now - pr.updatedAt) / 1000.0) : pr.target;
        if (t > 0) INTOX.put(p.getUUID(), new double[]{t, t});
        SAVED.put(p.getUUID(), t);
    }

    /** 접속 종료: 자리 반환(바로), 취기 저장. 재접속해도 다시 앉히지 않는다. */
    public static void disconnect(ServerPlayer p) {
        Ref r = SESSIONS.get(p.getUUID());
        if (r != null) r.table().close(r.session(), false);
        save(p.level().getServer(), p.getUUID());
        INTOX.remove(p.getUUID());
        SAVED.remove(p.getUUID());
        LEGS.remove(p.getUUID());
        LEGS_NOTICE.remove(p.getUUID());
        JjanBlackout.forget(p.getUUID());
    }

    private static void save(MinecraftServer server, UUID id) {
        double[] v = INTOX.get(id);
        JjanData data = JjanData.get(server);
        JjanData.Profile pr = data.profile(id);
        double t = v == null ? 0 : v[0];
        pr.target = t;
        pr.updatedAt = System.currentTimeMillis();
        SAVED.put(id, t);
        data.touch();
    }

    public static void stopAll(MinecraftServer server) {
        for (JjanTableEntity t : tables()) t.closeAll();
        for (UUID id : new ArrayList<>(INTOX.keySet())) save(server, id);
        SESSIONS.clear();
        INTOX.clear();
        SAVED.clear();
        LEGS.clear();
        LEGS_NOTICE.clear();
        JjanBlackout.clear();
        TABLES.clear();
    }

    public static void setReduced(ServerPlayer p, boolean reduced) {
        JjanData data = JjanData.get(p.level().getServer());
        data.profile(p.getUUID()).reduced = reduced;
        data.touch();
    }

    // ------------------------------------------------------------------ 취기 상태 효과

    /**
     * 지금 단계의 효과 하나만 붙어 있게 맞춘다. 시간은 그 단계가 끝날 때까지(+ 여유 3초).
     * 효과는 매 틱 바닐라가 줄이고 취기도 같은 빠르기로 깨므로, 술을 더 마셨거나 단계가 바뀌었을 때만 다시 붙는다.
     */
    static void syncEffect(ServerPlayer p) {
        double shown = displayed(p.getUUID()), target = target(p.getUUID());
        int stage = JjanRules.stage(shown);
        syncingEffects = true;
        try {
            for (int s = 1; s < JjanRules.STAGE_KEYS.length; s++) {
                Holder<MobEffect> effect = Jjan.drunkEffect(s);
                MobEffectInstance cur = p.getEffect(effect);
                if (s != stage) {
                    if (cur != null) p.removeEffect(effect);
                    continue;
                }
                int want = (int) Math.ceil(JjanRules.stageSecondsLeft(shown, target) * 20) + EFFECT_SLACK;
                if (cur != null && Math.abs(cur.getDuration() - want) <= EFFECT_SLACK) continue;
                if (cur != null && cur.getDuration() > want) p.removeEffect(effect);   // 바닐라는 더 짧은 시간으로 덮어쓰지 않는다
                p.addEffect(new MobEffectInstance(effect, want, 0, false, false, true));
            }
        } finally {
            syncingEffects = false;
        }
    }

    /**
     * 취기 효과가 지워졌다. 이 서비스가 뗀 것이나 시간이 다 된 것이 아니면(우유, /effect clear, 불사의 토템 …) 술이 확 깬다.
     */
    static void effectRemoved(MobEffectInstance instance, LivingEntity entity) {
        if (syncingEffects || !(entity instanceof ServerPlayer p) || instance.getDuration() <= 0) return;
        if (Jjan.drunkStage(instance.getEffect()) == 0) return;
        soberUp(p);
    }

    /** 취기를 0으로: 저장하고, 남은 단계 효과를 떼고, 모두의 화면(흔들림·이름표 색)에 바로 알린다. */
    public static void soberUp(ServerPlayer p) {
        double[] v = INTOX.get(p.getUUID());
        if (v == null || (v[0] <= 0 && v[1] <= 0)) return;
        v[0] = 0;
        v[1] = 0;
        MinecraftServer server = p.level().getServer();
        save(server, p.getUUID());
        syncEffect(p);
        broadcastIntox(server);
        p.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.sobered"));
    }

    /** 모든 접속자에게 취한 사람들의 취기 표시값과 받는 사람의 효과 줄이기 설정을 보낸다. */
    private static void broadcastIntox(MinecraftServer server) {
        List<UUID> ids = new ArrayList<>();
        List<Float> levels = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            double shown = displayed(p.getUUID());
            if (shown > 0.005) {
                ids.add(p.getUUID());
                levels.add((float) shown);
            }
        }
        JjanData data = JjanData.get(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(p, new JjanPackets.IntoxS2C(ids, levels, data.profile(p.getUUID()).reduced));
        }
    }

    /** 매 틱: 목표는 초당 0.0035 씩 줄고, 표시값은 목표를 따라간다. 1초마다 딸꾹질·이름표 색 동기화·취기 효과·저장 표시. */
    public static void tick(MinecraftServer server) {
        double dt = 1.0 / 20.0;
        for (Map.Entry<UUID, double[]> e : INTOX.entrySet()) {
            double[] v = e.getValue();
            v[0] = JjanRules.decay(v[0], dt);
            v[1] = JjanRules.approachDisplayed(v[1], v[0], dt);
        }
        JjanBlackout.tick(server);
        if (server.getTickCount() % 20 != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            double shown = displayed(p.getUUID());
            syncEffect(p);
            // 딸꾹질: 원본 기준 표시값 0.5 초과에서 가끔
            if (shown > 0.5 && p.getRandom().nextFloat() < 0.08f) {
                p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), Jjan.HICCUP, SoundSource.PLAYERS, 1.0f, 0.92f + p.getRandom().nextFloat() * 0.16f);
                Ref r = SESSIONS.get(p.getUUID());
                if (r != null) r.table().say(r.session(), 20);
            }
            // 크게 바뀌었으면 저장 표시 (정상 종료·주기 저장은 기존 월드 저장을 따른다)
            Double last = SAVED.get(p.getUUID());
            if (last == null || Math.abs(last - target(p.getUUID())) > 0.02) save(server, p.getUUID());
        }
        INTOX.entrySet().removeIf(e -> e.getValue()[0] <= 0 && e.getValue()[1] <= 0 && server.getPlayerList().getPlayer(e.getKey()) == null);
        broadcastIntox(server);
    }
}
