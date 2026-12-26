'use strict';
const $=id=>document.getElementById(id);
const status=msg=>{$('status').textContent=msg;};
const getTab=async()=> (await chrome.tabs.query({active:true,currentWindow:true}))[0];
const openUrl=async url=>{if(!isRicardo(url))throw Error('Adresse Ricardo non valide.');const tab=await getTab();if(tab?.id&&isRicardo(tab.url))await chrome.tabs.update(tab.id,{url});else await chrome.tabs.create({url});};
const getShortcut=async()=>safeShortcut((await chrome.storage.local.get('shortcut')).shortcut);
const messages={manual:'Connexion ou vérification humaine détectée. Termine-la toi-même sur Ricardo, puis rouvre l’extension.',arrived:'Onglet Recherches déjà sélectionné. Tu peux mémoriser cette page.',search:'Recherches ouvert. Vérifie que tes recherches sont visibles, puis mémorise cette page.',favorites:'Favoris ouvert. Une fois la page chargée, rouvre l’extension et clique sur Continuer.',ambiguous:'Plusieurs éléments possibles. Clique manuellement sur Favoris, puis Recherches.',missing:'Navigation non détectée. Dans Ricardo, ouvre Favoris puis Recherches manuellement.'};
async function navigate(){const tab=await getTab();if(!tab?.id||!isRicardo(tab.url)){await openUrl(RICARDO_HOME);status('Ricardo ouvert. Connecte-toi si nécessaire, puis rouvre l’extension sur Ricardo.');return;}const [{result}]=await chrome.scripting.executeScript({target:{tabId:tab.id},func:navigateVisible});status(messages[result?.state]||'Navigation non confirmée. Vérifie la page Ricardo.');}
function run(id,fn){$(id).addEventListener('click',async()=>{const buttons=[...document.querySelectorAll('button')];buttons.forEach(b=>b.disabled=true);try{await fn();}catch(e){status('Action impossible. Réessaie sur un onglet Ricardo ouvert. '+String(e.message||e));}finally{buttons.forEach(b=>b.disabled=false);}});}
run('open',async()=>{const shortcut=await getShortcut();if(shortcut){await openUrl(shortcut);status('Raccourci ouvert. Vérifie que l’onglet Recherches est visible.');}else await navigate();});
run('navigate',navigate);
run('home',async()=>{await openUrl(RICARDO_HOME);status('Ricardo ouvert. Connecte-toi si nécessaire.');});
run('remember',async()=>{const tab=await getTab();const shortcut=safeShortcut(tab?.url);if(!shortcut){status('Adresse non reconnue ou contenant des paramètres non autorisés. Utilise Favoris / Recherches sans raccourci.');return;}await chrome.storage.local.set({shortcut});status('Raccourci mémorisé. La prochaine fois, un clic suffit si Ricardo conserve cet onglet dans son adresse.');});
run('reset',async()=>{await chrome.storage.local.remove('shortcut');status('Raccourci effacé. Tes favoris Ricardo restent inchangés.');});
(async()=>{try{status(await getShortcut()?'Raccourci prêt. Ouvre tes recherches dans Chrome.':'Première utilisation : ouvre Ricardo, puis Favoris et Recherches. Mémorise ensuite la page.');}catch{status('Impossible de lire le raccourci local.');}})();
