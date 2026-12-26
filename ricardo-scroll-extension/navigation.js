'use strict';
const RICARDO_HOME = 'https://www.ricardo.ch/fr/';
function isRicardo(value) {
  try { const u = new URL(value); return u.protocol === 'https:' && ['www.ricardo.ch','ricardo.ch'].includes(u.hostname) && !u.username && !u.password && !u.port; } catch { return false; }
}
// Store only a user-confirmed navigation address; never credentials or arbitrary query values.
function safeShortcut(value) {
  if (!isRicardo(value)) return null;
  const u = new URL(value);
  if (!/(favori|favorite|favourite|merkliste|watchlist|saved[-_]?search|recherches|searches|gespeicherte[-_]?suchen)/i.test(u.pathname + u.hash)) return null;
  if (/(login|signin|auth|captcha|challenge|verification|verify|callback|logout)/i.test(u.pathname)) return null;
  if (u.search && [...u.searchParams].some(([k,v]) => !/^(tab|view|section|type|filter)$/i.test(k) || !/^(search(es)?|saved[-_]?search(es)?|recherche(s)?|suchen|favorites|favourites|favoris)$/i.test(v))) return null;
  if (u.hash && !/^#\/?[a-z0-9/_-]{1,80}$/i.test(u.hash)) return null;
  return u.href;
}
// Runs only in the current Ricardo tab, after an explicit click in the popup.
function navigateVisible() {
  const norm = s => String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g,'').replace(/\s+/g,' ').trim().toLowerCase();
  const labels = el => [el.getAttribute('aria-label'),el.getAttribute('title'),el.innerText || el.textContent].map(norm);
  const visible = el => {const r=el.getBoundingClientRect(),s=getComputedStyle(el);return r.width>0&&r.height>0&&s.visibility==='visible'&&s.display!=='none'&&!el.disabled&&el.getAttribute('aria-disabled')!=='true';};
  const challenge = /captcha|challenge|verify|verification|login|signin|auth/i.test(location.pathname) || /just a moment|verify (that )?you are human|verifiez que vous etes humain|verification de securite|sicherheitsuberprufung/.test(norm(document.title+' '+(document.body?.innerText||'').slice(0,800))) || !!document.querySelector('iframe[src*="captcha"],iframe[src*="challenges.cloudflare.com"],input[type="password"]');
  if(challenge) return {state:'manual'};
  const candidates=[...document.querySelectorAll('header a, header button, nav a, nav button, [role="navigation"] a, [role="navigation"] button, [role="tab"], [role="tablist"] a, [role="tablist"] button')].filter(visible);
  const searchNames=['recherches','recherches enregistrees','mes recherches','saved searches','searches','suchen','gespeicherte suchen','meine suchen'];
  const favoriteNames=['favoris','mes favoris','favorites','favourites','merkliste','favoriten'];
  const matches=(names)=>candidates.filter(el=>labels(el).some(x=>names.includes(x)));
  // Only click a search tab in a favorites context, never a generic global search control.
  const search=matches(searchNames).filter(el=>el.matches('[role="tab"]')||el.closest('[role="tablist"]')||/favori|favorite|favourite|merkliste|watchlist/i.test(location.pathname));
  const safe=el=>{const a=el.closest('a[href]');if(!a)return true;try {const u=new URL(a.href,location.href);return u.protocol==='https:'&&['www.ricardo.ch','ricardo.ch'].includes(u.hostname)&&!u.username&&!u.password&&!u.port;}catch{return false;}};
  const unique=arr=>[...new Set(arr)].filter(safe);
  const targets=unique(search);
  if(targets.length===1){const el=targets[0];if(el.getAttribute('aria-selected')==='true'||el.getAttribute('aria-current')==='page')return {state:'arrived'};el.click();return {state:'search'};}
  if(targets.length>1)return {state:'ambiguous'};
  // Restrict favorites to navigation/header controls, not listing hearts.
  const fav=unique(matches(favoriteNames).filter(el=>el.closest('header,nav,[role="navigation"]')&&!el.closest('article,main,[role="main"]')));
  if(fav.length===1){fav[0].click();return {state:'favorites'};}
  return {state:fav.length>1?'ambiguous':'missing'};
}
if(typeof module!=='undefined')module.exports={isRicardo,safeShortcut,navigateVisible};
