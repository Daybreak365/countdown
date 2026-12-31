'use strict';

(() => {
  const badge = document.getElementById('serverStatus');
  const opening = Date.parse(document.getElementById('serverOpening').dateTime);
  // Same Java server as launcher/app/server-config.json. A ping does not check admission.
  const address = 'saebyeok.iptime.org';
  const endpoints = [
    'https://api.mcstatus.io/v2/status/java/' + address + '?query=false',
    'https://api.mcsrvstat.us/3/' + address
  ];
  const recent = 90000;
  const clock = new Intl.DateTimeFormat('ko-KR', {
    timeZone: 'Asia/Seoul', hourCycle: 'h23', hour: '2-digit', minute: '2-digit', second: '2-digit'
  });
  let timer, active;

  function display(state, label, detail) {
    if (badge.dataset.state !== state) {
      badge.dataset.state = state;
      badge.textContent = label;
    }
    badge.title = detail;
    badge.hidden = false;
  }

  function timestamp(value) {
    if (!Number.isFinite(value) || value <= 0) return 0;
    return value < 1e12 ? value * 1000 : value;
  }

  async function readStatus(url, signal) {
    try {
      const response = await fetch(url, {
        credentials: 'omit', cache: 'no-store', referrerPolicy: 'no-referrer', signal
      });
      if (!response.ok) return null;
      const data = await response.json();
      if (typeof data?.online !== 'boolean') return null;
      const checked = timestamp(data.retrieved_at ?? data.debug?.cachetime) || Date.now();
      const expires = timestamp(data.expires_at ?? data.debug?.cacheexpire);
      return {online: data.online, checked, expires};
    } catch {
      return null;
    }
  }

  // Ignore expired samples and never carry a pre-opening result across the opening time.
  function usable(sample, now) {
    return sample && (!sample.expires || sample.expires > now) &&
      (now < opening || sample.checked >= opening);
  }

  function render(results, complete) {
    const now = Date.now();
    const valid = results.filter(r => usable(r, now));
    const fresh = valid.filter(r => now - r.checked < recent);
    const online = fresh.filter(r => r.online);
    if (online.length) {
      const time = clock.format(Math.max(...online.map(r => r.checked)));
      const detail = now < opening ? '아직 정식 오픈 전이에요.' : '런처에서 접속해 보세요.';
      display('online', '서버 온라인', detail + ' 마지막 응답 ' + time + ' (한국 시간)');
    } else if (complete) {
      if (valid.length === endpoints.length && fresh.length && valid.every(r => !r.online)) {
        display('offline', '서버 오프라인', '두 곳에서 모두 게임 서버의 응답을 받지 못했어요.');
      } else {
        display('unknown', '상태 확인 불가', '서버 상태를 확인하지 못했어요. 잠시 후 다시 확인해요.');
      }
    }
  }

  async function check() {
    clearTimeout(timer);
    if (document.hidden || active) return;
    if (badge.hidden) {
      display('pending', '서버 확인 중', '서버 응답을 확인하고 있어요.');
    }
    const controller = new AbortController();
    active = controller;
    const deadline = setTimeout(() => controller.abort(), 9000);
    const results = await Promise.all(endpoints.map(async url => {
      const result = await readStatus(url, controller.signal);
      if (active === controller && result?.online) render([result], false);
      return result;
    }));
    clearTimeout(deadline);
    if (active !== controller) return;
    active = null;

    render(results, true);
    const now = Date.now();
    let delay = badge.dataset.state === 'online' ? 30000 : 15000;
    for (const result of results) {
      if (result?.expires > now) delay = Math.min(delay, Math.max(5000, result.expires - now + 1000));
    }
    if (opening > now) delay = Math.min(delay, opening - now);
    timer = setTimeout(check, delay);
  }

  document.addEventListener('visibilitychange', () => {
    if (document.hidden) {
      clearTimeout(timer);
      active?.abort();
      active = null;
    } else {
      check();
    }
  });
  check();
})();
