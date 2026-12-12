package dev.newyear.countdown.sparkler;

import dev.newyear.countdown.ModReg;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * 스파클러(손에 드는 불꽃). 우클릭하면 불이 붙어 {@link #BURN_MS} 동안 타고, 다 타면 사라진다.
 * 불붙은 시각(서버 시계, ms)과 불꽃 번호를 아이템의 custom_data 에 적는다: 아이템은 이미 모두에게 동기화되므로
 * 남이 든 스파클러도 같은 시각을 기준으로 타 들어가고, 불티·빛 꼬리·소리는 각 클라이언트가 그린다.
 */
public final class Sparkler {
    private Sparkler() {}

    /** 실제 스파클러(30cm 남짓)처럼 50초쯤 탄다. */
    public static final long BURN_MS = 50_000;
    static final String LIT = "sparkler_lit", ID = "sparkler_id";

    public static final Item ITEM = ModReg.item("sparkler", SparklerItem::new, new Item.Properties().stacksTo(16));

    public static void init() {}

    /** 불붙은 서버 시각(ms). 안 붙었으면 0. */
    public static long litAt(ItemStack stack) {
        return Math.max(0L, rawLit(stack));
    }

    /**
     * 적힌 그대로의 값. 음수는 "들자마자 불붙이기" 표시다: 명령어로
     * {@code give @p newyearcountdown:sparkler[custom_data={sparkler_lit:-1L}]} 처럼 주면 가방에 들어온 첫 틱에 불이 붙는다.
     */
    static long rawLit(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(ITEM)) return 0;
        CustomData c = stack.get(DataComponents.CUSTOM_DATA);
        return c == null ? 0 : c.copyTag().getLongOr(LIT, 0L);
    }

    /** 불꽃 번호 (같은 스파클러를 프레임마다 알아보는 열쇠). */
    public static int id(ItemStack stack) {
        CustomData c = stack.get(DataComponents.CUSTOM_DATA);
        return c == null ? 0 : c.copyTag().getIntOr(ID, 0);
    }

    /** 0(막 붙음) ~ 1(다 탐). 안 붙었으면 -1. */
    public static float burnt(ItemStack stack, long nowMs) {
        long lit = litAt(stack);
        if (lit == 0) return -1f;
        return Math.max(0f, Math.min(1f, (nowMs - lit) / (float) BURN_MS));
    }

    static void light(ItemStack stack, long nowMs, int id) {
        CompoundTag t = new CompoundTag();
        t.putLong(LIT, nowMs);
        t.putInt(ID, id == 0 ? 1 : id);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }
}
