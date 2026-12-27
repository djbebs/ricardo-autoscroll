'use strict';
const $=id=>document.getElementById(id);
let tabId=null,entries=[],running=false,detecting=false,cancelled=false,opened=0,completed=0;
let generation=0,session=null,lastReport=null,inventory=null;
const status=msg=>{$('status').textContent=msg;};
const sleep=ms=>new Promise(resolve=>setTimeout(resolve,ms));
const iso=()=>new Date().toISOString();
function event(message){if(session){session.events.push({at:iso(),message});$('log').textContent=session.events.map(e=>`${e.at}  ${e.message}`).join('\n');}}
function render(){
 updateDetails();
 $('pages').disabled=running;
 $('total').textContent=entries.length;$('opened').textContent=opened;$('progress').textContent=`${completed} / ${entries.length}`;$('bar').style.width=(entries.length?100*completed/entries.length:0)+'%';
 $('detect').disabled=running||detecting;$('start').disabled=running||detecting||!entries.length;$('stop').disabled=!running&&!detecting;$('view').disabled=tabId===null;$('delay').disabled=running;$('speed').disabled=running;$('layout').disabled=running;$('download').disabled=running||!lastReport;
 $('list').replaceChildren(...entries.map(item=>{const li=document.createElement('li');const text=document.createElement('span');text.textContent=item.name;const state=document.createElement('span');state.textContent=(item.layoutWarning?'Vue non confirmée · ':'')+(item.state||'En attente');li.append(text,state);
   if(item.failure){
     li.className='failed';
     const note=document.createElement('div');
     note.className='reason';note.textContent=item.failure;
     li.append(note);
   }
   return li;}));
}
function guard(g){if(cancelled||g!==generation)throw Error('Arrêt demandé.');}
async function getTab(){if(tabId===null)throw Error('Onglet Ricardo fermé.');try{return await chrome.tabs.get(tabId);}catch{tabId=null;throw Error('Onglet Ricardo fermé.');}}
async function focusRicardo(){const tab=await getTab();await chrome.windows.update(tab.windowId,{focused:true});await chrome.tabs.update(tab.id,{active:true});}
async function openSaved(g){guard(g);if(tabId!==null){try{const t=await getTab();if(t.url&&isSaved(t.url))return;if(t.url&&isSearch(t.url)){const r=await inspect('results',g,t.url);guard(g);if(r.state==='results'){await chrome.tabs.update(tabId,{url:SAVED});await sleep(800);return;}throw Error('Page Ricardo non confirmée. Vérifie-la manuellement avant de relancer.');}throw Error('Vérifie l’onglet Ricardo avant de relancer.');}catch(e){guard(g);if(tabId!==null)throw e;}}
 const tab=await chrome.tabs.create({url:SAVED,active:false});tabId=tab.id;render();guard(g);
}
async function inspect(mode,g,expected=null,step=0){
 guard(g);
 const tab=await getTab();
 guard(g);
 if(!tab.url)return {state:'waiting',reason:'no_url'};
 // During navigation the committed page may still be the previous search.
 // Only read a loading result if it is already the requested document.
 const loading=tab.status==='loading';
 if(tab.pendingUrl)return {state:'waiting',reason:'navigation'};
 if(!isRicardo(tab.url))return {state:'manual'};
 if(mode==='pageCheck'&&expected&&matchesSearch(pageUrl(expected,Number(new URL(expected).searchParams.get('page'))-1),tab.url)
   && Number(new URL(tab.url).searchParams.get('page')||1)===Number(new URL(expected).searchParams.get('page'))-1)
   return {state:'waiting',reason:'old_page'};
 if(loading && (!expected || !matchesSearch(expected,tab.url)))
   return {state:'waiting',reason:'tab_loading'};
 if(expected && !matchesSearch(expected,tab.url) && isSearch(tab.url))return {state:'unexpected'};
 try{
   // inspectPage checks the actual document, search parameters, challenge and
   // visible result markers again before any scrolling or layout change.
   const [{result}]=await chrome.scripting.executeScript({
     target:{tabId},func:inspectPage,args:[mode,step,expected,session?.layout||null],
     injectImmediately:loading
   });
   guard(g);
   if(result && loading)result.read_while_loading=true;
   return result||{state:'waiting',reason:'no_result'};
 }catch(e){
   guard(g);
   return {state:'waiting',reason:'script_failed',detail:['TypeError','ReferenceError','RangeError'].includes(e.name)?e.name:'Error'};
 }
}
const waitLabels={
 old_page:'page précédente encore affichée',page_number:'numéro non confirmé',no_url:'adresse de l’onglet indisponible',navigation:'changement de page en cours',
 tab_loading:'onglet en chargement',no_result:'aucune réponse de la page',
 script_failed:'lecture de la page impossible',no_marker:'repères Ricardo absents',
 no_root:'page en construction',no_viewport:'zone de défilement indisponible',
 not_at_top:'retour en haut incomplet',waiting:'page en attente'
};
async function readStep(mode,expectedState,g,url,record,step=0){
 const started=Date.now(),deadline=started+12000;
 let retries=0;
 while(true){
   const r=await inspect(mode,g,url,step);
   guard(g);
   if(r.state===expectedState){
     if(r.read_while_loading)record.reads_while_loading=(record.reads_while_loading||0)+1;
     if(retries)event(record.name+' · lecture rétablie après '+retries+' tentative(s) supplémentaire(s)');
     return r;
   }
   if(r.state!=='waiting')throw stateError(r.state);
   const reason=r.reason||'waiting';
   const label=waitLabels[reason]||waitLabels.waiting;
   const issue={at:iso(),phase:mode,reason,detail:r.detail||null};
   (record.read_delays??=[]).push(issue);
   if(!retries)event(record.name+' · '+mode+' · '+label);
   if(Date.now()>=deadline||retries>=16){
     const seconds=Math.round((Date.now()-started)/1000);
     const stage={scrollStart:'au début du défilement',scroll:'pendant le défilement',snapshot:'à la dernière lecture'}[mode];
     const failure=Error('Lecture impossible '+stage+' après '+seconds+' s d’attente ('+label+').');
     failure.code=reason;
     failure.phase=mode;
     failure.wait_s=seconds;
     throw failure;
   }
   status(record.name+' · '+label+' · nouvel essai automatique…');
   retries++;
   await sleep(750);
 }
}

