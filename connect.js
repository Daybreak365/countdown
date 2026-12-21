'use strict';

const byId = id => document.getElementById(id);
const stage = byId('stage');
const demo = byId('demo');
const shadow = demo.attachShadow({mode:'open'});
const client = id => shadow.getElementById(id);
const slides = Array.from(byId('slides').children);
const seek = byId('seek');
const spot = byId('spot');
const cursor = byId('cursor');
const auto = byId('auto');
const labels = [...document.querySelectorAll('.labels span')];
const dots = [...document.querySelectorAll('.rail i')];
const reduced = matchMedia('(prefers-reduced-motion: reduce)');
const systems = [...document.querySelectorAll('[data-os]')];
let os = location.hash === '#mac' || (/Mac/.test(navigator.userAgentData?.platform || navigator.platform) && navigator.maxTouchPoints <= 1) ? 'mac' : 'win';
let index = 0;
let mode = 'normal';
let autoplay = 0;
let progress = 0;
let authTimer = 0;
let frame = 0;
let resumeDemo = false;
const codeSteps = [...document.querySelectorAll('[data-frame]')];
// Illustrate paste using a fixed sample. No editable field or system clipboard.
const codeFrames = [
  {target:'authCopy', label:'복사', row:0, ms:1650},
  {target:'authCopy', label:'복사 완료', row:0, ms:1100},
  {target:'sampleField', label:'붙여넣기', row:1, ms:2150},
  {target:'sampleField', label:'붙여넣기 완료', row:1, ms:1700},
  {target:'sampleNext', label:'다음', row:2}
];
const authDuration=codeFrames.reduce((sum,f)=>sum+(f.ms||0),2200);
const steps = ['Minecraft 준비 중', 'Java 준비 중', '모드 로더 준비 중', '게임 파일 준비 중', '최신 모드 확인 중', '모드 준비 중', '게임 실행 중'];
const alternate = {link: ['linkCopyButton','인증 링크 복사'], code: ['byCode','코드로 연동'], command: ['copyCommand','명령어 복사']};
const clamp = (v,min,max) => Math.max(min,Math.min(max,v));
const limit = n => clamp(n,0,slides.length-1);

