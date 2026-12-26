'use strict';
const $=id=>document.getElementById(id);
let tabId=null,entries=[],running=false,detecting=false,cancelled=false,opened=0,completed=0;
let generation=0,session=null,lastReport=null;
const status=msg=>{$('status').textContent=msg;};
const sleep=ms=>new Promise(resolve=>setTimeout(resolve,ms));
const iso=()=>new Date().toISOString();
function event(message){if(session){session.events.push({at:iso(),message});$('log').textContent=session.events.map(e=>`${e.at}  ${e.message}`).join('\n');}}
function render(){
 $('total').textContent=entries.length;$('opened').textContent=opened;$('progress').textContent=`${completed} / ${entries.length}`;$('bar').style.width=(entries.length?100*completed/entries.length:0)+'%';
 $('detect').disabled=running||detecting;$('start').disabled=running||detecting||!entries.length;$('stop').disabled=!running&&!detecting;$('view').disabled=tabId===null;$('delay').disabled=running;$('speed').disabled=running;$('layout').disabled=running;$('download').disabled=running||!lastReport;
 $('list').replaceChildren(...entries.map(item=>{const li=document.createElement('li');const text=document.createElement('span');text.textContent=item.name;const state=document.createElement('span');state.textContent=(item.layoutWarning?'Vue non confirmée · ':'')+(item.state||'En attente');li.append(text,state);return li;}));
}
function guard(g){if(cancelled||g!==generation)throw Error('Arrêt demandé.');}
async function getTab(){if(tabId===null)throw Error('Onglet Ricardo fermé.');try{return await chrome.tabs.get(tabId);}catch{tabId=null;throw Error('Onglet Ricardo fermé.');}}
async function focusRicardo(){const tab=await getTab();await chrome.windows.update(tab.windowId,{focused:true});await chrome.tabs.update(tab.id,{active:true});}
async function openSaved(g){guard(g);if(tabId!==null){try{const t=await getTab();if(t.url&&isSaved(t.url))return;if(t.url&&isSearch(t.url)){const r=await inspect('results',g,t.url);guard(g);if(r.state==='results'){await chrome.tabs.update(tabId,{url:SAVED});await sleep(800);return;}throw Error('Page Ricardo non confirmée. Vérifie-la manuellement avant de relancer.');}throw Error('Vérifie l’onglet Ricardo avant de relancer.');}catch(e){guard(g);if(tabId!==null)throw e;}}
 const tab=await chrome.tabs.create({url:SAVED,active:false});tabId=tab.id;render();guard(g);
}
async function inspect(mode,g,expected=null,step=0){guard(g);const tab=await getTab();guard(g);if(tab.status==='loading'||!tab.url)return {state:'waiting'};if(!isRicardo(tab.url))return {state:'manual'};if(expected&&!matchesSearch(expected,tab.url)&&isSearch(tab.url))return {state:'unexpected'};
 try{const [{result}]=await chrome.scripting.executeScript({target:{tabId},func:inspectPage,args:[mode,step,expected,session?.layout||null]});guard(g);return result||{state:'waiting'};}catch(e){guard(g);return {state:'waiting'};}}
function stateError(state){if(state==='manual')return Error('Connexion ou vérification humaine détectée. Termine-la dans Ricardo, puis relance la détection.');if(state==='unexpected')return Error('Page inattendue. Parcours arrêté.');return Error('Page de résultats non confirmée. Parcours arrêté.');}
async function waitFor(mode,g,expected=null){let last=null, stable=0,lastFingerprint='';const deadline=Date.now()+20000;
 while(Date.now()<deadline){guard(g);last=await inspect(mode,g,expected);if(last.state==='manual'||last.state==='unexpected')throw stateError(last.state);if(mode==='results'&&last.state==='results')return last;if(mode==='saved'&&last.state==='saved'){const fingerprint=JSON.stringify(last.entries);stable=fingerprint===lastFingerprint?stable+1:0;lastFingerprint=fingerprint;if(stable>=2)return last;}else{stable=0;lastFingerprint='';}await sleep(750);}
 if(mode==='saved'&&last?.state==='saved')return last;throw Error(mode==='saved'?`Aucune recherche reconnue après 20 s (${last?.rows??0} lignes repérées). Ouvre Ricardo pour vérifier la page.`:'Résultats non confirmés après 20 s. Parcours arrêté.');}
