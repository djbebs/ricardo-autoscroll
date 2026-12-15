package ch.local.autoscroll;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.util.*;
import java.text.Normalizer;

final class MarketEngine {
 static final double DEFAULT_MARGIN=25.0;
 static double target(Context c){return c.getSharedPreferences("cfg",0).getFloat("targetMarginV76",(float)DEFAULT_MARGIN);}
 static double round(double n){return Math.round(n*100.0)/100.0;}
 static boolean number(JSONObject a,String k){return Double.isFinite(a.optDouble(k,Double.NaN));}
 // Calculate only when every input is present. Legacy imports keep their original economics.
 static boolean calculate(JSONObject a,double target)throws JSONException{
  if(!Double.isFinite(target)||target<0||target>10000000)return false;
  for(String k:new String[]{"reference_price_chf","resale_chf","commission_chf","transport_chf","repair_chf","other_cost_chf"})if(!number(a,k)||a.optDouble(k)<0)return false;
  double base=a.getDouble("reference_price_chf"),resale=a.getDouble("resale_chf");
  double costs=a.getDouble("commission_chf")+a.getDouble("transport_chf")+a.getDouble("repair_chf")+a.getDouble("other_cost_chf");
  double available=resale-costs;
  a.put("net_margin_chf",round(available-base));a.put("max_buy_chf",Math.max(0,Math.floor((available-target)*100+1e-7)/100));
  a.put("target_margin_chf",target);a.put("economics_local",true);
  a.put("target_reachable_at_zero",available>=target);return true;
 }
 static boolean oldCopy(JSONObject a){return "REUSED".equals(a.optString("analysis_origin"))||a.optString("analysis_origin").startsWith("import antérieur non revérifié");}
 static boolean sameValue(Object x,Object y)throws JSONException{
  if(x==null||x==JSONObject.NULL)return y==null||y==JSONObject.NULL;
  if(y==null||y==JSONObject.NULL)return false;
  if(x instanceof Number&&y instanceof Number)return Double.compare(((Number)x).doubleValue(),((Number)y).doubleValue())==0;
  if(x instanceof JSONObject&&y instanceof JSONObject){JSONObject a=(JSONObject)x,b=(JSONObject)y;Set<String> keys=new HashSet<>();Iterator<String> i=a.keys();while(i.hasNext())keys.add(i.next());i=b.keys();while(i.hasNext())keys.add(i.next());for(String k:keys)if(!sameValue(a.opt(k),b.opt(k)))return false;return true;}
  if(x instanceof JSONArray&&y instanceof JSONArray){JSONArray a=(JSONArray)x,b=(JSONArray)y;if(a.length()!=b.length())return false;for(int i=0;i<a.length();i++)if(!sameValue(a.opt(i),b.opt(i)))return false;return true;}
  return x.equals(y);
 }
 static boolean sameAnalysis(JSONObject a,JSONObject b)throws JSONException{
  if(a==null||b==null)return false;
  // Compare substantive payload, not provenance, import date or batch bookkeeping.
  for(String k:new String[]{"decision","analysis_level","reason","brand","model","condition_report","confidence","reference_price_mode","reference_price_source_url","reference_price_checked_date","reference_price_chf","max_buy_chf","resale_chf","net_margin_chf","repair_chf","repair_minutes","commission_chf","transport_chf","transport","transport_method","transport_certainty","other_cost_chf","target_margin_chf","checks","comparables","seasonality","analysis_evidence"})if(!sameValue(a.opt(k),b.opt(k)))return false;
  return true;
 }
 static boolean meaningful(JSONObject a){
  if(MarketWorkflow.level(a)==2)return true;
  if(MarketWorkflow.level(a)==0)return false;
  // Keep a preliminary result when it contains concrete new information.
  return a.optJSONObject("analysis_evidence")!=null||number(a,"reference_price_chf")||MarketWorkflow.hasText(a,"condition_report")||MarketWorkflow.hasText(a,"model")||(a.optJSONArray("comparables")!=null&&a.optJSONArray("comparables").length()>0);
 }
 static final class Stats{
  int taskCount=-1,batchUseful=-1,batchReturned=-1,batchDeep=-1;int opportunities=0;double bestOpportunity=Double.NEGATIVE_INFINITY;int received,saved,newDeep,updatedDeep,newPreliminary,updatedPreliminary,reused,untreated,protectedCount,unchanged,noEvidence;
  final Set<String> changedIds=new LinkedHashSet<>(),receivedIds=new LinkedHashSet<>();final Map<String,Integer> changedLevels=new HashMap<>();String batch="";
  int ignored(){return received-saved;}
  String summary(){return (batch.isEmpty()?"Lot ancien ou non associé":"Lot "+batch)+(taskCount>=0?"\n"+taskCount+" tâches · "+batchDeep+" approfondies dans ce lot · "+(taskCount-batchDeep)+" à finaliser\n"+batchReturned+" ID avec résultat enregistré · "+(taskCount-batchReturned)+" sans résultat enregistré":"")+"\n"+opportunities+" opportunités enregistrées ou actualisées"+(opportunities>0?" · meilleure marge "+round(bestOpportunity)+" CHF":"")+"\n\nCET IMPORT\n"+received+" résultats reçus · "+saved+" modifications utiles\n"+newDeep+" nouvelles approfondies · "+updatedDeep+" approfondies actualisées\n"+newPreliminary+" nouvelles préliminaires · "+updatedPreliminary+" préliminaires actualisées\n\nIGNORÉES\n"+reused+" reconduites · "+unchanged+" identiques\n"+untreated+" lignes AUCUNE · "+protectedCount+" protégées · "+noEvidence+" sans information exploitable";}

 }
 // Return why an item must not replace the existing analysis.
 static String skip(JSONObject previous,JSONObject a)throws JSONException{
  if(oldCopy(a))return "reused";
  if(MarketWorkflow.level(a)==0)return "untreated";
  if(MarketWorkflow.level(previous)>MarketWorkflow.level(a))return "protected";
  if(sameAnalysis(previous,a))return "unchanged";
  if(!meaningful(a))return "no_evidence";
  // A partial new response must not erase previously retained facts.
  if(previous!=null&&MarketWorkflow.level(previous)==1&&MarketWorkflow.level(a)==1){
   for(String k:new String[]{"analysis_evidence","reference_price_chf","reference_price_mode","reference_price_source_url","reference_price_checked_date","comparables","brand","model","condition_report","checks","transport"}){
    Object v=previous.opt(k),n=a.opt(k);
    if(v==null||v==JSONObject.NULL||(v instanceof JSONArray&&((JSONArray)v).length()==0))continue;
    if(n==null||n==JSONObject.NULL||(n instanceof JSONArray&&((JSONArray)n).length()==0))return "protected";
   }
  }
  return "";
 }
 static void count(Stats s,JSONObject previous,JSONObject a,String skip){
  s.received++;s.receivedIds.add(a.optString("id"));switch(skip){case "reused":s.reused++;return;case "untreated":s.untreated++;return;case "protected":s.protectedCount++;return;case "unchanged":s.unchanged++;return;case "no_evidence":s.noEvidence++;return;}
  s.saved++;if(MarketWorkflow.level(a)==2&&Arrays.asList("ACHETER","SURVEILLER").contains(MarketWorkflow.effectiveDecision(a))&&number(a,"net_margin_chf")&&number(a,"max_buy_chf")&&number(a,"reference_price_chf")&&a.optDouble("reference_price_chf")<=a.optDouble("max_buy_chf")&&a.optDouble("net_margin_chf")>=a.optDouble("target_margin_chf",DEFAULT_MARGIN)){s.opportunities++;s.bestOpportunity=Math.max(s.bestOpportunity,a.optDouble("net_margin_chf"));}s.changedIds.add(a.optString("id"));s.changedLevels.put(a.optString("id"),MarketWorkflow.level(a));int old=MarketWorkflow.level(previous),now=MarketWorkflow.level(a);
  if(now==2){if(old<2)s.newDeep++;else s.updatedDeep++;}else if(old==0)s.newPreliminary++;else s.updatedPreliminary++;
 }
 static void tables(SQLiteDatabase d){
  d.execSQL("CREATE TABLE IF NOT EXISTS analysis_batches_v76(batch_id TEXT PRIMARY KEY,reference TEXT NOT NULL,scope TEXT NOT NULL,at_ms INTEGER NOT NULL,target REAL NOT NULL)");
  d.execSQL("CREATE TABLE IF NOT EXISTS analysis_batch_items_v76(batch_id TEXT NOT NULL,id TEXT NOT NULL,PRIMARY KEY(batch_id,id))");
  d.execSQL("CREATE TABLE IF NOT EXISTS analysis_batch_results_v76(batch_id TEXT NOT NULL,id TEXT NOT NULL,PRIMARY KEY(batch_id,id))");
  d.execSQL("CREATE TABLE IF NOT EXISTS analysis_batch_received_v77(batch_id TEXT NOT NULL,id TEXT NOT NULL,PRIMARY KEY(batch_id,id))");
  d.execSQL("CREATE INDEX IF NOT EXISTS batch_items_by_id_v76 ON analysis_batch_items_v76(id,batch_id)");
  d.execSQL("CREATE TABLE IF NOT EXISTS analysis_imports_v76(at_ms INTEGER NOT NULL,batch_id TEXT,summary TEXT NOT NULL)");
 }
 static void recordBatch(Context c,String id,String ref,String scope,long at,Set<String> ids,double target)throws Exception{
  try(SQLiteDatabase d=MarketCollector.db(c)){tables(d);d.beginTransaction();try{
   ContentValues v=new ContentValues();v.put("batch_id",id);v.put("reference",ref);v.put("scope",scope);v.put("at_ms",at);v.put("target",target);d.insertOrThrow("analysis_batches_v76",null,v);
   for(String item:ids){ContentValues row=new ContentValues();row.put("batch_id",id);row.put("id",item);d.insertOrThrow("analysis_batch_items_v76",null,row);}
   d.setTransactionSuccessful();
  }finally{d.endTransaction();}}
 }
 static double batchTarget(SQLiteDatabase d,String batch)throws Exception{
  tables(d);try(Cursor q=d.rawQuery("SELECT target FROM analysis_batches_v76 WHERE batch_id=?",new String[]{batch})){if(!q.moveToFirst())throw new java.io.IOException("Lot inconnu : "+batch);return q.getDouble(0);}
 }
 static String batchReference(SQLiteDatabase d,String batch)throws Exception{
  if(batch.isEmpty())return "";tables(d);try(Cursor q=d.rawQuery("SELECT reference FROM analysis_batches_v76 WHERE batch_id=?",new String[]{batch})){return q.moveToFirst()?q.getString(0):"";}
 }
 static void checkItem(SQLiteDatabase d,String batch,String id)throws Exception{
  if(batch.isEmpty())return;
  try(Cursor q=d.rawQuery("SELECT 1 FROM analysis_batch_items_v76 WHERE batch_id=? AND id=?",new String[]{batch,id})){if(!q.moveToFirst())throw new java.io.IOException("ID hors lot : "+id);}
 }
 static Map<String,Long> lastBatchTimes(Context c,String filter)throws Exception{
  Map<String,Long> out=new HashMap<>();try(SQLiteDatabase d=MarketCollector.db(c)){tables(d);try(Cursor q=d.rawQuery("SELECT i.id,MAX(b.at_ms) FROM analysis_batch_items_v76 i JOIN analysis_batches_v76 b ON b.batch_id=i.batch_id WHERE b.scope LIKE ? GROUP BY i.id",new String[]{"all".equals(filter)?"pending:%":"pending:"+filter+":%"})){while(q.moveToNext())out.put(q.getString(0),q.getLong(1));}}return out;
 }
 static void batchStats(SQLiteDatabase d,String batch,Stats s,boolean commit)throws Exception{
  if(batch.isEmpty())return;
  try(Cursor q=d.rawQuery("SELECT COUNT(*) FROM analysis_batch_items_v76 WHERE batch_id=?",new String[]{batch})){if(q.moveToFirst())s.taskCount=q.getInt(0);}
  Set<String> useful=new HashSet<>(s.changedIds);try(Cursor q=d.rawQuery("SELECT id FROM analysis_batch_results_v76 WHERE batch_id=?",new String[]{batch})){while(q.moveToNext())useful.add(q.getString(0));}
  s.batchUseful=useful.size();
  Set<String> returned=new HashSet<>(useful);returned.addAll(s.receivedIds);try(Cursor q=d.rawQuery("SELECT id FROM analysis_batch_received_v77 WHERE batch_id=?",new String[]{batch})){while(q.moveToNext())returned.add(q.getString(0));}s.batchReturned=returned.size();
  s.batchDeep=0;try(Cursor q=d.rawQuery("SELECT i.id,r.payload FROM analysis_batch_items_v76 i LEFT JOIN recommendations r ON r.id=i.id WHERE i.batch_id=?",new String[]{batch})){while(q.moveToNext()){String id=q.getString(0);int level=s.changedLevels.containsKey(id)?s.changedLevels.get(id):MarketWorkflow.level(q.isNull(1)?null:new JSONObject(q.getString(1)));if(level==2)s.batchDeep++;}}
  if(commit)for(String id:s.receivedIds){ContentValues v=new ContentValues();v.put("batch_id",batch);v.put("id",id);d.insertWithOnConflict("analysis_batch_received_v77",null,v,SQLiteDatabase.CONFLICT_IGNORE);}
  if(commit)for(String id:s.changedIds){ContentValues v=new ContentValues();v.put("batch_id",batch);v.put("id",id);d.insertWithOnConflict("analysis_batch_results_v76",null,v,SQLiteDatabase.CONFLICT_IGNORE);}
 }
 static void recordImport(SQLiteDatabase d,String batch,Stats s){
  tables(d);ContentValues v=new ContentValues();v.put("at_ms",System.currentTimeMillis());v.put("batch_id",batch);v.put("summary",s.summary());d.insertOrThrow("analysis_imports_v76",null,v);
 }
 static String lastImport(Context c)throws Exception{
  try(SQLiteDatabase d=MarketCollector.db(c)){tables(d);try(Cursor q=d.rawQuery("SELECT at_ms,summary FROM analysis_imports_v76 ORDER BY at_ms DESC,rowid DESC LIMIT 1",null)){return q.moveToFirst()?MarketTimeline.display(q.getLong(0))+"\n"+q.getString(1):"Aucun bilan différentiel enregistré";}}
 }
 // Reuse evidence from the existing persistent recommendation store and its history.
 // Library entries are not analysis targets; each preserves the original source and provenance.
 static String norm(String s){return Normalizer.normalize(s.toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}+","").replaceAll("[^a-z0-9]+"," ").trim();}
 static void collect(Map<String,JSONObject> library,JSONObject rec)throws JSONException{
  JSONArray a=rec.optJSONArray("comparables");if(a==null)return;
  for(int i=0;i<a.length();i++){
   JSONObject x=a.optJSONObject(i);if(x==null)continue;
   String u=x.optString("url"),status=x.optString("status"),brand=x.optString("brand"),model=x.optString("model");
   if(!MarketWorkflow.httpsSource(u)||!number(x,"price_chf")||x.optDouble("price_chf")<0||!Arrays.asList("vendu","invendu","en vente").contains(status)||!MarketWorkflow.hasText(x,"model"))continue;
   if(brand.isEmpty()||x.isNull("brand"))continue;
   String id=MarketWorkflow.idFromUrl(u),key=(id.isEmpty()?u:"ricardo:"+id)+"|"+status+"|"+x.optDouble("price_chf");
   if(library.containsKey(key))continue;
   JSONObject entry=new JSONObject(x.toString());entry.put("source_article_id",rec.optString("id"));entry.put("source_imported_at_ms",rec.optLong("imported_at_ms"));entry.put("verification","imported_not_independently_verified");library.put(key,entry);
  }
 }
 static LinkedHashMap<String,JSONObject> library(Context c)throws Exception{
  LinkedHashMap<String,JSONObject> map=new LinkedHashMap<>();
  try(SQLiteDatabase d=MarketCollector.db(c)){
   try(Cursor t=d.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='recommendations'",null)){if(!t.moveToFirst())return map;}
   try(Cursor q=d.rawQuery("SELECT payload FROM recommendations ORDER BY rowid DESC",null)){while(q.moveToNext())collect(map,new JSONObject(q.getString(0)));}
   try(Cursor t=d.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='recommendation_history'",null)){if(t.moveToFirst())try(Cursor q=d.rawQuery("SELECT payload FROM recommendation_history ORDER BY archived_at DESC",null)){while(q.moveToNext())collect(map,new JSONObject(q.getString(0)));}}
  }return map;
 }
 static int libraryCount(Context c)throws Exception{return library(c).size();}
 static JSONArray relevant(Context c,JSONArray tasks)throws Exception{
  Map<String,JSONObject> all=library(c);LinkedHashMap<String,JSONObject> chosen=new LinkedHashMap<>();
  for(int i=0;i<tasks.length()&&chosen.size()<100;i++){
   JSONObject row=tasks.getJSONObject(i),prior=row.optJSONObject("recommendation");
   String title=" "+norm(row.optString("title",row.optString("title_raw","")))+" ",brand=prior==null?"":norm(prior.optString("brand")),model=prior==null?"":norm(prior.optString("model"));
   ArrayList<Map.Entry<String,JSONObject>> candidates=new ArrayList<>();
   for(Map.Entry<String,JSONObject> e:all.entrySet()){
    JSONObject v=e.getValue();String b=norm(v.optString("brand"));if(b.length()<2||!(b.equals(brand)||title.contains(" "+b+" ")))continue;
    if(row.optString("id").equals(MarketWorkflow.idFromUrl(v.optString("url"))))continue;candidates.add(e);
   }
   candidates.sort((x,y)->Integer.compare(score(y.getValue(),title,model),score(x.getValue(),title,model)));
   for(int j=0;j<Math.min(4,candidates.size())&&chosen.size()<100;j++){Map.Entry<String,JSONObject> e=candidates.get(j);chosen.put(e.getKey(),e.getValue());}
  }
  JSONArray refs=new JSONArray();for(JSONObject v:chosen.values())refs.put(v);return refs;
 }
 static int score(JSONObject v,String title,String model){
  String m=norm(v.optString("model"));int n=0;if(!m.isEmpty()&&(model.equals(m)||title.contains(" "+m+" ")))n+=10;
  for(String t:m.split(" "))if(t.length()>=3&&title.contains(" "+t+" "))n++;
  if("vendu".equals(v.optString("status")))n+=2;return n;
 }
 // Missing fields are a structural checklist, not independent verification.
 static boolean listingEvidence(JSONObject a){
  if(a==null)return false;JSONObject ev=a.optJSONObject("analysis_evidence");
  return ev!=null&&a.optString("id").equals(MarketWorkflow.idFromUrl(ev.optString("listing_url")))&&MarketWorkflow.hasText(ev,"findings")&&ev.optString("checked_date").matches("[0-9]{4}-[0-9]{2}-[0-9]{2}");
 }
 static boolean priceEvidence(JSONObject a){
  if(a==null)return false;String mode=a.optString("reference_price_mode");
  return number(a,"reference_price_chf")&&a.optDouble("reference_price_chf")>=0&&("auction".equals(mode)||"buy_now".equals(mode))&&a.optString("id").equals(MarketWorkflow.idFromUrl(a.optString("reference_price_source_url")))&&a.optString("reference_price_checked_date").matches("[0-9]{4}-[0-9]{2}-[0-9]{2}");
 }
 static boolean comparableEvidence(JSONObject a){
  if(a==null)return false;JSONArray comps=a.optJSONArray("comparables");if(comps==null)return false;
  for(int i=0;i<comps.length();i++){JSONObject x=comps.optJSONObject(i);if(x!=null&&number(x,"price_chf")&&x.optDouble("price_chf")>=0&&MarketWorkflow.httpsSource(x.optString("url"))&&MarketWorkflow.hasText(x,"model")&&!a.optString("id").equals(MarketWorkflow.idFromUrl(x.optString("url")))&&Arrays.asList("vendu","invendu","en vente").contains(x.optString("status"))&&Arrays.asList("exact","proche").contains(x.optString("comparability")))return true;}
  return false;
 }
 static JSONArray missing(JSONObject a){
  JSONArray m=new JSONArray();if(a==null){m.put("Fiche, identification, prix et comparables");return m;}
  if(!MarketWorkflow.needsAnalysis(a))return m;
  if(!listingEvidence(a))m.put("Fiche originale et preuve datée");
  if(!priceEvidence(a))m.put("Prix de référence sourcé et mode de vente");
  if(!MarketWorkflow.hasText(a,"brand")||!MarketWorkflow.hasText(a,"model"))m.put("Marque / modèle à préciser si nécessaire");
  if(!MarketWorkflow.hasText(a,"condition_report"))m.put("État déclaré");
  if(!comparableEvidence(a))m.put("Comparable pertinent et sourcé");
  for(String[] field:new String[][]{{"resale_chf","Valeur de revente"},{"commission_chf","Commission"},{"transport_chf","Transport"},{"repair_chf","Remise en état"},{"other_cost_chf","Autres frais"}})if(!number(a,field[0]))m.put(field[1]);
  if(m.length()==0)m.put("Décision et preuves à finaliser");
  return m;
 }
 static String missingText(JSONObject a){
  JSONArray m=missing(a);ArrayList<String> parts=new ArrayList<>();for(int i=0;i<m.length();i++)parts.add(m.optString(i));return parts.isEmpty()?"Aucun manque structurel détecté":android.text.TextUtils.join(" · ",parts);
 }
 static int readiness(JSONObject a){
  if(a==null)return 0;int score=0;if(listingEvidence(a))score+=5;if(priceEvidence(a))score+=5;if(comparableEvidence(a))score+=5;
  if(MarketWorkflow.hasText(a,"brand"))score++;if(MarketWorkflow.hasText(a,"model"))score++;if(MarketWorkflow.hasText(a,"condition_report"))score++;
  if(number(a,"resale_chf"))score+=2;return score;
 }
 static String researchGroup(JSONObject row,Map<String,JSONObject> refs){
  JSONObject rec=row.optJSONObject("recommendation");String brand=rec==null?"":norm(rec.optString("brand","")),model=rec==null?"":norm(rec.optString("model",""));
  String title=" "+norm(row.optString("title",""))+" ";
  if(brand.isEmpty()||brand.equals("null")){brand="";for(JSONObject v:refs.values()){String b=norm(v.optString("brand",""));if(b.length()>brand.length()&&b.length()>=2&&title.contains(" "+b+" "))brand=b;}}
  if(!brand.isEmpty()){
   // Brand groups are research hints, never evidence of identical products.
   return "Marque : "+brand;
  }
  String cat=row.optString("favorite","");return cat.isEmpty()?"ID : "+row.optString("id"):"Famille : "+cat;
 }
 static JSONArray grouped(Context c,JSONArray rows)throws Exception{
  Map<String,JSONObject> refs=library(c);LinkedHashMap<String,JSONArray> groups=new LinkedHashMap<>();
  for(int i=0;i<rows.length();i++){
   JSONObject row=rows.getJSONObject(i);String group=researchGroup(row,refs);row.put("research_group",group);
   JSONObject rec=row.optJSONObject("recommendation");row.put("analysis_missing",missing(rec));
   if(listingEvidence(rec))row.put("preferred_listing_url",rec.optJSONObject("analysis_evidence").optString("listing_url"));
   row.put("analysis_readiness",readiness(rec));
   JSONArray ids=groups.get(group);if(ids==null){ids=new JSONArray();groups.put(group,ids);}ids.put(row.getString("id"));
  }
  JSONArray result=new JSONArray();for(Map.Entry<String,JSONArray> g:groups.entrySet())result.put(new JSONObject().put("group",g.getKey()).put("task_ids",g.getValue()));return result;
 }
 static final String UNKNOWN_CATEGORY="À catégoriser";
 static String observedCategory(String value,boolean verified){
  String raw=value==null?"":value.trim();
  if(raw.isEmpty()||"null".equalsIgnoreCase(raw))return "";
  java.util.regex.Matcher category=java.util.regex.Pattern.compile("(?i)(?:^|[,;])\\s*(?:category|catégorie|kategorie)\\s*:\\s*(.+?)(?=\\s*[,;]\\s*(?:[^,;:]+\\s*:|(?:from|to|de|à|ab|bis|price|prix|preis)\\b)|$)").matcher(raw);
  boolean categoryFilter=category.find();
  if(categoryFilter)raw=category.group(1).trim();
  else if(raw.matches("(?iu)^\\s*(?:brand|marque|marke)\\s*:\\s*lego\\s*(?:[,;].*)?$"))return "LEGO";
  String key=Normalizer.normalize(raw,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).trim();
  switch(key){
   case "lawnmowers":case "lawn mowers":case "lawn mower":case "tondeuses":case "tondeuses a gazon":case "rasenmaher":return "Tondeuses";
   case "bikes":case "bicycles":case "velos":case "fahrrader":return "Vélos";
   case "lego":return "LEGO";
   case "skis":case "ski":return "Skis";
   case "barbecues":case "barbecue":case "grills":return "Barbecues";
   case "":case "null":case "scan individuel":case "recherche":case "favori":case "aucune":case "a categoriser":return "";
   default:return verified||categoryFilter?raw:"";
  }
 }
 static JSONArray categoryGroups(JSONArray rows)throws JSONException{
  // Groups partition task_ids. An item seen in multiple incompatible searches is
  // flagged for review rather than counted twice or assigned to a guessed category.
  LinkedHashMap<String,JSONObject> groups=new LinkedHashMap<>();
  for(int i=0;i<rows.length();i++){
   JSONObject row=rows.getJSONObject(i);
   String direct=observedCategory(row.optString("category",""),true);
   LinkedHashSet<String> favorites=new LinkedHashSet<>();
   String primary=observedCategory(row.optString("favorite",""),false);
   if(!primary.isEmpty())favorites.add(primary);
   JSONArray observed=row.optJSONArray("favorites");
   if(observed!=null)for(int j=0;j<observed.length();j++){
    String candidate=observedCategory(observed.optString(j),false);
    if(!candidate.isEmpty())favorites.add(candidate);
   }
   String name=!direct.isEmpty()?direct:favorites.size()==1?favorites.iterator().next():UNKNOWN_CATEGORY;
   String source=!direct.isEmpty()?"listing_category":favorites.size()==1?"saved_search":favorites.isEmpty()?"unknown":"conflicting_saved_searches";
   row.put("analysis_category",name).put("analysis_category_source",source);
   if(direct.isEmpty()&&favorites.size()>1)row.put("analysis_category_candidates",new JSONArray(favorites));
   String key=name.toLowerCase(Locale.ROOT);
   JSONObject g=groups.get(key);
   if(g==null){
    g=new JSONObject().put("category",name).put("task_ids",new JSONArray()).put("latest_collection_count",0);
    groups.put(key,g);
   }
   JSONArray ids=g.getJSONArray("task_ids");ids.put(row.getString("id"));g.put("count",ids.length());
   if(row.optBoolean("seen_in_latest_collection"))g.put("latest_collection_count",g.getInt("latest_collection_count")+1);
  }
  JSONArray out=new JSONArray();
  for(JSONObject g:groups.values())out.put(g);
  return out;
 }
 static Set<String> compact(Context c,JSONObject doc,String scope,long at,String reference)throws Exception{
  LinkedHashMap<String,JSONObject> unique=new LinkedHashMap<>();
  for(String k:new String[]{"articles","new_articles","changed_articles"}){JSONArray rows=doc.optJSONArray(k);if(rows==null)continue;for(int i=0;i<rows.length();i++){JSONObject row=rows.getJSONObject(i);String id=row.optString("id");if(id.matches("[0-9]{6,15}")&&!unique.containsKey(id))unique.put(id,row);}}
  JSONArray tasks=new JSONArray();
  boolean pending=scope.startsWith("pending:");
  for(JSONObject row:unique.values()){
   JSONObject prior=row.optJSONObject("recommendation");if(pending&&!MarketWorkflow.needsAnalysis(prior))continue;
   if(pending&&prior!=null&&MarketWorkflow.level(prior)==0)row.remove("recommendation");
   tasks.put(row);
  }
  if(tasks.length()==0)throw new java.io.IOException("Aucune annonce dans ce lot");
  JSONArray refs=relevant(c,tasks);
  LinkedHashSet<String> ids=new LinkedHashSet<>();JSONArray taskIds=new JSONArray();for(int i=0;i<tasks.length();i++){String id=tasks.getJSONObject(i).getString("id");ids.add(id);taskIds.put(id);}
  String batch=UUID.randomUUID().toString();double target=target(c);
  doc.remove("new_articles");doc.remove("changed_articles");doc.put("articles",tasks);doc.put("task_ids",taskIds);doc.put("batch_count",tasks.length());doc.put("reference_library",refs);
  doc.put("batch_id",batch);doc.put("schema",3);doc.put("target_margin_chf",target);doc.put("app_version","8.10");
  if("deals".equals(scope)){
   for(int i=0;i<tasks.length();i++){
    JSONObject row=tasks.getJSONObject(i),prior=row.optJSONObject("recommendation");
    row.remove("price_changes");row.remove("analysis_pending");row.remove("legacy_analysis");
    if(prior!=null){row.put("prior_analysis_level",MarketWorkflow.levelName(MarketWorkflow.level(prior)));row.put("prior_decision",MarketWorkflow.effectiveDecision(prior));}
   }
   doc.put("analysis_goal","profit_opportunities");doc.put("category_groups",categoryGroups(tasks));doc.put("note","Toutes les annonces locales distinctes, y compris l’historique. seen_in_latest_collection indique une observation dans la dernière collecte, pas une disponibilité confirmée. Présélectionner chaque ID et chaque catégorie; approfondir toutes les pistes prometteuses vérifiables sans quota fixe ni obligation de produire une décision pour chaque ID. Les groupes de catégories sont indicatifs et partitionnent le lot. Donner le nombre réellement examiné et approfondi par catégorie. Les analyses précédentes sont des données de travail.");
  }else doc.put("analysis_phase",scope.startsWith("pending:preliminary:")?"valuation":scope.startsWith("pending:none:")?"identification":"complete");
  doc.put("research_groups",grouped(c,tasks));
  doc.put("protocol_note","Analyser uniquement task_ids. reference_library = comparables historiques importés, pas annonces à traiter. Renvoyer uniquement nouveautés ou améliorations, avec batch_id. Les données inconnues restent absentes ou null.");
  return ids;
 }
}
