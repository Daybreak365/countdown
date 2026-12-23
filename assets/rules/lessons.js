(() => {
  'use strict';

  // Examples use a 100-chip stake, so the multiplier in hundredths also equals the payout.
  function practice(root, title, hint) {
    root.setAttribute('role', 'group');
    root.setAttribute('aria-label', title);
    const heading = document.createElement('h3');
    heading.textContent = title;
    const note = document.createElement('p');
    note.textContent = hint;
    const result = document.createElement('div');
    result.className = 'weResult';
    result.setAttribute('role', 'status');
    result.setAttribute('aria-atomic', 'true');
    const label = document.createElement('strong');
    const detail = document.createElement('span');
    result.append(label, detail);
    root.replaceChildren(heading, note, result);

    function row(options, choose, toggle = false) {
      const group = document.createElement('div');
      group.className = 'weOptions';
      result.before(group);
      return options.map(([name, sub], i) => {
        const button = document.createElement('button');
        button.type = 'button';
        if (toggle) button.setAttribute('aria-pressed', 'false');
        const text = document.createElement('b');
        text.textContent = name;
        button.append(text);
        if (sub) {
          const info = document.createElement('span');
          info.textContent = sub;
          button.append(info);
        }
        button.addEventListener('click', () => choose(i));
        group.append(button);
        return button;
      });
    }

    function show(title, why, state = '') {
      result.dataset.state = state;
      label.textContent = title;
      detail.textContent = why;
    }

    function settle(chips, why) {
      const net = chips - 100;
      const change = net > 0 ? '+' + net : net < 0 ? '−' + Math.abs(net) : '0';
      show('지급 ' + chips + '칩 · 손익 ' + change + '칩', why, net > 0 ? 'win' : net < 0 ? 'loss' : '');
    }
    return {row, show, settle};
  }

  function crash(root) {
    const {row, settle} = practice(root, '내리는 순간에 따라 얼마나 받을까요?',
      '100칩을 걸었어요. 세 가지 상황을 눌러 지급액을 비교해 보세요.');
    const cases = [
      [150, '돔이나 난간을 우클릭한 순간의 1.50배로 확정돼요. 받은 150칩에 원금 100칩이 포함돼요.'],
      [90, '터지기 전에 내려도 1배 아래라면 손해예요. 100칩의 0.90배인 90칩만 돌아와요.'],
      [0, '내리기 전에 불꽃이 터졌어요. 그전에 몇 배까지 올랐든, 건 100칩을 모두 잃어요.']
    ];
    const choices = row([['1.50배', '내리기'], ['0.90배', '내리기'], ['폭발', '못 내림']], select, true);
    function select(i) {
      choices.forEach((b, j) => b.setAttribute('aria-pressed', String(i === j)));
      settle(...cases[i]);
    }
    select(0);
  }

  function pinball(root) {
    const {row, settle} = practice(root, '배수를 더해 1배를 넘겨 보세요',
      '100칩으로 시작해요. 첫 길을 고르고 공이 맞힌 곳을 눌러 보세요. 지금 공이 빠지면 얼마를 받을까요?');
    let first = 0, extra = 0, targets = 0, bumper = 1;
    const lanes = row([['불 켜진 길', '+0.16배'], ['다른 길', '+0.08배']], i => {
      first = i;
      update();
    }, true);
    const actions = row([['범퍼', '+0.01배'], ['새 과녁', '+0.07배'], ['자동 플리퍼', '공 살리기']], i => {
      if (i === 0) {
        extra += bumper;
        update('범퍼에 맞아 ' + (bumper / 100).toFixed(2) + '배를 더했어요.');
      } else if (i === 1) {
        targets = (targets + 1) % 6;
        extra += targets ? 7 : 307;
        update(targets ? '서로 다른 과녁 ' + targets + '개를 맞혔어요. 여섯 개를 모으면 3배가 더 붙어요.'
          : '여섯 번째 과녁 0.07배에 완성 보너스 3배를 더했어요. 다시 모을 수 있어요.');
      } else {
        bumper = Math.min(12, bumper + 1);
        update('기계가 공을 살렸어요. 다음 범퍼부터 한 번에 ' + (bumper / 100).toFixed(2) + '배씩 더해요.');
      }
    });
    const meter = document.createElement('progress');
    meter.max = 100;
    meter.setAttribute('aria-label', '원금 100칩까지 채운 비율');
    actions[0].parentElement.after(meter);
    function update(note = '') {
      lanes.forEach((b, j) => b.setAttribute('aria-pressed', String(first === j)));
      actions[0].lastChild.textContent = '+' + (bumper / 100).toFixed(2) + '배';
      actions[1].lastChild.textContent = targets + '/6 · +0.07배';
      const total = Math.min(10000, (first ? 8 : 16) + extra);
      meter.value = Math.min(100, total);
      const status = total < 100 ? '원금까지 ' + (100 - total) + '칩 남았어요.'
        : total === 100 ? '원금과 같아요.' : total === 10000 ? '배수 한도에 닿았어요.' : '원금을 넘겼어요.';
      settle(total, '현재 ' + (total / 100).toFixed(2) + '배예요. ' + status + (note ? ' ' + note : ''));
    }
    const reset = document.createElement('button');
    reset.type = 'button';
    reset.className = 'weReset';
    reset.textContent = '처음부터';
    reset.addEventListener('click', () => {
      first = extra = targets = 0;
      bumper = 1;
      update();
    });
    const gauge = document.createElement('div');
    gauge.className = 'weGauge';
    meter.before(gauge);
    gauge.append(meter, reset);
    update();
  }

  function seotda(root) {
    const {row, show} = practice(root, '세 장 중 어떤 두 장을 쓸까요?',
      '상대는 독사(1월·4월)예요. 두 장을 고르세요. 선택한 패를 다시 누르면 뺄 수 있어요.');
    const picked = [];
    const cards = row([['1월 광'], ['2월 열끗'], ['2월 띠']], choose, true);
    function choose(i) {
      if (picked.includes(i)) picked.splice(picked.indexOf(i), 1);
      else {
        if (picked.length === 2) picked.shift();
        picked.push(i);
      }
      cards.forEach((b, j) => b.setAttribute('aria-pressed', String(picked.includes(j))));
      if (picked.length < 2) {
        show(picked.length ? '한 장 더 골라 보세요.' : '두 장을 골라 보세요.', '같은 월을 두 장 모으면 땡이 돼요.');
      } else if (picked.includes(0)) {
        show('알리 · 독사에 승리', '1월과 2월이면 알리예요. 2월은 열끗과 띠 중 어느 쪽을 써도 돼요.', 'win');
      } else {
        show('이땡 · 독사에 승리', '2월 두 장이라 이땡이에요. 이 세 장으로 만들 수 있는 가장 센 패로, 알리도 이겨요.', 'win');
      }
    }
    show('내 패 0 / 2장', '두 장을 고르면 족보와 승패가 여기에 나와요.');
  }

  class WinterExercise extends HTMLElement {
    connectedCallback() {
      if (this.initialized) return;
      const lessons = {crash, pinball, seotda};
      const game = this.getAttribute('game');
      if (!Object.hasOwn(lessons, game)) return;
      this.initialized = true;
      lessons[game](this);
    }
  }
  customElements.define('winter-exercise', WinterExercise);
})();