async function detect(){if(running||detecting)return;detecting=true;cancelled=false;const g=++generation;entries=[];opened=0;completed=0;render();status('Ouverture de la page Recherches…');try{await openSaved(g);const result=await waitFor('saved',g);guard(g);entries=result.entries.filter(e=>safeSearch(e.url)).map(e=>({...e,url:safeSearch(e.url),state:'En attente'}));status(`${entries.length} recherches détectées. Vérifie la liste et lance le parcours.`);}catch(e){status(String(e.message||e));}finally{detecting=false;render();}}
// Retry a missing selector briefly during hydration. Never click a second time.
async function chooseLayout(entry,record,url,g){
  const kind=session.layout;
  const label=kind==='list'?'Liste horizontale':'Tuiles';
  const deadline=Date.now()+5500;
  let requested=false, state='waiting';
  entry.state='Affichage…';
  status(`${entry.name} · ${label}`);
  render();
  do{
    guard(g);
    const r=await inspect(requested?'layoutCheck':'layout',g,url,kind);
    guard(g);
    state=r.state;
    if(state==='manual'||state==='unexpected')throw stateError(state);
    if(state==='dialog')throw Error('Une fenêtre de dialogue est ouverte sur Ricardo. Vérifie-la avant de continuer.');
    if(state==='confirmed')break;
    if(state==='ambiguous')break;
    if(state==='requested')requested=true;
    await sleep(350);
  }while(Date.now()<deadline);
  record.layout_status=state==='confirmed'?'confirmed':'unconfirmed';
  record.layout_clicked=requested;
  record.layout_detail=state;
  entry.layoutWarning=state!=='confirmed';
  event(`${entry.name} · ${label} ${entry.layoutWarning?'non confirmé, affichage actuel conservé':'confirmé'}`);
}

// One explicitly bounded scroll operation at a time. Closing the controller terminates the loop.
async function scrollSearch(entry,record,url,g){const start=Date.now();const deadline=start+session.duration_s*1000;let stableBottom=0,lastHeight=null,stalled=0;record.scroll_started_at=iso();
 try{const reset=await inspect('scrollStart',g,url);if(reset.state!=='ready')throw stateError(reset.state);record.title_elements_max=reset.wrapped||0;while(Date.now()<deadline){guard(g);const r=await inspect('scroll',g,url,session.speed_px_s);if(r.state!=='scrolled')throw stateError(r.state);record.title_elements_max=Math.max(record.title_elements_max,r.wrapped||0);record.steps++;const moved=Math.max(0,r.after-r.before);record.distance_px+=moved;record.last_offset_px=r.after;record.last_document_height_px=r.height;record.viewport_px=r.viewport;
 if(r.bottom){stableBottom=lastHeight===r.height?stableBottom+1:1;}else{stableBottom=0;}lastHeight=r.height;stalled=moved===0&&!r.bottom?stalled+1:0;
 const elapsed=Math.min(session.duration_s,Math.floor((Date.now()-start)/1000));entry.state=`Scroll ${elapsed}/${session.duration_s} s · ${Math.round(record.distance_px)} px`;render();status(`${completed+1}/${entries.length} · ${entry.name} · ${entry.state}`);
 if(stableBottom>=3){record.end_reason=record.distance_px>0?'page_end':'already_at_bottom';return;}if(stalled>=3)throw Error('Défilement bloqué : aucun déplacement constaté.');
 await sleep(Math.min(1000,Math.max(0,deadline-Date.now())));}
 guard(g);record.end_reason='duration_limit';}finally{record.scroll_elapsed_s=Math.round((Date.now()-start)/100)/10;}}
