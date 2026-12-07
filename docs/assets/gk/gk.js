// Glass keyboard: build keys
const rows=[["ɛ","ɔ","ɖ","ƒ","ɣ","ŋ","ʋ"],["q","w","e","r","t","y","u","i","o","p"],["a","s","d","f","g","h","j","k","l"],["⇧","z","x","c","v","b","n","m","⌫"],["?123",",","Manhyia",".","✓"]];
const kb=document.getElementById('kb'),keys={};
rows.forEach((r,ri)=>{const row=document.createElement('div');row.className='row';r.forEach(k=>{const b=document.createElement('div');b.className='key';b.textContent=k;
 if(ri===0)b.classList.add('special');if(k==='Manhyia')b.classList.add('sp');if(k==='⇧'||k==='✓')b.classList.add('red');if(k==='⌫'||k==='?123')b.classList.add('w15');
 keys[k==='Manhyia'?' ':k]=b;row.appendChild(b);b.addEventListener('pointerdown',()=>{manual(k==='Manhyia'?' ':k)});});kb.appendChild(row)});
const out=document.getElementById('out'),chip=document.getElementById('chip');
let text='',paused=0;
const render=(html)=>{out.innerHTML=html};
const press=k=>{const b=keys[k];if(!b)return;b.classList.add('down');setTimeout(()=>b.classList.remove('down'),k==='ɛ'||k==='ɔ'?420:150)};
const wait=ms=>new Promise(r=>setTimeout(r,ms));
function manual(k){paused=Date.now();press(k);if(k==='⌫'){text=text.slice(0,-1)}else if(k.length===1){text+=k}render(esc(text))}
const esc=s=>s.replace(/[&<]/g,c=>({'&':'&amp;','<':'&lt;'}[c]));
addEventListener('keydown',e=>{if(e.metaKey||e.ctrlKey)return;let k=e.key.toLowerCase();if(k==='[')k='ɛ';if(k===']')k='ɔ';if(k==='backspace')k='⌫';if(keys[k]){manual(k)}});
async function loop(){
 const reduce=matchMedia('(prefers-reduced-motion: reduce)').matches;
 if(reduce){render('me pa wo <span class="fixed">kyɛw</span>, wo ho te sɛn?');return}
 while(true){
  while(Date.now()-paused<5000)await wait(400);
  text='';render('');chip.className='chip';
  for(const c of 'me pa wo kyew'){press(c);text+=c;render(esc(text));await wait(110+Math.random()*90)}
  await wait(350);chip.textContent='kyɛw';chip.classList.add('on');await wait(900);chip.classList.add('tap');press('ɛ');await wait(220);
  chip.className='chip';render('me pa wo <span class="fixed">kyɛw</span>');text='me pa wo kyɛw';await wait(700);
  for(const c of ', wo ho te sɛn?'){press(c==='?'?'.':c);text+=c;render('me pa wo <span class="fixed">kyɛw</span>'+esc(text.slice(13)));await wait(c==='ɛ'?380:100+Math.random()*80)}
  await wait(2600);
 }
}
loop();
// cursor tilt + glyph parallax
const hero=document.getElementById('hero'),rig=document.getElementById('rig'),gl=document.querySelector('.glyphs');
if(!matchMedia('(prefers-reduced-motion: reduce)').matches)hero.addEventListener('pointermove',e=>{const x=e.clientX/innerWidth-.5,y=e.clientY/innerHeight-.5;rig.style.setProperty('--tx',(x*10).toFixed(2)+'deg');rig.style.setProperty('--ty',(-y*8).toFixed(2)+'deg');gl.style.setProperty('--gx',(-x*40)+'px');gl.style.setProperty('--gy',(-y*30)+'px')});
// scrub sections
const scrub=[...document.querySelectorAll('[data-scrub]')];
const clamp=(v,a=0,b=1)=>Math.min(b,Math.max(a,v));
function onScroll(){
 const still=matchMedia('(prefers-reduced-motion: reduce)').matches;
 if(!still)for(const s of scrub){const r=s.getBoundingClientRect();const p=clamp(-r.top/(r.height-innerHeight));s.style.setProperty('--p',p.toFixed(3));
  s.style.setProperty('--r',clamp(p/0.45).toFixed(3));s.style.setProperty('--k',clamp((p-0.5)/0.2).toFixed(3))}
 // shelf tilt
 document.querySelectorAll('.shelf figure').forEach(f=>{const r=f.getBoundingClientRect();const c=(r.left+r.width/2)/innerWidth-.5;f.style.setProperty('--ry',(c*-14).toFixed(1)+'deg')});
}
addEventListener('scroll',onScroll,{passive:true});addEventListener('resize',onScroll);onScroll();
document.getElementById('shelf').addEventListener('scroll',onScroll,{passive:true});
// reveals
const rvEls=document.querySelectorAll('h2,.feat li,.shelf figure,.priv-grid li,.lede,.xl,.lang-list li');
rvEls.forEach(el=>el.classList.add('rv'));
if('IntersectionObserver' in window){
 const ro=new IntersectionObserver(es=>es.forEach(e=>{if(e.isIntersecting){e.target.classList.add('in');ro.unobserve(e.target)}}),{rootMargin:'0px 0px -6% 0px'});
 rvEls.forEach(el=>ro.observe(el));
}else rvEls.forEach(el=>el.classList.add('in'));
