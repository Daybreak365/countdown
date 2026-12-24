package dev.newyear.countdown.jjan;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 짠 테이블 인스턴스(TableInstance): 자리 점유, 자리별 세션, 잔 위치 받기·짠 확정, 주변 동기화.
 * 서버가 좌석·잔량·음주·취기·짠 횟수를 확정한다. 잔은 원작처럼 각자의 클라이언트가 물리로 움직여 위치를 알려 오고,
 * 부딪힘도 움직인 쪽이 알아내 알려 온다. 서버는 그것이 그럴듯한지 보고(JjanClinks) 소리를 퍼뜨리고 횟수를 센다.
 * 같은 정의를 여러 번 설치해도 각자 독립이고, 다른 테이블의 잔과는 부딪히지 않는다.
 * 자리·세션은 저장하지 않는다(재시작하면 빈 테이블). 취기·선호·누적 짠 횟수는 JjanData 에 남는다.
 */
public class JjanTableEntity extends BlockEntity {
    /** 탄 플레이어의 발 위치는 좌석 엔티티보다 이만큼 아래다 (바닐라 Avatar 탑승 부착점 0.6: 엉덩이가 좌석 높이에 온다). */
    public static final double SIT_DROP = 0.6;
    /** 잔이 오를 수 있는 높이 (상판 위, 블록): 든 높이에 출렁임 여유. */
    public static final double MAX_LIFT = JjanRules.LIFT + 0.6;

    private final JjanSession[] seats;
    private final JjanSeatEntity[] seatEntities;
    private final Map<Long, JjanClinks.Pair> pairs = new HashMap<>();
    private long lastSync = Long.MIN_VALUE / 2;
    private boolean dirty;
    private long clinkId;
    private int clinkTotal;

    /** 클라이언트: 받은 스냅숏 (가장 최근 것). 자리별 위치 보간은 JjanClient 가 따로 쌓아 둔다. */
    public JjanPackets.TableS2C clientSnap;

    public JjanTableEntity(BlockPos pos, BlockState state) {
        super(Jjan.TABLE_BE, pos, state);
        int cap = state.getBlock() instanceof JjanTableBlock b ? b.def.capacity : 16;
        seats = new JjanSession[cap];
        seatEntities = new JjanSeatEntity[cap];
    }

    public JjanTables.Def def() {
        return ((JjanTableBlock) getBlockState().getBlock()).def;
    }

    public Direction facing() {
        return getBlockState().getValue(JjanTableBlock.FACING);
    }

    public int occupied() {
        int n = 0;
        for (JjanSession s : seats) if (s != null) n++;
        return n;
    }

    public int clinkTotal() {
        return clinkTotal;
    }

    JjanSession seatSession(int i) {
        return i >= 0 && i < seats.length ? seats[i] : null;
    }

    boolean owns(JjanSeatEntity e) {
        int i = e.seat();
        return i >= 0 && i < seatEntities.length && seatEntities[i] == e && seats[i] != null;
    }

    Vec3 local(double x, double y, double z) {
        return JjanLayout.toWorld(worldPosition, facing(), x, y, z);
    }

    // ------------------------------------------------------------------ 상호작용

    /** 우클릭: 빈 의자면 앉고, 앉아 있으면 자기 잔 받침으로 개인 메뉴. */
    void interact(ServerPlayer sp, Vec3 hit) {
        if (!(level instanceof ServerLevel)) return;
        JjanTables.Def def = def();
        double[] l = JjanLayout.toLocal(worldPosition, facing(), hit);
        JjanService.Ref mine = JjanService.ref(sp.getUUID());
        if (mine != null && mine.table() == this) {
            int c = def.coasterAt(l[0], l[2]);
            if (c == mine.session().seat && l[1] >= def.top - 0.25) {
                openMenu(sp, mine.session());
            } else if (c >= 0) {
                sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.not_your_coaster").withStyle(ChatFormatting.GRAY));
            } else {
                sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.coaster_hint").withStyle(ChatFormatting.GRAY));
            }
            return;
        }
        if (mine != null) {
            sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.leave_first").withStyle(ChatFormatting.GRAY));
            return;
        }
        int s = def.seatAt(l[0], l[2]);
        if (s >= 0 && l[1] < def.seats.get(s).seatTop() + 0.7) {
            sit(sp, s);
        } else {
            sp.sendOverlayMessage(Component.translatable(occupied() >= def.capacity ? "jjan.newyearcountdown.full" : "jjan.newyearcountdown.sit_hint",
                    Component.translatable("jjan.newyearcountdown.table." + def.id), occupied(), def.capacity).withStyle(ChatFormatting.GOLD));
        }
    }

