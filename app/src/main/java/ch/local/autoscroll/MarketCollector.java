package ch.local.autoscroll;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

final class MarketCollector {
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final String PREFIX="com.qxl.Client:id/component.product-card.";
    private static final String[] FIELDS={"title","brand_candidate","auction_price_raw","bid_count_raw","buy_now_price_raw","delivery","end_status","unclassified_prices"};
    private static volatile long session=0;
    private static volatile int uniqueCount=0, samples=0, emptySamples=0, errors=0;
    private static final Set<String> ids=new HashSet<>();
    static int count(){return uniqueCount;}
    static String live(){return uniqueCount+" ID · "+samples+" relevés · "+errors+" erreurs";}
    static String diagnostic(Context c){return c.getSharedPreferences("market_v62",0).getString("collector_diag",live());}
    static void failure(Context c,String reason){final long s=session;if(s==0)return;worker.execute(()->{if(sessionId(c)==s){errors++;saveStats(c);android.util.Log.w("MarketCollector",reason);}});}
    private static void saveStats(Context c){c.getSharedPreferences("market_v62",0).edit().putString("collector_diag",live()+" · "+emptySamples+" relevés sans ID").apply();}
    static long sessionId(Context c){return c.getSharedPreferences("market_v62",0).getLong("session",0);}
    static String historyStats(Context c){try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT COUNT(*),COUNT(DISTINCT id),COUNT(DISTINCT session),MIN(session),MAX(session) FROM cards",null)){if(r.moveToFirst())return r.getLong(0)+" observations · "+r.getLong(1)+" ID uniques · "+r.getLong(2)+" sessions · première "+(r.isNull(3)?"—":new java.util.Date(r.getLong(3)))+" · dernière "+(r.isNull(4)?"—":new java.util.Date(r.getLong(4)));}catch(Exception e){return "Historique inaccessible : "+e.getClass().getSimpleName();}return "Historique vide";}
    static void begin(Context c){
        session=System.currentTimeMillis();
        c.getSharedPreferences("market_v62",0).edit().putLong("session",session).remove("collector_diag").apply();
        final long s=session;worker.execute(()->{if(sessionId(c)==s){ids.clear();uniqueCount=samples=emptySamples=errors=0;saveStats(c);}});
    }
    static void end(Context c,Runnable after){session=0;worker.execute(()->{saveStats(c);try{JSONArray rows=latest(c);int incomplete=0,missing=0;for(int i=0;i<rows.length();i++){JSONObject a=rows.getJSONObject(i);if(incomplete(a))incomplete++;if(!hasPrice(a))missing++;}String report=diagnostic(c)+" · "+incomplete+" incomplets · "+missing+" sans prix";c.getSharedPreferences("market_v62",0).edit().putString("collector_diag",report).apply();}catch(Exception e){android.util.Log.w("MarketCollector","Quality summary unavailable",e);}new android.os.Handler(android.os.Looper.getMainLooper()).post(after);});}
    static void drain()throws Exception{worker.submit(()->{}).get();}
    static SQLiteDatabase db(Context c){
        SQLiteDatabase d=c.openOrCreateDatabase("market_v62.db",Context.MODE_PRIVATE,null);
        d.execSQL("CREATE TABLE IF NOT EXISTS cards (session INTEGER NOT NULL,id TEXT NOT NULL,favorite TEXT NOT NULL,seen INTEGER NOT NULL,payload TEXT NOT NULL,PRIMARY KEY(session,id,favorite))");
        d.execSQL("CREATE INDEX IF NOT EXISTS cards_id_session ON cards(id,session)");
        return d;
    }
    private static String str(JSONObject o,String k){return o.optString(k,"");}
    private static String parent(String p){int i=p.lastIndexOf('/');return i<0?"":p.substring(0,i);}
    private static String value(JSONObject n){return str(n,"text");}
    private static boolean below(String p,String root){return p.startsWith(root+"/");}
    private static String type(JSONObject n){String id=str(n,"view_resource_id");return id.startsWith(PREFIX)?id.substring(PREFIX.length()):"";}
    private static void put(JSONObject o,String k,String v)throws JSONException{if(!v.trim().isEmpty())o.put(k,v);}
    static boolean hasPrice(JSONObject row){
        return !row.optString("auction_price_raw","").trim().isEmpty()||!row.optString("buy_now_price_raw","").trim().isEmpty();
    }
    static boolean incomplete(JSONObject row){return row.optString("title","").trim().isEmpty()||!hasPrice(row);}
    static void markQuality(JSONObject row)throws JSONException{
        JSONArray missing=new JSONArray();if(row.optString("title","").trim().isEmpty())missing.put("title");if(!hasPrice(row))missing.put("price");
        row.put("partial",missing.length()>0);row.put("price_missing",!hasPrice(row));row.put("missing_fields",missing);
    }
    // Only explicitly identified article cards are parsed. Price labels must be inside the same price block.
    static JSONArray parse(JSONArray nodes)throws JSONException{
        LinkedHashMap<String,JSONObject> byPath=new LinkedHashMap<>();
        for(int i=0;i<nodes.length();i++){JSONObject n=nodes.optJSONObject(i);if(n!=null)byPath.put(str(n,"path"),n);}
        JSONArray result=new JSONArray();
        for(JSONObject idNode:byPath.values()){
            if(!"article-id".equals(type(idNode))||!value(idNode).matches("[0-9]{6,15}"))continue;
            String root=parent(str(idNode,"path"));if(root.isEmpty())continue;
            JSONObject card=new JSONObject();card.put("id",value(idNode));
            JSONArray unknown=new JSONArray();String titlePath="";
            for(Map.Entry<String,JSONObject> e:byPath.entrySet()){
                String p=e.getKey();JSONObject n=e.getValue();if(!below(p,root))continue;
                switch(type(n)){
                case "title":put(card,"title",value(n));titlePath=p;if(value(n).length()>=60)card.put("title_possibly_truncated",true);break;
                case "delivery":put(card,"delivery",value(n));break;
                case "end-status":put(card,"end_status",value(n));break;
                case "price":
                    String amount="",label="";
                    JSONArray raw=new JSONArray();
                    for(Map.Entry<String,JSONObject> child:byPath.entrySet()){
                        if(!below(child.getKey(),p))continue;
                        String t=value(child.getValue()).trim();if(t.isEmpty())continue;raw.put(t);
                        if(t.matches("(?:CHF\\s*)?[0-9][0-9'’., ]*"))amount=t;
                        else if(t.matches("(?i)\\([0-9]+\\s+bids?\\)")||t.equalsIgnoreCase("Buy now"))label=t;
                    }
                    if(!amount.isEmpty()&&label.equalsIgnoreCase("Buy now"))put(card,"buy_now_price_raw",amount);
                    else if(!amount.isEmpty()&&label.matches("(?i)\\([0-9]+\\s+bids?\\)")){
                        put(card,"auction_price_raw",amount);put(card,"bid_count_raw",label);
                    }else if(raw.length()>0)unknown.put(raw);
                    break;
                default:break;
                }
            }
            // The unlabelled immediate sibling after title is a candidate, not a verified brand.
            if(!titlePath.isEmpty())try{
                int childIndex=Integer.parseInt(titlePath.substring(titlePath.lastIndexOf('/')+1));
                JSONObject brand=byPath.get(parent(titlePath)+"/"+(childIndex+1));
                if(brand!=null&&type(brand).isEmpty()&&brand.optInt("children",-1)==0)put(card,"brand_candidate",value(brand));
            }catch(NumberFormatException ignored){}
            if(unknown.length()>0)card.put("unclassified_prices",unknown);
            markQuality(card);
            result.put(card);
        }
        return result;
    }
    static void submit(Context context,JSONArray nodes,String favorite){
        final long s=session;if(s==0||favorite==null||favorite.isEmpty())return;
        final Context c=context.getApplicationContext();final long seen=System.currentTimeMillis();
        worker.execute(()->{
            try{
                JSONArray cards=parse(nodes);
                if(sessionId(c)==s){samples++;if(cards.length()==0){emptySamples++;saveStats(c);}}
                if(cards.length()==0)return;
                try(SQLiteDatabase d=db(c)){
                    d.beginTransaction();
                    try{
                        for(int i=0;i<cards.length();i++){
                            JSONObject card=cards.getJSONObject(i);
                            String id=card.getString("id");
                            String[] args={String.valueOf(s),id,favorite};
                            // Keep fields only from the same session, ID and favorite. Record the timestamp of each field.
                            JSONObject stamps=new JSONObject();
                            for(String f:FIELDS)if(card.has(f))stamps.put(f,seen);
                            try(Cursor old=d.rawQuery("SELECT payload,seen FROM cards WHERE session=? AND id=? AND favorite=?",args)){
                                if(old.moveToFirst()){
                                    JSONObject previous=new JSONObject(old.getString(0));
                                    JSONObject previousStamps=previous.optJSONObject("field_observed_at_ms");
                                    for(String f:FIELDS)if(!card.has(f)&&previous.has(f)){
                                        // Auction price and bid count are one observation; never mix mismatched pairs.
                                        if((f.equals("auction_price_raw")||f.equals("bid_count_raw"))&&(card.has("auction_price_raw")||card.has("bid_count_raw")))continue;
                                        card.put(f,previous.get(f));stamps.put(f,previousStamps==null?old.getLong(1):previousStamps.optLong(f,old.getLong(1)));
                                    }
                                    if(!stamps.has("title")||stamps.optLong("title")!=seen)if(previous.optBoolean("title_possibly_truncated"))card.put("title_possibly_truncated",true);
                                }
                            }
                            markQuality(card);card.put("field_observed_at_ms",stamps);
                            ContentValues v=new ContentValues();v.put("session",s);v.put("id",id);v.put("favorite",favorite);v.put("seen",seen);v.put("payload",card.toString());
                            if(d.insertWithOnConflict("cards",null,v,SQLiteDatabase.CONFLICT_REPLACE)<0)throw new IOException("SQLite insert failed");
                        }
                        d.setTransactionSuccessful();
                    }finally{d.endTransaction();}
                }
                if(sessionId(c)==s){for(int i=0;i<cards.length();i++)ids.add(cards.getJSONObject(i).getString("id"));uniqueCount=ids.size();saveStats(c);}
            }catch(Exception e){if(sessionId(c)==s){errors++;saveStats(c);}android.util.Log.e("MarketCollector","Collecte impossible",e);}
        });
    }
    static JSONArray latest(Context c)throws Exception{
        long s=sessionId(c);LinkedHashMap<String,JSONObject> unique=new LinkedHashMap<>();
        try(SQLiteDatabase d=db(c);Cursor rows=d.rawQuery("SELECT id,favorite,seen,payload,(SELECT MIN(prior.session) FROM cards prior WHERE prior.id=cards.id) FROM cards WHERE session=? ORDER BY seen DESC",new String[]{String.valueOf(s)})){
            while(rows.moveToNext()){
                String id=rows.getString(0),fav=rows.getString(1);JSONObject item=new JSONObject(rows.getString(3));markQuality(item);
                item.put("observed_at_ms",rows.getLong(2));long first=rows.getLong(4);item.put("first_local_session_ms",first);item.put("new_to_local_history",first==s);JSONObject old=unique.get(id);
                if(old==null){item.put("favorites",new JSONArray().put(fav));unique.put(id,item);}
                else{
                    JSONArray favorites=old.getJSONArray("favorites");boolean has=false;
                    for(int j=0;j<favorites.length();j++)if(fav.equals(favorites.optString(j)))has=true;
                    if(!has)favorites.put(fav);
                    if(old.optBoolean("partial")&&!item.optBoolean("partial")){item.put("favorites",favorites);unique.put(id,item);}
                    else if(old.optBoolean("partial")){JSONObject stamps=old.optJSONObject("field_observed_at_ms");if(stamps==null)stamps=new JSONObject();JSONObject incoming=item.optJSONObject("field_observed_at_ms");for(String f:FIELDS)if(!old.has(f)&&item.has(f)){
                        if((f.equals("auction_price_raw")||f.equals("bid_count_raw"))&&(old.has("auction_price_raw")||old.has("bid_count_raw")))continue;
                        old.put(f,item.get(f));stamps.put(f,incoming==null?item.optLong("observed_at_ms"):incoming.optLong(f,item.optLong("observed_at_ms")));
                    }old.put("field_observed_at_ms",stamps);markQuality(old);}
                }
            }
        }
        JSONArray result=new JSONArray();for(JSONObject item:unique.values())result.put(item);return result;
    }
    static String summary(Context c){
        try{JSONArray a=latest(c);int full=0;for(int i=0;i<a.length();i++)if(!a.getJSONObject(i).optBoolean("partial"))full++;
            int noPrice=0;for(int i=0;i<a.length();i++)if(!hasPrice(a.getJSONObject(i)))noPrice++;return a.length()+" ID uniques · "+full+" avec titre et prix · "+(a.length()-full)+" incomplets · "+noPrice+" sans prix";
        }catch(Exception e){return "Collecte indisponible";}
    }
    private static String csv(String s){
        // Prevent spreadsheet formula execution without changing the original JSON title.
        if(s.matches("(?s)^[=+@\\-\\t\\r].*"))s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
    static void exportHistory(Context c,OutputStream out)throws Exception{
        worker.submit(()->{}).get();
        try(SQLiteDatabase d=db(c);Cursor rows=d.rawQuery("SELECT session,id,favorite,seen,payload FROM cards ORDER BY session,id,favorite",null);
            BufferedWriter w=new BufferedWriter(new OutputStreamWriter(out,StandardCharsets.UTF_8))){
            while(rows.moveToNext()){
                JSONObject item=new JSONObject(rows.getString(4));markQuality(item);item.put("session_started_ms",rows.getLong(0));item.put("id",rows.getString(1));item.put("favorite",rows.getString(2));item.put("observed_at_ms",rows.getLong(3));
                w.write(item.toString());w.newLine();
            }w.flush();
        }
    }
    static void export(Context c,OutputStream out,boolean asCsv)throws Exception{
        worker.submit(()->{}).get();
        JSONArray rows=latest(c);
        if(!asCsv){
            JSONObject root=new JSONObject();root.put("schema",1);root.put("app_version","8.10");root.put("session_started_ms",sessionId(c));
            root.put("note","Prix et dates bruts affichés; absence de champ non interprétée; brand_candidate non confirmé; partial signifie titre ou prix absent; missing_fields détaille les champs manquants. Titres de 60 caractères potentiellement tronqués. Dates par champ lorsque disponibles. Historique par session, pas prix de vente final. new_to_local_history signifie jamais vu dans les sessions locales conservées, pas nécessairement nouvelle annonce Ricardo. Couverture non exhaustive.");
            root.put("collector_diagnostic",diagnostic(c));MarketReview.addLinks(rows);root.put("articles",rows);out.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
        }else{
            StringBuilder b=new StringBuilder("\uFEFFid;favorites;observed_at_ms;partial");
            for(String f:FIELDS)b.append(';').append(f);b.append(";title_possibly_truncated;field_observed_at_ms;first_local_session_ms;new_to_local_history;ricardo_url_candidate\r\n");
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);b.append(csv(str(row,"id"))).append(';').append(csv(row.getJSONArray("favorites").toString())).append(';').append(row.optLong("observed_at_ms")).append(';').append(row.optBoolean("partial"));
                for(String f:FIELDS)b.append(';').append(csv(str(row,f)));b.append(';').append(row.optBoolean("title_possibly_truncated")).append(';').append(csv(str(row,"field_observed_at_ms"))).append(';').append(row.optLong("first_local_session_ms")).append(';').append(row.optBoolean("new_to_local_history")).append(';').append(csv(MarketReview.link(str(row,"id")))).append("\r\n");
            }
            out.write(b.toString().getBytes(StandardCharsets.UTF_8));
        }
        out.flush();
    }
}
