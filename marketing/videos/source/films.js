const TX={fr:{
 v1a:['sites à ouvrir','pour une seule Golf.'],v1b:['Et demain,','tu recommences.'],v1c:['Avec Flipus,',{t:'une recherche.',c:C.green}],find:'Trouver',cs:['Belgique','Pays-Bas','Luxembourg','France','Allemagne','Espagne'],
 v1d:['Les annonces','de 6 pays.'],deal:'Très bon plan',ex:'Exemple',today:"En ligne aujourd'hui",al:"M'alerter",v1e:['Déjà vendue ?','Mets une alerte.'],v1f:['Nouvelle annonce ?','Ton tél te prévient.'],nt:'Nouvelle annonce — Golf 7',nb:'Volkswagen Golf 7 1.6 TDI • 9450 €',now:'maintenant',day:'lundi',tag1:['Cherche','une fois.'],
 v2car:'Golf 7 · 2017 · 128 000 km',v2q:[['Bonne affaire ?'],['Ton instinct dit oui.'],['Ta calculette, pas sûr.']],st:['À proposer','Prix max','Revente estimée'],ss:['Ton offre de départ.','Plus cher ? Laisse-la.','D’après 14 annonces similaires.'],v2m:['Voilà ta marge.'],fee:'frais estimés',mar:'de marge estimée',fine:['Exemple. Calcul sur des prix affichés,','pas un bénéfice garanti.'],v2c:['Flipus calcule.',{t:'Toi, tu négocies.',c:C.green}],tag2:['Connais','ta marge.'],
 sel:'Vendeur',m:['Oui, toujours dispo.','J’ai 4 autres acheteurs.',['Envoie 500 € d’acompte','et je te la garde.']],v3a:['Un acompte','avant la visite ?'],v3b:['Mauvais signe.'],v3h:'Avant de payer, vérifie :',ck:['La voiture, en vrai','Le numéro de châssis','Le Car-Pass','La carte grise','L’identité du vendeur'],v3s:['9 contrôles à cocher.',{t:'Un score sur 100.',c:C.green}],risk:'Risque faible',fine3:['Exemple. Le score aide à rester vigilant,','il ne garantit rien.'],tag3:['Vérifie','avant de payer.'],
 end:['Gratuit sur Android','14 jours de Pro offerts, sans carte'],fuel:['Diesel','Essence'],man:'Manuelle'},
nl:{
 v1a:['sites openen','voor één Golf.'],v1b:['En morgen','begin je opnieuw.'],v1c:['Met Flipus:',{t:'één zoekopdracht.',c:C.green}],find:'Zoeken',cs:['België','Nederland','Luxemburg','Frankrijk','Duitsland','Spanje'],
 v1d:['Advertenties','uit 6 landen.'],deal:'Topdeal',ex:'Voorbeeld',today:'Vandaag online gezet',al:'Waarschuw mij',v1e:['Al verkocht?','Zet een melding aan.'],v1f:['Nieuwe advertentie?','Je krijgt een seintje.'],nt:'Nieuwe advertentie — Golf 7',nb:'Volkswagen Golf 7 1.6 TDI • 9450 €',now:'nu',day:'maandag',tag1:['Zoek','één keer.'],
 v2car:'Golf 7 · 2017 · 128 000 km',v2q:[['Goede deal?'],['Je gevoel zegt ja.'],['Je rekenmachine twijfelt.']],st:['Voorstel','Max. prijs','Geschatte verkoopprijs'],ss:['Je eerste bod.','Duurder? Laat hem staan.','Op basis van 14 vergelijkbare advertenties.'],v2m:['Dit is je marge.'],fee:'geschatte kosten',mar:'geschatte marge',fine:['Voorbeeld. Berekend op vraagprijzen,','geen gegarandeerde winst.'],v2c:['Flipus rekent.',{t:'Jij onderhandelt.',c:C.green}],tag2:['Ken','je marge.'],
 sel:'Verkoper',m:['Ja, nog beschikbaar.','Er zijn nog 4 kopers.',['Stuur 500 € voorschot','en ik hou hem vrij.']],v3a:['Een voorschot','vóór je hem ziet?'],v3b:['Slecht teken.'],v3h:'Controleer voor je betaalt:',ck:['De auto, in het echt','Het chassisnummer','De Car-Pass','Het kentekenbewijs','Wie de verkoper is'],v3s:['9 controles.',{t:'Een score op 100.',c:C.green}],risk:'Laag risico',fine3:['Voorbeeld. De score houdt je waakzaam,','maar garandeert niets.'],tag3:['Controleer','voor je betaalt.'],
 end:['Gratis op Android','14 dagen Pro cadeau, zonder kaart'],fuel:['Diesel','Benzine'],man:'Handgeschakeld'}};
