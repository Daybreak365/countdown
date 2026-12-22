package dev.newyear.countdown.ai.script;

import dev.newyear.countdown.ai.AiConfig;
import dev.newyear.countdown.ai.WishEngine;
import dev.newyear.countdown.ai.script.api.McUtil;
import dev.newyear.countdown.ai.script.lang.ScriptError;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/**
 * 소원으로 버는 칩의 한도. 칩은 새로 만들지 못하고, 칩으로 바꿀 수 있는 재료는
 * 소원 주인 한 명당 한 시간에 {@link AiConfig#wishItemChipsPerHour} 칩어치까지만 준다 (스크립트가 몇 개든 합쳐서).
 * 스크립트가 플레이어에게서 거둔 것(take)은 그 값만큼 다시 나눠 줄 수 있다: 내기의 판돈, 물물교환, 돌려주기.
 */
public final class WishEarnings {
    private WishEarnings() {}

    public static final long HOUR = 3_600_000L;
    private static final String CREDIT = "earnCredit";

    /** 한 사람의 한 시간 창 (AiState 에 저장되어 재시작해도 이어진다). */
    public static final class Window {
        public long start;
        public double used;

        public double left(long now, double limit) {
            return now - start >= HOUR || now < start ? limit : Math.max(0, limit - used);
        }

        public void spend(long now, double value) {
            if (now - start >= HOUR || now < start) { start = now; used = 0; }
            used += value;
        }
    }

    /** 거둔 값에서 먼저 쓰고 모자란 만큼. 칩은 거둔 값으로만 줄 수 있다. */
    static boolean allowed(double value, boolean chips, double credit, double left) {
        return value <= credit + (chips ? 0 : left) + 1e-6;
    }

    private static String key(ScriptInstance inst) {
        return inst.rec.owner == null ? "world" : inst.rec.owner;
    }

    private static double credit(ScriptInstance inst) {
        double saved = inst.rec.runtime != null && inst.rec.runtime.has(CREDIT) ? inst.rec.runtime.get(CREDIT).getAsDouble() : 0;
        return inst.dry ? saved + inst.dryCredit : saved;
    }

    private static void setCredit(ScriptInstance inst, double v) {
        if (inst.rec.runtime == null) inst.rec.runtime = new com.google.gson.JsonObject();
        inst.rec.runtime.addProperty(CREDIT, Math.max(0, v));
    }

    private static ScriptError deny(String msg) {
        return new ScriptError(ScriptError.Kind.PERMISSION, msg, 0, 0);
    }

    static void check(ScriptInstance inst, ItemStack proto, int count) {
        String id = McUtil.itemId(proto);
        if (WishValue.sealed(id)) throw deny("Item " + id + " is worth casino chips and can never come from a wish. Do not offer it as a reward");
        double value = WishValue.given(proto) * count;
        if (value <= 0) return;
        boolean chips = WishValue.chip(id) > 0;
        double limit = AiConfig.get().wishItemChipsPerHour;
        Window w = WishEngine.get() == null ? null : WishEngine.get().state().chipGifts.get(key(inst));
        // 모의 실행은 지금 남은 양이 아니라 한도 전체로 본다: 보상은 나중에 줄 수도 있다
        double left = inst.dry || w == null ? limit : w.left(System.currentTimeMillis(), limit);
        if (allowed(value, chips, credit(inst), left)) return;
        if (chips) throw deny("Casino chips can never be created by a wish. A script may only hand out chips it took from players with take(): " + (long) Math.floor(credit(inst)) + " chips' worth taken so far");
        throw deny(count + "x " + id + " is worth " + Math.round(value) + " casino chips at the exchange. Wishes may give one player at most " + (long) limit
                + " chips' worth of logs, iron, gold, diamond and netherite materials per hour across ALL scripts (left now: " + (long) Math.floor(left)
                + "). Give finished tools, armor, food, decoration or an ability instead; never split it over scripts or players");
    }

    static void spend(ScriptInstance inst, ItemStack proto, int count) {
        if (inst.dry || WishEngine.get() == null) return;
        double value = WishValue.given(proto) * count;
        if (value <= 0) return;
        double credit = credit(inst), paid = Math.min(credit, value);
        if (paid > 0) setCredit(inst, credit - paid);
        if (value > paid) {
            Map<String, Window> m = WishEngine.get().state().chipGifts;
            m.computeIfAbsent(key(inst), k -> new Window()).spend(System.currentTimeMillis(), value - paid);
        }
    }

    /** 플레이어에게서 거둔 것. */
    public static void took(ScriptInstance inst, ItemStack proto, int count) {
        double value = WishValue.of(proto) * count;
        if (value <= 0) return;
        if (inst.dry) inst.dryCredit += value;
        else setCredit(inst, credit(inst) + value);
    }

    /** 몹에게 들려 주는 것도 준 것으로 친다: 알레이·구리 골렘·여우는 손에 든 것을 내준다. */
    public static void equip(ScriptInstance inst, ItemStack stack) {
        check(inst, stack, 1);
        spend(inst, stack, 1);
    }
}
