'use strict';

(() => {
  const badge = document.getElementById('serverStatus');
  const opening = Date.parse(document.getElementById('serverOpening').dateTime);
  // Same Java server as launcher/app/server-config.json. A ping does not check admission.
  const endpoint = 'https://api.mcstatus.io/v2/status/java/saebyeok.iptime.org?query=false';
  const interval = 60000;
  let timer, active;

  function display(state, label, detail) {
    if (badge.dataset.state !== state) {
      badge.dataset.state = state;
      badge.textContent = label;
    }
    badge.title = detail;
    badge.hidden = false;
  }

  async function check() {
    clearTimeout(timer);
    if (document.hidden || active) return;
    if (badge.hidden) display('pending', '서버 확인 중', '서버 응답을 확인하고 있어요.');
    const controller = new AbortController();
    active = controller;
    const deadline = setTimeout(() => controller.abort(), 9000);
    try {
      const response = await fetch(endpoint, {
        credentials: 'omit', cache: 'no-store', referrerPolicy: 'no-referrer', signal: controller.signal
      });
      if (!response.ok) throw new Error('Status unavailable');
      const data = await response.json();
      if (active !== controller) return;
      if (typeof data?.online !== 'boolean') throw new Error('Invalid server status');
      if (data.online) {
        display('online', '서버 온라인', Date.now() < opening
          ? '서버가 응답하고 있어요. 아직 정식 오픈 전이에요.'
          : '서버가 응답하고 있어요. 런처에서 접속해 보세요.');
      } else {
        display('offline', '서버 오프라인', '현재 게임 서버가 응답하지 않아요.');
      }
    } catch {
      if (active === controller) display('unknown', '상태 확인 불가', '서버 상태를 확인하지 못했어요. 잠시 후 다시 확인해요.');
    } finally {
      clearTimeout(deadline);
      if (active === controller) {
        active = null;
        const untilOpening = opening - Date.now();
        timer = setTimeout(check, untilOpening > 0 ? Math.min(interval, untilOpening) : interval);
      }
    }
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
