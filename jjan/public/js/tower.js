// 샴페인 타워: 탁자 위에 쿠프 잔 탑을 쌓고 병을 기울여 꼭대기에 붓는다. 넘친 샴페인은 잔 테두리에서 아래층 잔들로 흘러내리고,
// 탑이 다 차면 받는 사람마다 위층부터 한 잔씩 들려 자기 자리로 온다. 시간표와 모양은 towerplan.js (마인크래프트 모드와 같다).
import * as THREE from 'three';
import { glassById, resolveDrink } from './data.js';
import { buildShape, glassMaterials, VoxelGrid, meshGrid, hash3 } from './voxel.js';
import { buildVessel } from './props.js';
import { SCALE, glassGeometry } from './glass.js';
import * as T from './towerplan.js';

const UNIT_BOX = new THREE.BoxGeometry(1, 1, 1);
const _v = new THREE.Vector3();
const _m = new THREE.Matrix4();
const _q = new THREE.Quaternion();
const _s = new THREE.Vector3();
const _c = new THREE.Color();
const lerp = (a, b, u) => a + (b - a) * u;
const rand = (a, b) => a + Math.random() * (b - a);

// 잔 간격(복셀): 쿠프 잔 테두리끼리 살짝 겹치게
export const towerPitch = (shape) => shape.rimR * 2 - 0.3;
export const towerShape = (drinkId, variant = null) => buildShape(glassById[resolveDrink(drinkId, variant).glass]);

// 각도를 잔 모양이 같아 보이는 90° 단위로 줄여 -45°..45°로 (돌며 오다가 내려앉을 때 툭 돌지 않게)
const quarter = (a) => a - Math.round(a / (Math.PI / 2)) * (Math.PI / 2);

// 반투명 잔에 비치는 술빛 (GlassEntity와 같은 식)
function dimFor(mats, drink) {
  const dim = mats.front.userData.dim;
  if (!dim) return;
  _c.set(drink.color);
  const lum = 0.2126 * _c.r + 0.7152 * _c.g + 0.0722 * _c.b;
  dim.value = Math.min(1, Math.max(0.3, 0.3 + Math.sqrt(lum) * 0.9)) ** (drink.op > 0.6 ? 1 : 0.5);
}

