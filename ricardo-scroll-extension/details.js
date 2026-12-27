'use strict';

// Item navigation is strictly limited to the links seen in the search results.
function offerURL(value,id){
 if(!isRicardo(value))return null;
 const u=new URL(value);
 if(u.pathname.match(/^\/(?:fr|de|it|en)\/a\/[^/]+-(\d{6,14})\/?$/)?.[1]!==String(id))return null;
 return u.origin+u.pathname;
}

// Runs in Chrome's isolated world. Only return the visible item section.
function inspectOffer(id){
 const u=new URL(location.href);
 if(!['https://ricardo.ch','https://www.ricardo.ch'].includes(u.origin)||u.username||u.password||
     u.pathname.match(/^\/(?:fr|de|it|en)\/a\/[^/]+-(\d{6,14})\/?$/)?.[1]!==String(id))return {state:'unexpected'};
 const text=document.body?.innerText||'';
 const head=document.title+' '+text.slice(0,1700);
 if(/captcha|one more step to access|verify (that )?you are human|human verification|vérifiez que vous êtes humain|vérification (humaine|de sécurité)|sicherheitsüberprüfung|just a moment|access denied|accès refusé|too many requests|unusual traffic|checking your browser|robot check/i.test(head)||
    document.querySelector('input[type=password],iframe[src*="captcha"],iframe[src*="challenges.cloudflare.com"]'))return {state:'manual'};
 const visible=e=>e.getBoundingClientRect().height>0&&getComputedStyle(e).visibility==='visible';
 if([...document.querySelectorAll('dialog[open],[role="dialog"][aria-modal="true"]')].some(visible))return {state:'dialog'};
 const title=[...document.querySelectorAll('h1')].find(visible)?.innerText.trim();
 if(!title||!text.includes(title))return {state:'waiting'};
 const block=text.slice(text.indexOf(title)+title.length);
 const end=block.search(/\n\s*(?:modes? de paiement|moyens de paiement(?: avec protection\+)?|zahlungsart(?:en)?|payment methods?|modalità di pagamento)\s*(?:\n|$)/i);
 if(end<0||end>50000)return {state:'waiting'};
 return {state:'read',title,block:block.slice(0,end)};
}

