// 짠: 술값(카지노 칩). 한 잔에 실제로 들어가는 재료의 원가(원)를 더해 칩으로 바꾼다.
//
//   node mod/tools/jjan/prices.mjs      값 표를 본다 (카탈로그에는 export.mjs 가 넣는다)
//
// 병값은 2026년 무렵 국내 소매가를 어림한 것이다. 값을 고치려면 여기 병값·레시피를 고치고 export.mjs 를 다시 돌린다.

/**
 * 원가를 칩으로: 0.8 제곱이라 비싼 술일수록 덜 가파르게 오른다. 생색만 내는 값이라 보통 술은 한 자릿수다.
 * 코냑(14칩)보다 비싼 술은 더 눌러서, 순서는 남되 아무리 비싸도 TOP 칩을 넘지 않는다 (루이 13세가 26).
 */
const CHIPS_PER_1000 = 2.5, CURVE = 0.8, KNEE = 14, TOP = 26, SOFT = 12;
export const chipsOf = (won) => {
  if (won <= 0) return 0;
  const c = CHIPS_PER_1000 * (won / 1000) ** CURVE, over = c - KNEE;
  return Math.max(1, Math.round(over <= 0 ? c : KNEE + (TOP - KNEE) * over / (over + SOFT)));
};

/** [병값(원), 용량(ml)]. 용량이 1 이면 낱개·한 번 넣는 양의 값. */
const BOTTLES = {
  // 맥주
  beer: [2700, 500], draft: [90000, 20000], cass: [2700, 500], terra: [2700, 500], kelly: [2800, 500], heineken: [3300, 500], asahi: [3600, 500], budweiser: [3000, 500],
  stout: [3300, 440], guinness: [4000, 440], wheat: [3000, 500], hoegaarden: [3300, 500], bluemoon: [3600, 355], paulaner: [3900, 500], ipa: [4500, 473], kriek: [5000, 330],
  // 와인
  redwine: [18000, 750], montes: [38000, 750], w1865: [42000, 750], yellowtail: [13000, 750], whitewine: [18000, 750], rosewine: [20000, 750],
  champagne: [60000, 750], moet: [75000, 750], veuve: [85000, 750], dom: [330000, 750], prosecco: [20000, 750], mead: [30000, 750],
  dryvermouth: [20000, 750], sweetvermouth: [22000, 750],
  // 위스키·코냑
  whisky: [35000, 700], bourbon: [40000, 700], irishwhisky: [38000, 700], jwblack: [48000, 700], ballantines17: [110000, 700], macallan12: [120000, 700], glenfiddich12: [95000, 700],
  royalsalute21: [220000, 700], jackdaniels: [42000, 700], kakubin: [40000, 700], jimbeam: [30000, 700],
  cognac: [90000, 700], hennessyxo: [330000, 700], remyxo: [300000, 700], louis13: [5500000, 700],
  // 스피릿·리큐어
  gin: [28000, 750], bombay: [38000, 750], tanqueray: [36000, 750], hendricks: [58000, 700], beefeater: [30000, 750],
  vodka: [25000, 750], rum: [24000, 750], darkrum: [35000, 750], overproof: [45000, 750], tequila: [38000, 750],
  triplesec: [22000, 700], curacao: [20000, 700], kahlua: [32000, 700], baileys: [35000, 700], grandmarnier: [55000, 700], campari: [33000, 700], aperol: [32000, 700],
  cassis: [25000, 700], amaretto: [38000, 700], midori: [34000, 700], menthe: [20000, 700], banana: [20000, 700], sambuca: [35000, 700], jager: [35000, 700], bitters: [28000, 200],
  // 소주·전통주·사케·고량주
  soju: [1800, 360], chamisul: [1800, 360], cheoeum: [1750, 360], jinro: [1800, 360], saero: [1800, 360], goodday: [1700, 360],
  makgeolli: [1600, 750], jangsu: [1500, 750], jipyeong: [2600, 750], neurin: [3500, 750], dongdongju: [4000, 1000],
  bokbunja: [9000, 375], maesil: [8000, 375], sake: [25000, 720], cheongju: [7000, 700], gaoliang: [22000, 500], andong: [28000, 400], sogokju: [20000, 750],
  igangju: [18000, 375], munbaeju: [24000, 375], omija: [14000, 375], baekseju: [5000, 375],
  // 음료·주스·유제품
  soda: [1200, 500], tonic: [1500, 300], gingerbeer: [2500, 330], colacan: [1700, 355], coke: [1800, 355], cokezero: [1800, 355], pepsi: [1500, 355], pepsizerolime: [1500, 355],
  cidercan: [1600, 355], chilsung: [1600, 355], sprite: [1500, 355], chilsungzero: [1600, 355], grapefruit: [1600, 355],
  energy: [2200, 355], redbull: [2900, 250], monster: [2500, 355], hot6: [1500, 250],
  limejuice: [6000, 500], lemonjuice: [5000, 500], orangejuice: [4000, 1000], pineapple: [4500, 1000], cranberry: [5000, 1000], coconut: [4500, 400],
  syrup: [6000, 1000], grenadine: [9000, 700], cream: [4500, 500], milk: [3000, 1000], eggnog: [7000, 1000], bananamilk: [1700, 240], sikhye: [3000, 1500], sujeonggwa: [3500, 1500], hutgae: [1800, 340],
  // 낱개
  egg: [350, 1], eggwhite: [250, 1], espresso: [500, 1], coffee: [450, 1], teabag: [120, 1], greentea: [250, 1], yuja: [700, 1], cocoa: [600, 1], marshmallow: [150, 1], honey: [800, 1], sugar: [40, 1],
  ssanghwa: [1500, 1], nuts: [400, 1], boba: [500, 1], blacktea: [250, 1], eggplant: [1300, 1], strawberry: [1500, 1], butter: [250, 1], spices: [300, 1], fruit: [900, 1],
  condition: [4500, 1], yeomyeong: [5500, 1],
  olive: [150, 1], lemon: [250, 1], lime: [350, 1], orange: [250, 1], cherry: [200, 1], mint: [600, 1], cinnamon: [250, 1], salt: [30, 1], beans: [40, 1], pine: [500, 1], ice: [60, 1], iceball: [300, 1],
};
const wonOf = (name, amount) => {
  const b = BOTTLES[name];
  if (!b) throw new Error(`값을 모르는 재료: ${name}`);
  return (b[0] / b[1]) * amount;
};