let L,S={};
const CARS=[['Renault Clio 0.9 TCe',7250,'2018','91 500 km',1,'Liège'],['Peugeot 208 1.2',8900,'2019','74 000 km',1,'Gent'],['Ford Focus 1.5',8200,'2017','132 000 km',0,'Lille'],['Opel Astra 1.4',7900,'2018','98 000 km',1,'Köln'],['Skoda Octavia 2.0 TDI',11800,'2018','146 000 km',0,'Antwerpen'],['Seat Leon 1.4 TSI',9900,'2017','110 000 km',1,'Madrid'],['Toyota Yaris 1.0',8100,'2018','69 000 km',1,'Utrecht'],['Volkswagen Golf 7 1.6 TDI',9450,'2017','128 000 km',0,'Namur'],['Renault Mégane 1.5 dCi',8650,'2017','121 000 km',0,'Luxembourg']];
const PAL=[['#C6D3E2','#5B7FA8'],['#E4D3C4','#A8674A'],['#CFDCCF','#567A5E'],['#DAD5E4','#6F6591'],['#E6DDBF','#A98A35'],['#D3D8DC','#59636E']];
function listing(c,hot){ // app card 936x470
 return mk(960,500,()=>{rr(12,12,936,470,44,C.surf,hot?C.green:'#ffffff1c',hot?5:3);T(eur(c[1]),60,122,{s:84,w:500});T(c[0],60,190,{s:44,w:400,f:'IN'});let x=60;x+=chip(c[3],x,226,'#8AB4F8','#2A3040')+16;x+=chip(c[2],x,226,'#FFB300','#3a2f1a')+16;chip(L.fuel[c[4]],x,226,'#FFD54F','#3b3524');T(c[5],60,422,{s:38,w:400,f:'IN',c:C.sec});chip(L.ex,960-60-tw(L.ex,{s:32,w:500,f:'IN'})-52,64,'#fff','#0F1115',32)})}
function prep(){
 S.win=[...Array(23)].map((_,i)=>mk(640,600,()=>{g.save();g.shadowColor='#1a2a3a55';g.shadowBlur=40;g.shadowOffsetY=16;rr(40,30,560,520,22,'#fff');g.restore();
  g.save();rr(40,30,560,520,22);g.clip();g.fillStyle='#D5DAE0';g.fillRect(40,30,560,62);rr(60,44,220,60,16,'#fff');T('Site '+(i+1),84,80,{s:27,w:600,f:'IN',c:'#2b323b'});g.strokeStyle='#8a94a0';g.lineWidth=4;g.beginPath();g.moveTo(564,54);g.lineTo(580,70);g.moveTo(580,54);g.lineTo(564,70);g.stroke();
  const p=PAL[(i*5+2)%6];g.fillStyle=p[0];g.fillRect(64,112,512,250);g.fillStyle='#0000001a';g.fillRect(64,318,512,44);g.save();g.translate(98,196);g.scale(.45,.45);if(i%3==1){g.translate(990,0);g.scale(-1,1)}carFill(p[1],'#20303c','#1b1f24');g.restore();
  T('Golf 7',64,418,{s:42,c:'#1c2229'});T(eur(8900+Math.round(rnd(i+3)*36)*100),576,418,{s:42,c:'#1c2229',al:'right'});g.fillStyle='#CBD1D8';for(const[y,w]of[[444,430],[476,340]]){g.beginPath();g.roundRect(64,y,w,14,7);g.fill()}
  g.restore()}));
 S.cards=CARS.map((c,i)=>listing(c,i==7));}
