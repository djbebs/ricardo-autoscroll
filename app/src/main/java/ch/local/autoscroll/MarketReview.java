package ch.local.autoscroll;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.util.*;

final class MarketReview {
    static final String[] PRICE={"auction_price_raw","buy_now_price_raw"};
    static String link(String id){return id.matches("[0-9]{6,15}")?"https://www.ricardo.ch/fr/a/"+id+"/":"";}
    static void addLinks(JSONArray rows)throws JSONException{
        for(int i=0;i<rows.length();i++){JSONObject a=rows.getJSONObject(i);a.put("ricardo_url_candidate",link(a.optString("id")));}
    }
    private static BigDecimal amount(String raw){
        try{String s=raw.trim().replace("CHF","").replace("'","").replace("’","").replace(" ","").replace("\u00a0","");
            if(!s.matches("[0-9]+(?:[.,][0-9]{1,2})?"))return null;
            return new BigDecimal(s.replace(',','.'));
        }catch(Exception e){return null;}
    }
    private static long stamp(JSONObject a,String field,long fallback){
        JSONObject times=a.optJSONObject("field_observed_at_ms");return times==null?fallback:times.optLong(field,fallback);
    }
    static final class Snapshot{
        long session;int totalHistory;
        JSONArray all=new JSONArray(),fresh=new JSONArray(),changes=new JSONArray();
        int down,up;
    }
    // Compare each price type against the last earlier session that actually exposed that field.
    // Absence or reappearance never implies sale, a price change, or a new listing.
    static Snapshot read(Context c)throws Exception{
        MarketCollector.drain();Snapshot result=new Snapshot();result.session=MarketCollector.sessionId(c);
        result.all=MarketCollector.latest(c);addLinks(result.all);
        try(SQLiteDatabase d=MarketCollector.db(c)){
            try(Cursor n=d.rawQuery("SELECT COUNT(DISTINCT id) FROM cards",null)){if(n.moveToFirst())result.totalHistory=n.getInt(0);}
            for(int i=0;i<result.all.length();i++){
                JSONObject row=result.all.getJSONObject(i);
                if(row.optBoolean("new_to_local_history"))result.fresh.put(row);
                JSONArray diffs=new JSONArray();boolean lowered=false,raised=false;
                for(String field:PRICE){
                    BigDecimal now=amount(row.optString(field));if(now==null)continue;
                    BigDecimal before=null;long priorSession=-1,priorSeen=-1;String beforeRaw="";
                    try(Cursor prev=d.rawQuery("SELECT session,seen,payload FROM cards WHERE id=? AND session<? ORDER BY session DESC,seen DESC",new String[]{row.getString("id"),String.valueOf(result.session)})){
                        while(prev.moveToNext()){
                            long ps=prev.getLong(0);if(priorSession>=0&&ps!=priorSession)break;
                            JSONObject old=new JSONObject(prev.getString(2));String raw=old.optString(field);
                            BigDecimal v=amount(raw);if(v==null)continue;
                            long seen=stamp(old,field,prev.getLong(1));
                            if(seen>priorSeen){priorSession=ps;priorSeen=seen;before=v;beforeRaw=raw;}
                        }
                    }
                    if(before==null||now.compareTo(before)==0)continue;
                    int sign=now.compareTo(before);lowered|=sign<0;raised|=sign>0;
                    JSONObject diff=new JSONObject();diff.put("field",field);diff.put("previous_raw",beforeRaw);diff.put("current_raw",row.optString(field));
                    diff.put("delta_chf",now.subtract(before).toPlainString());diff.put("previous_session_ms",priorSession);
                    diff.put("previous_observed_at_ms",priorSeen);diff.put("current_observed_at_ms",stamp(row,field,row.optLong("observed_at_ms")));
                    diff.put("direction",sign<0?"down":"up");diffs.put(diff);
                }
                if(diffs.length()>0){JSONObject changed=new JSONObject(row.toString());changed.put("price_changes",diffs);result.changes.put(changed);}
                if(lowered)result.down++;if(raised)result.up++;
            }
        }
        return result;
    }
    static JSONArray incompleteRows(JSONArray rows)throws JSONException{
        JSONArray result=new JSONArray();for(int i=0;i<rows.length();i++){JSONObject a=rows.getJSONObject(i);if(MarketCollector.incomplete(a))result.put(a);}return result;
    }
    static JSONObject document(Snapshot s,String scope)throws JSONException{
        JSONObject out=new JSONObject();out.put("schema",1);out.put("app_version","8.10");out.put("session_started_ms",s.session);out.put("scope",scope);
        out.put("note","Prix affichés en CHF, non prix de vente final. Comparaison du même type de prix avec la dernière observation comparable antérieure. Nouveautés = ID jamais vus localement. URL candidate dérivée de l'ID, non vérifiée. Une absence ne prouve pas une vente. Couverture non exhaustive. partial = titre ou prix absent; missing_fields précise les données manquantes.");
        out.put("incomplete_count",incompleteRows(s.all).length());out.put("latest_count",s.all.length());out.put("historical_unique_count",s.totalHistory);out.put("new_count",s.fresh.length());out.put("changed_count",s.changes.length());out.put("decreased_count",s.down);out.put("increased_count",s.up);
        if("incomplete".equals(scope))out.put("articles",incompleteRows(s.all));
        else if("new".equals(scope))out.put("articles",s.fresh);
        else if("changes".equals(scope))out.put("articles",s.changes);
        else if("delta".equals(scope)){out.put("new_articles",s.fresh);out.put("changed_articles",s.changes);}
        else{out.put("articles",s.all);out.put("changed_articles",s.changes);}
        return out;
    }
    static java.util.Set<String> export(Context c,OutputStream out,String scope)throws Exception{return export(c,out,scope,System.currentTimeMillis(),UUID.randomUUID().toString().substring(0,6).toUpperCase(Locale.ROOT));}
    static java.util.Set<String> export(Context c,OutputStream out,String scope,long exportedAt,String ref)throws Exception{
        if("deals".equals(scope)){
            JSONArray rows=MarketWorkflow.dealRows(c);if(rows.length()==0)throw new IOException("Aucune annonce collectée. Lancez une collecte Ricardo.");
            JSONObject doc=new JSONObject().put("schema",3).put("scope",scope).put("articles",rows).put("exported_at_ms",exportedAt).put("export_reference",ref).put("suggested_chat_title",MarketTimeline.analysisTitle(exportedAt,ref));
            Set<String> ids=MarketEngine.compact(c,doc,scope,exportedAt,ref);
            out.write(doc.toString().getBytes(StandardCharsets.UTF_8));out.flush();
            MarketEngine.recordBatch(c,doc.getString("batch_id"),ref,scope,exportedAt,ids,doc.getDouble("target_margin_chf"));return ids;
        }
        if(scope.startsWith("pending:")){
            String[] parts=scope.split(":");if(parts.length!=3||!Arrays.asList("all","none","preliminary").contains(parts[1])||!parts[2].matches("(?:0|[1-9][0-9]{0,9})"))throw new IOException("Lot d’analyse invalide");
            int limit;try{limit=Integer.parseInt(parts[2]);}catch(NumberFormatException e){throw new IOException("Taille de lot invalide");}JSONArray rows=MarketWorkflow.pendingRows(c,parts[1],limit);if(rows.length()==0)throw new IOException("Aucune annonce à analyser pour ce filtre");
            MarketWorkflow.enrich(c,rows);JSONObject doc=new JSONObject();doc.put("schema",2);doc.put("app_version","8.10");doc.put("scope",scope);doc.put("batch_limit",limit==0?JSONObject.NULL:Integer.valueOf(limit));doc.put("batch_count",rows.length());doc.put("articles",rows);
            doc.put("note","Lot d’ID uniques de l’historique local, sans analyse approfondie validée. Un export ne change aucun niveau. Les recommandations anciennes sont conservées et leur niveau est prudent. Ne pas confondre prix observé et vente. Ne pas classer PASSER sans preuve suffisante.");
            doc.put("exported_at_ms",exportedAt);if(!ref.isEmpty()){doc.put("export_reference",ref);doc.put("suggested_chat_title",MarketTimeline.analysisTitle(exportedAt,ref));}Set<String> ids=MarketEngine.compact(c,doc,scope,exportedAt,ref);out.write(doc.toString().getBytes(StandardCharsets.UTF_8));out.flush();MarketEngine.recordBatch(c,doc.getString("batch_id"),ref,scope,exportedAt,ids,doc.getDouble("target_margin_chf"));return ids;
        }
        Snapshot s=read(c);JSONObject doc=document(s,scope);doc.put("schema",2);
        if("recommended".equals(scope)){JSONArray all=MarketWorkflow.recommended(c),retained=new JSONArray();for(int i=0;i<all.length();i++){JSONObject a=all.getJSONObject(i);if(MarketWorkflow.decisionRank(a)<2)retained.put(a);}doc.remove("changed_articles");doc.put("articles",retained);}
        else if("opportunities".equals(scope)){LinkedHashMap<String,JSONObject> unique=new LinkedHashMap<>();JSONArray a=MarketWorkflow.recommended(c),b=watchRows(c);for(int i=0;i<a.length();i++){JSONObject row=a.getJSONObject(i);if(MarketWorkflow.decisionRank(row)<2)unique.put(row.getString("id"),row);}for(int i=0;i<b.length();i++){JSONObject row=b.getJSONObject(i);if(!unique.containsKey(row.getString("id")))unique.put(row.getString("id"),row);}JSONArray rows=new JSONArray();for(JSONObject row:unique.values())rows.put(row);doc.remove("changed_articles");doc.put("articles",rows);}
        else if("watch".equals(scope)){doc.remove("changed_articles");doc.put("articles",watchRows(c));}
        else if("scanned".equals(scope)){doc.remove("changed_articles");doc.put("articles",MarketWorkflow.scanned(c));}
        else if(scope.startsWith("scan:")){JSONObject a=MarketWorkflow.known(c,scope.substring(5));if(a==null)throw new IOException("Annonce inconnue");doc.remove("changed_articles");doc.put("articles",new JSONArray().put(a));}
        for(String key:new String[]{"articles","new_articles","changed_articles"}){JSONArray rows=doc.optJSONArray(key);if(rows!=null)MarketWorkflow.enrich(c,rows);}
        doc.put("detail_note","Fiches : identité candidate confirmée par utilisateur, champs visibles uniquement. État et description automatiques si exposés, notes manuelles distinctes. Comparables et recommandations importés non vérifiés.");
        doc.put("exported_at_ms",exportedAt);if(!ref.isEmpty()){doc.put("export_reference",ref);doc.put("suggested_chat_title",MarketTimeline.analysisTitle(exportedAt,ref));}Set<String> ids=MarketEngine.compact(c,doc,scope,exportedAt,ref);out.write(doc.toString().getBytes(StandardCharsets.UTF_8));out.flush();MarketEngine.recordBatch(c,doc.getString("batch_id"),ref,scope,exportedAt,ids,doc.getDouble("target_margin_chf"));return ids;
    }
    static Set<String> watched(Context c){return new HashSet<>(c.getSharedPreferences("market_watch_v64",0).getStringSet("ids",Collections.emptySet()));}
    static boolean toggleWatch(Context c,String id){
        Set<String> ids=watched(c);boolean add=!ids.contains(id);if(add)ids.add(id);else ids.remove(id);
        c.getSharedPreferences("market_watch_v64",0).edit().putStringSet("ids",ids).apply();return add;
    }
    static JSONArray watchRows(Context c)throws Exception{
        JSONArray a=new JSONArray();Set<String> ids=watched(c);try(SQLiteDatabase d=MarketCollector.db(c)){
            for(String id:ids){
                try(Cursor r=d.rawQuery("SELECT payload,seen,session FROM cards WHERE id=? ORDER BY session DESC,seen DESC LIMIT 1",new String[]{id})){
                    JSONObject row=r.moveToFirst()?new JSONObject(r.getString(0)):MarketWorkflow.known(c,id);if(row==null)row=new JSONObject().put("id",id);
                    if(r.getCount()>0){row.put("observed_at_ms",r.getLong(1));row.put("last_session_ms",r.getLong(2));}
                    row.put("ricardo_url_candidate",link(id));a.put(row);
                }
            }
        }return a;
    }
}
