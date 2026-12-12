"""불꽃놀이 소리 합성: 실제 녹음을 재서 맞춘 물리 모델.

기준 녹음 (재기만 하고 모드에는 넣지 않음. 모두 퍼블릭 도메인, Wikimedia Commons "Audio files of fireworks"):
2010 시애틀 쇼(옥상), 네이메헌 2009 쇼, 먼 불꽃 1·2, 동네 불꽃(스크리머·폭죽), 베를린 새해 1분.
잰 값:
- 터지는 소리는 0.1 ms 안에 솟는다. 처음 30 ms 는 125 Hz 옥타브가 가장 세고 그 위로 옥타브마다 3~5 dB 씩
  줄어 1 kHz -10, 2 kHz -15, 4 kHz -22, 8 kHz -30 dB 안팎. 63 Hz 는 -3~-15 dB.
- 처음 소리는 60~140 ms 만에 10 dB 줄고, 메아리(0.1~2 초 사이 여러 무리)와 우르릉이 -10~-25 dB 로 1~3 초 남는다.
- 먼 불꽃은 높은 소리가 더 빠지고(1 kHz -11~-18, 2 kHz -18~-22 dB) 시작이 수십 ms 에 걸쳐 솟으며 메아리가 -2~-15 dB 로 크다.
- 휘파람은 3.3~3.8 kHz 의 거의 순음 하나다. 그 두 배(약 7 kHz)가 -20 dB, 1.2 kHz 간격의 다른 줄은 -31~-41 dB 로
  거의 없다. 줄 사이 쉬익(타는 소리)은 줄보다 -32~-39 dB. 음높이는 1.5~1.8 초 동안 14~24 % 거의 곧게 내려간다
  (타 들어갈수록 관 속 빈 곳이 길어진다). 크기 떨림에 뚜렷한 주기는 없다. 올라가는 휘파람은 없었다.
- 폭죽·타닥은 1 ms 안쪽의 넓은 대역 '딱' 이 1 초에 수십~수백 번 무리 지어 난다.

모델:
- 폭발: 멀리 퍼진 압력파 (1 - t/T)·e^(-t/T) (거의 순간 솟고, 양압 T 뒤 음압, 합 0). 1/(2πT) 에서 가장 세다.
  그 뒤로 화약 알갱이·껍질 조각이 잇달아 터지는 작은 파 수십 개가 몸통을 만든다.
- 전파: 공기 흡수(ISO 9613-1, 20 ℃·습도 70 %)를 최소 위상 필터로(소리 앞으로 새지 않게), 난류로 시작이 번짐, 땅 반사.
- 둘레: 가까운 물체의 잔반사 + 건물·언덕에서 돌아오는 메아리 + 낮게 굴러가는 우르릉. 늦게 올수록 높은 소리가 더 빠진다.
- 발사: 박격포 입구의 느린 압력파 + 관 속 가스 기둥의 울림(둥, 식으며 조금 내려감) + 가스 '푸' + 떠나는 포탄 '쉭'.
- 휘파람: 3~4 kHz 순음 + 약한 두 번째 배음 + 타는 쉬익. 음높이는 빈 관 길이에 반비례해 거의 곧게 내려가고,
  연소가 고르지 않아 음높이·크기가 주기 없이 흔들린다. (1 kHz 기본음에 배음을 진하게 쌓거나, 지수 꼴로 처음에 확
  떨어지거나, 규칙적으로 떨면 목소리·동물 울음처럼 들린다.)
- 타닥: 아주 작은 폭발 수백 개 (감마 분포 시각, 로그 정규 크기). 지글: 포아송 미세 '딱' + 쉬익.

게임은 거리에 따라 크기만 줄이므로(FireworksSound) 거리에 따른 음색은 파일에 담는다: burst_near ≈ 100 m, burst_far ≈ 250 m.

    python tools/sounds/fireworks.py [출력 폴더] [종류...]   # 기본 출력은 src/main/resources/.../sounds (ffmpeg 필요)
"""
import os
import sys

import numpy as np
from scipy.ndimage import maximum_filter1d
from scipy.signal import butter, fftconvolve, sosfilt

from clock import OUT, SR, write_ogg


# ---------------------------------------------------------------- 기본 도구

def tt(n):
    return np.arange(n) / SR


def filt(y, kind, f, order=2):
    return sosfilt(butter(order, f, btype=kind, fs=SR, output='sos'), y)


