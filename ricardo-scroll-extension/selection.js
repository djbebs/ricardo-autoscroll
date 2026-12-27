'use strict';

// Triage only. No market lookup and no assumption that an offer is a completed sale.
function evaluateOffer(a){
 const title=a.title_raw||'';
 const clean=title.normalize('NFKC').toLowerCase();
 const brand=clean.match(/\b(?:makita|metabo|dewalt|bosch|hilti|festool|milwaukee|wurth|würth|facom|knipex|fein|wera|flott|fehlmann|fraisa|dixi|louis bélet|dc swiss|pcm|oerlikon|skf|ngk|minolta|canon|nikon|olympus|fujifilm|lumix|panasonic|sony|leica|pentax|tamron|apple|iphone|samsung|gopro|garmin|nintendo|playstation|xbox|yamaha|korg|roland|technics|bose|sennheiser|thorens|märklin|fleischmann|roco|lego|pokémon|lorcana|fischertechnik|casio|swatch|seiko|omega|tissot|puch|sachs|shimano|sram|thule|dyson|miele|jura|kitchenaid|stihl|husqvarna|kärcher|zippo|victorinox|le creuset|dinky|carrera|bernina|brompton)\b/i);
 const code=title.match(/\b(?:[A-Z]{2,8}[ -]?\d{2,5}[A-Z0-9-]*|[A-Z]{1,6}\d{1,4}[A-Z][A-Z0-9-]*|[A-Z]{1,6}\d{2,4}-\d{1,4})\b/);
 const named=clean.match(/\b(?:riva zoom pico|dynax 7xi|picomax 50|ae-1|bionicle|slizer|minifiguren|charizard|airpods|macbook|game boy|saxonet(?:te)?|iphone \d+|sp[ -]?250)\b/);
 const numericRef=brand&&/\b\d{5,7}\b/.test(title);
 const lot=/\b(?:konvolut|sammlung|lot|set|sortiment|paket|bundle|collection|ensemble|restposten|diverse|kiste)\b|\b\d+\s*(?:[x×]|stk\.?|pièces|teile)\s/i.test(clean);
 const fault=/\b(?:defekt\w*|défect\w*|panne|kaputt|cassé\w*|untested|ungeprüft|ungetestet|non testé\w*|hors service|bastler\w*|fehlteil\w*|incomplet\w*|pour pièces|for parts|broken)\b/i.test(clean+' '+(a.condition_raw||'').toLowerCase());
 const local=!!a.pickup_raw&&/^Proche\s*\n/i.test(a.card_text_raw||'');
 const accessory=/ersatzteil|zündkerze|luftfilter|dichtung|spezialmutter|klemmschelle|schutzblech|dock(ing)?station|katalog|prospekt|bremskabel|nahlinse|adapter|accessoire|pièces détachées/i.test(clean);
 const price=a.price_chf;
 const cost=v=>Number.isFinite(v)&&Number.isFinite(a.shipping_chf)?Math.round((v+a.shipping_chf)*100)/100:null;
 const delivered=cost(price);
 let score=0;
 const reasons=[],checks=[];
 if(brand){score+=3;reasons.push('Marque ou gamme repérée · '+title.slice(brand.index,brand.index+brand[0].length));}
 if(code||named||numericRef){score+=3;reasons.push('Référence à comparer · '+(code?.[0]||named?.[0]||title.match(/\b\d{5,7}\b/)[0]));}
 if(lot){score+=1;reasons.push('Lot ou série possible');checks.push('Vérifier le contenu et les pièces manquantes');}
 if(local){score+=2;reasons.push('Retrait indiqué et badge « Proche »');}
 if(Number.isFinite(delivered)){
   if(delivered<=40){score+=2;reasons.push('Montant avec port ≤ 40 CHF');}
   else if(delivered<=100){score++;reasons.push('Montant avec port ≤ 100 CHF');}
   if(a.shipping_chf>price)checks.push('Port supérieur au prix affiché');
 }else if(a.pickup_raw&&!local){score-=1;checks.push('Trajet à chiffrer');}
 else if(!a.pickup_raw)checks.push('Envoi ou retrait à confirmer');
 if(accessory){score-=3;checks.push('Pièces ou accessoires · vérifier la compatibilité et la demande');}
 if(/pokémon|charizard|minifiguren/i.test(title))checks.push('Authenticité et état à vérifier');
 if(!a.photo_url)checks.push('Photo manquante');
 if(fault){score-=5;checks.push('Défaut ou état incertain signalé');}
 if(a.title_truncated||/\b(?:und|the|et|avec|mit|and|ou)$/i.test(title)||title.length>=59&&/[a-zà-ÿ]$/i.test(title))checks.push('Vérifier la fin du titre');
 if(a.bid_count>=5)checks.push('Enchère déjà disputée');
 if(a.auction_price_chf!=null&&a.bid_count===0)checks.push('Mise de départ sans enchère');
 if(!brand&&!named&&!code)checks.push('Identifier la référence exacte');
 if(/iphone|ipad|macbook/i.test(title))checks.push('Vérifier le verrouillage d’activation');
 if(/\b400\s*v\b/i.test(title))checks.push('Alimentation 400 V annoncée');
 const candidate=!!(title&&Number.isFinite(price)&&score>=5&&(brand||code||named||lot)&&!fault);
 return {candidate,score,reasons,checks,delivered_chf:delivered,bid_with_shipping_chf:cost(a.auction_price_chf),direct_with_shipping_chf:cost(a.buy_now_chf)};
}
function shortlist(report){
 if(!Array.isArray(report.articles))return;
 const rows=[];
 for(const a of report.articles){
   a.screening=evaluateOffer(a);
   if(a.screening.candidate)rows.push(a);
 }
 rows.sort((a,b)=>b.screening.score-a.screening.score||
   (a.screening.delivered_chf??Infinity)-(b.screening.delivered_chf??Infinity));
 report.shortlist={method:'local_rules_v0.6',market_verified:false,ids:rows.map(a=>a.id),count:rows.length};
 return report.shortlist;
}
if(typeof module!=='undefined')module.exports={evaluateOffer,shortlist};
