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
    private static long sessionId(Context c){return c.getSharedPreferences("market_v62",0).getLong("session",0);}
    static void begin(Context c){
        session=System.currentTimeMillis();
        c.getSharedPreferences("market_v62",0).edit().putLong("session",session).apply();
    }
    static void end(Context c){session=0;}
    private static SQLiteDatabase db(Context c){
        SQLiteDatabase d=c.openOrCreateDatabase("market_v62.db",Context.MODE_PRIVATE,null);
        d.execSQL("CREATE TABLE IF NOT EXISTS cards (session INTEGER NOT NULL,id TEXT NOT NULL,favorite TEXT NOT NULL,seen INTEGER NOT NULL,payload TEXT NOT NULL,PRIMARY KEY(session,id,favorite))");
        return d;
    }
    private static String str(JSONObject o,String k){return o.optString(k,"");}
    private static String parent(String p){int i=p.lastIndexOf('/');return i<0?"":p.substring(0,i);}
    private static String value(JSONObject n){return str(n,"text");}
    private static boolean below(String p,String root){return p.startsWith(root+"/");}
    private static String type(JSONObject n){String id=str(n,"view_resource_id");return id.startsWith(PREFIX)?id.substring(PREFIX.length()):"";}
    private static void put(JSONObject o,String k,String v)throws JSONException{if(!v.trim().isEmpty())o.put(k,v);}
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
                case "title":put(card,"title",value(n));titlePath=p;break;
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
            card.put("partial",!card.has("title"));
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
                if(cards.length()==0)return;
                try(SQLiteDatabase d=db(c)){
                    d.beginTransaction();
                    try{
                        for(int i=0;i<cards.length();i++){
                            JSONObject card=cards.getJSONObject(i);
                            String id=card.getString("id");
                            String[] args={String.valueOf(s),id,favorite};
                            // Preserve a previously complete observation when a card scrolls out of view.
                            if(card.optBoolean("partial")){
                                try(Cursor old=d.rawQuery("SELECT payload FROM cards WHERE session=? AND id=? AND favorite=?",args)){
                                    if(old.moveToFirst()&&!new JSONObject(old.getString(0)).optBoolean("partial"))continue;
                                }
                            }
                            ContentValues v=new ContentValues();v.put("session",s);v.put("id",id);v.put("favorite",favorite);v.put("seen",seen);v.put("payload",card.toString());
                            d.insertWithOnConflict("cards",null,v,SQLiteDatabase.CONFLICT_REPLACE);
                        }
                        d.setTransactionSuccessful();
                    }finally{d.endTransaction();}
                }
            }catch(Exception e){android.util.Log.e("MarketCollector","Collecte impossible",e);}
        });
    }
    static JSONArray latest(Context c)throws Exception{
        long s=sessionId(c);LinkedHashMap<String,JSONObject> unique=new LinkedHashMap<>();
        try(SQLiteDatabase d=db(c);Cursor rows=d.rawQuery("SELECT id,favorite,seen,payload FROM cards WHERE session=? ORDER BY seen DESC",new String[]{String.valueOf(s)})){
            while(rows.moveToNext()){
                String id=rows.getString(0),fav=rows.getString(1);JSONObject item=new JSONObject(rows.getString(3));
                item.put("observed_at_ms",rows.getLong(2));JSONObject old=unique.get(id);
                if(old==null){item.put("favorites",new JSONArray().put(fav));unique.put(id,item);}
                else{
                    JSONArray favorites=old.getJSONArray("favorites");boolean has=false;
                    for(int j=0;j<favorites.length();j++)if(fav.equals(favorites.optString(j)))has=true;
                    if(!has)favorites.put(fav);
                    if(old.optBoolean("partial")&&!item.optBoolean("partial")){item.put("favorites",favorites);unique.put(id,item);}
                }
            }
        }
        JSONArray result=new JSONArray();for(JSONObject item:unique.values())result.put(item);return result;
    }
    static String summary(Context c){
        try{JSONArray a=latest(c);int full=0;for(int i=0;i<a.length();i++)if(!a.getJSONObject(i).optBoolean("partial"))full++;
            return a.length()+" ID uniques · "+full+" avec titre · "+(a.length()-full)+" partiels";
        }catch(Exception e){return "Collecte indisponible";}
    }
    private static String csv(String s){
        // Prevent spreadsheet formula execution without changing the original JSON title.
        if(s.matches("(?s)^[=+@\\-\\t\\r].*"))s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
    static void export(Context c,OutputStream out,boolean asCsv)throws Exception{
        worker.submit(()->{}).get();
        JSONArray rows=latest(c);
        if(!asCsv){
            JSONObject root=new JSONObject();root.put("schema",1);root.put("app_version","6.2");root.put("session_started_ms",sessionId(c));
            root.put("note","Prix et dates bruts affichés; absence de champ non interprétée; brand_candidate non confirmé; partial signifie titre absent. Couverture non exhaustive.");
            root.put("articles",rows);out.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
        }else{
            StringBuilder b=new StringBuilder("\uFEFFid;favorites;observed_at_ms;partial");
            for(String f:FIELDS)b.append(';').append(f);b.append("\r\n");
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);b.append(csv(str(row,"id"))).append(';').append(csv(row.getJSONArray("favorites").toString())).append(';').append(row.optLong("observed_at_ms")).append(';').append(row.optBoolean("partial"));
                for(String f:FIELDS)b.append(';').append(csv(str(row,f)));b.append("\r\n");
            }
            out.write(b.toString().getBytes(StandardCharsets.UTF_8));
        }
        out.flush();
    }
}