def env(t, attack, decay):
    return np.clip(t / max(attack, 1e-6), 0, 1) * np.exp(-t / decay)


def wobble(rng, n, hz):
    """hz 아래로 천천히 흔들리는 -1~1 값 (크기·밀도의 흔들림)."""
    x = filt(rng.standard_normal(n), 'lowpass', hz)
    return x / (np.abs(x).max() + 1e-12)


def add_at(dst, src, i, g=1.0):
    if 0 <= i < len(dst):
        m = min(len(src), len(dst) - i)
        dst[i:i + m] += src[:m] * g


def energy(y):
    return float(np.sum(y ** 2)) + 1e-20


def scale_to(y, ref, db):
    """y 의 에너지를 ref 에너지보다 db 만큼 되게."""
    return y * np.sqrt(energy(ref) * 10 ** (db / 10) / energy(y))


def placed(src, n):
    y = np.zeros(n)
    add_at(y, src, 0)
    return y


# ---------------------------------------------------------------- 원천

def pulse(T, rise=0.0):
    """멀리 퍼져 나온 폭발 압력파 (1 - t/T)·e^(-t/T): 양압 T 뒤 음압, 합은 0.
    세기는 1/(2πT) 에서 가장 세고 그 위로 옥타브마다 6 dB 씩 준다. rise: 솟는 데 걸리는 시간 (그만큼 높은 소리가 빠진다)."""
    n = int(T * 14 * SR) + 2
    t = tt(n)
    p = (1 - t / T) * np.exp(-t / T)
    k = int(rise * SR)
    if k > 1:
        w = np.hanning(k + 2)[1:-1]
        p = np.convolve(p, w / w.sum())[:n]
    return p / np.abs(p).max()


def grains(rng, n, T, span, count, g_db, rise=0.00012):
    """앞의 큰 파 뒤로 잇달아 터지는 작은 파 (화약 알갱이·껍질 조각·별 점화): 감마 분포 시각, 로그 정규 크기."""
    y = np.zeros(n)
    for s in rng.gamma(1.6, span / 1.6, int(count)):
        g = 10 ** (g_db / 20) * np.exp(rng.normal(0, 0.6)) * (1 if rng.random() < 0.8 else -1)
        add_at(y, pulse(T * rng.uniform(0.6, 1.2), rise), int(s * SR) + 1, g)
    return y


def shaped_noise(rng, n, T):
    """pulse 와 같은 모양의 스펙트럼을 가진 잡음 (폭발과 같은 음색의 거친 가스 소리)."""
    return fftconvolve(rng.standard_normal(n), pulse(T))[:n]


# ---------------------------------------------------------------- 전파

_AF = np.array([20, 31.5, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000, 22050])
_AA = np.array([0.01, 0.03, 0.1, 0.4, 1.0, 1.9, 3.7, 9.7, 32.8, 117.0, 380.0, 600.0])   # dB/km (20 ℃, 70 %)


