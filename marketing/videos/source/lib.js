const W=1080,H=1920,cv=document.getElementById('c');let g=cv.getContext('2d');
const C={bg:'#0B0D10',app:'#0F1115',surf:'#1A1D23',elev:'#22262E',green:'#00C853',white:'#fff',sec:'#A0A7B5',ter:'#7C8494',amber:'#FFB300',red:'#FF5252',ink:'#07140C',paper:'#E6E9ED'};
const cl=(x,a=0,b=1)=>Math.min(b,Math.max(a,x)),lerp=(a,b,p)=>a+(b-a)*p,pr=(t,a,b)=>cl((t-a)/(b-a));
const E={oe:p=>p>=1?1:1-2**(-10*p),ie:p=>p<=0?0:2**(10*p-10),io:p=>p<.5?4*p*p*p:1-(-2*p+2)**3/2,oc:p=>1-(1-p)**3,ic:p=>p**3,ob:p=>1+2.4*(p-1)**3+1.4*(p-1)**2,oq:p=>1-(1-p)**5};
const rnd=s=>{let x=Math.sin(s*127.1+311.7)*43758.5453;return x-Math.floor(x)};
const eur=v=>Math.round(v).toString().replace(/\B(?=(\d{3})+$)/g,'\u00a0')+'\u00a0€';
function F(s,w=700,f='SG',ls=0){g.font=`${w} ${s}px ${f}`;g.letterSpacing=ls+'px'}
function T(s,x,y,o={}){F(o.s||48,o.w||700,o.f||'SG',o.ls??(o.f==='IN'?0:-(o.s||48)*.028));g.fillStyle=o.c||'#fff';g.textAlign=o.al||'left';g.textBaseline='alphabetic';if(o.a!=null){g.save();g.globalAlpha*=cl(o.a);g.fillText(s,x,y);g.restore()}else g.fillText(s,x,y)}
function tw(s,o){F(o.s,o.w||700,o.f||'SG',o.ls??(o.f==='IN'?0:-o.s*.028));return g.measureText(s).width}
function fit(s,max,size,o={}){const w=tw(s,{...o,s:size});return w>max?Math.floor(size*max/w):size}
function rr(x,y,w,h,r,fill,stroke,lw=2){g.beginPath();g.roundRect(x,y,w,h,Math.min(r,w/2,h/2));if(fill){g.fillStyle=fill;g.fill()}if(stroke){g.strokeStyle=stroke;g.lineWidth=lw;g.stroke()}}
// masked headline : lines slide up from behind an edge
function lines(arr,x,y,o,t,a,b=1e9){const lh=o.lh||o.s*1.04;let s=o.s;if(!o.nofit)for(const l of arr)s=Math.min(s,fit(l.t||l,o.max||936,o.s,o));
 arr.forEach((l,i)=>{const p=E.oe(pr(t,a+i*.09,a+i*.09+.6)),q=E.ic(pr(t,b,b+.22));if(p<=0||q>=1||t<a+i*.09)return;const yy=y+i*lh;g.save();g.beginPath();g.rect(0,yy-s*.98,W,s*1.27);g.clip();T(l.t||l,x,yy+(1-p)*s*1.25-q*s*1.3,{...o,s,c:l.c||o.c});g.restore()})}
