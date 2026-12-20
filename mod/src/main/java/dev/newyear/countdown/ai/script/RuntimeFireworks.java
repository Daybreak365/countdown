package dev.newyear.countdown.ai.script;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.newyear.countdown.ai.WishEngine;
import dev.newyear.countdown.ai.script.api.ApiObject;
import dev.newyear.countdown.ai.script.api.Args;
import dev.newyear.countdown.ai.script.api.PlayerRef;
import dev.newyear.countdown.ai.script.lang.Interpreter;
import dev.newyear.countdown.ai.script.lang.ScriptError;
import dev.newyear.countdown.ai.script.lang.Stdlib;
import dev.newyear.countdown.ai.script.lang.Values.JsArray;
import dev.newyear.countdown.ai.script.lang.Values.JsObject;
import dev.newyear.countdown.fireworks.FireworksServer;
import dev.newyear.countdown.fireworks.FwArt;
import dev.newyear.countdown.fireworks.FwDots;
import dev.newyear.countdown.fireworks.ShellType;
import dev.newyear.countdown.fireworks.ShowScript;
import dev.newyear.countdown.fireworks.Site;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * 소원 스크립트의 커스텀 불꽃(불꽃놀이 엔진). 바닐라 폭죽(fx.firework)과 달리 모란·버들·가무로 같은 진짜 불꽃과
 * 글자(한글 포함)·그림(텍스처) 불꽃을 쏜다. 모두에게 보이고, 하늘·날씨는 건드리지 않는다.
 */
public final class RuntimeFireworks {
    private RuntimeFireworks() {}

    /** 한 번에 쏘는 불꽃 수, 대본 길이, 소원 불꽃 동시 개수(한 사람·서버 전체), 10초 동안 쏠 수 있는 횟수. */
    static final int MAX_CUES = 40, MAX_SECONDS = 60, PER_OWNER = 3, SERVER_WIDE = 8, CALLS_PER_10S = 8;
    /** 주인 앞 기본 거리, 불꽃을 쏠 수 있는 거리(주인·소원 자리에서). 불꽃은 하늘에서 터지는 빛이라 스크립트 반경보다 넓게. */
    static final double DEFAULT_DISTANCE = 100, MAX_RANGE = 200;

    private static final Set<String> KEYS = Set.of("t", "type", "x", "z", "h", "size", "color", "color2", "change", "pistil", "count", "life",
            "tilt", "azimuth", "spread", "angle", "crackle", "strobe", "whistle", "tail", "glitter", "intensity", "text", "picture", "shape");

    /** 사람마다 최근에 쏜 시각과 쇼가 끝나는 시각. 서버 스레드에서만. */
    private static final Map<String, Deque<long[]>> RECENT = new HashMap<>();

    public static ApiObject api(ScriptInstance inst) {
        String types = String.join("|", java.util.Arrays.stream(ShellType.values()).map(ShellType::id).toList());
        return new ApiObject("fireworks")
                .fn("show", "([cue…] max " + MAX_CUES + ", opts?{at: launch pos (default " + (int) DEFAULT_DISTANCE + " blocks in front of the owner), facing: yaw°|Player}) "
                        + "a real fireworks show everyone sees → seconds until the last burst. cue: {t: burst time in s (0-" + MAX_SECONDS + "; the first shell launches now, rising ~3 s), "
                        + "type: " + types + ", x: right(+)/left(-) blocks as seen by the owner, z: away, h: burst height (20-220), size: radius, "
                        + "color/color2/change/pistil: name or #rrggbb, count, crackle, whistle, tail, text: any language (shape type), "
                        + "picture: texture name (pixel picture burst), shape: heart|star|smile|ring}", (in, s, a) -> show(inst, in, a))
                .fn("burst", "(pos, cue?{type='peony', color, size, text, picture, shape…}) one shell that bursts at pos (rises 1 s from below) → true", (in, s, a) -> burst(inst, in, a))
                .fn("canDraw", "(text) → true if this text can burst as letters (any language when the server has a font)", (in, s, a) -> {
                    String t = Args.str(in, a, 0, "text");
                    return t.length() <= 60 && FwArt.text(t) != null;
                });
    }

    // ------------------------------------------------------------------ 쇼

    private static Object show(ScriptInstance inst, Interpreter in, List<Object> a) {
        if (!(Args.get(a, 0) instanceof JsArray arr) || arr.list.isEmpty()) throw in.error("fireworks.show([{t, type, …}, …])");
        if (arr.list.size() > MAX_CUES) throw in.error("At most " + MAX_CUES + " shells per show");
        JsObject opts = Args.opts(a, 1);
        JsonArray cues = new JsonArray();
        for (Object o : arr.list) {
            if (!(o instanceof JsObject jo)) throw in.error("Each cue must be an object {t, type, …}");
            cues.add(cue(in, jo, true));
        }
        Placed at = site(inst, in, opts);
        Built b = build(in, cues);
        double last = 0;
        for (var c : b.show.cues) last = Math.max(last, c.t);
        if (inst.dry) {
            inst.effect("fireworks show (" + b.show.cues.size() + " shells, " + Math.round(last) + " s)");
            return last;
        }
        // 첫 발이 지금 오르도록
        long start = System.currentTimeMillis() - (long) (Math.min(0, b.show.firstLaunch()) * 1000);
        admit(inst, in, start + (long) (b.show.visualEnd() * 1000));
        FireworksServer.startWish(b.json, b.show, start, at.dim, at.site);
        return last;
    }

