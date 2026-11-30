package ch.local.autoscroll;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class MarketWorkflow {
    private static SQLiteDatabase db(Context c){
        SQLiteDatabase d=MarketCollector.db(c);
        d.execSQL("CREATE TABLE IF NOT EXISTS recommendations(id TEXT PRIMARY KEY,payload TEXT NOT NULL)");
        d.execSQL("CREATE TABLE IF NOT EXISTS detail_observations(id TEXT NOT NULL,seen INTEGER NOT NULL,payload TEXT NOT NULL,PRIMARY KEY(id,seen))");
        return d;
    }
    static JSONObject known(Context c,String id)throws Exception{
        if(!id.matches("[0-9]{6,15}"))return null;
        try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT payload,seen,favorite FROM cards WHERE id=? ORDER BY seen DESC",new String[]{id})){
            JSONObject fallback=null;while(r.moveToNext()){JSONObject a=new JSONObject(r.getString(0));a.put("observed_at_ms",r.getLong(1));a.put("favorite",r.getString(2));if(fallback==null)fallback=a;if(a.has("title"))return a;}return fallback;
        }
    }
    static JSONArray validate(Context c,String raw)throws Exception{
        if(raw.length()>1000000)throw new IOException("Import supérieur à 1 Mo");
        String text=raw.trim();if(text.startsWith("\uFEFF"))text=text.substring(1).trim();
        if(text.startsWith("```")){int first=text.indexOf('\n'),last=text.lastIndexOf("```");if(first>=0&&last>first)text=text.substring(first+1,last).trim();}
        JSONObject root=new JSONObject(text);JSONArray rows=root.getJSONArray("recommendations");
        if(rows.length()==0||rows.length()>500)throw new IOException("1 à 500 recommandations requises");
        JSONArray valid=new JSONArray();Set<String> ids=new HashSet<>();
        try(SQLiteDatabase d=db(c)){
            for(int i=0;i<rows.length();i++){
                JSONObject r=rows.getJSONObject(i);String id=r.optString("id"),decision=r.optString("decision").trim().toUpperCase(Locale.ROOT);
                if(!id.matches("[0-9]{6,15}")||!ids.add(id))throw new IOException("ID invalide ou répété : "+id);
                if(!Arrays.asList("ACHETER","SURVEILLER","PASSER").contains(decision))throw new IOException("Décision invalide : "+id);
                try(Cursor q=d.rawQuery("SELECT 1 FROM cards WHERE id=? LIMIT 1",new String[]{id})){if(!q.moveToFirst())throw new IOException("ID absent de l’historique : "+id);}
                JSONObject a=new JSONObject();a.put("id",id);a.put("decision",decision);a.put("source","chatgpt_import_non_verifie");
                for(String field:new String[]{"max_buy_chf","resale_chf","net_margin_chf","repair_chf","repair_minutes"}){
                    if(!r.has(field)||r.isNull(field))continue;double value=r.getDouble(field);
                    if(!Double.isFinite(value)||Math.abs(value)>10000000||(!field.equals("net_margin_chf")&&value<0))throw new IOException("Valeur invalide : "+field+" / "+id);
                    a.put(field,value);
                }
                String reason=r.optString("reason","");if(reason.length()>4000)throw new IOException("Commentaire trop long");a.put("reason",reason);
                valid.put(a);
            }
        }return valid;
    }
    static void save(Context c,JSONArray rows)throws Exception{
        try(SQLiteDatabase d=db(c)){d.beginTransaction();try{
            for(int i=0;i<rows.length();i++){JSONObject a=rows.getJSONObject(i);a.put("imported_at_ms",System.currentTimeMillis());ContentValues v=new ContentValues();v.put("id",a.getString("id"));v.put("payload",a.toString());if(d.insertWithOnConflict("recommendations",null,v,SQLiteDatabase.CONFLICT_REPLACE)<0)throw new IOException("Import SQLite");}
            d.setTransactionSuccessful();
        }finally{d.endTransaction();}}
    }
    static JSONObject recommendation(Context c,String id)throws Exception{
        try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT payload FROM recommendations WHERE id=?",new String[]{id})){return r.moveToFirst()?new JSONObject(r.getString(0)):null;}
    }
    static int decisionRank(JSONObject row){
        JSONObject rec=row.optJSONObject("recommendation");String d=rec==null?"":rec.optString("decision");
        return "ACHETER".equals(d)?0:"SURVEILLER".equals(d)?1:2;
    }
    static double price(String raw){
        try{String s=raw.trim().replace("CHF","").replace("'","").replace("’","").replace(" ","").replace("\u00a0","");
            if(!s.matches("[0-9]+(?:[.,][0-9]{1,2})?"))return Double.NaN;
            return Double.parseDouble(s.replace(',','.'));
        }catch(Exception e){return Double.NaN;}
    }
    static void annotate(Context c,JSONObject row,JSONObject rec)throws Exception{
        String id=row.optString("id");long imported=rec.optLong("imported_at_ms");
        // Only adjust margin if the original price is explicit and the same sale mode is identifiable.
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("Prix relevé ([0-9]+(?:[.,][0-9]+)?) CHF").matcher(rec.optString("reason"));
        double max=rec.optDouble("max_buy_chf",Double.NaN),base=m.find()?price(m.group(1)):Double.NaN;
        String mode="";long seen=0;double latest=Double.NaN;
        if(Double.isFinite(base)&&imported>0)try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT payload,seen FROM cards WHERE id=? AND seen<=? ORDER BY seen DESC LIMIT 1",new String[]{id,String.valueOf(imported)})){
            if(r.moveToFirst()){JSONObject old=new JSONObject(r.getString(0));boolean auction=Double.compare(price(old.optString("auction_price_raw")),base)==0,buy=Double.compare(price(old.optString("buy_now_price_raw")),base)==0;
                if(auction!=buy)mode=auction?"auction_price_raw":"buy_now_price_raw";
            }
        }
        if(!mode.isEmpty()){
            latest=price(row.optString(mode));JSONObject stamps=row.optJSONObject("field_observed_at_ms");seen=stamps==null?row.optLong("observed_at_ms"):stamps.optLong(mode,row.optLong("observed_at_ms"));
            if(Double.isFinite(latest)){
                row.put("comparison_price_chf",latest);row.put("comparison_price_mode",mode);row.put("comparison_price_seen_ms",seen);
                double original=rec.optDouble("net_margin_chf",Double.NaN);
                if(Double.isFinite(original))row.put("adjusted_margin_chf",Math.round((original+base-latest)*100.0)/100.0);
                if(Double.isFinite(max))row.put("above_max_buy",latest>max);
            }
        }
        if(mode.isEmpty()||!Double.isFinite(latest)){
            double auction=price(row.optString("auction_price_raw")),buy=price(row.optString("buy_now_price_raw"));
            if(Double.isFinite(max)&&(Double.isFinite(auction)||Double.isFinite(buy)))row.put("above_max_buy",(!Double.isFinite(auction)||auction>max)&&(!Double.isFinite(buy)||buy>max));
        }
        row.put("recommendation",rec);
    }
    static double marginRank(JSONObject row){
        JSONObject rec=row.optJSONObject("recommendation");
        return row.optDouble("adjusted_margin_chf",rec==null?Double.NEGATIVE_INFINITY:rec.optDouble("net_margin_chf",Double.NEGATIVE_INFINITY));
    }
    static JSONArray recommended(Context c)throws Exception{
        List<JSONObject> rows=new ArrayList<>();List<String> ids=new ArrayList<>();
        try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT id FROM recommendations ORDER BY id",null)){while(r.moveToNext())ids.add(r.getString(0));}
        for(String id:ids){JSONObject row=known(c,id);if(row==null)row=new JSONObject().put("id",id);JSONObject rec=recommendation(c,id);if(rec!=null)annotate(c,row,rec);rows.add(row);}
        rows.sort((x,y)->{int rank=Integer.compare(decisionRank(x),decisionRank(y));if(rank!=0)return rank;int m=Double.compare(marginRank(y),marginRank(x));return m!=0?m:x.optString("id").compareTo(y.optString("id"));});
        JSONArray out=new JSONArray();for(JSONObject row:rows)out.put(row);return out;
    }
    static JSONObject detail(Context c,String id)throws Exception{
        try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT payload FROM detail_observations WHERE id=? ORDER BY seen DESC LIMIT 1",new String[]{id})){return r.moveToFirst()?new JSONObject(r.getString(0)):null;}
    }
    static void arm(Context c,String id,String title){
        c.getSharedPreferences("detail_v65",0).edit().putString("id",id).putString("title",title).putLong("armed_ms",System.currentTimeMillis()).apply();
    }
    static String armedId(Context c){return c.getSharedPreferences("detail_v65",0).getString("id","");}
    static String armedTitle(Context c){return c.getSharedPreferences("detail_v65",0).getString("title","");}
    static String normalized(String s){return s.trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);}
    // Only fields actually exposed on the verified PDP. No guessed description or condition.
    static JSONObject parseDetail(Context c,JSONArray nodes)throws Exception{
        String id=armedId(c),expected=armedTitle(c);
        if(!id.matches("[0-9]{6,15}")||expected.isEmpty()||System.currentTimeMillis()-c.getSharedPreferences("detail_v65",0).getLong("armed_ms",0)>30*60000L)throw new IOException("Ouvrez d’abord une annonce depuis Marché");
        String title="";JSONObject fields=new JSONObject();
        for(int i=0;i<nodes.length();i++){
            JSONObject n=nodes.getJSONObject(i);String resource=n.optString("view_resource_id"),v=n.optString("text").trim();
            if(resource.equals("com.qxl.Client:id/pdp.title-text"))title=v;
            if(resource.equals("com.qxl.Client:id/pdp.price.auction-bid-count")&&!v.isEmpty())fields.put("bid_count_raw",v);
            if(v.matches("(?i)Next bid [0-9'’., ]+"))fields.put("next_bid_label_raw",v);
            if(v.matches("(?i)Buy now price [0-9'’., ]+"))fields.put("buy_now_label_raw",v);
        }
        String a=normalized(expected),b=normalized(title);
        if(b.isEmpty()||!(a.equals(b)||(expected.length()>=55&&b.startsWith(a))))throw new IOException("Titre fiche différent ou non visible. Revenez en haut de la fiche.");
        JSONObject out=new JSONObject();out.put("id",id);out.put("pdp_title_raw",title);out.put("identity_method","user_opened_id_and_matching_title_not_independently_verified");out.put("fields",fields);out.put("observed_at_ms",System.currentTimeMillis());return out;
    }
    static void saveDetail(Context c,JSONObject a)throws Exception{
        String id=a.getString("id");if(known(c,id)==null)throw new IOException("ID absent");
        JSONObject previous=detail(c,id);if(previous!=null)for(String key:new String[]{"manual_condition","manual_description","manual_input_at_ms"})if(!a.has(key)&&previous.has(key))a.put(key,previous.get(key));
        if(a.has("pdp_title_raw")&&!a.has("pdp_observed_at_ms"))a.put("pdp_observed_at_ms",a.optLong("observed_at_ms",System.currentTimeMillis()));
        long seen=System.currentTimeMillis();a.put("observed_at_ms",seen);
        try(SQLiteDatabase d=db(c)){ContentValues v=new ContentValues();v.put("id",id);v.put("seen",seen);v.put("payload",a.toString());if(d.insertWithOnConflict("detail_observations",null,v,SQLiteDatabase.CONFLICT_REPLACE)<0)throw new IOException("Écriture fiche");}
    }
    static JSONArray detailHistory(Context c,String id)throws Exception{
        JSONArray a=new JSONArray();try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT payload FROM detail_observations WHERE id=? ORDER BY seen DESC",new String[]{id})){while(r.moveToNext())a.put(new JSONObject(r.getString(0)));}return a;
    }
    static void enrich(Context c,JSONArray rows)throws Exception{
        for(int i=0;i<rows.length();i++){JSONObject row=rows.getJSONObject(i);String id=row.optString("id");JSONObject rec=recommendation(c,id),d=detail(c,id);if(rec!=null)row.put("recommendation",rec);if(d!=null)row.put("detail_observation",d);}
    }
    static String importText(InputStream in)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>1000000)throw new IOException("Import supérieur à 1 Mo");out.write(buf,0,n);}return out.toString("UTF-8");
    }
}
