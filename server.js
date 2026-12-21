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
  for (const el of pane.querySelectorAll('dt, dd, p')) {
    const leafs = document.createTreeWalker(el, NodeFilter.SHOW_TEXT);
    for(let part=leafs.nextNode(); part; part=leafs.nextNode()){
      const start = part.data.toLowerCase().indexOf(needle);
      if(start<0) continue;
      const hit = part.splitText(start);
      hit.splitText(needle.length);
      const tag=document.createElement('mark');
      hit.replaceWith(tag);
      tag.append(hit);
      const options=el.closest('details');
      if(options) options.open=true;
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
  cover.addEventListener('click', async () => {
    if (!movie.hasAttribute('src')) movie.src = movie.dataset.file;
    showControls();
    movie.focus({preventScroll:true});
    try {
      await movie.play();
    } catch (reason) {
      if (movie.isConnected && reason.name !== 'AbortError') error.hidden = false;
    }
  });
  movie.addEventListener('error', () => {
    if (movie.hasAttribute('src')) error.hidden = false;
  });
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
    showOther(items.find(x=>keyOf(x)===link.hash.slice(1)));
  }
});
reader.addEventListener('cancel',e=>{ e.preventDefault();hideReader(); });
closeBtn.addEventListener('click',hideReader);
q.addEventListener('input',filter);
empty.querySelector('button').addEventListener('click',()=>{q.value='';filter();q.focus()});
addEventListener('hashchange',route);
route();
