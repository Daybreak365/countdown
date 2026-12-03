// 샴페인 타워의 시간표와 모양 (three.js 없이 계산만). 마인크래프트 모드의 JjanTower와 같은 시간표다.
// 탁자 위에 쿠프 잔을 네모 피라미드로 쌓고(위에서부터 1 · 4 · 9 · 16 잔) 꼭대기에 샴페인을 부으면,
// 넘친 술이 층마다 아래 잔들로 흘러내린다. 다 차면 받는 사람마다 탑 위층부터 한 잔씩 들려 자기 자리로 오고, 남은 탑은 사라진다.

// 전체 길이(초)
export const SECONDS = 9.6;
// 층 수 (위에서부터 0층). n층에는 한 변에 n+1 잔, 모두 (n+1)² 잔. 앉을 사람이 많으면 한 층 더 쌓는다
export const MIN_LEVELS = 3, MAX_LEVELS = 4;
// 탑 잔 크기: 자리 잔의 이 배 (놓을 곳이 좁으면 MIN_SCALE까지 작게)
export const SCALE = 0.72, MIN_SCALE = 0.45;
// 병: 나타남, 코르크 펑, 기울여 붓기 시작·끝, 치움
export const BOTTLE_IN = 0.7, CORK = 1.35, POUR0 = 1.8, POUR1 = 6.6, BOTTLE_OUT = 7.2;
// 층마다 차는 시간 [시작, 끝] (층 수별): 위층이 다 차 갈 무렵 넘쳐 아래층이 차기 시작한다
const FILL = [
  [[1.9, 3.1], [2.9, 4.7], [4.5, 6.6]],
  [[1.9, 2.9], [2.7, 3.9], [3.7, 5.1], [4.9, 6.6]],
];
// 나눠 주기: 첫 잔이 들리는 시각, 잔 하나가 자리까지 오는 시간, 남은 탑이 사라지기 시작하는 시각
export const SERVE0 = 7.0, CARRY = 1.1, FADE0 = 8.4;
// 잔이 차례로 들리는 간격: 사람이 많으면 좁혀서 마지막 잔도 FADE0 전에 들린다
const STAGGER = 0.22, STAGGER_SPAN = 1.2;
// 탑 아래층 가장자리가 탁자 가장자리와 떨어지는 거리
const EDGE_CLEAR = 2;

const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
export const smooth = (t) => {
  t = clamp(t, 0, 1);
  return t * t * (3 - 2 * t);
};

export const count = (level) => (level + 1) * (level + 1);

export function glasses(levels) {
  let n = 0;
  for (let lv = 0; lv < levels; lv++) n += count(lv);
  return n;
}

// 앉을 수 있는 사람 모두에게 한 잔씩 돌아가는 가장 낮은 탑
export function levelsFor(capacity) {
  let levels = MIN_LEVELS;
  while (levels < MAX_LEVELS && glasses(levels) < capacity) levels++;
  return levels;
}

function window(levels, level) {
  const f = FILL[clamp(levels - MIN_LEVELS, 0, FILL.length - 1)];
  return f[clamp(level, 0, f.length - 1)];
}

// t초에 level층 잔들이 찬 정도 0..1
export function levelFill(levels, level, t) {
  const [a, b] = window(levels, level);
  return smooth((t - a) / (b - a));
}

// t초에 level층에서 아래층으로 넘쳐흐르는 중인지 (아래층이 차는 동안)
export function overflowing(levels, level, t) {
  if (level < 0 || level >= levels - 1) return false;
  const [a, b] = window(levels, level + 1);
  return t > a && t < b;
}

export const pouring = (t) => t > POUR0 && t < POUR1;

// n명이 받을 때 k번째 잔이 탑에서 들리는 시각
export function depart(k, n) {
  const gap = n <= 1 ? 0 : Math.min(STAGGER, STAGGER_SPAN / (n - 1));
  return SERVE0 + Math.max(0, k) * gap;
}

// k번째 잔이 자리에 내려앉는 시각. 그때부터 그 자리에 가득 찬 잔이 보인다
export const arrive = (k, n) => depart(k, n) + CARRY;

// t초에 k번째 잔이 오는 정도 0..1 (0 = 아직 탑 위, 1 = 자리에 놓임)
export const carry = (k, n, t) => clamp((t - depart(k, n)) / CARRY, 0, 1);

// level층 잔의 크기 0..1: 아래층부터 차례로 쌓여 나타나고, 다 나눠 준 뒤 모두 작아지며 사라진다
export function appear(levels, level, t) {
  const start = (levels - 1 - level) * 0.18;
  return smooth((t - start) / 0.35) * (1 - smooth((t - FADE0 - level * 0.08) / 0.7));
}

// 병의 크기 0..1, 기운 정도 0..1
export const bottle = (t) => smooth((t - BOTTLE_IN) / 0.3) * (1 - smooth((t - BOTTLE_OUT) / 0.35));
export const tilt = (t) => smooth((t - (POUR0 - 0.4)) / 0.4) * (1 - smooth((t - POUR1) / 0.4));