function openSetup(){
  if(location.hash==='#auth'){choose(1);return}
  if(!['#win','#mac'].includes(location.hash))return;
  const setup=byId('mac');
  document.querySelector('.lead').before(setup);
  setup.classList.add('featured');
  setup.open=true;
  setSystem(location.hash.slice(1));
  byId('main').scrollIntoView({block:'start'});
}
function setSystem(value){
  os=value;
  const setup=byId('mac');
  if(setup.classList.contains('featured')){
    byId('prep-win').hidden=os!=='win';
    byId('prep-mac').hidden=os!=='mac';
    setup.querySelector('summary').textContent=(os==='mac'?'Mac':'Windows')+' 첫 실행 안내';
  }
  client('device').classList.toggle('mac',os==='mac');
  for(const button of systems) button.setAttribute('aria-pressed',String(button.dataset.os===os));
  byId('modifier').textContent=client('sampleMod').textContent=os==='mac'?'⌘ Command':'Ctrl';
  place();
}
function showCodeFrame(value){
  clearTimeout(authTimer);
  authTimer=0;
  frame=value;
  const current=codeFrames[frame];
  stage.dataset.auth=String(frame);
  const panel=client('authOverlay');
  panel.toggleAttribute('data-copied',frame>=1);
  panel.toggleAttribute('data-editing',frame===2);
  panel.toggleAttribute('data-filled',frame>=3);
  client('copied').hidden=frame<1;
  client('sampleText').textContent=frame>=3?client('authCode').textContent:'인증 코드';
  codeSteps.forEach((control,i)=>{
    if(current.row===i)control.setAttribute('aria-current','step');
    else control.removeAttribute('aria-current');
  });
  cursor.classList.toggle('tap',frame===1||frame===3);
  place();
  if(current.ms && (!reduced.matches||autoplay)){
    if(document.hidden)resumeDemo=true;
    else authTimer=setTimeout(()=>showCodeFrame(frame+1),current.ms);
  }
}
function playCodeFrame(value){
  stop();
  showCodeFrame(value);
}
function clickCode(){
  if(frame===4){choose(2);return}
  // A selected target performs that action immediately, even with motion reduced.
  playCodeFrame(frame===0 && reduced.matches?2:frame+1);
}
// The launcher lives in an inert shadow tree. Position the overlay from the actual
// button box, including the platform-dependent width of the window controls.
function place(){
  const box = demo.getBoundingClientRect();
  if(!box.width) return;
  const auth=index===1?codeFrames[frame]:null;
  const zoom=auth && box.width<545;
  client('device').style.transform=zoom?'scale('+(box.width/740)+') translate(-220px,-52px)':'scale('+(box.width/960)+')';
  const [target,label] = auth ? [auth.target,frame===2?(os==='mac'?'⌘ + V':'Ctrl + V')+' 붙여넣기':auth.label]
    : alternate[mode] || [slides[index].dataset.screen,slides[index].dataset.label];
  const node=client(target);
  demo.setAttribute('aria-label',byId('caption').textContent+', '+label);
  if(!node || !node.offsetWidth){
    spot.hidden=cursor.hidden=true;
    return;
  }
  const r=node.getBoundingClientRect();
  const width=Math.max(r.width+8,36);
  const height=Math.max(r.height+6,23);
  const x=clamp(r.left-box.left+(r.width-width)/2,3,box.width-width-3);
  const y=clamp(r.top-box.top+(r.height-height)/2,3,box.height-height-3);
  const wait = index===3;
  spot.hidden=false;
  spot.classList.toggle('side',mode==='command');
  spot.style.setProperty('--space',Math.floor(box.width-x-width-15)+'px');
  spot.classList.toggle('above',auth?frame>=2:y>box.height*.55);
  Object.assign(spot.style,{left:x+'px',top:y+'px',width:width+'px',height:height+'px'});
  const action=auth && frame<4?'인증 시연 계속하기':mode==='code'?'명령어 복사 화면 보기':'다음 단계 보기';
  spot.setAttribute('aria-label',label+' · '+action);
  const tag=byId('targetName');
  tag.textContent=label;
  const half=tag.offsetWidth/2;
  const center=x+width/2;
  const shift=clamp(center,half+8,box.width-half-8)-center;
  tag.style.setProperty('--labelx','calc(50% + '+shift+'px)');
  tag.style.setProperty('--tipx','calc(50% - '+shift+'px)');
  cursor.hidden=wait;
  cursor.style.left=Math.min(x+width*.79-3,box.width-cursor.offsetWidth-2)+'px';
  cursor.style.top=y+height*.69-3+'px';
}
function renderClient(){
  const busy=index===3, login=index===1;
  client('accountName').textContent=index>=2?'Snowman':'Microsoft 계정';
  client('accountHint').textContent=login?'로그인 중':index>=2?'로그인됨':'로그인';
  client('authOverlay').hidden=!login;
  client('playLabel').textContent=busy?'준비 중':login?'로그인 중':'플레이';
  client('accountButton').disabled=client('playButton').disabled=busy||login;
  client('dockStatus').hidden=client('cancelButton').hidden=shadow.querySelector('.progress-track').hidden=!busy;
  clearInterval(progress);
  if(busy){
    let tick=reduced.matches?4:0;
    function show(){
      client('statusText').textContent=steps[tick];
      client('progressBar').style.transform='scaleX('+((tick+1)/steps.length)+')';
    }
    show();
    if(!reduced.matches) progress=setInterval(()=>{
      tick++;
      show();
      if(tick===steps.length-1) clearInterval(progress);
    },770);
  }
  const game = index>=4;
  client('game').hidden=!game;
  byId('systems').hidden=game;
  document.querySelector('.gameCaption').hidden=!game;
  shadow.querySelector('.app').hidden=game;
  byId('caption').textContent=game?'게임 미리보기':'런처 미리보기';
  client('discord').hidden=client('backdrop').hidden=index===6;
  client('arrival').hidden=index!==6;
  client('connectOptions').hidden=index!==4||mode==='command';
  client('linkDiscord').textContent=mode==='link'?'인증 취소':'브라우저로 Discord 연결';
  client('linkCopyButton').hidden=mode!=='link';
  client('botOptions').hidden=mode!=='command';
  client('completed').hidden=index!==5;
  for(const key of ['normal','link','code','command']) byId(key+'Copy').hidden=mode!==key;
  byId('normal').hidden=mode==='normal';
  byId('fallbackLink').hidden=mode==='link';
  byId('fallbackBot').hidden=mode==='command'||mode==='code';
  if(login)showCodeFrame(0);
  else place();
}
function render(n,branch='normal'){
  clearTimeout(authTimer);
  delete stage.dataset.auth;
  cursor.classList.remove('tap');
  index=limit(n);
  mode=index===4?branch:'normal';
  slides.forEach((el,i)=>el.hidden=index!==i);
  byId('stepNumber').textContent=String(index+1).padStart(2,'0');
  byId('prev').disabled=index===0;
  byId('next').innerHTML=index===slides.length-1?'처음부터 보기 <span aria-hidden="true">↺</span>':'다음 단계 <span aria-hidden="true">→</span>';
  seek.value=String(index+1);
  seek.setAttribute('aria-valuetext',(index+1)+'단계 '+slides[index].querySelector('h2').textContent);
  seek.parentElement.style.setProperty('--percent',(100*index/(slides.length-1))+'%');
  labels.forEach((el,i)=>el.classList.toggle('active',i===index));
  dots.forEach((el,i)=>el.classList.toggle('done',i<=index));
  renderClient();
  if(index===slides.length-1) stop();
}
function playerIcon(playing){
  const label=playing?'일시 정지':'자동 재생';
  auto.title=label;
  auto.setAttribute('aria-label',label);
  auto.setAttribute('aria-pressed',String(playing));
  auto.querySelector('path').setAttribute('d',playing?'M4 3h4v14H4zm8 0h4v14h-4z':'M5 2 18 10 5 18Z');
}
function stop(){
  if(!autoplay)return;
  clearTimeout(autoplay);
  clearTimeout(authTimer);
  authTimer=0;
  autoplay=0;
  playerIcon(false);
}
function scheduleNext(){
  autoplay=setTimeout(()=>{
    render(index+1);
    if(autoplay)scheduleNext();
  },index===1?authDuration:6100);
}
function choose(n,branch){
  stop();
  render(n,branch);
}
function next(){
  if(mode==='code') choose(4,'command');
  else choose(index===slides.length-1?0:index+1);
}
function init(){
  document.querySelector('.console').hidden=false;
  document.querySelector('.count').hidden=false;
  document.querySelector('.stepButtons').hidden=false;
  for(const button of systems)button.addEventListener('click',()=>{
    stop();
    setSystem(button.dataset.os);
    if(index===1)showCodeFrame(0);
  });
  byId('replayCode').addEventListener('click',()=>playCodeFrame(0));
  for(const button of codeSteps)button.addEventListener('click',()=>playCodeFrame(Number(button.dataset.frame)));
  byId('prev').addEventListener('click',()=>mode==='command'?choose(4,'code'):mode!=='normal'?choose(4):choose(index-1));
  byId('next').addEventListener('click',next);
  for(const [id,branch] of [['normal','normal'],['fallbackLink','link'],['fallbackBot','code']]){
    byId(id).addEventListener('click',()=>{choose(4,branch);spot.focus({preventScroll:true})});
  }
  seek.addEventListener('pointerdown',stop);
  seek.addEventListener('input',()=>choose(Number(seek.value)-1));
  auto.addEventListener('click',()=>{
    if(autoplay){stop();return}
    if(index===slides.length-1) render(0);
    if(mode!=='normal') render(index);
    playerIcon(true);
    scheduleNext();
    if(index===1)showCodeFrame(0);
  });
  document.addEventListener('visibilitychange',()=>{
    if(document.hidden){
      resumeDemo=index===1 && frame<4 && !!authTimer;
      stop();
      clearTimeout(authTimer);
    }else if(index===1 && resumeDemo){
      resumeDemo=false;
      showCodeFrame(frame);
    }
  });
  // Drag on the scene to scrub, or use the native range with arrow keys.
  let gesture=null, ignoreClick=false;
  stage.addEventListener('pointerdown',e=>{
    if(!e.isPrimary||e.button!==0)return;
    stop();
    gesture={id:e.pointerId,x:e.clientX,y:e.clientY,start:index};
    ignoreClick=false;
  });
  stage.addEventListener('pointermove',e=>{
    if(!gesture || gesture.id!==e.pointerId || !e.buttons)return;
    const dx=e.clientX-gesture.x;
    if(!ignoreClick){
      if(Math.abs(dx)<7 || Math.abs(dx)<Math.abs(e.clientY-gesture.y))return;
      stage.setPointerCapture(e.pointerId);
      ignoreClick=true;
      stage.classList.add('dragging');
    }
    const n=limit(gesture.start+Math.round(dx/(stage.clientWidth/7)));
    if(n!==index)render(n);
  });
  function end(e){
    if(gesture?.id!==e.pointerId)return;
    gesture=null;stage.classList.remove('dragging');
  }
  for(const name of ['pointerup','pointercancel'])window.addEventListener(name,end);
  spot.addEventListener('click',e=>{
    if(ignoreClick&&e.detail!==0)return;
    if(index===1)clickCode();
    else next();
  });
  addEventListener('hashchange',openSetup);
  addEventListener('resize',place);
  new ResizeObserver(place).observe(demo);
  document.fonts.ready.then(place);
  render(0);
  setSystem(os);
  openSetup();
}
const ui=byId('client').content.cloneNode(true);
ui.querySelector('link').addEventListener('load',place);
shadow.append(ui);
init();
