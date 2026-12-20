'use strict';
const $=id=>document.getElementById(id);
const put=(id,t)=>{$(id).textContent=t};
const fmt=n=>n.toLocaleString('nl-NL');
const dim=s=>({'minecraft:overworld':'Overworld','minecraft:the_nether':'Nether','minecraft:the_end':'End'})[s]||s;
const xyz=p=>p?[p.x,p.y,p.z].join('  '):'—';
const names=['Lucht','Vast','Water','Lava','Zwaartekracht','Beschermd','Onbekend','Overgeslagen'];
const colors=['#212a26','#82ae77','#488bff','#ff693c','#edc76c','#b792ed','#435057','#fb8eac'];
const auth=location.hash.slice(1)||sessionStorage.getItem('pilot');
if(location.hash){sessionStorage.setItem('pilot',auth);history.replaceState(null,'',location.pathname)}
let state,kind='MINE',timer,initialized='',lastMarks=-1,showScan=false,overview=false,track=true,prevScan='',lastTasks='',cellInfo=null;
function toast(text){put('toast',text);$('toast').hidden=false;clearTimeout(timer);timer=setTimeout(()=>$('toast').hidden=true,4200)}
function el(tag,txt='',cls=''){let e=document.createElement(tag);e.className=cls;e.textContent=txt;return e}
async function request(action,data={}){
 const extra=action?{method:'POST',body:JSON.stringify({...data,session:state?.session,action})}:{};
 const r=await fetch(action?'/api/action':'/api/state',{...extra,headers:{'Authorization':'Bearer '+auth,'Content-Type':'application/json'},cache:'no-store',signal:AbortSignal.timeout(6000)});
 const j=await r.json();if(!r.ok)throw Error(j.message);return j
}
async function run(action,data={},message){
 try{await request(action,data);if(message)toast(message);return true}catch(e){toast(e.message);return false}
}
function page(id){
 for(const p of ['work','places','routes','history'])$(p).hidden=p!==id;
 for(const b of document.querySelectorAll('nav button'))b.classList.toggle('on',b.dataset.page===id);
 put('title',({work:'Werkplaats',places:'Locaties',routes:'Routes',history:'Logboek'})[id]);
 if(id==='routes'){routeFollow=true;loadRoutes(true)}
 scrollTo(0,0)
}
document.querySelectorAll('[data-page]').forEach(b=>b.onclick=()=>page(b.dataset.page));
document.querySelectorAll('[data-set]').forEach(b=>b.onclick=()=>run(b.dataset.set,{},'Instellingen bijgewerkt'));
$('stop').onclick=()=>run('stop',{},'Noodstop aangevraagd');
$('pause').onclick=()=>run('pause');$('start').onclick=()=>run('start');
$('fly').onchange=$('flightSpeed').onchange=async()=>{
 const enabled=$('fly').checked,speed=Number($('flightSpeed').value);
 if(!await run('fly',{enabled,speed})){
  $('fly').checked=state.stations.fly;$('flightSpeed').value=String(state.stations.flySpeed);
 }
};
$('cruise').onchange=()=>run('travelSettings',{cruise:Number($('cruise').value)},'Kruissnelheid aangepast');
$('reconnect').onchange=()=>run('travelSettings',{reconnect:$('reconnect').checked},'Verbindingsinstelling aangepast');