// level층 i번째 잔의 자리 [x, z] (잔 간격 pitch를 곱한 값). 위층 잔은 아래층 네 잔이 만나는 곳 위에 얹힌다
export function spot(level, i, pitch) {
  const n = level + 1, ix = i % n, iz = Math.floor(i / n);
  return [(ix - (n - 1) / 2) * pitch, (iz - (n - 1) / 2) * pitch];
}

// 받는 사람마다 집어 가는 잔 [층, 번호]: 위층부터 비우고(탑이 무너지지 않게), 같은 층에서는 그 사람 쪽에 가장 가까운 잔.
// dirs[k] = 탑 가운데에서 k번째 받는 자리 쪽 [x, z]. 잔보다 사람이 많으면 남는 사람은 null
export function assign(levels, dirs) {
  const out = new Array(dirs.length).fill(null);
  const used = Array.from({ length: levels }, (_, lv) => new Array(count(lv)).fill(false));
  let lv = 0, left = count(0);
  for (let k = 0; k < dirs.length; k++) {
    while (left === 0 && ++lv < levels) left = count(lv);
    if (lv >= levels) break;
    let best = -1, bestDot = -Infinity;
    for (let i = 0; i < count(lv); i++) {
      if (used[lv][i]) continue;
      const p = spot(lv, i, 1);
      const dot = p[0] * dirs[k][0] + p[1] * dirs[k][1];
      if (dot > bestDot + 1e-9) { bestDot = dot; best = i; }
    }
    used[lv][best] = true;
    left--;
    out[k] = [lv, best];
  }
  return out;
}

// levels층 탑 아래층 한 변의 반 (월드). pitch = 잔 간격(복셀), unit = 복셀 한 칸의 월드 크기
export const halfWidth = (levels, pitch, scale, unit) => (levels * pitch) / 2 * unit * scale;

// (x, z)에 놓는 네모 탑 아래층이 가질 수 있는 가장 큰 반 너비: 탁자 가장자리, 그리고 탁자 위 잔·접시까지. 탁자 밖이면 -1
// region: [{ circle: 반지름 } 또는 { x0, x1, z0, z1 }], obstacles: [{ x, z, r }]
export function room(region, obstacles, x, z) {
  let edge = -1;
  for (const s of region) {
    let e;
    if (s.circle) e = (s.circle - Math.hypot(x, z)) / Math.SQRT2; // 동그란 탁자는 네모 탑의 모서리가 테두리 안에
    else e = Math.min(x - s.x0, s.x1 - x, z - s.z0, s.z1 - z);
    edge = Math.max(edge, e);
  }
  if (edge < 0) return -1;
  let r = edge - EDGE_CLEAR;
  for (const o of obstacles) r = Math.min(r, clearOf(o.x - x, o.z - z, o.r));
  return r;
}

// 가운데에서 (dx, dz) 떨어진 반지름 rho 원에 닿지 않는 가장 큰 네모의 반 너비
export function clearOf(dx, dz, rho) {
  dx = Math.abs(dx); dz = Math.abs(dz);
  const m = Math.min(dx, dz), M = Math.max(dx, dz);
  // 네모의 변이 먼저 닿는다
  if (M - m >= rho) return M - rho;
  const d = Math.hypot(dx, dz);
  if (d <= rho) return d - rho;
  // 네모의 모서리가 먼저 닿는다: (dx-h)² + (dz-h)² = rho²의 작은 근
  const s = dx + dz;
  return (s - Math.sqrt(Math.max(0, s * s - 2 * (dx * dx + dz * dz - rho * rho)))) / 2;
}

// 탑을 놓을 곳 { x, z, levels, scale }: 보통은 center(받는 자리들의 한가운데). 거기가 탁자 밖이거나 좁으면
// 탑이 다 들어가는 곳 중 center에 가장 가까운 곳, 그런 곳이 없으면 가장 넉넉한 곳의 90%는 되는 곳 중 가장 가까운 곳에 작게 놓는다
export function place({ region, obstacles, center, levels, pitch, unit }) {
  const want = halfWidth(levels, pitch, SCALE, unit);
  let bx = center.x, bz = center.z, best = room(region, obstacles, bx, bz);
  if (best < want) {
    const grid = [];
    let max = -1;
    for (const s of region) {
      const x0 = s.circle ? -s.circle : s.x0, x1 = s.circle ? s.circle : s.x1;
      const z0 = s.circle ? -s.circle : s.z0, z1 = s.circle ? s.circle : s.z1;
      for (let x = x0; x <= x1; x += 1) {
        for (let z = z0; z <= z1; z += 1) {
          const r = room(region, obstacles, x, z);
          if (r <= 0) continue;
          grid.push([x, z, r]);
          if (r > max) max = r;
        }
      }
    }
    const need = max >= want ? want : max * 0.9;
    let nearest = Infinity;
    for (const [x, z, r] of grid) {
      const d = Math.hypot(x - center.x, z - center.z);
      if (r >= need - 1e-9 && d < nearest) { nearest = d; bx = x; bz = z; best = Math.min(r, want); }
    }
  }
  return { x: bx, z: bz, levels, scale: Math.max(MIN_SCALE, SCALE * Math.min(1, Math.max(0, best) / want)) };
}
