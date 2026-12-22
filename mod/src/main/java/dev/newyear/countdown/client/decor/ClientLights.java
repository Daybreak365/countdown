package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.client.ClientConfig;
import dev.newyear.countdown.client.ClientCountdown;
import dev.newyear.countdown.decor.DecorLights;
import dev.newyear.countdown.decor.LightGroup;
import dev.newyear.countdown.decor.LightRehearsal;
import dev.newyear.countdown.decor.LightShow;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;

/**
 * 서버가 알려 준 조명 그룹. 지금 색과 밝기는 언제나 서버 시각에서 바로 계산한다:
 * 도중에 들어오거나 청크가 다시 불려도 모두 같은 장면을 본다.
 */
final class ClientLights {
    private ClientLights() {}

    private static final Map<String, LightGroup> GROUPS = new LinkedHashMap<>();
    private static LightRehearsal rehearsal = new LightRehearsal();
    /** 차원 → 칸 → 소속 (블록 엔티티가 없는 조명). */
    private static final Map<String, Map<Long, DecorLights.Member>> LIGHTS = new HashMap<>();

    static void groups(CompoundTag t) {
        GROUPS.clear();
        for (var e : t.getListOrEmpty("groups")) if (e instanceof CompoundTag g) {
            LightGroup v = LightGroup.fromNbt(g);
            GROUPS.put(v.name(), v);
        }
        LightRehearsal r = new LightRehearsal();
        for (var e : t.getListOrEmpty("rehearsals")) if (e instanceof CompoundTag g) r.runs().put(g.getStringOr("group", ""), new LightRehearsal.Run(g.getLongOr("started", 0), g.getIntOr("from", 0)));
        rehearsal = r;
    }

    static void lights(String dim, CompoundTag t) {
        LIGHTS.put(dim, DecorLights.members(t.getListOrEmpty("lights")));
    }

    static void clear() {
        GROUPS.clear();
        LIGHTS.clear();
        rehearsal = new LightRehearsal();
    }

    static Map<String, LightGroup> groups() {
        return GROUPS;
    }

    static LightRehearsal rehearsal() {
        return rehearsal;
    }

    static Map<Long, DecorLights.Member> lights(String dim) {
        return LIGHTS.getOrDefault(dim, Map.of());
    }

    /** 2 = 모두, 1 = 깜빡임을 줄임, 0 = 깜빡임·입자 없음. */
    static int effects() {
        return ClientConfig.get().decorEffects;
    }

    /** 이 그룹이 보는 '목표까지 남은 초'. */
    static double left(String group) {
        return rehearsal.left(group, ClientCountdown.now(), ClientCountdown.targetMs());
    }

    static LightShow show(String group, int order) {
        LightGroup g = group.isEmpty() ? null : GROUPS.get(group);
        if (g == null) return LightShow.NONE;
        // 리허설 중이면 꺼 둔 그룹도 미리 볼 수 있다
        if (!g.on() && rehearsal.active(group)) g = g.with("enabled", "true");
        return LightShow.at(g, left(group), order, effects());
    }
}