/** 한 잔의 재료: 이름은 병값 표의 것, 수는 ml(낱개는 개수). 그대로 따르는 술은 잔에 담기는 양, 섞는 술은 흔한 표준 레시피. */
const RECIPES = {
  lager: { beer: 264 }, draft: { draft: 288 }, stout: { stout: 264 }, wheat: { wheat: 212, lemon: 1 }, ipa: { ipa: 264 }, kriek: { kriek: 176 },

  red: { redwine: 104 }, white: { whitewine: 104 }, rose: { rosewine: 104 }, champagne: { champagne: 92 },
  vinchaud: { redwine: 170, orange: 1, cinnamon: 1, spices: 1, sugar: 1 }, sangria: { redwine: 120, orangejuice: 40, fruit: 1, ice: 1 }, mead: { mead: 256 },

  neat: { whisky: 60 }, ontherocks: { whisky: 60, iceball: 1 }, highball: { whisky: 45, soda: 135, lemon: 1, ice: 1 },
  hottoddy: { whisky: 45, honey: 0.5, lemon: 1, cinnamon: 1 }, oldfashioned: { bourbon: 60, bitters: 1, sugar: 1, orange: 1, cherry: 1, iceball: 1 },
  irish: { irishwhisky: 40, coffee: 1, sugar: 1, cream: 30 }, cognac: { cognac: 68 },

  martini: { gin: 60, dryvermouth: 10, olive: 1 }, mojito: { rum: 45, limejuice: 20, syrup: 20, mint: 1, soda: 60, lime: 1, ice: 1 },
  margarita: { tequila: 50, triplesec: 20, limejuice: 15, salt: 1, lime: 1 }, bluehawaii: { rum: 45, curacao: 15, pineapple: 90, lemonjuice: 15, cherry: 1, ice: 1 },
  sunrise: { tequila: 45, orangejuice: 90, grenadine: 15, orange: 1, cherry: 1, ice: 1 }, gintonic: { gin: 45, tonic: 135, lime: 1, ice: 1 },
  negroni: { gin: 30, campari: 30, sweetvermouth: 30, orange: 1, iceball: 1 }, cosmo: { vodka: 40, triplesec: 15, cranberry: 30, limejuice: 15, lime: 1 },
  pinacolada: { rum: 50, coconut: 30, pineapple: 50, cherry: 1, ice: 1 }, mule: { vodka: 45, gingerbeer: 120, limejuice: 10, lime: 1, ice: 1 },
  b52: { kahlua: 16, baileys: 16, grandmarnier: 16 }, daiquiri: { rum: 60, limejuice: 20, syrup: 10, lime: 1 }, gimlet: { gin: 60, limejuice: 15, syrup: 15, lime: 1 },
  whiskysour: { bourbon: 45, lemonjuice: 25, syrup: 20, eggwhite: 1, cherry: 1, ice: 1 }, manhattan: { bourbon: 50, sweetvermouth: 20, bitters: 1, cherry: 1 },
  espressomartini: { vodka: 50, kahlua: 30, espresso: 1, beans: 1 }, longisland: { vodka: 15, gin: 15, rum: 15, tequila: 15, triplesec: 15, lemonjuice: 30, syrup: 20, colacan: 60, lemon: 1, ice: 1 },
  cubalibre: { rum: 50, colacan: 120, limejuice: 10, lime: 1, ice: 1 }, whiterussian: { vodka: 50, kahlua: 20, cream: 30, ice: 1 },
  aperolspritz: { prosecco: 90, aperol: 60, soda: 30, orange: 1, ice: 1 }, faust: { overproof: 30, rum: 30, cassis: 15, ice: 1 },
  mimosa: { prosecco: 46, orangejuice: 46 }, kirroyal: { champagne: 82, cassis: 10 }, paloma: { tequila: 50, grapefruit: 120, limejuice: 10, salt: 1, lime: 1, ice: 1 },
  darkstormy: { darkrum: 60, gingerbeer: 100, limejuice: 10, lime: 1, ice: 1 }, sambuca: { sambuca: 48, beans: 1 },
  rainbow: { grenadine: 10, banana: 10, menthe: 10, curacao: 10, vodka: 10 }, amarettosour: { amaretto: 50, lemonjuice: 25, syrup: 10, eggwhite: 1, cherry: 1, ice: 1 },
  midorisour: { midori: 40, vodka: 20, lemonjuice: 20, syrup: 10, cidercan: 70, cherry: 1, ice: 1 }, scorpion: { rum: 90, cognac: 30, orangejuice: 90, lemonjuice: 45, syrup: 20, fruit: 1, ice: 2 },
  tequila: { tequila: 48, salt: 1, lime: 1 },

  soju: { soju: 52 }, makgeolli: { makgeolli: 228 }, dongdongju: { dongdongju: 228 }, bokbunja: { bokbunja: 52 }, maesil: { maesil: 52 }, sake: { sake: 44 }, atsukan: { sake: 44 },
  cheongju: { cheongju: 96 }, gaoliang: { gaoliang: 48 }, andong: { andong: 40 }, sogokju: { sogokju: 96 }, igangju: { igangju: 40 }, munbaeju: { munbaeju: 40 }, omija: { omija: 52 }, baekseju: { baekseju: 52 },

  somaek: { soju: 34, beer: 78 }, yangpok: { beer: 250, whisky: 38 }, jagerbomb: { energy: 220, jager: 40 }, gojingamrae: { beer: 190, soju: 40, colacan: 34 }, maksa: { makgeolli: 137, cidercan: 91 },
  sopok: { beer: 220, soju: 44 }, osipseju: { soju: 26, baekseju: 26 }, titanic: { beer: 220, soju: 44 }, chopstick: { beer: 220, soju: 44 },
  roulette: { gaoliang: 48 },   // 술집은 여섯 잔 모두에 고량주 값을 받는다

  // 따뜻한 차는 공짜: 칩이 떨어져도 앉아서 같이 짠 할 수 있게
  tea: {}, yuja: { yuja: 1 }, cocoa: { cocoa: 1, milk: 150, marshmallow: 1 }, cola: { colacan: 208 }, cider: { cidercan: 208 }, sikhye: { sikhye: 160 }, greentea: { greentea: 1 }, coffee: { coffee: 1 },
  iceame: { espresso: 2, ice: 1 }, eggplant: { eggplant: 1, ice: 1 }, honeywater: { honey: 1 }, hutgae: { hutgae: 208 }, remedy: { condition: 1 }, sujeonggwa: { sujeonggwa: 160, pine: 1, cinnamon: 1 },
  ssanghwa: { ssanghwa: 1, egg: 1, nuts: 1 }, bananamilk: { bananamilk: 208 }, shirleytemple: { cidercan: 185, grenadine: 15, cherry: 1, ice: 1 }, bubbletea: { blacktea: 1, milk: 120, syrup: 20, boba: 1, ice: 1 },

  // 쿠프 잔 열네 개(128 ml 씩)를 채우고 둘러앉은 모두가 마신다: 샴페인 두 병 반
  champagnetower: { champagne: 1792 }, eggnog: { rum: 45, eggnog: 243, cinnamon: 1 }, hotbutteredrum: { darkrum: 50, butter: 1, sugar: 1, spices: 1, cinnamon: 1 },
};