function tr(x,y,s,r,fn){g.save();g.translate(x,y);if(r)g.rotate(r);g.scale(s,s);fn();g.restore()}
function al(a,fn){if(a<=0)return;g.save();g.globalAlpha*=cl(a);fn();g.restore()}
const mk=(w,h,fn)=>{const c=document.createElement('canvas');c.width=w;c.height=h;const o=g;g=c.getContext('2d');fn(g);g=o;return c};
const img=u=>new Promise(r=>{const i=new Image;i.onload=()=>r(i);i.src=u});
// --- original hatchback, side view, 1000x330, facing left
const P={body:new Path2D('M148 258 L92 256 C66 254 52 246 50 226 C47 204 50 186 60 172 C76 154 128 142 196 134 L300 122 C348 92 402 56 462 42 C520 30 640 26 724 32 C784 37 822 48 850 74 C872 95 890 118 902 134 C922 144 934 164 936 192 C938 222 936 240 924 250 C914 256 890 258 862 258'),
 sill:new Path2D('M306 262 L704 262'),glass:new Path2D('M332 126 C372 96 418 68 470 58 C540 49 640 47 716 52 C764 56 796 66 822 88 C834 100 842 112 848 122 C700 128 480 128 332 126 Z'),
 pillB:new Path2D('M572 51 L566 127'),pillC:new Path2D('M742 55 L772 125'),doors:new Path2D('M356 128 C346 160 346 220 360 258 M566 128 L562 258 M772 126 C776 158 752 180 730 206'),
 belt:new Path2D('M206 158 C420 146 700 146 904 156'),low:new Path2D('M322 226 C440 218 600 218 700 226'),
 head:new Path2D('M66 176 C92 160 140 150 178 148 C168 168 128 182 72 186 Z'),tail:new Path2D('M932 178 C908 180 880 172 862 160 C880 154 904 152 918 156 Z'),
 grille:new Path2D('M52 208 L110 206 M54 236 L120 238'),handle:new Path2D('M500 170 L540 169 M692 169 L732 168'),mirror:new Path2D('M356 126 C352 108 378 102 394 108 C398 118 392 126 378 128 Z'),
 archF:new Path2D('M148 258 A79 79 0 0 1 306 262'),archR:new Path2D('M704 262 A79 79 0 0 1 862 258')};
const WH=[[227,262],[783,262]];
function carLine(col,p=1,lw=4,rot=0){g.save();g.lineCap='round';g.lineJoin='round';g.strokeStyle=col;const d=(k,a,b,w=lw,al=1)=>{const q=E.io(pr(p,a,b));if(q<=0)return;g.save();g.globalAlpha*=al;g.lineWidth=w;g.setLineDash([2400*q,4000]);g.stroke(P[k]);g.restore()};
 d('body',0,.75);d('archF',.1,.5);d('archR',.3,.7);d('sill',.3,.7);d('glass',.25,.8,lw*.75);d('pillB',.5,.8,lw*.75);d('pillC',.5,.8,lw*.75);d('doors',.4,.95,lw*.5,.55);d('belt',.4,1,lw*.5,.55);d('low',.5,1,lw*.5,.4);d('head',.5,.9,lw*.75);d('tail',.5,.9,lw*.75);d('grille',.6,1,lw*.6,.7);d('handle',.7,1,lw*.75,.8);d('mirror',.6,1,lw*.75);
 for(const[x,y]of WH){const q=E.io(pr(p,.2,.8));if(q>0){g.lineWidth=lw;g.setLineDash([]);g.beginPath();g.arc(x,y,62,-1.57,-1.57+6.283*q);g.stroke();g.lineWidth=lw*.6;g.beginPath();g.arc(x,y,42,0,6.283*q);g.stroke();for(let i=0;i<5;i++){const a=rot+i*1.2566;g.beginPath();g.moveTo(x+Math.cos(a)*10,y+Math.sin(a)*10);g.lineTo(x+Math.cos(a)*lerp(10,41,q),y+Math.sin(a)*lerp(10,41,q));g.stroke()}}}g.restore()}