export class ChampagneTower {
  // plan: towerplan.place()의 결과, tableY: 탁자 높이
  constructor(env, scene, { drinkId, variant = null, plan, tableY }) {
    this.env = env;
    this.scene = scene;
    const drink = (this.drink = resolveDrink(drinkId, variant));
    const shape = (this.shape = buildShape(glassById[drink.glass]));
    this.plan = plan;
    this.L = plan.levels;
    this.tableY = tableY;
    this.pitch = towerPitch(shape);
    this.lift = shape.H - 0.8;
    this.k = plan.scale * SCALE;
    this.cavityTop = shape.cavityStart + (shape.H - shape.cavityStart) * drink.fill;
    this.t = 0;
    this.done = false;
    // 받는 사람 [{ id, entity, seat }]: 나눠 주기 직전에 자리 순으로 줄 세워 누가 어느 잔을 받을지 정한다
    this.members = [];
    this.order = null;
    this.picks = null;
    this.arrived = new Set();
    // 혼자 짠: 바텐더가 병을 쥐는 자리
    this.hands = { right: null, left: null };
    this.hand = new THREE.Vector3();
    this.renderBase = 0;
    this.panHint = 0;

    const root = (this.root = new THREE.Group());
    root.position.set(plan.x, tableY, plan.z);
    root.scale.setScalar(this.k);
    scene.add(root);

    const env0 = env.envMap;
    const transparent = drink.op < 0.98;
    this.liquidMat = new THREE.MeshStandardMaterial({
      vertexColors: true, transparent, opacity: drink.op, depthWrite: !transparent,
      roughness: 0.16, metalness: 0, envMap: env0, envMapIntensity: drink.op > 0.85 ? 0.18 : 0.5,
    });
    const geo = glassGeometry(shape);
    const mats = () => {
      const m = glassMaterials(shape, env0);
      dimFor(m, drink);
      return m;
    };
    const coupe = (m, liquidGeo, parent) => {
      const g = new THREE.Group();
      const parts = [];
      if (m.back) parts.push(new THREE.Mesh(geo, m.back));
      const liquid = new THREE.Mesh(liquidGeo, this.liquidMat);
      liquid.castShadow = true;
      parts.push(liquid);
      parts.push(new THREE.Mesh(geo, m.front));
      parts.forEach((p) => g.add(p));
      parent.add(g);
      return { group: g, back: m.back ? parts[0] : null, liquid, front: parts[parts.length - 1] };
    };
    this.coupe = coupe;

    // 층마다 같은 만큼 차니까 술 모양과 유리 재질(수면 높이)은 층마다 하나씩
    this.levels = [];
    this.glasses = [];
    for (let lv = 0; lv < this.L; lv++) {
      const lvl = { mats: mats(), grid: new VoxelGrid(shape.R, 0, shape.H + 2), geo: new THREE.BufferGeometry(), key: '' };
      this.levels.push(lvl);
      for (let i = 0; i < T.count(lv); i++) {
        const c = coupe(lvl.mats, lvl.geo, root);
        const p = T.spot(lv, i, this.pitch);
        c.group.position.set(p[0], (this.L - 1 - lv) * this.lift, p[1]);
        c.lv = lv;
        c.i = i;
        this.glasses.push(c);
      }
    }
    // 들려 가는 잔: 가득 찬 술 한 모양
    this.carryMats = mats();
    this.carryGeo = new THREE.BufferGeometry();
    this.fillLiquid(new VoxelGrid(shape.R, 0, shape.H + 2), this.carryGeo, 1, drink.foam ? drink.foam.h * 0.6 : 0, 0);
    const cl = this.carryMats.front.userData.level;
    if (cl) cl.value = this.levelAt(1) - 0.3;
    this.carried = [];

    // 넘쳐흐르는 줄기 (위층 잔 테두리 네 모서리에서 아래층 잔으로)
    const streamColor = drink.pour?.[0]?.stream ?? drink.color;
    this.streamMat = new THREE.MeshStandardMaterial({ color: streamColor, transparent: true, opacity: 0.75, roughness: 0.1, depthWrite: false });
    let maxStreams = 0;
    for (let lv = 0; lv < this.L - 1; lv++) maxStreams += T.count(lv) * 4;
    this.streams = new THREE.InstancedMesh(UNIT_BOX, this.streamMat, Math.max(1, maxStreams));
    this.streams.count = 0;
    this.streams.frustumCulled = false;
    root.add(this.streams);

    // 병: 옆에서 나타나 꼭대기 잔 위로 와서 기울여 붓는다
    const st = drink.pour?.[0] ?? { v: drink.bottle, color: drink.bottleColor ?? drink.canColor };
    const b = (this.bottle = buildVessel({ v: st.v, color: st.color, label: st.label, cap: st.cap, noBand: st.noBand, liquid: st.liquid ?? streamColor }));
    this.bottleMat = new THREE.MeshStandardMaterial({
      vertexColors: true, roughness: b.rough ?? (b.metal ? 0.3 : b.glassy ? 0.08 : 0.22), metalness: b.metal ? 0.7 : 0.05,
      envMap: env0, envMapIntensity: b.glassy ? 0.4 : 0.8,
      transparent: b.glassy, opacity: b.glassy ? 0.62 : 1, depthWrite: !b.glassy,
    });
    this.holder = new THREE.Group();
    this.bottleMesh = new THREE.Mesh(b.geo, this.bottleMat);
    this.bottleMesh.castShadow = true;
    this.holder.add(this.bottleMesh);
    this.holder.visible = false;
    root.add(this.holder);
    this.pourStream = new THREE.Mesh(UNIT_BOX, this.streamMat);
    this.pourStream.visible = false;
    root.add(this.pourStream);
    this.setRenderBase(0);
    this.update(0);
  }

  levelAt(f) {
    const cs = this.shape.cavityStart;
    return cs + (this.cavityTop - cs) * f;
  }

