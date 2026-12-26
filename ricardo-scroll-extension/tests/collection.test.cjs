const {test}=require('node:test');
const assert=require('node:assert/strict');
const {fields,money,newCollection}=require('../collection');
const {inspectPage}=require('../navigation');
const title="Set für Werkstatt 230 V / 2 × 18V  2024";
function raw(id,details,properties={}){
  return {id,url:'https://www.ricardo.ch/fr/a/bon-outil-'+id+'/',title,text:title+'\n'+details,...properties};
}
test('Swiss currencies and separators, missing and ambiguous values',()=>{
 for(const [v,n] of [["CHF 12'500.50",12500.5],['1’200,00 CHF',1200],['1 800.–',1800],['39.-',39],['0.00',0],['12:35',null],['10 CHF à 20 CHF',null],['230 V',null],['',null],[undefined,null]])assert.equal(money(v),n);
});
test('mixed offer, no confusion with bid count, time, year or shipping',()=>{
 const a=fields(raw('9999999999',"D’occasion\n1’200.00\n(13 enchères)\n1'400.00\nAchat direct\nLivraison CHF 8.50\nDemain, 20:12\n(20h)"));
 assert.equal(a.price_chf,1200);assert.equal(a.buy_now_chf,1400);
 assert.equal(a.auction_price_chf,1200);assert.equal(a.bid_count,13);
 assert.equal(a.shipping_chf,8.5);assert.equal(a.condition_raw,'D’occasion');
 assert.equal(a.end_raw,'Demain, 20:12');assert.equal(a.title_raw,title);
});
test('compact bid and buy labels, free delivery and date',()=>{
 const a=fields(raw('1234567890','41.00(1 enchère)60.00 Achat direct\nLivraison gratuite\nSam 2 janv, 18:32'));
 assert.equal(a.auction_price_chf,41);assert.equal(a.buy_now_chf,60);assert.equal(a.shipping_chf,0);assert.equal(a.end_raw,'Sam 2 janv, 18:32');
});
test('direct purchase only or auction with zero bids',()=>{
 const d=fields(raw('1234567890','250.00\nAchat direct ou proposer un prix'));
 assert.equal(d.auction_price_chf,null);assert.equal(d.buy_now_chf,250);assert.equal(d.price_chf,250);
 const a=fields(raw('1234567890','20.00\n(0 enchère)'));
 assert.equal(a.bid_count,0);assert.equal(a.price_chf,20);assert.equal(a.buy_now_chf,null);
});
test('unknown price, no assumed free shipping or condition',()=>{
 const a=fields(raw('1234567890','Bosch 2024\n08:30\n230\nRetrait uniquement'));
 assert.equal(a.price_chf,null);assert.equal(a.shipping_chf,null);assert.equal(a.condition_raw,null);
 assert.equal(a.end_raw,null);assert.equal(a.shipping_raw,'Retrait uniquement');
});
test('title and truncation preserved, matching full alternative only',()=>{
 const a=fields({title:'Bohrmaschine…',alt:'MoneyGuard'});assert.equal(a.title_truncated,true);assert.equal(a.title_raw,'Bohrmaschine…');
 const b=fields({title:'Bohrmaschine…',alt:'Bohrmaschine TE 20'});assert.equal(b.title_raw,'Bohrmaschine TE 20');assert.equal(b.title_displayed,'Bohrmaschine…');assert.equal(b.title_truncated,false);assert.equal(b.title_source,'image_alt');
 assert.equal(fields({title:null}).title_truncated,null);
});
test('deduplicate across searches, repeated readings, partial data and invalid identifiers',()=>{
 const report={searches:[{name:'A'},{name:'B'}]},c=newCollection(report);
 const a=raw('1222222222','18.00\n(3 enchères)');
 c.add({cards:[a,a]},0,'time1');c.add({cards:[a]},0,'time2');
 c.add({cards:[raw(a.id,'19.00\n(4 enchères)'),raw('1333333333',''),{...a,id:'2222222'},{...a,url:'https://bad.test/fr/a/fake-1222222222/',id:'8888888888'}]},1,'time3');
 c.finish();assert.equal(report.articles.length,2);assert.equal(report.collection.duplicates_across_searches,1);
 assert.deepEqual(report.task_ids,['1222222222','1333333333']);assert.deepEqual(report.articles[0].search_indexes,[1,2]);
 assert.equal(report.articles[0].price_chf,19);assert.equal(report.articles[0].first_seen_at,'time1');
 assert.equal(report.collection.missing_price,1);assert.equal(report.searches[0].article_count,1);assert.equal(report.searches[1].article_count,2);
});
test('four favourites of 60 rendered cards, stable after a repeat and partial overlaps',()=>{
 const report={searches:['A','B','C','D'].map(name=>({name}))},c=newCollection(report);
 for(let i=0;i<4;i++){
   const cards=Array.from({length:60},(_,k)=>raw(String(1000000000+50*i+k),'44.00\n(2 enchères)'));
   for(let j=0;j<8;j++)c.add({cards},i,'now');
 }
 c.finish();assert.equal(report.articles.length,210);assert.equal(report.collection.duplicates_across_searches,30);
 assert.equal(report.category_groups.every(g=>g.task_ids.length===60),true);
 assert.equal(new Set(report.task_ids).size,210);
});
test('serialized chrome injection extracts ID, removes query parameters and preserves text without a loaded image',()=>{
 const url='https://ricardo.ch/fr/s/werkstatt/';
 const box={getBoundingClientRect:()=>({width:240,height:50})};
 const titleNode={...box,textContent:title,closest:()=>null,matches:s=>s==='.MuiTypography-body1',scrollWidth:250,clientWidth:240};
 const row={...box,href:'https://www.ricardo.ch/fr/a/test-id-1234567890/?tracking=123#demo',innerText:title+'\n55.00\n(5 enchères)',querySelectorAll:s=>s==='img[alt]'?[]:[titleNode]};
 const document={title:'Ricardo',body:{innerText:''},querySelector:()=>null,querySelectorAll:s=>s.startsWith('button,a')?[{...box,innerText:'Prix'}]:[row,{...row,href:'https://bad.test/fr/a/outil-1111111111/'}]};
 const vm=require('node:vm');
 const r=vm.runInNewContext('('+inspectPage.toString()+')("snapshot",0,url,"grid")',{document,url,location:new URL(url),URL,getComputedStyle:()=>({display:'block',visibility:'visible',getPropertyValue:()=> '2'})});
 assert.equal(r.cards.length,1);assert.equal(r.unresolved,1);assert.equal(r.cards[0].id,'1234567890');assert.equal(r.cards[0].url,'https://www.ricardo.ch/fr/a/test-id-1234567890/');
 assert.equal(r.cards[0].title,title);assert.equal(fields(r.cards[0]).price_chf,55);assert.equal(fields(r.cards[0]).title_clipped,true);
});
test('only Ricardo product thumbnails, no icons, credentials, tracking or external domains',()=>{
 const {photoUrl}=require('../collection');
 const src='https://img.ricardostatic.ch/images/abcdef/t_265x200/outil';
 assert.equal(photoUrl(src+'?campaign=a#x'),src);
 for(const url of ['https://img.ricardostatic.ch/icons/boost.svg','https://other.com/images/123/x','https://user@img.ricardostatic.ch/images/123/x','javascript:alert(1)',null])assert.equal(photoUrl(url),null);
});
test('later lazy-loaded photo is associated by article ID and retained until export',()=>{
 const report={searches:[{name:'A'}]},c=newCollection(report);
 const item=raw('1000000001','27.00\n(0 enchère)');
 const photo='https://img.ricardostatic.ch/images/abcdef/t_265x200/outil';
 for(const row of [item,{...item,photo},item])c.add({cards:[row]},0,'now');
 c.finish();assert.equal(report.articles.length,1);assert.equal(report.collection.with_photo,1);
 assert.equal(report.articles[0].photo_url,photo);
});
test('list mode with both a delivery fee and optional pickup address',()=>{
 const a=fields(raw('1234567890','33.00\nAchat direct\n9.50 Livraison\u00a0/\u00a0\nRetrait à 1000, Lausanne'));
 assert.equal(a.shipping_chf,9.5);assert.equal(a.pickup_raw,'Retrait à 1000, Lausanne');assert.equal(a.price_chf,33);
 const b=fields(raw('1234567890','12.00\n(0 enchère)\nRetrait à 1000, Lausanne'));
 assert.equal(b.shipping_chf,null);assert.equal(b.pickup_raw,'Retrait à 1000, Lausanne');
});
test('recover a title following Proche and preserve valid titles and raw text on replay',()=>{
 const {repairReport}=require('../collection');
 const a={title_raw:'Proche',card_text_raw:'Proche\n\n4x Livre 1974\n11.00\nAchat direct'};
 const b={title_raw:'Proche de chez vous',card_text_raw:'Proche de chez vous\n11.00'};
 const c={title_raw:'Proche',card_text_raw:'Proche\n11.00\nAchat direct'};
 const report=repairReport({articles:[a,b,c],collection:{}});
 assert.equal(report.corrected_titles,1);
 assert.equal(a.title_raw,'4x Livre 1974');assert.equal(a.title_source,'card_text_raw');
 assert.equal(b.title_raw,'Proche de chez vous');assert.equal(c.title_raw,'Proche');
 assert.equal(a.card_text_raw,'Proche\n\n4x Livre 1974\n11.00\nAchat direct');
 assert.equal(fields({title:'Proche',text:a.card_text_raw}).title_raw,a.title_raw);
});
test('badge and image label Proche cannot supersede the listing title',()=>{
 const vm=require('node:vm');
 const url='https://www.ricardo.ch/fr/s/test/';
 const box={getBoundingClientRect:()=>({width:40,height:20}),closest:()=>null};
 const nodes=['Proche','Titre réel'].map(textContent=>({...box,textContent,matches:()=>true}));
 const row={...box,href:'https://www.ricardo.ch/fr/a/outil-1234567890/',innerText:'Proche\n\nTitre réel\n5.00\nAchat direct',querySelectorAll:s=>s==='img[alt]'?[{alt:'Proche'}]:nodes};
 const document={title:'Ricardo',body:{innerText:''},querySelector:()=>null,querySelectorAll:s=>s.startsWith('button,a')?[{...box,innerText:'Prix'}]:[row]};
 const r=vm.runInNewContext('('+inspectPage.toString()+')("snapshot",0,url,"grid")',{document,url,location:new URL(url),URL,getComputedStyle:()=>({display:'block',visibility:'visible'})});
 assert.equal(r.cards[0].title,'Titre réel');assert.equal(r.cards[0].alt,null);
});
