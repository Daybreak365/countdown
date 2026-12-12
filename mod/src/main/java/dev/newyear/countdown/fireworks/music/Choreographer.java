package dev.newyear.countdown.fireworks.music;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.newyear.countdown.fireworks.ShellType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * 음악 분석 결과로 불꽃 대본을 짠다. 공중 불꽃은 터지는 순간(t)을 박(또는 반 박)에 맞춘다(오르는 시간은 엔진이 앞당긴다).
 *
 * <p>곡을 4마디(16박) 악구로 나눠 악구마다 <b>포메이션</b> 하나를 그린다. 포메이션은 세기 단계(잔잔함·중간·셈·절정)마다
 * 여럿 있고(황금 커튼, 무지개 아치, 물결, V자 혜성, 일렬, 피라미드, 부채, 회전 원, 꽃, 불꽃 벽 …), 악구가 바뀔 때마다 다른 것으로 넘어간다.
 * 되풀이되는 구간(같은 이름표, 예: 후렴)은 늘 같은 포메이션으로 시작하되 두 번째에는 좌우를 뒤집고, 그 뒤 악구는 돌아올 때마다 다른 것을 쓴다.</p>
 * <p>구간이 바뀌는 곳: 확 세지면(드롭) 큰 줄·큰 꽃·피라미드 중 하나와 섬광, 그 앞 두 마디는 혜성으로 끌어올림.
 * 확 잦아들면 버들 커튼이나 나이아가라. 마지막 센 구간 끝 네 마디는 피날레(물결 → 되돌아오는 물결 → 두 줄 → 엇갈린 물결 → 금빛 왕관).</p>
 */
public final class Choreographer {
    private Choreographer() {}

    /** 무대 반쪽 너비(블록). 발사장 기준 x 는 -W..W. */
    private static final double W = 120;
    /** 높이 층(발사대 위 블록): 낮은 층(작은 것), 가운데, 높은 층(큰 것), 맨 위. */
    private static final double LOW = 64, MID = 105, HIGH = 148, TOP = 176;
    private static final int MAX_CUES = 3600;
    private static final String[] RAINBOW = {"red", "orange", "yellow", "lime", "aqua", "blue", "violet"};
    private static final Set<String> GOLD = Set.of("willow", "kamuro", "brocade", "palm", "horsetail");

    public record Result(String json, int cues, String summary) {}

    /** 대본 생성기 판. 올리면 손대지 않은 자동 대본은 다음 /fireworks music 때 새로 짠다. 1: 처음, 2: 발사음도 박에, 3: 포메이션. */
    public static final int VERSION = 3;

    /** 저장된 대본의 상태: 지금 판 · 손으로 고침(또는 손으로 짠 대본) · 옛 판 그대로 · 옛 판인데 고쳤는지 알 수 없음(지문이 없던 판). */
    public enum Saved { CURRENT, EDITED, OUTDATED, OUTDATED_UNKNOWN }