function searchBar(y,w,typed,press,t){const x=540-w/2;rr(x,y,w,150,40,C.surf,'#ffffff2e',3);if(w<500)return;const bw=tw(L.find,{s:48,w:600,f:'IN'})+72;loupe(x+66,y+75,58,C.sec);const s='Golf 7'.slice(0,typed);T(s,x+126,y+93,{s:54,w:400,f:'IN'});if(t%.8<.45)rr(x+132+tw(s,{s:54,w:400,f:'IN'}),y+48,4,56,2,C.green);tr(x+w-bw/2-14,y+75,1-.07*press,0,()=>{rr(-bw/2,-61,bw,122,32,press>.05?'#5BFFA0':C.green);T(L.find,0,17,{s:48,w:600,f:'IN',c:C.ink,al:'center'})})}
const V={};
V.v1={dur:20,blur:[[5.35,6.15],[8.75,9.9],[11.6,12]],cues:()=>{const c=[];for(let i=1;i<23;i++)c.push([S.wt?S.wt[i]:wt(i),'pop',i/22]);c.push([5.3,'suck'],[6,'boom'],...[...'Golf 7'].map((_,i)=>[6.75+i*.085,'key']),[7.5,'tap'],...[...Array(23)].map((_,i)=>[7.6+i*.045,'blip',i]),[8.8,'whoosh'],[10.5,'ding'],[11.7,'whoosh'],[12.5,'tap'],[12.75,'whoosh'],[13.5,'notif'],[16,'boom'],[16.75,'swish']);return c.map(c=>c)},
 draw(t){if(t>=16)return endCard(t-16,L,L.tag1);
 if(t<6.3){g.fillStyle=C.paper;g.fillRect(0,0,W,H);
  let n=0;for(let i=0;i<23;i++)if(t>=wt(i))n++;
  if(t<4.05){const last=wt(n-1),k=1+.07*(1-E.oc(pr(t,last,last+.16)));tr(60,520,k,0,()=>T(''+n,0,0,{s:400,c:'#12161b',ls:-18}));lines(L.v1a,72,640,{s:92,lh:94,c:'#12161b',max:930},t,-1)}
  else lines(L.v1b,72,480,{s:150,lh:152,c:'#12161b'},t,4.05,5.25);
  const im=E.ie(pr(t,5.35,6));
  for(let i=0;i<n;i++){const a=wt(i),p=E.ob(pr(t,a,a+.26)),bx=lerp(230,850,rnd(i*3+1)),by=lerp(1085,1700,rnd(i*7+2)),r=(rnd(i*11)-.5)*.24,sh=t>4.05?Math.sin(t*46+i*2)*pr(t,4.6,5.35)*5:0;if(t<a)continue;const f=1.05*lerp(.55,1,p)*lerp(1,.04,im);al(pr(t,a-.01,a+.05),()=>tr(lerp(bx+sh,540,im),lerp(by-t*4,975,im),f,r*(1-im)+im*2*(rnd(i)-.5),()=>g.drawImage(S.win[i],-320,-300)))}
  const cp=E.io(pr(t,5.8,6.25));if(cp>0){g.fillStyle=C.bg;g.beginPath();g.arc(540,975,cp*1500,0,7);g.fill()}if(t<5.85)return}
 else{g.fillStyle=C.bg;g.fillRect(0,0,W,H)}
 const lift=E.io(pr(t,8.75,9.5))*1700;
 if(t<9.5&&t>=6){g.save();g.translate(0,-lift);lines(L.v1c,72,460,{s:138,lh:142},t,6.1);
  searchBar(900,936*E.oe(pr(t,6,6.55)),Math.floor(cl((t-6.75)/.085+1,0,6)),Math.max(0,1-Math.abs(t-7.53)/.14),t);
  const lit=(t-7.6)/.045;for(let i=0;i<23;i++){const c=i%12,r=i/12|0,on=E.oc(cl((lit-i)/4)),x=72+c*79,y=1130+r*79;al(E.oc(pr(t,6.4+i*.012,6.8+i*.012)),()=>{rr(x,y,67,67,18,C.surf);if(on>0)al(on,()=>rr(x,y,67,67,18,C.green));if(on>0)tick(x+33,y+33,34,C.ink,on)})}
  L.cs.forEach((c,i)=>{const on=E.oc(pr(t,7.75+i*.15,8+i*.15));T(c,i%2?560:72,1400+(i/2|0)*88,{s:62,w:500,c:on>.5?'#fff':'#4d5562',a:E.oc(pr(t,6.7,7.1))})});g.restore()}
 if(t>=8.9&&t<12.2){const n=22,p=E.oq(pr(t,8.9,10.5)),pos=lerp(-2.4,15+1,p),out=E.ic(pr(t,11.6,12.05))*1500;const idx=16;// golf at 16 (16%9=7)
  for(let i=0;i<n;i++){const y=860+(i-lerp(-2.2,16,p))*506+out;if(y<-520||y>H)continue;const hot=i==16,d=E.oc(pr(t,10.5,10.9));tr(540,y+250,hot?1+.05*E.ob(d):1-.05*d,0,()=>al(hot?1:1-.68*d,()=>g.drawImage(S.cards[i%9],-480,-250)))}
  const sp=E.ob(pr(t,10.55,10.85));if(sp>0&&t<12.1)tr(640,1110+out+168,sp,-.05,()=>{const s=60,w=tw(L.deal,{s})+80;g.save();g.shadowColor='#000a';g.shadowBlur=30;rr(-w/2+60,-62,w,116,30,C.green);g.restore();T(L.deal,60,20,{s,c:C.ink,al:'center'})});
  const gr=g.createLinearGradient(0,560,0,760);gr.addColorStop(0,C.bg);gr.addColorStop(1,C.bg+'00');g.fillStyle=gr;g.fillRect(0,0,W,760);lines(L.v1d,72,380,{s:142,lh:146},t,9.3,11.6)}
 if(t>=11.8){lines(L.v1e,72,380,{s:124,lh:130},t,11.85,13);
  const b=E.ob(pr(t,12,12.35)),pz=Math.max(0,1-Math.abs(t-12.53)/.14),go=E.ic(pr(t,12.7,13));if(b>0&&go<1)al(1-go,()=>tr(540,1010,b*(1-.05*pz),0,()=>{rr(-468,-95,936,190,52,pz>.05?'#5BFFA0':C.green);const w=tw(L.al,{s:66,w:600,f:'IN'});bell(-w/2-22,2,72,C.ink);T(L.al,34,24,{s:66,w:600,f:'IN',c:C.ink,al:'center'})}));
  al(1-go,()=>{let x=72;['Golf 7','≤ 12\u00a0000\u00a0€','BE'].forEach((c,i)=>{const q=E.ob(pr(t,12.05+i*.07,12.35+i*.07));if(q<=0)return;const w=tw(c,{s:50,w:500,f:'IN'})+80;tr(x+w/2,770,q,0,()=>chip(c,-w/2,-50,C.green,'#12301f',50));x+=w+22})});const ph=E.oe(pr(t,12.75,13.5));if(ph>0){lines(L.v1f,72,380,{s:124,lh:130},t,13.2,15.75);
   const sh=Math.sin(t*75)*9*(t>13.5?Math.exp(-(t-13.5)*5):0);g.save();g.translate(540+sh,lerp(2000,640,ph)-(t-13)*8);rr(-400,0,800,1500,96,'#2b3038');rr(-386,14,772,1500,84,'#07090b');
   const gr=g.createRadialGradient(0,300,0,0,300,900);gr.addColorStop(0,'#123b27');gr.addColorStop(1,'#07090b');rr(-386,14,772,1500,84,gr);g.fillStyle='#000';g.beginPath();g.arc(0,62,16,0,7);g.fill();
   T('06:42',0,310,{s:210,w:500,al:'center'});T(L.day,0,380,{s:40,w:400,f:'IN',c:'#d5dbe2',al:'center'});
   const q=E.ob(pr(t,13.5,13.85));if(q>0)al(pr(t,13.5,13.6),()=>tr(0,560,lerp(.8,1.12,q),0,()=>{g.save();g.shadowColor='#000c';g.shadowBlur=50;rr(-410,-95,820,210,46,'#F4F6F8');g.restore();rr(-378,-56,104,104,28,C.bg);g.drawImage(A.logo,-376,-32,100,52.6);const s=fit(L.nt,560,40,{w:700,f:'IN'});T(L.nt,-246,-16,{s:s,w:700,f:'IN',c:'#101418'});const s2=fit(L.nb,600,33,{w:400,f:'IN'});T(L.nb,-246,38,{s:s2,w:400,f:'IN',c:'#39424c'});T('Flipus · '+L.now,-246,82,{s:27,w:400,f:'IN',c:'#6b7580'})}));g.restore()}}
 }};
