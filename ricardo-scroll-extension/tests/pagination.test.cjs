const {test}=require('node:test'),assert=require('node:assert/strict'),vm=require('node:vm');
const {inspectPage}=require('../navigation');
function run({disabled=false,dialog=false,challenge=false,double=false,missing=false,url='https://www.ricardo.ch/fr/s/test/?price=50',requested=2,mode='nextPage',actual=url,active=1}={}){
 const box={getBoundingClientRect:()=>({width:36,height:36})},clicks=[];
 const button=(text,label,off=false)=>({...box,type:'button',textContent:text,disabled:off,getAttribute:k=>k==='aria-label'?label:null,closest:()=>null,classList:{contains:()=>false},click:()=>clicks.push(label)});
 const current=button(String(active),'page '+active), numeric=button('2','Go to page 2'), arrow=button('','Go to next page',disabled);
 const nav={...box,querySelectorAll:s=>s.includes('aria-current')?[current]:missing?[current,arrow]:[current,numeric,arrow]};
 const document={body:{innerText:''},title:'Ricardo',querySelector:()=>challenge?{}:null,querySelectorAll:s=>{
 if(s.startsWith('button,a'))return [{...box,innerText:'Prix'}];
 if(s.includes('dialog'))return dialog?[box]:[];
 if(s.startsWith('main nav'))return double?[nav,nav]:[nav];
 if(s.startsWith('main a'))return [{...box,href:'https://ricardo.ch/fr/a/tool-1234567890/'}];
 return [];
 }};
 const r=vm.runInNewContext('('+inspectPage.toString()+')(mode,requested,url)',{mode,requested,url,document,location:new URL(actual),URL,getComputedStyle:()=>({display:'block',visibility:'visible'})});
 return {r,clicks};
}
test('use exact next number or labelled arrow',()=>{
 assert.deepEqual(run().clicks,['Go to page 2']);assert.deepEqual(run({missing:true}).clicks,['Go to next page']);
});
test('no click on last page, ambiguity, dialog, challenge, wrong filters, unexpected number',()=>{
 for(const o of [{disabled:true},{double:true},{dialog:true},{challenge:true},{requested:3},{active:2},{actual:'https://ricardo.ch/fr/s/test/?price=25'}])assert.deepEqual(run(o).clicks,[]);
});
test('wait until both URL and current pagination button match',()=>{
 const url='https://ricardo.ch/fr/s/test/?price=50&page=2',mode='pageCheck';
 assert.equal(run({url,mode,actual:'https://ricardo.ch/fr/s/test/?price=50'}).r.state,'waiting');
 assert.equal(run({url,mode}).r.state,'waiting');
 const {r,clicks}=run({url,mode,active:2});assert.equal(r.ids[0],'1234567890');assert.deepEqual(clicks,[]);
});