function stateError(state){if(state==='dialog')return Error('Une fenêtre de dialogue est ouverte sur Ricardo.');if(state==='manual')return Error('Connexion ou vérification humaine détectée. Termine-la dans Ricardo, puis relance la détection.');if(state==='unexpected')return Error('Page inattendue. Parcours arrêté.');return Error('Page de résultats non confirmée. Parcours arrêté.');}
async function waitFor(mode,g,expected=null){let last=null, stable=0,lastFingerprint='';const deadline=Date.now()+20000;
 while(Date.now()<deadline){guard(g);last=await inspect(mode,g,expected);if(last.state==='manual'||last.state==='unexpected')throw stateError(last.state);if(mode==='results'&&last.state==='results')return last;if(mode==='saved'&&last.state==='saved'){const fingerprint=JSON.stringify(last.entries);stable=fingerprint===lastFingerprint?stable+1:0;lastFingerprint=fingerprint;if(stable>=2)return last;}else{stable=0;lastFingerprint='';}await sleep(750);}
 if(mode==='saved'&&last?.state==='saved')return last;throw Error(mode==='saved'?`Aucune recherche reconnue après 20 s (${last?.rows??0} lignes repérées). Ouvre Ricardo pour vérifier la page.`:'Résultats non confirmés après 20 s ('+(waitLabels[last?.reason]||'page non reconnue')+').' );}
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