    private static Object burst(ScriptInstance inst, Interpreter in, List<Object> a) {
        double[] p = Args.pos(in, Args.get(a, 0), "position");
        checkRange(inst, in, p);
        JsObject spec = Args.opts(a, 1);
        JsonObject c = cue(in, spec, false);
        // 1초 동안 아래에서 올라와 그 자리에서 터진다
        double rise = 24;
        c.addProperty("t", 1.0);
        c.addProperty("lift", 1.0);
        c.addProperty("h", rise);
        c.addProperty("x", 0);
        c.addProperty("z", 0);
        JsonArray cues = new JsonArray();
        cues.add(c);
        Built b = build(in, cues);
        if (inst.dry) {
            inst.effect("firework burst " + b.show.cues.get(0).type.id() + " at " + (int) p[0] + "," + (int) p[1] + "," + (int) p[2]);
            return true;
        }
        long start = System.currentTimeMillis();
        admit(inst, in, start + (long) (b.show.visualEnd() * 1000));
        float yaw = 0;
        ServerPlayer owner = owner(inst);
        if (owner != null) yaw = owner.getYRot();
        FireworksServer.startWish(b.json, b.show, start, inst.rec.dimension, new Site(p[0], p[1] - rise, p[2], yaw));
        return true;
    }

    /** 스크립트가 준 cue 하나를 엔진 대본 형식으로 (모르는 키는 버린다). */
    private static JsonObject cue(Interpreter in, JsObject jo, boolean needTime) {
        JsonElement el = Stdlib.toJson(jo);
        if (!el.isJsonObject()) throw in.error("cue must be an object");
        JsonObject src = el.getAsJsonObject(), out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : src.entrySet()) {
            if (KEYS.contains(e.getKey()) && !e.getValue().isJsonNull()) out.add(e.getKey(), e.getValue());
        }
        if (needTime) {
            if (!out.has("t")) throw in.error("cue needs t (burst time in seconds)");
            double t = out.get("t").getAsDouble();
            if (!(t >= 0 && t <= MAX_SECONDS)) throw in.error("cue t must be 0.." + MAX_SECONDS);
        }
        if (out.has("text")) {
            String t = out.get("text").getAsString();
            if (t.isBlank() || t.length() > 40) throw in.error("text must be 1-40 characters");
        }
        if (out.has("picture")) {
            String name = Textures.normalize(out.get("picture").getAsString());
            out.addProperty("picture", name);
            WishEngine eng = WishEngine.get();
            if (eng == null || !eng.state().textures.containsKey(name)) throw in.error("No texture named '" + name + "' (create it first with generate_texture, textures.create or save_photo_texture)");
        }
        if ((out.has("text") || out.has("picture")) && !out.has("type")) out.addProperty("type", "shape");
        if (!out.has("type")) out.addProperty("type", "peony");
        if (out.has("h")) out.addProperty("h", Math.max(20, Math.min(220, out.get("h").getAsDouble())));
        if (out.has("size")) out.addProperty("size", Math.max(4, Math.min(80, out.get("size").getAsDouble())));
        if (out.has("count")) out.addProperty("count", Math.max(0, Math.min(400, out.get("count").getAsInt())));
        if (out.has("intensity")) out.addProperty("intensity", Math.max(0.2, Math.min(2.0, out.get("intensity").getAsDouble())));
        return out;
    }

    private record Built(String json, ShowScript show) {}

    private static Built build(Interpreter in, JsonArray cues) {
        JsonObject root = new JsonObject();
        root.addProperty("name", "wish");
        JsonArray wind = new JsonArray();
        wind.add(1.0);
        wind.add(0);
        root.add("wind", wind);
        root.add("cues", cues);
        List<String> notes = new ArrayList<>();
        String json = FireworksServer.bake(root.toString(), notes);
        if (!notes.isEmpty()) throw in.error(String.join("; ", notes));
        try {
            ShowScript s = ShowScript.parse(json);
            if (s.cues.size() > MAX_CUES) throw in.error("At most " + MAX_CUES + " shells per show");
            return new Built(json, s);
        } catch (ShowScript.ScriptException e) {
            throw in.error("Invalid fireworks cue: " + e.getMessage());
        }
    }

    private record Placed(Site site, String dim) {}

    /** 발사장: at 이 있으면 거기, 없으면 주인 앞. 관객 방향은 facing(각도·플레이어) 또는 주인이 보는 쪽. */
    private static Placed site(ScriptInstance inst, Interpreter in, JsObject opts) {
        ServerPlayer owner = owner(inst);
        float yaw;
        Object facing = opts.get("facing");
        if (facing instanceof Number n) yaw = n.floatValue();
        else if (facing instanceof PlayerRef pr && WishEngine.get() != null && WishEngine.get().player(pr.id) != null) yaw = WishEngine.get().player(pr.id).getYRot();
        else yaw = owner != null ? owner.getYRot() : 0;
        double[] p;
        String dim = inst.rec.dimension;
        Object atArg = opts.get("at");
        if (atArg != null && atArg != dev.newyear.countdown.ai.script.lang.Values.UNDEFINED) {
            p = Args.pos(in, opts.get("at"), "at");
            checkRange(inst, in, p);
        } else if (owner == null && inst.dry) {
            // 검사(dry run)는 주인이 없어도 통과시킨다: 실제로 쏠 때 다시 확인한다
            p = inst.rec.anchor != null ? inst.rec.anchor.clone() : new double[]{0, 64, 0};
        } else {
            if (owner == null) throw in.error("The owner is offline: give opts.at (launch position)");
            double fx = -Math.sin(Math.toRadians(yaw)), fz = Math.cos(Math.toRadians(yaw));
            p = new double[]{owner.getX() + fx * DEFAULT_DISTANCE, owner.getY(), owner.getZ() + fz * DEFAULT_DISTANCE};
            dim = owner.level().dimension().identifier().toString();
        }
        return new Placed(new Site(p[0], p[1], p[2], yaw), dim);
    }

    /** 주인(접속 중) 또는 소원 자리에서 MAX_RANGE 안인지. */
    private static void checkRange(ScriptInstance inst, Interpreter in, double[] p) {
        double r2 = MAX_RANGE * MAX_RANGE;
        if (inst.rec.anchor != null) {
            double dx = inst.rec.anchor[0] - p[0], dy = inst.rec.anchor[1] - p[1], dz = inst.rec.anchor[2] - p[2];
            if (dx * dx + dy * dy + dz * dz <= r2) return;
        }
        ServerPlayer o = owner(inst);
        if (o != null && o.distanceToSqr(p[0], p[1], p[2]) <= r2) return;
        if (inst.rec.anchor == null && inst.rec.owner == null) return;
        throw new ScriptError(ScriptError.Kind.PERMISSION, "Fireworks must be within " + (int) MAX_RANGE + " blocks of the owner or the wish location", 0, 0);
    }

    private static ServerPlayer owner(ScriptInstance inst) {
        WishEngine eng = WishEngine.get();
        if (eng == null || inst.rec.owner == null) return null;
        try {
            return eng.player(UUID.fromString(inst.rec.owner));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 한도: 한 사람 동시 PER_OWNER 개, 서버 전체 SERVER_WIDE 개, 10초에 CALLS_PER_10S 번. */
    private static void admit(ScriptInstance inst, Interpreter in, long endMs) {
        long now = System.currentTimeMillis();
        String who = inst.rec.owner == null ? "script:" + inst.rec.id : inst.rec.owner;
        Deque<long[]> q = RECENT.computeIfAbsent(who, k -> new ArrayDeque<>());
        q.removeIf(e -> e[0] < now - 10_000 && e[1] < now);
        int live = 0, recent = 0;
        for (long[] e : q) {
            if (e[1] > now) live++;
            if (e[0] >= now - 10_000) recent++;
        }
        if (live >= PER_OWNER) throw new ScriptError(ScriptError.Kind.BUDGET, "At most " + PER_OWNER + " of this player's fireworks shows can be in the sky at once; wait for one to end", 0, 0);
        if (recent >= CALLS_PER_10S) throw new ScriptError(ScriptError.Kind.BUDGET, "Too many fireworks (max " + CALLS_PER_10S + " per 10 s per player)", 0, 0);
        if (FireworksServer.wishShows() >= SERVER_WIDE) throw new ScriptError(ScriptError.Kind.BUDGET, "The sky is full of wish fireworks right now; try again in a few seconds", 0, 0);
        q.add(new long[]{now, endMs});
    }

    // ------------------------------------------------------------------ 텍스처 → 점

    /** 첫눈 텍스처(행 + 팔레트)를 불꽃 점으로. 없거나 비면 null. */
    public static FwDots textureDots(Textures.Def d) {
        if (d == null || d.rows == null) return null;
        int[] argb = argb(d);
        return FwArt.pixels(d.w, d.h, argb);
    }

    /** 텍스처의 픽셀 (ARGB, 행 우선). '.'·' ' 과 팔레트에 없는 글자는 투명. */
    public static int[] argb(Textures.Def d) {
        Map<Character, Integer> pal = new HashMap<>();
        for (String pair : d.palette.split(";")) {
            if (pair.length() < 3 || pair.charAt(1) != '=') continue;
            try {
                pal.put(pair.charAt(0), (int) Long.parseLong(pair.substring(2), 16));
            } catch (NumberFormatException ignored) {
            }
        }
        int[] out = new int[d.w * d.h];
        for (int y = 0; y < d.h; y++) {
            String row = y < d.rows.size() ? d.rows.get(y) : "";
            for (int x = 0; x < d.w; x++) {
                char ch = x < row.length() ? row.charAt(x) : '.';
                Integer c = ch == '.' || ch == ' ' ? null : pal.get(ch);
                out[y * d.w + x] = c == null ? 0 : c;
            }
        }
        return out;
    }
}
