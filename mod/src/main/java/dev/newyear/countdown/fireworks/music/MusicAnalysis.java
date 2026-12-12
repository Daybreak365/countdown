package dev.newyear.countdown.fireworks.music;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 음악 분석. 모노 22050 Hz 소리에서 박(비트)·마디 첫 박·박마다의 세기·구간(전주·벌스·후렴·드롭…)·센 타격을 찾는다.
 * 서버에서 곡마다 한 번만 하고, 그 결과로 대본({@link Choreographer})을 만든다.
 *
 * <ul>
 * <li>소리 → 짧은 구간 스펙트럼(2048 표본, 11.6 ms 간격) → 로그 대역 48개 → 대역이 커진 만큼의 합(스펙트럼 플럭스) = 시작 세기 곡선.</li>
 * <li>빠르기: 시작 세기 곡선의 자기상관에서 50~220 BPM 사이, 120 BPM 쪽을 조금 더 믿는다.</li>
 * <li>박: 동적 계획법(Ellis 2007) — 박마다 시작 세기가 크고, 박 사이가 빠르기와 어긋날수록 벌점.</li>
 * <li>마디 첫 박: 4박 중 저음 타격과 화음 바뀜이 가장 많이 몰린 자리.</li>
 * <li>구간: 마디마다 화음(크로마)·세기·밝기를 모아 자기유사 행렬의 경계(Foote 노벨티)와 세기 급변을 찾는다.
 *     비슷한 구간(되풀이되는 후렴)은 같은 이름표를 받아 같은 모습으로 연출된다.</li>
 * </ul>
 */
public final class MusicAnalysis {
    public static final int SR = 22050;
    static final int N = 2048, NS = 1024, HOP = 256;
    static final double FPS = SR / (double) HOP;
    private static final int BANDS = 48;
    private static final double F_LO = 30, F_HI = 11000;

    /** 구간: 박 [from, to). energy 0..1, label 은 비슷한 구간끼리 같은 수. */
    public record Section(int from, int to, double energy, int label, double bright, boolean drop, boolean build) {
        public int beats() {
            return to - from;
        }
    }

    /** 센 타격. band 0 저음, 1 가운데, 2 높은 소리. strength 0..1 (곡 안 순위). */
    public record Hit(double t, double strength, int band) {}

    public final double duration;
    public final double bpm;
    /** 박 시각(초). */
    public final double[] beats;
    /** beats[i] 가 마디 첫 박 ⇔ floorMod(i - phase, 4) == 0. */
    public final int phase;
    /** 박마다 0..1: 세기(크기·바쁨·저음을 섞은 곡 안의 상대값), 크기, 밝기, 저음 타격, 높은 소리 타격. */
    public final double[] energy, loud, bright, bass, high;
    public final List<Section> sections;
    public final List<Hit> hits;
    /** 소리가 실제로 있는 첫·끝 시각(초). */
    public final double contentStart, contentEnd;

    private MusicAnalysis(double duration, double bpm, double[] beats, int phase, double[] energy, double[] loud, double[] bright,
                          double[] bass, double[] high, List<Section> sections, List<Hit> hits, double contentStart, double contentEnd) {
        this.duration = duration;
        this.bpm = bpm;
        this.beats = beats;
        this.phase = phase;
        this.energy = energy;
        this.loud = loud;
        this.bright = bright;
        this.bass = bass;
        this.high = high;
        this.sections = sections;
        this.hits = hits;
        this.contentStart = contentStart;
        this.contentEnd = contentEnd;
    }

    public boolean downbeat(int i) {
        return Math.floorMod(i - phase, 4) == 0;
    }

    /** 박 i 의 마디 안 자리 (0 = 첫 박). */
    public int beatInBar(int i) {
        return Math.floorMod(i - phase, 4);
    }

    public double beatLength() {
        return 60.0 / bpm;
    }

    public Section sectionAt(int beat) {
        for (Section s : sections) if (beat >= s.from && beat < s.to) return s;
        return sections.get(sections.size() - 1);
    }

    // ------------------------------------------------------------------ 분석