function updateInventory(sample,record,index,ids){
  inventory.add(sample,index,iso(),record.number);
  for(const card of sample.cards||[])ids.add(card.id);
  record.article_count=ids.size;
  const counts=inventory.stats();
  $('unique').textContent=counts.unique;
  $('duplicates').textContent=counts.duplicates_across_searches;
  record.title_elements_max=Math.max(record.title_elements_max||0,sample.wrapped||0);
}
function pageUrl(url,n){
 const target=new URL(url);
 if(n===1)target.searchParams.delete('page');
 else target.searchParams.set('page',String(n));
 return target.href;
}
async function nextResults(url,number,seen,g){
 const next=pageUrl(url,number);
 const r=await inspect('nextPage',g,url,number);
 guard(g);
 if(r.state==='manual'||r.state==='unexpected')throw stateError(r.state);
 if(r.state==='dialog')throw Error('Une fenêtre de dialogue empêche le passage à la page suivante.');
 if(r.state!=='requested')throw Error('Bouton de la page '+number+' non confirmé. Aucun second clic effectué.');
 const until=Date.now()+20000;
 let previous='',reason='numéro de page non confirmé';
 while(Date.now()<until){
   await sleep(700);
   guard(g);
   const check=await inspect('pageCheck',g,next);
   guard(g);
   if(check.state==='manual'||check.state==='unexpected')throw stateError(check.state);
   if(check.state==='dialog')throw Error('Une fenêtre de dialogue bloque la page '+number+'.');
   if(check.state!=='page'||check.page!==number){
     previous='';
     reason=waitLabels[check.reason]||'numéro de page non confirmé';
     continue;
   }
   const ids=[...new Set(check.ids)].sort();
   if(!ids.some(id=>!seen.has(id))){
     previous='';
     reason=ids.length?'aucune nouvelle annonce détectée':'liste encore vide';
     continue;
   }
   const fingerprint=ids.join(',');
   if(previous===fingerprint)return next;
   previous=fingerprint;
   reason='liste encore en cours de chargement';
 }
 throw Error('Page '+number+' non confirmée après 20 s ('+reason+'). Les annonces déjà lues sont conservées.');
}
async function collectSearch(entry,record,index,g){
 let url=safeSearch(entry.url);
 if(!url)throw Error('Adresse de recherche non reconnue.');
 url=pageUrl(url,1);
 const seen=new Set();
 record.pages=[];
 record.status='Ouverture';
 entry.state='Ouverture…';
 render();
 const label='Ouverture '+(index+1)+'/'+entries.length+' · '+entry.name;
 event(label);status(label);
 await chrome.tabs.update(tabId,{url});
 await sleep(800);
 await waitFor('results',g,url);
 guard(g);
 record.opened_at=iso();
 opened++;
 record.status='Défilement';
 for(let n=1;n<=session.pages_limit;n++){
   guard(g);
   record.current_page=n;
   const page={number:n,steps:0,distance_px:0,scroll_elapsed_s:0,article_count:0,end_reason:null};
   record.pages.push(page);
   const countBefore=record.article_count;
   const ids=new Set();
   try{
     if(n>1){
       entry.state='Passage à la page '+n+'…';render();
       event(entry.name+' · '+entry.state);
       url=await nextResults(url,n,seen,g);
     }
     await chooseLayout(entry,page,url,g);
     guard(g);
     await scrollSearch(entry,page,url,g,index,ids);
     guard(g);
     page.finished=true;
   }finally{
     page.article_count=ids.size;
     page.new_articles=record.article_count-countBefore;
     for(const id of ids)seen.add(id);
     record.steps+=page.steps;
     record.distance_px+=page.distance_px;
     record.scroll_elapsed_s=Number((record.scroll_elapsed_s+page.scroll_elapsed_s).toFixed(1));
     record.actual_px_s=record.scroll_elapsed_s?Math.round(record.distance_px/record.scroll_elapsed_s):null;
     record.end_reason=page.end_reason;
     record.scroll_started_at??=page.scroll_started_at;
     record.layout_status=record.pages.every(p=>p.layout_status==='confirmed')?'confirmed':'unconfirmed';
     record.layout_clicked=record.pages.some(p=>p.layout_clicked);
     record.layout_detail=page.layout_detail;
     record.title_elements_max=Math.max(record.title_elements_max||0,page.title_elements_max||0);
     if(page.reads_while_loading)record.reads_while_loading=(record.reads_while_loading||0)+page.reads_while_loading;
     if(page.read_delays)(record.read_delays??=[]).push(...page.read_delays);
   }
   event(entry.name+' · page '+n+' · '+ids.size+' annonces dont '+page.new_articles+' nouvelles');
   record.pagination_end=page.pagination?.status||'absent';
   if(!ids.size){record.pagination_end='empty';break;}
   if(record.pagination_end!=='next')break;
   if(n===session.pages_limit)record.pagination_end='limit';
 }
 guard(g);
 record.status='Terminée';
 completed++;
 const pages=record.pages.length;
 const end={limit:'limite atteinte',last:'dernière page',absent:'aucune pagination détectée',empty:'aucune annonce détectée',
 ambiguous:'pagination ambiguë',mismatch:'numéro non confirmé',unavailable:'suite non confirmée'}[record.pagination_end];
 entry.state=pages+' page'+(pages>1?'s':'')+' · '+record.article_count+' annonces · '+end;
 event(entry.name+' · '+entry.state);
 render();
}