def min_phase_fir(db, n=4096, taps=1536):
    """rfft 칸마다의 dB 응답 → 같은 크기의 최소 위상 FIR (소리 앞으로 번지지 않는다)."""
    cep = np.fft.irfft(db / 20 * np.log(10), n)
    w = np.zeros(n)
    w[0] = 1
    w[1:n // 2] = 2
    w[n // 2] = 1
    h = np.fft.irfft(np.exp(np.fft.rfft(cep * w, n)), n)[:taps]
    fade = taps // 4
    h[-fade:] *= np.hanning(2 * fade)[fade:]
    return h


def propagate(y, d, excess=0.0, ground_dip=None):
    """d m 를 오는 동안 공기가 높은 소리를 먹는다.
    excess: 250 Hz 위로 옥타브마다 더 빠지는 dB (낮게 깔려 오며 땅·난류에 흩어짐).
    ground_dip=(가운데 Hz, 깊이 dB): 땅을 스쳐 오는 소리의 중음 파임."""
    n = 4096
    f = np.maximum(np.fft.rfftfreq(n, 1 / SR), 20)
    lf = np.log10(f)
    db = -np.interp(lf, np.log10(_AF), _AA) * d / 1000
    db -= excess * np.maximum(0, np.log2(f / 250))
    if ground_dip:
        fc, depth = ground_dip
        db -= depth * np.exp(-0.5 * ((lf - np.log10(fc)) / 0.22) ** 2)
    return fftconvolve(y, min_phase_fir(db, n))[:len(y)]


def turbulence(y, rng, ms, direct=0.6):
    """공기 흔들림·여러 길로 같은 소리가 조금씩 다른 때 도착해 시작이 ms 남짓 번진다.
    낮은 소리는 그대로 지나가고(합 1), 높은 소리만 흩어져 약해진다. direct: 곧장 오는 몫."""
    if ms <= 0:
        return y
    n = int(ms / 1000 * SR * 4) + 2
    k = np.zeros(n)
    m = 48
    ts = rng.gamma(2.0, ms / 1000 / 2, m)
    gs = rng.uniform(0.3, 1.0, m) * np.exp(-ts / (ms / 1000 * 1.5))
    for t_, g in zip(ts, gs):
        i = int(t_ * SR)
        if i < n:
            k[i] += g
    k *= (1 - direct) / k.sum()
    k[0] += direct
    return fftconvolve(y, k)[:len(y)]


def ground_bounce(y, delay_ms, gain, lp_hz):
    """땅에 한 번 튀어 온 소리: 조금 늦게, 높은 소리가 빠져서 (풀밭·흙)."""
    out = y.copy()
    add_at(out, filt(y, 'lowpass', lp_hz), int(delay_ms / 1000 * SR), gain)
    return out


# ---------------------------------------------------------------- 둘레 (야외 울림)

def outdoors(rng, dur, early=(30, -30, -15), echoes=(), rumble=(-24.0, 2.6, 900.0), early_cut=9000, echo_excess=1.5):
    """야외 울림 IR (ir[0] = 바로 오는 소리 1).
    early: 6~150 ms 사이 잔반사 (개수, 최소 dB, 최대 dB) — 나무·집·땅의 굴곡. early_cut 위로는 빠진다.
    echoes: [(시각 s, 크기 dB, 퍼짐 ms)] — 건물 벽·언덕에서 돌아오는 메아리. 돌아오는 길(343 m/s × 시각)만큼 공기가
      높은 소리를 더 먹고, 거친 벽면에 흩어져 퍼지며(echo_excess: 250 Hz 위 옥타브마다 더 빠지는 dB) 뭉개진다.
    rumble: (크기 dB, T60 s, 높은 소리 한계 Hz) — 수많은 먼 반사가 섞여 굴러가는 우르릉 (20 ms 창 하나의 에너지로)"""
    n = int(dur * SR)
    ir = np.zeros(n)
    ir[0] = 1.0
    ref = np.zeros(n)
    cnt, lo, hi = early
    for _ in range(int(cnt)):
        i = int(rng.uniform(0.006, 0.15) * SR)
        ref[i] += 10 ** (rng.uniform(lo, hi) / 20) * rng.choice((-1.0, 1.0))
    ir += filt(ref, 'lowpass', early_cut)
    for t0, gdb, spread in echoes:
        g = 10 ** (gdb / 20)
        m = int((spread / 1000 + 0.02) * SR)
        e = np.zeros(m)
        smear = 0.002 + 0.004 * t0                                  # 멀리서 올수록 넓은 벽면에서 퍼져 온다
        for _ in range(12):
            e[int(rng.uniform(0, smear) * SR)] += g / 12
        for _ in range(int(rng.integers(3, 7))):
            e[int(rng.uniform(0.002, spread / 1000) * SR)] += g * 10 ** (rng.uniform(-14, -7) / 20) * rng.choice((-1.0, 1.0))
        add_at(ir, propagate(np.concatenate([e, np.zeros(1600)]), 343 * t0, excess=echo_excess), int(t0 * SR))
    rdb, t60, rcut = rumble
    if rdb > -90:
        # 크기는 거르기 전 흰 잡음으로 맞춘다: 낮은 소리에서 바로 온 소리(평평한 1)와 같은 잣대가 되도록
        t = tt(n)
        r = rng.standard_normal(n) * (1 + 0.55 * wobble(rng, n, 3.0))
        r *= np.clip((t - 0.02) / 0.1, 0, 1) * np.exp(-6.9 * t / t60)
        e20 = np.mean(r[int(0.15 * SR):int(0.45 * SR)] ** 2) * (0.02 * SR)
        ir += filt(r * np.sqrt(10 ** (rdb / 10) / (e20 + 1e-20)), 'lowpass', rcut)
    return ir


def echo_set(rng, k, t_lo, t_hi, db_hi, db_lo, spread=(6, 35)):
    """메아리 k 개: 늦게 오는 것일수록 작다."""
    out = []
    for t in np.sort(rng.uniform(t_lo, t_hi, int(k))):
        frac = (t - t_lo) / (t_hi - t_lo + 1e-9)
        out.append((t, db_hi + (db_lo - db_hi) * frac + rng.uniform(-3, 3), rng.uniform(*spread)))
    return out


def limit(y, over_db, release=0.03):
    """드물게 튀는 큰 알갱이만 눌러 나머지가 묻히지 않게 한다: 상위 0.1 % 크기보다 over_db 넘게 튀는 것만
    (1.5 ms 앞서 보고 바로 누르고 천천히 놓는다)."""
    thr = np.percentile(np.abs(y), 99.9) * 10 ** (over_db / 20)
    look = int(0.0015 * SR)
    pk = maximum_filter1d(np.abs(y), 2 * look + 1)
    g = np.minimum(1.0, thr / (pk + 1e-12))
    a = np.exp(-1 / (release * SR))
    out = np.empty_like(g)
    cur = 1.0
    for i, v in enumerate(g):                                     # 누를 땐 바로, 놓을 땐 천천히
        cur = v if v < cur else v + (cur - v) * a
        out[i] = cur
    return y * out


def finish(y, peak, drive=0.0):
    """drive: 아주 큰 소리가 귀·마이크에서 살짝 눌리는 만큼 (꼭대기를 부드럽게 눌러 몸통이 상대적으로 커진다)."""
    y = filt(y, 'highpass', 25)
    y = y / (np.abs(y).max() + 1e-12)
    if drive > 0:
        y = np.tanh(drive * y) / np.tanh(drive)
    return peak * y


# ---------------------------------------------------------------- 터지는 소리

def fireball(rng, n, decay=(0.15, 0.24)):
    """큰 불덩이가 부풀며 내는 느린 압력: 30~90 Hz 의 '우웅' 이 천천히 사그라든다.
    한 음으로 울리면 북이 되므로 잡음으로 만든다."""
    s = filt(filt(rng.standard_normal(n), 'lowpass', 90, 4), 'highpass', 28)
    return s * env(tt(n), 0.012, rng.uniform(*decay))


def burst(seed, far):
    """보통 공중 포탄이 터지는 소리. far: 250 m 쯤 (높은 소리가 더 빠지고 시작이 번지며 메아리가 크다).
    북처럼 들리지 않고 웅장하게: 땅 반사는 약하게 (몇 ms 뒤 크게 한 번 더 오면 빗살 거르개가 되어 한 음으로 '둥' 울린다),
    밝은 '쾅' 뒤로 불덩이의 깊은 '우웅', 촘촘한 잔반사, 3 초 넘게 굴러오는 메아리와 우르릉 (꼬리가 높은 소리도 조금 품는다)."""
    rng = np.random.default_rng(seed)
    dur = 6.0 if far else 5.0
    n = int(dur * SR)
    T = rng.uniform(0.0008, 0.0013)
    y = placed(pulse(T, rng.uniform(0.00005, 0.00012)), n)
    y += grains(rng, n, T * 0.6, span=rng.uniform(0.02, 0.04), count=rng.integers(35, 60), g_db=rng.uniform(-15, -12))
    y += scale_to(shaped_noise(rng, n, T * 0.7) * env(tt(n), 0.001, rng.uniform(0.03, 0.05)), y, rng.uniform(-8, -5))
    y += scale_to(fireball(rng, n), y, rng.uniform(-9, -6))
    y = ground_bounce(y, rng.uniform(5, 12), rng.uniform(0.25, 0.4), 2000)
    if far:
        y = propagate(y, rng.uniform(220, 300), excess=rng.uniform(2.0, 3.0))
        y = turbulence(y, rng, rng.uniform(10, 22), direct=0.3)
        ir = outdoors(rng, dur, early=(70, -28, -14),
                      echoes=echo_set(rng, rng.integers(9, 14), 0.15, 3.6, -8, -18, spread=(20, 70)),
                      rumble=(rng.uniform(-13, -10), rng.uniform(4.2, 5.2), rng.uniform(900, 1300)),
                      early_cut=5000, echo_excess=1.8)
    else:
        y = propagate(y, rng.uniform(90, 120))
        y = turbulence(y, rng, rng.uniform(0.8, 1.6), direct=0.7)
        ir = outdoors(rng, dur, early=(60, -30, -15),
                      echoes=echo_set(rng, rng.integers(8, 12), 0.12, 3.0, -10, -20, spread=(15, 60)),
                      rumble=(rng.uniform(-17, -14), rng.uniform(3.8, 4.6), rng.uniform(1800, 2600)),
                      echo_excess=0.9)
    y = fftconvolve(y, ir)[:n]
    return finish(y, 0.85 if far else 0.89, 1.2 if far else 1.8)


def salute(seed):
    """섬광탄: 섬광 화약은 훨씬 빠르게 터져 앞이 가파르고 밝은 '꽝' 이 되며, 크게 울려 메아리가 길게 굴러간다."""
    rng = np.random.default_rng(seed)
    dur = 5.5
    n = int(dur * SR)
    T = rng.uniform(0.0008, 0.0011)
    y = placed(pulse(T, rng.uniform(0.00001, 0.00003)), n)
    y += grains(rng, n, T, span=0.006, count=rng.integers(4, 9), g_db=-16, rise=0.00003)
    y += scale_to(shaped_noise(rng, n, 0.002) * env(tt(n), 0.001, rng.uniform(0.03, 0.045)), y, -8)   # 무거운 '쿠웅'
    y += scale_to(fireball(rng, n, (0.18, 0.3)), y, rng.uniform(-8, -5))
    y = ground_bounce(y, rng.uniform(5, 10), 0.35, 3000)
    y = propagate(y, rng.uniform(100, 130))
    y = turbulence(y, rng, 0.6, direct=0.75)
    ir = outdoors(rng, dur, early=(70, -29, -14),
                  echoes=echo_set(rng, rng.integers(9, 13), 0.12, 3.4, -9, -19, spread=(15, 60)),
                  rumble=(rng.uniform(-15, -12), rng.uniform(4.5, 5.0), 2000), echo_excess=0.9)
    y = fftconvolve(y, ir)[:n]
    return finish(y, 0.95, 2.2)


# ---------------------------------------------------------------- 발사

def lift(seed):
    """박격포에서 포탄을 쏘아 올리는 '둥': 느리게 미는 압력파 + 관 속 뜨거운 가스 기둥의 울림(식으며 조금 내려감)
    + 가스 '푸' + 떠나는 포탄 '쉭'."""
    rng = np.random.default_rng(seed)
    dur = 1.9
    n = int(dur * SR)
    t = tt(n)
    push = placed(pulse(rng.uniform(0.0024, 0.0034), rng.uniform(0.0006, 0.0012)), n)
    f0 = rng.uniform(70, 95)
    f = f0 * (1 + 0.12 * np.exp(-t / 0.05))
    tau = rng.uniform(0.09, 0.13)
    ph = 2 * np.pi * np.cumsum(f) / SR
    ring = (np.sin(ph) * np.exp(-t / tau) + 0.3 * np.sin(3 * ph) * np.exp(-t / (tau * 0.5))) * (1 - np.exp(-t / 0.004))
    ring = scale_to(ring, push, rng.uniform(1, 3))                # 3배음: 한쪽이 막힌 관의 다음 울림 (작은 스피커에서도 '둥' 이 들리게)
    thud = scale_to(shaped_noise(rng, n, 0.0009) * env(t, 0.002, rng.uniform(0.02, 0.03)), push, rng.uniform(-6, -3))
    puff = scale_to(filt(rng.standard_normal(n), 'bandpass', [300, 2200]) * env(t, 0.002, rng.uniform(0.025, 0.04)), push, -13)
    whoosh = scale_to(filt(rng.standard_normal(n), 'bandpass', [900, 4500]) * env(t, 0.03, 0.22), push, -24)
    y = push + ring + thud + puff + whoosh
    y = propagate(y, rng.uniform(80, 110), ground_dip=(rng.uniform(450, 650), 3))
    y = turbulence(y, rng, rng.uniform(1.5, 3), direct=0.6)
    ir = outdoors(rng, dur, early=(40, -28, -15),
                  echoes=echo_set(rng, rng.integers(3, 6), 0.1, 1.3, -14, -22),
                  rumble=(-25, 2.0, 800))
    y = fftconvolve(y, ir)[:n]
    return finish(y, 0.82)


# ---------------------------------------------------------------- 휘파람

def whistle(seed):
    """휘파람 꼬리: 3~4 kHz 순음이 빈 관이 길어지는 만큼 거의 곧게 내려가고, 연소가 고르지 않아 주기 없이 흔들린다.
    타는 쉬익이 함께 나고, 다 타면 짧게 사그라든다."""
    rng = np.random.default_rng(seed)
    dur = rng.uniform(2.6, 2.9)
    n = int(dur * SR)
    t = tt(n)
    f_start = rng.uniform(3450, 3850)
    drop = rng.uniform(0.13, 0.19)
    # 소리 높이 ∝ 1/(빈 관 길이), 빈 관은 일정하게 길어진다: 끝에서 drop 만큼 낮다
    f0 = f_start / (1 + drop / (1 - drop) * t / dur)
    # 고르지 않은 연소: 느린 떠돎 + 빠른 잔떨림 (둘 다 주기 없음)
    f0 *= 1 + 0.009 * wobble(rng, n, 3) + 0.004 * wobble(rng, n, 45)
    ph = 2 * np.pi * np.cumsum(f0) / SR
    tone = (np.sin(ph)
            + 10 ** (-13 / 20) * np.sin(2 * ph + rng.uniform(0, 2 * np.pi))   # 공기에 먹혀 100 m 에서 -20 dB 안팎
            + 10 ** (-28 / 20) * np.sin(3 * ph + rng.uniform(0, 2 * np.pi)))

    def flutter(hz, db):
        """주기 없는 크기 떨림: 표준 편차 db 인 로그 정규."""
        g = filt(rng.standard_normal(n), 'lowpass', hz)
        return 10 ** (db * g / (np.std(g) + 1e-12) / 20)

    am = flutter(2.5, 1.5) * flutter(30, 1.8)
    burn = filt(filt(rng.standard_normal(n), 'highpass', 1200), 'lowpass', 9000)
    burn *= 0.35 * flutter(40, 2.5)
    a = np.clip(t / 0.02, 0, 1) * np.clip((dur - t) / rng.uniform(0.2, 0.4), 0, 1)
    y = (tone * am + burn * np.sqrt(am)) * a
    y = propagate(y, rng.uniform(90, 120))
    ir = outdoors(rng, dur, early=(30, -30, -18),
                  echoes=echo_set(rng, 3, 0.12, 1.2, -18, -24), rumble=(-30, 1.8, 1500), echo_excess=1.0)
    y = fftconvolve(y, ir)[:n]
    return finish(y, 0.7)


# ---------------------------------------------------------------- 타닥·지글

def crackle(seed):
    """다 탄 별(용알)이 하나씩 터지는 타닥: 아주 작은 폭발 수백 개. 금방 몰렸다가 잦아든다."""
    rng = np.random.default_rng(seed)
    dur = 2.6
    n = int(dur * SR)
    y = np.zeros(n)
    times = 0.004 + rng.gamma(2.2, rng.uniform(0.16, 0.22), int(rng.integers(150, 230)))
    for s in times[times < dur - 0.7]:
        big = rng.random() < 0.15
        T = rng.uniform(0.0002, 0.00035) if big else rng.uniform(0.00005, 0.00015)
        g = np.exp(rng.normal(0, 0.75)) * (1.8 if big else 1.0) * (1 if rng.random() < 0.85 else -1)
        add_at(y, pulse(T, 0.00002), int(s * SR), g)
    y = ground_bounce(y, rng.uniform(6, 9), 0.5, 4000)
    y = propagate(y, rng.uniform(120, 150))
    y = turbulence(y, rng, 0.8, direct=0.7)
    ir = outdoors(rng, dur, early=(25, -30, -20), echoes=echo_set(rng, 3, 0.12, 1.0, -18, -24), rumble=(-30, 1.5, 1500))
    y = fftconvolve(y, ir)[:n]
    return finish(limit(filt(y, 'highpass', 150), 4), 0.8)


def sparkle(rng, n, rate, size, sigma=0.9):
    """포아송 미세 '딱' 열 (rate: 칸마다 초당 개수, size: 칸마다 크기). 크기는 로그 정규(sigma), 두 가지 알갱이."""
    counts = rng.poisson(np.maximum(rate, 0) / SR)
    amp = counts * np.minimum(np.exp(rng.normal(0, sigma, n)), np.exp(2.2 * sigma)) * size
    pick = rng.random(n) < 0.25
    return fftconvolve(amp * ~pick, pulse(0.00005))[:n] + fftconvolve(amp * pick, pulse(0.00012))[:n] * 1.4


def hiss(seed):
    """버들·가무로·반짝이 불티가 타며 떨어지는 지글거림: 수천 개의 미세 '딱' + 쉬익. 불티 무리에 따라 크기가 일렁인다."""
    rng = np.random.default_rng(seed)
    dur = 3.6
    n = int(dur * SR)
    t = tt(n)
    shape = (1 - np.exp(-t / 0.12)) * np.exp(-t / rng.uniform(1.3, 1.9)) * np.clip((dur - t) / 0.4, 0, 1)
    rate = rng.uniform(1500, 2500) * shape * (1 + 0.6 * wobble(rng, n, 1.5))
    y = sparkle(rng, n, rate, np.sqrt(shape), sigma=1.1)
    shh = filt(rng.standard_normal(n), 'bandpass', [2500, 9000]) * shape
    y += scale_to(shh, y, -12)
    y = propagate(y, rng.uniform(100, 130))
    ir = outdoors(rng, dur, early=(20, -30, -20), echoes=echo_set(rng, 2, 0.15, 0.9, -20, -26), rumble=(-32, 1.5, 2000))
    y = fftconvolve(y, ir)[:n]
    return finish(limit(filt(y, 'highpass', 400), 3), 0.6)


# ---------------------------------------------------------------- 땅에서 쏘는 혜성·부채·지상

def comet(seed):
    """땅에서 쏘는 혜성: 작은 통에서 '퉁' + 불붙은 별이 솟으며 내는 '푸슈우욱'(타는 소리가 들쭉날쭉, 멀어지며 둔해짐) + 불티."""
    rng = np.random.default_rng(seed)
    dur = 2.4
    n = int(dur * SR)
    t = tt(n)
    push = placed(pulse(rng.uniform(0.0014, 0.002), 0.0004), n)
    f = rng.uniform(130, 170) * (1 + 0.1 * np.exp(-t / 0.04))
    ring = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / rng.uniform(0.04, 0.06)) * (1 - np.exp(-t / 0.003))
    thump = push + scale_to(ring, push, -1)
    thump += scale_to(filt(rng.standard_normal(n), 'bandpass', [300, 2500]) * env(t, 0.002, 0.03), thump, -12)
    sputter = 1 + 0.45 * wobble(rng, n, 40)
    shape = env(t, rng.uniform(0.03, 0.05), rng.uniform(0.5, 0.8)) * sputter
    bands = [filt(rng.standard_normal(n), 'bandpass', b) for b in ([2000, 7000], [900, 3500], [400, 1800])]
    x = np.clip(t / 1.4, 0, 1) * 2                               # 솟아 멀어지며 높은 소리가 빠진다
    w = [np.clip(1 - x, 0, 1), 1 - np.abs(x - 1), np.clip(x - 1, 0, 1)]
    rush = sum(b * wi for b, wi in zip(bands, w)) * shape
    y = thump + scale_to(rush, thump, rng.uniform(-6, -3))
    y += scale_to(sparkle(rng, n, 1500 * env(t, 0.1, 0.8), 1.0), thump, -14)
    y = propagate(y, rng.uniform(80, 110), ground_dip=(500, 3))
    y = turbulence(y, rng, 2.0, direct=0.6)
    ir = outdoors(rng, dur, early=(35, -28, -16), echoes=echo_set(rng, 4, 0.12, 1.4, -14, -22), rumble=(-25, 2.0, 1000))
    y = fftconvolve(y, ir)[:n]
    return finish(y, 0.78)


# ---------------------------------------------------------------- 스파클러 (손에 드는 불꽃, 1 m 앞)

def sparkler_core(rng, n, level):
    """스파클러가 타는 소리: 쇳가루 알갱이가 튀다 터지는 미세 '딱' 수천 개(무리 지어 들쭉날쭉) + 약이 타는 쉬익.
    가까이서 들으므로 공기 흡수는 거의 없고, 땅에서 한 번 되돌아오는 소리와 짧은 잔향만 있다."""
    t = tt(n)
    gust = np.exp(0.55 * wobble(rng, n, 6) + 0.25 * wobble(rng, n, 25))
    rate = 2600 * level * gust
    y = sparkle(rng, n, rate, np.sqrt(np.maximum(level, 0)), sigma=1.0)
    y += 0.55 * sparkle(rng, n, 380 * level * gust, np.sqrt(np.maximum(level, 0)) * 1.8, sigma=0.7)   # 조금 큰 '탁'
    shh = filt(rng.standard_normal(n), 'bandpass', [1800, 11000]) * level * (1 + 0.3 * wobble(rng, n, 12))
    y += scale_to(shh, y, -9)
    fry = filt(rng.standard_normal(n), 'bandpass', [300, 1200]) * level * gust
    y += scale_to(fry, y, -24)
    y = ground_bounce(y, rng.uniform(2.5, 4.0), 0.4, 6000)
    return filt(y, 'highpass', 250)


def sparkler_loop(seed):
    """타는 동안 되풀이하는 4초 (끝과 처음을 겹쳐 이어 붙여 이음매가 없다)."""
    rng = np.random.default_rng(seed)
    L, X = int(4.0 * SR), int(0.5 * SR)
    y = sparkler_core(rng, L + X, np.ones(L + X))
    ir = outdoors(rng, 1.0, early=(18, -26, -20), echoes=(), rumble=(-40, 0.6, 3000))
    y = limit(fftconvolve(y, ir)[:L + X], 3)
    w = np.linspace(0, np.pi / 2, X)
    out = y[:L].copy()
    out[:X] = y[:X] * np.sin(w) + y[L:L + X] * np.cos(w)
    return out / np.abs(out).max() * 0.55


def sparkler_light(seed):
    """불붙이기: 약에 불이 옮겨붙는 '프스' 한 번, 곧 불티가 빨라지며 지글거림으로 (1.4초, 뒤는 되풀이 소리가 잇는다)."""
    rng = np.random.default_rng(seed)
    dur = 1.4
    n = int(dur * SR)
    t = tt(n)
    flare = filt(rng.standard_normal(n), 'bandpass', [900, 9000]) * env(t, 0.015, 0.16)
    level = np.clip((t - 0.05) / 0.6, 0, 1) ** 1.5 * np.clip((dur - t) / 0.35, 0, 1)
    y = sparkler_core(rng, n, level)
    y += scale_to(flare, y, -2)
    y += scale_to(placed(pulse(0.0004, 0.0001), n), y, -16)
    ir = outdoors(rng, dur, early=(18, -26, -20), echoes=(), rumble=(-40, 0.6, 3000))
    y = fftconvolve(y, ir)[:n]
    return finish(limit(y, 3), 0.6)


def sparkler_out(seed):
    """다 타 꺼짐: 불티가 잦아들다 '츠' 하고 끝 (0.9초)."""
    rng = np.random.default_rng(seed)
    dur = 0.9
    n = int(dur * SR)
    t = tt(n)
    level = np.exp(-t / 0.18) * np.clip((dur - t) / 0.2, 0, 1)
    y = sparkler_core(rng, n, level)
    tss = filt(rng.standard_normal(n), 'bandpass', [3000, 10000]) * env(t, 0.005, 0.07)
    y += scale_to(tss, y, -6)
    ir = outdoors(rng, dur, early=(18, -26, -20), echoes=(), rumble=(-40, 0.6, 3000))
    y = fftconvolve(y, ir)[:n]
    return finish(limit(y, 3), 0.45)


JOBS = {
    'fw_lift': (lift, 4),
    'fw_whistle': (whistle, 3),
    'fw_burst_near': (lambda s: burst(s, False), 5),
    'fw_burst_far': (lambda s: burst(s, True), 5),
    'fw_salute': (salute, 3),
    'fw_crackle': (crackle, 4),
    'fw_hiss': (hiss, 3),
    'fw_comet': (comet, 3),
    'fw_sparkler_loop': (sparkler_loop, 1),
    'fw_sparkler_light': (sparkler_light, 2),
    'fw_sparkler_out': (sparkler_out, 1),
}


if __name__ == '__main__':
    out = sys.argv[1] if len(sys.argv) > 1 else OUT
    kinds = sys.argv[2:] or list(JOBS)
    os.makedirs(out, exist_ok=True)
    for name in kinds:
        fn, count = JOBS[name]
        for i in range(count):
            write_ogg(fn(2027 + i * 101 + len(name)), os.path.join(out, f'{name}_{i + 1}.ogg'))
    print('ok', out)