    public static Saved check(String json) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        if (!o.has("auto") || !o.get("auto").isJsonObject() || !o.has("cues")) return Saved.EDITED;
        JsonObject auto = o.getAsJsonObject("auto");
        int gen = auto.has("gen") ? auto.get("gen").getAsInt() : 1;
        if (gen >= VERSION) return Saved.CURRENT;
        if (!auto.has("sig")) return Saved.OUTDATED_UNKNOWN;
        return auto.get("sig").getAsString().equals(sig(o.getAsJsonArray("cues"))) ? Saved.OUTDATED : Saved.EDITED;
    }

    /** cue 들의 지문 (빈칸·줄바꿈과 상관없이 값이 같으면 같다). */
    private static String sig(JsonArray cues) {
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-1").digest(cues.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 8; i++) b.append(String.format(Locale.ROOT, "%02x", d[i]));
            return b.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private enum Level { CALM, MID, HIGH, PEAK }

    /** 색 묶음: 따뜻함 → 중간 → 차가움. 각각 [주색, 부색, 강조]. */
    private static final String[][][] PALETTES = {
            {{"red", "gold", "white"}, {"orange", "yellow", "red"}, {"crimson", "gold", "silver"}, {"warm", "red", "lemon"}},
            {{"green", "lime", "gold"}, {"pink", "lemon", "aqua"}, {"magenta", "gold", "white"}, {"purple", "pink", "white"}},
            {{"aqua", "blue", "silver"}, {"blue", "violet", "aqua"}, {"cyan", "magenta", "white"}, {"violet", "aqua", "silver"}},
    };

    private static final String[][] MAIN = {
            {"willow", "kamuro", "horsetail", "willow"},
            {"peony", "chrysanthemum", "ring", "dahlia"},
            {"chrysanthemum", "peony", "crossette", "dahlia"},
            {"peony", "chrysanthemum", "crossette", "peony"},
    };
    private static final String[][] BIG = {
            {"kamuro", "brocade", "willow", "kamuro"},
            {"chrysanthemum", "saturn", "brocade", "peony"},
            {"brocade", "palm", "saturn", "chrysanthemum"},
            {"brocade", "palm", "kamuro", "brocade"},
    };

    /** 대본의 한 발. 값이 NaN/null 이면 엔진 기본값. */
    private static final class Shot {
        double t;
        String type;
        double x, z, h = Double.NaN, size = Double.NaN, tilt, azimuth, angle = Double.NaN, spread = Double.NaN, lift = Double.NaN;
        String color, color2, change, pistil, shape;
        boolean crackle, whistle, tail;
        double intensity = 1;
        int priority, count;

        Shot(double t, String type, int priority) {
            this.t = t;
            this.type = type;
            this.priority = priority;
        }
    }

    private static final class Style {
        Level level;
        String[] palette;
        String main, alt, big;
        int label;

        String main(int bar) {
            return (bar / 2) % 2 == 0 ? main : alt;
        }
    }

    // ------------------------------------------------------------------ 짜기

    public static Result compose(MusicAnalysis a, String name, String title, String url, long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        List<Shot> out = new ArrayList<>();
        Ctx c = new Ctx(a, r, out);
        int salt = (int) Math.floorMod(seed, 97);

        // ---- 세기 단계의 문턱은 곡 안에서 상대적으로: 그 곡에서 가장 센 구간들이 절정 (세기는 곡 안 순위라 센 곡도 0.6~0.7 에 머문다)
        double emax = 0;
        for (MusicAnalysis.Section s : a.sections) emax = Math.max(emax, s.energy());
        double[] thr = {0.3, Math.min(0.5, emax - 0.12), Math.max(0.55, emax - 0.05)};

        // ---- 구간마다 모습
        List<Style> styles = new ArrayList<>();
        String[] prevPal = null;
        for (MusicAnalysis.Section s : a.sections) {
            Style st = new Style();
            st.label = s.label();
            st.level = level(s.energy(), thr);
            int temp = s.bright() < 0.4 ? 0 : s.bright() < 0.62 ? 1 : 2;
            String[][] group = PALETTES[temp];
            int pi = Math.floorMod(s.label() * 3 + salt, group.length);
            if (group[pi] == prevPal && !styles.isEmpty() && styles.get(styles.size() - 1).label != s.label()) pi = (pi + 1) % group.length;
            st.palette = group[pi];
            prevPal = st.palette;
            int li = st.level.ordinal();
            st.main = MAIN[li][Math.floorMod(s.label() + salt, MAIN[li].length)];
            // 두 마디마다 번갈아 쓸 다른 종류 (한 구간이 한 종류로만 채워지지 않게)
            st.alt = MAIN[li][Math.floorMod(s.label() + salt + 1 + (s.label() & 1), MAIN[li].length)];
            if (st.alt.equals(st.main)) st.alt = MAIN[li][Math.floorMod(s.label() + salt + 2, MAIN[li].length)];
            st.big = BIG[li][Math.floorMod(s.label() * 5 + salt + 1, BIG[li].length)];
            styles.add(st);
        }

        // ---- 피날레 자리 (그 동안은 포메이션 대신 피날레가 맡는다)
        int[] fin = finaleRange(a);

        // ---- 악구마다 포메이션
        Map<Integer, Integer> seen = new HashMap<>();
        Picker picker = new Picker(r);
        List<double[]> formAt = new ArrayList<>();
        List<String> formNames = new ArrayList<>();
        for (int si = 0; si < a.sections.size(); si++) {
            MusicAnalysis.Section s = a.sections.get(si);
            Style st = styles.get(si);
            int occ = seen.merge(s.label(), 1, Integer::sum) - 1;
            c.st = st;
            c.mirror = occ % 2 == 0 ? 1 : -1;
            int first = s.from();
            while (first < s.to() && a.beatInBar(first) != 0) first++;
            int phrase = 0;
            for (int p = first; p < s.to(); phrase++) {
                int end = Math.min(s.to(), p + 16);
                if (s.to() - end < 8) end = s.to();   // 짧은 꼬리는 앞 악구에 붙인다
                double mean = 0;
                for (int i = p; i < end; i++) mean += a.energy[i];
                mean /= Math.max(1, end - p);
                Level lv = st.level;
                if (mean > s.energy() + 0.18 && lv != Level.PEAK) lv = Level.values()[lv.ordinal() + 1];
                else if (mean < s.energy() - 0.22 && lv != Level.CALM) lv = Level.values()[lv.ordinal() - 1];
                Form f = picker.pick(lv, s.label(), phrase == 0);
                c.lv = lv;
                c.first = p;
                c.to = end;
                boolean any = false;
                for (int i = p; i < end; i++) {
                    double t = a.beats[i];
                    if (i >= fin[1] && i < fin[2]) continue;
                    if (t < a.contentStart - 0.05 || t > a.contentEnd + 0.3) continue;
                    c.at(i);
                    f.beat().at(c, i, (i - p) / 4, (i - p) % 4, t);
                    any = true;
                }
                if (any) {
                    formAt.add(new double[]{a.beats[p]});
                    formNames.add(f.name());
                    picker.use(f);
                }
                p = end;
            }
        }

        // ---- 센 타격: 절정의 센 첫 박은 섬광, 엇박의 센 소리는 지상 불꽃
        int lastSalute = -100;
        for (MusicAnalysis.Hit h : a.hits) {
            if (h.strength() < 0.9) continue;
            int i = nearestBeat(a.beats, h.t());
            if (i < 0 || (i >= fin[1] && i < fin[2])) continue;
            Level lv = level(a.sectionAt(i).energy(), thr);
            boolean onBeat = Math.abs(a.beats[i] - h.t()) < 0.07;
            if (onBeat && a.beatInBar(i) == 0 && lv == Level.PEAK && i - lastSalute >= 8) {
                Shot sal = new Shot(a.beats[i], "salute", 2);
                sal.x = jitter(r, 0, W * 0.5);
                sal.h = jitter(r, 88, 5);
                out.add(sal);
                lastSalute = i;
            } else if (!onBeat && lv.ordinal() >= Level.HIGH.ordinal()) {
                Shot m = new Shot(h.t(), "mine", 1);
                m.x = jitter(r, 0, W * 0.8);
                m.z = -8;
                m.size = 14 + 6 * h.strength();
                m.h = 32;
                m.color = styleAt(a, styles, i).palette[h.band() == 2 ? 2 : 1];
                out.add(m);
            }
        }

        // ---- 구간 경계
        int drops = salt, calms = salt;
        for (int si = 1; si < a.sections.size(); si++) {
            MusicAnalysis.Section s = a.sections.get(si), prev = a.sections.get(si - 1);
            Style st = styles.get(si);
            double t0 = a.beats[s.from()];
            if (t0 > a.contentEnd) continue;
            c.st = st;
            c.mirror = 1;
            c.at(s.from());
            if (s.drop()) {
                drop(c, t0, drops++);
                if (prev.build()) buildUp(out, a, prev, s.from());
            } else if (s.energy() < prev.energy() - 0.2) {
                calmDown(c, t0, calms++);
            } else if (s.label() != prev.label()) {
                c.prio = 2;
                c.pair(t0, st.big, W * 0.7, HIGH - 10, 40, c.pal(0));
            }
        }

        // ---- 피날레
        finale(c, fin, styles);
        if (fin[1] < a.beats.length && a.beats[fin[1]] <= a.contentEnd) {
            int at = 0;
            while (at < formAt.size() && formAt.get(at)[0] < a.beats[fin[1]]) at++;
            formAt.add(at, new double[]{a.beats[fin[1]]});
            formNames.add(at, "피날레");
        }

        // ---- 정리: 같은 순간에 너무 몰리지 않게, 전체 상한
        List<Shot> kept = thin(out);
        kept.sort(Comparator.comparingDouble(s -> s.t));
        alignLaunches(kept, a);

        Set<String> kinds = new LinkedHashSet<>(formNames);
        String json = toJson(name, title, url, a, kept, r, formAt, formNames);
        json = json.replace("\"sig\": \"\"", "\"sig\": \"" + sig(JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("cues")) + "\"");
        String summary = String.format(Locale.ROOT, "%d발, %.0f BPM, 구간 %d개, 포메이션 %d가지 (%s)",
                kept.size(), a.bpm, a.sections.size(), kinds.size(), String.join(", ", kinds));
        return new Result(json, kept.size(), summary);
    }

    /** thr: {중간, 셈, 절정} 문턱. */
    private static Level level(double e, double[] thr) {
        return e < thr[0] ? Level.CALM : e < thr[1] ? Level.MID : e < thr[2] ? Level.HIGH : Level.PEAK;
    }

    private static Style styleAt(MusicAnalysis a, List<Style> styles, int beat) {
        for (int si = 0; si < a.sections.size(); si++) {
            MusicAnalysis.Section s = a.sections.get(si);
            if (beat >= s.from() && beat < s.to()) return styles.get(si);
        }
        return styles.get(styles.size() - 1);
    }

    private static double jitter(SplittableRandom r, double v, double amount) {
        return v + (r.nextDouble() * 2 - 1) * amount;
    }

    // ------------------------------------------------------------------ 악구를 그리는 도구

    /** 악구 하나를 그리는 동안 쓰는 것들과 불꽃 놓는 도구. x 는 mirror 를 곱해 놓는다(같은 구간이 돌아오면 좌우를 뒤집으려고). */
    private static final class Ctx {
        final MusicAnalysis a;
        final SplittableRandom r;
        final List<Shot> out;
        Style st;
        Level lv = Level.MID;
        double mirror = 1;
        /** 악구: 첫 박(마디 첫 박)부터 to 앞까지. */
        int first, to;
        /** 지금 박의 세기. */
        double e;
        int prio = 2;

        Ctx(MusicAnalysis a, SplittableRandom r, List<Shot> out) {
            this.a = a;
            this.r = r;
            this.out = out;
        }

        void at(int i) {
            e = a.energy[i];
        }

        /** i 번째 박에서 frac 박 뒤 (다음 박까지 고르게 나눈다). */
        double t(int i, double frac) {
            double next = i + 1 < a.beats.length ? a.beats[i + 1] : a.beats[i] + a.beatLength();
            return a.beats[i] + (next - a.beats[i]) * frac;
        }

        String pal(int k) {
            return st.palette[Math.floorMod(k, 3)];
        }

        double jit(double amount) {
            return (r.nextDouble() * 2 - 1) * amount;
        }

        /** 공중 한 발. 크기·밝기는 지금 박의 세기를 따른다. 금빛 종류는 color 를 가운데 심 색으로 쓴다. */
        Shot air(double t, String type, double x, double h, double size, String color) {
            Shot s = new Shot(t, type, prio);
            s.x = mirror * x;
            s.z = 10 + jit(2);
            s.h = h + jit(1.5);
            s.size = size * (0.88 + 0.24 * e);
            s.intensity = 0.8 + 0.35 * e;
            if (GOLD.contains(type)) {
                if (color != null && r.nextDouble() < 0.6) s.pistil = color;
            } else {
                s.color = color;
                if (!type.equals("shape") && r.nextDouble() < 0.35) s.pistil = pal(2);
                if (lv == Level.PEAK && r.nextDouble() < 0.2) s.color2 = pal(2);
                if (type.equals("chrysanthemum") && lv.ordinal() >= Level.HIGH.ordinal() && r.nextDouble() < 0.25) s.change = pal(2);
            }
            if (type.equals("ring") || type.equals("saturn")) s.angle = r.nextDouble() * 20;
            if (lv == Level.PEAK && r.nextDouble() < 0.08) s.crackle = true;
            out.add(s);
            return s;
        }

        /** ±x 짝 (바깥으로 조금 기울여). 둘은 높이·크기·색이 같다. */
        void pair(double t, String type, double x, double h, double size, String color) {
            Shot p = air(t, type, x, h, size, color);
            Shot q = air(t, type, -x, h, size, color);
            q.h = p.h;
            q.size = p.size;
            q.z = p.z;
            q.color = p.color;
            q.pistil = p.pistil;
            q.color2 = p.color2;
            q.change = p.change;
            q.crackle = p.crackle;
            q.angle = p.angle;
            p.tilt = q.tilt = 6;
            p.azimuth = p.x >= 0 ? 0 : 180;
            q.azimuth = q.x >= 0 ? 0 : 180;
        }

        /** 땅에서 한 줄기 혜성. dir: +1 오른쪽으로, -1 왼쪽으로 tilt 도 눕힘 (mirror 를 따른다). */
        Shot comet(double t, double x, double h, double tilt, int dir, String color) {
            Shot s = new Shot(t, "comet", prio);
            s.x = mirror * x;
            s.z = -4;
            s.h = h;
            s.tilt = Math.abs(tilt);
            s.azimuth = dir * mirror >= 0 ? 0 : 180;
            s.color = color;
            out.add(s);
            return s;
        }

        Shot fan(double t, double x, double h, double spread, int count, String color) {
            Shot s = new Shot(t, "fan", prio);
            s.x = mirror * x;
            s.z = -6;
            s.h = h;
            s.spread = spread;
            s.count = count;
            s.color = color;
            out.add(s);
            return s;
        }

        Shot mine(double t, double x, double h, double size, String color) {
            Shot s = new Shot(t, "mine", 1);
            s.x = mirror * x;
            s.z = -6;
            s.h = h;
            s.size = size;
            s.color = color;
            out.add(s);
            return s;
        }

        /** 관객을 보는 모양(하트·별·웃는 얼굴). angle 은 화면 안 회전(도). */
        Shot shape(double t, String shape, double x, double h, double size, String color, double angle) {
            Shot s = air(t, "shape", x, h, size, color);
            s.shape = shape;
            s.angle = mirror * angle;
            return s;
        }

        void salute(double t, double x, double h) {
            Shot s = new Shot(t, "salute", Math.max(prio, 2));
            s.x = mirror * x;
            s.h = h;
            out.add(s);
        }
    }

    /** 한 박을 그린다: i 박 번호, bar 악구 안 몇째 마디(0부터), k 마디 안 몇째 박(0부터), t 그 박의 시각. */
    @FunctionalInterface
    private interface Beat {
        void at(Ctx c, int i, int bar, int k, double t);
    }

    private record Form(String name, Beat beat) {}

    private static final Form HEARTS = new Form("하트", Choreographer::hearts);

    /** 세기 단계마다 고를 수 있는 포메이션. */
    private static final Form[][] FORMS = {
            {
                    new Form("황금 커튼", Choreographer::curtain),
                    new Form("느린 아치", Choreographer::slowArch),
                    new Form("반짝 하늘", Choreographer::twinkleSky),
                    new Form("정면 고리", Choreographer::faceRings),
                    HEARTS,
            },
            {
                    new Form("물결", Choreographer::wave),
                    new Form("모으기·무지개", Choreographer::convergeRainbow),
                    new Form("부르고 답하기", Choreographer::callResponse),
                    new Form("고리 줄", Choreographer::ringRow),
                    new Form("계단", Choreographer::stairs),
                    HEARTS,
            },
            {
                    new Form("8분 물결", Choreographer::chase),
                    new Form("V자·X자 혜성", Choreographer::vComets),
                    new Form("일렬", Choreographer::lines),
                    new Form("피라미드", Choreographer::pyramid),
                    new Form("부채 펼치기", Choreographer::fanSweep),
                    new Form("회전 원", Choreographer::circle),
                    new Form("바둑판", Choreographer::checker),
            },
            {
                    new Form("두 줄", Choreographer::doubleLine),
                    new Form("교차 사격", Choreographer::crossFire),
                    new Form("불꽃 벽", Choreographer::wall),
                    new Form("꽃", Choreographer::flower),
                    new Form("엇갈린 물결", Choreographer::crossWaves),
                    new Form("부채 벽", Choreographer::fanWall),
            },
    };

    /**
     * 포메이션 고르기. 새 구간의 첫 악구와 그 밖의 악구는 그 단계에서 가장 오래 안 쓴 것(곡마다 처음 순서는 시드로 다르게).
     * 다시 나온 이름표(예: 두 번째 후렴)의 첫 악구는 그 이름표가 처음에 쓴 것이라 알아볼 수 있다. 바로 앞 악구와 같은 것은 피하고, 하트는 곡에 두 번까지.
     */
    private static final class Picker {
        private final Map<Form, Double> rank = new IdentityHashMap<>();
        private final Map<Form, Integer> used = new IdentityHashMap<>();
        private final Map<String, Form> signature = new HashMap<>();
        private int clock, hearts;
        private Form last;

        Picker(SplittableRandom r) {
            for (Form[] pool : FORMS) for (Form f : pool) rank.putIfAbsent(f, r.nextDouble());
        }

        Form pick(Level lv, int label, boolean sectionStart) {
            String key = label + "/" + lv;
            Form sig = sectionStart ? signature.get(key) : null;
            if (sig != null && sig != last) return sig;
            Form best = null;
            for (Form f : FORMS[lv.ordinal()]) {
                if (f == last || (f == HEARTS && hearts >= 2)) continue;
                if (best == null || better(f, best)) best = f;
            }
            if (best == null) best = FORMS[lv.ordinal()][0];
            if (sectionStart) signature.putIfAbsent(key, best);
            return best;
        }

        private boolean better(Form a, Form b) {
            int ua = used.getOrDefault(a, -1), ub = used.getOrDefault(b, -1);
            return ua != ub ? ua < ub : rank.get(a) < rank.get(b);
        }

        void use(Form f) {
            used.put(f, clock++);
            if (f == HEARTS) hearts++;
            last = f;
        }
    }

    /** x 비율로 무대를 가로지르는 n 번째(0..m-1) 자리: dir 1 이면 왼쪽 끝에서 오른쪽 끝으로. */
    private static double across(int n, int m, int dir, double reach) {
        return dir * (-reach + 2 * reach * n / Math.max(1, m - 1)) * W;
    }

    // ---- 잔잔함

    /** 황금 커튼: 마디 첫 박마다 버들·가무로가 한쪽 끝부터 차례로 같은 높이에 늘어서 커튼이 된다. 셋째 박엔 반대쪽 낮게 작은 별. */
    private static void curtain(Ctx c, int i, int bar, int k, double t) {
        int n = bar % 4;
        if (k == 0) {
            Shot s = c.air(t, n % 2 == 0 ? "willow" : "kamuro", across(n, 4, 1, 0.8), HIGH - 8, 36, c.pal(0));
            s.whistle = n == 0;
        } else if (k == 2 && c.e > 0.15) {
            Shot s = c.air(t, "peony", across(n, 4, -1, 0.55), LOW + 6, 13, c.pal(1));
            s.intensity *= 0.8;
        }
    }

    /** 느린 아치: 두 박마다 한 발씩 왼쪽 아래에서 꼭대기를 지나 오른쪽 아래까지 무지개 색으로 둥근 길을 따라 핀다. 끝은 맨 위 가무로. */
    private static void slowArch(Ctx c, int i, int bar, int k, double t) {
        if (k % 2 != 0) return;
        int n = (bar * 2 + k / 2) % 8;
        if (n == 7) {
            c.air(t, "kamuro", 0, TOP, 38, c.pal(0));
            return;
        }
        double th = Math.PI * (1 - n / 6.0);
        c.air(t, n % 2 == 0 ? "willow" : "chrysanthemum", 0.85 * W * Math.cos(th), LOW + 8 + 92 * Math.sin(th), n % 2 == 0 ? 22 : 16, RAINBOW[n]);
    }

    /** 반짝 하늘: 첫·셋째 박에 맨 위에 깜빡이 별이 흩뿌려지고, 두 마디마다 가운데 가까이 버들 한 발. */
    private static void twinkleSky(Ctx c, int i, int bar, int k, double t) {
        if (k == 0 || k == 2) {
            Shot s = c.air(t, "strobe", (c.r.nextDouble() * 1.7 - 0.85) * W, TOP + c.jit(10), 16, k == 0 ? "white" : c.pal(2));
            s.intensity *= 0.85;
        }
        if (k == 0 && bar % 2 == 0) c.air(t, "willow", (bar % 4 == 0 ? -0.3 : 0.3) * W, HIGH - 10, 34, c.pal(0));
    }

    /** 정면 고리: 관객을 정면으로 보는 고리가 마디마다 좌우를 번갈아 피고, 두 마디마다 아래 가운데 말꼬리. */
    private static void faceRings(Ctx c, int i, int bar, int k, double t) {
        if (k == 0) {
            Shot s = c.air(t, "ring", (bar % 2 == 0 ? -0.45 : 0.45) * W, MID + 15, 28, c.pal(bar));
            s.angle = 0;
            s.pistil = c.pal(2);
        } else if (k == 2 && bar % 2 == 1) {
            c.air(t, "horsetail", 0, LOW + 6, 24, c.pal(1));
        }
    }

    /** 하트: 가운데 큰 하트 → 양쪽 높이 버들 → 안쪽으로 기운 하트 둘 → 맨 위 가무로. 셋째 박에 맨 위 작은 깜빡이 짝. */
    private static void hearts(Ctx c, int i, int bar, int k, double t) {
        if (k == 0) {
            switch (bar % 4) {
                case 0 -> c.shape(t, "heart", 0, MID + 25, 30, c.mirror > 0 ? "red" : "pink", 0);
                case 1 -> c.pair(t, "willow", 0.6 * W, HIGH - 5, 32, "pink");
                case 2 -> {
                    c.shape(t, "heart", -0.42 * W, MID, 20, "magenta", -14);
                    c.shape(t, "heart", 0.42 * W, MID, 20, "pink", 14);
                }
                default -> c.air(t, "kamuro", 0, HIGH + 10, 42, "pink");
            }
        } else if (k == 2 && c.e > 0.25) {
            c.pair(t, "strobe", 0.8 * W, TOP, 13, "white");
        }
    }

    // ---- 중간

    /** 물결: 박마다 한 발이 무대를 가로지르며 크게 한 번 오르내리고, 두 마디마다 방향을 바꾼다. 악구 첫 박은 높이 양 끝 큰 짝. */
    private static void wave(Ctx c, int i, int bar, int k, double t) {
        int j = bar * 4 + k, n = j % 8, dir = (j / 8) % 2 == 0 ? 1 : -1;
        c.air(t, c.st.main(bar), across(n, 8, dir, 0.85), MID + 30 * Math.sin(2 * Math.PI * n / 7), 22, c.pal(n));
        if (j == 0) c.pair(t, c.st.big, 0.85 * W, HIGH + 5, 34, c.pal(2));
    }

    /** 모으기 + 무지개: 세 마디 동안 짝이 양 끝에서 가운데로 모이며 오르고, 넷째 마디에 반 박마다 일곱 색 아치를 그린다. */
    private static void convergeRainbow(Ctx c, int i, int bar, int k, double t) {
        if (bar % 4 < 3) {
            if (k % 2 != 0) return;
            int m = (bar % 4) * 2 + k / 2;
            c.pair(t, c.st.main(bar), (0.85 - 0.13 * m) * W, 88 + 7 * m, 24, c.pal(m));
            return;
        }
        for (int half = 0; half < 2; half++) {
            int n = k * 2 + half;
            if (n > 6) break;
            double th = Math.PI * (1 - n / 6.0);
            Shot s = c.air(c.t(i, half * 0.5), "peony", 0.8 * W * Math.cos(th), LOW + 10 + 92 * Math.sin(th), 16, RAINBOW[n]);
            s.pistil = null;
        }
    }

    /** 부르고 답하기: 왼쪽 세 발(삼각형) → 오른쪽 세 발이 답하고 → 가운데 높은 짝 → 셋이 함께. 셋째 박엔 아래에 작게 맞장구. */
    private static void callResponse(Ctx c, int i, int bar, int k, double t) {
        String type = c.st.main(bar);
        if (k == 0) {
            switch (bar % 4) {
                case 0 -> trio(c, t, type, -0.6 * W);
                case 1 -> trio(c, t, type, 0.6 * W);
                case 2 -> c.pair(t, c.st.big, 0.12 * W, HIGH, 30, c.pal(2));
                default -> {
                    trio(c, t, type, -0.6 * W);
                    trio(c, t, type, 0.6 * W);
                    c.air(t, c.st.big, 0, HIGH + 5, 32, c.pal(2));
                }
            }
        } else if (k == 2 && c.e > 0.35) {
            c.air(t, "peony", (bar % 2 == 0 ? 0.6 : -0.6) * W, LOW + 10, 13, c.pal(1));
        }
    }

    private static void trio(Ctx c, double t, String type, double x) {
        c.air(t, type, x, MID + 10, 21, c.pal(0));
        c.air(t, type, x - 18, MID - 14, 15, c.pal(1));
        c.air(t, type, x + 18, MID - 14, 15, c.pal(1));
    }

    /** 고리 줄: 정면 고리 다섯이 한 줄로 동시에(두 마디마다 색을 바꿈), 사이 마디는 국화 짝, 셋째 박엔 아래 가운데 작은 별. */
    private static void ringRow(Ctx c, int i, int bar, int k, double t) {
        if (k == 0 && bar % 2 == 0) {
            String col = c.pal(bar / 2);
            for (int m = 0; m < 5; m++) {
                Shot s = c.air(t, "ring", across(m, 5, 1, 0.8), MID + 22, 15, col);
                s.angle = 0;
                s.pistil = null;
            }
        } else if (k == 0) {
            c.pair(t, "chrysanthemum", 0.5 * W, MID - 10, 26, c.pal(1));
        } else if (k == 2) {
            c.air(t, "peony", 0, LOW + 6, 16, c.pal(2));
        }
    }

    /** 계단: 박마다 한 칸씩 왼쪽 아래에서 오른쪽 위로 오르고, 두 마디 뒤엔 오른쪽 아래에서 왼쪽 위로. 꼭대기는 크게. */
    private static void stairs(Ctx c, int i, int bar, int k, double t) {
        int j = bar * 4 + k, n = j % 8, dir = (j / 8) % 2 == 0 ? 1 : -1;
        Shot s = c.air(t, n == 7 ? c.st.big : c.st.main(bar), across(n, 8, dir, 0.85), LOW + (TOP - LOW - 10) * n / 7.0, n == 7 ? 30 : 20, c.pal(n < 4 ? 0 : 1));
        if (n == 7) s.pistil = c.pal(2);
    }

    // ---- 셈

    /** 8분 물결: 반 박마다 한 발씩 무대를 가로지르고(마디마다 방향을 바꿈), 첫 박엔 맨 위 가운데 큰 것. */
    private static void chase(Ctx c, int i, int bar, int k, double t) {
        int dir = bar % 2 == 0 ? 1 : -1;
        for (int half = 0; half < 2; half++) {
            int n = k * 2 + half;
            c.air(c.t(i, half * 0.5), c.st.main(bar), across(n, 8, dir, 0.85), MID + 28 * Math.sin(Math.PI * n / 7), 19, c.pal(n));
        }
        if (k == 0) c.air(t, c.st.big, 0, TOP - 6, 38, c.pal(2)).tail = true;
    }

    /** V자·X자: 짝수 마디엔 가운데에서 혜성이 반 박마다 점점 눕혀지며 V 로 벌어지고, 홀수 마디엔 양 끝에서 안쪽으로 눕혀 X 로 엇갈린다. */
    private static void vComets(Ctx c, int i, int bar, int k, double t) {
        for (int half = 0; half < 2; half++) {
            int n = k * 2 + half;
            double tt = c.t(i, half * 0.5);
            if (bar % 2 == 0) {
                c.comet(tt, 0, 100, 8 + 32 * n / 7.0, n % 2 == 0 ? 1 : -1, c.pal(0));
            } else {
                int side = n % 2 == 0 ? -1 : 1;
                c.comet(tt, side * 0.85 * W, 100, 30, -side, c.pal(1));
            }
        }
        if (k == 0) {
            if (bar % 2 == 0) c.pair(t, c.st.big, 0.65 * W, HIGH, 32, c.pal(2));
            else c.air(t, c.st.big, 0, HIGH + 8, 36, c.pal(2));
        } else if (k == 2) {
            c.pair(t, c.st.main(bar), 0.35 * W, MID, 22, c.pal(1));
        }
    }

    /** 일렬: 마디 첫 박에 다섯 발이 한 줄로 동시에(마디마다 높은 줄·낮은 줄, 색을 바꿈), 나머지 박엔 짝이 바깥에서 안으로. */
    private static void lines(Ctx c, int i, int bar, int k, double t) {
        if (k == 0) {
            String col = c.pal(bar);
            String type = c.st.main(bar);
            for (int m = 0; m < 5; m++) {
                Shot s = c.air(t, type, across(m, 5, 1, 0.8), bar % 2 == 0 ? HIGH - 4 : LOW + 22, 16, col);
                s.pistil = c.pal(2);
                s.color2 = null;
            }
        } else {
            c.pair(t, c.st.main(bar), (0.9 - 0.27 * k) * W, MID + 5, 20, c.pal(bar + 1));
        }
    }

    /** 피라미드: 박마다 한 층씩 양 끝 아래에서 가운데 꼭대기로 쌓고(∧), 다음 마디는 가운데 아래에서 양 끝 위로(V). */
    private static void pyramid(Ctx c, int i, int bar, int k, double t) {
        String col = c.pal(k % 2 == 0 ? 0 : 1);
        if (bar % 2 == 0) {
            if (k < 3) c.pair(t, c.st.main(bar), (0.8 - 0.27 * k) * W, LOW + 35 * k, 19, col);
            else c.air(t, c.st.big, 0, TOP - 4, 34, c.pal(2)).tail = true;
        } else {
            if (k == 0) c.air(t, c.st.main(bar), 0, LOW, 22, col);
            else c.pair(t, c.st.main(bar), 0.27 * k * W, LOW + 37 * k, 19, col);
        }
    }

    /** 부채 펼치기: 양쪽 두 자리에서 혜성이 반 박마다 기울기를 바꾸며 부채를 펴고(두 자리는 거울), 첫 박엔 바깥 짝, 셋째 박엔 가운데 큰 것. */
    private static void fanSweep(Ctx c, int i, int bar, int k, double t) {
        for (int half = 0; half < 2; half++) {
            int n = k * 2 + half;
            double th = -40 + 80 * n / 7.0, tt = c.t(i, half * 0.5);
            int d = th < 0 ? -1 : 1;
            c.comet(tt, -0.5 * W, 95, Math.abs(th), d, c.pal(0));
            c.comet(tt, 0.5 * W, 95, Math.abs(th), -d, c.pal(1));
        }
        if (k == 0) c.pair(t, c.st.main(bar), 0.82 * W, HIGH - 10, 28, c.pal(2));
        else if (k == 2) c.air(t, c.st.big, 0, HIGH + 10, 34, c.pal(0));
    }

    /** 회전 원: 반 박마다 한 발씩 하늘에 큰 원을 그리며 돌고(한 마디에 한 바퀴, 마디마다 조금씩 돌아감), 색은 일곱 빛깔. 두 마디마다 가운데 토성. */
    private static void circle(Ctx c, int i, int bar, int k, double t) {
        for (int half = 0; half < 2; half++) {
            int n = k * 2 + half;
            double phi = Math.PI / 2 - 2 * Math.PI * n / 8 + bar * Math.PI / 8;
            Shot s = c.air(c.t(i, half * 0.5), "peony", 0.38 * W * Math.cos(phi), MID + 20 + 46 * Math.sin(phi), 14, RAINBOW[(n + bar) % 7]);
            s.pistil = null;
        }
        if (bar % 2 == 0 && k == 0) {
            Shot s = c.air(t, "saturn", 0, MID + 20, 20, c.pal(0));
            s.angle = 15;
        }
    }

    /** 바둑판: 첫 박엔 높은 줄 넷, 셋째 박엔 그 사이사이 낮은 줄 셋(마디마다 색을 바꿈). 센 곳이면 둘째·넷째 박에 가운데 작은 타닥. */
    private static void checker(Ctx c, int i, int bar, int k, double t) {
        String type = c.st.main(bar);
        if (k == 0) {
            for (double x : new double[]{-0.85, -0.28, 0.28, 0.85}) c.air(t, type, x * W, HIGH, 17, c.pal(bar));
        } else if (k == 2) {
            for (double x : new double[]{-0.57, 0, 0.57}) c.air(t, type, x * W, MID - 5, 17, c.pal(bar + 1));
        } else if (c.e > 0.5) {
            c.air(t, "crackle", 0, MID + 20, 13, c.pal(2));
        }
    }

    // ---- 절정

    /** 두 줄: 첫 박에 아래 앞줄 작은 것 일곱 + 위 뒷줄 큰 것 다섯이 한꺼번에, 셋째 박엔 큰 짝, 둘째·넷째 박 뒤엇박엔 지상 불꽃. */
    private static void doubleLine(Ctx c, int i, int bar, int k, double t) {
        if (k == 0) {
            for (int m = 0; m < 7; m++) {
                Shot s = c.air(t, "peony", across(m, 7, 1, 0.84), LOW + 4, 11, c.pal(1));
                s.z = 0;
                s.pistil = null;
            }
            for (int m = 0; m < 5; m++) {
                Shot s = c.air(t, c.st.main(bar), across(m, 5, 1, 0.8), HIGH + 10, 28, c.pal(0));
                s.z = 34;
            }
        } else if (k == 2) {
            c.pair(t, c.st.big, 0.5 * W, MID + 15, 30, c.pal(2));
        } else {
            double off = c.t(i, 0.5);
            for (int side = -1; side <= 1; side += 2) c.mine(off, side * (0.3 + 0.15 * k) * W, 34, 15, c.pal(k));
        }
    }

    /** 교차 사격: 반 박마다 양 끝에서 혜성이 가운데로 눕혀 X 로 엇갈리며 가위처럼 벌어졌다 닫히고, 첫 박엔 맨 위 가운데 큰 것, 셋째 박엔 엇갈리는 자리 위에 짝. */
    private static void crossFire(Ctx c, int i, int bar, int k, double t) {
        for (int half = 0; half < 2; half++) {
            int n = k * 2 + half;
            double tt = c.t(i, half * 0.5), tilt = 20 + 22 * Math.sin(Math.PI * n / 7);
            c.comet(tt, -0.85 * W, 110, tilt, 1, c.pal(0));
            c.comet(tt, 0.85 * W, 110, tilt, -1, c.pal(1));
        }
        if (k == 0) c.air(t, c.st.big, 0, TOP, 40, c.pal(2)).tail = true;
        else if (k == 2) c.pair(t, c.st.main(bar), 0.3 * W, MID + 15, 24, c.pal(bar));
    }

    /** 불꽃 벽: 박마다 한 줄씩 벽돌처럼 엇갈려(홀수 박은 반 칸 옮겨) 아래에서 위로 쌓이고, 둘째·넷째 박 뒤엇박엔 땅에서 지상 불꽃 줄. */
    private static void wall(Ctx c, int i, int bar, int k, double t) {
        int n = k % 2 == 0 ? 5 : 4;
        for (int m = 0; m < n; m++) {
            double x = k % 2 == 0 ? across(m, 5, 1, 0.8) : across(m, 4, 1, 0.6);
            c.air(t, c.st.main(bar), x, 82 + 22 * k, 16, c.pal(k));
        }
        if (k % 2 == 1) {
            double off = c.t(i, 0.5);
            for (int m = 0; m < 4; m++) c.mine(off, across(m, 4, 1, 0.6), 30, 13, c.pal(2));
        }
    }

    /** 꽃: 짝수 마디 첫 박에 가운데 토성 둘레로 여섯 송이가 육각형으로 동시에 피고, 홀수 마디엔 짝이 바깥에서 안으로 모인다. 뒤엇박 지상 불꽃. */
    private static void flower(Ctx c, int i, int bar, int k, double t) {
        if (bar % 2 == 0) {
            if (k == 0) {
                Shot s = c.air(t, "saturn", 0, MID + 25, 24, c.pal(0));
                s.angle = 10;
                for (int m = 0; m < 6; m++) {
                    double phi = Math.PI / 6 + m * Math.PI / 3;
                    c.air(t, m % 2 == 0 ? "chrysanthemum" : "peony", 0.42 * W * Math.cos(phi), MID + 25 + 48 * Math.sin(phi), 16, c.pal(1));
                }
            } else if (k == 2) {
                c.pair(t, c.st.main(bar), 0.8 * W, LOW + 20, 22, c.pal(2));
            }
        } else {
            c.pair(t, c.st.main(bar), (0.85 - 0.22 * k) * W, MID + 8 * k, 22, c.pal(k));
        }
        if (k % 2 == 1) {
            double off = c.t(i, 0.5);
            for (int side = -1; side <= 1; side += 2) c.mine(off, side * 0.45 * W, 32, 15, c.pal(2));
        }
    }

    /** 엇갈린 물결: 반 박마다 높은 물결은 왼→오, 낮은 물결은 오→왼으로 동시에 지나가며 가운데서 엇갈린다. 첫 박엔 맨 위 가운데 큰 것. */
    private static void crossWaves(Ctx c, int i, int bar, int k, double t) {
        for (int half = 0; half < 2; half++) {
            int n = k * 2 + half;
            double tt = c.t(i, half * 0.5);
            c.air(tt, c.st.main(bar), across(n, 8, 1, 0.85), HIGH + 6, 17, c.pal(0));
            c.air(tt, "peony", across(n, 8, -1, 0.85), LOW + 18, 14, c.pal(1)).pistil = null;
        }
        if (k == 0) c.air(t, c.st.big, 0, TOP + 8, 36, c.pal(2)).tail = true;
    }

    /** 부채 벽: 마디 첫 박에 땅에서 부채 셋이 한꺼번에 펴지고 위 뒷줄 큰 불꽃 셋, 셋째 박엔 짝, 둘째·넷째 박 뒤엇박엔 바깥 지상 불꽃. */
    private static void fanWall(Ctx c, int i, int bar, int k, double t) {
        if (k == 0) {
            for (int m = -1; m <= 1; m++) c.fan(t, m * 0.6 * W, 88, 75, 7, m == 0 ? c.pal(2) : null);
            for (int m = -1; m <= 1; m++) {
                Shot s = c.air(t, c.st.big, m * 0.55 * W, HIGH + 10, 32, c.pal(0));
                s.z = 30;
            }
        } else if (k == 2) {
            c.pair(t, c.st.main(bar), 0.4 * W, MID + 5, 24, c.pal(1));
        } else {
            double off = c.t(i, 0.5);
            for (int side = -1; side <= 1; side += 2) c.mine(off, side * 0.72 * W, 32, 15, c.pal(k));
        }
    }

    // ------------------------------------------------------------------ 구간 경계

    /** 드롭: 세 가지(큰 줄 · 큰 꽃 · 피라미드)를 돌아가며. 모두 섬광과 함께. */
    private static void drop(Ctx c, double t, int variant) {
        c.prio = 3;
        c.e = 1;
        c.lv = Level.PEAK;
        switch (Math.floorMod(variant, 3)) {
            case 0 -> {
                // 큰 줄: 큰 불꽃 다섯이 한 줄 + 그 위 가운데 아주 큰 것 + 섬광 셋 + 지상 부채 둘
                String type = c.st.big.equals("palm") ? "palm" : "brocade";
                for (int m = 0; m < 5; m++) {
                    Shot s = c.air(t, m % 2 == 0 ? type : "chrysanthemum", across(m, 5, 1, 0.85), HIGH, 34, c.pal(m % 2 == 0 ? 0 : 2));
                    s.z = 15;
                    s.tail = true;
                }
                Shot g = c.air(t, "chrysanthemum", 0, TOP + 12, 56, c.pal(0));
                g.change = c.pal(2);
                g.z = 30;
                for (int m = -1; m <= 1; m++) c.salute(t, m * 0.58 * W, MID - 10);
                for (int m = -1; m <= 1; m += 2) c.fan(t, m * 0.6 * W, 80, 80, 7, c.pal(1));
            }
            case 1 -> {
                // 큰 꽃: 가운데 토성 + 둘레 여섯 송이 + 섬광 셋 + 가운데에서 V 로 벌어지는 혜성
                Shot s = c.air(t, "saturn", 0, MID + 25, 34, c.pal(0));
                s.angle = 12;
                for (int m = 0; m < 6; m++) {
                    double phi = Math.PI / 6 + m * Math.PI / 3;
                    c.air(t, "chrysanthemum", 0.55 * W * Math.cos(phi), MID + 25 + 56 * Math.sin(phi), 24, c.pal(m % 2 == 0 ? 1 : 2));
                }
                for (int m = -1; m <= 1; m++) c.salute(t, m * 0.75 * W, LOW + 20);
                for (int m = 0; m < 6; m++) c.comet(t, 0, 100, 12 + 9 * (m / 2), m % 2 == 0 ? 1 : -1, c.pal(1));
            }
            default -> {
                // 피라미드: 4-3-2-1 층이 한꺼번에 + 섬광 둘 + 부채 셋
                for (int row = 0; row < 4; row++) {
                    int n = 4 - row;
                    for (int m = 0; m < n; m++) {
                        double x = n == 1 ? 0 : across(m, n, 1, 0.25 * (n - 1));
                        c.air(t, row == 3 ? c.st.big : c.st.main, x, LOW + 36 * row, row == 3 ? 34 : 17, c.pal(row));
                    }
                }
                for (int m = -1; m <= 1; m += 2) c.salute(t, m * 0.8 * W, HIGH - 20);
                for (int m = -1; m <= 1; m++) c.fan(t, m * 0.7 * W, 78, 70, 7, null);
            }
        }
        c.prio = 2;
    }

    /** 확 잦아드는 곳: 버들 커튼, 또는 나이아가라(낮은 말꼬리 아홉이 한 줄로 쏟아지고 위에 버들 셋). */
    private static void calmDown(Ctx c, double t, int variant) {
        c.prio = 2;
        c.e = 0.5;
        if (Math.floorMod(variant, 2) == 0) {
            for (int m = 0; m < 5; m++) {
                Shot w = c.air(t, "willow", across(m, 5, 1, 0.85), HIGH - 5, 34, m % 2 == 0 ? c.pal(0) : null);
                w.intensity = 0.85;
            }
        } else {
            for (int m = 0; m < 9; m++) {
                Shot s = c.air(t, "horsetail", across(m, 9, 1, 0.88), LOW + 4, 18, null);
                s.intensity = 0.8;
            }
            for (int m = -1; m <= 1; m++) c.air(t, "willow", m * 0.55 * W, HIGH, 34, c.pal(0));
        }
    }

    /** 드롭 앞 두 마디: 혜성이 박마다, 마지막 마디는 반 박마다 안쪽으로 모이며 끌어올린다. */
    private static void buildUp(List<Shot> out, MusicAnalysis a, MusicAnalysis.Section prev, int dropBeat) {
        int from = Math.max(prev.from(), dropBeat - 8);
        for (int i = from; i < dropBeat; i++) {
            double t = a.beats[i];
            boolean lastBar = i >= dropBeat - 4;
            int n = lastBar ? 2 : 1;
            double next = i + 1 < a.beats.length ? a.beats[i + 1] : t + a.beatLength();
            for (int j = 0; j < n; j++) {
                double tt = t + (next - t) * j / n;
                double f = (i - from + j / (double) n) / Math.max(1, dropBeat - from);
                for (int side = -1; side <= 1; side += 2) {
                    Shot c = new Shot(tt, "comet", 2);
                    c.x = side * W * (0.9 - 0.6 * f);
                    c.z = -4;
                    c.h = 55 + 45 * f;
                    c.tilt = 12;
                    c.azimuth = side > 0 ? 180 : 0;
                    out.add(c);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 피날레

    /** 피날레: {구간, 첫 박, 끝 박}. 곡 뒤쪽 절반의 마지막 센 구간(없으면 가장 센 구간)의 끝 네 마디. */
    private static int[] finaleRange(MusicAnalysis a) {
        int fin = -1;
        for (int si = a.sections.size() - 1; si >= 0; si--) {
            MusicAnalysis.Section s = a.sections.get(si);
            if (a.beats[s.from()] < a.duration * 0.5) break;
            if (s.energy() >= 0.5) {
                fin = si;
                break;
            }
        }
        if (fin < 0) {
            double best = -1;
            for (int si = 0; si < a.sections.size(); si++) {
                if (a.sections.get(si).energy() > best) {
                    best = a.sections.get(si).energy();
                    fin = si;
                }
            }
        }
        MusicAnalysis.Section s = a.sections.get(fin);
        int from = Math.max(s.from(), s.to() - 16);
        int down = from;
        while (down < s.to() && a.beatInBar(down) != 0) down++;
        if (s.to() - down >= 8) from = down;
        return new int[]{fin, from, s.to()};
    }

    /**
     * 끝 네 마디: 왼→오 8분 물결 → 오→왼 물결 → 박마다 두 줄 → 엇갈린 물결과 지상 불꽃. 그리고 끝에서 금빛 왕관(가무로 일곱 줄 +
     * 높이 깜빡이 + 섬광 + 부채). 곡 끝 마지막 센 타격이 따로 있으면 가무로 왕관을 한 번 더.
     */
    private static void finale(Ctx c, int[] fin, List<Style> styles) {
        MusicAnalysis a = c.a;
        int nb = a.beats.length;
        MusicAnalysis.Section s = a.sections.get(fin[0]);
        c.st = styles.get(fin[0]);
        c.mirror = 1;
        c.lv = Level.PEAK;
        c.prio = 3;
        for (int i = fin[1]; i < fin[2]; i++) {
            if (a.beats[i] > a.contentEnd) break;
            int j = i - fin[1], bar = j / 4, k = j % 4;
            double t = a.beats[i];
            c.at(i);
            c.e = Math.max(c.e, 0.8);
            switch (Math.min(bar, 3)) {
                case 0, 1 -> {
                    int dir = bar == 0 ? 1 : -1;
                    for (int half = 0; half < 2; half++) {
                        int n = k * 2 + half;
                        c.air(c.t(i, half * 0.5), c.st.main(bar), across(n, 8, dir, 0.88), MID + 35 * Math.sin(Math.PI * n / 7), 20, c.pal(n));
                    }
                    if (k == 0) c.pair(t, c.st.big, 0.6 * W, TOP - 8, 36, c.pal(2));
                }
                case 2 -> {
                    for (int m = 0; m < 5; m++) c.air(t, c.st.main, across(m, 5, 1, 0.82), k % 2 == 0 ? HIGH : LOW + 26, 17, c.pal(k));
                    if (k % 2 == 1) {
                        double off = c.t(i, 0.5);
                        for (int m = 0; m < 4; m++) c.mine(off, across(m, 4, 1, 0.65), 34, 15, c.pal(2));
                    }
                }
                default -> {
                    for (int half = 0; half < 2; half++) {
                        int n = k * 2 + half;
                        double tt = c.t(i, half * 0.5);
                        c.air(tt, "crossette", across(n, 8, 1, 0.85), HIGH + 6, 22, c.pal(0));
                        c.air(tt, "peony", across(n, 8, -1, 0.85), LOW + 20, 15, c.pal(1));
                    }
                    double off = c.t(i, 0.5);
                    for (int side = -1; side <= 1; side += 2) c.mine(off, side * (0.2 + 0.2 * k) * W, 36, 16, c.pal(k));
                }
            }
        }
        double tEnd = s.to() < nb ? a.beats[s.to()] : Math.min(a.contentEnd, a.beats[nb - 1] + a.beatLength());
        crown(c, tEnd, true);

        // 곡 끝 마지막 센 타격 (피날레와 2초 넘게 떨어져 있으면)
        MusicAnalysis.Hit last = null;
        for (MusicAnalysis.Hit h : a.hits) {
            if (h.t() < a.contentEnd - 6 || h.t() > a.contentEnd) continue;
            if (last == null || h.strength() > last.strength()) last = h;
        }
        if (last != null && last.strength() > 0.6 && last.t() - tEnd > 2) {
            c.st = styles.get(styles.size() - 1);
            crown(c, last.t(), false);
        }
        c.prio = 2;
    }

    /** 금빛 왕관. big: 가무로 일곱 줄 + 그 위 깜빡이 다섯 + 섬광 넷 + 부채 셋, 아니면 가무로 셋. */
    private static void crown(Ctx c, double t, boolean big) {
        c.prio = 3;
        c.e = 1;
        int n = big ? 7 : 3;
        for (int m = 0; m < n; m++) {
            Shot s = c.air(t, "kamuro", big ? across(m, 7, 1, 0.9) : (m - 1) * 0.62 * W, HIGH + 12 + (m % 2) * 8, big ? 44 : 46, null);
            s.z = 18;
            s.tail = true;
            s.intensity = 1.2;
            s.pistil = m == n / 2 ? c.pal(0) : null;
        }
        if (!big) return;
        for (int m = 0; m < 5; m++) {
            Shot s = c.air(t, "strobe", across(m, 5, 1, 0.7), TOP + 18, 24, "white");
            s.z = 30;
            s.pistil = null;
        }
        for (int m = 0; m < 4; m++) c.salute(t, across(m, 4, 1, 0.7), MID - 10);
        for (int m = -1; m <= 1; m++) c.fan(t, m * 0.5 * W, 90, 85, 9, null);
    }

    // ------------------------------------------------------------------ 박에 맞추기

    /**
     * 쏘아 올리는 소리도 박에 오게: 높이로 정해지는 오르는 시간(약 3초)을 가장 가까운 박까지, 박이 0.3초보다 멀면 반 박까지 늘이거나 줄인다.
     * 터지는 시각은 그대로이고 오르는 속도만 10% 안쪽으로 바뀐다. 그러면 발사음이 박·반 박 위에서 북처럼 울린다.
     */
    static void alignLaunches(List<Shot> shots, MusicAnalysis a) {
        for (Shot s : shots) {
            ShellType type = ShellType.byId(s.type);
            if (type == null || type.ground) continue;
            double natural = ShellType.liftTime(Double.isNaN(s.h) ? type.height : Math.max(20, Math.min(220, s.h)));
            double want = s.t - natural;
            double beat = gridPoint(a, want, 1), g = Math.abs(beat - want) <= 0.3 ? beat : gridPoint(a, want, 0.5);
            double lift = s.t - g;
            if (Math.abs(lift - natural) <= 0.4 && lift >= 1.0) s.lift = lift;
        }
    }

    /** x 에 가장 가까운 박 격자(step 1 = 박, 0.5 = 반 박)의 시각. 첫 박 앞·끝 박 뒤는 박 길이로 늘여 잰다. */
    static double gridPoint(MusicAnalysis a, double x, double step) {
        double[] b = a.beats;
        int n = b.length;
        double len = a.beatLength(), pos;
        if (x <= b[0]) pos = (x - b[0]) / len;
        else if (x >= b[n - 1]) pos = n - 1 + (x - b[n - 1]) / len;
        else {
            int lo = 0, hi = n - 1;   // b[lo] <= x < b[hi]
            while (hi - lo > 1) {
                int m = (lo + hi) >>> 1;
                if (b[m] <= x) lo = m;
                else hi = m;
            }
            pos = lo + (x - b[lo]) / (b[lo + 1] - b[lo]);
        }
        double q = Math.round(pos / step) * step;
        if (q <= 0) return b[0] + q * len;
        if (q >= n - 1) return b[n - 1] + (q - (n - 1)) * len;
        int i = (int) Math.floor(q);
        return b[i] + (q - i) * (b[i + 1] - b[i]);
    }

    private static int nearestBeat(double[] beats, double t) {
        int lo = 0, hi = beats.length - 1;
        if (hi < 0) return -1;
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (beats[m] < t) lo = m + 1;
            else hi = m;
        }
        if (lo > 0 && Math.abs(beats[lo - 1] - t) < Math.abs(beats[lo] - t)) lo--;
        return lo;
    }

    /**
     * 1초 안에 너무 많이 터지지 않게(보통 14발, 드롭·피날레 같은 큰 순간은 30발), 전체는 {@link #MAX_CUES} 까지.
     * 중요한 것부터 받아들이고, 같은 중요도면 시간 순서.
     */
    private static List<Shot> thin(List<Shot> all) {
        List<Shot> order = new ArrayList<>(all);
        order.sort(Comparator.<Shot>comparingInt(s -> -s.priority).thenComparingDouble(s -> s.t));
        List<Double> taken = new ArrayList<>();
        List<Shot> kept = new ArrayList<>();
        for (Shot s : order) {
            if (kept.size() >= MAX_CUES) break;
            int limit = s.priority >= 3 ? 30 : 14;
            int lo = lowerBound(taken, s.t - 0.5), hi = lowerBound(taken, s.t + 0.5);
            if (hi - lo >= limit) continue;
            taken.add(lowerBound(taken, s.t), s.t);   // 정렬을 지키며 끼운다
            kept.add(s);
        }
        return kept;
    }

    private static int lowerBound(List<Double> v, double x) {
        int lo = 0, hi = v.size();
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (v.get(m) < x) lo = m + 1;
            else hi = m;
        }
        return lo;
    }

    // ------------------------------------------------------------------ JSON

    private static String toJson(String name, String title, String url, MusicAnalysis a, List<Shot> shots, SplittableRandom r,
                                 List<double[]> formAt, List<String> formNames) {
        StringBuilder b = new StringBuilder(shots.size() * 110 + 512);
        b.append("{\n  \"name\": ").append(str(name)).append(",\n");
        b.append(String.format(Locale.ROOT, "  \"wind\": [%.1f, 0],\n", 1.0 + r.nextDouble()));
        b.append("  \"music\": {\"url\": ").append(str(url)).append(", \"title\": ").append(str(title)).append(", \"start\": 0},\n");
        b.append(String.format(Locale.ROOT, "  \"auto\": {\"gen\": %d, \"sig\": \"\", \"bpm\": %.1f, \"beats\": %d, \"sections\": %d, \"duration\": %.1f,\n",
                VERSION, a.bpm, a.beats.length, a.sections.size(), a.duration));
        // 악구마다 쓴 포메이션 (손으로 고칠 때 어디가 무엇인지 찾기 쉽게)
        b.append("    \"forms\": [");
        for (int i = 0; i < formNames.size(); i++) {
            if (i > 0) b.append(", ");
            b.append("{\"t\": ").append(num(formAt.get(i)[0], 2)).append(", \"form\": ").append(str(formNames.get(i))).append('}');
        }
        b.append("]},\n");
        b.append("  \"cues\": [\n");
        for (int i = 0; i < shots.size(); i++) {
            Shot s = shots.get(i);
            b.append("    {\"t\": ").append(num(s.t, 3)).append(", \"type\": \"").append(s.type).append('"');
            if (s.shape != null) b.append(", \"shape\": \"").append(s.shape).append('"');
            if (Math.abs(s.x) > 1e-6) b.append(", \"x\": ").append(num(s.x, 1));
            if (Math.abs(s.z) > 1e-6) b.append(", \"z\": ").append(num(s.z, 1));
            if (!Double.isNaN(s.h)) b.append(", \"h\": ").append(num(Math.max(20, Math.min(220, s.h)), 1));
            if (!Double.isNaN(s.size)) b.append(", \"size\": ").append(num(Math.max(6, Math.min(80, s.size)), 1));
            if (s.color != null) b.append(", \"color\": \"").append(s.color).append('"');
            if (s.color2 != null) b.append(", \"color2\": \"").append(s.color2).append('"');
            if (s.change != null) b.append(", \"change\": \"").append(s.change).append('"');
            if (s.pistil != null) b.append(", \"pistil\": \"").append(s.pistil).append('"');
            if (s.count > 0) b.append(", \"count\": ").append(s.count);
            if (s.tilt > 0.05) b.append(", \"tilt\": ").append(num(s.tilt, 1)).append(", \"azimuth\": ").append(num(s.azimuth, 0));
            if (!Double.isNaN(s.angle)) b.append(", \"angle\": ").append(num(s.angle, 0));
            if (!Double.isNaN(s.spread)) b.append(", \"spread\": ").append(num(s.spread, 0));
            if (!Double.isNaN(s.lift)) b.append(", \"lift\": ").append(num(s.lift, 3));
            if (s.crackle) b.append(", \"crackle\": true");
            if (s.whistle) b.append(", \"whistle\": true");
            if (s.tail) b.append(", \"tail\": true");
            if (Math.abs(s.intensity - 1) > 0.005) b.append(", \"intensity\": ").append(num(Math.max(0.1, Math.min(2, s.intensity)), 2));
            b.append(i + 1 < shots.size() ? "},\n" : "}\n");
        }
        b.append("  ]\n}\n");
        return b.toString();
    }

    private static String str(String s) {
        return new JsonPrimitive(s == null ? "" : s).toString();
    }

    private static String num(double v, int digits) {
        String f = String.format(Locale.ROOT, "%." + digits + "f", v);
        if (f.contains(".")) {
            f = f.replaceAll("0+$", "");
            if (f.endsWith(".")) f = f.substring(0, f.length() - 1);
        }
        return f.equals("-0") ? "0" : f;
    }
}