function parseOffer(page,card){
 const lines=page.block.split(/\n/).map(s=>s.replace(/[\t\u00a0\u202f]/g,' ').trim()).filter(Boolean);
 const section=lines.findIndex(s=>/^(livraison\s*(&|et)\s*paiement|lieferung\s*(&|und)\s*zahlung|shipping\s*(&|and)\s*payment|consegna\s*(&|e)\s*pagamento)$/i.test(s));
 if(section<0)return null;
 const before=lines.slice(0,section);
 const pos=re=>before.findIndex(s=>re.test(s));
 const label=pos(/^(?:état|zustand|condition|stato)\s*:?$/i);
 const heading=pos(/^(description(?: de l.article)?|beschreibung|descrizione)$/i);
 const first=heading>=0&&(label<0||heading===label+2)?heading+1:label>=0?label+2:before.length;
 const attr=(re)=>{
   const i=pos(re);
   return i>=0&&i+1<first&&before[i+1]?.length<=150?before[i+1]:null;
 };
 const condition=attr(/^(?:état|zustand|condition|stato)\s*:?$/i);
 const raw=before.slice(first).join('\n').trim();
 const desc=raw.slice(0,16000)||null;
 const shipping=lines.slice(section+1).filter(s=>!/^(livraison|lieferung|shipping|consegna)$/i.test(s))
    .join(' ').replace(/\s+,/g,',').trim();
 const choices=[];
 // Split at each explicit fee. Never use an amount from the seller's prose.
 const parts=shipping.replace(/\s+(?=retrait par l.acheteur|abholung durch|ritiro da parte)/gi,'\n').replace(/(CHF\s*\d+(?:[.,](?:\d{2}|[-–]))?)(?=\s)/gi,'$1\n').split('\n');
 const offerPrice=re=>{
   const i=pos(re);
   return i>=0&&i<first?money(before[i+1]):null;
 };
 const bid=offerPrice(/^(prix de départ(?: de l.enchère)?|enchère actuelle|enchère en cours|offre actuelle|prix actuel|startpreis|aktuelles gebot|current bid)$/i);
 const direct=offerPrice(/^(prix d.achat direct|sofort.?kaufpreis|buy now price)$/i);
 const sold=pos(/^(prix de vente|vendu|article vendu|verkauft|verkaufspreis|sold)$/i);
 const ended=sold>=0&&sold<first||/^(?:article terminé|enchère terminée|angebot beendet|listing ended)$/im.test(before.slice(0,4).join('\n'));
 const total=(price,fee)=>Number.isFinite(price)&&Number.isFinite(fee)&&!ended?Math.round((price+fee)*100)/100:null;
 for(const piece of parts){
   const line=piece.trim();
   if(!line)continue;
   const pickup=/^(?:retrait|abholung|selbstabholung|pick.?up|ritiro)\b/i.test(line);
   const post=/^(?:colis|lettre|courrier|livraison|envoi|autre mode d.envoi|paket|brief|versand|lieferung|shipping|delivery|spedizione|pacco|posta|postpac|postexpress)\b/i.test(line);
   const kind=pickup?'pickup':post&&!/retrait|abholung|ritiro|pick.?up/i.test(line)?'shipping':'other';
   const fee=money(line.match(/CHF\s*\d+(?:[.,](?:\d{2}|[-–]))?$/i)?.[0]);
   const b=bid??card.auction_price_chf,d=direct??card.buy_now_chf;
   choices.push({kind,text:line,fee_chf:fee,
     bid_subtotal_chf:kind==='shipping'?total(b,fee):null,
     direct_subtotal_chf:kind==='shipping'?total(d,fee):null});
 }
 if(!condition&&!desc&&!choices.length&&!ended)return null;
 const priceSource=(now,prior)=>ended?null:now!=null?'detail':prior!=null?'search':null;
 const flags=[];
 const content=[page.title,condition,desc].join(' ');
 if(/non testé|pas testé|nicht getestet|ungetestet|ungeprüft|untested|non testato/i.test(content))flags.push('Fonctionnement à vérifier');
 if(/défect|panne|ne fonctionne pas|cassé|pour pièces|defekt|kaputt|bastler|funktioniert nicht|broken|difettos/i.test(content))flags.push('Défaut possible');
 if(/incomplet|manquant|sans (?:batterie|chargeur)|fehlt|fehlen|ohne (?:akku|ladegerät)|unvollständig|missing/i.test(content))flags.push('Équipement à vérifier');
 if(/\b(?:380|400)\s*v\b/i.test(content))flags.push('Tension à vérifier');
 if(ended)flags.push('Vente possiblement terminée');
 if(raw.length>16000||/(voir plus|afficher plus|mehr anzeigen|show more|…|\.\.\.)$/i.test(raw))flags.push('Description possiblement tronquée');
 if(choices.some(c=>c.kind==='pickup'))flags.push('Frais de trajet inconnus');
 if(choices.some(c=>c.kind==='shipping'&&c.fee_chf!=null&&card.shipping_chf!=null&&c.fee_chf!==card.shipping_chf))flags.push('Port différent de la liste');
 return {id:card.id,read_at:new Date().toISOString(),title_raw:page.title,description_raw:desc,condition_raw:condition,
   brand_raw:attr(/^(marque|marke|brand|marca)\s*:?$/i),model_raw:attr(/^(modèle|modell|model|modello)\s*:?$/i),
   auction_price_chf:bid,buy_now_chf:direct,possibly_ended:ended,options:choices,flags,
   bid_source:priceSource(bid,card.auction_price_chf),direct_source:priceSource(direct,card.buy_now_chf)};
}