    /** 자리 예약 → 좌석 엔티티 → 탑승 → 세션 생성. 실패하면 되돌린다. 같은 자리를 동시에 누르면 먼저 확정한 한 명만 앉는다. */
    void sit(ServerPlayer sp, int s) {
        if (!(level instanceof ServerLevel sw)) return;
        if (seats[s] != null) {
            sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.taken").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (sp.isPassenger() || sp.isSleeping() || sp.isSpectator() || !sp.isAlive()) {
            sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.cannot_sit").withStyle(ChatFormatting.GRAY));
            return;
        }
        JjanTables.Seat seat = def().seats.get(s);
        JjanSession ses = new JjanSession(sp.getUUID(), s, sw.getRandom().nextLong());
        seats[s] = ses;   // 예약
        Vec3 at = local(seat.chairX(), seat.seatTop() + 0.01, seat.chairZ());
        float yaw = JjanLayout.worldYaw(facing(), seat.lookYaw());
        JjanSeatEntity e = new JjanSeatEntity(Jjan.SEAT, sw);
        e.setPos(at.x, at.y, at.z);
        e.setYRot(yaw);
        e.bind(worldPosition, s, sp.position());
        seatEntities[s] = e;
        if (!sw.addFreshEntity(e) || !sp.startRiding(e, true, true)) {
            seats[s] = null;
            seatEntities[s] = null;
            e.discard();
            sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.cannot_sit").withStyle(ChatFormatting.GRAY));
            return;
        }
        JjanService.register(sp, this, ses);
        sp.forceSetRotation(yaw, false, 25f, false);
        home(ses);
        dirty = true;
        openSelect(sp, ses);
    }

    /**
     * 퇴석 정리 (모든 경로가 여기로 모인다): 세션 무효화 → 메뉴 닫기 → 동작 취소 → 잔 정리 → 점유 해제 → 탑승 해제.
     * dismount 가 true 면 플레이어를 의자에서 내린다(바닐라 내리기 위치 = 안전한 출구). 이미 내린 경우(사망·텔레포트 등)는 위치를 건드리지 않는다.
     */
    void close(JjanSession ses, boolean dismount) {
        if (ses == null || ses.state >= JjanSession.LEAVING) return;
        ses.state = JjanSession.LEAVING;
        JjanService.unregister(ses.player, this);
        ServerPlayer p = level == null || level.getServer() == null ? null : level.getServer().getPlayerList().getPlayer(ses.player);
        if (p != null) ServerPlayNetworking.send(p, new JjanPackets.CloseS2C(0));
        ses.action = JjanSession.IDLE;
        ses.actionId++;
        if (seats[ses.seat] == ses) seats[ses.seat] = null;
        JjanSeatEntity e = seatEntities[ses.seat];
        seatEntities[ses.seat] = null;
        if (occupied() == 0) pairs.clear();
        ses.state = JjanSession.CLOSED;
        if (e != null) {
            if (dismount && p != null && p.getVehicle() == e) p.stopRiding();
            e.ejectPassengers();
            e.retire();   // 다음 틱에 스스로 사라진다 (같은 틱에 지우면 클라이언트가 이미 없는 좌석의 탑승 갱신을 받아 경고를 남긴다)
        }
        dirty = true;
    }