    public static MusicAnalysis analyze(float[] pcm) {
        if (pcm.length < SR * 8) throw new IllegalArgumentException("곡이 너무 짧습니다 (8초 이상)");
        double duration = pcm.length / (double) SR;
        int frames = pcm.length / HOP + 1;

        // ---- 1) 스펙트럼. 시작 세기·크기는 짧은 창(1024, 46 ms: 타격 직전부터 반응하지 않게),
        //         화음·밝기는 긴 창(2048: 음 높이를 가르려고)
        double[] win = hann(N), winS = hann(NS);
        int[] bandOf = new int[NS / 2 + 1];
        for (int k = 0; k <= NS / 2; k++) {
            double f = k * (double) SR / NS;
            bandOf[k] = f < F_LO ? -1 : Math.min(BANDS - 1, (int) (BANDS * Math.log(f / F_LO) / Math.log(F_HI / F_LO)));
        }
        int[] pcOf = new int[N / 2 + 1];
        for (int k = 0; k <= N / 2; k++) {
            double f = k * (double) SR / N;
            pcOf[k] = f < 55 || f > 4200 ? -1 : Math.floorMod((int) Math.round(12 * Math.log(f / 440.0) / Math.log(2)) + 69, 12);
        }
        float[] band = new float[frames * BANDS];
        float[] rmsDb = new float[frames];
        float[] centroid = new float[frames];
        float[] chroma = new float[frames * 12];
        Fft fft = new Fft(N), fftS = new Fft(NS);
        double[] re = new double[N], im = new double[N], reS = new double[NS], imS = new double[NS];
        double maxPow = 1e-12;
        for (int f = 0; f < frames; f++) {
            int c = f * HOP - N / 2, cS = f * HOP - NS / 2;
            for (int i = 0; i < N; i++) {
                int j = c + i;
                re[i] = (j >= 0 && j < pcm.length ? pcm[j] : 0) * win[i];
                im[i] = 0;
            }
            double sq = 0;
            for (int i = 0; i < NS; i++) {
                int j = cS + i;
                double v = j >= 0 && j < pcm.length ? pcm[j] : 0;
                sq += v * v;
                reS[i] = v * winS[i];
                imS[i] = 0;
            }
            rmsDb[f] = (float) (10 * Math.log10(sq / NS + 1e-12));
            fft.transform(re, im);
            fftS.transform(reS, imS);
            for (int k = 1; k <= NS / 2; k++) {
                if (bandOf[k] >= 0) band[f * BANDS + bandOf[k]] += (float) (reS[k] * reS[k] + imS[k] * imS[k]);
            }
            double num = 0, den = 0;
            for (int k = 1; k <= N / 2; k++) {
                double mag = Math.sqrt(re[k] * re[k] + im[k] * im[k]);
                if (pcOf[k] >= 0) chroma[f * 12 + pcOf[k]] += (float) mag;
                num += k * mag;
                den += mag;
            }
            centroid[f] = (float) (den > 1e-9 ? num / den * SR / N : 0);
            for (int b = 0; b < BANDS; b++) maxPow = Math.max(maxPow, band[f * BANDS + b]);
        }
        // 가장 센 대역 기준 dB, 80 dB 아래는 자른다
        double floor = 10 * Math.log10(maxPow) - 80;
        for (int i = 0; i < band.length; i++) band[i] = (float) Math.max(floor, 10 * Math.log10(band[i] + 1e-20));

        // ---- 2) 시작 세기 (스펙트럼 플럭스, 주파수 쪽 최대값 거르개로 떨림에 덜 속는다)
        int lowTop = bandIndex(200), midTop = bandIndex(2000);
        double[] onset = new double[frames], fLow = new double[frames], fMid = new double[frames], fHigh = new double[frames];
        for (int f = 1; f < frames; f++) {
            double s = 0, sl = 0, sm = 0, sh = 0;
            for (int b = 0; b < BANDS; b++) {
                double ref = band[(f - 1) * BANDS + b];
                if (b > 0) ref = Math.max(ref, band[(f - 1) * BANDS + b - 1]);
                if (b < BANDS - 1) ref = Math.max(ref, band[(f - 1) * BANDS + b + 1]);
                double d = band[f * BANDS + b] - ref;
                if (d <= 0) continue;
                s += d;
                if (b < lowTop) sl += d;
                else if (b < midTop) sm += d;
                else sh += d;
            }
            onset[f] = s / BANDS;
            fLow[f] = sl / Math.max(1, lowTop);
            fMid[f] = sm / Math.max(1, midTop - lowTop);
            fHigh[f] = sh / Math.max(1, BANDS - midTop);
        }
        double sd = std(onset);
        if (sd < 1e-9) throw new IllegalArgumentException("소리가 거의 없습니다");
        double[] on = new double[frames];
        for (int f = 0; f < frames; f++) on[f] = onset[f] / sd;

        // 소리가 있는 구간
        float maxDb = -200;
        for (float v : rmsDb) maxDb = Math.max(maxDb, v);
        int cs = 0, ce = frames - 1;
        while (cs < frames - 1 && rmsDb[cs] < maxDb - 40) cs++;
        while (ce > cs && rmsDb[ce] < maxDb - 40) ce--;
        double contentStart = cs / FPS, contentEnd = ce / FPS;

        // ---- 3) 빠르기
        double period = tempoPeriod(on);
        double bpm = 60 * FPS / period;

        // ---- 4) 박. 찾은 박들로 빠르기를 소수 프레임까지 다시 맞춰 한 번 더 (조용한 곳에서 박이 밀리지 않게)
        int[] beatFrames = trackBeats(on, period);
        if (beatFrames.length < 8) throw new IllegalArgumentException("박자를 찾지 못했습니다");
        double refined = slope(beatFrames);
        if (Math.abs(refined - period) / period < 0.03) {
            int[] again = trackBeats(on, refined);
            if (again.length >= 8) {
                period = refined;
                beatFrames = again;
            }
        }
        bpm = 60 * FPS / period;
        // 박이 띄엄띄엄한 곳(박자가 바뀐 곳 등)을 빠르기로 메워 마디 세기가 어긋나지 않게
        beatFrames = fillGaps(beatFrames, period);
        int nb = beatFrames.length;
        double[] beats = new double[nb];
        for (int i = 0; i < nb; i++) beats[i] = beatFrames[i] / FPS;

        // ---- 5) 박마다 특징
        double[] bLoud = new double[nb], bBusy = new double[nb], bLow = new double[nb], bHigh = new double[nb], bBright = new double[nb];
        double[][] bChroma = new double[nb][12];
        for (int i = 0; i < nb; i++) {
            int a = beatFrames[i];
            int b = i + 1 < nb ? beatFrames[i + 1] : Math.min(frames, a + (int) Math.round(period));
            b = Math.max(a + 1, Math.min(frames, b));
            double l = 0, busy = 0, lo = 0, hi = 0, br = 0;
            for (int f = a; f < b; f++) {
                l += Math.pow(10, rmsDb[f] / 10);
                busy += on[f];
                br += centroid[f];
                for (int p = 0; p < 12; p++) bChroma[i][p] += chroma[f * 12 + p];
            }
            // 박 바로 그 자리의 타격 (±35 ms)
            for (int f = Math.max(0, a - 3); f <= Math.min(frames - 1, a + 3); f++) {
                lo = Math.max(lo, fLow[f]);
                hi = Math.max(hi, fHigh[f]);
            }
            int n = b - a;
            bLoud[i] = 10 * Math.log10(l / n + 1e-12);
            bBusy[i] = busy / n;
            bLow[i] = lo;
            bHigh[i] = hi;
            bBright[i] = br / n;
            normalize(bChroma[i]);
        }
        double[] loud = blend(rank(bLoud), robust(bLoud), 0.5);
        double[] busyN = rank(bBusy);
        double[] bassN = rank(bLow);
        double[] highN = rank(bHigh);
        double[] brightN = blend(rank(bBright), robust(bBright), 0.5);
        double[] energy = new double[nb];
        for (int i = 0; i < nb; i++) energy[i] = 0.55 * loud[i] + 0.25 * busyN[i] + 0.20 * bassN[i];
        energy = smooth(energy, 1);

        // ---- 6) 마디 첫 박
        double[] change = new double[nb];
        for (int i = 1; i < nb; i++) change[i] = 1 - dot(bChroma[i - 1], bChroma[i]);
        double[] zLow = zscore(bLow), zChange = zscore(change), zLoud = zscore(diff(bLoud));
        int phase = 0;
        double best = -1e18;
        for (int p = 0; p < 4; p++) {
            double s = 0;
            int n = 0;
            for (int i = p; i < nb; i += 4) {
                s += zLow[i] + 1.2 * zChange[i] + 0.4 * zLoud[i];
                n++;
            }
            s /= Math.max(1, n);
            if (s > best) {
                best = s;
                phase = p;
            }
        }

        // ---- 7) 구간
        List<Section> sections = sections(nb, phase, bChroma, energy, brightN, bassN, busyN);

        // ---- 8) 센 타격
        List<Hit> hits = hits(on, fLow, fMid, fHigh);

        return new MusicAnalysis(duration, bpm, beats, phase, energy, loud, brightN, bassN, highN, sections, hits, contentStart, contentEnd);
    }

