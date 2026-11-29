package ch.local.autoscroll;

import android.content.Context;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Spanned;
import android.text.style.URLSpan;
import android.view.accessibility.AccessibilityNodeInfo;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

final class MarketDiagnostic {
    private static final String PACKAGE = "com.qxl.Client";
    private static final int MAX_NODES = 400, MAX_DEPTH = 30, MAX_TEXT = 2000;
    private static final long MAX_BYTES = 2L * 1024 * 1024;
    private static File file(Context c) { return new File(c.getFilesDir(), "market-diagnostic-v61.jsonl"); }
    private static class Counter { int visited, captured; boolean limited; }
    private static String value(CharSequence s) { return s == null ? null : s.toString(); }
    private static void putText(JSONObject o, String key, CharSequence v) throws Exception {
        if(v == null) return;
        String text=v.toString();
        o.put(key, text.length()>MAX_TEXT?text.substring(0,MAX_TEXT):text);
        if(text.length()>MAX_TEXT)o.put(key+"_truncated_by_diagnostic",true);
    }
    private static boolean ricardoLink(String raw) {
        try {
            android.net.Uri u=android.net.Uri.parse(raw);
            String host=u.getHost();
            return "https".equalsIgnoreCase(u.getScheme()) && host!=null &&
                (host.equalsIgnoreCase("ricardo.ch")||host.toLowerCase(Locale.ROOT).endsWith(".ricardo.ch"))
                && u.getPath()!=null && u.getPath().matches("/(?:de|fr|it|en)/a/[^/]+/?");
        } catch(Exception e){return false;}
    }
    private static void links(JSONArray a, CharSequence t) {
        if(t instanceof Spanned) {
            for(URLSpan span:((Spanned)t).getSpans(0,t.length(),URLSpan.class))
                if(ricardoLink(span.getURL()))a.put(span.getURL());
        }
        if(t!=null && ricardoLink(t.toString().trim()))a.put(t.toString().trim());
    }
    private static void visit(AccessibilityNodeInfo n,String path,int depth,JSONArray rows,Counter c) throws Exception {
        if(n==null)return;
        if(depth>MAX_DEPTH||c.visited>=MAX_NODES){c.limited=true;return;}
        c.visited++;
        CharSequence pkg=n.getPackageName();
        if(pkg!=null&&!PACKAGE.contentEquals(pkg))return;
        if(n.isVisibleToUser()&&pkg!=null) {
            JSONObject row=new JSONObject();
            row.put("path",path);
            putText(row,"class",n.getClassName());
            putText(row,"view_resource_id",n.getViewIdResourceName());
            if(n.isPassword()) {
                row.put("password_node_redacted",true);
            } else {
                putText(row,"text",n.getText());
                putText(row,"content_description",n.getContentDescription());
                putText(row,"hint",n.getHintText());
                putText(row,"state_description",android.os.Build.VERSION.SDK_INT>=30?n.getStateDescription():null);
                JSONArray urls=new JSONArray();
                links(urls,n.getText());links(urls,n.getContentDescription());
                Bundle extras=n.getExtras();
                JSONArray extraKeys=new JSONArray();
                for(String k:extras.keySet()){
                    extraKeys.put(k);
                    Object v=extras.get(k);
                    if(v instanceof String && ricardoLink((String)v))urls.put(v);
                }
                if(extraKeys.length()>0)row.put("extras_keys",extraKeys);
                if(urls.length()>0)row.put("explicit_ricardo_links",urls);
            }
            Rect r=new Rect();n.getBoundsInScreen(r);
            row.put("bounds",new JSONArray().put(r.left).put(r.top).put(r.right).put(r.bottom));
            row.put("clickable",n.isClickable());row.put("enabled",n.isEnabled());
            row.put("scrollable",n.isScrollable());row.put("children",n.getChildCount());
            rows.put(row);c.captured++;
        }
        for(int i=0;i<n.getChildCount();i++){
            if(c.visited>=MAX_NODES){c.limited=true;break;}
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{visit(child,path+"/"+i,depth+1,rows,c);}finally{child.recycle();}
        }
    }
    static JSONArray snapshot(AccessibilityNodeInfo root)throws Exception {
        JSONArray nodes=new JSONArray();visit(root,"0",0,nodes,new Counter());return nodes;
    }
    static synchronized String capture(Context ctx,AccessibilityNodeInfo root,String source,String favorite,String version) {
        if(root==null||root.getPackageName()==null||!PACKAGE.contentEquals(root.getPackageName()))
            return "Relevé refusé : écran Ricardo non confirmé";
        try{
            JSONArray nodes=new JSONArray();Counter c=new Counter();visit(root,"0",0,nodes,c);
            JSONObject record=new JSONObject();
            record.put("schema",1);record.put("app_version",version);record.put("timestamp_ms",System.currentTimeMillis());
            record.put("source",source);record.put("favorite_label",favorite);
            record.put("nodes_visited",c.visited);record.put("visible_nodes",c.captured);record.put("tree_limited",c.limited);
            record.put("note","Données brutes exposées par Android. Identifiant de vue != identifiant annonce. Absence de champ != absence sur Ricardo.");
            record.put("nodes",nodes);
            byte[] bytes=(record.toString()+"\n").getBytes(StandardCharsets.UTF_8);
            File f=file(ctx);
            if(f.length()+bytes.length>MAX_BYTES)return "Limite diagnostic 2 Mo : exportez puis effacez les relevés";
            try(FileOutputStream out=new FileOutputStream(f,true)){out.write(bytes);}
            return "Relevé enregistré : "+c.captured+" éléments"+(c.limited?" (arbre limité)":"");
        }catch(Exception e){return "Erreur diagnostic : "+e.getClass().getSimpleName();}
    }
    static synchronized String latest(Context c){
        File f=file(c);if(!f.isFile())return "";
        try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(f),StandardCharsets.UTF_8))){
            String line,last="";while((line=r.readLine())!=null)if(!line.isEmpty())last=line;
            return last;
        }catch(IOException e){return "";}
    }
    static synchronized String summary(Context c){
        File f=file(c);int count=0;
        if(f.isFile())try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(f),StandardCharsets.UTF_8))){
            while(r.readLine()!=null)count++;
        }catch(IOException e){return "Lecture indisponible";}
        return count+" relevé(s) · "+f.length()/1024+" Ko";
    }
    static synchronized void export(Context c,OutputStream out)throws IOException{
        File f=file(c);if(!f.isFile())throw new FileNotFoundException("Aucun relevé");
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
        out.flush();
    }
    static synchronized void clear(Context c){File f=file(c);if(f.exists())f.delete();}
}