    /** 테이블 철거·언로드: 앉은 사람을 모두 일으킨다. */
    void closeAll() {
        for (JjanSession s : seats) if (s != null) close(s, true);
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide()) closeAll();
        JjanService.forget(this);
        super.setRemoved();
    }

    /** 일어날 자리: 출구 후보 중 플레이어가 서 있을 공간이 빈 첫 곳. */
    Vec3 safeExit(int seatIndex, LivingEntity who) {
        if (level == null || seatIndex < 0 || seatIndex >= def().seats.size()) return null;
        for (double[] ex : def().seats.get(seatIndex).exits()) {
            for (double dy : new double[]{0, 1}) {
                Vec3 at = local(ex[0], dy, ex[1]);
                AABB box = who.getDimensions(Pose.STANDING).makeBoundingBox(at.x, at.y, at.z).deflate(0.02);
                if (level.noCollision(who, box)) return at;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ 행동

    void openMenu(ServerPlayer sp, JjanSession ses) {
        ServerPlayNetworking.send(sp, new JjanPackets.OpenS2C(worldPosition, ses.seat, 1, "", "", ""));
    }

    void openSelect(ServerPlayer sp, JjanSession ses) {
        String d, v, g;
        if (ses.ordered) {
            d = ses.drink.id(); v = ses.variant == null ? "" : ses.variant.id(); g = ses.glass.id();
        } else {
            JjanData.Profile pr = JjanData.get(sp.level().getServer()).profile(sp.getUUID());
            d = pr.drink; v = pr.variant; g = pr.glass;
        }
        ServerPlayNetworking.send(sp, new JjanPackets.OpenS2C(worldPosition, ses.seat, 0, d, v, g));
    }

    /** 술값(카지노 칩)을 내면 true. 모자라면 안내하고 false. 값은 버튼에 적혀 있으므로 내고 나서는 칩 소리만 낸다. 해피아워에는 받지 않는다. */
    private static boolean pay(ServerPlayer sp, int price) {
        if (price <= 0 || JjanHappyHour.honored()) return true;
        if (!CasinoBank.pay(sp, price)) {
            sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.need_chips", CasinoChips.format(price),
                    CasinoChips.format(CasinoBank.chipValue(sp))).withStyle(ChatFormatting.RED));
            return false;
        }
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), Casino.CHIP, SoundSource.PLAYERS, 0.5f, 1.05f);
        return true;
    }

    /** 주문: 기존 잔은 버리고(취기에 넣지 않음) 새 술을 준비한다. 자기 잔만 바뀐다 (샴페인 타워는 손이 빈 모두의 잔이 바뀐다). */
    void order(ServerPlayer sp, JjanSession ses, JjanCatalog.Drink drink, JjanCatalog.Variant variant, JjanCatalog.Glass glass) {
        if (ses.busy()) {
            sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.busy").withStyle(ChatFormatting.GRAY));
            return;
        }
        JjanCatalog.Look look = drink.look(variant);
        if (!pay(sp, look.price())) return;
        serve(ses, drink, variant, glass);
        JjanData.get(sp.level().getServer()).setPreference(sp.getUUID(), drink.id(), variant == null ? "" : variant.id(), glass.id());
        if (look.is("tower")) tower(sp, ses, drink, variant);
    }

    /** 새 잔을 내놓는다: 잔·안주를 새로 하고, 만드는 과정(재료 넣기·섞기·따르기)을 시작한다. */
    private void serve(JjanSession ses, JjanCatalog.Drink drink, JjanCatalog.Variant variant, JjanCatalog.Glass glass) {
        ses.drink = drink;
        ses.variant = variant;
        ses.glass = glass;
        ses.ordered = true;
        // 안주도 새로 한 접시 나온다 (술에 어울리는 것으로)
        ses.anjuLeft = pieces(ses);
        ses.anjuRefill = -1;
        ses.anjuEater = -1;
        ses.state = JjanSession.ACTIVE;
        ses.fillFrom = 0;
        ses.fill = 1;
        ses.pose = JjanSession.RESTING;
        home(ses);
        JjanCatalog.Look look = drink.look(variant);
        ses.rouletteHit = look.is("roulette") && JjanRules.rouletteHit(level.getRandom().nextInt(JjanRules.ROULETTE_ODDS));
        // 만드는 과정(재료 넣기·섞기·따르기)의 길이는 원작 시간표 그대로. 소리와 그림은 클라이언트가 같은 시간표로 낸다
        startAction(ses, JjanSession.PREPARING, JjanPour.ticksFor(JjanCatalog.get(), look, true, 0));
    }

    /**
     * 샴페인 타워: 테이블 가운데 쿠프 잔 탑에 붓고, 넘친 샴페인이 앉은 사람 모두의 잔으로 간다.
     * 지금 무언가를 만들거나 마시는 사람은 빼고, 나머지는 잔을 바꿔(전에 든 술은 버린다) 같은 시각에 받는다.
     */
    private void tower(ServerPlayer sp, JjanSession by, JjanCatalog.Drink drink, JjanCatalog.Variant variant) {
        JjanCatalog.Glass coupe = JjanCatalog.get().glass(drink.glass());
        if (coupe == null || coupe.hidden() || level == null || level.getServer() == null) return;
        for (JjanSession s : seats) {
            if (s == null || s == by || s.busy() || s.state >= JjanSession.LEAVING) continue;
            serve(s, drink, variant, coupe);
        }
        Component msg = Component.translatable("jjan.newyearcountdown.tower", sp.getDisplayName()).withStyle(ChatFormatting.GOLD);
        for (JjanSession s : seats) {
            ServerPlayer p = s == null ? null : level.getServer().getPlayerList().getPlayer(s.player);
            if (p != null) p.sendOverlayMessage(msg);
        }
    }

    /** 한 모금 또는 원샷. 시작할 때 잔량·취기·통계를 한 번만 바꾸고, 애니메이션은 그 결과를 보여 준다. */
    void drink(ServerPlayer sp, JjanSession ses, boolean shot) {
        if (!ses.ordered || ses.state != JjanSession.ACTIVE) {
            sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.order_first").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (ses.busy()) return;   // 진행 중 동작이 있으면 무시 (연타 방지)
        if (JjanRules.isEmpty(ses.fill)) {
            sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.empty").withStyle(ChatFormatting.GRAY));
            return;
        }
        dev.newyear.countdown.cigar.Cigars.drinking(sp);
        double before = ses.fill;
        JjanCatalog.Look look = ses.drink.look(ses.variant);
        // 불붙은 술(B-52)은 잔을 들면 데니까 빨대를 꽂아 단숨에 다 마신다 (원작 strawSip)
        boolean straw = look.flame();
        boolean empties = shot || straw || JjanRules.sipEmpties(ses.drink.shot(), ses.glass.id());
        double after = JjanRules.afterSip(before, empties);
        double ml = JjanRules.consumedMl(before, after, ses.glass.capacity(look.fill()));
        // 샷 룰렛은 걸렸을 때만 고량주 도수, 아니면 물
        double abv = look.is("roulette") && !ses.rouletteHit ? 0 : look.abv();
        double alcohol = JjanRules.alcoholMl(ml, abv);
        JjanService.addAlcohol(sp, alcohol, ml);
        if (look.relief() > 0) JjanService.relieve(sp, look.relief(), before - after);
        if (look.is("legs")) JjanService.addLegs(sp, before - after);
        if (look.is("roulette")) roulette(sp, ses);
        swallow(sp, ses, ses.drink, before - after);
        ses.consumedMl += ml;
        ses.fillFrom = before;
        ses.fill = after;
        // 마시는 동안 잔은 받침으로 돌아가 그 자리에서 들어 올려 기울인다 (원작 sip: 잡고 있던 잔도 놓인다)
        ses.pose = JjanSession.RESTING;
        if (straw) {
            startAction(ses, JjanSession.SIPPING, JjanPour.strawTicks());
            return;
        }
        startAction(ses, shot ? JjanSession.CHUGGING : JjanSession.SIPPING, shot ? JjanRules.chugTicks(before) : JjanRules.sipTicks());
        if (shot) say(ses, 19);
    }

    /** 마신 비율만큼 배고픔을 채운다 (JjanFood). */
    private static void swallow(ServerPlayer sp, JjanSession ses, JjanCatalog.Drink drink, double drank) {
        int glass = JjanFood.glass(drink.id(), drink.category()), food = JjanFood.swallow(ses.belly, glass * drank);
        if (food > 0) sp.getFoodData().eat(food, JjanFood.drinkSaturation(glass));
    }

    /** 샷 룰렛을 마셨다: 걸렸는지 알리고 (말풍선 "꽝!" / "휴~"), 걸렸으면 불 뿜는 소리. */
    private void roulette(ServerPlayer sp, JjanSession ses) {
        sp.sendOverlayMessage(Component.translatable(ses.rouletteHit ? "jjan.newyearcountdown.roulette_hit" : "jjan.newyearcountdown.roulette_miss")
                .withStyle(ses.rouletteHit ? ChatFormatting.RED : ChatFormatting.AQUA));
        say(ses, ses.rouletteHit ? 21 : 22);
        if (ses.rouletteHit) play(SoundEvents.FIRECHARGE_USE, ses, 0.6f, 1.2f);
    }

    /**
     * 같이 마시는 사발(스콜피온 볼): target 자리의 사발에 빨대를 꽂아 한 번 쭉. 마신 술은 마신 사람의 취기에 들어가고, 사발은 그만큼 준다.
     * 사발 주인이 무언가 하는 중이면 기다린다. 한 사람이 1.5초에 한 번까지.
     */
    void share(ServerPlayer sp, JjanSession ses, int target) {
        if (!(level instanceof ServerLevel sw) || ses.state >= JjanSession.LEAVING) return;
        JjanSession owner = target >= 0 && target < seats.length ? seats[target] : null;
        if (owner == null || owner == ses || !owner.ordered || owner.state != JjanSession.ACTIVE) return;
        JjanCatalog.Look look = owner.drink.look(owner.variant);
        if (!look.is("share")) return;
        long now = sw.getGameTime();
        if (now - ses.lastShare < 30 && now >= ses.lastShare) return;
        if (owner.busy()) {
            sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.busy").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (JjanRules.isEmpty(owner.fill)) {
            sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.share_empty").withStyle(ChatFormatting.GRAY));
            return;
        }
        double before = owner.fill, after = Math.max(0, before - JjanRules.SHARE_SIP);
        double ml = JjanRules.consumedMl(before, after, owner.glass.capacity(look.fill()));
        JjanService.addAlcohol(sp, JjanRules.alcoholMl(ml, look.abv()), ml);
        swallow(sp, ses, owner.drink, before - after);
        ses.consumedMl += ml;
        ses.lastShare = now;
        owner.fillFrom = before;
        owner.fill = after;
        play(SoundEvents.GENERIC_DRINK.value(), owner, 0.6f, 1.25f + sw.getRandom().nextFloat() * 0.15f);
        say(ses, 23);
        dirty = true;
    }

    void refill(ServerPlayer sp, JjanSession ses) {
        if (!ses.ordered || ses.busy()) return;
        if (ses.fill > JjanRules.REFILL_FULL) {
            sp.sendOverlayMessage(Component.translatable("jjan.newyearcountdown.full_glass").withStyle(ChatFormatting.GRAY));
            return;
        }
        // 채울 때는 비운 만큼 값을 낸다 (샴페인 타워는 병에 남은 샴페인을 그냥 더 따라 준다). 샷 룰렛은 다시 돌린다
        JjanCatalog.Look look = ses.drink.look(ses.variant);
        if (!look.is("tower") && !pay(sp, JjanRules.refillPrice(look.price(), ses.fill))) return;
        if (look.is("roulette")) ses.rouletteHit = JjanRules.rouletteHit(level.getRandom().nextInt(JjanRules.ROULETTE_ODDS));
        ses.fillFrom = ses.fill;
        ses.fill = 1;
        ses.pose = JjanSession.RESTING;
        startAction(ses, JjanSession.REFILLING, JjanPour.of(JjanCatalog.get(), ses.drink.look(ses.variant), false, ses.fillFrom).ticks());
    }

    /**
     * 내 잔의 지금 자리(클라이언트 물리 결과). 든 잔이 갈 수 있는 곳(ㄷ자는 가운데 빈 곳 포함) 안, 상판에서 든 높이 사이로만 받는다.
     * 무언가를 만들거나 마시는 중에는 잡을 수 없다(원작: 연출 중에는 잔이 손을 따라오지 않는다).
     */
    void pose(JjanSession ses, double x, double y, double z, boolean held) {
        if (!ses.ordered || ses.state != JjanSession.ACTIVE || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return;
        double[] c = def().clampReach(x, z);
        double top = def().top;
        y = Math.max(top, Math.min(top + MAX_LIFT, y));
        boolean hold = held && !ses.busy();
        int pose = hold ? JjanSession.RAISED : JjanSession.RESTING;
        if (hold && level != null) ses.heldTick = level.getGameTime();
        if (c[0] == ses.x && c[1] == ses.z && y == ses.y && pose == ses.pose) return;
        ses.x = c[0];
        ses.z = c[1];
        ses.y = y;
        ses.pose = pose;
        ses.moved = true;
    }

    /** 알려 온 짠: 그럴듯하면 둘러앉은 사람들(알려 온 사람 빼고)에게 소리를 퍼뜨리고, 셀 만하면 두 사람 모두 1회. */
    void clinked(ServerPlayer sp, JjanSession from, int seat, double strength, boolean countable) {
        if (!(level instanceof ServerLevel sw) || seat < 0 || seat >= seats.length || !Double.isFinite(strength)) return;
        JjanSession to = seats[seat];
        long now = sw.getGameTime();
        JjanClinks.Result r = JjanClinks.judge(from, to, countable, pairs, now);
        if (r == JjanClinks.Result.REJECT) return;
        float s = (float) Math.max(0.05, Math.min(1.0, strength));
        JjanPackets.ClinkS2C msg = new JjanPackets.ClinkS2C(worldPosition, from.seat, to.seat, s);
        for (ServerPlayer p : PlayerLookup.tracking(sw, worldPosition)) if (p != sp) ServerPlayNetworking.send(p, msg);
        if (r == JjanClinks.Result.COUNT) {
            clinkId++;
            clinkTotal++;
            from.clinks++;
            to.clinks++;
            JjanService.addClink(sw.getServer(), from.player);
            JjanService.addClink(sw.getServer(), to.player);
            dirty = true;
        }
    }

    /** 다 먹은 접시가 다시 채워지기까지(틱)와, 한 사람이 연달아 집어 먹는 간격(틱). 원작: 4초 뒤 리필. */
    static final int ANJU_REFILL_TICKS = 80, ANJU_EAT_GAP = 4;

    /** 이 자리 접시의 안주: 직접 골랐으면 그것, 아니면 술에 어울리는 것 (원작 currentAnju). 술이 없으면 null. */
    private static JjanCatalog.Anju anjuOf(JjanSession ses) {
        if (!ses.ordered) return null;
        List<JjanCatalog.Anju> all = JjanCatalog.get().anju();
        return ses.anjuChoice >= 0 && ses.anjuChoice < all.size() ? all.get(ses.anjuChoice) : JjanCatalog.get().anjuFor(ses.drink);
    }

    private static int pieces(JjanSession ses) {
        JjanCatalog.Anju a = anjuOf(ses);
        return a == null ? 0 : a.pieces().size();
    }

    /** 안주 바꾸기 (원작 "오늘의 안주"): 새 접시가 나온다. */
    void chooseAnju(JjanSession ses, int which) {
        if (!ses.ordered || which < 0 || which >= JjanCatalog.get().anju().size()) return;
        JjanCatalog.Anju before = anjuOf(ses);
        if (before != null && before.index() == which) return;
        ses.anjuChoice = which;
        ses.anjuLeft = pieces(ses);
        ses.anjuRefill = -1;
        ses.anjuEater = -1;
        dirty = true;
    }

    /** 안주 한 입: target 자리의 접시에서 조각 하나를 집어 먹는다 (내 접시든 남의 접시든). 안주마다 다르게 배가 찬다 (JjanFood). */
    void eat(ServerPlayer sp, JjanSession ses, int target) {
        long now = level == null ? 0 : level.getGameTime();
        if (ses.state != JjanSession.ACTIVE || now - ses.lastEat < ANJU_EAT_GAP) return;
        JjanSession owner = target >= 0 && target < seats.length ? seats[target] : null;
        if (owner == null || !owner.ordered || owner.anjuLeft <= 0) return;
        JjanCatalog.Anju dish = anjuOf(owner);
        if (dish != null) {
            JjanFood.Fill f = JjanFood.bite(dish.id());
            sp.getFoodData().eat((int) f.food(), f.saturation());
        }
        ses.lastEat = now;
        owner.anjuLeft--;
        owner.anjuEater = ses.seat;
        owner.anjuTick = now;
        if (owner.anjuLeft == 0) owner.anjuRefill = now + ANJU_REFILL_TICKS;
        dirty = true;
    }

    void say(JjanSession ses, int phrase) {
        ses.say = phrase;
        ses.sayTick = level == null ? 0 : level.getGameTime();
        dirty = true;
    }

    private void startAction(JjanSession ses, int action, int ticks) {
        ses.action = action;
        ses.actionId++;
        ses.actionStart = level.getGameTime();
        ses.actionLen = ticks;
        dirty = true;
    }

    private void home(JjanSession ses) {
        JjanTables.Seat s = def().seats.get(ses.seat);
        ses.x = s.homeX();
        ses.z = s.homeZ();
        ses.y = def().top;
    }

    private void play(SoundEvent sound, JjanSession ses, float vol, float pitch) {
        Vec3 at = local(ses.x, ses.y + 0.2, ses.z);
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, vol, pitch);
    }

    // ------------------------------------------------------------------ 틱: 동작·이동·짠·동기화

    public static void serverTick(Level world, BlockPos pos, BlockState state, JjanTableEntity be) {
        if (world instanceof ServerLevel sw) be.tick(sw);
    }

    private void tick(ServerLevel sw) {
        JjanService.track(this);
        long now = sw.getGameTime();
        boolean moving = false;
        for (JjanSession ses : seats) {
            if (ses == null) continue;
            ServerPlayer p = sw.getServer().getPlayerList().getPlayer(ses.player);
            JjanSeatEntity e = seatEntities[ses.seat];
            if (p == null || e == null || p.getVehicle() != e || p.level() != sw) {
                close(ses, false);
                continue;
            }
            if (ses.anjuRefill >= 0 && now >= ses.anjuRefill) {   // 다 먹은 접시는 잠시 뒤 다시 채워진다
                ses.anjuRefill = -1;
                ses.anjuLeft = pieces(ses);
                dirty = true;
            }
            if (ses.action != JjanSession.IDLE) {
                long t = now - ses.actionStart;
                boolean drinking = ses.action == JjanSession.SIPPING || ses.action == JjanSession.CHUGGING;
                if (drinking && !ses.drink.look(ses.variant).flame() && t > 0 && t % 10 == 6 && t < ses.actionLen - 4) play(Jjan.GULP, ses, 0.7f, 0.95f + sw.getRandom().nextFloat() * 0.1f);
                if (t >= ses.actionLen) {
                    ses.action = JjanSession.IDLE;
                    dirty = true;
                }
            }
            if (ses.moved) {
                moving = true;
                ses.moved = false;
            }
        }
        // 잔이 움직이는 동안은 매 틱 (원작은 20Hz 로 위치를 보낸다), 그 밖에는 바뀌었을 때와 1초마다
        if (dirty || moving || (occupied() > 0 && now - lastSync >= 20)) {
            sync(sw, now);
            lastSync = now;
            dirty = false;
        }
    }

    private void sync(ServerLevel sw, long now) {
        List<JjanPackets.SeatSnap> list = new ArrayList<>();
        for (JjanSession s : seats) {
            if (s == null) continue;
            list.add(new JjanPackets.SeatSnap(s.seat, s.player,
                    s.ordered ? s.drink.index() : -1, s.ordered && s.variant != null ? s.variant.index() : -1,
                    s.ordered ? s.glass.index() : -1, (float) s.fill, (float) s.fillFrom,
                    (float) s.x, (float) s.y, (float) s.z, s.pose, s.action, s.actionStart, s.actionLen,
                    (float) JjanService.displayed(s.player), s.say, s.sayTick, s.clinks, s.ordered ? s.anjuLeft : 0, s.anjuEater, s.anjuTick, anjuOf(s) == null ? -1 : anjuOf(s).index()));
        }
        JjanPackets.TableS2C msg = new JjanPackets.TableS2C(worldPosition, now, list);
        for (ServerPlayer p : PlayerLookup.tracking(sw, worldPosition)) ServerPlayNetworking.send(p, msg);
    }

    /** 관리자 진단: 기준 위치·방향·점유 칸 수·좌석 상태. */
    List<String> describe() {
        List<String> out = new ArrayList<>();
        JjanTables.Def def = def();
        out.add(def.id + " @ " + worldPosition.toShortString() + " facing " + facing().getName() + ", 칸 " + (def.partCells().size() + 1)
                + ", 자리 " + occupied() + "/" + def.capacity + ", 짠 " + clinkTotal);
        for (int i = 0; i < seats.length; i++) {
            JjanSession s = seats[i];
            if (s == null) continue;
            String who = level != null && level.getServer() != null && level.getServer().getPlayerList().getPlayer(s.player) != null
                    ? level.getServer().getPlayerList().getPlayer(s.player).getName().getString() : s.player.toString();
            out.add(" #" + i + " " + who + " " + (s.ordered ? s.drink.id() + "/" + s.glass.id() + " " + Math.round(s.fill * 100) + "%" : "(주문 전)")
                    + " pose=" + s.pose + " action=" + s.action + " 짠=" + s.clinks);
        }
        return out;
    }

    /** 이 테이블에 앉은 플레이어(세션) 목록. */
    List<UUID> seated() {
        List<UUID> out = new ArrayList<>();
        for (JjanSession s : seats) if (s != null) out.add(s.player);
        return out;
    }
}