    private static int bandIndex(double hz) {
        return Math.max(1, Math.min(BANDS - 1, (int) (BANDS * Math.log(hz / F_LO) / Math.log(F_HI / F_LO))));
    }

    // ------------------------------------------------------------------ 빠르기·박

    /** 박 사이 간격(프레임, 소수). */
    static double tempoPeriod(double[] on) {
        int n = on.length;
        double mean = 0;
        for (double v : on) mean += v;
        mean /= n;
        int minLag = (int) Math.floor(FPS * 60 / 220), maxLag = (int) Math.ceil(FPS * 60 / 50);
        double[] ac = new double[maxLag + 2];
        for (int lag = minLag - 1; lag <= maxLag + 1; lag++) {
            double s = 0;
            for (int t = 0; t + lag < n; t++) s += (on[t] - mean) * (on[t + lag] - mean);
            ac[lag] = s / (n - lag);
        }
        int bestLag = minLag;
        double best = -1e18;
        for (int lag = minLag; lag <= maxLag; lag++) {
            double bpm = 60 * FPS / lag;
            double lg = Math.log(bpm / 120) / Math.log(2);
            double w = Math.exp(-0.5 * lg * lg);
            // 꼭대기만 본다
            if (ac[lag] < ac[lag - 1] || ac[lag] < ac[lag + 1]) continue;
            double s = ac[lag] * w;
            if (s > best) {
                best = s;
                bestLag = lag;
            }
        }
        // 포물선으로 소수 자리까지
        double a = ac[bestLag - 1], b = ac[bestLag], c = ac[bestLag + 1];
        double den = a - 2 * b + c;
        double off = Math.abs(den) > 1e-12 ? 0.5 * (a - c) / den : 0;
        return bestLag + Math.max(-0.5, Math.min(0.5, off));
    }