/** 상품(브랜드): 기본 레시피에서 무엇을 무엇으로 바꾸거나 더하는지. */
const swap = (from, ...ids) => Object.fromEntries(ids.map((id) => [id, { [from]: id }]));
const BRANDS = {
  lager: swap('beer', 'cass', 'terra', 'kelly', 'heineken', 'asahi', 'budweiser'), stout: swap('stout', 'guinness'), wheat: swap('wheat', 'hoegaarden', 'bluemoon', 'paulaner'),
  red: { montes: { redwine: 'montes' }, 1865: { redwine: 'w1865' }, yellowtail: { redwine: 'yellowtail' } }, champagne: swap('champagne', 'moet', 'veuve', 'dom'),
  neat: swap('whisky', 'jwblack', 'ballantines17', 'macallan12', 'glenfiddich12', 'royalsalute21'), ontherocks: swap('whisky', 'jwblack', 'jackdaniels', 'macallan12'),
  highball: swap('whisky', 'kakubin', 'jimbeam', 'jackdaniels'), cognac: swap('cognac', 'hennessyxo', 'remyxo', 'louis13'), gintonic: swap('gin', 'bombay', 'tanqueray', 'hendricks', 'beefeater'),
  margarita: { frozen: { '+ice': 2 } }, daiquiri: { strawberry: { '+strawberry': 1 } }, soju: swap('soju', 'chamisul', 'cheoeum', 'jinro', 'saero', 'goodday'),
  makgeolli: swap('makgeolli', 'jangsu', 'jipyeong', 'neurin'), cola: swap('colacan', 'coke', 'cokezero', 'pepsi', 'pepsizerolime'), cider: swap('cidercan', 'chilsung', 'sprite', 'chilsungzero'),
  jagerbomb: swap('energy', 'redbull', 'monster', 'hot6'), remedy: swap('condition', 'condition', 'yeomyeong'),
};

