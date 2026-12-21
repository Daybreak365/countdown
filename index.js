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

const descriptions = {win:'Windows 10/11 64비트 · EXE 118 MB', mac:'macOS 13 이상 · Apple 칩 / Intel'};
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
for(const key of ['win','arm','intel']){
  const link=document.querySelector('[data-package="'+key+'"]');
  link.addEventListener('click',e=>{
    if(e.defaultPrevented)return;
    const os=key==='win'?'win':'mac';
    if(chips.open)chips.close();
    showGuide(os,true);
    try{sessionStorage.setItem(sessionKey,os)}catch{}
    byId('firstStatus').textContent='파일을 받은 뒤 '+firstLink.getAttribute('aria-label')+'를 확인하세요.';
  });
}

// Validate each package separately. A mod-only release must leave earlier packages usable.
const repo = 'Daybreak365/countdown';
const filenames = {
  win:'2027-Launcher-Portable.exe', arm:'2027-Launcher-mac-AppleSilicon.zip', intel:'2027-Launcher-mac-Intel.zip'
};
function updatePackages(releases) {
  if (!Array.isArray(releases)) return;
  for (const [key,filename] of Object.entries(filenames)) {
    for (const r of releases) {
      if (!r || r.draft || r.prerelease || !/^[\w.-]+$/.test(r.tag_name) || !Array.isArray(r.assets)) continue;
      const expected = 'https://github.com/' + repo + '/releases/download/' + r.tag_name + '/' + filename;
      const a = r.assets.find(v=> v.name === filename && v.state === 'uploaded' && v.size > 0 && v.browser_download_url === expected);
      if (!a) continue;
      const link = document.querySelector('[data-package="'+key+'"]');
      link.href = expected;
      const size = Math.round(a.size / 1e6) + ' MB';
      if (key !== 'win') link.querySelector('span').textContent = 'ZIP · '+size;
      else {
        descriptions.win='Windows 10/11 64비트 · EXE '+size;
        if(guideOS==='win')byId('spec').textContent=descriptions.win;
      }
      break;
    }
  }
}
// Links in the HTML point to verified build 3 even offline or when GitHub rate-limits a visitor.
const controller = new AbortController();
const deadline = setTimeout(()=>controller.abort(), 5000);
fetch('https://api.github.com/repos/'+repo+'/releases?per_page=20',{signal:controller.signal,credentials:'omit'})
  .then(response=>response.ok ? response.json() : [])
  .then(updatePackages).catch(()=>{}).finally(()=>clearTimeout(deadline));
