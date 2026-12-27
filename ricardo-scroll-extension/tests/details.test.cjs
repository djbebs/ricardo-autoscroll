const {test}=require('node:test');
const assert=require('node:assert/strict');
const vm=require('node:vm'),fs=require('node:fs'),path=require('node:path');
const src=['navigation','collection','details'].map(f=>fs.readFileSync(path.join(__dirname,'..',f+'.js'),'utf8')).join('\n');
const id='1234567890',href='https://www.ricardo.ch/fr/a/outil-'+id+'/';
const card={id,auction_price_chf:10,buy_now_chf:55,shipping_chf:12};
const title='Perceuse A 123', block="Prix de départ de l’enchère\n25.50\nPrix d'achat direct\n60.00\nLivraison\nVendeur\nMarque\nAtelier\nModèle\nA 123\nÉtat\nD’occasion\nNicht getestet.\nOhne Akku. CHF 125.00\nLivraison & Paiement\nLivraison\nColis courrier B, CHF 9.00\nRetrait par l’acheteur à\n1000 Lausanne\n, CHF 0.00";
function ctx(text=title+'\n'+block+'\nMode de paiement\nVendeur\nDonnées à exclure'){
 const document={title,body:{innerText:text},querySelector:()=>null,querySelectorAll:s=>s==='h1'?[{innerText:title,getBoundingClientRect:()=>({height:30})}]:[]};
 const c=vm.createContext({URL,document,location:{href},getComputedStyle:()=>({visibility:'visible'})});
 vm.runInContext(src,c);return c;
}
test('only exact Ricardo product URLs survive, remove query and fragment',()=>{
 const c=ctx();
 assert.equal(c.offerURL(href+'?tracking=x#abc',id),href);
 for(const wrong of [href.replace('https','http'),href.replace('.ch/','.ch.evil.test/'),href.replace('/a/','/s/'),href.replace(id,'1234567891'),href.replace('www.','user@www.')]) {
   assert.equal(c.offerURL(wrong,id),null);c.location.href=wrong;assert.equal(c.inspectOffer(id).state,'unexpected');
 }
});
test('visible article only, separate prices, postage and collection, no charge for invented travel',()=>{
 const c=ctx(),page=c.inspectOffer(id);assert.equal(page.state,'read');
 assert(!page.block.includes('Données à exclure'));
 const d=c.parseOffer(page,card);
 assert.equal(d.brand_raw,'Atelier');assert.equal(d.model_raw,'A 123');assert.equal(d.condition_raw,'D’occasion');
 assert.equal(d.description_raw,'Nicht getestet.\nOhne Akku. CHF 125.00');
 assert.equal(d.options.length,2);assert.equal(d.options[0].bid_subtotal_chf,34.5);
 assert.equal(d.options[0].direct_subtotal_chf,69);
 assert.equal(d.options[1].kind,'pickup');assert.equal(d.options[1].fee_chf,0);
 assert.equal(d.options[1].bid_subtotal_chf,null);
 assert.match(d.flags.join(','),/Fonctionnement.*Équipement.*trajet.*Port différent/);
});
test('unknown delivery stays unknown, zero pickup never becomes free postage',()=>{
 const c=ctx();
 for(const [label,type,amount] of [['Retrait à Nyon, CHF 0.00','pickup',0],['Colis à convenir','shipping',null],['Colis A, CHF 0.00','shipping',0],['Sur demande','other',null]]){
   const d=c.parseOffer({title,block:'État\nNeuf\nLivraison & Paiement\n'+label},card);
   assert.equal(d.description_raw,null);
   assert.equal(d.options[0].kind,type);
   assert.equal(d.options[0].fee_chf,amount);
   assert.equal(d.options[0].bid_subtotal_chf,type==='shipping'&&amount===0?10:null);
 }
});
test('do not price sold or unrecognised pages, or borrow price from description',()=>{
 const c=ctx();
 assert.equal(c.parseOffer({title,block:'Annonce illisible'},card),null);
 const d=c.parseOffer({title,block:'Prix de vente\n150.00\nÉtat\nNeuf\nDescription\nObjet\nLivraison & Paiement\nColis, CHF 5.50'},card);
 assert.equal(d.possibly_ended,true);assert.equal(d.options[0].bid_subtotal_chf,null);assert.equal(d.description_raw,'Objet');
});
test('manual checks block collection without a click or reading a product',()=>{
 for(const text of ['One more step to access our website.', 'Completing the CAPTCHA proves that you are human','Vérification de sécurité']){
   const c=ctx(text);assert.equal(c.inspectOffer(id).state,'manual');assert.equal(c.inspectPage('results').state,'manual');
 }
 const c=ctx();c.document.querySelector=()=>({});assert.equal(c.inspectOffer(id).state,'manual');
 assert.equal(ctx(title).inspectOffer(id).state,'waiting');
});
test('no delivery amount inferred from an adjacent pickup',()=>{
 const c=ctx();
 const d=c.parseOffer({title,block:'État\nNeuf\nLivraison & Paiement\nEnvoi à convenir\nRetrait par l’acheteur à 1000 Lausanne, CHF 0.00'},card);
 assert.equal(d.options.length,2);assert.equal(d.options[0].fee_chf,null);assert.equal(d.options[1].kind,'pickup');
 assert.equal(d.options[1].bid_subtotal_chf,null);
});
test('keep separate provenance for search and item prices',()=>{
 const c=ctx();
 const d=c.parseOffer({title,block:'Enchère actuelle\n1’234.50\nÉtat\nNeuf\nLivraison & Paiement\nColis B, CHF 5.00'},card);
 assert.equal(d.bid_source,'detail');assert.equal(d.direct_source,'search');
 assert.equal(d.options[0].bid_subtotal_chf,1239.5);assert.equal(d.options[0].direct_subtotal_chf,60);
});
