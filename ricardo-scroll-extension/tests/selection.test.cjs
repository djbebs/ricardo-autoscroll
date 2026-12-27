const {test}=require('node:test'),assert=require('node:assert/strict');
const {evaluateOffer,shortlist}=require('../selection');
const offer={id:'1234567801',title_raw:'Korg SP 250',price_chf:20,auction_price_chf:20,buy_now_chf:80,shipping_chf:9.50};
test('both prices with postage and unknown shipping',()=>{
 const a=evaluateOffer(offer);
 assert.equal(a.candidate,true);assert.equal(a.bid_with_shipping_chf,29.50);
 assert.equal(a.direct_with_shipping_chf,89.50);
 const b=evaluateOffer({...offer,shipping_chf:null,pickup_raw:'Retrait à 1000, Lausanne'});
 assert.equal(b.delivered_chf,null);assert.ok(b.checks.some(c=>c.includes('Trajet')));
});
test('no presumed bargain from price, defective title or absent price',()=>{
 for(const row of [{title_raw:'Objet',price_chf:1},{...offer,title_raw:'Korg SP 250 defekt'},{...offer,price_chf:null}]){
   assert.equal(evaluateOffer(row).candidate,false);
 }
});
test('ranking preserves original inventory and IDs with identical titles',()=>{
 const report={articles:[{id:'1',title_raw:'Table',price_chf:1},{...offer},{...offer,id:'1234567802'}]};
 const result=shortlist(report);assert.equal(report.articles.length,3);
 assert.equal(result.market_verified,false);assert.deepEqual(result.ids,['1234567801','1234567802']);
 assert.equal(report.articles[0].id,'1');
});
