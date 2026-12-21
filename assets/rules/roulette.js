// Read-only guide. Coordinates are in the mod's 134 × 64 felt layout.
(() => {
  const red = new Set([1,3,5,7,9,12,14,16,18,19,21,23,25,27,30,32,34,36]);
  const range = (start, count, step=1) => Array.from({length:count}, (_,i)=>start+i*step);
  const conditions = [
    ['1~18',n=>n<=18,'1부터 18까지의 번호'],
    ['EVEN · 짝수',n=>n%2===0,'2, 4, 6으로 시작해 36까지 이어지는 짝수'],
    ['빨강',n=>red.has(n),'빨간색으로 칠해진 번호'],
    ['검정',n=>!red.has(n),'검은색으로 칠해진 번호'],
    ['ODD · 홀수',n=>n%2===1,'1, 3, 5로 시작해 35까지 이어지는 홀수'],
    ['19~36',n=>n>=19,'19부터 36까지의 번호']
  ];
  const cell = n=>n===0 ? [0,0,12,39] : [12+9*Math.floor((n-1)/3),26-13*((n-1)%3),9,13];
  const spots = [{title:'7번 + 홀수 + 빨강',hint:'7번은 빨간색이면서 홀수예요. 세 곳에 따로 걸면 7이 나올 때 모두 맞아요.',numbers:[7],boxes:[[84,51,18,13],[48,51,18,13]]}];
  const at = new Map();
  function add(x,y,numbers,name,hint,box){
    const title = name+' · 원금 포함 '+(36/numbers.length)+'배';
    const spot = {x,y,numbers,title,hint,boxes:box?[box]:[],id:spots.length};
    spots.push(spot);
    at.set(x+','+y,spot);
  }
  for (let n=0;n<=36;n++){
    const [x,y,w,h]=cell(n);
    add(x+w/2,y+h/2,[n],n+'번 단독',n===0?'0은 초록색이에요. 짝수나 색깔 같은 바깥 칸은 모두 빗나가요.':'숫자 한가운데를 겨냥해요. '+n+'번에 멈춰야 맞아요.');
  }
  function split(x,y,a,b){
    add(x,y,[a,b],'스플릿 · '+a+'·'+b,'두 칸 사이의 선이에요. 두 번호 중 하나만 나오면 맞아요.');
  }
  for(let i=0;i<12;i++){
    const x=12+i*9, a=1+3*i;
    for(let j=0;j<3;j++){
      const y=26-13*j, n=a+j;
      split(x,y+6.5,i?n-3:0,n);
      if(j===2)continue;
      split(x+4.5,y,n,n+1);
      if(i===0){
        add(x,y,[0,n,n+1],'트리오 · 0·'+n+'·'+(n+1),'0 옆 세 칸이 만나는 점이에요. 세 번호 중 하나만 나오면 맞아요.');
      }else{
        const four=[n-3,n-2,n,n+1];
        add(x,y,four,'코너 · '+four.join('·'),'네 칸이 만나는 점이에요. 네 번호 중 하나만 나오면 맞아요.');
      }
    }
    add(x+4.5,39,range(a,3),'스트리트 · '+a+'~'+(a+2),'숫자판 아래쪽 선을 겨냥하면 세로 한 줄의 숫자 3개가 묶여요.');
    if(i===0)add(x,39,range(0,4),'퍼스트 포 · 0~3','0과 1의 경계 맨 아래예요. 0과 첫 세로줄의 세 숫자를 함께 골라요.');
    else add(x,39,range(a-3,6),'식스 라인 · '+(a-3)+'~'+(a+2),'아래쪽 선과 세로선이 만나는 점이에요. 양옆 두 줄의 숫자 6개 중 하나만 나오면 맞아요.');
  }
  for(let i=0;i<3;i++){
    const first=1+i*12, row=range(1+i,12,3);
    add(30+i*36,45,range(first,12),(i+1)+'번째 다즌','번호순으로 '+first+'부터 '+(first+11)+'까지 12개 중 하나가 나오면 맞아요.',[12+i*36,39,36,12]);
    add(127,32.5-i*13,row,(i+1)+'번째 줄 · 2:1',row.slice(0,3).join('·')+'부터 '+row[11]+'까지 가로 한 줄의 12개예요. 순이익이 2배라 원금까지 3배를 받아요.',[120,26-i*13,14,13]);
  }
  conditions.forEach(([name,match,what],i)=>{
    add(21+i*18,57.5,range(1,36).filter(match),name,what+'에 걸어요. 0은 포함되지 않아요.',[12+i*18,51,18,13]);
  });

  // Snap to the same lines and intersections as RouletteRules.spotAt.
  function hit(u,v){
    if (u<0 || u>134 || v<0 || v>64) return;
    if(v>=41){
      if(u<12 || u>=120)return;
      return at.get(v<51 ? (30+36*Math.floor((u-12)/36))+',45' : (21+18*Math.floor((u-12)/18))+',57.5');
    }
    if (u>=120) return v<39 ? at.get('127,'+(6.5+13*Math.floor(v/13))) : null;
    if (u<10) return v<39 ? at.get('6,19.5') : null;
    const col=12+9*Math.round((u-12)/9), row=13*Math.round(v/13);
    const x=col<120 && (u<12 || Math.abs(u-col)<2) ? col : 16.5+9*Math.floor((u-12)/9);
    const y=row>0 && Math.abs(v-row)<2 ? row : 6.5+13*Math.floor(v/13);
    return at.get(x+','+y);
  }
  function path([x,y,w,h]){
    if(x===0)return 'M12 0H8L2 6V33L8 39H12Z';
    return 'M'+x+' '+y+'h'+w+'v'+h+'h-'+w+'Z';
  }
  class RouletteGuide extends HTMLElement {
    connectedCallback(){
      if(this.initialized)return;
      this.initialized=true;
      const board=this.querySelector('.rgBoard');
      const buttons=[...this.querySelectorAll('button[data-rg]')];
      board.setAttribute('aria-valuemax',spots.length-1);
      let current;
      const show=spot=>{
        if(!spot||current===spot)return;
        current=spot;
        const lines=spot.numbers.map(cell).concat(spot.boxes).map(path).join('');
        this.querySelector('.rgShade').setAttribute('d','M-1 -1H135V65H-1Z'+lines);
        this.querySelector('.rgEdges').setAttribute('d',lines);
        const aim=this.querySelector('.rgAim');
        aim.style.display=spot.id && !spot.boxes.length?'':'none';
        if(spot.id){
          aim.setAttribute('cx',spot.x);
          aim.setAttribute('cy',spot.y);
        }
        this.querySelector('.rgReadout strong').textContent=spot.title;
        this.querySelector('.rgReadout span').textContent=spot.hint;
        board.setAttribute('aria-valuenow',spot.id||0);
        board.setAttribute('aria-valuetext',spot.title);
        const tag=spot.id ? spot.x+','+spot.y : 'overlap';
        for(const b of buttons)b.setAttribute('aria-pressed',String(b.dataset.rg===tag));
      };
      const choose=e=>{
        const pt=new DOMPoint(e.clientX,e.clientY).matrixTransform(board.getScreenCTM().inverse());
        show(hit(pt.x,pt.y));
      };
      board.addEventListener('pointermove',e=>{if(e.pointerType==='mouse')choose(e)});
      board.addEventListener('click',choose);
      board.addEventListener('keydown',e=>{
        const i=current.id||0;
        const index={ArrowLeft:i-1,ArrowDown:i-1,ArrowRight:i+1,ArrowUp:i+1,Home:0,End:spots.length-1}[e.key];
        if(index===undefined)return;
        e.preventDefault();
        show(spots[index]);
      });
      for(const b of buttons)b.addEventListener('click',()=>show(at.get(b.dataset.rg)||spots[0]));
      show(spots[0]);
    }
  }
  customElements.define('roulette-guide',RouletteGuide);
})();
