const {test}=require('node:test');const assert=require('node:assert/strict');const vm=require('node:vm');const fs=require('node:fs');const path=require('node:path');
const source=['navigation.js','dashboard.js'].map(f=>fs.readFileSync(path.join(__dirname,'..',f),'utf8')).join('\n');
async function setup({challenge=false,stop=false,layoutFailure=false,layoutChallenge=false}={}){
 let now=100000,tabUrl='',offset=0,report=null,scrollCalls=0,updates=[],layoutCalls=[];const tasks=[{name:'A',url:'https://ricardo.ch/fr/s/a/'},{name:'B',url:'https://ricardo.ch/fr/s/b/'}];class VirtualDate extends Date{constructor(...a){super(...(a.length?a:[now]));}static now(){return now;}}
 const nodes={};const node=()=>({textContent:'',style:{},value:'',children:[],replaceChildren(...c){this.children=c;},append(...c){this.children.push(...c);},click(){}});
 const document={getElementById(id){if(!nodes[id])nodes[id]=node();return nodes[id];},createElement:node};document.getElementById('delay').value='10';document.getElementById('speed').value='300';
 let context;
 const chrome={tabs:{create:async({url})=>{tabUrl=url;return{id:1};},get:async()=>({id:1,url:tabUrl,status:'complete'}),update:async(id,{url})=>{if(url){tabUrl=url;offset=0;updates.push(url);}},onRemoved:{addListener(){}}},scripting:{executeScript:async({args})=>{const [mode]=args;
 if(mode==='layout'){layoutCalls.push(args[1]);return [{result:{state:layoutChallenge?'manual':layoutFailure?'unavailable':'requested'}}];}
 if(mode==='layoutCheck')return [{result:{state:'confirmed'}}];
 if(mode==='saved')return [{result:{state:'saved',entries:tasks}}];if(mode==='results')return [{result:{state:'results'}}];if(mode==='scrollStart'){offset=0;return [{result:{state:'ready'}}];}if(mode==='scroll'){scrollCalls++;if(challenge&&scrollCalls===2)return [{result:{state:'manual'}}];const before=offset;offset=Math.min(600,offset+300);if(stop&&scrollCalls===1)nodes.stop.onclick();return [{result:{state:'scrolled',before,after:offset,viewport:400,height:1000,bottom:offset===600}}];}throw Error('Unexpected mode');}},storage:{local:{get:async()=>({}),set:async({lastScrollReport})=>{report=lastScrollReport;}}}};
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