$('depotCount').add(new Option('Auto · 1–8','auto'));
for(let n=1;n<=8;n++)$('depotCount').add(new Option(String(n),n));
$('depotCount').value='auto';
function cost(){
 $('depotCount').options[0].disabled=kind==='DEPOT';
 if(kind==='DEPOT'&&$('depotCount').value==='auto')$('depotCount').value=2;
 const n=Number($('depotCount').value);
 $('storagePlan').hidden=!['MINE','DEPOT'].includes(kind);
 $('depotToggle').hidden=kind==='DEPOT';
 $('depotChoices').hidden=kind==='MINE'&&!$('autoStore').checked;
 $('lastMine').hidden=$('unloadRow').hidden=kind!=='DEPOT';
 put('cost',!n?'Op basis van het terrein kiest de bot 1 tot 8 boxen en 1 restkist. Per box zijn 2 schelpen en 8 planken nodig. Reken op 8 extra planken voor de kist en 4 voor een nieuwe werkbank.':'Voor '+n+' '+(n===1?'box':'boxen')+' en 1 restkist • '+(2*n)+' schelpen en '+((n+1)*8)+' planken. Voor een nieuwe werkbank komen daar 4 planken bij. Kant-en-klare spullen tellen mee.');
}
$('autoStore').onchange=$('depotCount').onchange=cost;
function recent(){
 const m=[...state.queue].reverse().find(e=>e.job.type==='MINE')||state.lastMine;
 if(!m){toast('Vul de hoeken van de mijn in of gebruik F7.');return false}
 fill(m.job.a);fill(m.job.b,'2');$('dimension').value=m.dim;preview();return true
}
$('lastMine').onclick=recent;
$('bookmark').onsubmit=async e=>{e.preventDefault();if(await run('save',{name:$('name').value}))$('name').value=''};
for(const group of ['a','b'])for(const axis of ['x','y','z']){
 let label=el('label'),input=el('input');input.id=axis+(group==='a'?'':'2');input.inputMode='text';input.placeholder='—';input.autocomplete='off';input.setAttribute('aria-label',group.toUpperCase()+' '+axis.toUpperCase());input.oninput=preview;
 label.append(el('span',axis.toUpperCase()),input);$(group).append(label)
}
function fill(p,n=''){if(p)for(const a of ['x','y','z'])$(a+n).value=p[a];preview()}
$('here').onclick=()=>{fill(state?.position);$('dimension').value=state.dim};
$('radius').oninput=()=>preview();
$('useMarks').onclick=()=>{if(!state?.b)return toast('Wijs eerst twee blokken aan met F7.');fill(state.a);fill(state.b,'2');$('dimension').value=state.dim};
function read(){
 const data={type:kind,dim:$('dimension').value,block:$('block').value};
 if(kind==='PROOF'){
  data.radius=$('radius').value;
  for(const axis of ['x','y','z']){let v=$(axis).value.trim();if(!/^-?\d{1,8}$/.test(v))throw Error('Vul het middelpunt in met hele getallen.');data[axis]=Number(v)}
  return data
 }
 if(kind==='DEPOT'||(kind==='MINE'&&$('autoStore').checked)){data.autoSize=kind==='MINE'&&$('depotCount').value==='auto';data.depot=data.autoSize?8:Number($('depotCount').value);data.unload=kind==='DEPOT'&&$('unload').checked}
 if(kind==='DEPOT')data.block='terrain';
 if(kind==='WAIT')return {...data,seconds:$('seconds').value};
 for(const n of kind==='WALK'?['']:['','2'])for(const axis of ['x','y','z']){
   let k=axis+n,v=$(k).value.trim();
   if(!/^-?\d{1,8}$/.test(v))throw Error('Vul de coördinaten in met hele getallen.');
   data[k]=Number(v)
 }
 return data
}
function volume(j){
 let lengths=['x','y','z'].map(k=>Math.abs(j[k]-j[k+'2'])+1);
 return lengths.join(' × ')+'   ·   '+fmt(lengths.reduce((a,b)=>a*b,1))+' plekken'
}
function preview(){
 if(kind==='PROOF'){try{const j=read();put('size','Bol met straal '+j.radius+' rond '+[j.x,j.y,j.z].join(' '))}catch{put('size','Kies het middelpunt')}return}
 try{put('size',volume(read()))}catch{put('size','Kies beide hoeken')}
}
function setKind(k){
 kind=k;cost();const proof=k==='PROOF',area=k==='MINE'||k==='BUILD'||k==='DEPOT';
 document.querySelectorAll('[data-type]').forEach(b=>b.classList.toggle('on',b.dataset.type===k));
 $('coords').hidden=k==='WAIT';$('delay').hidden=k!=='WAIT';
 for(const id of ['cornerB','filter','preview'])$(id).hidden=!area;
 $('filter').hidden=!(area||proof)||k==='DEPOT';
 $('proofBox').hidden=!proof;$('preview').hidden=!(area||proof);
 put('pt',area?'Hoek A':proof?'Middelpunt (AFK-plek)':'Bestemming');
 put('scan',proof?'Tel spawnplekken':'Scan gebied');
 $('block').replaceChildren();
 if(proof&&state?.proofBlocks)for(const name of state.proofBlocks)$('block').add(new Option(name,name));
 if(proof&&state?.proofBlocks?.includes('smooth_stone_slab'))$('block').value='smooth_stone_slab';
 if(state?.materials && area){
  const blocks=k==='MINE'?['all','terrain',...new Set([...state.materials,...state.terrain].sort())]:state.materials;
  for(const name of blocks)$('block').add(new Option(name==='all'?'Alle blokken (behalve blacklist)':name==='terrain'?'Terrein en ertsen':name,name));
 }
 put('explain',({DEPOT:'Kies de grenzen van je mijn. De bot zoekt buiten dit gebied een vrije vloer voor je opslag. De mijn zelf blijft intact.',PROOF:'Vult elke plek waar een mob kan spawnen binnen de bol met het gekozen blok. Hij ziet ook grotten in geladen chunks en graaft er zo nodig zelf heen, alleen door natuurlijke blokken. Vliegen (V) moet aan staan. Tel eerst de plekken om te zien hoeveel blokken je nodig hebt.',MINE:'Met V ingeschakeld loopt de bot tijdens het graven mee over veilige stroken. Kies nether_bricks voor een Netherfort. Gebruik F7 voor beide hoeken of vul XYZ in.',BUILD:'Vult alleen lucht met één bloksoort uit je hotbar. Begin tegen een bestaande steunwand of vloer.',WALK:'Gebruik de coördinaten van je voeten. Vliegen stel je in bij Locaties. Lopen vereist Baritone.',WAIT:'De speler wacht op de huidige plek. Eén seconde is 20 clientticks.'})[k]);
 preview()
}
document.querySelectorAll('[data-type]').forEach(b=>b.onclick=()=>setKind(b.dataset.type));
$('prompt').onsubmit=e=>{
 e.preventDefault();const q=$('line').value.trim().toLowerCase();
 const boxes=q.match(/\b([0-9]+)\s*(?:shulker(?:box(?:en|es)?)?s?|boxen)\b/);
 const plain=boxes?q.replace(boxes[0],''):q;
 const vals=(plain.match(/-?\d+/g)||[]).map(Number);
 const storage=!/\bzonder (?:opslag|storage)\b/.test(q)&&/\b(opslag|storage|depot|shulkers?|shulkerboxen)\b/.test(q)||!!boxes;
 let k=/^(mine|graaf|hak)\b/.test(q)?'MINE':storage?'DEPOT':/^(bouw|build)/.test(q)?'BUILD':/^(ga|loop|vlieg|goto)/.test(q)?'WALK':/^(wacht|wait)/.test(q)?'WAIT':null;
 const count={MINE:6,BUILD:6,DEPOT:6,WALK:3,WAIT:1};
 if(boxes&&!(Number(boxes[1])>=1&&Number(boxes[1])<=8))return toast('Kies 1 tot 8 shulkerboxen.');
 if(!k || (vals.length!==count[k] && !(k==='DEPOT'&&vals.length===0)) || /\d\.\d/.test(q))return toast('Bijvoorbeeld “mine 120 74 -80 135 64 -65 met opslag” of “bouw opslag naast de mijn”.');
 $('autoStore').checked=k==='MINE'&&storage;
 $('unload').checked=false;
 if(boxes)$('depotCount').value=Number(boxes[1]);else if(storage)$('depotCount').value=k==='MINE'?'auto':2;
 setKind(k);
 $('dimension').value=state.dim;
 if(k==='DEPOT'&&!vals.length){
   if(!recent()){for(const n of ['x','y','z','x2','y2','z2'])$(n).value='';preview();return}
 }else if(k==='WAIT')$('seconds').value=vals[0];else vals.forEach((v,i)=>$(['x','y','z','x2','y2','z2'][i]).value=v);
 if(k==='MINE'){
   const source=q.replace(/\bnether[ -]+bricks\b/g,'nether_bricks');
   const block=source.split(/[^a-z_]+/).find(x=>x && (state.materials.includes(x)||state.terrain.includes(x)));
   if(block)$('block').value=block;
 }
 if(/\bnether\b(?![ -]+bricks\b)/.test(q))$('dimension').value='minecraft:the_nether';
 if(q.includes('overworld'))$('dimension').value='minecraft:overworld';
 preview();toast('Ingevuld. Controleer de taak en zet hem in de wachtrij.')
};
$('minihud').onclick=()=>run('minihud',{},'MiniHUD-bol gezocht');
$('addZone').onclick=async()=>{if(await run('proofZone',{name:$('zoneName').value},'Zone toegevoegd'))$('zoneName').value=''};
let lastSphere=0,lastZones='';
function refreshProof(s){
 if(s.sphereId!==lastSphere){lastSphere=s.sphereId;const q=s.spheres?.[0];if(q){setKind('PROOF');$('x').value=q.x;$('y').value=q.y;$('z').value=q.z;$('radius').value=q.radius;$('dimension').value=s.dim;preview();toast('MiniHUD-bol overgenomen: '+[q.x,q.y,q.z].join(' ')+' · straal '+q.radius)}}
 const zones=s.stations.zones||[],key=JSON.stringify(zones);if(key===lastZones)return;lastZones=key;
 put('zoneCount',String(zones.length));$('zones').replaceChildren();
 zones.forEach((z,i)=>{const chip=el('button',z.name+' · '+dim(z.dim)+'  ✕','sub');chip.type='button';chip.title=xyz(z.a)+' → '+xyz(z.b);chip.onclick=()=>run('proofZone',{remove:i});$('zones').append(chip)})
}
$('scan').onclick=async()=>{
 if(kind==='PROOF'){try{const j=read();if(j.dim!==state.dim)throw Error('Tel vanuit de gekozen dimensie.');await run('proofScan',j,'Tellen gestart. De uitkomst verschijnt bij de wachtrij en in het logboek.')}catch(e){toast(e.message)}return}
 try{const j=read();if(j.dim!==state.dim)throw Error('Scan vanuit de gekozen dimensie.');
 if(await run('scan',j,'Terrein gescand')){overview=false;showScan=true;track=true;prevScan=''}}catch(e){toast(e.message)}
};
let pending;
$('job').onsubmit=e=>{
 e.preventDefault();
 try{
  const j=read();
  if(!['MINE','BUILD','DEPOT'].includes(j.type)){run('add',j,'Ingepland');return}
  pending={...j,confirm:true,session:state.session};
  put('review',[({MINE:'Afgraven',DEPOT:'Alleen opslag bouwen',BUILD:'Bouwen'})[j.type]+' in '+dim(j.dim),
   [j.x,j.y,j.z].join(' ')+'   →   '+[j.x2,j.y2,j.z2].join(' '),volume(j),
   j.type==='DEPOT'?'Dit zijn de grenzen van je mijn. Er wordt niets afgegraven.':j.block==='all'?'Alle blokken behalve je blacklist. Kisten en andere blokken met inhoud blijven staan. Water in een laag wordt eerst met blokken uit je inventory afgedekt.':j.block==='terrain'?'Natuurlijke blokken en ertsen, ook als je die zelf hebt geplaatst.':j.block,
   j.depot?'Buiten de selectie plaatsen en vrijgeven voor opslag • maximaal '+j.depot+' shulkerbox(en), één restkist en zo nodig een werkbank. Mag materialen uit je inventory en gemarkeerde bronnen gebruiken.':'',
   j.unload?'Ook je al aanwezige graafmaterialen worden gelost.':'',
   j.type==='MINE'&&!j.depot&&!state.stations.chests.some(b=>!b.source)?'Geen opslag ingesteld. Drops blijven in je inventory zolang er plek is.':'',
   state.running?'De wachtrij loopt. Deze taak start automatisch zodra hij aan de beurt is.':'Start daarna de wachtrij om de taak uit te voeren.'].filter(Boolean).join('\n\n'));
  $('confirm').showModal()
 }catch(err){toast(err.message)}
};
$('ok').onclick=async()=>{if(!pending)return;let p=pending;pending=null;$('confirm').close();if(p.session!==state.session)return toast('Dimensie gewijzigd. Controleer de taak opnieuw.');await run('add',p,'Ingepland')};
$('back').onclick=()=>$('confirm').close();
$('mode').onclick=()=>{if(overview)showScan=true;else showScan=!showScan;overview=false;draw()};
$('zoom').onclick=()=>{overview=!overview;showScan=false;draw()};
$('layer').oninput=()=>{track=false;draw()};
$('follow').onclick=()=>{track=true;draw()};
function legend(items){
 const box=$('legend');box.replaceChildren();
 for(const [color,label] of items){let item=el('span',label),icon=el('i');icon.style.background=color;item.prepend(icon);box.append(item)}
}
function draw(){
 if(!state?.online)return;
 const s=state,v=s.survey,p=s.position;
 const canvas=$('map'),ctx=canvas.getContext('2d'),w=canvas.width,h=canvas.height;
 const scan=v&&showScan&&!overview;
 $('mode').hidden=!v;$('slider').hidden=!scan;
 put('zoom',overview?'Omgeving':'Chunkkaart');put('mode',scan?'Omgeving':'Laagscan');put('mapTitle',scan?'Laagscan · '+dim(v.dimension):'Omgeving');
 ctx.fillStyle='#101713';ctx.fillRect(0,0,w,h);
 if(overview&&s.overview){
   const g=s.overview,tile=(h-12)/g.side,x=(w-g.side*tile)/2,z=6;
   cellInfo=null;put('mapTitle','Chunkkaart');
   for(const t of g.tiles){
    ctx.globalAlpha=t.loaded?1:.36;
    for(let i=0;i<16;i++){
     ctx.fillStyle=colors[Number(t.cells[i])];
     ctx.fillRect(x+(t.x-g.minX+i%4/4)*tile,z+(t.z-g.minZ+Math.floor(i/4)/4)*tile,tile/4+.2,tile/4+.2)
    }
   }
   ctx.globalAlpha=1;
   function dot(q,color,r){
    if(!q)return;let a=x+((q.x+.5)/16-g.minX)*tile,b=z+((q.z+.5)/16-g.minZ)*tile;
    if(a<x||a>x+tile*g.side||b<z||b>z+tile*g.side)return;
    ctx.fillStyle=color;ctx.beginPath();ctx.arc(a,b,r,0,Math.PI*2);ctx.fill();ctx.strokeStyle='#111';ctx.lineWidth=1.5;ctx.stroke()
   }
   for(const p of s.tables||[])dot(p,'#ff879f',4);
   dot(s.position,'#f8ffed',6);
   for(const box of s.stations.chests)if(box.dim===s.dim)dot(box.box,'#ffb34e',4);
   dot(s.stations.portals[s.dim]?.gate,'#d7a3ff',5);
   if(s.stations.farm?.dim===s.dim)dot(s.stations.farm.stand,'#64d6ff',4);
   put('hover','Y '+g.y+' · '+s.chunks+' live · '+s.cached+' bewaard');
   legend([['#f8ffed','Speler'],['#ffb34e','Opslag'],['#ff879f','Werkbank'],['#d7a3ff','Portaal'],['#64d6ff','XP'],['#4d6745','Eerder gezien']]);return
 }
 let width,depth,x,z,y,pixels,size;
 if(scan){
  const id=[v.dimension,v.x,v.z,v.top,v.bottom,v.width,v.depth].join('/');
  $('layer').min=v.bottom;$('layer').max=v.top;
  if(id!==prevScan){prevScan=id;$('layer').value=v.top;track=true}
  if(track && s.layer!=null && s.layer<=v.top)$('layer').value=Math.max(v.bottom,s.layer);
  y=Number($('layer').value);put('layerText','Y '+y);put('follow',track?'Volgt':'Volg');
  width=v.width;depth=v.depth;x=v.x;z=v.z;pixels=v.layers[v.top-y];
  size=Math.min((w-34)/width,(h-24)/depth,48);
  legend(names.map((name,i)=>[colors[i],name+' '+fmt(v.counts[i])]).filter((_,i)=>v.counts[i]>0));
  put('hover',width+' × '+depth+'  ·  telling hele volume');
 }else{
  width=depth=33;x=p.x-16;z=p.z-16;y=p.y;
  size=8;pixels=s.floor;
  put('hover','Y '+p.y+'  ·  '+s.chunks+' chunks live  ·  '+s.cached+' bewaard');
  legend([['#bafe7c','Speler'],['#ffbd67','Opslag'],['#ff879f','Werkbank'],['#74c5fa','XP-farm'],['#d493f9','Portaal']])
 }
 let ox=(w-size*width)/2,oz=(h-size*depth)/2;
 cellInfo={ox,oz,x,y,z,width,depth,size,scan,pixels};
 for(let i=0;i<width*depth;i++){
   let l=ox+i%width*size,t=oz+Math.floor(i/width)*size;
   if(scan){ctx.fillStyle=colors[Number(pixels[i])];ctx.globalAlpha=1}
   else{ctx.fillStyle=pixels[i]==='0'?'#19221c':'#'+pixels[i].padStart(6,'0');ctx.globalAlpha=.74}
   ctx.fillRect(l,t,size-(size>=7?.7:0),size-(size>=7?.7:0))
 }
 ctx.globalAlpha=1;
 const marker=(q,color)=>{
   if(!q||Math.abs(q.z-p.z)>16||Math.abs(q.x-p.x)>16)return;
   let a=w/2+size*(q.x-p.x),b=h/2+size*(q.z-p.z);
   ctx.fillStyle='#101312';ctx.fillRect(a-7,b-7,14,14);ctx.fillStyle=color;ctx.fillRect(a-5,b-5,10,10)
 };
 if(!scan){
   for(const box of s.stations.chests)if(box.dim===s.dim)marker(box.box,'#ffbd67');
   if(s.stations.farm?.dim===s.dim)marker(s.stations.farm.stand,'#74c5fa');
   for(const p of s.tables||[])marker(p,'#ff879f');
   marker(s.stations.portals[s.dim]?.gate,'#d493f9');
   ctx.save();ctx.translate(w/2,h/2);ctx.rotate((s.yaw+180)*Math.PI/180);
   ctx.beginPath();ctx.moveTo(0,-14);ctx.lineTo(10,11);ctx.lineTo(0,7);ctx.lineTo(-10,11);ctx.closePath();
   ctx.lineWidth=4;ctx.strokeStyle='#151a15';ctx.stroke();ctx.fillStyle='#bafe7c';ctx.fill();ctx.restore()
 }
}
$('map').onpointermove=e=>{
 const m=cellInfo;if(!m)return;
 let i=Math.floor((e.offsetX*600/$('map').clientWidth-m.ox)/m.size),j=Math.floor((e.offsetY*270/$('map').clientHeight-m.oz)/m.size);
 if(i>=0&&j>=0&&i<m.width&&j<m.depth)put('hover','X '+(m.x+i)+'  Z '+(m.z+j)+(m.scan?'  ·  '+names[m.pixels[j*m.width+i]]:''))
};
function refreshQueue(s){
 const key=JSON.stringify([s.queue,s.running,s.online]);if(key===lastTasks)return;
 lastTasks=key;$('tasks').replaceChildren();
 for(const [i,t] of s.queue.entries()){
  let line=el('div','','entry'),label=el('div',t.title),del=el('button','×');
  const j=t.job;
  label.append(el('small',dim(t.dim)+(j.b?'  ·  '+xyz(j.a)+' → '+xyz(j.b):'')));
  del.disabled=!s.online||i===0&&s.running;del.title='Taak verwijderen';del.onclick=()=>run('remove',{id:t.id});
  line.append(el('span',String(i+1).padStart(2,'0'),'counter'),label,del);$('tasks').append(line)
 }
}
function refreshLocations(s){
 const st=s.stations;
 put("retention",s.persistent?"Kisten, XP-plek en portaal worden lokaal per server en speler bewaard. Controleer ze na een wereldreset. Bij een tijdelijke onderbreking kan de bot de actieve rij hervatten.":"In singleplayer blijven instellingen en taken geldig tijdens deze verbinding.");
 $('fly').checked=st.fly;
 if(document.activeElement!==$('cruise'))$('cruise').value=String(st.cruise);
 $('cruise').disabled=false;
 $('reconnect').checked=st.reconnect&&s.persistent;
 $('reconnect').disabled=!s.persistent;
 put('routeRecord',s.recording?'■ Opname stoppen':'● Route opnemen');$('routeRecord').classList.toggle('rec',!!s.recording);
 put('rejoinHint',s.persistent?'Na een kick of verbindingsfout probeert de bot tijdens een taak opnieuw in te loggen op dezelfde server. Houd Minecraft open. Kies Noodstop om te annuleren.':'Deze optie is beschikbaar op een multiplayerserver. In singleplayer blijft de wachtrij in deze wereld.');
 put('rejoinState',!s.persistent?'Singleplayer':st.reconnect?'Eerste poging na 5 s · maximaal 5 pogingen':'Automatisch verbinden staat uit');
 $('flightSpeed').value=String(st.flySpeed);
 $('flightSpeed').disabled=s.running||s.air.landing;
 put('flightKey',s.air.hotkey);
 put('flightStatus',s.air.landing?'Wacht op landing':!st.fly?'Vliegen staat uit':s.running?'Automatische besturing':s.air.supported?'Klaar om op te stijgen':'Handmatige besturing');
 put('flightHint',s.air.landing?'Daal met Shift tot je op de grond staat of zet vliegen weer aan.':s.running&&st.fly?'De bot remt af bij bochten en obstakels. Druk op '+s.air.hotkey+' om de taak te pauzeren en zelf te vliegen.':'Gebruik WASD om te sturen. De bot neemt het over als je een taak start. Test je eerste vlucht laag boven een vrije vloer.');
 put('accessCount',st.chests.length+' / 128');
 put('bar',s.baritone?'Baritone 26.3 aangesloten':'Baritone niet gevonden. Alleen vliegen of werken binnen bereik.');
 for(const id of ['gates','xpPoint'])$(id).replaceChildren();
 let boxKey=JSON.stringify([st.chests,s.running,s.session]);
 if($('boxes').dataset.last!==boxKey){
   $('boxes').dataset.last=boxKey;$('boxes').replaceChildren();
   st.chests.forEach((b,i)=>{
     let row=el('div','','loc'),label=el('div',b.type.endsWith('shulker_box')?'Shulkerbox':b.type.endsWith('barrel')?'Vat':b.other?'Dubbele kist':'Kist');
     label.append(el('small',dim(b.dim)+' · '+xyz(b.box)));
     const data={dim:b.dim,...b.box};
     const role=el('button',b.source?'Bron aan':'Bron uit',b.source?'asSource':'');
     role.title='Als bron mag de bot bouwmaterialen uit deze opslag pakken.';
     role.onclick=()=>run('access',{...data,source:!b.source});
     const off=el('button','Zet uit');off.onclick=()=>run('access',data);
     role.disabled=off.disabled=s.running;
     row.append(label,role,off);$('boxes').append(row)
   })
 }
 $('tables').replaceChildren();
 for(const p of (s.tables||[]).slice(0,4))$('tables').append(el('div',xyz(p)+' · '+Math.round(Math.hypot(s.position.x-p.x,s.position.y-p.y,s.position.z-p.z))+' blokken','loc mono'));
 if(!s.tables?.length)put('tables','Nog geen werkbank binnen 96 blokken.');
 if(st.farm)$('xpPoint').append(el('div',dim(st.farm.dim)+'   '+xyz(st.farm.stand),'loc mono'));
 for(const [d,b] of Object.entries(st.portals))$('gates').append(el('div',dim(d)+'   '+xyz(b.gate),'loc mono'));
 let key=JSON.stringify(s.locations);if($('saved').dataset.last!==key){
  $('saved').dataset.last=key;$('saved').replaceChildren();
  for(const [name,p] of Object.entries(s.locations)){
   let row=el('div','','loc'),label=el('div',name),go=el('button','Reis'),remove=el('button','×');label.append(el('small',xyz(p)));
   go.onclick=()=>{page('work');setKind('WALK');fill(p);$('dimension').value=s.dim};
   remove.onclick=()=>run('forget',{name});row.append(label,go,remove);$('saved').append(row)
  }
 }
}
function paint(s){
 state=s;const live=s.online,ready=!!live;
 $('led').classList.toggle('live',ready);
 put('status',s.returning?'Onderbroken':live?(s.loading?'Laden':s.running?'Actief':'Verbonden'):'Geen wereld');
 $('banner').hidden=live&&!s.focusPause&&(!s.menu||s.running);
 put('banner',s.returning?s.note+' Via Noodstop annuleer je de taak en de verbindingspogingen.':!live?'Open een Minecraft-wereld.':s.focusPause?'Druk in Minecraft op F3 + P om pauzeren bij focusverlies uit te zetten. Sluit daarna het menu.':'Sluit het Minecraft-menu om taken uit te voeren.');
 $('plan').disabled=!ready;$('scan').disabled=!ready||s.running;
 for(const b of document.querySelectorAll('[data-set],#fly'))b.disabled=!ready||s.running;
 $('start').disabled=!ready||s.running||!s.queue?.length||!!s.air?.landing;
 $('pause').disabled=!s.running;
 put('start',s.progress?'Hervat':'Start');
 if(!live){
   put('player','—');put('message',s.note||'Geen wereld geopend.');put('count',s.queue?.length||0);
   if(s.queue)refreshQueue(s);
   for(const id of ['flightSpeed','cruise','reconnect'])$(id).disabled=true;
   put('rejoinState',s.note||'Geen verbinding');put('movement','—');
   if(!s.returning){$('progress').hidden=true;put('details','')}
   return
 }
 if(initialized!==s.session){
   initialized=s.session;lastMarks=-1;pending=null;$('confirm').close();showScan=false;
   $('dimension').replaceChildren();
   for(const d of new Set([s.dim,'minecraft:overworld','minecraft:the_nether']))$('dimension').add(new Option(dim(d),d));
   setKind(kind);for(const n of ['x','y','z','x2','y2','z2'])$(n).value='';preview()
 }
 if(lastMarks!==s.markId){lastMarks=s.markId;if(s.b){fill(s.a);fill(s.b,'2');$('dimension').value=s.dim}}
 put('player',s.player);put('world',dim(s.dim)+'  ·  '+s.chunks+' chunks');
 put('position',xyz(s.position));put('health',Math.ceil(s.health)+' / 20');put('slots',s.free+' / 36');
 put('hand',s.held+(s.durability>=0?' · '+s.durability+'%':''));put('movement',s.air.landing?'Landen':s.stations.fly?(s.speed>.1?s.speed.toFixed(1).replace('.',',')+' b/s':'Vliegen'):s.baritone?'Baritone':'Stilstaand');
 put('count',s.queue.length);put('completed',s.completed+' klaar');put('linkPlaces','Locaties · '+s.stations.chests.length+(s.stations.chests.length===1?' kist':' kisten'));
 const p=s.progress;
 put('message',s.loading?'Terrein laden en voortgang controleren…':s.running&&p?p.info:s.note);
 $('progress').hidden=!p?.total;if(p?.total){$('progress').max=p.total;$('progress').value=p.done+p.skipped}
 put('details',!p?'':p.retry?'Nieuwe poging over '+Math.ceil(p.retry/20)+' s':s.queue[0]?.job.type==='PROOF'?fmt(p.done)+' / '+fmt(p.total)+' spawnplekken afgedekt':s.queue[0]?.job.type==='MINE'?
  fmt(p.done)+' / '+fmt(p.total)+' blokken · '+Number(p.rate||0).toFixed(2).replace('.',',')+' blokken/s · '+fmt(p.picked||0)+' items opgepakt · '+p.skipped+' overgeslagen · '+p.lost+' drops genegeerd':'');
 refreshQueue(s);refreshLocations(s);refreshBlacklist(s);refreshProof(s);
 $('inventory').replaceChildren();put('itemCount',Object.keys(s.items).length+' soorten');
 for(const [item,count] of Object.entries(s.items)){let chip=el('span',item.replaceAll('_',' '));chip.append(el('b',fmt(count)));$('inventory').append(chip)}
 $('logs').replaceChildren();
 for(const l of s.log){let row=el('div','','event');row.append(el('small',l.time),el('span',l.text,l.kind));$('logs').append(row)}
 if(!overview && s.survey && (s.running && s.queue[0]?.job.type==='MINE' && !prevScan))showScan=true;
 draw()
}
let lastBlack='',listed=false;
function refreshBlacklist(s){
 if(!listed&&s.blocks){listed=true;for(const b of s.blocks)$('allBlocks').append(new Option(b))}
 const list=s.stations.blacklist||[],key=list.join();if(key===lastBlack)return;lastBlack=key;
 put('blackCount',list.length+(list.length===1?' blok':' blokken'));
 $('blacklist').replaceChildren();
 for(const b of list){const chip=el('button',b.replaceAll('_',' ')+'  ✕','sub');chip.type='button';chip.title='Haal '+b+' van de blacklist';chip.onclick=()=>run('blacklist',{block:b,on:false});$('blacklist').append(chip)}
}
$('blackForm').onsubmit=async e=>{e.preventDefault();const b=$('blackInput').value.trim().toLowerCase().replace(/^minecraft:/,'').replaceAll(' ','_');if(!b)return;if(await run('blacklist',{block:b,on:true},b+' wordt niet meer gehakt'))$('blackInput').value=''};
async function poll(){
 try{paint(await request())}
 catch(e){put('status','Geen verbinding');$('led').classList.remove('live');$('banner').hidden=false;put('banner',!auth?'Open de lokale link via F8 in Minecraft.':e.message+' · Druk op F8 om opnieuw te verbinden.');$('start').disabled=true;$('plan').disabled=true}
 setTimeout(poll,550)
}
setKind(kind);poll()