/** 한 잔의 원가(원). 레시피나 상품이 표에 없으면 멈춘다 (새 술을 넣고 값을 빠뜨리지 않게). */
export function costOf(drink, variant = '') {
  const base = RECIPES[drink];
  if (!base) throw new Error(`레시피가 없는 술: ${drink} (prices.mjs 에 넣으세요)`);
  const change = variant ? BRANDS[drink]?.[variant] : {};
  if (!change) throw new Error(`값을 모르는 상품: ${drink}/${variant} (prices.mjs 에 넣으세요)`);
  let won = 0;
  for (const [name, amount] of Object.entries(base)) won += wonOf(change[name] ?? name, amount);
  for (const [name, amount] of Object.entries(change)) if (name.startsWith('+')) won += wonOf(name.slice(1), amount);
    else if (!(name in base)) throw new Error(`${drink}/${variant}: 레시피에 ${name} 이(가) 없다`);
  return won;
}
export const priceOf = (drink, variant) => chipsOf(costOf(drink, variant));

if (process.argv[1]?.endsWith('prices.mjs')) {
  const { DRINKS, CATEGORIES } = await import('../../../jjan/public/js/data.js');
  for (const c of CATEGORIES) {
    console.log(`\n${c.name}`);
    for (const d of DRINKS.filter((x) => x.cat === c.id))
      console.log(`  ${d.name} ${priceOf(d.id)}칩 (${Math.round(costOf(d.id))}원)` + (d.variants ?? []).map((v) => `, ${v.name} ${priceOf(d.id, v.id)}`).join(''));
  }
}