function wt(i){return i<3?-1:lerp(.12,3.7,((i-3)/19)**.62)}
V.v2={dur:19.2,blur:[[5.4,6.4],[7.8,9],[10.1,10.9]],cues:()=>[[0,'boom'],[.6,'swish'],[2.4,'swish'],[3.3,'swish'],[4.2,'lock'],[5.4,'roll',1.2],[6.6,'lock'],[7.8,'roll',1.2],[9,'lock'],[10.2,'whoosh'],[10.8,'boom'],[11.4,'cash'],[13.2,'whoosh'],[13.8,'swish'],[15.6,'boom'],[16.35,'swish']],
 draw(t){if(t>=15.6)return endCard(t-15.6,L,L.tag2);
 g.fillStyle=C.green;g.fillRect(0,0,W,H);const K=C.ink;
 const v=t<7.5?lerp(9450,10250,E.io(pr(t,5.4,6.6))):lerp(10250,11900,E.io(pr(t,7.8,9)));
 const z=E.io(pr(t,10.1,10.8)),k=lerp(1.1,.34,z),cvv=lerp(v,10675,z),Y=x=>960-(x-cvv)*k;
 const ra=E.oc(pr(t,3.9,4.5));
 if(ra>0){for(let x=7500;x<=14000;x+=50){const y=Y(x);if(y<-20||y>H+20)continue;const maj=x%500==0,mid=x%100==0;if(!mid&&z>.3)continue;const w=(maj?300:mid?130:70)*ra;g.fillStyle=K;g.globalAlpha=(maj?1:.55)*(1-z*.9);g.fillRect(W-w,y-(maj?3:1.5),w,maj?6:3);if(maj&&z<.5)T(eur(x),72,y+16,{s:46,w:500,c:K,a:(1-z*2)*ra*.8});g.globalAlpha=1}}
 if(t<10.9){const ns=S.ns||(S.ns=fit('10\u00a0250\u00a0€',950,300)),a=1-pr(t,10.1,10.4);al(a,()=>{if(ra>0){const g1=g.createLinearGradient(0,560,0,1330);g1.addColorStop(0,C.green+'00');g1.addColorStop(.2,C.green);g1.addColorStop(.93,C.green);g1.addColorStop(1,C.green+'00');al(ra,()=>{g.fillStyle=g1;g.fillRect(0,560,W,770)})}
  const hit=[4.2,6.6,9].map(h=>t>h?Math.exp(-(t-h)*9):0).reduce((a,b)=>a+b,0);const pop=1+.05*hit;const s=ns*(t<4.2?1.0+t*.012:1.05-.05*pr(t,4.2,4.5));tr(66,960+ns*.33,pop*s/ns,0,()=>T(eur(v),0,0,{s:ns,c:K}))})}
 if(t<4.6){lines([L.v2car],76,690,{s:58,w:500,c:K},t,-1,4);L.v2q.forEach((q,i)=>lines(q,72,1240,{s:110,c:K},t,[.55,1.8,3][i],[1.6,2.8,4.05][i]))}
 [[4.25,5.35],[6.45,7.75],[8.85,10.05]].forEach(([a,b],i)=>{lines([L.st[i]],72,720,{s:112,c:K},t,a,b);lines([L.ss[i]],76,1190,{s:58,w:500,c:K},t,a+.12,b)});
 if(z>0){const top=Y(11900),bot=Y(9450),fe=Y(11550),gp=E.io(pr(t,10.5,11));lines(L.v2m,72,400,{s:140,c:K},t,10.6,13);
  if(gp>0){const yy=lerp(bot,top,gp);g.save();g.beginPath();g.rect(0,yy,W,bot-yy);g.clip();rr(72,fe+6,936,bot-fe-6,36,K);g.save();rr(72,top,936,fe-top-6,36);g.clip();g.strokeStyle=K;g.lineWidth=5;for(let x=-200;x<1200;x+=26){g.beginPath();g.moveTo(x,fe);g.lineTo(x+130,top);g.stroke()}g.restore();rr(72,top,936,fe-top-6,36,null,K,5);const fw=tw(L.fee,{s:48,w:700})+50;rr(540-fw/2,top+22,fw,72,20,C.green);T(L.fee,540,top+74,{s:48,al:'center',c:K});g.restore();
   T(eur(11900),1008,top-22,{s:54,w:700,c:K,al:'right',a:gp});T(L.st[2],72,top-22,{s:46,w:500,c:K,a:gp});T(eur(9450),1008,bot+64,{s:54,c:K,al:'right',a:gp});T(L.st[0],72,bot+64,{s:46,w:500,c:K,a:gp})}
  const mp=E.oe(pr(t,11.4,12)),mv=2100*E.oc(pr(t,11.1,11.7));if(t>11.1){const ms=fit('+2\u00a0100\u00a0€',850,250);tr(540,(fe+bot)/2+50,lerp(.85,1,E.ob(pr(t,11.1,11.5))),0,()=>{T('+'+eur(mv),0,0,{s:ms,c:C.green,al:'center'});T(L.mar,0,110,{s:64,w:500,c:'#fff',al:'center',a:mp})})}
  lines(L.fine,72,1545,{s:36,lh:48,w:500,f:'IN',c:K},t,11.4,13)}
 const d=E.io(pr(t,13.1,13.6));if(d>0){g.save();g.beginPath();g.rect(0,H*(1-d),W,H);g.clip();g.fillStyle=C.bg;g.fillRect(0,0,W,H);lines(L.v2c,72,400,{s:130,lh:138},t,13.35);
  const c=E.oe(pr(t,13.5,14.3)),nl=L===TX.nl,sy=330,sh=nl?1010:850;tr(540,lerp(2100,1130,c)-(t-14)*8,1,0,()=>{g.save();g.shadowColor='#00C85355';g.shadowBlur=60;rr(-486,-sh/2,972,sh,48,C.surf);g.restore();g.save();rr(-486,-sh/2,972,sh,48);g.clip();g.drawImage(A.card,54,sy,972,sh,-486,-sh/2,972,sh);g.restore();rr(-486,-sh/2,972,sh,48,null,C.green,4);
   const f=E.ob(pr(t,14.4,14.8)),fy=(nl?954:862)-sy-sh/2;if(f>0)al(pr(t,14.4,14.5),()=>rr(-444-10*f,fy-10*f,888+20*f,(nl?172:172)+20*f,44,null,C.green,7))});g.restore()}
 }};