function carFill(body,glass,dark){g.fillStyle=body;const p=new Path2D(P.body);p.lineTo(148,258);g.fill(p);g.fillStyle=glass;g.fill(P.glass);g.strokeStyle=body;g.lineWidth=9;g.stroke(P.pillB);g.stroke(P.pillC);for(const[x,y]of WH){g.fillStyle=dark;g.beginPath();g.arc(x,y,66,0,7);g.fill();g.fillStyle='#C9CED6';g.beginPath();g.arc(x,y,40,0,7);g.fill();g.fillStyle=dark;g.beginPath();g.arc(x,y,12,0,7);g.fill()}g.fillStyle='#ffffffcc';g.fill(P.head);g.fillStyle='#d8433d';g.fill(P.tail);g.strokeStyle='#0003';g.lineWidth=3;g.stroke(P.doors)}
// icons
function bell(x,y,s,c){tr(x,y,s/24,0,()=>{g.fillStyle=c;g.fill(new Path2D('M0 10c1.1 0 2-.9 2-2h-4c0 1.1.89 2 2 2zm6-6V-1c0-3.07-1.64-5.64-4.5-6.32V-8c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C-4.37-6.64-6-4.08-6-1v5l-2 2v1h16v-1l-2-2z'))})}
function loupe(x,y,s,c){g.strokeStyle=c;g.lineWidth=s*.13;g.lineCap='round';g.beginPath();g.arc(x-s*.1,y-s*.1,s*.3,0,7);g.moveTo(x+s*.13,y+s*.13);g.lineTo(x+s*.4,y+s*.4);g.stroke()}
function tick(x,y,s,c,p){g.save();g.strokeStyle=c;g.lineWidth=s*.16;g.lineCap='round';g.lineJoin='round';g.setLineDash([s*1.6*p,s*3]);if(p>0){g.beginPath();g.moveTo(x-s*.36,y+s*.02);g.lineTo(x-s*.1,y+s*.28);g.lineTo(x+s*.4,y-s*.28);g.stroke()}g.restore()}
function chip(s,x,y,fg,bg,sz=36){const w=tw(s,{s:sz,w:500,f:'IN'})+sz*1.6;rr(x,y,w,sz*2,sz,bg);T(s,x+sz*.8,y+sz*1.36,{s:sz,w:500,f:'IN',c:fg});return w}
let grain;function finish(){g.save();g.globalAlpha=.035;const k=Math.floor(finish.n*7919)%400;g.drawImage(grain,-k,-(k*3%400));g.restore()}
const A={};
async function boot(lang){await Promise.all(['700 50px SG','500 50px SG','400 50px IN','600 50px IN'].map(f=>document.fonts.load(f,'Aé€')));A.logo=await img('../logo.png');A.card=await img(`../card-${lang}.png`);
 grain=mk(1500,2340,c=>{const d=c.createImageData(1500,2340);for(let i=0;i<d.data.length;i+=4){const v=Math.random()*255;d.data[i]=d.data[i+1]=d.data[i+2]=v;d.data[i+3]=255}c.putImageData(d,0,0)});}
function endCard(t,L,tag){ // t local
 g.fillStyle=C.bg;g.fillRect(0,0,W,H);
 al(E.oc(pr(t,.1,.9)),()=>{const gr=g.createRadialGradient(300,520,0,300,520,900);gr.addColorStop(0,'#0d3a22');gr.addColorStop(1,'#0B0D1000');g.fillStyle=gr;g.fillRect(0,0,W,H)});
 const p=E.oe(pr(t,0,.7)),lw=600,lh=lw*.526;al(pr(t,0,.15),()=>{tr(64+lw/2,430,lerp(1.25,1,p)+t*.006,0,()=>g.drawImage(A.logo,-lw/2,-lh/2,lw,lh))});
 lines(tag,72,830,{s:148,lh:150},t,.3);
 const q=E.oe(pr(t,.75,1.35));if(q>0){const us=fit('www.flipus.be',820,104);const w=tw('www.flipus.be',{s:us})+96;g.save();g.beginPath();g.rect(0,1090,72+w*q,220);g.clip();rr(72,1110,w,170,40,C.green);T('www.flipus.be',120,1110+122,{s:us,c:C.ink});g.restore()}
 lines(L.end,72,1390,{s:50,lh:70,w:500,f:'IN',c:'#fff'},t,1.1);
}
