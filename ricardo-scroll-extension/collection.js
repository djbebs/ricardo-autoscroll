'use strict';

// Parse only labelled offers. Keep Swiss thousands separators and distinguish
// the bid price from "Achat direct" even when both appear on the same card.
const cash = /^(?:CHF\s*)?((?:\d{1,3}(?:['’\u00a0\u202f ]\d{3})+|\d+)(?:[.,](?:\d{2}|[-–]))?)(?:\s*CHF)?$/i;
function money(value) {
  const m = value?.trim().match(cash);
  if (!m) return null;
  const n = Number(m[1].replace(/['’\s]/g,'').replace(',','.').replace(/[-–]$/,'00'));
  return Number.isFinite(n) ? n : null;
}

function photoUrl(src){
  try {
    const u=new URL(src);
    if(u.origin!=='https://img.ricardostatic.ch'||u.username||u.password||
      !/^\/images\/[^/]+\/[^/]+/.test(u.pathname))return null;
    return u.origin+u.pathname;
  }catch{return null;}
}

// Recover only an explicit title line following the old badge, never from a URL.
function titleAfterBadge(title,text){
  const badge=/^(proche|boost|populaire|popular|nearby|in der nähe|nelle vicinanze)$/i;
  if(!badge.test(title||''))return null;
  const lines=(text||'').split(/\n/).map(s=>s.trim()).filter(Boolean);
  if(lines[0]!==title)return null;
  const candidate=lines.find(s=>!badge.test(s));
  if(!candidate||money(candidate)!=null||!/[\p{L}]/u.test(candidate)||
     /^(?:protection\+|moneyguard|achat direct|retrait à |livraison|\(?\d+ enchère|\d+[.,]\d{2}\s)/i.test(candidate))return null;
  return candidate;
}
function repairReport(report){
  let count=0;
  for(const a of report.articles||[]){
    const recovered=titleAfterBadge(a.title_raw,a.card_text_raw);
    if(!recovered)continue;
    a.title_raw=recovered;
    a.title_displayed=recovered;
    a.title_source='card_text_raw';
    a.title_truncated=/(?:…|\.{2,})\s*$/.test(recovered);
    count++;
  }
  if(count){
    report.corrected_titles=count;
    if(report.collection)report.collection.possible_truncations=report.articles.filter(a=>a.title_truncated).length;
  }
  return report;
}
function fields(card) {
  const text = card.text || '';
  const source = titleAfterBadge(card.title,text) || card.title || null;
  const ellipsis = /(?:…|\.{2,})\s*$/;
  // Use a longer alternative only when its prefix proves that this is the same title.
  const expanded = !!(source && ellipsis.test(source) && card.alt &&
    card.alt.startsWith(source.replace(ellipsis,'').trimEnd()) && card.alt.length>source.length &&
    !ellipsis.test(card.alt));
  const title = expanded ? card.alt : source || card.alt || null;
  const parts = text.split(/\n+/).map(s=>s.trim()).filter(Boolean);
  const start = parts.findIndex(s=>s===source || s===title);
  const lines = parts.slice(start+1).flatMap(line=>line.split(/(?<=\))\s*(?=(?:CHF\s*)?\d+[.,]\d\d\s*(?:achat direct|sofortkauf|buy now))/i));
  const bid = /^\(?\s*([\d'’\s]+)\s*(?:ench[eè]res?|gebot(?:e)?|bids?|offert[ae])\s*\)?$/i;
  const direct = /^(?:achat direct|acheter directement|sofort(?:kauf| kaufen)|buy now|acquista subito|acquisto diretto)\b/i;
  const shipping = /^(?:[+]\s*)?(?:livraison|envoi|expédition|frais (?:de port|d['’]envoi)|versand(?:kosten)?|spedizione|shipping)\b/i;
  const condition = /^(?:[ée]tat\s*:?\s*)?(?:neuf|comme neuf|d['’]occasion|occasion|utilisé|défectueux|antique|neuwertig|neu|gebraucht|defekt|nuovo|usato|difettoso|new|used)(?:\s*\([^)]*\))?$/i;
  const when = /^(?:(?:aujourd['’]hui|demain|heute|morgen|oggi|domani|today|tomorrow|lun|mar|mer|jeu|ven|sam|dim|mo|di|mi|do|fr|sa|so)\b.*\d{1,2}:\d{2}|\d{1,2}[./]\d{1,2}[./]\d{2,4}.*\d{1,2}:\d{2}|\(?\d+\s*(?:j|h|min|s|std|tage?)(?:\s*\d+\s*(?:h|min|s|std))*\)?)$/i;
  let auction=null, buy=null, bids=null, delivery=null, pickup=null, fee=null, state=null, end=null;
  for(let i=0;i<lines.length;i++){
    const line=lines[i];
    // Split a combined line only if its suffix has a recognised price label.
    const combined=line.match(/^((?:CHF\s*)?[\d'’\u00a0\u202f ]+[.,](?:\d{2}|[-–])(?:\s*CHF)?)\s*(.+)$/i);
    const inline=combined && (bid.test(combined[2]) || direct.test(combined[2]));
    const label=inline ? combined[2] : line;
    const previous=inline ? combined[1] : lines[i-1];
    const amount=money(previous);
    const m=label.match(bid);
    if(m && /\d/.test(m[1])){bids=Number(m[1].replace(/['’\s]/g,''));auction=amount;}
    if(direct.test(label))buy=amount??money(label.replace(direct,'').replace(/^\s*:?\s*/,''));
    if(condition.test(line))state=line;
    const transport=line.replace(/\s*\/\s*$/,'').trim();
    const displayed=transport.match(/^(.+?)\s+Livraison$/i);
    if(/^Retrait à\s+\d{4},\s*.+$/i.test(transport)){
      pickup=transport;
    }else if(displayed && money(displayed[1])!==null){
      delivery=transport;
      fee=money(displayed[1]);
    }else if(shipping.test(line)){
      delivery=line;
      const raw=line.replace(shipping,'').replace(/^[\s:]+/,'');
      fee=/^(?:gratuite?|kostenlos|gratuit[ao]|free)$/i.test(raw)?0:money(raw);
      if(!raw && /^CHF\s*/i.test(lines[i+1]||'') && !bid.test(lines[i+2]||'')&&!direct.test(lines[i+2]||'')){
        fee=money(lines[i+1]); delivery+=' '+lines[i+1];
      }
    } else if(/^\+?\s*(?:CHF\s*)?[\d'’. ,]+\s*(?:CHF\s*)?(?:de port|de livraison|versand|shipping)$/i.test(line)){
      delivery=line; fee=money(line.replace(/^\+/,'').replace(/(?:de port|de livraison|versand|shipping)$/i,''));
    } else if(/^(?:retrait(?: uniquement| sur place)?|à retirer|abholung|ritiro|pickup)$/i.test(line)) delivery=line;
    if(!end&&when.test(line))end=line;
  }
  return {id:card.id, url:card.url, photo_url:photoUrl(card.photo), title_raw:title, title_source:expanded||(!source&&title)?'image_alt':source?'text':null,
    title_truncated:title?ellipsis.test(title):null, title_clipped:!!card.clipped, title_displayed:source,
    price_chf:auction??buy, auction_price_chf:auction, buy_now_chf:buy, bid_count:bids,
    condition_raw:state, shipping_raw:delivery, pickup_raw:pickup, shipping_chf:fee, end_raw:end, end_datetime:card.time||null,
    card_text_raw:text};
}

function newCollection(report) {
  const articles=new Map();
  const groups=report.searches.map((search,index)=>({search_index:index+1,name:search.name,ids:new Set()}));
  function add(sample,index,time,page=1){
    const group=groups[index], record=report.searches[index];
    const rows=sample.cards||[];
    record.cards_max=Math.max(record.cards_max||0,rows.length);
    record.unresolved_links_max=Math.max(record.unresolved_links_max||0,sample.unresolved||0);
    for(const row of rows){
      if(typeof row.id!=='string'||!/^\d{6,14}$/.test(row.id))continue;
      let u;
      try{u=new URL(row.url);}catch{continue;}
      if(u.protocol!=='https:'||!['ricardo.ch','www.ricardo.ch'].includes(u.hostname)||u.username||u.password||u.port)continue;
      const linked=u.pathname.match(/^\/(?:fr|de|it|en)\/a\/(?:[^/]+-)?(\d{6,14})\/?$/);
      if(!linked||linked[1]!==row.id||u.search||u.hash)continue;
      const existing=articles.get(row.id);
      const fresh=fields(row);
      if(!existing){
        articles.set(row.id,{...fresh,first_seen_at:time,last_seen_at:time,search_indexes:[index+1]});
      }else{
        if(!group.ids.has(row.id))existing.search_indexes.push(index+1);
        existing.last_seen_at=time;
        if(fresh.title_raw&&(!existing.title_raw||existing.title_truncated||!fresh.title_truncated)){
          for(const key of ['title_raw','title_source','title_truncated','title_displayed','title_clipped'])existing[key]=fresh[key];
        }
        for(const key of ['auction_price_chf','buy_now_chf','bid_count','condition_raw','shipping_raw','pickup_raw','shipping_chf','end_raw','end_datetime']){
          if(fresh[key]!=null)existing[key]=fresh[key];
        }
        existing.price_chf=existing.auction_price_chf??existing.buy_now_chf;
        if(fresh.photo_url)existing.photo_url=fresh.photo_url;
        if(fresh.card_text_raw)existing.card_text_raw=fresh.card_text_raw;
      }
      const article=articles.get(row.id);
      const pages=article.pages_by_search??={};
      const seen=pages[index+1]??=[];
      if(!seen.includes(page))seen.push(page);
      group.ids.add(row.id);
    }
    record.article_count=group.ids.size;
  }
  function stats(){
    const all=[...articles.values()];
    return {unique:all.length,duplicates_across_searches:groups.reduce((sum,g)=>sum+g.ids.size,0)-all.length,
      with_photo:all.filter(a=>a.photo_url).length,
      missing_price:all.filter(a=>a.price_chf==null).length,
      missing_title:all.filter(a=>!a.title_raw).length,
      possible_truncations:all.filter(a=>a.title_truncated).length};
  }
  function finish(){
    report.collection=stats();
    report.collection.duplicates_across_pages=[...articles.values()].reduce((n,a)=>
      n+Object.values(a.pages_by_search).reduce((t,p)=>t+p.length-1,0),0);
    report.articles=[...articles.values()];
    report.task_ids=[...articles.keys()];
    report.category_groups=groups.map(g=>({name:g.name,search_index:g.search_index,task_ids:[...g.ids]}));
  }
  return {add,stats,finish};
}
if(typeof module!=='undefined')module.exports={money,fields,newCollection,photoUrl,repairReport};