async function scrollSearch(entry,record,url,g,index,ids){
  const reset=await readStep('scrollStart','ready',g,url,record);
  updateInventory(reset,record,index,ids);
  const start=Date.now(),deadline=start+session.duration_s*1000;
  let stableBottom=0,lastHeight=null,stalled=0;
  record.scroll_started_at=iso();
  try{
    while(Date.now()<deadline){
      guard(g);
      // Schedule against elapsed time, not a full second after the previous DOM scan.
      const tick=Math.floor((Date.now()-start)/1000);
      const target=Math.min(session.duration_s,tick+1)*session.speed_px_s;
      const step=Math.min(700,Math.max(1,Math.round(target-record.distance_px)));
      const r=await readStep('scroll','scrolled',g,url,record,step);
      updateInventory(r,record,index,ids);
      record.steps++;
      const moved=Math.max(0,r.after-r.before);
      record.distance_px+=moved;
      record.last_offset_px=r.after;
      record.last_document_height_px=r.height;
      record.viewport_px=r.viewport;
      stableBottom=r.bottom?(lastHeight===r.height?stableBottom+1:1):0;
      lastHeight=r.height;
      stalled=moved===0&&!r.bottom?stalled+1:0;
      const elapsed=Math.min(session.duration_s,Math.floor((Date.now()-start)/1000));
      entry.state=`Page ${record.number}/${session.pages_limit} · ${record.article_count} annonces · ${elapsed}/${session.duration_s} s · ${Math.round(record.distance_px)} px`;
      render();
      status(`${index+1}/${entries.length} · ${entry.name} · ${entry.state}`);
      if(stableBottom>=3){
        record.end_reason=record.distance_px>0?'page_end':'already_at_bottom';
        break;
      }
      if(stalled>=3)throw Error('Défilement bloqué. Aucun déplacement constaté.');
      await sleep(Math.max(0,Math.min(deadline,start+(tick+1)*1000)-Date.now()));
    }
    guard(g);
    record.end_reason ||= 'duration_limit';
    // One final read, including cards rendered after the last scroll.
    const last=await readStep('snapshot','snapshot',g,url,record);
    updateInventory(last,record,index,ids);
    record.pagination=last.pagination;
    if(!record.article_count)event(`${entry.name} · aucune annonce reconnue sur la page`);
  }finally{
    record.scroll_elapsed_s=Math.round((Date.now()-start)/100)/10;
    record.actual_px_s=record.scroll_elapsed_s?Math.round(record.distance_px/record.scroll_elapsed_s):null;
  }
}
function setupFavorites(searches){
  const menu=$('favorite');
  menu.replaceChildren(...['Toutes les recherches',...searches.map(s=>s.name)].map((label,index)=>{
    const option=document.createElement('option');
    option.value=index?String(index):'';
    option.textContent=label;
    return option;
  }));
  menu.value='';
}

function filterByFavorite(rows){
  const menu=$('favorite');
  const selected=Number(menu.value);
  const searches=lastReport?.searches||[];
  const counts=Array(searches.length+1).fill(0);
  // Count against the other filters. A shared article belongs to each
  // matching search but only appears once in the combined list.
  counts[0]=rows.length;
  for(const a of rows){
    for(const i of new Set(a.search_indexes))if(i>0&&i<counts.length)counts[i]++;
  }
  Array.from(menu.children).forEach((option,i)=>{
    const name=i?searches[i-1].name:'Toutes les recherches';
    option.textContent=name+' ('+counts[i]+')';
  });
  return selected?rows.filter(a=>a.search_indexes.includes(selected)):rows;
}