  // 잔 하나에 담긴 술 (수면은 평평하게, 거품은 살짝 울퉁불퉁)
  fillLiquid(grid, geo, f, foamH, phase) {
    const { shape, drink } = this;
    grid.clear();
    if (f > 0.004) {
      const cs = shape.cavityStart, H = shape.H, surf = Math.min(H, this.levelAt(f));
      const foamColor = drink.foam?.color ?? 0xffffff;
      for (let y = cs; y < (foamH > 0 ? H + 1 : H); y++) {
        const cols = shape.cavityCols[Math.min(y, H - 1)];
        for (let i = 0; i < cols.length; i += 2) {
          const x = cols[i], z = cols[i + 1], yc = y + 0.5;
          if (yc < surf && y < H) grid.set(x, y, z, drink.color);
          else if (foamH > 0 && yc < Math.max(surf, cs + 0.5) + foamH + (hash3(x, z, phase) - 0.5) * 1.1) grid.set(x, y, z, foamColor);
        }
      }
    }
    meshGrid(grid, { jitter: 0.03, out: geo, reuse: true });
  }

  // 받는 사람 (같은 사람은 한 번만)
  add(member) {
    if (this.members.some((m) => m.id === member.id)) return;
    this.members.push(member);
    // 이미 나눠 주기 시작했으면 다 나눠 준 뒤에 자리에 나타난다
  }

  has(id) {
    return this.members.some((m) => m.id === id);
  }

  // 반투명끼리 겹칠 때 먼 것부터 그리도록
  setRenderBase(base) {
    this.renderBase = base;
    const set = (c) => {
      if (c.back) c.back.renderOrder = base + 1;
      c.liquid.renderOrder = base + 2;
      c.front.renderOrder = base + 5;
    };
    this.glasses.forEach(set);
    this.carried.forEach((c) => c && set(c));
    this.streams.renderOrder = base + 3;
    this.pourStream.renderOrder = base + 3;
    this.bottleMesh.renderOrder = base + 6;
  }

  // 나눠 주기 직전: 자리 순으로 줄 세우고 저마다 집어 갈 잔을 정한다
  freeze() {
    const { plan } = this;
    this.order = [...this.members].sort((a, b) => a.seat - b.seat);
    const dirs = this.order.map((m) => [m.entity.root.position.x - plan.x, m.entity.root.position.z - plan.z]);
    this.picks = T.assign(this.L, dirs);
    this.carried = this.order.map((m, q) => {
      if (!this.picks[q]) return null;
      const c = this.coupe(this.carryMats, this.carryGeo, this.scene);
      c.group.visible = false;
      return c;
    });
    this.setRenderBase(this.renderBase);
  }

  // 이 사람의 잔이 자리에 내려앉는 시각
  arrival(member) {
    const n = this.order?.length ?? 0;
    const q = this.order ? this.order.indexOf(member) : -1;
    if (q < 0 || !this.picks[q]) return n ? T.arrive(n - 1, n) : T.SERVE0 + T.CARRY;
    return T.arrive(q, n);
  }

