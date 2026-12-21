(() => {
  'use strict';
  // ChinchiroRules.hand and compare, with the parent fixed at 2·2·5.
  function explain(faces) {
    const [a, b, c] = [...faces].sort();
    if (a === c) {
      return a === 1
        ? ['핀조로', 'win', '내가 이겨요 · 5배', '1이 셋이면 가장 강한 조합이에요. 6이 셋이어도 핀조로를 못 이겨요.']
        : ['조로', 'win', '내가 이겨요 · 3배', '셋이 모두 같으면 짝을 빼지 않아요. 조로는 일반 눈과 시고로를 이겨요.'];
    }
    if (a === 4 && b === 5 && c === 6)
      return ['시고로', 'win', '내가 이겨요 · 2배', '4·5·6은 순서와 상관없이 특별한 조합이에요. 일반 눈은 모두 이겨요.'];
    if (a === 1 && b === 2 && c === 3)
      return ['히후미', 'lose', '내가 져요 · 2배', '1·2·3은 가장 약한 조합이에요. 다시 던질 수 없고 눈사람에게 두 배를 내요.'];
    if (a !== b && b !== c)
      return ['짝이 없어요', 'retry', '다시 던져요', '짝도 특별한 조합도 없어요. 세 번 내내 이러면 ‘눈 없음’으로 눈사람의 5에 져요.'];
    const point = a === b ? c : a;
    const intro = b + ' 두 개를 빼면 ' + point + ([1, 3, 6].includes(point) ? '이' : '가') + ' 남아요. ';
    const label = '남은 눈 ' + point;
    if (point > 5) return [label, 'win', '내가 이겨요', intro + '눈사람의 5보다 커요.', b];
    if (point < 5) return [label, 'lose', '내가 져요', intro + '눈사람의 5보다 작아요.', b];
    return [label, 'draw', '비겼어요', '짝의 숫자는 상관없어요. 양쪽 모두 5가 남아서 비겨요.', b];
  }

  document.addEventListener('click', event => {
    const button = event.target.closest('.chPractice button');
    if (!button) return;
    const root = button.closest('.chPractice');
    if (button.matches('.chMovie')) {
      const clip = root.closest('.detail').querySelector('.rulesClip');
      clip.scrollIntoView({block: 'center'});
      const cover = clip.querySelector('.clipCover');
      const video = clip.querySelector('video');
      if (!cover.hidden) cover.click();
      else {
        video.focus({preventScroll: true});
        if (video.paused) video.play().catch(() => {clip.querySelector('.clipError').hidden = false;});
      }
      return;
    }
    const dice = [...root.querySelectorAll('.chMine button')];
    const faces = button.dataset.roll
      ? Array.from(button.dataset.roll, Number)
      : dice.map(die => die === button ? Number(die.dataset.face) % 6 + 1 : Number(die.dataset.face));
    const [name, outcome, title, why, pair] = explain(faces);
    dice.forEach((die, i) => {
      die.dataset.face = faces[i];
      die.classList.toggle('chPair', faces[i] === pair);
      die.setAttribute('aria-label', ['첫째', '둘째', '셋째'][i] + ' 주사위 ' + faces[i] + ', 눌러서 바꾸기');
    });
    root.querySelectorAll('[data-roll]').forEach(option => {
      option.setAttribute('aria-pressed', String(option.dataset.roll === faces.join('')));
    });
    root.querySelector('.chMine b').textContent = '나　' + faces.join('·');
    root.querySelector('.chMine strong').textContent = name;
    const result = root.querySelector('.chResult');
    result.dataset.outcome = outcome;
    result.querySelector('b').textContent = title;
    result.querySelector('span').textContent = why;
  });
})();