function preview(){
  const q=$('filter').value.toLowerCase().trim();
  const rank=new Map((lastReport?.shortlist?.ids||[]).map((id,i)=>[id,i+1]));
  const scope=$('scope').value,selected=scope!=='all', ship=$('shipping').value;
  const matches=(lastReport?.articles||[]).filter(a=>
    (!selected||rank.has(a.id)) && (scope!=='read'||a.detail) &&
    (ship!=='delivery'||(a.detail?a.detail.options.some(o=>o.kind==='shipping'&&o.fee_chf!=null):a.shipping_chf!=null)) && (ship!=='pickup'||(a.detail?a.detail.options.some(o=>o.kind==='pickup'):a.pickup_raw)) &&
    (!q||a.id.includes(q)||[a.title_raw,a.detail?.brand_raw,a.detail?.model_raw,a.detail?.description_raw].some(v=>v?.toLowerCase().includes(q))));
  const rows=filterByFavorite(matches);
  if(selected)rows.sort((a,b)=>rank.get(a.id)-rank.get(b.id));
  $('count').textContent=rows.length?rows.length+' annonce'+(rows.length>1?'s':''):'Aucun résultat avec ces filtres.';
  $('cards').scrollTop=0;
  const parts=rows.map(a=>{
    const row=document.createElement('div');row.className='result';
    const link=document.createElement('a');
    link.textContent=a.title_raw||`Titre non reconnu · ${a.id}`;
    if(isRicardo(a.url)){link.href=a.url;link.target='_blank';link.rel='noopener noreferrer';}
    const copy=document.createElement('button');
    copy.disabled=!a.title_raw;copy.textContent='Copier le titre';
    copy.onclick=async()=>{
      try{await navigator.clipboard.writeText(a.title_raw);copy.textContent='Copié';}
      catch{copy.textContent='Copie manuelle';}
      setTimeout(()=>copy.textContent='Copier le titre',1800);
    };
    const info=document.createElement('span');info.className='meta';
    info.textContent=[a.id,a.title_truncated?'Titre possiblement tronqué':'',
      a.auction_price_chf!=null?`Enchère ${a.auction_price_chf.toFixed(2)} CHF (${a.bid_count??'?'})`:'',
      a.buy_now_chf!=null?`Achat direct ${a.buy_now_chf.toFixed(2)} CHF`:'',
      a.price_chf==null?'Prix non reconnu':'',a.condition_raw,a.shipping_raw,a.pickup_raw,a.end_raw,
      a.search_indexes.map(i=>lastReport.searches[i-1]?.name+
        (a.pages_by_search?.[i]?' · p. '+a.pages_by_search[i].join(', '):'')).join(' / ')].filter(Boolean).join(' · ');
    const photo=document.createElement('div');photo.className='photo';
    const src=photoUrl(a.photo_url);
    photo.textContent='Photo indisponible';
    if(src){
      const image=document.createElement('img');
      image.loading='lazy';image.referrerPolicy='no-referrer';image.alt='';
      image.onerror=()=>{photo.textContent='Photo indisponible';};
      image.src=src;photo.replaceChildren(image);
    }
    const open=document.createElement('a');
    open.className='open';open.textContent='Voir sur Ricardo';
    open.href=link.href;open.target='_blank';open.rel='noopener noreferrer';
    const actions=document.createElement('div');actions.className='actions';actions.append(open,copy);
    const body=document.createElement('div');body.className='offer';body.append(link,info);
    const score=a.screening;
    if(score){
      const line=(style,text)=>{
        const el=document.createElement('div');el.className=style;el.textContent=text;body.append(el);
      };
      const totals=[];
      if(score.bid_with_shipping_chf!=null)totals.push('Enchère + port '+score.bid_with_shipping_chf.toFixed(2)+' CHF');
      if(score.direct_with_shipping_chf!=null)totals.push('Achat direct + port '+score.direct_with_shipping_chf.toFixed(2)+' CHF');
      if(!a.detail&&totals.length)line('cost',totals.join(' · '));
      if(score.candidate)line('signals','À vérifier · '+score.reasons.join(' · '));
      if(score.checks.length)line('checks',score.checks.join(' · '));
    }
    if(a.detail)displayDetail(body,a.detail);
    row.append(photo,body,actions);return row;
  });
  $('cards').replaceChildren(...parts);
}
function showInterruption(report){
 const box=$('interruption');
 box.hidden=!['Interrompue','Arrêt manuel'].includes(report.status);
 if(box.hidden)return;
 const row=report.searches.find(r=>r.status==='Interrompue');
 const manual=report.status==='Arrêt manuel';
 const title=manual?'Arrêt manuel':'Collecte interrompue';
 $('stopHeading').textContent=title+(row?' · '+row.name:'')+(row?.error_page?' · page '+row.error_page:'');
 let reason=row?.error||report.error||'Le journal ne précise pas le motif de cet arrêt.';
 // Translate the previous release's combined loading / unavailable URL code.
 if(report.version==='0.5.1' && reason.includes('onglet en chargement après plusieurs essais')){
   reason='La V0.5.1 a cessé de lire la page après plusieurs essais. Chrome signalait un chargement ou l’adresse de l’onglet était indisponible.';
 }
 $('stopReason').textContent=reason;
 let action='Clique sur « Voir Ricardo » pour vérifier la page, puis relance la détection.';
 if(manual)action='Tu peux démarrer une nouvelle collecte quand tu le souhaites.';
 else if(/vérification humaine|connexion/i.test(reason))action='Termine la vérification dans Ricardo avant de relancer la détection.';
 else if(/fermé/i.test(reason))action='Clique sur « Détecter mes recherches » pour rouvrir Ricardo.';
 else if(report.version==='0.5.1' && report.error?.includes('onglet en chargement'))action='Relance la collecte avec la V0.6.';
 const n=report.collection?.unique;
 $('stopAction').textContent=(n!=null?n+' annonce'+(n===1?' conservée. ':'s conservées. '):'')+action;
}
function showReport(report){
  if(!running&&report.detail_run?.status==='Lecture en cours'){
    report.detail_run.status='Lecture interrompue';
    report.detail_run.error='Le tableau de bord a été fermé ou rechargé. Relance la lecture des fiches restantes.';
  }
  shortlist(report);
  showInterruption(report);
  const n=report.shortlist?.count||0;
  $('selectionSummary').textContent=n+' piste'+(n===1?'':'s')+' à vérifier sur '+(report.articles?.length||0)+' annonces';
  if(report!==lastReport){
    $('scope').value=n?'selected':'all';
    $('shipping').value='';
    $('filter').value='';
    setupFavorites(report.searches);
  }
  $('coverage').textContent=report.pages_completed!=null?
    report.pages_completed+' page(s) parcourue(s) · '+report.collection.duplicates_across_pages+' doublon(s) entre pages · '+report.pages_limit+' page(s) max. par recherche':'';

  lastReport=report;
  const counts=report.collection;
  $('reportTitle').textContent=(counts?'Annonces du dernier parcours':'Ancien diagnostic')+' · V'+report.version;
  $('summary').textContent=`${report.completed}/${report.total} parcourues · ${report.opened} ouvertes · ${Math.round(report.searches.reduce((n,r)=>n+r.distance_px,0))} px · ${report.status}`;
  $('log').textContent=report.events.map(e=>`${e.at}  ${e.message}`).join('\n');
  $('browser').hidden=!counts?.unique;
  if(counts){
    $('unique').textContent=counts.unique;
    $('duplicates').textContent=counts.duplicates_across_searches;
    $('quality').textContent=`${counts.unique} annonces uniques · ${counts.with_photo} avec photo · ${counts.missing_price} prix non reconnus · ${counts.missing_title} titres absents · ${counts.possible_truncations} titres possiblement tronqués`;
    if(report.corrected_titles)$('quality').textContent+=' · '+report.corrected_titles+' titres récupérés depuis le texte des annonces';
    $('quality').className=(!counts.unique||counts.missing_title||counts.missing_price||counts.possible_truncations)?'warn':'';
    preview();
  }
  render();
}
$('filter').oninput=preview;
$('scope').onchange=preview;
$('shipping').onchange=preview;
$('favorite').onchange=preview;
async function start(){
 if(running||detecting||!entries.length)return;
 // Refresh a completed batch before rerunning, without reusing stale favourite URLs.
 if(opened>0){await detect();if(!entries.length||cancelled||running||detecting)return;}
 running=true;cancelled=false;const g=++generation;opened=0;completed=0;entries.forEach(e=>{e.state='En attente';e.layoutWarning=false;e.failure=null;});session={version:'0.7.1',batch_id:'RS-'+iso().replace(/[^0-9]/g,''),currency:'CHF',scope:'rendered_search_pages',pages_limit:[1,2,3,5,10].includes(Number($('pages').value))?Number($('pages').value):3,layout:$('layout').value==='grid'?'grid':'list',started_at:iso(),ended_at:null,duration_s:Number($('delay').value),speed_px_s:Number($('speed').value),total:entries.length,opened:0,completed:0,status:'En cours',searches:entries.map(e=>({name:e.name,status:'En attente',opened_at:null,scroll_started_at:null,scroll_elapsed_s:0,steps:0,article_count:0,distance_px:0,end_reason:null})),events:[]};
 inventory=newCollection(session);
 $('unique').textContent='0';$('duplicates').textContent='0';
 $('interruption').hidden=true;
 $('browser').hidden=true;$('reportTitle').textContent='Collecte en cours';
 $('quality').textContent='';$('summary').textContent='';$('coverage').textContent='';
 let returnId=null;
 render();event(`Début de session : ${entries.length} recherches`);try{
 const first=await getTab();if(!isSaved(first.url))throw Error('Clique sur Détecter mes recherches avant un nouveau parcours.');
 const initial=await inspect('saved',g);if(initial.state!=='saved')throw stateError(initial.state);
 if(initial.entries.length!==entries.length||initial.entries.some((row,i)=>row.name!==entries[i].name||safeSearch(row.url)!==entries[i].url))
   throw Error('Tes favoris ont changé. Relance la détection.');
 // A background tab can leave deferred images unloaded for the entire run.
 const dashboard=await chrome.tabs.getCurrent();
 guard(g);
 if(dashboard?.active && first.windowId===dashboard.windowId){
   returnId=dashboard.id;
   await chrome.tabs.update(tabId,{active:true});
   event('Onglet Ricardo au premier plan pour charger les photos.');
 }
 for(let i=0;i<entries.length;i++){
   guard(g);
   await collectSearch(entries[i],session.searches[i],i,g);
 }
 session.status=session.searches.some(r=>r.article_count===0||['empty','mismatch','ambiguous','unavailable'].includes(r.pagination_end))?'À vérifier':'Terminée';
 const confirmed=session.searches.filter(r=>r.layout_status==='confirmed').length;
 status(`Parcours terminé · ${completed}/${entries.length} recherches parcourues. ${session.layout==='list'?'Liste horizontale':'Vue en tuiles'} confirmée sur ${confirmed}/${entries.length}. ${session.status==="À vérifier"?"Vérifie les indications de pagination dans la liste.":""}`);
 }catch(e){
   const closed=tabId===null;
   const stopped=cancelled&&!closed;
   const message=closed?'L’onglet Ricardo a été fermé ou n’est plus accessible.':
     stopped?'Tu as demandé l’arrêt de la collecte.':String(e.message||e);
   session.status=stopped?'Arrêt manuel':'Interrompue';
   session.error=message;
   event(message);
   const idx=session.searches.findIndex(r=>['Ouverture','Défilement'].includes(r.status));
   if(idx>=0){
     const record=session.searches[idx];
     record.error=message;
     record.error_page=record.current_page||1;
     record.error_phase=e.phase||record.status;
     record.error_code=e.code||(closed?'tab_closed':stopped?'manual_stop':'error');
     if(e.wait_s!=null)record.wait_s=e.wait_s;
     record.status='Interrompue';
     record.end_reason=stopped?'manual_stop':'error';
     entries[idx].state=stopped?'Arrêt manuel':'Interrompue';
     entries[idx].failure='Page '+record.error_page+' · '+message;
   }
   status(completed+'/'+entries.length+' parcourues. '+(idx>=0?entries[idx].name+' · ':'')+message);
 }finally{inventory.finish();session.pages_completed=session.searches.reduce((n,r)=>n+(r.pages||[]).filter(p=>p.finished).length,0);inventory=null;session.ended_at=iso();session.opened=opened;session.completed=completed;event(`Fin de session : ${session.status}`);if(returnId!=null && tabId!==null && !cancelled && !/vérification humaine|connexion|dialogue|inattendue/i.test(session.error||'')){
   try{
     const current=await chrome.tabs.get(tabId);
     if(current.active&&isSearch(current.url))await chrome.tabs.update(returnId,{active:true});
   }catch{/* The user may have closed or moved the tab. */}
 }
 const finished=session;session=null;
 let saved=true;
 try{await chrome.storage.local.set({lastScrollReport:finished});}
 catch{saved=false;status('Sauvegarde locale impossible. Télécharge le JSON maintenant.');}
 running=false;showReport(finished);
 if(saved&&!cancelled&&finished.status==='Terminée'&&detailLimit())await runDetails();
 }}
