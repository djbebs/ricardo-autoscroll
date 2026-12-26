'use strict';
const $=id=>document.getElementById(id);
let tabId=null,entries=[],running=false,detecting=false,cancelled=false,opened=0;
let generation=0;
const status=msg=>{$('status').textContent=msg;};
const sleep=ms=>new Promise(resolve=>setTimeout(resolve,ms));
function render(){
 $('total').textContent=entries.length;$('progress').textContent=`${opened} / ${entries.length}`;$('bar').style.width=(entries.length?100*opened/entries.length:0)+'%';
 $('detect').disabled=running||detecting;$('start').disabled=running||detecting||!entries.length;$('stop').disabled=!running&&!detecting;$('view').disabled=tabId===null;$('delay').disabled=running;
 $('list').replaceChildren(...entries.map(item=>{const li=document.createElement('li');const text=document.createElement('span');text.textContent=item.name;const state=document.createElement('span');state.textContent=item.state||'En attente';li.append(text,state);return li;}));
}
function guard(g){if(cancelled||g!==generation)throw Error('Arrêt demandé.');}
async function getTab(){if(tabId===null)throw Error('Onglet Ricardo fermé.');try{return await chrome.tabs.get(tabId);}catch{tabId=null;throw Error('Onglet Ricardo fermé.');}}
async function focusRicardo(){const tab=await getTab();await chrome.windows.update(tab.windowId,{focused:true});await chrome.tabs.update(tab.id,{active:true});}
async function openSaved(g){guard(g);if(tabId!==null){try{const t=await getTab();if(t.url&&isSaved(t.url))return; }catch{tabId=null;}}
 // Use a dedicated tab; never redirect an unrelated tab or an existing challenge.
 const tab=await chrome.tabs.create({url:SAVED,active:false});tabId=tab.id;render();guard(g);
}
async function inspect(mode,g,expected=null){guard(g);const tab=await getTab();guard(g);if(tab.status==='loading'||!tab.url)return {state:'waiting'};if(!isRicardo(tab.url))return {state:'manual'};if(expected&&!matchesSearch(expected,tab.url)&&isSearch(tab.url))return {state:'unexpected'};
 try{const [{result}]=await chrome.scripting.executeScript({target:{tabId},func:inspectPage,args:[mode]});guard(g);return result||{state:'waiting'};}catch(e){guard(g);return {state:'waiting'};}}
async function waitFor(mode,g,expected=null){let last=null, stable=0,lastFingerprint='';const deadline=Date.now()+20000;
 while(Date.now()<deadline){guard(g);last=await inspect(mode,g,expected);if(last.state==='manual')throw Error('Connexion ou vérification humaine détectée. Termine-la dans Ricardo, puis relance la détection.');if(last.state==='unexpected')throw Error('Page inattendue. Parcours arrêté pour ne pas quitter une page non reconnue.');if(mode==='results'&&last.state==='results')return last;if(mode==='saved'&&last.state==='saved'){const fingerprint=JSON.stringify(last.entries);stable=fingerprint===lastFingerprint?stable+1:0;lastFingerprint=fingerprint;if(stable>=2)return last;}else{stable=0;lastFingerprint='';}await sleep(750);}
 if(mode==='saved'&&last?.state==='saved')return last;throw Error(mode==='saved'?`Aucune recherche reconnue après 20 s (${last?.rows??0} lignes repérées). Ouvre Ricardo pour vérifier la page.`:'Résultats non confirmés après 20 s. Parcours arrêté.');}
async function detect(){if(running||detecting)return;detecting=true;cancelled=false;const g=++generation;entries=[];opened=0;render();status('Ouverture de la page Recherches…');try{await openSaved(g);const result=await waitFor('saved',g);guard(g);entries=result.entries.filter(e=>safeSearch(e.url)).map(e=>({...e,url:safeSearch(e.url),state:'En attente'}));status(`${entries.length} recherches détectées. Vérifie la liste et lance le parcours.`);}catch(e){status(String(e.message||e));}finally{detecting=false;render();}}
async function start(){if(running||detecting||!entries.length)return;running=true;cancelled=false;const g=++generation;opened=0;entries.forEach(e=>e.state='En attente');render();try{
 const first=await getTab();if(!isSaved(first.url))throw Error('Retourne à Recherches via Détecter mes recherches avant un nouveau parcours.');
 const initial=await inspect('saved',g);if(initial.state!=='saved')throw Error('La page Recherches n’est pas confirmée. Relance la détection.');
 for(let i=0;i<entries.length;i++){guard(g);const entry=entries[i];const url=safeSearch(entry.url);if(!url)throw Error('Adresse de recherche non reconnue.');entry.state='Ouverture…';render();status(`Ouverture ${i+1}/${entries.length} : ${entry.name}`);await chrome.tabs.update(tabId,{url});await sleep(800);await waitFor('results',g,url);guard(g);entry.state='Ouverte';opened++;render();status(`${opened}/${entries.length} ouvertes : ${entry.name}`);if(i<entries.length-1){const deadline=Date.now()+Number($('delay').value);while(Date.now()<deadline){await sleep(Math.min(750,deadline-Date.now()));guard(g);const next=await inspect('results',g,url);if(next.state!=='results')throw Error('La page de résultats n’est plus confirmée. Parcours arrêté.');}}}
 status(`Parcours terminé : ${opened}/${entries.length} recherches ouvertes.`);
 }catch(e){status(`${opened}/${entries.length} ouvertes. ${String(e.message||e)}`);const current=entries.find(e=>e.state==='Ouverture…');if(current)current.state='Non confirmée';}finally{running=false;render();}}
$('detect').onclick=detect;$('start').onclick=start;$('stop').onclick=()=>{cancelled=true;generation++;status('Arrêt demandé. Aucune autre recherche ne sera ouverte.');};$('view').onclick=()=>focusRicardo().catch(e=>status(e.message));
chrome.tabs.onRemoved.addListener(id=>{if(id===tabId){tabId=null;cancelled=true;generation++;status('Onglet Ricardo fermé. Parcours arrêté.');render();}});
render();detect();