    /** 박 번호에 대한 박 프레임의 최소제곱 기울기 = 평균 박 간격. */
    static double slope(int[] beats) {
        int n = beats.length;
        double mi = (n - 1) / 2.0, mf = 0;
        for (int b : beats) mf += b;
        mf /= n;
        double num = 0, den = 0;
        for (int i = 0; i < n; i++) {
            num += (i - mi) * (beats[i] - mf);
            den += (i - mi) * (i - mi);
        }
        return den > 0 ? num / den : 0;
    }

    static double[] hann(int n) {
        double[] w = new double[n];
        for (int i = 0; i < n; i++) w[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / n);
        return w;
    }

    /** Ellis(2007) 동적 계획법 박 추적. 박 프레임 번호. */
    static int[] trackBeats(double[] on, double period) {
        int n = on.length;
        // 박 자리 점수: 시작 세기를 박 간격에 맞춘 가우스로 흐린다
        int half = (int) Math.round(period);
        double[] g = new double[2 * half + 1];
        for (int j = -half; j <= half; j++) {
            double x = j * 32.0 / period;
            g[j + half] = Math.exp(-0.5 * x * x);
        }
        double[] local = new double[n];
        double maxLocal = 0;
        for (int i = 0; i < n; i++) {
            double s = 0;
            for (int j = -half; j <= half; j++) {
                int k = i + j;
                if (k >= 0 && k < n) s += on[k] * g[j + half];
            }
            local[i] = s;
            maxLocal = Math.max(maxLocal, s);
        }
        double tight = 100;
        int lo = (int) Math.round(2 * period), hi = (int) Math.round(period / 2);
        double[] txw = new double[lo - hi + 1];
        for (int d = hi; d <= lo; d++) {
            double l = Math.log(d / period);
            txw[d - hi] = -tight * l * l;
        }
        double[] cum = new double[n];
        int[] back = new int[n];
        boolean first = true;
        double thresh = 0.01 * maxLocal;
        for (int i = 0; i < n; i++) {
            double bestS = -1e18;
            int bestP = -1;
            for (int d = hi; d <= lo; d++) {
                int p = i - d;
                double s = txw[d - hi] + (p >= 0 ? cum[p] : 0);
                if (s > bestS) {
                    bestS = s;
                    bestP = p;
                }
            }
            cum[i] = local[i] + bestS;
            if (first && local[i] < thresh) {
                back[i] = -1;
            } else {
                back[i] = bestP;
                first = false;
            }
        }
        // 마지막 박: 꼭대기들의 중앙값 절반을 넘는 가장 늦은 꼭대기
        List<Integer> peaks = new ArrayList<>();
        for (int i = 1; i < n - 1; i++) if (cum[i] > cum[i - 1] && cum[i] >= cum[i + 1]) peaks.add(i);
        if (peaks.isEmpty()) return new int[0];
        double[] pv = new double[peaks.size()];
        for (int i = 0; i < pv.length; i++) pv[i] = cum[peaks.get(i)];
        double med = median(pv);
        int last = peaks.get(peaks.size() - 1);
        for (int i = peaks.size() - 1; i >= 0; i--) {
            if (cum[peaks.get(i)] > 0.5 * med) {
                last = peaks.get(i);
                break;
            }
        }
        List<Integer> bs = new ArrayList<>();
        for (int b = last; b >= 0; b = back[b]) bs.add(0, b);
        // 앞뒤의 힘없는 박(조용한 전주·끝 여운)은 뺀다
        int m = bs.size();
        double[] at = new double[m];
        for (int i = 0; i < m; i++) at[i] = local[bs.get(i)];
        double[] sm = new double[m];
        double[] hw = {0.25, 0.75, 1.0, 0.75, 0.25};
        for (int i = 0; i < m; i++) {
            double s = 0;
            for (int j = -2; j <= 2; j++) if (i + j >= 0 && i + j < m) s += at[i + j] * hw[j + 2];
            sm[i] = s;
        }
        double rms = 0;
        for (double v : sm) rms += v * v;
        rms = Math.sqrt(rms / Math.max(1, m));
        int a = 0, b = m - 1;
        while (a < m && sm[a] <= 0.5 * rms) a++;
        while (b > a && sm[b] <= 0.5 * rms) b--;
        int[] out = new int[Math.max(0, b - a + 1)];
        for (int i = a; i <= b; i++) out[i - a] = bs.get(i);
        return out;
    }