$('detect').onclick=detect;$('start').onclick=start;$('stop').onclick=()=>{cancelled=true;generation++;status('Arrêt demandé. Aucune autre page ne sera ouverte.');};$('view').onclick=()=>focusRicardo().catch(e=>status(e.message));$('download').onclick=()=>{if(!lastReport)return;const url=URL.createObjectURL(new Blob([JSON.stringify(lastReport,null,2)],{type:'application/json'}));const a=document.createElement('a');a.href=url;a.download=`Ricardo-Scroll-${lastReport.detail_run?.version||lastReport.version}-${lastReport.started_at.replace(/[:.]/g,'-')}.json`;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);};
chrome.tabs.onRemoved.addListener(id=>{if(id===tabId){tabId=null;if(running&&!session){render();return;}cancelled=true;generation++;status('Onglet Ricardo fermé. Parcours arrêté.');render();}});
render();(async()=>{try{const {lastScrollReport}=await chrome.storage.local.get('lastScrollReport');if(['0.4.0','0.4.1','0.5.0','0.5.1','0.5.2','0.5.3','0.6.0','0.7.0','0.7.1'].includes(lastScrollReport?.version))showReport(repairReport(lastScrollReport));}catch{}await detect();})();

function remainingOffers(report){
 const index=new Map((report?.articles||[]).map(a=>[a.id,a]));
 return (report?.shortlist?.ids||[]).map(id=>index.get(id)).filter(a=>a&&a.detail?.id!==a.id);
}
function detailLimit(){
 const value=$('detailLimit').value;
 return value==='all'?Infinity:['5','10','20'].includes(value)?Number(value):0;
}
function updateDetails(){
 const run=lastReport?.detail_run;
 const left=remainingOffers(lastReport).length;
 const limit=detailLimit(),count=Math.min(left,limit);
 $('detailLimit').disabled=running||detecting;
 $('readDetails').disabled=running||detecting||!count;
 $('readDetails').textContent=!left?'Aucune fiche en attente':!limit?'Lecture désactivée':'Lire les '+count+' fiche'+(count>1?'s':'')+' de la sélection';
 const line=$('detailStatus');
 const total=lastReport?.shortlist?.count||0;
 line.className=run?.error?'detailWarn':'';
 line.textContent=total?[(total-left)+' / '+total+' fiches lues',run?.status,run?.current_id?'Annonce '+run.current_id:'',run?.error,run?.storage_warning].filter(Boolean).join(' · '):'';
}
function displayDetail(body,d){
 const add=(cls,text)=>{
   const el=document.createElement('div');el.className=cls;el.textContent=text;body.append(el);
 };
 add('facts',[d.brand_raw,d.model_raw,d.condition_raw||'État non identifié'].filter(Boolean).join(' · '));
 if(!d.options.length)add('checks','Mode de remise inconnu');
 for(const o of d.options){
   const notes=[o.text];
   if(o.kind==='shipping'){
     if(o.fee_chf==null)notes.push('Port à confirmer');
     if(o.bid_subtotal_chf!=null)notes.push((d.bid_source==='search'?'Enchère de la liste':'Enchère de la fiche')+' avec port '+o.bid_subtotal_chf.toFixed(2)+' CHF');
     if(o.direct_subtotal_chf!=null)notes.push((d.direct_source==='search'?'Achat direct de la liste':'Achat direct de la fiche')+' avec port '+o.direct_subtotal_chf.toFixed(2)+' CHF');
   }
   add(o.kind==='shipping'?'cost':'signals',notes.join(' · '));
 }
 if(d.flags.length)add('checks','À vérifier · '+d.flags.join(' · '));
 const box=document.createElement('details'),label=document.createElement('summary');
 label.textContent='Fiche Ricardo · '+new Date(d.read_at).toLocaleString('fr-CH');
 const p=document.createElement('div');p.className='description';
 p.textContent=[d.title_raw,d.auction_price_chf!=null?'Enchère relevée sur la fiche '+d.auction_price_chf.toFixed(2)+' CHF':'',
   d.buy_now_chf!=null?'Achat direct relevé sur la fiche '+d.buy_now_chf.toFixed(2)+' CHF':'',
   d.description_raw||'Description non reconnue. Ouvre l’annonce pour vérifier.'].filter(Boolean).join('\n');
 box.append(label,p);body.append(box);
}

