package dev.newyear.countdown.casino;

import dev.newyear.countdown.ai.AiConfig;
import dev.newyear.countdown.ai.Josa;
import dev.newyear.countdown.ai.WishEngine;
import dev.newyear.countdown.ai.ui.UiService;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * 파산 구제: 놀다가 칩을 다 잃은 사람에게 첫눈이 말을 걸고 네더라이트 칩 {@link #CHIPS} 개를 준다. 한 사람에 평생 한 번.
 * 정해진 대사만 하고 AI 는 부르지 않는다. 대사는 소원 창에 뜨고, 거기서 [수령] 을 눌러야({@link #claim}) 칩을 받는다.
 * 창이 없는 클라이언트에는 채팅으로 말하고 바로 건넨다.
 *
 * <p>칩을 잃거나 쓸 때마다({@link #check}) 그 사람을 지켜보기 시작해, 판돈·맡긴 칩·안 긁은 복권까지 다 없어진 채로 {@link #SETTLE} 초가 지나면
 * 대사를 시작한다. 도중에 나가면 다음에 들어왔을 때 처음부터 다시 한다. 칩을 내민 뒤에는 받을 때까지 언제까지나 기다린다.
 */
public final class CasinoRescue {
    /** 주는 네더라이트 칩 개수 (2,000칩). */
    public static final int CHIPS = 4;
    /** 주는 칩: 네더라이트. */
    static final int GIFT_TIER = 4;
    /** 남은 칩이 이보다 적으면 빈털터리로 본다 (금 칩 한 개). */
    static final long BROKE = 25;
    /** 계정의 구제 상태: 아직, 대사 중, 받음, 칩을 내밀고 기다리는 중. */
    static final int NONE = 0, TALKING = 1, DONE = 2, OFFERED = 3;
    private static final int SETTLE = 3;
    /** 칩을 내밀기까지의 대사(1–3)가 나오는 초, 칩을 내미는 초, 받은 뒤 마지막 대사까지의 초. */
    private static final int[] LINES = {0, 4, 8};
    private static final int OFFER_AT = 10, LAST_AFTER = 3;
    /** 창에 띄우는 것: 대사는 1–4 (4 는 받은 뒤), 0 = 칩을 건넸다는 글, 5 = 수령 버튼. */
    public static final int GIFT_TEXT = 0, FIRST_LINE = 1, LAST_LINE = 4, OFFER = 5;

    enum State { NO, WAIT, YES }

    private static final class Watch {
        int broke;
        /** 대사를 시작한 뒤 지난 초, -1 = 아직. */
        int talk = -1;
        /** 받은 뒤 마지막 대사까지 남은 초, 0 = 해당 없음. */
        int last;
    }

    private static final Map<UUID, Watch> WATCHED = new HashMap<>();
    private static final Set<ChipHolder> TABLES = ConcurrentHashMap.newKeySet();

    private CasinoRescue() {}

    static void init() {
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, level) -> {
            if (be instanceof ChipHolder t) TABLES.add(t);
        });
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((be, level) -> {
            if (be instanceof ChipHolder t) TABLES.remove(t);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            WATCHED.clear();
            TABLES.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!WATCHED.isEmpty() && server.getTickCount() % 20 == 0) second(server);
        });
    }

    /** 칩을 잃거나 썼다: 빈털터리가 됐는지 지켜본다. */
    static void check(MinecraftServer server, UUID id) {
        int r = CasinoData.get(server).account(id).rescue;
        if (r == NONE || r == TALKING) WATCHED.computeIfAbsent(id, k -> new Watch());
    }

    /** 접속했다: 대사 도중에 나갔거나, 칩을 아직 안 받았거나, 카지노에서 잃은 채로 빈손인 사람이면 지켜본다. */
    static void joined(MinecraftServer server, UUID id) {
        CasinoData.Account a = CasinoData.get(server).account(id);
        WATCHED.remove(id);
        if (a.rescue == OFFERED) WATCHED.put(id, new Watch());
        else if (a.rescue == TALKING || a.net() < 0) check(server, id);
    }

    /** carried = 몸에 지닌 칩과 보관함의 칩, staked = 테이블에 올라가 있는 칩, busy = 안 긁은 복권이 있거나 창을 열어 두어 아직 알 수 없다. */
    static State state(CasinoData.Account a, long carried, long staked, boolean busy) {
        // 무료 칩을 아직 안 받았으면 파산이 아니다
        if (a.rescue == DONE || a.rescue == OFFERED || a.rounds == 0 || !a.starter || carried >= BROKE) return State.NO;
        return busy || staked > 0 || a.pending > 0 || a.wishHold > 0 ? State.WAIT : State.YES;
    }

    private static State state(MinecraftServer server, ServerPlayer p) {
        CasinoData.Account a = CasinoData.get(server).account(p.getUUID());
        boolean busy = p.containerMenu != p.inventoryMenu || !p.isAlive() || p.isSpectator();
        long carried = chips(p.getInventory()) + chips(p.getEnderChestInventory()) + chips(p.containerMenu.getCarried()) + a.pouchValue(), staked = 0;
        for (int i = 0; i < p.getInventory().getContainerSize() && !busy; i++) {
            LotteryTicketItem.Data t = LotteryTicketItem.read(p.getInventory().getItem(i));
            busy = t != null && !(t.done() && t.prize() == 0);
        }
        for (ChipHolder t : TABLES) staked += t.chipsOf(p.getUUID());
        return state(a, carried, staked, busy);
    }

    private static long chips(Container c) {
        long v = 0;
        for (int i = 0; i < c.getContainerSize(); i++) v += chips(c.getItem(i));
        return v;
    }

    /** 칩의 값. 셜커 상자와 꾸러미 속까지 센다. */
    private static long chips(ItemStack s) {
        if (s.isEmpty()) return 0;
        int tier = Casino.tierOf(s);
        if (tier >= 0) return (long) CasinoChips.VALUES[tier] * s.getCount();
        long v = 0;
        var box = s.get(DataComponents.CONTAINER);
        if (box != null) for (ItemStack in : box.nonEmptyItemCopyStream().toList()) v += chips(in);
        var bundle = s.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) for (ItemStack in : bundle.itemCopies().toList()) v += chips(in);
        return v;
    }

    private static void second(MinecraftServer server) {
        for (Iterator<Map.Entry<UUID, Watch>> it = WATCHED.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Watch> e = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            Watch w = e.getValue();
            if (p == null) {
                it.remove();
            } else if (w.last > 0) {
                if (--w.last > 0) continue;
                say(p, LAST_LINE);
                it.remove();
            } else if (w.talk < 0 && CasinoData.get(server).account(e.getKey()).rescue == OFFERED) {
                // 안 받고 나갔던 사람: 하던 말과 버튼을 창에 되돌려 놓는다
                it.remove();
                if (window(p)) {
                    for (int i = FIRST_LINE; i < LAST_LINE; i++) WishEngine.get().ui().rescueLine(p, i, true);
                    WishEngine.get().ui().rescueLine(p, OFFER, true);
                } else gift(server, p);
            } else if (w.talk < 0) {
                switch (state(server, p)) {
                    case NO -> it.remove();
                    case WAIT -> w.broke = 0;
                    case YES -> {
                        if (++w.broke < SETTLE) break;
                        set(server, p, TALKING);
                        w.talk = 0;
                        talk(p, 0);
                    }
                }
            } else {
                talk(p, ++w.talk);
                if (w.talk < OFFER_AT) continue;
                if (window(p)) {
                    it.remove();
                    set(server, p, OFFERED);
                    WishEngine.get().ui().rescueLine(p, OFFER, false);
                } else {
                    gift(server, p);
                    w.last = LAST_AFTER;
                }
            }
        }
    }

    private static void set(MinecraftServer server, ServerPlayer p, int rescue) {
        CasinoData data = CasinoData.get(server);
        data.account(p.getUUID()).rescue = rescue;
        data.touch();
    }

    private static void talk(ServerPlayer p, int second) {
        for (int i = 0; i < LINES.length; i++) if (LINES[i] == second) say(p, FIRST_LINE + i);
    }

    private static void say(ServerPlayer p, int step) {
        show(p, step);
        CasinoTableEntity.notify(p, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8f, 1.4f);
    }

    /** 소원 창의 [수령] 을 눌렀다. */
    public static void claim(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        if (CasinoData.get(server).account(p.getUUID()).rescue != OFFERED) return;
        gift(server, p);
        Watch w = new Watch();
        w.last = LAST_AFTER;
        WATCHED.put(p.getUUID(), w);
    }

    /** 창에 띄우는 글. 클라이언트도 쓴다. */
    public static Component text(int step, String spirit) {
        if (step >= FIRST_LINE && step <= LAST_LINE) return Component.translatable("wish.newyearcountdown.rescue." + step);
        int top = GIFT_TIER;
        String value = CasinoChips.format((long) CHIPS * CasinoChips.VALUES[top]);
        return step == OFFER ? Component.translatable("casino.newyearcountdown.rescue.offer", Casino.chipName(top), CHIPS, value)
                : Component.translatable("casino.newyearcountdown.rescue", Josa.iGa(spirit), Casino.chipName(top), CHIPS, value);
    }

    private static boolean window(ServerPlayer p) {
        WishEngine e = WishEngine.get();
        return e != null && e.ui().hasModClient(p);
    }

    private static void show(ServerPlayer p, int step) {
        if (window(p)) {
            WishEngine.get().ui().rescueLine(p, step, false);
            return;
        }
        var text = text(step, AiConfig.get().spiritName).copy();
        p.sendSystemMessage(step == GIFT_TEXT ? text.withStyle(ChatFormatting.AQUA) : UiService.spiritPrefix().append(text.withStyle(ChatFormatting.WHITE)));
    }

    private static void gift(MinecraftServer server, ServerPlayer p) {
        if (CasinoData.get(server).account(p.getUUID()).rescue == DONE) return;
        set(server, p, DONE);
        CasinoBank.give(p, Casino.chip(GIFT_TIER), CHIPS);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), Casino.CHIP, SoundSource.PLAYERS, 0.9f, 0.9f);
        show(p, GIFT_TEXT);
    }
}