function showReport(report){lastReport=report;$('summary').textContent=`${report.completed}/${report.total} parcourues · ${report.opened} ouvertes · ${Math.round(report.searches.reduce((n,r)=>n+r.distance_px,0))} px · ${report.status}`;$('log').textContent=report.events.map(e=>`${e.at}  ${e.message}`).join('\n');render();}
async function start(){if(running||detecting||!entries.length)return;running=true;cancelled=false;const g=++generation;opened=0;completed=0;entries.forEach(e=>{e.state='En attente';e.layoutWarning=false;});session={version:'0.4.1',layout:$('layout').value==='grid'?'grid':'list',started_at:iso(),ended_at:null,duration_s:Number($('delay').value),speed_px_s:Number($('speed').value),total:entries.length,opened:0,completed:0,status:'En cours',searches:entries.map(e=>({name:e.name,status:'En attente',opened_at:null,scroll_started_at:null,scroll_elapsed_s:0,steps:0,distance_px:0,end_reason:null})),events:[]};render();event(`Début de session : ${entries.length} recherches`);try{
 const first=await getTab();if(!isSaved(first.url))throw Error('Clique sur Détecter mes recherches avant un nouveau parcours.');
 const initial=await inspect('saved',g);if(initial.state!=='saved')throw Error('La page Recherches n’est pas confirmée. Relance la détection.');
 for(let i=0;i<entries.length;i++){guard(g);const entry=entries[i],record=session.searches[i];const url=safeSearch(entry.url);if(!url)throw Error('Adresse de recherche non reconnue.');entry.state='Ouverture…';record.status='Ouverture';render();event(`Ouverture ${i+1}/${entries.length} : ${entry.name}`);status(`Ouverture ${i+1}/${entries.length} : ${entry.name}`);await chrome.tabs.update(tabId,{url});await sleep(800);await waitFor('results',g,url);guard(g);record.opened_at=iso();record.status='Défilement';opened++;await chooseLayout(entry,record,url,g);guard(g);await scrollSearch(entry,record,url,g);guard(g);completed++;record.status='Terminée';entry.state=record.end_reason==='page_end'?'Fin de page':record.end_reason==='already_at_bottom'?'Déjà en bas / page courte':'Durée atteinte';entry.state+=` · ${Math.round(record.distance_px)} px`;event(`${entry.name} : ${entry.state}, ${record.scroll_elapsed_s} s`);render();}
 session.status='Terminée';
 const confirmed=session.searches.filter(r=>r.layout_status==='confirmed').length;
 status(`Parcours terminé · ${completed}/${entries.length} recherches parcourues. ${session.layout==='list'?'Liste horizontale':'Vue en tuiles'} confirmée sur ${confirmed}/${entries.length}.`);
 }catch(e){const message=String(e.message||e);session.status=cancelled?'Arrêt manuel':'Interrompue';session.error=message;event(message);status(`${completed}/${entries.length} parcourues. ${message}`);const idx=session.searches.findIndex(r=>['Ouverture','Défilement'].includes(r.status));if(idx>=0){session.searches[idx].status='Interrompue';session.searches[idx].end_reason=cancelled?'manual_stop':'error';entries[idx].state='Interrompue';}}finally{session.ended_at=iso();session.opened=opened;session.completed=completed;event(`Fin de session : ${session.status}`);running=false;const finished=session;session=null;showReport(finished);try{await chrome.storage.local.set({lastScrollReport:finished});}catch{/* report still downloadable */}render();}}
$('detect').onclick=detect;$('start').onclick=start;$('stop').onclick=()=>{cancelled=true;generation++;status('Arrêt demandé. Aucune autre recherche ne sera ouverte.');};$('view').onclick=()=>focusRicardo().catch(e=>status(e.message));$('download').onclick=()=>{if(!lastReport)return;const url=URL.createObjectURL(new Blob([JSON.stringify(lastReport,null,2)],{type:'application/json'}));const a=document.createElement('a');a.href=url;a.download=`Ricardo-Scroll-${lastReport.started_at.replace(/[:.]/g,'-')}.json`;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);};
chrome.tabs.onRemoved.addListener(id=>{if(id===tabId){tabId=null;cancelled=true;generation++;status('Onglet Ricardo fermé. Parcours arrêté.');render();}});
render();(async()=>{try{const {lastScrollReport}=await chrome.storage.local.get('lastScrollReport');if(['0.4.0','0.4.1'].includes(lastScrollReport?.version))showReport(lastScrollReport);}catch{}await detect();})();
