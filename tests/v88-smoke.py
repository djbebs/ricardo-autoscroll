"""Run: python3 tests/v88-smoke.py /path/to/org.json.jar (Java 11+)."""
from pathlib import Path
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[1] / 'app/src/main/java/ch/local/autoscroll'
engine = (root / 'MarketEngine.java').read_text()
workflow = (root / 'MarketWorkflow.java').read_text()
def excerpt(source, start, end):
    return source[source.index(start):source.index(end, source.index(start))]

java = r'''
import java.util.*;
import java.text.Normalizer;
import org.json.*;
class Smoke {
 static class android { static class net { static class Uri {
  final java.net.URI uri;
  Uri(String raw) { uri=java.net.URI.create(raw); }
  static Uri parse(String raw) { return new Uri(raw); }
  String getHost() {return uri.getHost();} String getScheme() {return uri.getScheme();}
  String getUserInfo() {return uri.getUserInfo();} String getPath() {return uri.getPath();}
 } } }
'''
java += excerpt(engine, ' static final String UNKNOWN_CATEGORY', ' static Set<String> compact')
java += excerpt(engine, ' static double round', ' static boolean oldCopy')
java += excerpt(workflow, '    static double transportAmount', '    static final int MAX_IMPORT_BYTES')
java += excerpt(workflow, '    static String idFromUrl', '    static String resolveInput')
java += r'''
 static void check(boolean condition,String test){if(!condition)throw new AssertionError(test);}
 static String id="1234567", good="https://www.ricardo.ch/fr/a/test-1234567";
 static JSONObject run(JSONObject t) throws Exception {
  JSONObject fallback=new JSONObject().put("transport_chf",0);
  applyTransport(new JSONObject().put("transport",t==null?JSONObject.NULL:t),fallback,id);
  return fallback;
 }
 static JSONObject ship(double cost,String source,String date){
  return new JSONObject().put("shipping_chf",cost).put("shipping_source_url",source).put("shipping_checked_date",date);
 }
 static JSONObject pickup(JSONObject x,double cost){
  return x.put("pickup_estimate_chf",cost).put("pickup_basis","10 km A/R à un coût estimé");
 }
 static void cost(JSONObject x,String method,double expected){
  check(method.equals(x.optString("transport_method")),method+" selected");
  if(Double.isNaN(expected))check(!knownTransport(x)&&!x.has("transport_chf"),"unknown not zero");
  else check(x.optDouble("transport_chf")==expected,"cost "+expected);
 }
 public static void main(String[] args) throws Exception {
  JSONObject shipping=run(pickup(ship(8,good,"2026-01-03"),20));
  cost(shipping,"shipping",8);
  check("verified_listing".equals(shipping.optString("transport_certainty")),"shipping provenance");
  check(shipping.getJSONObject("transport").getDouble("pickup_estimate_chf")==20,"keep alternate");
  cost(run(pickup(ship(15,good,"2026-01-03"),8).put("distant",true)),"shipping",15);
  JSONObject local=run(pickup(ship(15,good,"2026-01-03"),8));
  cost(local,"pickup",8);
  check("estimated".equals(local.optString("transport_certainty")),"pickup provenance");
  cost(run(pickup(new JSONObject(),4)),"pickup",4);
  cost(run(ship(0,good,"2026-01-03")),"shipping",0);
  cost(run(ship(8,"https://www.ricardo.ch/fr/a/test-1234568","2026-01-03")),"unknown",Double.NaN);
  cost(run(ship(8,"https://www.ricardo.ch@other.example/fr/a/test-1234567","2026-01-03")),"unknown",Double.NaN);
  cost(run(ship(8,good,"2026-02-31")),"unknown",Double.NaN);
  cost(run(ship(8,good,"2026-01-03").put("shipping_available",false)),"unknown",Double.NaN);
  cost(run(new JSONObject().put("pickup_estimate_chf",9)),"unknown",Double.NaN);
  cost(run(null),"unknown",Double.NaN);
  check(Double.isNaN(transportAmount(-1))&&Double.isNaN(transportAmount("0")),"invalid amount");
  JSONObject old=new JSONObject().put("transport_chf",6);
  applyTransport(new JSONObject(),old,id);
  check(knownTransport(old)&&old.getInt("transport_chf")==6,"legacy retained");
  JSONObject e=new JSONObject().put("reference_price_chf",50).put("resale_chf",150)
    .put("commission_chf",10).put("repair_chf",5).put("other_cost_chf",0);
  check(!calculate(e,25),"no margin without transport");
  check(calculate(e.put("transport_chf",8),25)&&e.getInt("net_margin_chf")==77&&e.getInt("max_buy_chf")==102,
    "net margin and maximum include transport");
  JSONArray rows=new JSONArray()
   .put(new JSONObject().put("id","111111").put("favorite","Brand:Lego, from CHF 20").put("seen_in_latest_collection",true))
   .put(new JSONObject().put("id","222222").put("favorite","Category:Bikes"))
   .put(new JSONObject().put("id","333333").put("favorite","Category:Skis"))
   .put(new JSONObject().put("id","444444").put("category","Barbecues").put("favorite","Category:Skis"))
   .put(new JSONObject().put("id","555555").put("favorites",new JSONArray().put("Category:Bikes").put("Category:Skis")))
   .put(new JSONObject().put("id","666666").put("favorite","Scan individuel"))
   .put(new JSONObject().put("id","777777").put("favorite","Vélos"));
  JSONArray groups=categoryGroups(rows);
  Set<String> ids=new HashSet<>(); Map<String,Integer> counts=new HashMap<>();
  for(int i=0;i<groups.length();i++){
   JSONObject g=groups.getJSONObject(i); JSONArray batch=g.getJSONArray("task_ids");
   check(batch.length()==g.getInt("count"),"group count");
   counts.put(g.getString("category"),batch.length());
   for(int j=0;j<batch.length();j++)check(ids.add(batch.getString(j)),"duplicate id");
  }
  check(ids.size()==7&&counts.equals(Map.of("LEGO",1,"Vélos",2,"Skis",1,"Barbecues",1,UNKNOWN_CATEGORY,2)),"coverage");
  check(groups.getJSONObject(0).getInt("latest_collection_count")==1,"recent count");
  check("conflicting_saved_searches".equals(rows.getJSONObject(4).getString("analysis_category_source")),"ambiguity not guessed");
  System.out.println("PASS: transport, recalculated margin and cap, mixed categories with no duplicate IDs");
 }
}
'''
with tempfile.TemporaryDirectory() as tmp:
    file = Path(tmp) / 'Smoke.java'
    file.write_text(java)
    subprocess.run(['java', '-cp', str(Path(sys.argv[1]).resolve()), str(file)], check=True)