async function readDetailTab(id,article,g,recheck=false){
 const deadline=Date.now()+20000;
 let previous=null;
 do{
   guard(g);
   const t=await chrome.tabs.get(id).catch(()=>null);
   guard(g);
   if(!t)throw Error('Onglet des fiches fermé. Relance la lecture des fiches.');
   if(!t.pendingUrl&&t.status==='complete'){
     if(!offerURL(t.url,article.id))throw Error('Page inattendue ou connexion requise. Vérifie l’onglet Ricardo.');
     const [frame]=await chrome.scripting.executeScript({target:{tabId:id},func:inspectOffer,args:[article.id]});
     guard(g);
     const page=frame?.result;
     if(page?.state==='manual')throw Error('Connexion ou vérification humaine détectée. Termine-la dans l’onglet Ricardo, puis relance la lecture des fiches.');
     if(page?.state==='dialog'||page?.state==='unexpected')throw stateError(page.state);
     if(page?.state==='read'&&page.title&&page.block){
       const data=parseOffer(page,article);
       if(data&&(recheck||previous===page.block))return data;
       previous=page.block;
     }
   }
   if(recheck)throw Error('L’onglet des fiches a changé. Vérifie-le avant de reprendre.');
   await sleep(750);
 }while(Date.now()<deadline);
 throw Error('Fiche non reconnue après 20 s. Vérifie son chargement et le format de la page dans Ricardo.');
}

