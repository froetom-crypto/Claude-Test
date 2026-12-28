// Nur in der Android-App: stellt window.claude bereit, das sonst claude.ai liefert.
// Erkennung und Websuche: Claude-API mit eigenem Schlüssel. Stimme: Android. Sammlung: IndexedDB auf dem Gerät.
{
const MODELL='claude-opus-5-6', SCHLUESSEL='fundfunk.apiKey';
const lies=()=>{try{return localStorage.getItem(SCHLUESSEL)||''}catch{return''}};
const kunde=async apiKey=>{const{Anthropic}=await import('./anthropic-sdk.js');return new Anthropic({apiKey,dangerouslyAllowBrowser:true,maxRetries:2})};

/* ---------- Claude-API ---------- */
const base64=b=>new Promise((ok,nein)=>{const r=new FileReader();r.onload=()=>ok(r.result.split(',')[1]);r.onerror=nein;r.readAsDataURL(b)});
function fehlertext(e){
  const s=e?.status,m=String(e?.error?.error?.message||e?.message||'');
  if(e?.text||e?.code==='rate_limited')return e;
  if(s===401||s===403){dialogAuf('Der Schlüssel wird nicht akzeptiert. Bitte prüfe ihn.');return{text:'Der API-Schlüssel ist ungültig oder darf das nicht.'}}
  if(s===429)return{code:'rate_limited'};
  if(/credit balance/i.test(m))return{text:'Dein API-Guthaben ist leer. Lade es in der Claude Console auf.'};
  if(s>=500)return{text:'Claude ist gerade überlastet. Probier es gleich nochmal!'};
  if(s)return{text:`Die Claude-API meldet: ${m.slice(0,160)}`};
  return{text:navigator.onLine?'Das hat zu lange gedauert oder die Verbindung ist abgerissen. Probier es nochmal!':'Kein Internet. Ohne Netz kann der Professor nichts nachschlagen.'};
}
async function sample(text,{images=[],webSearch,signal}={}){
  const key=lies();
  if(!key){dialogAuf();throw{text:'Trag zuerst deinen API-Schlüssel ein.'}}
  try{
    const c=await kunde(key),content=[];
    for(const b of images)content.push({type:'image',source:{type:'base64',media_type:b.type,data:await base64(b)}});
    content.push({type:'text',text});
    const messages=[{role:'user',content}],bloecke=[];let r;
    for(let i=0;i<4;i++){
      r=await c.beta.messages.create({model:MODELL,max_tokens:16000,betas:['server-side-fallback-2026-07-01'],fallbacks:'default',
        output_config:{effort:webSearch?'medium':'low'},messages,
        ...(webSearch?{tools:[{type:'web_search_20260318',name:'web_search',max_uses:4,allowed_callers:['direct']}]}:{})},{signal});
      bloecke.push(...r.content);
      if(r.stop_reason!=='pause_turn')break;
      messages.push({role:'assistant',content:r.content}); // Suche läuft weiter
    }
    if(r.stop_reason==='refusal')throw{text:'Dazu möchte der Professor nichts sagen. Probier etwas anderes!'};
    const sources=bloecke.filter(b=>b.type==='web_search_tool_result'&&Array.isArray(b.content)).flatMap(b=>b.content).filter(x=>x.type==='web_search_result').map(x=>({url:x.url,title:x.title}));
    // nur der Text nach der letzten Suche ist die Antwort
    const letzte=bloecke.findLastIndex(b=>b.type==='web_search_tool_result');
    return{text:bloecke.slice(letzte+1).filter(b=>b.type==='text').map(b=>b.text).join(''),truncated:r.stop_reason==='max_tokens',sources};
  }catch(e){throw fehlertext(e)}
}
sample.limits=async()=>({images:true,webSearch:true});

/* ---------- Stimme ---------- */
const horcher=[];let spruch=null,zaehler=0;
const zustand=state=>horcher.forEach(f=>f({state}));
window.stimmeMeldet=(was,id)=>{if(!spruch||spruch.id!==id)return;if(was==='start')return zustand('speaking');
  const s=spruch;spruch=null;zustand('idle');was==='ende'?s.ok():s.nein({code:was==='stopp'?'viewer_stopped':'failed'})};
const tts={
  onState:f=>horcher.push(f),
  stop(){const s=spruch;spruch=null;window.AndroidStimme?.stopp();if(s){zustand('idle');s.nein({code:'viewer_stopped'})}},
  async speak(zeilen,{rate=1}={}){
    const a=window.AndroidStimme;for(let i=0;a&&a.bereit()===0&&i<30;i++)await new Promise(r=>setTimeout(r,100));
    const id='s'+ ++zaehler;
    return new Promise((ok,nein)=>{if(spruch)spruch.nein({code:'replaced'});spruch={id,ok,nein};
      if(!a||!a.sprich(zeilen.map(z=>z.text).join('\n').slice(0,3900),id,rate)){spruch=null;nein({code:'failed'})}})}
};

/* ---------- Sammlung ---------- */
const lager=new Promise((ok,nein)=>{const r=indexedDB.open('fundfunk',1);r.onupgradeneeded=()=>r.result.createObjectStore('funde');r.onsuccess=()=>ok(r.result);r.onerror=()=>nein(r.error)});
const auftrag=async(modus,f)=>{const d=await lager;return new Promise((ok,nein)=>{const t=d.transaction('funde',modus),r=f(t.objectStore('funde'));t.oncomplete=()=>ok(r?.result);t.onerror=t.onabort=()=>nein(t.error)})};
let melden=null;
async function alle(){const[k,w]=await Promise.all([auftrag('readonly',s=>s.getAllKeys()),auftrag('readonly',s=>s.getAll())]);return{docs:k.map((id,i)=>({id,data:()=>w[i]}))}}
const db={
  collection:()=>({onSnapshot(f,fehler){melden=()=>alle().then(f,fehler);melden()}}),
  doc:pfad=>{const id=pfad.split('/').pop();return{set:async w=>{await auftrag('readwrite',s=>s.put(w,id));melden?.()},delete:async()=>{await auftrag('readwrite',s=>s.delete(id));melden?.()}}}
};
const teile={sample,tts,db,user:{id:async()=>'ich'}};
window.claude={use:async n=>teile[n]||null};

/* ---------- Schlüssel eintragen ---------- */
document.head.insertAdjacentHTML('beforeend',`<style>dialog{background:var(--card);color:var(--ink);border:4px solid var(--line);border-radius:28px;padding:22px;width:min(440px,calc(100vw - 32px))}dialog::backdrop{background:#2b1533cc}dialog h2{font-size:28px}dialog label{display:block;font-weight:700}dialog input{font:16px monospace;width:100%;min-height:48px;margin:6px 0;padding:8px 12px;border:2px solid var(--line);border-radius:12px;background:var(--soft);color:var(--ink)}dialog a{color:inherit;font-weight:700}#sofort{min-height:1.6em;font-weight:700}#sichern{background:var(--gelb);color:var(--dunkel)}</style>`);
document.body.insertAdjacentHTML('beforeend',`<dialog id="einst"><form id="einstForm"><h2>Dein API-Schlüssel</h2>
<p>Damit der Professor etwas erkennt, braucht die App einen Schlüssel aus der <a href="https://platform.claude.com/settings/keys">Claude Console</a>. Scans werden dort nach Verbrauch abgerechnet, getrennt von einem Claude-Abo. Setz dir am besten ein Ausgabenlimit.</p>
<label for="key">Schlüssel</label><input id="key" type="password" autocomplete="off" autocapitalize="off" spellcheck="false" placeholder="sk-ant-…">
<p id="sofort" role="status"></p><p>Er bleibt auf diesem Handy und geht nur an die Claude-API. Fotos gehen beim Scannen ebenfalls dorthin.</p>
<div class="reihe"><button id="sichern">Speichern</button><button type="button" id="zu">Schließen</button></div></form></dialog>`);
const $=i=>document.getElementById(i);
function dialogAuf(t=''){$('sofort').textContent=t;$('key').value=lies();if(!$('einst').open)$('einst').showModal()}
const knopf=Object.assign(document.createElement('button'),{textContent:'Schlüssel',id:'schluessel',onclick:()=>dialogAuf()});
$('ton').before(knopf);
$('zu').onclick=()=>$('einst').close();
$('einstForm').onsubmit=async e=>{
  e.preventDefault();const key=$('key').value.trim();
  if(!key){localStorage.removeItem(SCHLUESSEL);$('sofort').textContent='Schlüssel entfernt.';return}
  $('sofort').textContent='Wird geprüft …';$('sichern').disabled=true;
  try{await(await kunde(key)).models.list({limit:1})}
  catch(f){if(f?.status===401||f?.status===403){$('sofort').textContent='Dieser Schlüssel wird nicht akzeptiert.';return}} // ohne Netz trotzdem merken
  finally{$('sichern').disabled=false}
  localStorage.setItem(SCHLUESSEL,key);$('einst').close()};

/* ---------- Kamera läuft von selbst an ---------- */
const starten=()=>{if(!document.hidden&&!$('einst').open&&$('los').textContent==='Start'&&!$('los').disabled&&!laeuft)$('los').click()};
let laeuft=false;const md=navigator.mediaDevices,original=md?.getUserMedia?.bind(md);
if(original)md.getUserMedia=async o=>{laeuft=true;try{return await original(o)}finally{laeuft=false}};
$('einst').addEventListener('close',starten);
document.addEventListener('visibilitychange',()=>setTimeout(starten,300));
addEventListener('load',()=>lies()?starten():dialogAuf());
}
