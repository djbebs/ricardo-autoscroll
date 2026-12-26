import http from 'node:http';
import { chromium } from 'playwright';
import { readFile } from 'node:fs/promises';
let context, page, busy=false;
const origin='http://127.0.0.1:8765';
const home='https://www.ricardo.ch/fr/';
async function browser(){
 if(!context){context=await chromium.launchPersistentContext('.ricardo-session',{headless:false});context.on('close',()=>{context=null;page=null;});}
 if(!page||page.isClosed())page=context.pages()[0]||await context.newPage();
 return page;
}
async function clickNamed(p,name){
 for(const role of ['link','button','tab']){
 const el=p.getByRole(role,{name,exact:true}).first();
 if(await el.isVisible()){await el.click({timeout:5000});return true;}
 }return false;
}
http.createServer(async(req,res)=>{
 const reply=(status,body,type='application/json')=>{res.writeHead(status,{'Content-Type':type,'Cache-Control':'no-store'});res.end(type==='application/json'?JSON.stringify(body):body);};
 if(req.method==='GET'&&req.url==='/')return reply(200,await readFile(new URL('./index.html',import.meta.url)),'text/html; charset=utf-8');
 if(req.method!=='POST'||req.headers.origin!==origin)return reply(403,{message:'Requête refusée'});
 if(!['/open','/favorites'].includes(req.url))return reply(404,{message:'Inconnu'});
 if(busy)return reply(409,{message:'Navigation en cours'});
 busy=true;
 try{
 const p=await browser();
 if(req.url==='/open'){await p.goto(home,{waitUntil:'domcontentloaded'});await clickNamed(p,'Se connecter');return reply(200,{message:'Connecte-toi directement dans Ricardo si nécessaire, puis reviens ici.'});}
 if(!p.url().startsWith('https://www.ricardo.ch/'))await p.goto(home,{waitUntil:'domcontentloaded'});
 if(!await clickNamed(p,'Favoris')){await p.goto(home,{waitUntil:'domcontentloaded'});if(!await clickNamed(p,'Favoris'))throw Error('Favoris non détectés. Ouvre-les manuellement dans Ricardo.');}
 await p.waitForTimeout(1000);
 const found=await clickNamed(p,'Recherches');
 return reply(200,{message:found?'Onglet Recherches cliqué. Vérifie que tes recherches enregistrées sont visibles.':'Favoris ouverts, onglet Recherches non détecté. Vérifie la connexion et ouvre Recherches manuellement.'});
 }catch(e){return reply(500,{message:e.message});}finally{busy=false;}
}).listen(8765,'127.0.0.1',()=>console.log(origin));