async function runDetails(){
 if(running||detecting||!lastReport)return;
 const report=lastReport;
 const queue=remainingOffers(report).slice(0,detailLimit());
 if(!queue.length)return;
 running=true;cancelled=false;
 const g=++generation;
 const run=report.detail_run={version:'0.7.1',started_at:iso(),status:'Lecture en cours',planned:queue.length,read:0};
 const checkpoint=async()=>{
   try{await chrome.storage.local.set({lastScrollReport:report});}
   catch{run.storage_warning='Sauvegarde locale impossible. Télécharge le JSON avant de fermer.';}
 };
 const log=message=>report.events.push({at:iso(),message});
 let workTab=null,previous=null;
 render();
 try{
   await checkpoint();
   for(const a of queue){
     guard(g);
     run.current_id=a.id;
     updateDetails();
     status('Lecture des fiches · '+(run.read+1)+' / '+queue.length+' · '+a.title_raw);
     const url=offerURL(a.url,a.id);
     if(!url)throw Error('Lien Ricardo non confirmé pour cette annonce.');
     if(workTab===null){
       workTab=(await chrome.tabs.create({url,active:false})).id;
     }else{
       await sleep(3000);
       run.current_id=previous.id;
       await readDetailTab(workTab,previous,g,true);
       run.current_id=a.id;
       guard(g);
       await chrome.tabs.update(workTab,{url});
     }
     const data=await readDetailTab(workTab,a,g);
     guard(g);
     a.detail=data;
     previous=a;
     run.read++;
     log('Fiche lue · '+a.id);
     run.current_id=null;
     updateDetails();
     await checkpoint();
   }
   guard(g);
   run.status=remainingOffers(report).length?'Lot terminé':'Lecture terminée';
 }catch(e){
   run.status=cancelled?'Arrêt manuel':'Lecture interrompue';
   run.error=cancelled?'Arrêt demandé. Les fiches déjà lues sont conservées.':String(e.message||e);
 }finally{
   run.ended_at=iso();
   log([run.status,run.current_id,run.error].filter(Boolean).join(' · '));
   await checkpoint();
   running=false;
   showReport(report);
   status($('detailStatus').textContent);
 }
}
$('readDetails').onclick=runDetails;
$('detailLimit').onchange=updateDetails;
