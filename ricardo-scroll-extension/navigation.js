'use strict';
const SAVED='https://ricardo.ch/fr/my-ricardo/saved/searches/';
function isRicardo(value){try{const u=new URL(value);return u.protocol==='https:'&&['ricardo.ch','www.ricardo.ch'].includes(u.hostname)&&!u.username&&!u.password&&!u.port;}catch{return false;}}
function isSaved(value){return isRicardo(value)&&/^\/fr\/my-ricardo\/saved\/searches\/?$/.test(new URL(value).pathname);}
function isSearch(value){return isRicardo(value)&&/^\/(fr|de|it|en)\/s(?:\/|$)/.test(new URL(value).pathname);}
function safeSearch(value){if(!isSearch(value))return null;const u=new URL(value);if([...u.searchParams.keys()].some(k=>/token|auth|session|password|credential|secret|signature/i.test(k)))return null;u.hash='';return u.href;}
function matchesSearch(expected,actual){if(!safeSearch(expected)||!isSearch(actual))return false;const a=new URL(expected),b=new URL(actual);if(a.pathname.replace(/\/$/,'')!==b.pathname.replace(/\/$/ ,''))return false;for(const key of new Set(a.searchParams.keys())){if(JSON.stringify(a.searchParams.getAll(key).sort())!==JSON.stringify(b.searchParams.getAll(key).sort()))return false;}return true;}
// Executed in the page, without accessing application internals, cookies or network APIs.
function inspectPage(mode,step=0,expected=null){
 const norm=s=>String(s||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').replace(/\s+/g,' ').trim().toLowerCase();
 const visible=el=>{const r=el.getBoundingClientRect(),s=getComputedStyle(el);return r.width>0&&r.height>0&&s.visibility==='visible'&&s.display!=='none';};
 const official=raw=>{try{let u=new URL(raw,location.href);return u.protocol==='https:'&&['ricardo.ch','www.ricardo.ch'].includes(u.hostname)&&!u.username&&!u.password&&!u.port?u:null;}catch{return null;}};
 const path=location.pathname;
 const top=norm(document.title+' '+(document.body?.innerText||'').slice(0,1400));
 if(/captcha|challenge|verify|verification|login|signin|auth|callback/i.test(path)||/just a moment|verify (that )?you are human|verifiez que vous etes humain|verification de securite|sicherheitsuberprufung|access denied|acces refuse|too many requests|robot check|unusual traffic|checking your browser/.test(top)||document.querySelector('iframe[src*="captcha"],iframe[src*="challenges.cloudflare.com"],input[type="password"]'))return {state:'manual'};
 if(mode==='results'||mode==='scroll'||mode==='scrollStart'){ 
   if(!/^\/(fr|de|it|en)\/s(?:\/|$)/.test(path))return {state:'unexpected'};
   // Require a normal search-page marker before continuing. Do not read listings.
   const hasMarker=[...document.querySelectorAll('button,a,[role="button"],h1,h2,label')].some(el=>visible(el)&&/^(enregistrer la recherche|recherche enregistree|suche merken|suche speichern|save search|salva ricerca|recherche avancee|erweiterte suche|advanced search|prix|preis|price|prezzo)$/.test(norm(el.innerText||el.textContent||el.getAttribute('aria-label'))));
   if(!hasMarker)return {state:'waiting'};
   if(mode==='results')return {state:'results'};
   // Validate the exact search again in the target document; no scroll on a changed route.
   const target=official(expected), actual=official(location.href);
   if(!target||!actual||target.pathname.replace(/\/$/,'')!==actual.pathname.replace(/\/$/,''))return {state:'unexpected'};
   for(const key of new Set(target.searchParams.keys()))if(JSON.stringify(target.searchParams.getAll(key).sort())!==JSON.stringify(actual.searchParams.getAll(key).sort()))return {state:'unexpected'};
   const amount=Number(step);
   if(mode==='scroll'&&(!Number.isFinite(amount)||amount<1||amount>700))return {state:'unexpected'};
   const root=document.scrollingElement;
   if(!root)return {state:'waiting'};
   const before=root.scrollTop, viewport=root.clientHeight, height=root.scrollHeight;
   if(!Number.isFinite(before)||!Number.isFinite(viewport)||!Number.isFinite(height)||viewport<=0)return {state:'waiting'};
   // Only a bounded vertical scroll. No clicks, pagination, requests or persistent timers in Ricardo.
   const next=mode==='scrollStart'?0:Math.min(Math.max(0,height-viewport),before+amount);
   if(typeof root.scrollTo==='function')root.scrollTo({top:next,behavior:'instant'});else root.scrollTop=next;
   if(mode==='scrollStart')return {state:Math.abs(root.scrollTop)<=3?'ready':'waiting'};
   const after=root.scrollTop;
   return {state:'scrolled',before,after,viewport,height:root.scrollHeight,bottom:after+viewport>=root.scrollHeight-3};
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