  update(dt) {
    const prev = this.t;
    const t = (this.t += dt);
    if (!this.order && t >= T.SERVE0 - 0.05) this.freeze();
    const { L, shape, drink, pitch, lift } = this;
    const sec = performance.now() / 1000;

    // 탑: 집어 간 잔은 빠진다
    const n = this.order?.length ?? 0;
    const taker = new Map();
    if (this.picks) this.picks.forEach((p, q) => p && taker.set(`${p[0]}:${p[1]}`, q));
    for (let lv = 0; lv < L; lv++) {
      const f = T.levelFill(L, lv, t);
      const foam = drink.foam && f > 0.6 ? drink.foam.h * (0.6 + 0.8 * (1 - f)) : 0;
      const phase = foam > 0 ? Math.floor(sec * 2.5) : 0;
      const lvl = this.levels[lv];
      const level = this.levelAt(f);
      const key = `${Math.round(level * 3)}|${Math.round(foam * 3)}|${phase}`;
      if (key !== lvl.key) {
        lvl.key = key;
        this.fillLiquid(lvl.grid, lvl.geo, f, foam, phase);
      }
      const lu = lvl.mats.front.userData.level;
      if (lu) lu.value = f > 0.02 ? level - 0.3 : -1;
    }
    for (const c of this.glasses) {
      const a = T.appear(L, c.lv, t);
      const q = taker.get(`${c.lv}:${c.i}`);
      c.group.visible = a > 0.01 && !(q != null && t >= T.depart(q, n));
      c.group.scale.setScalar(Math.max(0.001, a));
    }

    // 넘쳐흐르기
    let si = 0;
    const d = (shape.rimR + 0.2) * Math.SQRT1_2, w = 0.5 + Math.sin(sec * 31) * 0.08;
    for (let lv = 0; lv < L - 1; lv++) {
      if (!T.overflowing(L, lv, t)) continue;
      const top = (L - 1 - lv) * lift + shape.H - 0.4;
      const below = (L - 2 - lv) * lift + this.levelAt(T.levelFill(L, lv + 1, t));
      for (let i = 0; i < T.count(lv); i++) {
        const p = T.spot(lv, i, pitch);
        for (let c = 0; c < 4; c++) {
          const x = p[0] + (c % 2 === 0 ? -d : d), z = p[1] + (c < 2 ? -d : d);
          _m.compose(_v.set(x, (top + below) / 2, z), _q.identity(), _s.set(w, Math.max(0.01, top - below), w));
          this.streams.setMatrixAt(si++, _m);
        }
      }
    }
    this.streams.count = si;
    this.streams.instanceMatrix.needsUpdate = true;

    // 병
    const shown = T.bottle(t), tl = T.tilt(t), b = this.bottle;
    this.holder.visible = shown > 0.01;
    this.pourStream.visible = false;
    this.hands.right = null;
    if (shown > 0.01) {
      const topY = (L - 1) * lift + shape.H;
      const mouthX = -shape.rimR * 0.3, restX = -pitch * 1.4 - b.box.max.x;
      const x = lerp(restX, mouthX, tl);
      const y = topY + 5 + (1 - tl) * (b.box.max.y - b.box.min.y) * 0.9;
      this.holder.position.set(x, y, 0);
      this.holder.rotation.set(0, 0, -b.angle * tl);
      this.holder.scale.setScalar(Math.max(0.001, shown));
      if (shown > 0.5) {
        this.root.updateMatrixWorld(true);
        this.hands.right = this.holder.localToWorld(b.box.getCenter(this.hand));
      }
      if (T.pouring(t) && tl > 0.85) {
        const bottom = Math.max(this.levelAt(T.levelFill(L, 0, t)), shape.cavityStart) + (L - 1) * lift;
        const sw = 0.76 + Math.sin(sec * 40) * 0.1;
        this.pourStream.visible = true;
        this.pourStream.position.set(mouthX + 0.25, (bottom + y - 0.2) / 2, 0);
        this.pourStream.scale.set(sw, Math.max(0.01, y - 0.2 - bottom), sw);
      }
    }

    // 나눠 주기: 받는 사람마다 탑에서 잔 하나가 살짝 들려 그 사람 잔 자리로 와서 내려앉는다
    for (let q = 0; q < this.carried.length; q++) {
      const c = this.carried[q];
      if (!c) continue;
      const u = T.carry(q, n, t);
      c.group.visible = u > 0 && u < 1;
      if (!c.group.visible) continue;
      const m = this.order[q], [lv, i] = this.picks[q];
      const p = T.spot(lv, i, pitch);
      const fx = this.plan.x + p[0] * this.k, fy = this.tableY + (L - 1 - lv) * lift * this.k, fz = this.plan.z + p[1] * this.k;
      const to = m.entity.root.position;
      const e = T.smooth((u - 0.12) / 0.76);
      const hop = (10 + 0.06 * Math.hypot(to.x - fx, to.z - fz)) * T.smooth(u / 0.22) * (1 - T.smooth((u - 0.78) / 0.22));
      c.group.position.set(lerp(fx, to.x, e), lerp(fy, this.tableY, e) + hop, lerp(fz, to.z, e));
      c.group.rotation.y = quarter(m.entity.yaw ?? 0) * e;
      c.group.scale.setScalar(lerp(this.k, SCALE * m.entity.root.scale.x, e));
    }

    this.sounds(prev, t);
    // 자리에 내려앉았다
    if (this.order) {
      for (const m of this.members) {
        if (this.arrived.has(m.id) || t < this.arrival(m)) continue;
        this.arrived.add(m.id);
        this.onArrive?.(m);
      }
    }
    if (t > T.SECONDS && !this.done) {
      this.done = true;
      for (const m of this.members) if (!this.arrived.has(m.id)) { this.arrived.add(m.id); this.onArrive?.(m); }
    }
    return this.done;
  }

