const {test}=require('node:test');
const assert=require('node:assert/strict');
const {inspectPage}=require('../navigation.js');
const url='https://www.ricardo.ch/fr/s/konvolut/';
function page({multiple=false,challenge=false,dialog=false,unsafe=false,chosen='grid'}={}){
 const box={getBoundingClientRect:()=>({width:20,height:20})};
 const calls=[];
 const icon=kind=>{
   const button={...box,type:'button',getAttribute:()=>null,closest:()=>unsafe?{}:null,
     click(){chosen=kind;calls.push(kind);}};
   return {...box,closest:()=>button,classList:{contains:key=>key==='MuiSvgIcon-colorPrimary'&&chosen===kind}};
 };
 const list=icon('list'),grid=icon('grid');
 const styles=new Map();
 const title={...box,textContent:'Titre exact avec référence longue 9001 XLR',
   closest:()=>null,style:{getPropertyValue:k=>styles.get(k),setProperty:(k,v)=>styles.set(k,v)}};
 const card={...box,href:'https://www.ricardo.ch/fr/a/test-1234567890/',querySelectorAll:s=>
   s==='img[alt]'?[{alt:title.textContent}]:[title]};
 global.location={href:url,pathname:new URL(url).pathname};
 global.document={body:{innerText:''},title:'Ricardo',scrollingElement:{scrollTop:0,clientHeight:700,scrollHeight:5000},
   querySelector:()=>challenge?{}:null,
   querySelectorAll:s=>{
     if(s.startsWith('button,a'))return [{...box,innerText:'Enregistrer la recherche'}];
     if(s.includes('view_list'))return multiple?[list,icon('list')]:[list];
     if(s.includes('view_grid'))return [grid];
     if(s.includes('dialog'))return dialog?[box]:[];
     if(s.startsWith('main a'))return [card];
     return [];
   }};
 global.getComputedStyle=()=>({visibility:'visible',display:'block'});
 return {calls,styles,title};
}
test('native view_list click is confirmed on next check and is idempotent',()=>{
 const {calls}=page();
 assert.equal(inspectPage('layout','list',url).state,'requested');
 assert.equal(inspectPage('layoutCheck','list',url).state,'confirmed');
 assert.equal(inspectPage('layout','list',url).state,'confirmed');
 assert.deepEqual(calls,['list']);
});
test('grid remains available and check never clicks',()=>{
 const {calls}=page({chosen:'list'});
 assert.equal(inspectPage('layoutCheck','grid',url).state,'pending');
 assert.equal(inspectPage('layout','grid',url).state,'requested');
 assert.deepEqual(calls,['grid']);
});
test('ambiguous, unsafe or blocked controls are left alone',()=>{
 for(const [settings,state] of [[{multiple:true},'ambiguous'],[{unsafe:true},'unavailable'],[{challenge:true},'manual'],[{dialog:true},'dialog']]){
   const {calls}=page(settings);
   assert.equal(inspectPage('layout','list',url).state,state);
   assert.deepEqual(calls,[]);
 }
});
test('layout respects saved filters and does not change a different search',()=>{
 const {calls}=page();
 assert.equal(inspectPage('layout','list',url+'?price=30').state,'unexpected');
 assert.deepEqual(calls,[]);
});
test('long title is unclamped without replacing its text or editing the grid',()=>{
 const {styles,title}=page();
 const original=title.textContent;
 inspectPage('scrollStart',0,url,'grid');
 assert.equal(styles.size,0);
 const r=inspectPage('scrollStart',0,url,'list');
 assert.equal(r.wrapped,1);
 assert.equal(styles.get('-webkit-line-clamp'),'none');
 assert.equal(styles.get('white-space'),'normal');
 assert.equal(styles.get('overflow-wrap'),'anywhere');
 assert.equal(title.textContent,original);
});
