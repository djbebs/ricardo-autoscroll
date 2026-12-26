const {test}=require('node:test');const assert=require('node:assert/strict');const vm=require('node:vm');const fs=require('node:fs');const path=require('node:path');
const source=['navigation.js','collection.js','dashboard.js'].map(f=>fs.readFileSync(path.join(__dirname,'..',f),'utf8')).join('\n');
async function setup({challenge=false,stop=false,layoutFailure=false,layoutChallenge=false,lag=0,long=false,waitMode=null,delays=0,delayReason="tab_loading",abortWait=false,manualAtStart=false,focus=[]}={}){
 let now=100000,tabUrl='',offset=0,report=null,scrollCalls=0,updates=[],layoutCalls=[];const tasks=[{name:'A',url:'https://ricardo.ch/fr/s/a/'},{name:'B',url:'https://ricardo.ch/fr/s/b/'}];class VirtualDate extends Date{constructor(...a){super(...(a.length?a:[now]));}static now(){return now;}}
 const nodes={};const node=()=>({textContent:'',style:{},value:'',children:[],replaceChildren(...c){this.children=c;},append(...c){this.children.push(...c);},click(){}});
 const document={getElementById(id){if(!nodes[id])nodes[id]=node();return nodes[id];},createElement:node};document.getElementById('delay').value='10';document.getElementById('speed').value='300';
 let context;
 const chrome={tabs:{getCurrent:async()=>({id:2,active:true,windowId:4}),create:async({url})=>{tabUrl=url;return{id:1};},get:async()=>({id:1,url:tabUrl,active:true,windowId:4,status:'complete'}),update:async(id,{url,active})=>{if(active)focus.push(id);if(url){tabUrl=url;offset=0;updates.push(url);}},onRemoved:{addListener(){}}},scripting:{executeScript:async({args})=>{const [mode]=args;
 if(mode==='scrollStart'&&manualAtStart)return [{result:{state:'manual'}}];
 if(mode===waitMode && updates.length===2 && delays-->0){
   if(abortWait)nodes.stop.onclick();
   if(delayReason==='script_failed')throw new Error('temporary failure');
   return [{result:{state:'waiting',reason:delayReason}}];
 }
 if(mode==='layout'){layoutCalls.push(args[1]);return [{result:{state:layoutChallenge?'manual':layoutFailure?'unavailable':'requested'}}];}
 if(mode==='layoutCheck')return [{result:{state:'confirmed'}}];
 if(mode==='saved')return [{result:{state:'saved',entries:tasks}}];if(mode==='results')return [{result:{state:'results'}}];if(mode==='scrollStart'){offset=0;return [{result:{state:'ready',cards:[{id:'1234567890',url:'https://ricardo.ch/fr/a/outil-1234567890/',title:'Outil 18V',text:'Outil 18V\n20.00\n(1 enchère)'}]}}];}
 if(mode==='snapshot')return [{result:{state:'snapshot',cards:[]}}];if(mode==='scroll'){scrollCalls++;if(challenge&&scrollCalls===2)return [{result:{state:'manual'}}];now+=lag;const before=offset;offset=Math.min(long?10000:600,offset+args[1]);if(stop&&scrollCalls===1)nodes.stop.onclick();return [{result:{state:'scrolled',before,after:offset,viewport:400,height:1000,bottom:!long&&offset===600}}];}throw Error('Unexpected mode');}},storage:{local:{get:async()=>({}),set:async({lastScrollReport})=>{report=lastScrollReport;}}}};
 context=vm.createContext({document,chrome,URL,Date:VirtualDate,setTimeout:(fn,ms)=>{now+=ms;queueMicrotask(fn);},console});vm.runInContext(source,context);for(let i=0;i<100&&nodes.start.disabled;i++)await new Promise(setImmediate);assert.equal(nodes.total.textContent,2);assert.equal(nodes.start.disabled,false);await nodes.start.onclick();return {report,updates,scrollCalls,layoutCalls};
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
 assert.match(report.error,/scrollStart.*repères Ricardo absents/);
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
