'use strict';
const SAVED='https://ricardo.ch/fr/my-ricardo/saved/searches/';
function isRicardo(value){try{const u=new URL(value);return u.protocol==='https:'&&['ricardo.ch','www.ricardo.ch'].includes(u.hostname)&&!u.username&&!u.password&&!u.port;}catch{return false;}}
function isSaved(value){return isRicardo(value)&&/^\/fr\/my-ricardo\/saved\/searches\/?$/.test(new URL(value).pathname);}
function isSearch(value){return isRicardo(value)&&/^\/(fr|de|it|en)\/s(?:\/|$)/.test(new URL(value).pathname);}
function safeSearch(value){if(!isSearch(value))return null;const u=new URL(value);if([...u.searchParams.keys()].some(k=>/token|auth|session|password|credential|secret|signature/i.test(k)))return null;u.hash='';return u.href;}
function matchesSearch(expected,actual){if(!safeSearch(expected)||!isSearch(actual))return false;const a=new URL(expected),b=new URL(actual);if(a.pathname.replace(/\/$/,'')!==b.pathname.replace(/\/$/ ,''))return false;for(const key of new Set(a.searchParams.keys())){if(JSON.stringify(a.searchParams.getAll(key).sort())!==JSON.stringify(b.searchParams.getAll(key).sort()))return false;}return true;}
// Executed in the page, without accessing application internals, cookies or network APIs.
function inspectPage(mode,step=0,expected=null,view=null){
 const norm=s=>String(s||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').replace(/\s+/g,' ').trim().toLowerCase();
 const visible=el=>{const r=el.getBoundingClientRect(),s=getComputedStyle(el);return r.width>0&&r.height>0&&s.visibility==='visible'&&s.display!=='none';};
 const official=raw=>{try{let u=new URL(raw,location.href);return u.protocol==='https:'&&['ricardo.ch','www.ricardo.ch'].includes(u.hostname)&&!u.username&&!u.password&&!u.port?u:null;}catch{return null;}};
 const path=location.pathname;
 const top=norm(document.title+' '+(document.body?.innerText||'').slice(0,1400));
 if(/captcha|challenge|verify|verification|login|signin|auth|callback/i.test(path)||/captcha|one more step to access|just a moment|verify (that )?you are human|verifiez que vous etes humain|verification de securite|sicherheitsuberprufung|access denied|acces refuse|too many requests|robot check|unusual traffic|checking your browser/.test(top)||document.querySelector('iframe[src*="captcha"],iframe[src*="challenges.cloudflare.com"],input[type="password"]'))return {state:'manual'};
 if(['results','scroll','scrollStart','layout','layoutCheck','snapshot','nextPage','pageCheck'].includes(mode)){ 
   if(!/^\/(fr|de|it|en)\/s(?:\/|$)/.test(path))return {state:'unexpected'};
   // Require a normal search-page marker before any interaction or capture.
   const hasMarker=[...document.querySelectorAll('button,a,[role="button"],h1,h2,label')].some(el=>visible(el)&&/^(enregistrer la recherche|recherche enregistree|suche merken|suche speichern|save search|salva ricerca|recherche avancee|erweiterte suche|advanced search|prix|preis|price|prezzo)$/.test(norm(el.innerText||el.textContent||el.getAttribute('aria-label'))));
   if(!hasMarker)return {state:'waiting',reason:'no_marker'};
   if(mode==='results')return {state:'results'};
   // Validate the exact search again in the target document; no scroll on a changed route.
   const target=official(expected), actual=official(location.href);
   if(!target||!actual||target.pathname.replace(/\/$/,'')!==actual.pathname.replace(/\/$/,''))return {state:'unexpected'};
   // The page number is not a search filter. Verify both the previous and the
   // requested number while Ricardo is replacing its results in place.
   const pageOf=u=>u.searchParams.getAll('page').length>1?NaN:Number(u.searchParams.get('page')||1);
   const page=pageOf(actual), wanted=pageOf(target);
   if(!Number.isSafeInteger(page)||page<1||!Number.isSafeInteger(wanted)||wanted<1)return {state:'unexpected'};
   if(page!==wanted){
     if(mode==='pageCheck'&&page===wanted-1)return {state:'waiting',reason:'old_page'};
     return {state:'unexpected'};
   }
   for(const key of new Set(target.searchParams.keys()))if(key!=='page'&&JSON.stringify(target.searchParams.getAll(key).sort())!==JSON.stringify(actual.searchParams.getAll(key).sort()))return {state:'unexpected'};
   const paging=()=>{
     const navs=[...document.querySelectorAll('main nav.MuiPagination-root,main nav[aria-label*="pagination" i]')].filter(visible);
     if(navs.length!==1)return {status:navs.length?'ambiguous':'absent',page};
     const nav=navs[0];
     const selected=[...nav.querySelectorAll('button[aria-current="true"],button[aria-current="page"]')].filter(visible);
     if(selected.length!==1||Number(selected[0].textContent.trim())!==page)return {status:'mismatch',page};
     const buttons=[...nav.querySelectorAll('button')].filter(visible);
     const numeric=buttons.filter(b=>b.textContent.trim()===String(page+1));
     const arrows=buttons.filter(b=>/^(go to next page|page suivante|aller a la page suivante|nachste seite|pagina successiva)$/.test(norm(b.getAttribute('aria-label'))));
     const disabled=b=>b.disabled||b.getAttribute('aria-disabled')==='true'||b.classList.contains('Mui-disabled');
     if(numeric.length>1||arrows.length>1)return {status:'ambiguous',page};
     if(arrows[0]&&disabled(arrows[0]))return {status:'last',page};
     const button=numeric[0]||arrows[0];
     if(!button||disabled(button)||button.type!=='button'||button.closest('a,form,[role="dialog"]'))return {status:'unavailable',page};
     return {status:'next',page,button};
   };
   if(mode==='nextPage'||mode==='pageCheck'){
     if([...document.querySelectorAll('[role="dialog"],dialog[open]')].some(visible))return {state:'dialog'};
     const {button,status}=paging();
     if(mode==='nextPage'){
       if(status!=='next'||step!==page+1)return {state:'blocked',reason:status};
       button.click();
       return {state:'requested'};
     }
     if(!['next','last','unavailable'].includes(status))return {state:'waiting',reason:'page_number'};
     const ids=[...document.querySelectorAll('main a[href*="/a/"]')].filter(visible)
       .map(a=>official(a.href)?.pathname.match(/(?:-|\/)(\d{6,14})\/?$/)?.[1]).filter(Boolean);
     return {state:'page',page,ids};
   }
   // Use the native Ricardo view controls, never an article or seller action.
   if(mode==='layout'||mode==='layoutCheck'){
     const requested=step;
     if(!['list','grid'].includes(requested))return {state:'unexpected'};
     const findIcons = kind => [...document.querySelectorAll(
       'main button [data-testid="view_'+kind+'"]'
     )].filter(visible);
     const wanted=findIcons(requested), other=findIcons(requested==='list'?'grid':'list');
     const selected=icon=>icon.classList.contains('MuiSvgIcon-colorPrimary') ||
       icon.closest('button')?.getAttribute('aria-pressed')==='true';
     const cards=[...document.querySelectorAll('main a[href*="/a/"]')].filter(visible);
     const first=cards[0]?.getBoundingClientRect(), second=cards[1]?.getBoundingClientRect();
     const geometry=first && second && first.width && first.height
       ? (Math.abs(first.top-second.top)<5 ? 'grid' :
           Math.abs(first.left-second.left)<5 && first.width>first.height*1.6 ? 'list' : null)
       : null;
     if(wanted.length>1 || other.length>1)return {state:'ambiguous'};
     const icon=wanted[0], button=icon?.closest('button');
     const active=icon && selected(icon), opposite=other[0] && selected(other[0]);
     if(active && opposite)return {state:'ambiguous'};
     if((active && (!geometry || geometry===requested)) || (!opposite && geometry===requested))
       return {state:'confirmed'};
     if(mode==='layoutCheck'||active)return {state:'pending'};
     if(!button||!visible(button)||button.type!=='button'||button.disabled||
        button.getAttribute('aria-disabled')==='true'||button.closest('a,form,[role="dialog"]')||
        !other[0]||other[0].closest('button')===button)return {state:'unavailable'};
     if([...document.querySelectorAll('[role="dialog"],dialog[open]')].some(visible))
       return {state:'dialog'};
     button.click();
     return {state:'requested'};
   }

   // Read only rendered result cards. Include rows below the fold when already
   // present. Collect before moving, so virtualized rows cannot scroll away.
   const cards=[], titles=[];
   let unresolved=0;
   const anchors=[...document.querySelectorAll('main a[href*="/a/"]')].filter(visible);
   for(const card of anchors){
     const href=official(card.href);
     const id=href?.pathname.match(/^\/(?:fr|de|it|en)\/a\/(?:[^/]+-)?(\d{6,14})\/?$/)?.[1];
     if(!id){unresolved++;continue;}
     const badge=/^(?:proche|boost|populaire|popular|nearby|in der nähe|nelle vicinanze|protection\+|moneyguard)$/i;
     const nodes=[...card.querySelectorAll('h2,h3,h4,[role="heading"],span.MuiTypography-root,p.MuiTypography-root,[data-testid*="title" i]')]
       .filter(el=>!el.closest('button')&&visible(el)&&el.textContent.trim()&&!badge.test(el.textContent.trim()));
     const alternatives=Array.from(card.querySelectorAll('img[alt]'),img=>img.alt.trim())
       .filter(v=>v&&!badge.test(v)&&!/^(ricardo ai icon|save article|.* icon)$/i.test(v));
     const title=nodes.find(el=>alternatives.includes(el.textContent.trim())) ||
       nodes.find(el=>el.matches('h2,h3,h4,[role="heading"],[data-testid*="title" i]')) ||
       nodes.find(el=>el.matches('.MuiTypography-body1') &&
          (el.dataset?.rsTitle==='yes'||parseInt(getComputedStyle(el).getPropertyValue('-webkit-line-clamp'),10)>0||
           getComputedStyle(el).textOverflow==='ellipsis')) ||
       nodes.find(el=>el.matches('.MuiTypography-body1')&&!/^(?:CHF\s*)?[\d.,’'\s]+$|^(boost|populaire|protection\+|achat direct|\(\d+ ench)/i.test(el.textContent.trim()));
     if(title && view==='list')titles.push(title);
     const titleText=title?.textContent.trim()||null;
     const alt=alternatives.length===1?alternatives[0]:null;
     // Product thumbnails are lazy-loaded, often after the title and price.
     const photo=Array.from(card.querySelectorAll('img[alt]'),img=>img.currentSrc||img.src)
       .find(src=>typeof src==='string' && src.startsWith('https://img.ricardostatic.ch/images/'))||null;
     const time=card.querySelector?.('time[datetime]');
     const text=(card.innerText||'').trim();
     cards.push({id,url:href.origin+href.pathname,title:titleText,alt,photo,
       clipped:!!title&&(title.scrollHeight>title.clientHeight+2||title.scrollWidth>title.clientWidth+2),
       time:time&&visible(time)?time.getAttribute('datetime'):null,text});
   }
   for(const title of titles){
     if(title.dataset)title.dataset.rsTitle='yes';
     if(title.style.getPropertyValue('-webkit-line-clamp')!=='none' ||
        title.style.getPropertyValue('white-space')!=='normal'){
       for(const [prop,value] of Object.entries({
         '-webkit-line-clamp':'none','line-clamp':'none','white-space':'normal',
         'text-overflow':'clip','overflow':'visible','overflow-wrap':'anywhere',
         'max-height':'none','height':'auto','min-width':'0','display':'block'
       }))title.style.setProperty(prop,value,'important');
     }
   }
   const capture={cards,unresolved,wrapped:titles.length};
   if(mode==='snapshot'){
     const {status,page:number}=paging();
     return {state:'snapshot',...capture,pagination:{status,page:number}};
   }
   const amount=Number(step);
   if(mode==='scroll'&&(!Number.isFinite(amount)||amount<1||amount>700))return {state:'unexpected'};
   const root=document.scrollingElement;
   if(!root)return {state:'waiting',reason:'no_root'};
   const before=root.scrollTop, viewport=root.clientHeight, height=root.scrollHeight;
   if(!Number.isFinite(before)||!Number.isFinite(viewport)||!Number.isFinite(height)||viewport<=0)return {state:'waiting',reason:'no_viewport'};
   // Only a bounded vertical scroll. No requests or persistent timers in Ricardo.
   const next=mode==='scrollStart'?0:Math.min(Math.max(0,height-viewport),before+amount);
   if(typeof root.scrollTo==='function')root.scrollTo({top:next,behavior:'instant'});else root.scrollTop=next;
   if(mode==='scrollStart')return Math.abs(root.scrollTop)<=3?{...capture,state:'ready'}:{state:'waiting',reason:'not_at_top'};
   const after=root.scrollTop;
   return {state:'scrolled',...capture,before,after,viewport,height:root.scrollHeight,bottom:after+viewport>=root.scrollHeight-3};
 }
 if(!/^\/fr\/my-ricardo\/saved\/searches\/?$/.test(path))return {state:'unexpected'};
 const anchors=[...document.querySelectorAll('a[href]')];const entries=[];const seen=new Set();
 for(const a of anchors){
   if(!visible(a)||a.closest('header,footer,nav,[role="navigation"],[role="tablist"]'))continue;
   const u=official(a.href);if(!u||!/^\/(fr|de|it|en)\/s(?:\/|$)/.test(u.pathname)||[...u.searchParams.keys()].some(k=>/token|auth|session|password|credential|secret|signature/i.test(k)))continue;
   const name=String(a.innerText||a.textContent||'').trim();if(!name||name.length>500)continue;
   if(/^(recherches?|articles?|favoris|enregistrer la recherche|recherche avancee|toutes les categories)$/.test(norm(name)))continue;
   u.hash='';const key=name+'\n'+u.href;if(seen.has(key))continue;seen.add(key);entries.push({name,url:u.href});
 }
 const rows=[...document.querySelectorAll('tr,[role="row"]')].filter(visible).length;
 return {state:entries.length?'saved':'waiting',entries,rows};
}
if(typeof module!=='undefined')module.exports={isRicardo,isSaved,isSearch,safeSearch,matchesSearch,inspectPage};