// Route map: the learned routes seen from above. Drag and scroll to look
// around; erase an area or a whole route with the chosen mode.
let routeData=null,routeLoaded=-1,routeFollow=true,routeView={x:0,z:0,scale:2},routeDrag=null;
const rmap=$('routeMap'),rctx=rmap.getContext('2d');
async function loadRoutes(force){
 if(!state||(!force&&state.routeVersion===routeLoaded))return;
 try{
  const r=await fetch('/api/routes',{headers:{'Authorization':'Bearer '+auth},cache:'no-store',signal:AbortSignal.timeout(8000)});
  if(!r.ok)return;routeData=await r.json();routeLoaded=routeData.version??-1;drawRoutes();
 }catch(e){}
}
function routeGraph(){return routeData?.dims?.[$('routeDim').value]}
function toScreen(x,z){return [(x-routeView.x)*routeView.scale+rmap.width/2,(z-routeView.z)*routeView.scale+rmap.height/2]}
function toWorld(px,py){return [Math.round((px-rmap.width/2)/routeView.scale+routeView.x),Math.round((py-rmap.height/2)/routeView.scale+routeView.z)]}
function canvasPoint(e){const b=rmap.getBoundingClientRect();return [(e.clientX-b.left)*rmap.width/b.width,(e.clientY-b.top)*rmap.height/b.height]}
function drawRoutes(){
 if($('routes').hidden)return;
 const g=routeGraph(),w=rmap.width,h=rmap.height;
 if(routeFollow&&state?.position&&state.dim===$('routeDim').value){routeView.x=state.position.x;routeView.z=state.position.z}
 rctx.fillStyle='#141a17';rctx.fillRect(0,0,w,h);
 // Grid every 100 or 1000 blocks, depending on the zoom.
 const step=routeView.scale>.3?100:1000;rctx.strokeStyle='#222c27';rctx.lineWidth=1;rctx.beginPath();
 const [x0,z0]=toWorld(0,0),[x1,z1]=toWorld(w,h);
 for(let x=Math.ceil(x0/step)*step;x<=x1;x+=step){const [sx]=toScreen(x,0);rctx.moveTo(sx,0);rctx.lineTo(sx,h)}
 for(let z=Math.ceil(z0/step)*step;z<=z1;z+=step){const [,sy]=toScreen(0,z);rctx.moveTo(0,sy);rctx.lineTo(w,sy)}
 rctx.stroke();
 const ov=state?.overview;
 if(ov&&state.dim===$('routeDim').value){
  const cs=4*routeView.scale;
  for(const t of ov.tiles)for(let i=0;i<16;i++){
   const wx=t.x*16+(i%4)*4,wz=t.z*16+((i/4)|0)*4,[sx,sy]=toScreen(wx,wz);
   if(sx>w||sy>h||sx+cs<0||sy+cs<0)continue;
   rctx.globalAlpha=t.loaded?.85:.45;rctx.fillStyle=colors[+t.cells[i]]||'#000';rctx.fillRect(sx,sy,cs+.5,cs+.5);
  }
  rctx.globalAlpha=1;
 }
 let n=0;
 if(g&&g.n.length){
  const nd=g.n,ed=g.e;n=nd.length/3;let lo=1e9,hi=-1e9;
  for(let i=1;i<nd.length;i+=3){lo=Math.min(lo,nd[i]);hi=Math.max(hi,nd[i])}
  const lw=Math.max(2,Math.min(5,routeView.scale*1.5));rctx.lineCap='round';
  // Dark outline first, so routes stand out on the terrain.
  rctx.strokeStyle='#0b0f0d';rctx.lineWidth=lw+3;rctx.beginPath();
  for(let i=0;i<ed.length;i+=2){const a=ed[i]*3,b=ed[i+1]*3,[ax,ay]=toScreen(nd[a],nd[a+2]),[bx,by]=toScreen(nd[b],nd[b+2]);rctx.moveTo(ax,ay);rctx.lineTo(bx,by)}
  rctx.stroke();rctx.lineWidth=lw;
  for(let i=0;i<ed.length;i+=2){
   const a=ed[i]*3,b=ed[i+1]*3,[ax,ay]=toScreen(nd[a],nd[a+2]),[bx,by]=toScreen(nd[b],nd[b+2]);
   if(Math.max(ax,bx)<0||Math.min(ax,bx)>w||Math.max(ay,by)<0||Math.min(ay,by)>h)continue;
   const t=hi>lo?((nd[a+1]+nd[b+1])/2-lo)/(hi-lo):.5;
   rctx.strokeStyle=`hsl(${220-220*t},75%,60%)`;rctx.beginPath();rctx.moveTo(ax,ay);rctx.lineTo(bx,by);rctx.stroke();
  }
 }
 if(state?.position&&state.dim===$('routeDim').value){
  const [px,py]=toScreen(state.position.x,state.position.z);
  rctx.fillStyle='#f8ffed';rctx.beginPath();rctx.arc(px,py,6,0,7);rctx.fill();
 }
 if(routeDrag?.area){
  rctx.strokeStyle='#ff693c';rctx.setLineDash([6,4]);rctx.lineWidth=2;
  rctx.strokeRect(routeDrag.sx,routeDrag.sy,routeDrag.ex-routeDrag.sx,routeDrag.ey-routeDrag.sy);rctx.setLineDash([]);
 }
 put('routeInfo',fmt(n)+' punten in '+dim($('routeDim').value)+' · midden '+Math.round(routeView.x)+' '+Math.round(routeView.z)+' · '+(routeView.scale>=1?routeView.scale.toFixed(1)+' px per blok':(1/routeView.scale).toFixed(1)+' blokken per px'));
}
rmap.onmousedown=e=>{
 const [sx,sy]=canvasPoint(e),mode=$('routeMode').value;
 if(mode==='route'){
  const [x,z]=toWorld(sx,sy);
  if(confirm('De hele route bij '+x+' '+z+' wissen?'))run('routeErase',{dim:$('routeDim').value,x1:x,z1:z},'Route gewist').then(()=>setTimeout(()=>loadRoutes(true),400));
  return;
 }
 routeDrag={sx,sy,ex:sx,ey:sy,area:mode==='area',vx:routeView.x,vz:routeView.z};
};
addEventListener('mousemove',e=>{
 if(!routeDrag)return;const [ex,ey]=canvasPoint(e);routeDrag.ex=ex;routeDrag.ey=ey;
 if(!routeDrag.area){routeFollow=false;routeView.x=routeDrag.vx-(ex-routeDrag.sx)/routeView.scale;routeView.z=routeDrag.vz-(ey-routeDrag.sy)/routeView.scale}
 drawRoutes();
});
addEventListener('mouseup',()=>{
 const d=routeDrag;routeDrag=null;if(!d)return;
 if(d.area&&Math.abs(d.ex-d.sx)>4&&Math.abs(d.ey-d.sy)>4){
  const [x1,z1]=toWorld(d.sx,d.sy),[x2,z2]=toWorld(d.ex,d.ey);
  if(confirm('Alle routepunten tussen '+x1+' '+z1+' en '+x2+' '+z2+' wissen?'))
   run('routeErase',{dim:$('routeDim').value,x1,z1,x2,z2},'Routes in gebied gewist').then(()=>setTimeout(()=>loadRoutes(true),400));
 }
 drawRoutes();
});
rmap.onwheel=e=>{
 e.preventDefault();const [px,py]=canvasPoint(e),[wx,wz]=toWorld(px,py);
 routeView.scale=Math.min(16,Math.max(.02,routeView.scale*(e.deltaY<0?1.25:.8)));
 if(!routeFollow){const [nx,nz]=toWorld(px,py);routeView.x+=wx-nx;routeView.z+=wz-nz}
 drawRoutes();
};
$('routeDim').onchange=()=>{routeFollow=state?.dim===$('routeDim').value;drawRoutes()};
$('routeRecord').onclick=()=>run('routeRecord',{on:!state?.recording},state?.recording?'Opname gestopt':'Opname gestart · vlieg nu zelf de route');
$('routeHome').onclick=()=>{if(state?.dim)$('routeDim').value=state.dim;routeFollow=true;drawRoutes()};
setInterval(()=>{if(!$('routes').hidden){loadRoutes(false);drawRoutes()}},1000);