  // 탑 꼭대기 (월드)
  topWorld(out = _v) {
    return out.set(this.plan.x, this.tableY + (this.L * this.lift + 4) * this.k, this.plan.z);
  }

  sounds(a, b) {
    const audio = this.env.audio, fx = this.env.fx, pan = this.panHint;
    const hit = (when) => a < when && b >= when;
    const { L, shape } = this;
    const info = { material: glassById[this.drink.glass].material, size: shape.contactR * this.k / SCALE };
    // 아래층부터 잔을 하나씩 쌓는 딸깍
    for (let lv = L - 1; lv >= 0; lv--) {
      if (hit((L - 1 - lv) * 0.18 + 0.12)) audio?.clink(info, null, 0.22 + lv * 0.03, pan);
    }
    const top = this.topWorld(new THREE.Vector3());
    if (hit(T.CORK)) {
      audio?.pop(pan);
      for (let i = 0; i < 7; i++) {
        fx?.steam.spawn({ x: top.x - 12, y: top.y + 10, z: top.z, vx: rand(-4, 4), vy: rand(6, 14), vz: rand(-4, 4), wobble: 2, drag: 0.6, life: rand(0.8, 1.4), size: rand(1, 1.8), env: 'steam', color: 0xe8e4dc });
      }
    }
    if (hit(T.POUR0)) audio?.startPour(T.POUR1 - T.POUR0, { carb: 1 });
    // 넘쳐서 아래층으로 흐르기 시작할 때마다 보글
    for (let lv = 0; lv < L - 1; lv++) {
      if (T.overflowing(L, lv, b) && !T.overflowing(L, lv, a)) audio?.fizz(1.6, 0.55, pan);
    }
    if (b > T.POUR0 && b < T.POUR1 && Math.floor(b * 8) !== Math.floor(a * 8) && fx) {
      const h = this.L * this.pitch / 2 * this.k;
      fx.drops.spawn({
        x: this.plan.x + rand(-h, h), y: this.tableY + rand(2, 10), z: this.plan.z + rand(-h, h),
        vx: rand(-10, 10), vy: rand(10, 25), vz: rand(-10, 10), gravity: 420, life: 1.2, size: rand(0.6, 1), color: this.drink.color,
        floor: this.tableY + 0.3, env: 'hold',
      });
    }
    // 잔을 들 때 탑에서 쨍, 자리에 내려놓을 때 톡 + 보글
    const n = this.order?.length ?? 0;
    for (let q = 0; q < n; q++) {
      if (!this.picks[q]) continue;
      if (hit(T.depart(q, n))) audio?.clink(info, null, 0.25, pan);
      if (hit(T.arrive(q, n))) {
        audio?.clink(info, null, 0.32, pan);
        audio?.fizz(0.9, 0.35, pan);
      }
    }
    if (n && hit(T.arrive(n - 1, n))) {
      // 다 나눠 줬다: 반짝
      if (audio?.ready) {
        const t0 = audio.ctx.currentTime, dest = audio.out(pan);
        [1568, 2093, 2637, 3136].forEach((f, i) => audio.tone(f, f, 0.1, 0.9, t0 + i * 0.08, dest, 'sine'));
      }
      fx?.clinkSparks(top.x, top.y - 10, top.z, 1);
    }
  }

  dispose() {
    this.root.removeFromParent();
    for (const c of this.carried) c?.group.removeFromParent();
    for (const lvl of this.levels) {
      lvl.geo.dispose();
      lvl.mats.back?.dispose();
      lvl.mats.front.dispose();
    }
    this.carryGeo.dispose();
    this.carryMats.back?.dispose();
    this.carryMats.front.dispose();
    this.liquidMat.dispose();
    this.streamMat.dispose();
    this.streams.dispose();
    this.bottleMat.dispose();
    this.hands.right = null;
  }
}
