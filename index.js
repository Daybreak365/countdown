'use strict';
function platformFor({platform = '',userAgent = '',userAgentData,maxTouchPoints = 0}) {
  const os = userAgentData?.platform || platform;
  if (userAgentData?.mobile || /Android|iPad|iPod|iPhone|Windows Phone|Mobile/i.test(userAgent)
      || /Android|iOS/i.test(os) || (/Mac/i.test(os) && maxTouchPoints > 1)) return 'mobile';
  if (/Win32|Win64|Windows/i.test(os) || /Windows NT/i.test(userAgent)) return 'win';
  if (/macOS|MacIntel|MacPPC|Macintosh/i.test(os) || /Macintosh/i.test(userAgent)) return 'mac';
  return 'other';
}

const byId = id => document.getElementById(id);
const current = platformFor(navigator);
if (current === 'win' || current === 'mac') byId(current).classList.add('mint');
if (current === 'mobile') {
  byId('mobile').hidden = false;
  byId('actions').hidden = true;
}
const reveal = byId('reveal');
reveal.addEventListener('click', () => {
  const actions = byId('actions');
  actions.hidden = !actions.hidden;
  reveal.setAttribute('aria-expanded', String(!actions.hidden));
  reveal.textContent = actions.hidden ? 'PC용 파일 직접 선택' : '파일 선택 접기';
  if (!actions.hidden) actions.scrollIntoView({block:'nearest'});
});
const copy = byId('copy');
copy.addEventListener('click', async () => {
  const url = location.href.split(/[?#]/)[0];
  const label = copy.querySelector('span');
  label.setAttribute('aria-live','polite');
  try {
    await navigator.clipboard.writeText(url);
    label.textContent = '링크를 복사했어요';
    setTimeout(()=> label.textContent = '다운로드 페이지 링크 복사', 2500);
  } catch {
    const field = byId('url');
    field.hidden = false;
    field.value = url;
    field.focus();
    field.select();
    label.textContent = '아래 주소를 길게 눌러 복사하세요';
  }
});
const chips = byId('chips');
byId('mac').addEventListener('click',()=>chips.showModal());
chips.querySelector('.close').addEventListener('click',()=>chips.close());
chips.addEventListener('click', e => {if(e.target === chips) chips.close()});

const descriptions = {win:'Windows 10/11 64비트 · EXE', mac:'macOS 13 이상 · Apple 칩 / Intel'};
const hint = document.querySelector('.hint');
const firstLink = document.querySelector('.hint a');
let guideOS = current;
function showGuide(os,highlight){
  if(os!=='win' && os!=='mac')return;
  guideOS=os;
  const label=os==='mac'?'Mac':'Windows';
  byId('spec').textContent=descriptions[os];
  firstLink.href='connect.html#'+os;
  firstLink.setAttribute('aria-label',label+' 첫 실행 안내');
  if(highlight)hint.classList.add('is-ready');
}
// GitHub delivers the files directly. No browser download-completion event is available here.
const sessionKey='countdown-first-run-v1';
let lastChoice;
try{lastChoice=sessionStorage.getItem(sessionKey)}catch{}
if(lastChoice==='mac'||lastChoice==='win')showGuide(lastChoice,true);
else showGuide(current,false);
const packages = document.querySelectorAll('a[data-package]');
for(const link of packages){
  link.addEventListener('click',e=>{
    if(e.defaultPrevented || link.dataset.unavailable)return;
    const os=link.dataset.package==='win'?'win':'mac';
    if(chips.open)chips.close();
    showGuide(os,true);
    try{sessionStorage.setItem(sessionKey,os)}catch{}
    byId('firstStatus').textContent='파일을 받은 뒤 '+firstLink.getAttribute('aria-label')+'를 확인하세요.';
  });
}

// Keep GitHub's /latest/download/ URLs even after metadata loads. GitHub
// chooses the release at click time, including on tabs left open during a build.
function updatePackages(release) {
  if (!release || release.draft || release.prerelease || !Array.isArray(release.assets)) return;
  for (const link of packages) {
    const filename = link.pathname.split('/').pop();
    const asset = release.assets.find(a => a.name === filename && a.state === 'uploaded' && a.size > 0);
    const windows = link.dataset.package === 'win';
    if (!asset) {
      // The workflow can publish the mod even when a launcher build fails.
      link.dataset.unavailable = 'true';
      link.href = 'https://github.com/Daybreak365/countdown/releases/latest';
      link.querySelector('span').textContent = windows ? 'Windows 파일 없음 · 릴리스 보기' : '파일 없음 · 릴리스 보기';
      link.classList.remove('mint');
      continue;
    }
    const size = Math.round(asset.size / 1e6) + ' MB';
    if (windows) {
      descriptions.win = 'Windows 10/11 64비트 · EXE ' + size;
      if (guideOS === 'win') byId('spec').textContent = descriptions.win;
    } else {
      link.querySelector('span').textContent = 'ZIP · ' + size;
    }
  }
}

// The links in the HTML work immediately, even if the API is rate-limited.
const controller = new AbortController();
const deadline = setTimeout(() => controller.abort(), 5000);
fetch('https://api.github.com/repos/Daybreak365/countdown/releases/latest', {
  signal:controller.signal, credentials:'omit', cache:'no-store'
})
  .then(response => response.ok ? response.json() : null)
  .then(updatePackages).catch(() => {}).finally(() => clearTimeout(deadline));