    /** 박 사이가 1.6 박을 넘으면 그 사이를 고르게 채운다. */
    static int[] fillGaps(int[] beats, double period) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < beats.length; i++) {
            if (i > 0) {
                int gap = beats[i] - beats[i - 1];
                int k = (int) Math.round(gap / period);
                if (gap > 1.6 * period && k >= 2) {
                    for (int j = 1; j < k; j++) out.add(beats[i - 1] + (int) Math.round(gap * j / (double) k));
                }
            }
            out.add(beats[i]);
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    // ------------------------------------------------------------------ 구간

    private static List<Section> sections(int nb, int phase, double[][] chroma, double[] energy, double[] bright, double[] bass, double[] busy) {
        // 마디 첫 박 목록 (첫 마디 앞의 못갖춘마디는 0 부터)
        List<Integer> bars = new ArrayList<>();
        bars.add(0);
        for (int i = 1; i < nb; i++) if (Math.floorMod(i - phase, 4) == 0) bars.add(i);
        if (bars.get(bars.size() - 1) != nb) bars.add(nb);
        int nbar = bars.size() - 1;
        double[][] v = new double[nbar][];
        double[] barE = new double[nbar];
        for (int j = 0; j < nbar; j++) {
            int a = bars.get(j), b = Math.max(a + 1, bars.get(j + 1));
            double[] c = new double[12];
            double e = 0, br = 0, bs = 0, bu = 0;
            for (int i = a; i < Math.min(b, nb); i++) {
                for (int p = 0; p < 12; p++) c[p] += chroma[i][p];
                e += energy[i];
                br += bright[i];
                bs += bass[i];
                bu += busy[i];
            }
            int n = Math.max(1, Math.min(b, nb) - a);
            normalize(c);
            e /= n;
            barE[j] = e;
            double[] f = new double[16];
            System.arraycopy(c, 0, f, 0, 12);
            f[12] = e * 2.5;
            f[13] = br / n * 1.2;
            f[14] = bs / n * 1.2;
            f[15] = bu / n * 1.0;
            v[j] = f;
        }
        // Foote 노벨티: 경계 j 는 마디 j-1 과 j 사이
        int K = 4;
        double[] nov = new double[nbar + 1];
        double[] gk = new double[2 * K];
        for (int a = -K; a < K; a++) {
            double x = (a + 0.5) / (K * 0.5);
            gk[a + K] = Math.exp(-0.5 * x * x);
        }
        for (int j = 1; j < nbar; j++) {
            double s = 0, wsum = 0;
            for (int a = -K; a < K; a++) {
                int ja = j + a;
                if (ja < 0 || ja >= nbar) continue;
                for (int b = -K; b < K; b++) {
                    int jb = j + b;
                    if (jb < 0 || jb >= nbar) continue;
                    double sim = Math.exp(-dist2(v[ja], v[jb]) / 1.2);
                    double sign = (a < 0) == (b < 0) ? 1 : -1;
                    double w = gk[a + K] * gk[b + K];
                    s += sign * w * sim;
                    wsum += w;
                }
            }
            nov[j] = wsum > 0 ? s / wsum : 0;
        }
        // 세기 급변
        double[] jump = new double[nbar + 1];
        for (int j = 1; j < nbar; j++) {
            double before = 0, after = 0;
            int nbf = 0, naf = 0;
            for (int k = Math.max(0, j - 2); k < j; k++) {
                before += barE[k];
                nbf++;
            }
            for (int k = j; k < Math.min(nbar, j + 2); k++) {
                after += barE[k];
                naf++;
            }
            jump[j] = Math.abs(after / Math.max(1, naf) - before / Math.max(1, nbf));
        }
        double nm = mean(nov), ns = std(nov);
        List<double[]> cand = new ArrayList<>();
        for (int j = 2; j < nbar - 1; j++) {
            boolean peak = nov[j] >= nov[j - 1] && nov[j] >= nov[j + 1];
            double score = (nov[j] - nm) / Math.max(1e-9, ns) + jump[j] * 6;
            if ((peak && nov[j] > nm + 0.5 * ns) || jump[j] > 0.22) cand.add(new double[]{j, score});
        }
        cand.sort((p, q) -> Double.compare(q[1], p[1]));
        List<Integer> cuts = new ArrayList<>();
        for (double[] c : cand) {
            int j = (int) c[0];
            boolean ok = j >= 4 && j <= nbar - 4;
            for (int x : cuts) if (Math.abs(x - j) < 4) ok = false;
            if (ok) cuts.add(j);
        }
        cuts.sort(Integer::compare);
        // 너무 긴 구간(32마디 넘게)은 세기 변화가 가장 큰 곳에서 나눈다
        boolean split = true;
        while (split) {
            split = false;
            List<Integer> all = new ArrayList<>();
            all.add(0);
            all.addAll(cuts);
            all.add(nbar);
            for (int k = 0; k + 1 < all.size(); k++) {
                int a = all.get(k), b = all.get(k + 1);
                if (b - a <= 32) continue;
                int bestJ = a + (b - a) / 2;
                double bestJump = -1;
                for (int j = a + 8; j <= b - 8; j += 4) {
                    if (jump[j] > bestJump) {
                        bestJump = jump[j];
                        bestJ = j;
                    }
                }
                cuts.add(bestJ);
                cuts.sort(Integer::compare);
                split = true;
                break;
            }
        }
        List<Integer> edges = new ArrayList<>();
        edges.add(0);
        edges.addAll(cuts);
        edges.add(nbar);

        // 구간마다 평균값과 이름표
        int ns2 = edges.size() - 1;
        double[][] sv = new double[ns2][];
        double[] se = new double[ns2], sb = new double[ns2];
        for (int s = 0; s < ns2; s++) {
            double[] acc = new double[16];
            int n = 0;
            for (int j = edges.get(s); j < edges.get(s + 1); j++) {
                for (int d = 0; d < 16; d++) acc[d] += v[j][d];
                n++;
            }
            for (int d = 0; d < 16; d++) acc[d] /= Math.max(1, n);
            sv[s] = acc;
            int a = bars.get(edges.get(s)), b = bars.get(edges.get(s + 1));
            double e = 0, br = 0;
            for (int i = a; i < b; i++) {
                e += energy[i];
                br += bright[i];
            }
            se[s] = e / Math.max(1, b - a);
            sb[s] = br / Math.max(1, b - a);
        }
        List<Double> pair = new ArrayList<>();
        for (int a = 0; a < ns2; a++) for (int b = a + 1; b < ns2; b++) pair.add(Math.sqrt(dist2(sv[a], sv[b])));
        double thr = pair.isEmpty() ? 0 : 0.6 * median(pair.stream().mapToDouble(Double::doubleValue).toArray());
        int[] label = new int[ns2];
        int labels = 0;
        for (int s = 0; s < ns2; s++) {
            label[s] = -1;
            double bestD = thr;
            for (int t = 0; t < s; t++) {
                double d = Math.sqrt(dist2(sv[s], sv[t]));
                if (d < bestD && Math.abs(se[s] - se[t]) < 0.2) {
                    bestD = d;
                    label[s] = label[t];
                }
            }
            if (label[s] < 0) label[s] = labels++;
        }
        List<Section> out = new ArrayList<>();
        for (int s = 0; s < ns2; s++) {
            int a = bars.get(edges.get(s)), b = bars.get(edges.get(s + 1));
            boolean drop = s > 0 && se[s] - se[s - 1] > 0.2 && se[s] > 0.55;
            boolean build = false;
            if (s + 1 < ns2 && se[s + 1] - se[s] > 0.2 && se[s + 1] > 0.55) {
                // 다음 구간으로 갈수록 세지거나 바빠지면 '끌어올림'
                int bb = edges.get(s + 1), ba = edges.get(s);
                double tail = 0, head = 0;
                int nt = 0, nh = 0;
                for (int j = Math.max(ba, bb - 2); j < bb; j++) {
                    tail += barE[j];
                    nt++;
                }
                for (int j = ba; j < Math.min(bb, ba + 2); j++) {
                    head += barE[j];
                    nh++;
                }
                build = tail / Math.max(1, nt) >= head / Math.max(1, nh) - 0.02 || b - a <= 16;
            }
            out.add(new Section(a, b, se[s], label[s], sb[s], drop, build));
        }
        return out;
    }

    // ------------------------------------------------------------------ 센 타격

    private static List<Hit> hits(double[] on, double[] lo, double[] mid, double[] hi) {
        int n = on.length;
        int w = (int) Math.round(FPS);   // 둘레 1초 평균보다 확 튀는 것
        double[] pre = new double[n + 1];
        for (int i = 0; i < n; i++) pre[i + 1] = pre[i] + on[i];
        double sl = std(lo), sm = std(mid), sh = std(hi);
        List<double[]> raw = new ArrayList<>();
        for (int i = 3; i < n - 3; i++) {
            boolean peak = true;
            for (int j = -3; j <= 3 && peak; j++) if (j != 0 && on[i + j] > on[i]) peak = false;
            if (!peak) continue;
            int a = Math.max(0, i - w), b = Math.min(n, i + w);
            double localMean = (pre[b] - pre[a]) / (b - a);
            double v = on[i] - localMean;
            if (v < 1.5) continue;
            double l = lo[i] / Math.max(1e-9, sl), m = mid[i] / Math.max(1e-9, sm), h = hi[i] / Math.max(1e-9, sh);
            int bandIdx = l >= m && l >= h ? 0 : (m >= h ? 1 : 2);
            raw.add(new double[]{i / FPS, v, bandIdx});
        }
        double[] vals = new double[raw.size()];
        for (int i = 0; i < vals.length; i++) vals[i] = raw.get(i)[1];
        double[] r = rank(vals);
        List<Hit> out = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) out.add(new Hit(raw.get(i)[0], r[i], (int) raw.get(i)[2]));
        return out;
    }

    // ------------------------------------------------------------------ 숫자 도우미

    static double mean(double[] v) {
        double s = 0;
        for (double x : v) s += x;
        return v.length == 0 ? 0 : s / v.length;
    }

    static double std(double[] v) {
        double m = mean(v), s = 0;
        for (double x : v) s += (x - m) * (x - m);
        return v.length == 0 ? 0 : Math.sqrt(s / v.length);
    }

    static double median(double[] v) {
        if (v.length == 0) return 0;
        double[] c = v.clone();
        Arrays.sort(c);
        return c.length % 2 == 1 ? c[c.length / 2] : 0.5 * (c[c.length / 2 - 1] + c[c.length / 2]);
    }

    /** 곡 안 순위 0..1. */
    static double[] rank(double[] v) {
        int n = v.length;
        Integer[] idx = new Integer[n];
        for (int i = 0; i < n; i++) idx[i] = i;
        Arrays.sort(idx, (a, b) -> Double.compare(v[a], v[b]));
        double[] r = new double[n];
        for (int k = 0; k < n; k++) r[idx[k]] = n <= 1 ? 0.5 : k / (double) (n - 1);
        return r;
    }

    /** 5%~97% 사이를 0..1 로. */
    static double[] robust(double[] v) {
        double[] c = v.clone();
        Arrays.sort(c);
        double lo = c[(int) (0.05 * (c.length - 1))], hi = c[(int) (0.97 * (c.length - 1))];
        double[] r = new double[v.length];
        for (int i = 0; i < v.length; i++) r[i] = hi - lo < 1e-9 ? 0.5 : Math.max(0, Math.min(1, (v[i] - lo) / (hi - lo)));
        return r;
    }

    static double[] blend(double[] a, double[] b, double k) {
        double[] r = new double[a.length];
        for (int i = 0; i < a.length; i++) r[i] = a[i] * (1 - k) + b[i] * k;
        return r;
    }

    static double[] smooth(double[] v, int radius) {
        double[] r = new double[v.length];
        for (int i = 0; i < v.length; i++) {
            double s = 0, w = 0;
            for (int j = -radius; j <= radius; j++) {
                int k = i + j;
                if (k < 0 || k >= v.length) continue;
                double ww = radius + 1 - Math.abs(j);
                s += v[k] * ww;
                w += ww;
            }
            r[i] = s / w;
        }
        return r;
    }

    static double[] zscore(double[] v) {
        double m = mean(v), s = std(v);
        double[] r = new double[v.length];
        for (int i = 0; i < v.length; i++) r[i] = s < 1e-12 ? 0 : (v[i] - m) / s;
        return r;
    }

    static double[] diff(double[] v) {
        double[] r = new double[v.length];
        for (int i = 1; i < v.length; i++) r[i] = Math.max(0, v[i] - v[i - 1]);
        return r;
    }

    static void normalize(double[] v) {
        double s = 0;
        for (double x : v) s += x * x;
        s = Math.sqrt(s);
        if (s > 1e-12) for (int i = 0; i < v.length; i++) v[i] /= s;
    }

    static double dot(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) s += a[i] * b[i];
        return s;
    }

    static double dist2(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) s += (a[i] - b[i]) * (a[i] - b[i]);
        return s;
    }

    /** 2의 거듭제곱 길이 복소 FFT (제자리). */
    static final class Fft {
        private final int n;
        private final int[] rev;
        private final double[] cos, sin;

        Fft(int n) {
            this.n = n;
            int bits = Integer.numberOfTrailingZeros(n);
            rev = new int[n];
            for (int i = 0; i < n; i++) rev[i] = Integer.reverse(i) >>> (32 - bits);
            cos = new double[n / 2];
            sin = new double[n / 2];
            for (int i = 0; i < n / 2; i++) {
                cos[i] = Math.cos(-2 * Math.PI * i / n);
                sin[i] = Math.sin(-2 * Math.PI * i / n);
            }
        }

        void transform(double[] re, double[] im) {
            for (int i = 0; i < n; i++) {
                int j = rev[i];
                if (j > i) {
                    double t = re[i];
                    re[i] = re[j];
                    re[j] = t;
                    t = im[i];
                    im[i] = im[j];
                    im[j] = t;
                }
            }
            for (int len = 2; len <= n; len <<= 1) {
                int halfLen = len >> 1, step = n / len;
                for (int i = 0; i < n; i += len) {
                    for (int k = 0; k < halfLen; k++) {
                        double wr = cos[k * step], wi = sin[k * step];
                        int a = i + k, b = a + halfLen;
                        double xr = re[b] * wr - im[b] * wi, xi = re[b] * wi + im[b] * wr;
                        re[b] = re[a] - xr;
                        im[b] = im[a] - xi;
                        re[a] += xr;
                        im[a] += xi;
                    }
                }
            }
        }
    }
}
