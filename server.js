'use strict';
const groupLinks = [...document.querySelectorAll('[data-group]')];
const items = [...document.querySelectorAll('article')];
const q = document.getElementById('q');
const reader = document.getElementById('reader');
const results = document.getElementById('results');
const pane = reader.querySelector('.focusPane');
const closeBtn = reader.querySelector('.close');
const empty = document.querySelector('.empty');
const norm = s => s.normalize('NFKC').toLowerCase().replace(/[\s·.,!?‘’'“”]/g,'');
const keyOf = item => item.dataset.key;
const groupOf = item => item.closest('section').id;
// Counts describe the entire category, even while global search filters the cards.
for(const link of groupLinks){
  const count=document.createElement('span');
  count.className='categoryCount';
  count.textContent=String(items.filter(item=>groupOf(item)===link.dataset.group).length);
  count.setAttribute('aria-hidden','true');
  const description=document.createElement('span');
  description.className='sr';
  description.id='size-'+link.dataset.group;
  description.textContent='글 '+count.textContent+'개';
  link.setAttribute('aria-describedby',description.id);
  link.querySelector('span').append(count);
  link.after(description);
}
const fulltext = items.map(el=>norm(el.textContent + ' '+el.dataset.tags+' '+el.querySelector('template').content.textContent));
let group = 'festival';
let shown = [];
let selected;

let focusTarget;
function filter() {
  const value = norm(q.value);
  shown = items.filter((item,i)=>{
    item.hidden = value ? !fulltext[i].includes(value) : groupOf(item) !== group;
    return !item.hidden;
  });
  groupLinks.forEach(a=>{
    if (!value && a.dataset.group === group) a.setAttribute('aria-current','true');
    else a.removeAttribute('aria-current');
  });
  results.hidden = !value;
  results.textContent = value ? '전체 검색 결과 '+shown.length+'개' : '';
  empty.hidden = shown.length !== 0;
}
function move(to) {
  if (to === location.hash) route();
  else location.hash = to.slice(1);
}
function markMatch() {
  const needle = q.value.trim().toLowerCase();
  if (!needle) return;
  for (const el of pane.querySelectorAll('dt, dd, p, .firstRound h3, .firstRound li > div > strong')) {
    if (el.closest('.chipHelp')) continue;
    const leafs = document.createTreeWalker(el, NodeFilter.SHOW_TEXT);
    for(let part=leafs.nextNode(); part; part=leafs.nextNode()){
      const start = part.data.toLowerCase().indexOf(needle);
      if(start<0) continue;
      const hit = part.splitText(start);
      hit.splitText(needle.length);
      const tag=document.createElement('mark');
      hit.replaceWith(tag);
      tag.append(hit);
      for(let node=tag.closest('details'); node; node=node.parentElement.closest('details'))node.open=true;
      if (tag.getBoundingClientRect().bottom > reader.getBoundingClientRect().bottom-50) {
        reader.scrollTop=tag.getBoundingClientRect().top-reader.getBoundingClientRect().top-115;
      }
      return;
    }
  }
}
// One jump list keeps the full illustrated menu available without long scrolling.
function addMenuIndex(){
  const menu = pane.querySelector('.illustrated.jjan-menu');
  if(!menu)return;
  const sections=[...menu.querySelectorAll('.tray'),...pane.querySelectorAll('.options')];
  const jump=document.createElement('select');
  jump.className='jump';
  jump.setAttribute('aria-label','음료와 잔 바로 찾기');
  jump.add(new Option('음료와 잔 바로 찾기',''));
  sections.forEach((section,n)=>{
    const label=section.querySelector('dt,summary').textContent;
    jump.add(new Option(label,String(n)));
  });
  jump.addEventListener('change',()=>{
    const section=sections[jump.value];
    if(!section)return;
    if(section.matches('details'))section.open=true;
    const title=section.querySelector('dt,summary');
    title.tabIndex=-1;
    title.focus({preventScroll:true});
    if(title.tagName==='SUMMARY') title.removeAttribute('tabindex');
    reader.scrollTop+=section.getBoundingClientRect().top-reader.getBoundingClientRect().top-55;
    jump.value='';
  });
  menu.before(jump);
}
// A <template> holds each poster. Defer the movie request until a deliberate play.
function releaseMovie() {
  const movie = pane.querySelector('video');
  if (!movie || !movie.hasAttribute('src')) return;
  movie.pause();
  movie.removeAttribute('src');
  movie.load();
}
function prepareMovie() {
  const movie = pane.querySelector('video');
  if (!movie) return;
  const cover = movie.nextElementSibling;
  const error = cover.nextElementSibling;
  const showControls = () => {
    movie.controls = true;
    cover.hidden = true;
    error.hidden = true;
  };
  async function playFrom(seconds) {
    if (!movie.hasAttribute('src')) movie.src = movie.dataset.file;
    showControls();
    movie.currentTime = seconds;
    movie.focus({preventScroll:true});
    try {
      await movie.play();
    } catch (reason) {
      if (movie.isConnected && reason.name !== 'AbortError') error.hidden = false;
    }
  }
  cover.addEventListener('click', () => playFrom(0));
  const chapters = [...pane.querySelectorAll('.ruleChapters button')];
  chapters.forEach(button => button.addEventListener('click', () => playFrom(Number(button.dataset.seek))));
  if (chapters.length) {
    movie.addEventListener('timeupdate', () => {
      const t = movie.currentTime;
      chapters.forEach((button, i) => {
        const next = chapters[i+1];
        if (!movie.ended && t >= Number(button.dataset.seek) && (!next || t < Number(next.dataset.seek))) {
          button.setAttribute('aria-current','true');
        } else button.removeAttribute('aria-current');
      });
    });
  }
  movie.addEventListener('error', () => {
    if (movie.hasAttribute('src')) error.hidden = false;
  });
}

// In-page directions never change the article hash or request a movie.
function prepareCasinoGuide() {
  const first=pane.querySelector('.firstRound');
  reader.onscroll=null;
  if (!first) return;
  const rules=pane.querySelector('.ruleStart');
  const topics=[...pane.querySelectorAll('.illustrated > .entry, .illustrated details')];
  const clip=pane.querySelector('.rulesClip');
  const practice=pane.querySelector('.chPractice, roulette-guide, winter-exercise') || pane.querySelector('.farkleTrial')?.closest('.entry');
  if (clip) {
    const help=document.querySelector('#chipHelp').content.cloneNode(true);
    if (['poker','holdem','slots','lottery','pinball','seotda'].includes(first.dataset.game)) {
      help.querySelectorAll('.changeHelp').forEach(line=>line.remove());
      const command=help.querySelector('code');
      help.querySelector('p').replaceChildren('가방에 칩이 있으면 필요한 만큼 자동으로 가져가요. 처음에는 채팅창에 ',command,'을 입력해 무료 2,000칩을 한 번 받을 수 있어요.');
    }
    first.querySelector('h3').after(help);
  }
  const bar=document.createElement('div');
  bar.className='roundNav';
  bar.setAttribute('role','group');
  bar.setAttribute('aria-label','안내에서 바로 가기');
  (clip || first).before(bar);
  function jump(section, focus=section) {
    if (focus===section) focus.tabIndex=-1;
    focus.focus({preventScroll:true});
    reader.scrollTop+=section.getBoundingClientRect().top-reader.getBoundingClientRect().top-bar.offsetHeight-9;
  }
  const links=[];
  function button(label, section, focus=section) {
    if (!section) return;
    const btn=document.createElement('button');
    btn.type='button';
    btn.textContent=label;
    if (section===clip) {
      btn.prepend(clip.querySelector('.clipCover svg').cloneNode(true));
      btn.setAttribute('aria-label','규칙 영상으로 이동');
    }
    btn.addEventListener('click',()=>{
      if (clip && section!==clip) clip.querySelector('video').pause();
      jump(section,focus.hidden ? section.querySelector('video') : focus);
    });
    bar.append(btn);
    links.push({btn,section});
  }
  button('규칙 영상',clip,clip?.querySelector('.clipCover'));
  button(clip?'한 판 예시':'칩 받기',first);
  button(clip?'상세 규칙':'칩 사용법',rules);
  button('연습',practice);
  const select=document.createElement('select');
  select.setAttribute('aria-label','궁금한 내용 바로 찾기');
  select.add(new Option('궁금한 내용 바로 찾기',''));
  topics.forEach((topic,n)=>{
    const extra=topic.matches('details');
    const label=topic.querySelector(extra?'summary':'dt').textContent.trim();
    select.add(new Option((extra?'　↳ ':'')+label,String(n)));
  });
  select.addEventListener('change',()=>{
    const topic=topics[select.value];
    if (!topic) return;
    if (topic.matches('details')) {
      topic.open=true;
      jump(topic,topic.querySelector('summary'));
    } else jump(topic);
    select.value='';
  });
  rules.append(select);
  let last;
  function track() {
    const baseline=reader.getBoundingClientRect().top+bar.offsetHeight+24;
    let active=links[0];
    for(const item of links) {
      if (item.section.getBoundingClientRect().top<=baseline) active=item;
    }
    // Farkle's practice is embedded inside its rules. Other exercises end the article.
    if (practice?.matches('.entry')) {
      if (active.section===practice && practice.getBoundingClientRect().bottom<baseline)
        active=links.find(link=>link.section===rules);
    } else if (practice && reader.scrollHeight-reader.clientHeight-reader.scrollTop<3) {
      active=links.find(link=>link.section===practice);
    }
    if (active===last) return;
    last?.btn.removeAttribute('aria-current');
    last=active;
    active.btn.setAttribute('aria-current','location');
  }
  reader.onscroll=track;
  track();
}


function renderArticle(item) {
  releaseMovie();
  selected = item;
  const idx = shown.indexOf(item);
  const template = item.querySelector('template');
  pane.replaceChildren(template.content.cloneNode(true));
  reader.querySelector('.pager span').textContent = (idx+1)+' / '+shown.length;
  reader.querySelector('#prev').disabled = idx===0;
  reader.querySelector('#next').disabled = idx===shown.length-1;
  if (!reader.open) reader.showModal();
  reader.scrollTop = 0;
  closeBtn.focus({preventScroll:true});
  prepareMovie();
  prepareCasinoGuide();
  addMenuIndex();
  markMatch();
}
function route() {
  const hash = location.hash.slice(1);
  const item = items.find(x=>keyOf(x) === hash);
  if (item) {
    if (!shown.includes(item)) {
      q.value = '';
      group = groupOf(item);
      filter();
    }
    renderArticle(item);
    return;
  }
  if (reader.open) { releaseMovie(); reader.close(); }
  if (groupLinks.some(a=>a.dataset.group === hash)) group = hash;
  else group = 'festival';
  q.value = '';
  filter();
}
function hideReader() {
  releaseMovie();
  history.replaceState(null,'','#'+group);
  reader.close();
  const target=focusTarget && !focusTarget.parentElement.hidden ? focusTarget : selected?.querySelector('a');
  if(target) target.focus({preventScroll:true});
  focusTarget = null;
}
items.forEach(item=>item.querySelector('a').addEventListener('click',e=>{
  if(e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
  e.preventDefault();
  focusTarget = e.currentTarget;
  move(e.currentTarget.getAttribute('href'));
}));
function switchGroup(which) {
  q.value = '';
  group=which;
  move('#'+which);
  filter();
  const title=document.getElementById('categoryTitle');
  if(title.getBoundingClientRect().top < document.querySelector('.top').offsetHeight)
    title.scrollIntoView({block:'start'});
}
groupLinks.forEach(a=>a.addEventListener('click',e=>{
  if(e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
  e.preventDefault();
  switchGroup(a.dataset.group);
}));
function showOther(item) {
  if(!item)return;
  history.replaceState(null,'','#'+keyOf(item));
  route();
}
reader.querySelector('#next').addEventListener('click',()=>showOther(shown[shown.indexOf(selected)+1]));
reader.querySelector('#prev').addEventListener('click',()=>showOther(shown[shown.indexOf(selected)-1]));
reader.addEventListener('click',e=>{
  if(e.target===reader){
    const b=reader.getBoundingClientRect();
    if(e.clientX<b.left||e.clientX>b.right||e.clientY<b.top||e.clientY>b.bottom)hideReader();
  }
  const link=e.target.closest('a[href^="#"]');
  if(link) {
    e.preventDefault();
    if (link.closest('.chipHelp')) move(link.hash);
    else showOther(items.find(x=>keyOf(x)===link.hash.slice(1)));
  }
});
reader.addEventListener('cancel',e=>{ e.preventDefault();hideReader(); });
closeBtn.addEventListener('click',hideReader);
q.addEventListener('input',filter);
empty.querySelector('button').addEventListener('click',()=>{q.value='';filter();q.focus()});
addEventListener('hashchange',route);
route();


// A fixed example lets players compare two decisions from exactly the same roll.
document.getElementById('reader').addEventListener('click', event => {
  const pick = event.target.closest('.farkleTrial [data-farkle]');
  if (!pick) return;
  const trial = pick.closest('.farkleTrial');
  const choice = pick.dataset.farkle;
  const reset = choice === 'reset';
  const busted = choice === 'roll';
  const actions = trial.querySelectorAll('[data-farkle]');
  trial.dataset.result = choice;
  trial.querySelector('.farkleLast').textContent = busted ? '다시 2' : '남은 눈';
  const answer = trial.querySelector('.farkleAnswer');
  answer.querySelector('strong').textContent = reset ? '예시 · 직접 골라 보세요.'
    : busted ? '파클! 600점 + 0점 = 600점' : '450점 확정! 600점 + 450점 = 1,050점';
  answer.querySelector('span').textContent = reset ? '남은 하나를 굴리면 1이나 5가 나와야 점수를 더할 수 있어요.'
    : busted ? '예시에서는 2가 또 나왔어요. 이번 450점은 잃지만 전에 받은 600점은 그대로예요.'
    : '450점을 내 점수에 더하고 차례를 넘겨요. 다음에 파클이 나와도 이 점수는 남아요.';
  for (const action of actions) action.hidden = (action.dataset.farkle === 'reset') === reset;
  trial.querySelector('button:not([hidden])').focus({preventScroll:true});
});
