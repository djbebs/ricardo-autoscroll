package ch.local.autoscroll;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.util.*;
import java.text.SimpleDateFormat;

final class MarketTimeline {
 static SQLiteDatabase db(Context c){
  SQLiteDatabase d=MarketCollector.db(c);
  d.execSQL("CREATE TABLE IF NOT EXISTS activity_events_v73(event_id INTEGER PRIMARY KEY AUTOINCREMENT, at_ms INTEGER NOT NULL, kind TEXT NOT NULL, summary TEXT NOT NULL)");
  d.execSQL("CREATE TABLE IF NOT EXISTS activity_article_v73(event_id INTEGER NOT NULL,id TEXT NOT NULL,PRIMARY KEY(event_id,id))");
  d.execSQL("CREATE INDEX IF NOT EXISTS activity_article_id_v73 ON activity_article_v73(id,event_id)");
  return d;
 }
 static String display(long ms){
  if(ms<=0)return "Non enregistré";
  long rounded=((ms+900000L)/1800000L)*1800000L;
  SimpleDateFormat f=new SimpleDateFormat("dd.MM.yyyy · HH'h'mm",Locale.FRANCE);
  f.setTimeZone(TimeZone.getTimeZone("Europe/Zurich"));return f.format(new Date(rounded));
 }
 static String analysisTitle(long ms,String ref){return "Ricardo "+display(ms)+(ref==null||ref.isEmpty()?"":" · "+ref);}
 static String filenameDate(long ms){long rounded=((ms+900000L)/1800000L)*1800000L;SimpleDateFormat f=new SimpleDateFormat("yyyyMMdd_HHmm",Locale.ROOT);f.setTimeZone(TimeZone.getTimeZone("Europe/Zurich"));return f.format(new Date(rounded));}
 static LinkedHashSet<String> ids(JSONObject doc){
  LinkedHashSet<String> out=new LinkedHashSet<>();
  for(String key:new String[]{"articles","new_articles","changed_articles"}){JSONArray a=doc.optJSONArray(key);if(a==null)continue;for(int i=0;i<a.length();i++){JSONObject row=a.optJSONObject(i);if(row!=null){String id=row.optString("id");if(id.matches("[0-9]{6,15}"))out.add(id);}}}return out;
 }
 static void record(Context c,String kind,String summary,Collection<String> ids){
  try(SQLiteDatabase d=db(c)){d.beginTransaction();try{
   ContentValues v=new ContentValues();v.put("at_ms",System.currentTimeMillis());v.put("kind",kind);v.put("summary",summary);
   long event=d.insertOrThrow("activity_events_v73",null,v);
   if(ids!=null)for(String id:ids){ContentValues a=new ContentValues();a.put("event_id",event);a.put("id",id);d.insertOrThrow("activity_article_v73",null,a);}
   d.setTransactionSuccessful();
  }finally{d.endTransaction();}}catch(Exception e){android.util.Log.e("AutoScroll","Historique activité non enregistré",e);}
 }
 static void exported(Context c,String kind,String scope,Collection<String> ids){record(c,kind,ids.size()+" annonces · "+scopeLabel(scope),ids);}
 static void exported(Context c,String kind,String scope,Collection<String> ids,String title){record(c,kind,ids.size()+" annonces · "+scopeLabel(scope)+"\n"+title,ids);}
 static String scopeLabel(String s){if(s.startsWith("pending:"))return "À analyser";if(s.startsWith("scan:"))return "Fiche individuelle";switch(s){case "opportunities":return "Opportunités et surveillance";case "recommended":return "Recommandations";case "watch":return "Surveillance";case "scanned":return "Scans";case "all":return "Dernière collecte";case "delta":return "Nouveautés et variations";case "new":return "Nouveautés";case "changes":return "Variations";case "incomplete":return "Annonces incomplètes";default:return s;}}
 static String kindLabel(String kind){switch(kind){case "collection":return "Collecte Ricardo terminée";case "prepared":return "Export ChatGPT préparé";case "chatgpt":return "Partage vers ChatGPT lancé";case "chooser":return "Menu de partage ouvert";case "file":return "Fichier JSON enregistré";case "import":return "Résultats importés";default:return kind;}}
 static long latest(Context c,String kind)throws Exception{try(SQLiteDatabase d=db(c);Cursor q=d.rawQuery("SELECT MAX(at_ms) FROM activity_events_v73 WHERE kind=?",new String[]{kind})){return q.moveToFirst()?q.getLong(0):0;}}
 static long legacyImport(Context c)throws Exception{
  long result=0;try(SQLiteDatabase d=MarketCollector.db(c)){
   // The recommendations table may not exist before the first import.
   try(Cursor t=d.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='recommendations'",null)){if(!t.moveToFirst())return 0;}
   try(Cursor q=d.rawQuery("SELECT payload FROM recommendations",null)){while(q.moveToNext())result=Math.max(result,new JSONObject(q.getString(0)).optLong("imported_at_ms"));}
  }return result;
 }
 static String dashboard(Context c)throws Exception{
  long collection=c.getSharedPreferences("session_v5",0).getLong("finished",0);
  collection=Math.max(collection,latest(c,"collection"));
  long shared=latest(c,"chatgpt"),prepared=latest(c,"prepared"),chooser=latest(c,"chooser"),file=latest(c,"file"),imported=Math.max(latest(c,"import"),legacyImport(c));
  return "Dernière collecte : "+display(collection)+"\nDernier partage ChatGPT : "+display(shared)+"\nDernier import : "+display(imported)+(prepared>shared?"\nExport préparé : "+display(prepared):"")+(chooser>shared?"\nMenu de partage : "+display(chooser):"")+(file>0?"\nDernier fichier enregistré : "+display(file):"");
 }
 static ArrayList<String> history(Context c)throws Exception{
  ArrayList<String> rows=new ArrayList<>();try(SQLiteDatabase d=db(c);Cursor q=d.rawQuery("SELECT at_ms,kind,summary FROM activity_events_v73 ORDER BY at_ms DESC,event_id DESC LIMIT 200",null)){while(q.moveToNext())rows.add(display(q.getLong(0))+" · "+kindLabel(q.getString(1))+"\n"+q.getString(2));}return rows;
 }
 static final class Dates{long first,lastPrice,lastExport,lastPrepared,lastFile,lastChange;}
 static Dates article(Context c,String id)throws Exception{
  Dates result=new Dates();try(SQLiteDatabase d=db(c)){
   try(Cursor q=d.rawQuery("SELECT session,seen,payload FROM cards WHERE id=? ORDER BY seen",new String[]{id})){
    Map<String,TreeMap<Long,Double>> prices=new HashMap<>();
    for(String field:MarketReview.PRICE)prices.put(field,new TreeMap<>());
    while(q.moveToNext()){
     long seen=q.getLong(1);result.first=result.first==0?seen:Math.min(result.first,seen);JSONObject row=new JSONObject(q.getString(2));JSONObject stamps=row.optJSONObject("field_observed_at_ms");
     for(String field:MarketReview.PRICE){double value=MarketWorkflow.price(row.optString(field));if(!Double.isFinite(value))continue;long at=stamps==null?seen:stamps.optLong(field,seen);prices.get(field).put(at,value);result.lastPrice=Math.max(result.lastPrice,at);}
    }
    for(TreeMap<Long,Double> series:prices.values()){Double previous=null;for(Map.Entry<Long,Double> p:series.entrySet()){if(previous!=null&&Double.compare(previous,p.getValue())!=0)result.lastChange=Math.max(result.lastChange,p.getKey());previous=p.getValue();}}
   }
   try(Cursor t=d.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='detail_observations'",null)){if(t.moveToFirst())try(Cursor q=d.rawQuery("SELECT seen,payload FROM detail_observations WHERE id=? ORDER BY seen",new String[]{id})){while(q.moveToNext()){JSONObject row=new JSONObject(q.getString(1));long seen=row.optLong("pdp_observed_at_ms",q.getLong(0));result.first=result.first==0?seen:Math.min(result.first,seen);JSONObject fields=row.optJSONObject("fields");if(fields!=null&&MarketCollector.hasPrice(fields))result.lastPrice=Math.max(result.lastPrice,seen);}}}
   try(Cursor q=d.rawQuery("SELECT e.kind,MAX(e.at_ms) FROM activity_article_v73 a JOIN activity_events_v73 e ON e.event_id=a.event_id WHERE a.id=? GROUP BY e.kind",new String[]{id})){while(q.moveToNext()){String kind=q.getString(0);long ms=q.getLong(1);if(kind.equals("chatgpt"))result.lastExport=ms;else if(kind.equals("prepared"))result.lastPrepared=ms;else if(kind.equals("file"))result.lastFile=ms;}}
  }return result;
 }
}
