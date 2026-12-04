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
        d.execSQL("CREATE TABLE IF NOT EXISTS recommendation_history(id TEXT NOT NULL, archived_at INTEGER NOT NULL, payload TEXT NOT NULL)");
        d.execSQL("CREATE TABLE IF NOT EXISTS detail_observations(id TEXT NOT NULL,seen INTEGER NOT NULL,payload TEXT NOT NULL,PRIMARY KEY(id,seen))");
        return d;
    }
    static JSONObject known(Context c,String id)throws Exception{
        if(!id.matches("[0-9]{6,15}"))return null;
        try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT payload,seen,favorite FROM cards WHERE id=? ORDER BY seen DESC",new String[]{id})){
            JSONObject fallback=null;while(r.moveToNext()){JSONObject a=new JSONObject(r.getString(0));a.put("observed_at_ms",r.getLong(1));a.put("favorite",r.getString(2));if(fallback==null)fallback=a;if(a.has("title"))return a;}if(fallback!=null)return fallback;}
        JSONObject scanned=detail(c,id);if(scanned==null)return null;JSONObject row=new JSONObject().put("id",id).put("title",scanned.optString("pdp_title_raw")).put("observed_at_ms",scanned.optLong("observed_at_ms")).put("favorite","Scan individuel");JSONObject fields=scanned.optJSONObject("fields");if(fields!=null)for(String key:new String[]{"auction_price_raw","buy_now_price_raw","bid_count_raw","end_status","delivery"})if(fields.has(key))row.put(key,fields.get(key));return row;
    }
    static final String PENDING="À ANALYSER";
    static String levelName(int level){return level==2?"APPROFONDIE":level==1?"PRELIMINAIRE":"AUCUNE";}
    static String levelLabel(int level){return level==2?"Approfondie":level==1?"Préliminaire":"Aucune";}
    static int level(JSONObject rec){
        if(rec==null)return 0;
        String l=rec.optString("analysis_level").trim().toUpperCase(Locale.ROOT);
        if(l.equals("APPROFONDIE"))return 2;if(l.equals("PRELIMINAIRE")||l.equals("PRÉLIMINAIRE"))return 1;if(l.equals("AUCUNE"))return 0;
        // Legacy recommendations had no explicit evidence level: never infer a deep review.
        return rec.optString("reason").trim().isEmpty()?0:1;
    }
    static String effectiveDecision(JSONObject rec){
        if(rec==null||level(rec)==0)return PENDING;
        String decision=rec.optString("decision");
        if(Arrays.asList("ACHETER","SURVEILLER").contains(decision)&&!knownTransport(rec))return PENDING;
        if("PASSER".equals(decision)&&level(rec)<2)return PENDING;
        return Arrays.asList("ACHETER","SURVEILLER","PASSER").contains(decision)?decision:PENDING;
    }
    static boolean needsAnalysis(JSONObject rec){return level(rec)<2||PENDING.equals(effectiveDecision(rec));}
    static void attachAnalysis(JSONObject row,JSONObject rec)throws JSONException{
        row.put("analysis_level",levelName(level(rec)));row.put("analysis_decision",effectiveDecision(rec));row.put("analysis_pending",needsAnalysis(rec));
        if(rec!=null){row.put("recommendation",rec);row.put("legacy_analysis",!rec.has("analysis_level"));}
    }
    static boolean hasText(JSONObject a,String key){return a!=null&&a.has(key)&&!a.isNull(key)&&!a.optString(key).trim().isEmpty();}
    static boolean httpsSource(String url){try{android.net.Uri u=android.net.Uri.parse(url);return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null;}catch(Exception e){return false;}}
    static boolean deepEvidence(JSONObject rec){
        JSONObject ev=rec.optJSONObject("analysis_evidence");
        if(ev==null||!hasText(ev,"findings")||!hasText(rec,"reason")||!rec.optString("id").equals(idFromUrl(ev.optString("listing_url")))||!ev.optString("checked_date").matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return false;
        if("PASSER".equals(rec.optString("decision"))&&hasText(ev,"disqualifying_fact"))return true;
        double price=rec.optDouble("reference_price_chf",Double.NaN);String mode=rec.optString("reference_price_mode");
        if(!Double.isFinite(price)||price<0||!(mode.equals("auction")||mode.equals("buy_now"))||!rec.optString("id").equals(idFromUrl(rec.optString("reference_price_source_url")))||!rec.optString("reference_price_checked_date").matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return false;
        JSONArray comps=rec.optJSONArray("comparables");boolean comparable=false;
        if(comps!=null)for(int i=0;i<comps.length();i++){JSONObject x=comps.optJSONObject(i);if(x==null)continue;String status=x.optString("status"),quality=x.optString("comparability");if(httpsSource(x.optString("url"))&&Double.isFinite(x.optDouble("price_chf",Double.NaN))&&x.optDouble("price_chf",-1)>=0&&Arrays.asList("vendu","invendu","en vente").contains(status)&&Arrays.asList("exact","proche").contains(quality)&&hasText(x,"model")&&(!rec.optString("id").equals(idFromUrl(x.optString("url")))))comparable=true;}
        return comparable&&Double.isFinite(rec.optDouble("resale_chf",Double.NaN))&&Double.isFinite(rec.optDouble("net_margin_chf",Double.NaN))&&Double.isFinite(rec.optDouble("max_buy_chf",Double.NaN));
    }
    static double transportAmount(Object raw){
        if(!(raw instanceof Number))return Double.NaN;
        double d=((Number)raw).doubleValue();
        return Double.isFinite(d)&&d>=0&&d<=10000000?d:Double.NaN;
    }
    static String transportChoice(double ship,double pickup,boolean distant){
        if(Double.isFinite(ship)&&(distant||!Double.isFinite(pickup)||ship<=pickup))return "shipping";
        if(Double.isFinite(pickup))return "pickup";
        return "unknown";
    }
    static boolean validTransportDate(String date){
        if(!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return false;
        try{return !java.time.LocalDate.parse(date).isAfter(java.time.LocalDate.now().plusDays(1));}catch(java.time.DateTimeException e){return false;}
    }
    static boolean knownTransport(JSONObject out){
        return out!=null&&Double.isFinite(transportAmount(out.opt("transport_chf")));
    }
    static void applyTransport(JSONObject input,JSONObject out,String id)throws JSONException{
        if(!input.has("transport"))return; // Keep legacy numeric transport_chf.
        out.remove("transport_chf");
        JSONObject t=input.optJSONObject("transport"),kept=new JSONObject();
        double ship=Double.NaN,pickup=Double.NaN;boolean distant=false;
        if(t!=null){
            distant=Boolean.TRUE.equals(t.opt("distant"));
            if(t.opt("distant") instanceof Boolean)kept.put("distant",distant);
            if(t.opt("shipping_available") instanceof Boolean)kept.put("shipping_available",t.opt("shipping_available"));
            if(t.opt("pickup_available") instanceof Boolean)kept.put("pickup_available",t.opt("pickup_available"));
            String url=t.optString("shipping_source_url","").trim(),date=t.optString("shipping_checked_date","").trim();
            double advertised=transportAmount(t.opt("shipping_chf"));
            if(Double.isFinite(advertised)&&!Boolean.FALSE.equals(t.opt("shipping_available"))&&url.length()<=1000&&id.equals(idFromUrl(url))&&validTransportDate(date)){
                ship=advertised;kept.put("shipping_chf",ship);kept.put("shipping_source_url",url);kept.put("shipping_checked_date",date);
            }
            String basis=t.optString("pickup_basis","").trim();
            double estimate=transportAmount(t.opt("pickup_estimate_chf"));
            if(Double.isFinite(estimate)&&!Boolean.FALSE.equals(t.opt("pickup_available"))&&t.opt("pickup_basis") instanceof String&&!basis.isEmpty()&&basis.length()<=1000){
                pickup=estimate;kept.put("pickup_estimate_chf",pickup);kept.put("pickup_basis",basis);
            }
        }
        if(kept.length()>0)out.put("transport",kept);
        String method=transportChoice(ship,pickup,distant);
        out.put("transport_method",method);
        out.put("transport_certainty","shipping".equals(method)?"verified_listing":"pickup".equals(method)?"estimated":"unknown");
        if("shipping".equals(method))out.put("transport_chf",ship);
        if("pickup".equals(method))out.put("transport_chf",pickup);
    }
    static final int MAX_IMPORT_BYTES=10*1024*1024, MAX_IMPORT_ROWS=5000;
    static final class ValidatedBatch{final JSONArray rows;final String batch;ValidatedBatch(JSONArray rows,String batch){this.rows=rows;this.batch=batch;}}
    static ValidatedBatch validate(Context c,String raw)throws Exception{
        if(raw.length()>MAX_IMPORT_BYTES||raw.getBytes(StandardCharsets.UTF_8).length>MAX_IMPORT_BYTES)throw new IOException("Import supérieur à 10 Mio : fractionnez le JSON");
        String text=raw.trim();if(text.startsWith("\uFEFF"))text=text.substring(1).trim();
        if(text.startsWith("```")){int first=text.indexOf('\n'),last=text.lastIndexOf("```");if(first>=0&&last>first)text=text.substring(first+1,last).trim();}
        JSONObject root=new JSONObject(text);JSONArray rows=root.getJSONArray("recommendations");String batch=root.optString("batch_id","");if(root.isNull("batch_id"))batch="";
        if(rows.length()>MAX_IMPORT_ROWS)throw new IOException("5000 recommandations maximum par fichier");if(rows.length()==0&&batch.isEmpty())throw new IOException("Lot vide sans référence");
        JSONArray valid=new JSONArray();Set<String> ids=new HashSet<>();
        try(SQLiteDatabase d=db(c)){
            double target=batch.isEmpty()?MarketEngine.target(c):MarketEngine.batchTarget(d,batch);
            for(int i=0;i<rows.length();i++){
                JSONObject r=rows.getJSONObject(i);String id=r.optString("id"),decision=r.optString("decision").trim().toUpperCase(Locale.ROOT);
                if(!id.matches("[0-9]{6,15}")||!ids.add(id))throw new IOException("ID invalide ou répété : "+id);
                if(!Arrays.asList("ACHETER","SURVEILLER","PASSER",PENDING,"A ANALYSER").contains(decision))throw new IOException("Décision invalide : "+id);
                try(Cursor q=d.rawQuery("SELECT 1 FROM cards WHERE id=? UNION SELECT 1 FROM detail_observations WHERE id=? LIMIT 1",new String[]{id,id})){if(!q.moveToFirst())throw new IOException("ID absent de l’historique : "+id);}
                MarketEngine.checkItem(d,batch,id);
                JSONObject a=new JSONObject();a.put("id",id);if(!batch.isEmpty())a.put("batch_id",batch);if(r.has("analysis_origin")&&!r.isNull("analysis_origin"))a.put("analysis_origin",r.optString("analysis_origin"));a.put("decision","A ANALYSER".equals(decision)?PENDING:decision);a.put("source","chatgpt_import_non_verifie");
                for(String field:new String[]{"max_buy_chf","resale_chf","net_margin_chf","repair_chf","repair_minutes","commission_chf","transport_chf","other_cost_chf","reference_price_chf"}){
                    if(!r.has(field)||r.isNull(field)||(field.equals("transport_chf")&&r.has("transport")))continue;double value=r.getDouble(field);
                    if(!Double.isFinite(value)||Math.abs(value)>10000000||(!field.equals("net_margin_chf")&&value<0))throw new IOException("Valeur invalide : "+field+" / "+id);
                    a.put(field,value);
                }
                applyTransport(r,a,id);
                String reason=r.optString("reason","");if(reason.length()>4000)throw new IOException("Commentaire trop long");a.put("reason",reason);
                for(String key:new String[]{"brand","model","condition_report","confidence","reference_price_mode","reference_price_source_url","reference_price_checked_date"})if(r.has(key)&&!r.isNull(key))a.put(key,r.optString(key).substring(0,Math.min(1000,r.optString(key).length())));
                for(String key:new String[]{"checks","comparables","seasonality","analysis_evidence"})if(r.has(key)&&!r.isNull(key)){
                    Object v=r.get(key);if(v.toString().length()>16000)throw new IOException("Section trop longue : "+key);
                    if(((key.equals("seasonality")||key.equals("analysis_evidence"))&&v instanceof JSONObject)||((key.equals("checks")||key.equals("comparables"))&&v instanceof JSONArray))a.put(key,v);
                }
                String declared=r.optString("analysis_level","").trim().toUpperCase(Locale.ROOT);
                if(!declared.isEmpty()&&!Arrays.asList("AUCUNE","PRELIMINAIRE","PRÉLIMINAIRE","APPROFONDIE").contains(declared))throw new IOException("Niveau d’analyse invalide : "+id);
                int quality=declared.equals("APPROFONDIE")?2:declared.equals("AUCUNE")?0:reason.trim().isEmpty()?0:1;
                if(!batch.isEmpty()||r.has("transport")){
                    // Recalculate when the import carries a known batch or structured costs.
                    a.remove("net_margin_chf");a.remove("max_buy_chf");
                    if(MarketEngine.calculate(a,target)&&"ACHETER".equals(a.optString("decision"))&&("auction".equals(a.optString("reference_price_mode"))||a.optDouble("net_margin_chf")<target)){
                        a.put("requested_decision","ACHETER");a.put("decision","SURVEILLER");a.put("reason",a.optString("reason")+" | Décision ajustée localement : enchère ou marge sous objectif.");
                    }
                }
                if(!knownTransport(a)){
                    a.remove("net_margin_chf");a.remove("max_buy_chf");
                    if(Arrays.asList("ACHETER","SURVEILLER").contains(a.optString("decision"))){a.put("requested_decision",a.optString("decision"));a.put("decision",PENDING);}
                }
                if(quality==2&&(!deepEvidence(a)||PENDING.equals(a.optString("decision")))){quality=reason.trim().isEmpty()?0:1;a.put("analysis_downgrade_reason","Justification approfondie ou preuves structurées insuffisantes");}
                if(quality==0||("PASSER".equals(a.optString("decision"))&&quality<2)){a.put("requested_decision",a.optString("decision"));a.put("decision",PENDING);}
                a.put("analysis_level",levelName(quality));
                valid.put(a);
            }
        }return new ValidatedBatch(valid,batch);
    }
    static MarketEngine.Stats importRows(Context c,ValidatedBatch input,boolean commit)throws Exception{
        JSONArray rows=input.rows;
        MarketEngine.Stats stats=new MarketEngine.Stats();
        try(SQLiteDatabase d=db(c)){
            MarketEngine.tables(d);if(commit)d.beginTransaction();try{
            String batch=input.batch;
            stats.batch=MarketEngine.batchReference(d,batch);
            for(int i=0;i<rows.length();i++){
                JSONObject a=rows.getJSONObject(i);String id=a.getString("id"),old=null;
                try(Cursor q=d.rawQuery("SELECT payload FROM recommendations WHERE id=?",new String[]{id})){if(q.moveToFirst())old=q.getString(0);}
                JSONObject previous=old==null?null:new JSONObject(old);
                String skip=MarketEngine.skip(previous,a);MarketEngine.count(stats,previous,a,skip);
                if(!skip.isEmpty()||!commit)continue;
                if(old!=null){ContentValues archive=new ContentValues();archive.put("id",id);archive.put("archived_at",System.currentTimeMillis());archive.put("payload",old);if(d.insert("recommendation_history",null,archive)<0)throw new IOException("Archivage recommandation");}
                a.put("imported_at_ms",System.currentTimeMillis());ContentValues v=new ContentValues();v.put("id",id);v.put("payload",a.toString());
                if(d.insertWithOnConflict("recommendations",null,v,SQLiteDatabase.CONFLICT_REPLACE)<0)throw new IOException("Import SQLite");
            }
            MarketEngine.batchStats(d,batch,stats,commit);
            if(commit){MarketEngine.recordImport(d,batch,stats);d.setTransactionSuccessful();}
            }finally{if(commit)d.endTransaction();}
        }return stats;
    }
    static final class AnalysisProgress{
        int total,none,preliminary,deep,buy,watch,pass,pendingDecision;
        String summary(){return deep+"/"+total+" analyses approfondies ("+(total==0?"0":String.format(Locale.FRANCE,"%.1f",100.0*deep/total))+" %)\n"+preliminary+" préliminaires · "+none+" sans analyse · "+(total-deep)+" restant à traiter";}
    }
    // Unique ID union over retained history, scans and imported recommendations; no historical row is deleted.
    static LinkedHashMap<String,JSONObject> analysisIndex(Context c)throws Exception{
        MarketCollector.drain();LinkedHashMap<String,JSONObject> rows=new LinkedHashMap<>();
        try(SQLiteDatabase d=db(c);Cursor q=d.rawQuery("SELECT ids.id,r.payload FROM (SELECT id FROM cards UNION SELECT id FROM detail_observations UNION SELECT id FROM recommendations) ids LEFT JOIN recommendations r ON r.id=ids.id ORDER BY ids.id",null)){
            while(q.moveToNext())rows.put(q.getString(0),q.isNull(1)?null:new JSONObject(q.getString(1)));
        }return rows;
    }
    static AnalysisProgress analysisProgress(Context c)throws Exception{
        AnalysisProgress p=new AnalysisProgress();for(JSONObject rec:analysisIndex(c).values()){p.total++;int l=level(rec);if(l==2)p.deep++;else if(l==1)p.preliminary++;else p.none++;String dec=effectiveDecision(rec);if(dec.equals("ACHETER"))p.buy++;else if(dec.equals("SURVEILLER"))p.watch++;else if(dec.equals("PASSER"))p.pass++;else p.pendingDecision++;}return p;
    }
    static JSONArray pendingRows(Context c,String filter,int limit)throws Exception{
        LinkedHashMap<String,JSONObject> index=analysisIndex(c);List<String> ids=new ArrayList<>();
        for(String id:index.keySet()){JSONObject rec=index.get(id);if(needsAnalysis(rec)&&("all".equals(filter)||("none".equals(filter)&&level(rec)==0)||("preliminary".equals(filter)&&level(rec)==1)))ids.add(id);}
        // Rotate prepared batches: never exported first, then oldest prepared. Exports never mark a listing analysed.
        Map<String,Long> exported=MarketEngine.lastBatchTimes(c,filter);
        ids.sort((a,b)->{JSONObject x=index.get(a),y=index.get(b);int cmp=Long.compare(exported.getOrDefault(a,0L),exported.getOrDefault(b,0L));if(cmp!=0)return cmp;
            if("preliminary".equals(filter)){cmp=Integer.compare(MarketEngine.readiness(y),MarketEngine.readiness(x));if(cmp!=0)return cmp;
                cmp=MarketEngine.norm(x==null?"":x.optString("brand","")).compareTo(MarketEngine.norm(y==null?"":y.optString("brand","")));if(cmp!=0)return cmp;
                cmp=MarketEngine.norm(x==null?"":x.optString("model","")).compareTo(MarketEngine.norm(y==null?"":y.optString("model","")));if(cmp!=0)return cmp;}
            else{cmp=Integer.compare(level(x),level(y));if(cmp!=0)return cmp;}
            cmp=Long.compare(x==null?0:x.optLong("imported_at_ms"),y==null?0:y.optLong("imported_at_ms"));return cmp!=0?cmp:Long.compare(Long.parseLong(a),Long.parseLong(b));});
        JSONArray out=new JSONArray();for(String id:ids){if(limit>0&&out.length()>=limit)break;JSONObject row=known(c,id);if(row==null)row=new JSONObject().put("id",id);attachAnalysis(row,index.get(id));row.put("ricardo_url_candidate",MarketReview.link(id));out.put(row);}return out;
    }
    // Every locally known ID is considered; latest session rows first. No analysis-level exclusion.
    static JSONArray dealRows(Context c)throws Exception{
        LinkedHashMap<String,JSONObject> index=analysisIndex(c);JSONArray latest=MarketCollector.latest(c);
        LinkedHashMap<String,JSONObject> rows=new LinkedHashMap<>();
        for(int i=0;i<latest.length();i++){JSONObject row=latest.getJSONObject(i);String id=row.optString("id");if(id.matches("[0-9]{6,15}")){row.put("seen_in_latest_collection",true);rows.put(id,row);}}
        for(String id:index.keySet())if(!rows.containsKey(id)){JSONObject row=known(c,id);if(row==null)row=new JSONObject().put("id",id);row.put("seen_in_latest_collection",false);rows.put(id,row);}
        JSONArray out=new JSONArray();
        for(JSONObject row:rows.values()){
            String id=row.getString("id");JSONObject rec=index.get(id),detail=detail(c,id);
            attachAnalysis(row,rec);if(detail!=null)row.put("detail_observation",detail);
            row.put("ricardo_url_candidate",MarketReview.link(id));out.put(row);
        }
        return out;
    }
    static double dealMargin(JSONObject row){
        JSONObject rec=row.optJSONObject("recommendation");if(rec==null||level(rec)!=2)return Double.NaN;
        String decision=effectiveDecision(rec);if(!"ACHETER".equals(decision)&&!"SURVEILLER".equals(decision))return Double.NaN;
        double max=rec.optDouble("max_buy_chf",Double.NaN),base=rec.optDouble("reference_price_chf",Double.NaN),margin=rec.optDouble("net_margin_chf",Double.NaN);
        String mode=rec.optString("reference_price_mode");if(!Double.isFinite(max)||!Double.isFinite(base)||!Double.isFinite(margin)||!MarketEngine.priceEvidence(rec)||!deepEvidence(rec))return Double.NaN;
        // A later observed price can invalidate a deal; do not revive an older deal on an unverified lower price.
        String field="auction".equals(mode)?"auction_price_raw":"buy_now_price_raw";
        double observed=price(row.optString(field));double effective=Double.isFinite(observed)?Math.max(base,observed):base;
        if(effective>max||rec.has("target_reachable_at_zero")&&!rec.optBoolean("target_reachable_at_zero"))return Double.NaN;
        return MarketEngine.round(margin+base-effective);
    }
    static JSONArray deals(Context c)throws Exception{
        JSONArray all=dealRows(c);ArrayList<JSONObject> candidates=new ArrayList<>();double target=MarketEngine.target(c);
        for(int i=0;i<all.length();i++){JSONObject row=all.getJSONObject(i);double margin=dealMargin(row);if(Double.isFinite(margin)&&margin>=target){row.put("deal_margin_chf",margin);candidates.add(row);}}
        candidates.sort((a,b)->{int m=Double.compare(b.optDouble("deal_margin_chf"),a.optDouble("deal_margin_chf"));return m!=0?m:a.optString("id").compareTo(b.optString("id"));});
        JSONArray out=new JSONArray();for(JSONObject row:candidates)out.put(row);return out;
    }
    static JSONObject recommendation(Context c,String id)throws Exception{
        try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT payload FROM recommendations WHERE id=?",new String[]{id})){return r.moveToFirst()?new JSONObject(r.getString(0)):null;}
    }
    static int decisionRank(JSONObject row){
        JSONObject rec=row.optJSONObject("recommendation");String d=effectiveDecision(rec);
        return "ACHETER".equals(d)?0:"SURVEILLER".equals(d)?1:"PASSER".equals(d)?3:2;
    }
    static double price(String raw){
        try{String s=raw.trim().replace("CHF","").replace("'","").replace("’","").replace(" ","").replace("\u00a0","");
            if(!s.matches("[0-9]+(?:[.,][0-9]{1,2})?"))return Double.NaN;
            return Double.parseDouble(s.replace(',','.'));
        }catch(Exception e){return Double.NaN;}
    }
    static void annotate(Context c,JSONObject row,JSONObject rec)throws Exception{
        String id=row.optString("id");long imported=rec.optLong("imported_at_ms");
        if(!knownTransport(rec)){row.remove("adjusted_margin_chf");row.remove("above_max_buy");attachAnalysis(row,rec);return;}
        // Only adjust margin if the original price is explicit and the same sale mode is identifiable.
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("Prix relevé ([0-9]+(?:[.,][0-9]+)?) CHF").matcher(rec.optString("reason"));
        double max=rec.optDouble("max_buy_chf",Double.NaN),base=rec.optDouble("reference_price_chf",Double.NaN);if(!Double.isFinite(base)&&m.find())base=price(m.group(1));
        String mode="";long seen=0;double latest=Double.NaN;
        if(Double.isFinite(base)&&imported>0)try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT payload,seen FROM cards WHERE id=? AND seen<=? ORDER BY seen DESC LIMIT 1",new String[]{id,String.valueOf(imported)})){
            if(r.moveToFirst()){JSONObject old=new JSONObject(r.getString(0));boolean auction=Double.compare(price(old.optString("auction_price_raw")),base)==0,buy=Double.compare(price(old.optString("buy_now_price_raw")),base)==0;
                String declared=rec.optString("reference_price_mode");if((declared.equals("auction")||declared.equals("auction_price_raw"))&&auction)mode="auction_price_raw";else if((declared.equals("buy_now")||declared.equals("buy_now_price_raw"))&&buy)mode="buy_now_price_raw";else if(declared.isEmpty()&&auction!=buy)mode=auction?"auction_price_raw":"buy_now_price_raw";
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
        attachAnalysis(row,rec);
    }
    static double marginRank(JSONObject row){
        JSONObject rec=row.optJSONObject("recommendation");
        return !knownTransport(rec)?Double.NEGATIVE_INFINITY:row.optDouble("adjusted_margin_chf",rec.optDouble("net_margin_chf",Double.NEGATIVE_INFINITY));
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
    static String sharedUrl(String raw){
        if(raw==null||raw.length()>100000)return "";
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("https://[^\\s<>\"\\u00a0]+",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(raw);
        String found="",id="";
        while(m.find()){String u=m.group().replaceAll("[),.;\\]]+$",""),candidate=idFromUrl(u);if(candidate.isEmpty())continue;if(!id.isEmpty()&&!id.equals(candidate))return "";found=u;id=candidate;}
        return found;
    }
    static String idFromUrl(String raw){
        try{android.net.Uri u=android.net.Uri.parse(raw.trim());String host=u.getHost();if(!"https".equalsIgnoreCase(u.getScheme())||u.getUserInfo()!=null||host==null||!(host.equalsIgnoreCase("ricardo.ch")||host.equalsIgnoreCase("www.ricardo.ch")))return "";
            String p=u.getPath();if(p==null||!p.matches("/(?:(?:fr|de|it|en)/)?a/[^/]+/?"))return "";
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?:/|-)([0-9]{6,15})/?$").matcher(p);return m.find()?m.group(1):"";
        }catch(Exception e){return "";}
    }
    static String resolveInput(String raw){if(raw==null)return "";String t=raw.trim();if(t.matches("[0-9]{6,15}"))return t;return idFromUrl(sharedUrl(t));}
    static JSONObject linkDraft(Context c,String url)throws Exception{
        String id=idFromUrl(url);if(id.isEmpty())throw new IOException("Lien Ricardo invalide");JSONObject known=known(c,id);
        JSONObject row=new JSONObject().put("id",id).put("source_url",url).put("pdp_title_raw","").put("identity_method","shared_ricardo_link").put("fields",new JSONObject()).put("observed_at_ms",System.currentTimeMillis());
        if(known!=null)row.put("local_title_candidate",known.optString("title"));return row;
    }
    static JSONObject parseDetail(Context c,JSONArray nodes)throws Exception{
        String title="";JSONObject fields=new JSONObject();Set<String> explicit=new HashSet<>();
        for(int i=0;i<nodes.length();i++){
            JSONObject n=nodes.getJSONObject(i);String resource=n.optString("view_resource_id"),v=n.optString("text").trim();
            if(v.isEmpty())v=n.optString("content_description").trim();
            if(resource.equals("com.qxl.Client:id/pdp.title-text"))title=v;
            if(resource.equals("com.qxl.Client:id/pdp.price.auction-bid-count")&&!v.isEmpty())fields.put("bid_count_raw",v);
            if(v.matches("(?i)(Starting bid|Next bid|Current bid) [0-9'’., ]+")){
                fields.put("auction_label_raw",v);fields.put("auction_price_raw",v.replaceFirst("(?i)^(Starting bid|Next bid|Current bid) ",""));
            }
            if(v.matches("(?i)Buy now price [0-9'’., ]+")){fields.put("buy_now_label_raw",v);fields.put("buy_now_price_raw",v.replaceFirst("(?i)^Buy now price ",""));}
            if(resource.startsWith("com.qxl.Client:id/pdp.")&&!v.isEmpty()){
                if(resource.matches(".*(?:description-text|description\\.text)$"))fields.put("description_raw",v);
                if(resource.matches(".*(?:condition-text|condition\\.text)$"))fields.put("condition_raw",v);
                if(resource.matches(".*(?:end-date|end-status|end-time)$"))fields.put("end_status",v);
                if(resource.matches(".*(?:article-id|article-id-text)$")&&v.matches("[0-9]{6,15}"))explicit.add(v);
                JSONArray urls=n.optJSONArray("explicit_ricardo_links");if(urls!=null)for(int j=0;j<urls.length();j++){String id=idFromUrl(urls.optString(j));if(!id.isEmpty())explicit.add(id);}
            }
        }
        if(title.isEmpty())throw new IOException("Titre de fiche non visible. Remontez en haut de l’annonce puis réessayez.");
        String id="",method="id_missing";
        if(explicit.size()==1){id=explicit.iterator().next();method="pdp_exposed_candidate";}
        else if(explicit.isEmpty()){
            String expected=armedTitle(c),armed=armedId(c);
            if(armed.matches("[0-9]{6,15}")&&!expected.isEmpty()&&System.currentTimeMillis()-c.getSharedPreferences("detail_v65",0).getLong("armed_ms",0)<30*60000L&&(normalized(title).equals(normalized(expected))||(expected.length()>=55&&normalized(title).startsWith(normalized(expected))))){id=armed;method="opened_id_title_match";}
        }
        JSONObject out=new JSONObject();out.put("id",id);out.put("pdp_title_raw",title);out.put("identity_method",method);out.put("fields",fields);out.put("observed_at_ms",System.currentTimeMillis());return out;
    }
    static void draft(Context c,JSONObject row){c.getSharedPreferences("scanner_v67",0).edit().putString("draft",row.toString()).apply();}
    static JSONObject draft(Context c)throws JSONException{return new JSONObject(c.getSharedPreferences("scanner_v67",0).getString("draft","{}"));}
    static JSONArray scanned(Context c)throws Exception{
        JSONArray out=new JSONArray();try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT id,MAX(seen) FROM detail_observations GROUP BY id ORDER BY MAX(seen) DESC",null)){while(r.moveToNext()){JSONObject a=known(c,r.getString(0));if(a!=null)out.put(a);}}return out;
    }
    static JSONArray priceHistory(Context c,String id)throws Exception{
        JSONArray out=new JSONArray();try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT seen,payload FROM cards WHERE id=? ORDER BY seen DESC LIMIT 100",new String[]{id})){while(r.moveToNext()){JSONObject row=new JSONObject(r.getString(1));row.put("observed_at_ms",r.getLong(0));out.put(row);}}return out;
    }
    static void saveDetail(Context c,JSONObject a)throws Exception{
        String id=a.getString("id");if(!id.matches("[0-9]{6,15}"))throw new IOException("ID invalide");
        JSONObject previous=detail(c,id);if(previous!=null)for(String key:new String[]{"manual_condition","manual_description","manual_input_at_ms"})if(!a.has(key)&&previous.has(key))a.put(key,previous.get(key));
        if(a.has("pdp_title_raw")&&!a.has("pdp_observed_at_ms"))a.put("pdp_observed_at_ms",a.optLong("observed_at_ms",System.currentTimeMillis()));
        long seen=System.currentTimeMillis();a.put("observed_at_ms",seen);
        try(SQLiteDatabase d=db(c)){ContentValues v=new ContentValues();v.put("id",id);v.put("seen",seen);v.put("payload",a.toString());if(d.insertWithOnConflict("detail_observations",null,v,SQLiteDatabase.CONFLICT_REPLACE)<0)throw new IOException("Écriture fiche");}
    }
    static JSONArray detailHistory(Context c,String id)throws Exception{
        JSONArray a=new JSONArray();try(SQLiteDatabase d=db(c);Cursor r=d.rawQuery("SELECT payload FROM detail_observations WHERE id=? ORDER BY seen DESC",new String[]{id})){while(r.moveToNext())a.put(new JSONObject(r.getString(0)));}return a;
    }
    static void enrich(Context c,JSONArray rows)throws Exception{
        for(int i=0;i<rows.length();i++){JSONObject row=rows.getJSONObject(i);String id=row.optString("id");JSONObject rec=recommendation(c,id),d=detail(c,id);attachAnalysis(row,rec);if(d!=null)row.put("detail_observation",d);}
    }
    static String importText(InputStream in)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>MAX_IMPORT_BYTES)throw new IOException("Import supérieur à 10 Mio : fractionnez le JSON");out.write(buf,0,n);}return out.toString("UTF-8");
    }
}
