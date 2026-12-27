const {test}=require('node:test');const assert=require('node:assert/strict');const vm=require('node:vm');const fs=require('node:fs');const path=require('node:path');
const source=['navigation.js','collection.js','selection.js','details.js','dashboard.js'].map(f=>fs.readFileSync(path.join(__dirname,'..',f),'utf8')).join('\n');
async function setup({detailLimit="",onDetail=null,challenge=false,stop=false,layoutFailure=false,layoutChallenge=false,lag=0,long=false,waitMode=null,delays=0,delayReason="tab_loading",abortWait=false,manualAtStart=false,maxPages=3,available=0,stale=false,verify=false,focus=[],loading=false,pending=false,missingUrl=false,stored=null,stopOnClose=false}={}){
 let now=100000,tabUrl='',offset=0,report=null,scrollCalls=0,updates=[],layoutCalls=[];const tasks=[{name:'A',url:'https://ricardo.ch/fr/s/a/'},{name:'B',url:'https://ricardo.ch/fr/s/b/'}];class VirtualDate extends Date{constructor(...a){super(...(a.length?a:[now]));}static now(){return now;}}
 const nodes={};const node=()=>({textContent:'',style:{},value:'',children:[],replaceChildren(...c){this.children=c;},append(...c){this.children.push(...c);},click(){}});
 const document={getElementById(id){if(!nodes[id])nodes[id]=node();return nodes[id];},createElement:node};document.getElementById('delay').value='10';document.getElementById('speed').value='300';
 document.getElementById('detailLimit').value=detailLimit;document.getElementById('pages').value=String(maxPages);
 let detailUrl,context,nextClicks=0,checks=0;
 const chrome={tabs:{getCurrent:async()=>({id:2,active:true,windowId:4}),create:async({url})=>{if(new URL(url).pathname.startsWith('/fr/a/')){detailUrl=url;return{id:3};}tabUrl=url;return{id:1};},get:async id=>id===3?{id,url:detailUrl,status:"complete"}:({id:1,url:missingUrl&&scrollCalls?undefined:tabUrl,active:true,windowId:4,status:loading&&scrollCalls?'loading':'complete',pendingUrl:pending&&scrollCalls?'https://ricardo.ch/fr/s/other/':undefined}),update:async(id,{url,active})=>{if(active)focus.push(id);if(url){if(id===3)detailUrl=url;else tabUrl=url;offset=0;updates.push(url);}},onRemoved:{addListener(fn){this.close=fn;}}},scripting:{executeScript:async({args})=>{const [mode]=args;
 if(onDetail&&/^\d+$/.test(mode))return [{result:onDetail(mode,nodes)}];
 if(available){
  const page=Number(new URL(tabUrl).searchParams.get('page')||1);
  const ids=['1234567890',String(1234568000+updates.length*10+page)];
  if(mode==='snapshot')return [{result:{state:'snapshot',cards:[],pagination:{status:page<available?'next':'last',page}}}];
  if(mode==='nextPage'){
    nextClicks++;checks=0;
    const next=new URL(tabUrl);next.searchParams.set('page',String(page+1));tabUrl=next.href;
    return [{result:{state:'requested'}}];
  }
  if(mode==='pageCheck'){
    if(verify)return [{result:{state:'manual'}}];
    checks++;
    return [{result:{state:'page',page,ids:checks===1?[]:stale?ids.slice(0,1):ids}}];
  }
  if(mode==='scrollStart'){
    offset=0;
    return [{result:{state:'ready',cards:ids.map(id=>({id,url:'https://ricardo.ch/fr/a/test-'+id+'/',title:'Korg SP 250',text:'Korg SP 250\n20.00\n(0 enchère)'}))}}];
  }
 }
 if(mode==='scrollStart'&&manualAtStart)return [{result:{state:'manual'}}];
 if(mode===waitMode && updates.length===2 && delays-->0){
   if(abortWait)nodes.stop.onclick();
   if(delayReason==='script_failed')throw new Error('temporary failure');
   return [{result:{state:'waiting',reason:delayReason}}];
 }
 if(mode==='layout'){layoutCalls.push(args[1]);return [{result:{state:layoutChallenge?'manual':layoutFailure?'unavailable':'requested'}}];}
 if(mode==='layoutCheck')return [{result:{state:'confirmed'}}];
 if(mode==='saved')return [{result:{state:'saved',entries:tasks}}];if(mode==='results')return [{result:{state:'results'}}];if(mode==='scrollStart'){offset=0;return [{result:{state:'ready',cards:[{id:'1234567890',url:'https://ricardo.ch/fr/a/outil-1234567890/',title:'Outil 18V',text:'Outil 18V\n20.00\n(1 enchère)'}]}}];}
 if(mode==='snapshot')return [{result:{state:'snapshot',cards:[]}}];if(mode==='scroll'){scrollCalls++;if(challenge&&scrollCalls===2)return [{result:{state:'manual'}}];now+=lag;const before=offset;offset=Math.min(long?10000:600,offset+args[1]);if(stopOnClose&&scrollCalls===1)chrome.tabs.onRemoved.close(1);if(stop&&scrollCalls===1)nodes.stop.onclick();return [{result:{state:'scrolled',before,after:offset,viewport:400,height:1000,bottom:!long&&offset===600}}];}throw Error('Unexpected mode');}},storage:{local:{get:async()=>({lastScrollReport:stored}),set:async({lastScrollReport})=>{report=lastScrollReport;}}}};
 context=vm.createContext({document,chrome,URL,Date:VirtualDate,setTimeout:(fn,ms)=>{now+=ms;queueMicrotask(fn);},console});vm.runInContext(source,context);for(let i=0;i<100&&nodes.start.disabled;i++)await new Promise(setImmediate);assert.equal(nodes.total.textContent,2);assert.equal(nodes.start.disabled,false);if(!stored)await nodes.start.onclick();return {report,updates,scrollCalls,layoutCalls,nodes,nextClicks};
}
test('controller opens and scrolls every detected search, including final search',async()=>{const {report,updates}=await setup();assert.equal(updates.length,2);assert.equal(report.completed,2);assert.equal(report.opened,2);assert.equal(report.status,'Terminée');assert.equal(report.searches[0].distance_px,600);assert.equal(report.searches[1].distance_px,600);assert.equal(report.searches[1].end_reason,'page_end');});
test('controller stops at challenge without opening next search',async()=>{const {report,updates}=await setup({challenge:true});assert.equal(updates.length,1);assert.equal(report.opened,1);assert.equal(report.completed,0);assert.equal(report.status,'Interrompue');assert.match(report.error,/vérification humaine/);});
test('controller honors stop and does not open next search',async()=>{const {report,updates}=await setup({stop:true});assert.equal(updates.length,1);assert.equal(report.completed,0);assert.equal(report.status,'Arrêt manuel');});
test('controller selects the list once for every search',async()=>{
 const {report,layoutCalls}=await setup();
 assert.deepEqual(layoutCalls,['list','list']);
 assert.equal(report.layout,'list');
 assert(report.searches.every(e=>e.layout_status==='confirmed'));
});
test('missing switch produces explicit warnings and keeps V0.4 scrolling',async()=>{
 const {report}=await setup({layoutFailure:true});
 assert.equal(report.completed,2);
 assert(report.searches.every(e=>e.layout_status==='unconfirmed'&&!e.layout_clicked));
});
test('challenge before changing view stops scrolling',async()=>{
 const {report,scrollCalls,updates}=await setup({layoutChallenge:true});
 assert.equal(report.completed,0);assert.equal(updates.length,1);assert.equal(scrollCalls,0);
});
test('report includes a single offer in both categories',async()=>{
 const {report}=await setup();
 assert.equal(report.task_ids.length,1);
 assert.equal(report.articles[0].auction_price_chf,20);
 assert.equal(report.collection.duplicates_across_searches,1);
 assert.equal(report.category_groups[1].task_ids[0],'1234567890');
});
test('interrupted runs preserve only observed cards in the final export',async()=>{
 for(const options of [{challenge:true},{stop:true}]){
   const {report}=await setup(options);
   assert.equal(report.articles.length,1);
   assert.equal(report.articles[0].title_raw,'Outil 18V');
   assert.equal(report.category_groups[1].task_ids.length,0);
   assert.equal(report.searches[0].status,'Interrompue');
 }
});
test('400 ms injected script cost does not reduce target distance over 10 s',async()=>{
 const {report}=await setup({long:true,lag:400});
 for(const search of report.searches){
   assert.equal(search.distance_px,3000);
   assert.equal(search.scroll_elapsed_s,10);
   assert.equal(search.actual_px_s,300);
   assert.equal(search.end_reason,'duration_limit');
 }
});
test('a brief reload after layout confirmation is retried without reopening the search',async()=>{
 const focus=[];
 const {report,updates,layoutCalls}=await setup({waitMode:'scrollStart',delays:2,focus});
 assert.equal(report.completed,2);
 assert.equal(updates.length,2);assert.equal(layoutCalls.length,2);
 assert.equal(report.searches[1].read_delays.length,2);
 assert.equal(report.searches[1].read_delays[0].reason,'tab_loading');
 assert.deepEqual(focus,[1,2]);
});
test('transient failures mid-scroll and at final read recover',async()=>{
 for(const waitMode of ['scroll','snapshot']){
   const {report}=await setup({waitMode,delays:1,delayReason:'script_failed'});
   assert.equal(report.completed,2);
   assert.equal(report.searches[1].read_delays[0].reason,'script_failed');
 }
});
test('persistent failure times out with diagnostic and retains previous articles',async()=>{
 const {report}=await setup({waitMode:'scrollStart',delays:100,delayReason:'no_marker'});
 assert.equal(report.completed,1);assert.equal(report.articles.length,1);
 assert.equal(report.searches[1].read_delays.length,17);
 assert.match(report.error,/début du défilement.*repères Ricardo absents/);
 assert.equal(report.searches[1].error_phase,'scrollStart');
 assert.equal(report.searches[1].error_code,'no_marker');
 assert.equal(report.status,'Interrompue');
});
test('stop interrupts retry and manual verification never retries',async()=>{
 const {report}=await setup({waitMode:'scrollStart',delays:8,abortWait:true});
 assert.equal(report.status,'Arrêt manuel');
 const focus=[];
 const manual=await setup({manualAtStart:true,focus});
 assert.equal(manual.updates.length,1);
 assert.equal(manual.report.searches[0].read_delays,undefined);
 assert.match(manual.report.error,/vérification humaine/);
 assert.deepEqual(focus,[1]);
});
test('Chrome loading on an already readable search does not block the next scroll',async()=>{
 const {report,nodes}=await setup({loading:true});
 assert.equal(report.completed,2);
 assert.ok(report.searches[0].reads_while_loading>0);
 assert.equal(nodes.interruption.hidden,true);
 assert.equal(report.searches[0].read_delays,undefined);
});
test('uncommitted navigation and absent URL block scrolling and explain the stop',async()=>{
 for(const [options,code,label] of [[{pending:true},'navigation',/changement de page/],[{missingUrl:true},'no_url',/adresse de l’onglet/]]){
   const {report,nodes,scrollCalls}=await setup(options);
   assert.equal(scrollCalls,1);assert.equal(report.searches[0].error_code,code);
   assert.equal(report.searches[0].wait_s,12);
   assert.equal(nodes.interruption.hidden,false);
   assert.match(nodes.stopHeading.textContent,/interrompue · A/);
   assert.match(nodes.stopReason.textContent,label);
   assert.match(nodes.list.children[0].children[2].textContent,label);
   assert.match(nodes.stopAction.textContent,/1 annonce conservée/);
   const restored=await setup({stored:report});
   assert.equal(restored.nodes.stopReason.textContent,nodes.stopReason.textContent);
 }
});
test('0.5.1 loading interruption stays readable after restoring and detecting favourites',async()=>{
 const {report}=await setup({waitMode:'scroll',delays:100});
 report.version='0.5.1';
 report.error='B · scroll · onglet en chargement après plusieurs essais. Les annonces déjà lues sont conservées.';
 delete report.searches[1].error;
 const {nodes}=await setup({stored:report});
 assert.match(nodes.stopReason.textContent,/signalait un chargement/);
 assert.match(nodes.stopHeading.textContent,/· B/);
 assert.equal(nodes.interruption.hidden,false);
});
test('human verification is still detected on a loading tab, with the reason shown',async()=>{
 const {nodes,scrollCalls,report}=await setup({loading:true,challenge:true});
 assert.equal(scrollCalls,2);assert.equal(report.completed,0);
 assert.match(nodes.stopReason.textContent,/vérification humaine/);
 assert.match(nodes.stopAction.textContent,/Termine la vérification/);
});
test('closing Ricardo is distinguished from pressing Stop',async()=>{
 const closed=await setup({stopOnClose:true});
 assert.match(closed.nodes.stopReason.textContent,/fermé/);
 assert.equal(closed.report.searches[0].error_code,'tab_closed');
 const manual=await setup({stop:true});
 assert.equal(manual.nodes.stopHeading.textContent,'Arrêt manuel · A · page 1');
 assert.match(manual.nodes.stopReason.textContent,/demandé/);
});
test('three simulated pages per search group including temporary empty results and shared offers',async()=>{
 const {report,nextClicks,nodes}=await setup({available:3});
 assert.equal(report.status,'Terminée');assert.equal(nextClicks,4);assert.equal(report.pages_completed,6);
 assert.equal(report.articles.length,7);assert.equal(report.shortlist.count,7);
 assert.equal(report.collection.duplicates_across_pages,4);assert.equal(report.collection.duplicates_across_searches,1);
 assert.equal(report.searches[0].article_count,4);assert.equal(report.searches[1].pagination_end,'last');
 assert.equal(report.articles[0].pages_by_search[1].join(','),'1,2,3');
 assert.equal(nodes.cards.children.length,7);
});
test('page setting bounds clicks and an earlier last page is respected',async()=>{
 for(const [available,maxPages,n] of [[2,3,2],[7,3,3],[5,1,1]]){
  const {report,nextClicks}=await setup({available,maxPages});
  assert.equal(report.pages_completed,n*2);assert.equal(nextClicks,2*(n-1));
  assert.equal(report.searches[0].pagination_end,available<=maxPages?'last':'limit');
 }
});
test('stale cards and human verification on page two never trigger another click',async()=>{
 for(const o of [{stale:true},{verify:true}]){
   const {report,nextClicks}=await setup({available:3,...o});
   assert.equal(nextClicks,1);assert.equal(report.pages_completed,1);
   assert.equal(report.articles.length,2);assert.equal(report.searches[0].error_page,2);
   assert.equal(report.status,'Interrompue');
   assert.match(report.error,o.stale?/aucune nouvelle annonce/:/vérification humaine/);
 }
});
const samplePage={state:'read',title:'Korg SP 250',block:"État\nD’occasion\nSans chargeur\nLivraison & Paiement\nColis, CHF 9.00"};
test('automatic run only after success, one detail per ID, respects cap, continues on request',async()=>{
 const ids=new Set();
 const {report,nodes}=await setup({available:3,detailLimit:'5',onDetail:id=>{ids.add(id);return samplePage;}});
 assert.equal(report.shortlist.count,7);
 assert.equal(report.detail_run.read,5);assert.equal(ids.size,5);
 assert.equal(report.articles.filter(a=>a.detail).length,5);
 assert.match(nodes.detailStatus.textContent,/5 \/ 7/);
 await nodes.readDetails.onclick();
 assert.equal(report.detail_run.read,2);assert.equal(ids.size,7);
 assert.equal(nodes.readDetails.disabled,true);
 assert.equal(report.articles[0].detail.description_raw,'Sans chargeur');
 assert.equal(report.status,'Terminée');
});
test('stop at CAPTCHA after first detail, restore v0.6 without rescanning, skip the first ID',async()=>{
 const {report}=await setup({available:1});
 report.version='0.6.0';
 const first=report.shortlist.ids[0];
 const {nodes}=await setup({stored:report,detailLimit:'all',onDetail:id=>id===first?samplePage:{state:'manual'}});
 assert(!report.detail_run);
 await nodes.readDetails.onclick();
 assert.equal(report.detail_run.read,1);
 assert.match(nodes.detailStatus.textContent,/vérification humaine/);
 assert.equal(report.detail_run.current_id,report.shortlist.ids[1]);
 assert.equal(report.status,'Terminée');
 const ids=new Set();
 const resumed=await setup({stored:report,detailLimit:'all',onDetail:id=>{ids.add(id);return samplePage;}});
 await resumed.nodes.readDetails.onclick();
 assert(!ids.has(first));assert.equal(ids.size,2);
 assert.equal(report.version,'0.6.0');assert.equal(report.detail_run.version,'0.7.1');
});
test('late verification before next navigation stops in the same tab',async()=>{
 let reads=0;
 const {report,updates}=await setup({available:1,detailLimit:'all',onDetail:()=>++reads===3?{state:'manual'}:samplePage});
 assert.equal(report.detail_run.read,1);
 assert.match(report.detail_run.error,/humaine/);
 assert.equal(updates.filter(url=>url.includes('/a/test-')).length,0);
});
test('manual stop while checking a detail prevents further navigation',async()=>{
 const {report}=await setup({available:1,detailLimit:'10',onDetail:(_id,nodes)=>{nodes.stop.onclick();return samplePage;}});
 assert.equal(report.detail_run.status,'Arrêt manuel');assert.equal(report.detail_run.read,0);
});
test('timeout shows cause and keeps previous search results',async()=>{
 const {report,nodes}=await setup({available:1,detailLimit:'all',onDetail:()=>({state:'waiting'})});
 assert.match(nodes.detailStatus.textContent,/20 s/);assert.equal(report.articles.length,3);
 assert.equal(report.detail_run.read,0);assert.equal(report.detail_run.status,'Lecture interrompue');
});
test('disabled or interrupted search never triggers a detail navigation',async()=>{
 for(const options of [{available:1,detailLimit:'0'},{available:1,challenge:true,detailLimit:'all'}]){
   const {report}=await setup({...options,onDetail:()=>{throw Error('should never be called');}});
   assert(!report.detail_run);
 }
});
test('favorite counts include shared listings once, combined view is unique',async()=>{
 const {nodes,report}=await setup({available:1});
 assert.deepEqual(nodes.favorite.children.map(n=>n.textContent),['Toutes les recherches (3)','A (2)','B (2)']);
 const shared=report.articles.find(a=>a.search_indexes.length===2);
 for(const selection of ['1','2','']){
   nodes.favorite.value=selection;nodes.favorite.onchange();
   assert.equal(nodes.cards.children.length,selection?2:3);
   assert.equal(nodes.cards.children.filter(row=>row.children[1].children[1].textContent.includes(shared.id)).length,1);
 }
 assert.equal(report.articles.length,3);
});
test('filter intersects text, scope, shipping and pickup with one-based report indexes',async()=>{
 const {report}=await setup({available:1});
 const single=report.articles.find(a=>a.search_indexes.join()==='2');
 single.shipping_chf=0;single.pickup_raw='Retrait';single.title_raw='Test';
 report.version='0.7.0';report.searches[1].name='Mon favori';
 const {nodes}=await setup({stored:report});
 nodes.favorite.value='2';nodes.favorite.onchange();
 nodes.filter.value=single.id;nodes.filter.oninput();
 assert.equal(nodes.cards.children.length,0);
 nodes.scope.value='all';nodes.scope.onchange();
 assert.equal(nodes.count.textContent,'1 annonce');
 assert.equal(nodes.favorite.children[2].textContent,'Mon favori (1)');
 for(const ship of ['delivery','pickup']){
   nodes.shipping.value=ship;nodes.shipping.onchange();
   assert.equal(nodes.cards.children.length,1);
 }
 nodes.favorite.value='1';nodes.favorite.onchange();
 assert.equal(nodes.cards.children.length,0);
 assert.match(nodes.count.textContent,/Aucun résultat/);
});
test('reading keeps favorite filter and processes the full shortlist, new scan resets filter',async()=>{
 const {nodes,report}=await setup({available:1,detailLimit:'0',onDetail:()=>samplePage});
 nodes.favorite.value='1';nodes.scope.value='read';nodes.favorite.onchange();
 assert.equal(nodes.cards.children.length,0);
 nodes.detailLimit.value='all';nodes.detailLimit.onchange();
 await nodes.readDetails.onclick();
 assert.equal(report.detail_run.read,3);
 assert.equal(nodes.favorite.value,'1');assert.equal(nodes.scope.value,'read');
 assert.equal(nodes.cards.children.length,2);
 nodes.detailLimit.value='0';await nodes.start.onclick();
 assert.equal(nodes.favorite.value,'');assert.equal(nodes.cards.children.length,3);
});
