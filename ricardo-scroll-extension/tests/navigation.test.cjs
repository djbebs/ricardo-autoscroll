const {test}=require('node:test');
const assert=require('node:assert/strict');
const {isRicardo,safeShortcut,navigateVisible}=require('../navigation.js');
const manifest=require('../manifest.json');
test('manifest minimal',()=>{assert.equal(manifest.manifest_version,3);assert.equal(manifest.version,'0.2.0');assert.deepEqual(manifest.permissions,['activeTab','scripting','storage']);assert.equal(manifest.host_permissions,undefined);});
test('only official HTTPS Ricardo host',()=>{assert(isRicardo('https://www.ricardo.ch/fr/'));for(const u of ['http://www.ricardo.ch/','https://ricardo.ch.evil.test/','https://evil.test/?ricardo.ch','https://user:password@www.ricardo.ch/','https://ricardo.ch:444/'])assert(!isRicardo(u));});
test('shortcut safety',()=>{assert.equal(safeShortcut('https://www.ricardo.ch/fr/favorites?tab=searches'),'https://www.ricardo.ch/fr/favorites?tab=searches');for(const u of ['https://ricardo.ch/','https://ricardo.ch/fr/favorites?token=abc','https://ricardo.ch/login/favorites','https://ricardo.ch/fr/favorites#token=abc','https://evil.test/favorites'])assert.equal(safeShortcut(u),null);});
function fixture(items,{path='/fr/',title='',body='',challenge=false}={}){
 let clicked=[];const elements=items.map((item)=>({getAttribute(k){return item.attrs?.[k]||null;},innerText:item.text,disabled:!!item.disabled,href:item.href,getBoundingClientRect(){return {width:item.hidden?0:20,height:20};},matches(s){return item.tab&&s==='[role="tab"]';},closest(s){if(s==='a[href]')return item.href?this:null;if(s==='[role="tablist"]')return item.tab?this:null;if(s==='article,main,[role="main"]')return item.insideMain?this:null;return item.nav?this:null;},click(){clicked.push(item.text);}}));
 global.location={pathname:path,href:'https://www.ricardo.ch'+path};global.document={title,body:{innerText:body},querySelector:()=>challenge?{}:null,querySelectorAll:()=>elements};global.getComputedStyle=()=>({visibility:'visible',display:'block'});
 return {state:navigateVisible().state,clicked};
}
test('visible exact Favorites navigation',()=>assert.deepEqual(fixture([{text:'Favoris',nav:true}]),{state:'favorites',clicked:['Favoris']}));
test('saved searches tab',()=>assert.deepEqual(fixture([{text:'Recherches',tab:true}],{path:'/fr/favorites'}),{state:'search',clicked:['Recherches']}));
test('selected tab is not clicked',()=>assert.deepEqual(fixture([{text:'Recherches',tab:true,attrs:{'aria-selected':'true'}}]),{state:'arrived',clicked:[]}));
test('human challenge stops even if navigation exists',()=>assert.deepEqual(fixture([{text:'Favoris',nav:true}],{challenge:true}),{state:'manual',clicked:[]}));
test('ambiguous controls do not click',()=>assert.deepEqual(fixture([{text:'Favoris',nav:true},{text:'Favoris',nav:true}]),{state:'ambiguous',clicked:[]}));
test('listing hearts and external links not clicked',()=>{assert.deepEqual(fixture([{text:'Favoris',nav:false},{text:'Favoris',nav:true,href:'https://evil.test/'}]),{state:'missing',clicked:[]});});
test('hidden and generic search controls not clicked',()=>assert.deepEqual(fixture([{text:'Favoris',nav:true,hidden:true},{text:'Recherches',nav:true}]),{state:'missing',clicked:[]}));