V.v3={dur:20,blur:[[3.25,3.6]],cues:()=>[[.0,'msg'],[.8,'msg'],[1.5,'typing'],[2.1,'msg'],[3.33,'alarm'],[4.67,'thud'],[6,'whoosh'],...[0,1,2,3,4].flatMap(i=>[[6.667+i*1.2,'scan'],[7.35+i*1.2,'check',i]]),[12.667,'whoosh'],[13.1,'count'],[14.3,'ding'],[16,'boom'],[16.75,'swish']],
 draw(t){if(t>=16)return endCard(t-16,L,L.tag3);
 if(t<3.7){const z=E.io(pr(t,2.7,3.35));g.fillStyle='#10151B';g.fillRect(0,0,W,H);g.save();g.translate(540,1080);g.scale(1+z*.09+t*.006,1+z*.09+t*.006);g.translate(-540,-1080);
  al(1-z*.75,()=>{g.fillStyle='#1B222A';g.fillRect(-100,-200,1300,560);g.fillStyle='#3A4552';g.beginPath();g.arc(140,262,56,0,7);g.fill();g.fillStyle='#8d99a6';g.beginPath();g.arc(140,244,20,0,7);g.fill();g.beginPath();g.arc(140,302,34,Math.PI,0);g.fill();T(L.sel,224,284,{s:62,w:600,f:'IN'});
   const own=L===TX.nl?'Is hij nog beschikbaar?':'Elle est encore dispo ?',ow=tw(own,{s:50,w:400,f:'IN'})+80;rr(1008-ow,430,ow,124,40,'#0B5C36');T(own,1048-ow,510,{s:50,w:400,f:'IN'})});
  const bub=(ls,y,a,big)=>{const p=a<=0?1:E.ob(pr(t,a,a+.3));if(t<a)return;const s=big?62:54,lh=s*1.3,w=Math.max(...ls.map(l=>tw(l,{s,w:big?600:400,f:'IN'})))+88,h=lh*ls.length+56;al(big?1:1-z*.75,()=>tr(72,y+h,p,0,()=>{rr(0,-h,w,h,42,big?lerp(0,1,z)>.5?C.amber:'#2A333D':'#2A333D');ls.forEach((l,i)=>T(l,44,-h+28+s*.98+i*lh,{s,w:big?600:400,f:'IN',c:big&&z>.5?'#1a1200':'#fff'}))}))};
  al(1-z*.75,()=>{rr(72,1560,780,116,58,'#1B222A');T('Message…'.replace('Message',L===TX.nl?'Bericht':'Message'),120,1634,{s:46,w:400,f:'IN',c:'#7C8494'});g.fillStyle=C.green;g.beginPath();g.arc(944,1618,60,0,7);g.fill();g.fillStyle=C.ink;g.fill(new Path2D('M918 1592 L974 1618 L918 1644 L918 1624 L952 1618 L918 1612 Z'))});bub([L.m[0]],610,0);bub([L.m[1]],770,.8);if(t>1.4&&t<2.1){rr(72,940,190,120,42,'#2A333D');for(let i=0;i<3;i++){g.fillStyle='#A0A7B5';g.beginPath();g.arc(122+i*45,1000-Math.max(0,Math.sin(t*11-i*.8))*14,13,0,7);g.fill()}}bub(L.m[2],940,2.1,1);g.restore();
  const w=E.ie(pr(t,3.1,3.5));if(w>0){g.fillStyle=C.amber;g.beginPath();g.arc(400,1060,w*1700,0,7);g.fill()}if(t<3.33)return}
 else if(t<6.4){g.fillStyle=C.amber;g.fillRect(0,0,W,H)}
 if(t<6.4){const K='#1a1200';lines(L.v3a,72,760,{s:150,lh:156,c:K},t,3.35,5.85);lines(L.v3b,72,1230,{s:172,c:'#B3200F'},t,4.6,5.85);
  const u=E.io(pr(t,4.75,5.2));if(u>0&&t<5.85)rr(72,1270,936*u,16,8,'#B3200F')}
 const d=E.io(pr(t,5.85,6.35));if(d<=0)return;g.save();g.beginPath();g.rect(0,H*(1-d),W,H);g.clip();g.fillStyle=C.bg;g.fillRect(0,0,W,H);
 if(t<13.1){const n=cl(Math.floor((t-6.667)/1.2),0,4),out=E.ic(pr(t,12.5,12.9));g.save();g.translate(-out*1200,0);
  lines([L.v3h],72,330,{s:72,w:500,c:C.sec},t,6.2);
  // caméra
  const Z=[[500,165,.93],[330,110,2.1],[440,150,2.1],[70,215,2.1],[500,90,2.1]];const key=i=>Z[i];let cam=key(0).slice();for(let i=1;i<5;i++){const p=E.io(pr(t,6.667+i*1.2-.1,6.667+i*1.2+.4));cam=cam.map((x,j)=>lerp(x,Z[i][j],p))}
  g.save();rr(0,560,W,560,0);g.clip();g.fillStyle='#0E1217';g.fillRect(0,560,W,560);g.translate(540,840);g.scale(cam[2],cam[2]);g.translate(-cam[0],-cam[1]);
  g.fillStyle='#1b222b';g.fillRect(-900,325,2900,3);const cp=pr(t,6.1,7.2);al(.5,()=>carLine('#8fa0b3',cp,4/Math.sqrt(cam[2])));
  const sx=lerp(-40,1040,E.io(pr(t,6.7,7.6)));g.save();g.beginPath();g.rect(-900,-900,sx+900,2400);g.clip();carLine(C.green,cp,5/Math.sqrt(cam[2]));g.restore();if(sx>-30&&sx<1030){const gr=g.createLinearGradient(sx-160,0,sx,0);gr.addColorStop(0,C.green+'00');gr.addColorStop(1,C.green+'66');g.fillStyle=gr;g.fillRect(sx-160,-900,160,2400);g.fillStyle='#B9FFD6';g.fillRect(sx-2,-900,4,2400)}
  g.restore();
  // repères par contrôle
  const lt=t-6.667-n*1.2;if(n>0&&lt>.25){const p=E.ob(pr(lt,.25,.55));al(pr(lt,.25,.35),()=>tr(540,840,p,0,()=>{if(n==1){rr(-330,-62,660,124,22,'#0B0D10',C.green,4);T('WVW•••••••••••412',0,17,{s:50,w:600,f:'IN',c:'#fff',al:'center',ls:3})}
   if(n==2){rr(-280,-80,560,160,22,'#0B0D10',C.green,4);const km=lerp(127400,128000,E.oc(pr(lt,.3,.8)));T(Math.round(km).toString().replace(/(\d{3})$/,'\u00a0$1')+' km',0,28,{s:80,w:600,al:'center'})}
   if(n==3){rr(-230,-150,460,300,22,'#0B0D10',C.green,4);for(let i=0;i<5;i++)rr(-190,-105+i*46,[380,300,350,220,280][i],16,8,i?'#46505c':'#fff')}
   if(n==4){rr(-260,-140,520,280,28,'#0B0D10',C.green,4);g.fillStyle='#46505c';g.beginPath();g.arc(-140,-32,44,0,7);g.fill();g.beginPath();g.arc(-140,92,72,Math.PI,0);g.fill();rr(-20,-70,220,18,9,'#fff');rr(-20,-20,170,16,8,'#46505c');rr(-20,26,200,16,8,'#46505c')}}))}
  for(let i=0;i<5;i++)lines([L.ck[i]],72,480,{s:104},t,6.5+i*1.2+(i?.1:0),6.5+(i+1)*1.2);
  L.ck.forEach((c,i)=>{const y=1210+i*82,on=E.ob(pr(t,7.35+i*1.2,7.65+i*1.2)),ac=i<=n&&t>6.6;rr(72,y-40,56,56,16,on>0?C.green:null,on>0?C.green:'#46505c',4);if(on>0)tick(100,y-12,32,C.ink,on);T(c,156,y+4,{s:48,w:500,f:'IN',c:ac?'#fff':'#5d6775',a:E.oc(pr(t,6.4+i*.06,6.8+i*.06))})});g.restore()}
 if(t>=12.6){const p=E.oc(pr(t,13.1,14.3)),a=E.oe(pr(t,12.75,13.3));lines(L.v3s,72,400,{s:118,lh:128},t,12.75);al(a,()=>tr(540,960,lerp(.85,1,a)+(t-13)*.008,0,()=>{g.lineCap='round';g.lineWidth=46;g.strokeStyle='#1d232b';g.beginPath();g.arc(0,0,300,0,7);g.stroke();if(p>0){g.strokeStyle=C.green;g.beginPath();g.arc(0,0,300,-1.5708,-1.5708+6.2832*.9*p);g.stroke()}T(''+Math.round(90*p),0,70,{s:270,al:'center',c:C.green});T('/100',0,150,{s:62,w:500,al:'center',c:C.sec})}));
  const r=E.ob(pr(t,14.3,14.6));if(r>0)tr(540,1400,r,0,()=>{const w=tw(L.risk,{s:58})+90;rr(-w/2,-60,w,112,56,'#17352A');T(L.risk,0,17,{s:58,c:C.green,al:'center'})});lines(L.fine3,72,1530,{s:36,lh:48,w:400,f:'IN',c:C.sec},t,13.6)}
 g.restore()}};
let acc;
window.init=async(l)=>{L=TX[l];await boot(l);prep();acc=mk(W,H,()=>{})};
window.frame=(v,t)=>{const f=V[v],b=f.blur.some(([a,z])=>t>=a&&t<=z);g.setTransform(1,0,0,1,0,0);g.globalAlpha=1;
 if(b){const m=g,ac=acc.getContext('2d');const N=14;for(let i=0;i<N;i++){m.setTransform(1,0,0,1,0,0);f.draw(t+i*.0165/N);ac.globalAlpha=1/(i+1);ac.drawImage(cv,0,0)}m.drawImage(acc,0,0)}else f.draw(t);
 finish.n=t*30;finish()};
window.shot=(v,t,q=.95)=>{frame(v,t);return cv.toDataURL('image/jpeg',q).slice(23)};
window.info=v=>({dur:V[v].dur,cues:V[v].cues()});
