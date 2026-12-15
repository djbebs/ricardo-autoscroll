package ch.local.autoscroll;
import android.app.*;import android.os.*;import android.content.*;import android.content.res.Configuration;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import android.net.Uri;import android.provider.*;import android.database.Cursor;import android.widget.*;import android.view.*;
public class MainActivity extends Activity {
 LinearLayout root; SharedPreferences p; int bg,card,fg,muted,blue=0xffe85d04; int tab=0;  TextView status,sessionSummary,sessionTitle; int reportGeneration=0; final Handler h=new Handler(Looper.getMainLooper());
 int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
 GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
 void space(int n){root.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
 // Each changed feature has its own revision. Mark only actual new/updated entries.
 String newFeatureKey(String title){
  if(java.util.Arrays.asList("Trouver les meilleures affaires","Mes opportunités","Importer les résultats").contains(title))return "8.8_"+title;
  return java.util.Arrays.asList("Mes annonces","Nouvelle collecte Ricardo").contains(title)?"7.8_simplified_"+title:"";
 }
 void decorateNew(TextView view,String base,String key,boolean onColor){
  if(key.isEmpty()||p.getBoolean("new_seen_"+key,false)){view.setText(base);return;}
  String marker="  ✦ Nouveau";android.text.SpannableString text=new android.text.SpannableString(base+marker);
  text.setSpan(new android.text.style.RelativeSizeSpan(.72f),base.length(),text.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  text.setSpan(new android.text.style.ForegroundColorSpan(onColor?Color.WHITE:blue),base.length(),text.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  text.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),base.length(),text.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);view.setText(text);
 }
 void seenFeature(TextView v,String base,String key){if(!key.isEmpty()){p.edit().putBoolean("new_seen_"+key,true).apply();v.setText(base);}}
 TextView action(String s,int color,Runnable run){TextView t=label(s,16,Color.WHITE);t.setGravity(Gravity.CENTER);t.setPadding(dp(12),dp(15),dp(12),dp(15));t.setBackground(shape(color,16));String key=newFeatureKey(s);decorateNew(t,s,key,true);t.setOnClickListener(v->{seenFeature(t,s,key);run.run();});root.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
 void openRicardo(){Intent i=getPackageManager().getLaunchIntentForPackage("com.qxl.Client");if(i!=null)startActivity(i);else Toast.makeText(this,"Ricardo introuvable",Toast.LENGTH_SHORT).show();}
 public void onCreate(Bundle b){super.onCreate(b);p=getSharedPreferences("cfg",0);p.edit().putInt("batchVideo",0).putInt("record",0).apply();render();if(Intent.ACTION_SEND.equals(getIntent().getAction()))handleSharedRicardo(getIntent());else if(getIntent().getBooleanExtra("scanPreview",false))scanPreview();}
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);if(Intent.ACTION_SEND.equals(i.getAction()))handleSharedRicardo(i);else if(i.getBooleanExtra("scanPreview",false))scanPreview();}
 boolean detailPage=false; int detailOriginTab=0;
 Runnable detailReturn=null;
 void closeDetail(){Runnable back=detailReturn;detailReturn=null;detailPage=false;tab=detailOriginTab;render();if(back!=null&&!isFinishing()&&!isDestroyed())back.run();}
 @Override public void onBackPressed(){if(detailPage)closeDetail();else super.onBackPressed();}
 protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==89){final String scope=p.getString("pendingExportScopeV72","");p.edit().remove("pendingExportScopeV72").apply();if(result==RESULT_OK&&data!=null&&data.getData()!=null){if(scope.isEmpty()){Toast.makeText(this,"Sélection du lot perdue. Relancez l’export.",Toast.LENGTH_LONG).show();return;}final Uri uri=data.getData();new Thread(()->{String msg;try{java.util.Set<String> ids;try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new java.io.IOException("Fichier inaccessible");ids=MarketReview.export(this,out,scope);}MarketTimeline.exported(this,"file",scope,ids);msg="Lot enregistré";}catch(Exception e){msg="Export impossible : "+e.getMessage();}final String message=msg;h.post(()->Toast.makeText(this,message,Toast.LENGTH_LONG).show());},"pending-export").start();}return;}if(req>=80&&req<=88){if(result==RESULT_OK&&data!=null&&data.getData()!=null){final Uri uri=data.getData();final String scope="pending:"+new String[]{"all","none","preliminary"}[(req-80)/3]+":"+new int[]{10,20,50}[(req-80)%3];new Thread(()->{String msg;try{java.util.Set<String> ids;try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new java.io.IOException("Fichier inaccessible");ids=MarketReview.export(this,out,scope);}MarketTimeline.exported(this,"file",scope,ids);msg="Lot enregistré";}catch(Exception e){msg="Export impossible : "+e.getMessage();}final String message=msg;h.post(()->Toast.makeText(this,message,Toast.LENGTH_LONG).show());},"pending-export").start();}return;}if(req>=70&&req<=75){if(result==RESULT_OK&&data!=null&&data.getData()!=null){final Uri uri=data.getData();final String scope=new String[]{"all","delta","recommended","watch","scanned","incomplete"}[req-70];new Thread(()->{String msg;try{java.util.Set<String> ids;try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new java.io.IOException("Fichier inaccessible");ids=MarketReview.export(this,out,scope);}MarketTimeline.exported(this,"file",scope,ids);msg="Données enregistrées";}catch(Exception e){msg="Export impossible : "+e.getMessage();}final String message=msg;h.post(()->Toast.makeText(this,message,Toast.LENGTH_LONG).show());},"scope-export").start();}return;}if(req==68){if(result==RESULT_OK&&data!=null&&data.getData()!=null){final Uri uri=data.getData();new Thread(()->{try(java.io.InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new java.io.IOException("Fichier inaccessible");String raw=MarketWorkflow.importText(in);h.post(()->previewImport(raw));}catch(Exception e){h.post(()->Toast.makeText(this,"Import impossible : "+e.getMessage(),Toast.LENGTH_LONG).show());}},"recommendation-read").start();}return;}if(req>=62&&req<=67){if(result==RESULT_OK&&data!=null&&data.getData()!=null){final Uri uri=data.getData();final boolean csv=req==62;new Thread(()->{String message;try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new java.io.IOException("Sortie indisponible");if(req==64)MarketCollector.exportHistory(this,out);else if(req>=65)MarketReview.export(this,out,req==65?"new":req==66?"changes":"delta");else MarketCollector.export(this,out,csv);message="Données exportées";}catch(Exception e){message="Export impossible : "+e.getClass().getSimpleName();}final String m=message;runOnUiThread(()->Toast.makeText(this,m,Toast.LENGTH_LONG).show());},"collector-export").start();}return;}if(req==61){if(result==RESULT_OK&&data!=null&&data.getData()!=null){final Uri u=data.getData();new Thread(()->{String message;try(java.io.OutputStream out=getContentResolver().openOutputStream(u,"wt")){if(out==null)throw new java.io.IOException("Sortie indisponible");MarketDiagnostic.export(this,out);message="Diagnostic exporté";}catch(Exception e){message="Export impossible : "+e.getClass().getSimpleName();}final String m=message;runOnUiThread(()->Toast.makeText(this,m,Toast.LENGTH_LONG).show());},"market-export").start();}return;}}

 void sessionCard(){LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(18),dp(18),dp(18));box.setBackground(shape(card,20));sessionTitle=label("Vérification de la session…",18,fg);sessionTitle.setTypeface(null,Typeface.BOLD);box.addView(sessionTitle);sessionSummary=label(SessionReport.summary(this),14,fg);sessionSummary.setPadding(0,dp(12),0,0);sessionSummary.setLineSpacing(dp(3),1f);box.addView(sessionSummary);root.addView(box);refreshReport();}
 void refreshReport(){if(sessionSummary==null||sessionTitle==null)return;final int token=++reportGeneration;final TextView body=sessionSummary,title=sessionTitle;final Context ctx=getApplicationContext();new Thread(()->{SessionReport.Details tmp;try{tmp=SessionReport.details(ctx);}catch(Throwable e){tmp=new SessionReport.Details("Vérification indisponible",SessionReport.summary(ctx)+"\n"+e.getClass().getSimpleName(),2);}final SessionReport.Details report=tmp;h.post(()->{if(isFinishing()||isDestroyed()||token!=reportGeneration||body!=sessionSummary)return;title.setText(report.title);title.setTextColor(report.level==1?0xff15803d:report.level==2?0xffc15c0a:fg);body.setText(report.text);});},"session-check").start();}
 void heading(String text){TextView t=label(text,19,fg);t.setTypeface(null,Typeface.BOLD);root.addView(t);}
 void secondary(String text,Runnable run){TextView t=label(text,15,fg);t.setPadding(dp(16),dp(15),dp(16),dp(15));t.setBackground(shape(card,14));root.addView(t,new LinearLayout.LayoutParams(-1,-2));String key=newFeatureKey(text);decorateNew(t,text,key,false);t.setOnClickListener(v->{seenFeature(t,text,key);run.run();});space(8);}
 void render(){detailPage=false;detailReturn=null;boolean dark=p.getInt("theme",0)==1||(p.getInt("theme",0)==0&&(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);bg=dark?0xff101827:0xfff4f6f9;card=dark?0xff202c3c:Color.WHITE;fg=dark?0xfff8fafc:0xff142338;muted=dark?0xffa8b7ca:0xff64748b;
 LinearLayout shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(bg);setContentView(shell);shell.setOnApplyWindowInsetsListener((v,i)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(in.left,in.top,in.right,in.bottom);}return i;});getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
 LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(20),dp(14),dp(20),dp(14));ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.autoscroll_icon);header.addView(logo,new LinearLayout.LayoutParams(dp(48),dp(48)));LinearLayout brand=new LinearLayout(this);brand.setOrientation(LinearLayout.VERTICAL);brand.setPadding(dp(12),0,0,0);TextView title=label("AutoScroll",25,fg);title.setTypeface(null,Typeface.BOLD);brand.addView(title);brand.addView(label("Assistant flipping",12,muted));header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));String version="?";try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){}header.addView(label("V"+version,12,muted));shell.addView(header);
 ScrollView sc=new ScrollView(this);sc.setFillViewport(true);shell.addView(sc,new LinearLayout.LayoutParams(-1,0,1));root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(6),dp(20),dp(20));sc.addView(root);status=null;sessionSummary=null;sessionTitle=null;reportGeneration++;
 if(tab==0){homePage();}
 else if(tab==3){marketPage();}
 else{
  heading("Réglages");space(10);
  menuEntry("Objectif de marge","Minimum CHF "+String.format(java.util.Locale.FRANCE,"%.2f",MarketEngine.target(this)),()->marginSettings());
  secondary("Apparence",()->new AlertDialog.Builder(this).setTitle("Apparence").setItems(new String[]{"Thème système","Thème sombre","Thème clair"},(d,k)->{p.edit().putInt("theme",k).apply();render();}).show());
  secondary("Accessibilité Ricardo",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
  secondary("Réglages avancés de collecte",()->collectionSettings());
  secondary("Diagnostic de la dernière collecte",()->showDiagnostic());
  secondary("Diagnostic marché",()->showMarketDiagnostic());
  secondary("Historique des opérations",()->activityHistory());
  secondary("Statistiques techniques",()->analysisResults());
  secondary("Sauvegarde et exports techniques",()->backupMenu());
 }
 space(18);root.addView(label("Local · Gratuit · Sans publicité",12,muted));LinearLayout nav=new LinearLayout(this);nav.setPadding(dp(12),dp(8),dp(12),dp(8));nav.setBackgroundColor(card);
 String[] tabs={"⌂\nAccueil","↗\nOpportunités","⚙\nRéglages"};int[] indices={0,3,2};
 for(int j=0;j<tabs.length;j++){final int k=indices[j];TextView n=label(tabs[j],14,tab==k?blue:muted);n.setGravity(Gravity.CENTER);n.setPadding(0,dp(8),0,dp(8));if(tab==k)n.setBackground(shape(dark?0xff35291f:0xffffeddc,16));nav.addView(n,new LinearLayout.LayoutParams(0,-2,1));n.setOnClickListener(v->{tab=k;render();});}shell.addView(nav);}
 void collectionSettings(){
  LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(10),dp(16),dp(10));
  box.addView(label("Durée par recherche",14,fg));Spinner duration=new Spinner(this);duration.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"30 s","60 s","90 s","120 s","180 s"}));duration.setSelection(Math.max(0,Math.min(4,p.getInt("duration",3))));box.addView(duration);
  box.addView(label("Vitesse de collecte",14,fg));Spinner speed=new Spinner(this);speed.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Rapide adaptatif","Précision"}));speed.setSelection(p.getInt("dataSpeed",0)==1?1:0);box.addView(speed);
  Switch advanced=new Switch(this);advanced.setText("Outils de diagnostic dans Ricardo");advanced.setChecked(p.getInt("advancedOverlay",0)==1);box.addView(advanced);
  new AlertDialog.Builder(this).setTitle("Collecte sans vidéo").setView(box).setNegativeButton("Annuler",null).setPositiveButton("Enregistrer",(d,k)->{p.edit().putInt("duration",duration.getSelectedItemPosition()).putInt("dataSpeed",speed.getSelectedItemPosition()).putInt("advancedOverlay",advanced.isChecked()?1:0).apply();if(ScrollService.instance!=null)ScrollService.instance.syncPanel();}).show();
 }
 void homePage(){
  heading("Trouver les meilleures affaires");space(8);
  TextView info=label("Lecture des annonces…",15,fg);root.addView(info);space(12);
  action("Trouver les meilleures affaires",blue,()->shareMarket("deals"));space(8);
  action("Nouvelle collecte Ricardo",0xff142338,()->{if(!ScrollService.connected){new AlertDialog.Builder(this).setTitle("Activer AutoScroll").setMessage("Activez le service d’accessibilité AutoScroll pour la collecte.").setPositiveButton("Ouvrir les réglages",(d,k)->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))).setNegativeButton("Annuler",null).show();return;}openRicardo();});space(4);
  root.addView(label("Dans Ricardo, ouvrez la languette orange puis Collecter favoris.",13,muted));space(12);
  menuEntry("Mes opportunités","Classées par bénéfice net potentiel",()->{tab=3;render();});
  menuEntry("Importer les résultats","Intégrer les conclusions de ChatGPT",()->importRecommendations());
  menuEntry("Mes annonces","Rechercher ou consulter toutes les annonces collectées",()->browseDealsInventory());
  menuEntry("Dernière collecte","Récapitulatif et état de la collecte",()->new AlertDialog.Builder(this).setTitle("Dernière collecte").setMessage(SessionReport.summary(this)+"\n\n"+MarketCollector.summary(this)).setPositiveButton("Fermer",null).show());
  if(marketBusy()){info.setText("Collecte en cours…");return;}
  new Thread(()->{try{
   org.json.JSONArray inventory=MarketWorkflow.dealRows(this);int recent=0,eligible=0;double best=Double.NEGATIVE_INFINITY;double target=MarketEngine.target(this);
   for(int i=0;i<inventory.length();i++){org.json.JSONObject row=inventory.getJSONObject(i);if(row.optBoolean("seen_in_latest_collection"))recent++;double margin=MarketWorkflow.dealMargin(row);if(Double.isFinite(margin)&&margin>=target){eligible++;best=Math.max(best,margin);}}
   String summary=inventory.length()+" annonces mémorisées · "+recent+" dans la dernière collecte\n"+eligible+" opportunités étayées à vérifier"+(eligible>0?"\nMeilleure marge estimée : CHF "+String.format(java.util.Locale.FRANCE,"%.2f",best):"");
   h.post(()->{if(info.isAttachedToWindow())info.setText(summary);});
  }catch(Exception e){h.post(()->{if(info.isAttachedToWindow())info.setText("Lecture impossible : "+e.getClass().getSimpleName());});}},"deal-dashboard").start();
 }
 void browseDealsInventory(){if(!readyMarket())return;new Thread(()->{try{org.json.JSONArray rows=MarketWorkflow.dealRows(this);h.post(()->{if(!isFinishing()&&!isDestroyed())renderCards(rows,0);});}catch(Exception e){h.post(()->Toast.makeText(this,"Annonces indisponibles",Toast.LENGTH_SHORT).show());}},"inventory-v88").start();}
 boolean marketBusy(){return ScrollService.instance!=null&&(ScrollService.instance.batch||ScrollService.instance.marketFinalizing);}
 boolean readyMarket(){if(marketBusy()){Toast.makeText(this,"Terminez la collecte avant cette action",Toast.LENGTH_SHORT).show();return false;}return true;}
 void menuEntry(String title,String subtitle,Runnable action){LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);item.setPadding(dp(16),dp(13),dp(16),dp(13));item.setBackground(shape(card,14));String base=title+"  ›",key=newFeatureKey(title);TextView t=label(base,16,fg);t.setTypeface(null,Typeface.BOLD);decorateNew(t,base,key,false);item.addView(t);item.addView(label(subtitle,13,muted));root.addView(item,new LinearLayout.LayoutParams(-1,-2));item.setOnClickListener(v->{seenFeature(t,base,key);action.run();});space(8);}
 void marketPage(){
  heading("Mes opportunités");space(5);root.addView(label("Bénéfices nets estimés, classés du plus élevé au plus faible. Vérifiez le prix et la disponibilité avant achat.",13,muted));space(10);
  LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);root.addView(list);list.addView(label("Lecture des opportunités…",14,muted));
  if(marketBusy()){list.removeAllViews();list.addView(label("Collecte en cours",14,muted));return;}
  new Thread(()->{try{org.json.JSONArray rows=MarketWorkflow.deals(this);h.post(()->{
   if(!list.isAttachedToWindow()||isFinishing()||isDestroyed())return;list.removeAllViews();
   list.addView(label(rows.length()+" opportunités étayées",16,fg));
   if(rows.length()==0){list.addView(label("Aucune opportunité répondant aux critères. Lancez une recherche des meilleures affaires depuis l’accueil.",14,muted));return;}
   for(int i=0;i<rows.length();i++){final org.json.JSONObject row=rows.optJSONObject(i);if(row==null)continue;org.json.JSONObject rec=row.optJSONObject("recommendation");if(rec==null)continue;
    LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);item.setPadding(dp(14),dp(14),dp(14),dp(14));item.setBackground(shape(card,16));
    TextView gain=label(String.format(java.util.Locale.FRANCE,"+%.2f CHF net estimé",row.optDouble("deal_margin_chf")),22,0xff15803d);gain.setTypeface(null,Typeface.BOLD);item.addView(gain);
    TextView t=label(row.optString("title","ID "+row.optString("id")),16,fg);t.setTypeface(null,Typeface.BOLD);item.addView(t);
    item.addView(label(MarketWorkflow.effectiveDecision(rec)+" · "+(row.optBoolean("seen_in_latest_collection")?"Dernière collecte":"Ancienne collecte, disponibilité à confirmer"),13,muted));
    item.addView(label("Prix de référence : "+money(rec,"reference_price_chf")+" · "+rec.optString("reference_price_checked_date"),13,fg));
    item.addView(label(marketPrices(row),13,fg));item.addView(label("Revente : "+money(rec,"resale_chf")+" · Achat max : "+money(rec,"max_buy_chf"),15,fg));
    item.addView(label("Transport : "+transportLabel(rec),13,muted));
    item.addView(label("Fin : "+row.optString("end_status","Non relevée")+"\nDisponibilité et état à vérifier",12,muted));
    LinearLayout buttons=new LinearLayout(this);Button details=new Button(this),ricardo=new Button(this);details.setText("Détails");ricardo.setText("Ricardo");details.setOnClickListener(v->marketDetail("deals",0,row,null,"‹ Retour aux opportunités"));ricardo.setOnClickListener(v->openForDetail(row));buttons.addView(details,new LinearLayout.LayoutParams(0,-2,1));buttons.addView(ricardo,new LinearLayout.LayoutParams(0,-2,1));item.addView(buttons);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(10);list.addView(item,lp);
   }
  });}catch(Exception e){h.post(()->{if(list.isAttachedToWindow()){list.removeAllViews();list.addView(label("Lecture impossible : "+e.getClass().getSimpleName(),14,muted));}});}},"deal-opportunities").start();
 }
 void activityHistory(){if(!readyMarket())return;new Thread(()->{try{java.util.ArrayList<String> rows=MarketTimeline.history(this);String summary=MarketTimeline.dashboard(this);h.post(()->{if(isFinishing()||isDestroyed())return;ScrollView sc=new ScrollView(this);LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(12),dp(16),dp(12));sc.addView(box);box.addView(label(summary,14,fg));String lastTitle=p.getString("lastChatTitleV74","");if(!lastTitle.isEmpty()){box.addView(label("Dernier titre proposé : "+lastTitle,14,fg));Button copy=new Button(this);copy.setText("Copier le titre");copy.setOnClickListener(v->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Titre Ricardo",lastTitle));Toast.makeText(this,"Titre copié",Toast.LENGTH_SHORT).show();});box.addView(copy);}for(String row:rows){TextView line=label(row,14,fg);line.setPadding(0,dp(12),0,dp(8));box.addView(line);}box.addView(label("Historique détaillé depuis V7.3 · 200 derniers événements affichés. Les anciennes dates connues restent visibles dans le résumé.",12,muted));new AlertDialog.Builder(this).setTitle("Historique d’activité").setView(sc).setPositiveButton("Fermer",null).show();});}catch(Exception e){h.post(()->Toast.makeText(this,"Historique indisponible",Toast.LENGTH_SHORT).show());}},"activity-history").start();}
 void chooseAnalysis(){if(!readyMarket())return;LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(12),dp(16),dp(12));AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Que souhaitez-vous faire ?").setView(box).setNegativeButton("Fermer",null).create();
  simpleExportAction(box,"Trouver de bonnes affaires","Valoriser les préliminaires ou identifier les nouvelles annonces",true,()->{dialog.dismiss();simplePendingMenu();});
  simpleExportAction(box,"Actualiser mes opportunités","Réévaluer les recommandations et la surveillance",false,()->{dialog.dismiss();simpleExportChoice("Actualiser mes opportunités","opportunities");});
  simpleExportAction(box,"Analyser mes scans","Étudier les fiches sélectionnées individuellement",false,()->{dialog.dismiss();simpleExportChoice("Analyser mes scans","scanned");});
  TextView advanced=label("Exports avancés  ›",14,muted);advanced.setPadding(dp(12),dp(16),dp(12),dp(8));advanced.setOnClickListener(v->{dialog.dismiss();advancedExportMenu();});box.addView(advanced);dialog.show();
 }
 void simpleExportAction(LinearLayout box,String title,String subtitle,boolean primary,Runnable click){LinearLayout cardBox=new LinearLayout(this);cardBox.setOrientation(LinearLayout.VERTICAL);cardBox.setPadding(dp(12),dp(14),dp(12),dp(14));cardBox.setBackground(shape(primary?blue:card,14));TextView t=label(title,17,primary?Color.WHITE:fg);t.setTypeface(null,Typeface.BOLD);String key=newFeatureKey(title);decorateNew(t,title,key,primary);cardBox.addView(t);cardBox.addView(label(subtitle,13,primary?Color.WHITE:muted));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);box.addView(cardBox,lp);cardBox.setOnClickListener(v->{seenFeature(t,title,key);click.run();});}
 void simpleExportChoice(String title,String scope){new AlertDialog.Builder(this).setTitle(title).setPositiveButton("Analyser avec ChatGPT",(d,k)->shareMarket(scope)).setNeutralButton("Enregistrer JSON",(d,k)->saveSimpleScope(scope)).setNegativeButton("Annuler",null).show();}
 void saveSimpleScope(String scope){if(!readyMarket())return;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"Ricardo_"+scope.replace(':','_')+"_V8.10.json");p.edit().putString("pendingExportScopeV72",scope).apply();try{startActivityForResult(i,89);}catch(ActivityNotFoundException e){p.edit().remove("pendingExportScopeV72").apply();Toast.makeText(this,"Export indisponible",Toast.LENGTH_SHORT).show();}}
 void simplePendingMenu(){if(!readyMarket())return;new Thread(()->{try{MarketWorkflow.AnalysisProgress progress=MarketWorkflow.analysisProgress(this);h.post(()->{
  if(isFinishing()||isDestroyed())return;int remaining=progress.total-progress.deep;LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(12),dp(16),dp(8));box.addView(label(remaining+" annonces à traiter · "+progress.deep+" analyses approfondies",16,fg));
  if(remaining==0){new AlertDialog.Builder(this).setTitle("Tout est analysé").setMessage("Aucune annonce restante. Lancez une nouvelle collecte ou actualisez vos opportunités.").setPositiveButton("Fermer",null).show();return;}
  box.addView(label("Phase de travail",14,fg));
  Spinner mode=new Spinner(this);mode.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Valoriser · "+progress.preliminary+" préliminaires","Identifier · "+progress.none+" sans analyse","Analyse complète · "+remaining+" restantes"}));mode.setSelection(progress.preliminary>0?0:1);box.addView(mode);
  TextView explanation=label("",14,muted);box.addView(explanation);
  mode.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){explanation.setText(new String[]{"Priorité : transformer les préliminaires en décisions. Réutilise les preuves et cherche les comparables manquants.","Compléter l’identité, l’état et le prix des annonces jamais étudiées ; conclure directement si possible.","Identification et valorisation dans le même lot ; rotation de toutes les annonces restantes."}[position]);}public void onNothingSelected(android.widget.AdapterView<?> parent){}});
  box.addView(label("Taille du lot",14,fg));Spinner size=new Spinner(this);size.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"20 annonces","50 annonces","100 annonces","Toutes les annonces restantes"}));size.setSelection(1);box.addView(size);
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Trouver de bonnes affaires").setView(box).setPositiveButton("Analyser avec ChatGPT",null).setNeutralButton("Enregistrer JSON",null).setNegativeButton("Annuler",null).create();d.show();
  for(int button:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEUTRAL})d.getButton(button).setOnClickListener(v->{int phase=mode.getSelectedItemPosition();if(new int[]{progress.preliminary,progress.none,remaining}[phase]==0){explanation.setText("Aucune annonce disponible dans cette phase. Choisis une autre phase.");return;}String scope="pending:"+new String[]{"preliminary","none","all"}[phase]+":"+new int[]{20,50,100,0}[size.getSelectedItemPosition()];d.dismiss();if(button==AlertDialog.BUTTON_POSITIVE)shareMarket(scope);else saveSimpleScope(scope);});
 });}catch(Exception e){h.post(()->Toast.makeText(this,"File indisponible",Toast.LENGTH_SHORT).show());}},"simple-pending").start();}
 void advancedExportMenu(){if(!readyMarket())return;String[] scopes={"all","delta","recommended","watch","scanned","incomplete","pending"};String[] titles={"Dernière collecte complète","Nouvelles annonces et changements de prix","Mes recommandations et fiches","Ma liste de surveillance","Mes annonces scannées","Annonces incomplètes","Annonces restant à analyser (lots)"};String[] labels={titles[0]+"\nToutes les annonces de la dernière session",titles[1]+"\nAnalyser uniquement les changements observés",titles[2]+"\nRéévaluer les opportunités retenues",titles[3]+"\nAnalyser les produits sélectionnés",titles[4]+"\nAnalyser les fiches relevées individuellement",titles[5]+"\nRetrouver les prix et titres manquants",titles[6]+"\nUniquement les ID sans analyse approfondie"};final int[] selected={6};new AlertDialog.Builder(this).setTitle("Quelles annonces exporter ?").setSingleChoiceItems(labels,6,(d,k)->selected[0]=k).setPositiveButton("Envoyer à ChatGPT",(d,k)->{if(selected[0]==6)pendingMenu();else shareMarket(scopes[selected[0]]);}).setNeutralButton("Enregistrer un fichier",(d,k)->{if(selected[0]==6)pendingMenu();else saveScope(selected[0],titles[selected[0]]);}).setNegativeButton("Annuler",null).show();}
 void pendingMenu(){if(!readyMarket())return;
  new Thread(()->{try{MarketWorkflow.AnalysisProgress progress=MarketWorkflow.analysisProgress(this);h.post(()->{
   if(isFinishing()||isDestroyed())return;
   LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(12),dp(16),dp(8));
   box.addView(label(progress.summary(),16,fg));ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(Math.max(1,progress.total));bar.setProgress(progress.deep);box.addView(bar);
   box.addView(label("Niveau à traiter",14,fg));Spinner level=new Spinner(this);level.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Toutes les analyses restantes","Aucune analyse","Analyse préliminaire à approfondir"}));box.addView(level);
   box.addView(label("Nombre d’annonces par lot",14,fg));Spinner size=new Spinner(this);size.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"10 annonces","20 annonces","50 annonces","100 annonces","200 annonces","Toutes les annonces restantes","Nombre personnalisé"}));size.setSelection(1);box.addView(size);
   EditText custom=new EditText(this);custom.setHint("Nombre d’annonces (entier positif)");custom.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);custom.setSingleLine(true);custom.setVisibility(View.GONE);box.addView(custom);
   size.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> parent){custom.setVisibility(View.GONE);}public void onItemSelected(AdapterView<?> parent,View v,int position,long id){custom.setVisibility(position==6?View.VISIBLE:View.GONE);}});
   box.addView(label("Les lots excluent les analyses approfondies. L’export ne change aucun niveau. Les grands lots utilisent une recherche groupée et des décisions courtes, sans abaisser les critères de preuve.",13,muted));
   AlertDialog dialog=new AlertDialog.Builder(this).setTitle("À analyser").setView(box).setPositiveButton("Exporter vers ChatGPT",null).setNeutralButton("Enregistrer un fichier",null).setNegativeButton("Consulter",null).create();dialog.show();
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{int l=level.getSelectedItemPosition(),n=selectedBatchSize(size,custom);if(n<0)return;dialog.dismiss();shareMarket("pending:"+new String[]{"all","none","preliminary"}[l]+":"+n);});
   dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{int l=level.getSelectedItemPosition(),n=selectedBatchSize(size,custom);if(n<0)return;dialog.dismiss();savePending(l,n);});
   dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{String filter=new String[]{"all","none","preliminary"}[level.getSelectedItemPosition()];dialog.dismiss();marketList("pending:"+filter,0);});
  });}catch(Exception e){h.post(()->Toast.makeText(this,"File d’analyse inaccessible : "+e.getMessage(),Toast.LENGTH_LONG).show());}},"pending-progress").start();
 }
 int selectedBatchSize(Spinner spinner,EditText custom){
  int i=spinner.getSelectedItemPosition();if(i>=0&&i<=5)return new int[]{10,20,50,100,200,0}[i];
  try{int n=Integer.parseInt(custom.getText().toString().trim());if(n>0)return n;}catch(NumberFormatException ignored){}
  custom.setError("Saisissez un entier positif valide");custom.requestFocus();return -1;
 }
 void savePending(int level,int count){if(!readyMarket())return;String scope="pending:"+new String[]{"all","none","preliminary"}[level]+":"+count;
  Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"Ricardo_A_Analyser_"+(count==0?"Toutes":String.valueOf(count))+"_V8.10.json");
  p.edit().putString("pendingExportScopeV72",scope).apply();
  try{startActivityForResult(i,89);}catch(ActivityNotFoundException e){p.edit().remove("pendingExportScopeV72").apply();Toast.makeText(this,"Export indisponible",Toast.LENGTH_SHORT).show();}
 }
 void saveScope(int index,String title){if(!readyMarket())return;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"Ricardo_"+new String[]{"Collecte","Nouveautes","Recommandations","Surveillance","Scans","Incompletes"}[index]+"_V8.10.json");try{startActivityForResult(i,70+index);}catch(ActivityNotFoundException e){Toast.makeText(this,"Export indisponible",Toast.LENGTH_SHORT).show();}}
 void backupMenu(){if(!readyMarket())return;new AlertDialog.Builder(this).setTitle("Sauvegarde et exports techniques").setItems(new String[]{"Dernière collecte (CSV ou JSON)","Historique complet des collectes (JSONL)","Exporter les annonces pour analyse (JSON)"},(d,k)->{if(k==0)showCollected();else if(k==1)exportHistory();else saveSimpleScope("deals");}).setPositiveButton("Fermer",null).show();}
 void exportMarket(int req){if(!readyMarket())return;String name=req==65?"Nouvelles":req==66?"Variations":"Delta";
  Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"Ricardo_"+name+"_V8.10.json");
  try{startActivityForResult(i,req);}catch(ActivityNotFoundException e){Toast.makeText(this,"Export indisponible",Toast.LENGTH_SHORT).show();}
 }
 void marketList(String scope,int page){if(!readyMarket())return;
  new Thread(()->{try{final org.json.JSONArray rows;if(scope.equals("watch"))rows=MarketReview.watchRows(this);else if(scope.equals("recommended"))rows=MarketWorkflow.recommended(this);else if(scope.equals("scanned"))rows=MarketWorkflow.scanned(this);else if(scope.startsWith("pending:"))rows=MarketWorkflow.pendingRows(this,scope.substring(8),0);else{MarketReview.Snapshot s=MarketReview.read(this);rows=scope.equals("new")?s.fresh:scope.equals("changes")?s.changes:scope.equals("incomplete")?MarketReview.incompleteRows(s.all):s.all;}
   h.post(()->{if(isFinishing()||isDestroyed())return;if(scope.equals("recommended"))recommendationView(rows,false,"",false);else renderMarketList(scope,page,rows);});
  }catch(Exception e){h.post(()->Toast.makeText(this,"Lecture impossible : "+e.getClass().getSimpleName(),Toast.LENGTH_LONG).show());}},"market-list").start();
 }
 static String categoryLabel(String raw){
  String s=raw.toLowerCase(java.util.Locale.ROOT);
  if(s.equals("category: lawnmowers"))return "Tondeuses";
  if(s.equals("category: bikes"))return "Vélos";
  if(s.equals("category: skis"))return "Skis";
  if(s.equals("category: barbecues"))return "Barbecues";
  if(s.startsWith("brand:lego"))return raw.replaceFirst("(?i)^brand:lego","LEGO").replace(",From CHF "," · de ").replace(" To CHF "," à ")+" CHF";
  return raw;
 }
 static boolean inCategory(org.json.JSONObject row,String category){
  if(category.isEmpty()||category.equals(row.optString("favorite")))return true;
  org.json.JSONArray f=row.optJSONArray("favorites");if(f!=null)for(int k=0;k<f.length();k++)if(category.equals(f.optString(k)))return true;
  return false;
 }
 String selectedCategory(java.util.ArrayList<String> cats,Spinner spinner){int i=spinner.getSelectedItemPosition();return i<=0||i>=cats.size()?"":cats.get(i);}
 void recommendationView(org.json.JSONArray rows,boolean showPassed,String category,boolean affordable){recommendationView(rows,showPassed,category,affordable,0);}
 void recommendationView(org.json.JSONArray rows,boolean showPassed,String category,boolean affordable,int scrollY){
  if(isFinishing()||isDestroyed())return;
  java.util.TreeSet<String> categories=new java.util.TreeSet<>();for(int j=0;j<rows.length();j++){org.json.JSONObject a=rows.optJSONObject(j);if(a==null)continue;org.json.JSONArray f=a.optJSONArray("favorites");if(f!=null)for(int k=0;k<f.length();k++)if(!f.optString(k).isEmpty())categories.add(f.optString(k));if(!a.optString("favorite").isEmpty())categories.add(a.optString("favorite"));}
  ScrollView sc=new ScrollView(this);LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);list.setPadding(dp(12),dp(8),dp(12),dp(8));sc.addView(list);
  TextView count=label("",14,fg);list.addView(count);
  Switch passed=new Switch(this);passed.setText("Afficher les annonces écartées");passed.setTextColor(fg);passed.setChecked(showPassed);list.addView(passed);
  Switch cap=new Switch(this);cap.setText("Masquer les prix au-dessus du plafond");cap.setTextColor(fg);cap.setChecked(affordable);list.addView(cap);
  java.util.ArrayList<String> cats=new java.util.ArrayList<>();cats.add("");cats.addAll(categories);java.util.ArrayList<String> labels=new java.util.ArrayList<>();labels.add("Tous les favoris");for(String raw:categories)labels.add(categoryLabel(raw));
  Spinner spinner=new Spinner(this);spinner.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,labels));spinner.setSelection(Math.max(0,cats.indexOf(category)));list.addView(spinner);
  Button reset=new Button(this);reset.setText("Réinitialiser les filtres");list.addView(reset);
  list.addView(label("Filtres instantanés · prix du dernier relevé, estimations non vérifiées.",12,muted));
  LinearLayout results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);list.addView(results);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Mes recommandations").setView(sc).setPositiveButton("Fermer",null).create();
  final String[] previousState={null};
  Runnable refresh=()->{
   String chosen=selectedCategory(cats,spinner);String state=chosen+"|"+passed.isChecked()+"|"+cap.isChecked();if(state.equals(previousState[0]))return;boolean first=previousState[0]==null;previousState[0]=state;
   results.removeAllViews();int buy=0,watch=0,pass=0,pending=0;java.util.ArrayList<org.json.JSONObject> filtered=new java.util.ArrayList<>();
   for(int j=0;j<rows.length();j++){org.json.JSONObject a=rows.optJSONObject(j);if(a==null||!inCategory(a,chosen))continue;int rank=MarketWorkflow.decisionRank(a);if(cap.isChecked()&&a.optBoolean("above_max_buy"))continue;if(rank==0)buy++;else if(rank==1)watch++;else if(rank==2)pending++;else pass++;if(rank==2||(rank==3&&!passed.isChecked()))continue;filtered.add(a);}
   count.setText("ACHETER "+buy+" · SURVEILLER "+watch+" · PASSER "+pass+(passed.isChecked()?"":" (masquées)")+"\nÀ ANALYSER "+pending+" · voir la file dédiée");
   dialog.setTitle("Mes recommandations · "+filtered.size());
  int previous=-1;
  for(org.json.JSONObject a:filtered){
    int rank=MarketWorkflow.decisionRank(a);int color=rank==0?0xff15803d:rank==1?0xffb45309:muted;String decision=rank==0?"ACHETER":rank==1?"SURVEILLER":rank==2?MarketWorkflow.PENDING:"PASSER";
    if(rank!=previous){results.addView(label(decision,16,color));previous=rank;}
    org.json.JSONObject rec=a.optJSONObject("recommendation");if(rec==null)continue;
    LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);item.setPadding(dp(12),dp(12),dp(12),dp(12));item.setBackground(shape(card,14));
    TextView t=label(a.optString("title","ID "+a.optString("id")),16,fg);t.setTypeface(null,Typeface.BOLD);item.addView(t);item.addView(label("ID "+a.optString("id")+" · Analyse "+MarketWorkflow.levelLabel(MarketWorkflow.level(rec)),12,muted));
    item.addView(label(marketPrices(a),14,fg));item.addView(label("Achat maximal : "+(MarketWorkflow.knownTransport(rec)?money(rec,"max_buy_chf"):"Non chiffré"),15,fg));item.addView(label("Revente estimée : "+rec.optString("resale_chf","—")+" CHF",14,fg));
    double margin=a.has("deal_margin_chf")?a.optDouble("deal_margin_chf"):MarketWorkflow.marginRank(a);if(Double.isFinite(margin))item.addView(label((a.has("adjusted_margin_chf")?"Marge actualisée (coûts constants) : ":"Marge importée (prix initial) : ")+String.format(java.util.Locale.FRANCE,"%+.2f CHF",margin),15,margin>=0?0xff15803d:0xffb91c1c));
    if(a.optBoolean("above_max_buy"))item.addView(label("Prix relevé au-dessus du plafond",14,0xffb91c1c));
    long seen=a.optLong("comparison_price_seen_ms",a.optLong("observed_at_ms"));item.addView(label(a.optString("bid_count_raw")+" · "+a.optString("end_status")+"\n"+a.optString("delivery")+(seen>0?"\nRelevé : "+MarketTimeline.display(seen):""),12,muted));
    LinearLayout bar=new LinearLayout(this);Button open=new Button(this),detail=new Button(this);open.setText("Ricardo");detail.setText("Détails");open.setOnClickListener(v->openForDetail(a));detail.setOnClickListener(v->{if(!readyMarket())return;int savedScroll=sc.getScrollY();boolean savedPassed=passed.isChecked(),savedCap=cap.isChecked();String savedCat=selectedCategory(cats,spinner);dialog.dismiss();marketDetail("recommended",0,a,()->recommendationView(rows,savedPassed,savedCat,savedCap,savedScroll),"‹ Retour aux recommandations");});bar.addView(open,new LinearLayout.LayoutParams(0,-2,1));bar.addView(detail,new LinearLayout.LayoutParams(0,-2,1));item.addView(bar);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);results.addView(item,lp);
  }
   if(filtered.isEmpty())results.addView(label("Aucune opportunité correspondant aux filtres.",14,muted));
   if(!first)sc.scrollTo(0,0);
  };
  dialog.show();refresh.run();
  passed.setOnCheckedChangeListener((v,on)->refresh.run());cap.setOnCheckedChangeListener((v,on)->refresh.run());
  spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int i,long id){refresh.run();}});
  reset.setOnClickListener(v->{passed.setChecked(false);cap.setChecked(false);spinner.setSelection(0);refresh.run();});
  if(scrollY>0)sc.post(()->sc.scrollTo(0,scrollY));
 }
 void renderMarketList(String scope,int page,org.json.JSONArray rows){
  int start=page*50,end=Math.min(start+50,rows.length());String[] items=new String[Math.max(0,end-start)];java.util.Set<String> watched=MarketReview.watched(this);
  for(int j=start;j<end;j++){org.json.JSONObject a=rows.optJSONObject(j);String id=a.optString("id");org.json.JSONObject rec=a.optJSONObject("recommendation");items[j-start]=(watched.contains(id)?"★ ":"")+(scope.startsWith("pending:")?MarketWorkflow.PENDING+" · "+MarketWorkflow.levelLabel(MarketWorkflow.level(rec))+" · ":rec==null?"":MarketWorkflow.effectiveDecision(rec)+" · ")+a.optString("title","ID "+id)+"\n"+marketPrices(a);}
  String title=(scope.equals("new")?"Nouvelles":scope.equals("changes")?"Variations":scope.equals("watch")?"Surveillance":scope.equals("recommended")?"Recommandations":scope.equals("scanned")?"Annonces scannées":scope.equals("incomplete")?"Annonces incomplètes":scope.startsWith("pending:")?"À analyser":"Dernière session")+" · "+rows.length();
  AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(title).setItems(items,(d,j)->{if(!readyMarket())return;d.dismiss();marketDetail(scope,page,rows.optJSONObject(start+j),()->renderMarketList(scope,page,rows),"‹ Retour à la liste");}).setNeutralButton("Fermer",null);
  if(page>0)b.setNegativeButton("Précédent",(d,k)->marketList(scope,page-1));if(end<rows.length())b.setPositiveButton("Suivant",(d,k)->marketList(scope,page+1));if(items.length==0)b.setMessage("Aucune annonce dans cette liste.");b.show();
 }
 String marketPrices(org.json.JSONObject a){if(!MarketCollector.hasPrice(a))return "Prix non collecté · annonce à vérifier";return "Enchère : "+a.optString("auction_price_raw","—")+" CHF · Achat : "+a.optString("buy_now_price_raw","—")+" CHF";}
 String money(org.json.JSONObject a,String k){return a==null||!a.has(k)||a.isNull(k)?"Non renseigné":a.optString(k)+" CHF";}
 String transportLabel(org.json.JSONObject rec){
  if(!MarketWorkflow.knownTransport(rec))return "Inconnu · marge non confirmée";
  String cost=money(rec,"transport_chf");
  switch(rec.optString("transport_method")){
   case "shipping":return "Envoi affiché : "+cost;
   case "pickup":return "Retrait estimé : "+cost;
   default:return cost+" · ancien import, non vérifié";
  }
 }
 void section(String t){space(12);heading(t);space(6);}
 void fact(String t,String value){if(value==null||value.trim().isEmpty()||value.equals("null"))value="Non renseigné";root.addView(label(t+" : "+value,14,fg));space(4);}
 void safeSource(String url,String title){if(url==null||url.isEmpty())return;Uri u=Uri.parse(url);if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null)return;secondary(title+"  ↗",()->{try{startActivity(new Intent(Intent.ACTION_VIEW,u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(ActivityNotFoundException e){Toast.makeText(this,"Navigateur indisponible",Toast.LENGTH_SHORT).show();}});}
 void marketDetail(String scope,int page,org.json.JSONObject a){marketDetail(scope,page,a,null,"‹ Retour au marché");}
 void marketDetail(String scope,int page,org.json.JSONObject a,Runnable back,String backLabel){
  if(!readyMarket())return;if(a==null){Toast.makeText(this,"Annonce indisponible",Toast.LENGTH_SHORT).show();return;}String id=a.optString("id");detailOriginTab=tab;tab=3;render();root.removeAllViews();detailPage=true;detailReturn=back;
  secondary(backLabel,()->closeDetail());
  org.json.JSONObject rec=null,d=null;try{rec=MarketWorkflow.recommendation(this,id);d=MarketWorkflow.detail(this,id);if(rec!=null)MarketWorkflow.annotate(this,a,rec);}catch(Exception e){root.addView(label("Certaines informations locales sont indisponibles",13,muted));}
  String title=d!=null&&!d.optString("pdp_title_raw").isEmpty()?d.optString("pdp_title_raw"):a.optString("title","Titre non collecté");
  String decision=MarketWorkflow.effectiveDecision(rec);root.addView(label(decision+" · Analyse "+MarketWorkflow.levelLabel(MarketWorkflow.level(rec)),15,decision.equals("ACHETER")?0xff15803d:0xffb45309));if(rec!=null){root.addView(label("Estimation importée non vérifiée"+(!rec.has("analysis_level")?" · ancienne analyse, niveau non certifié":""),13,muted));if(!decision.equals(rec.optString("decision")))fact("Décision importée conservée",rec.optString("decision"));}
  heading(title);fact("ID Ricardo",id);
  section("Chronologie");try{MarketTimeline.Dates dates=MarketTimeline.article(this,id);fact("Première détection",MarketTimeline.display(dates.first));fact("Dernier prix relevé",MarketTimeline.display(dates.lastPrice));fact("Dernier partage ChatGPT",MarketTimeline.display(dates.lastExport));if(dates.lastPrepared>dates.lastExport)fact("Dernier export préparé",MarketTimeline.display(dates.lastPrepared));if(dates.lastFile>0)fact("Dernier fichier enregistré",MarketTimeline.display(dates.lastFile));fact("Dernière analyse importée",MarketTimeline.display(rec==null?0:rec.optLong("imported_at_ms")));}catch(Exception e){fact("Dates","Indisponibles");}if(a.optBoolean("title_possibly_truncated"))fact("Titre initial","Potentiellement tronqué");
  section("Prix et rentabilité");
  fact("Prix relevés",marketPrices(a));if(rec!=null&&rec.has("reference_price_source_url")){fact("Prix vérifié en ligne selon l’analyse",money(rec,"reference_price_chf"));fact("Date de vérification",rec.optString("reference_price_checked_date"));safeSource(rec.optString("reference_price_source_url"),"Voir la source du prix");}fact("Achat maximal",MarketWorkflow.knownTransport(rec)?money(rec,"max_buy_chf"):"Non chiffré");fact("Revente estimée",money(rec,"resale_chf"));
  double margin=MarketWorkflow.marginRank(a);if(Double.isFinite(margin)){TextView t=label((a.has("adjusted_margin_chf")?"Marge actualisée à coûts constants : ":"Marge estimée au prix initial : ")+String.format(java.util.Locale.FRANCE,"%+.2f CHF",margin),20,margin>=0?0xff15803d:0xffb91c1c);root.addView(t);}else fact("Marge","Non renseignée");
  if(a.optBoolean("above_max_buy"))root.addView(label("Attention : prix relevé au-dessus du plafond",15,0xffb91c1c));
  if(rec!=null){fact("Commission",money(rec,"commission_chf"));fact("Transport retenu",transportLabel(rec));org.json.JSONObject transport=rec.optJSONObject("transport");if(transport!=null){
   if(!transport.isNull("shipping_chf")){fact("Frais d’envoi affichés",money(transport,"shipping_chf"));fact("Date du relevé de l’envoi",transport.optString("shipping_checked_date"));safeSource(transport.optString("shipping_source_url"),"Voir les frais de port sur Ricardo");}
   if(!transport.isNull("pickup_estimate_chf")){fact("Estimation du retrait",money(transport,"pickup_estimate_chf"));fact("Base de l’estimation",transport.optString("pickup_basis"));}}
   fact("Remise en état",money(rec,"repair_chf"));fact("Autres coûts",money(rec,"other_cost_chf"));fact("Temps de réparation",rec.has("repair_minutes")?rec.optString("repair_minutes")+" min":"Non renseigné");}
  section("Annonce et état");fact("Retrait / livraison",a.optString("delivery"));fact("Fin de vente",a.optString("end_status"));fact("Enchères",a.optString("bid_count_raw"));
  if(d!=null){org.json.JSONObject f=d.optJSONObject("fields");fact("État relevé",f==null?"":f.optString("condition_raw"));fact("Description relevée",f==null?"":f.optString("description_raw"));fact("État saisi manuellement",d.optString("manual_condition"));fact("Notes manuelles",d.optString("manual_description"));fact("Identification du scan",d.optString("identity_method"));}
  if(rec!=null){fact("État rapporté par l’analyse",rec.optString("condition_report"));fact("Confiance",rec.optString("confidence"));
    section("Vérifications avant achat");org.json.JSONArray checks=rec.optJSONArray("checks");if(checks==null||checks.length()==0)fact("Contrôles","Consulter la justification importée");else for(int j=0;j<checks.length();j++)root.addView(label("• "+checks.optString(j),14,fg));
    section("Comparables de revente");org.json.JSONArray comps=rec.optJSONArray("comparables");if(comps==null||comps.length()==0)fact("Comparables structurés","Non disponibles dans cette ancienne analyse");else for(int j=0;j<comps.length();j++){org.json.JSONObject x=comps.optJSONObject(j);if(x==null)continue;fact("Référence",x.optString("brand")+" "+x.optString("model"));fact("Prix",money(x,"price_chf"));fact("Statut",x.optString("status"));fact("Publication",x.optString("published_date"));fact("Clôture",x.optString("closed_date"));fact("Comparabilité",x.optString("comparability"));fact("Différences",x.optString("differences"));safeSource(x.optString("url"),"Consulter le comparable "+(j+1));}
    section("Justification de l’analyse");fact("Commentaire",rec.optString("reason"));java.util.regex.Matcher urls=java.util.regex.Pattern.compile("https://[^\\s<>]+").matcher(rec.optString("reason"));int n=0;while(urls.find()&&n<12)safeSource(urls.group().replaceAll("[;,)]+$",""),"Source importée "+(++n));
  }
  section("Actions");action("Ouvrir dans Ricardo",blue,()->openForDetail(a));
  
  secondary("Analyser cette annonce avec ChatGPT",()->shareMarket("scan:"+id));
  secondary("Saisir ou corriger l’état et les notes",()->editDetail(a));
  
  secondary("Copier le titre brut",()->((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Ricardo",a.optString("title",""))));
 }
 void showPriceHistory(String id){new Thread(()->{try{org.json.JSONArray rows=MarketWorkflow.priceHistory(this,id);org.json.JSONArray scans=MarketWorkflow.detailHistory(this,id);StringBuilder b=new StringBuilder("Prix de liste observés (pas des ventes)\\n");for(int i=0;i<rows.length();i++){org.json.JSONObject a=rows.getJSONObject(i);b.append(new java.util.Date(a.optLong("observed_at_ms"))).append(" : ").append(marketPrices(a)).append("\\n");}b.append("\\nRelevés de fiche\\n");for(int i=0;i<Math.min(50,scans.length());i++){org.json.JSONObject a=scans.getJSONObject(i);org.json.JSONObject f=a.optJSONObject("fields");b.append(new java.util.Date(a.optLong("observed_at_ms"))).append(" : ").append(f==null?"Aucun prix":marketPrices(f)).append("\\n");}h.post(()->new AlertDialog.Builder(this).setTitle("Historique individuel").setMessage(b.toString()).setPositiveButton("Fermer",null).show());}catch(Exception e){h.post(()->Toast.makeText(this,"Historique indisponible",Toast.LENGTH_SHORT).show());}},"history").start();}
 void handleSharedRicardo(Intent intent){
  if(!readyMarket())return;
  CharSequence shared=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);String url=MarketWorkflow.sharedUrl(shared==null?"":shared.toString());
  if(url.isEmpty()){new AlertDialog.Builder(this).setTitle("Lien Ricardo non reconnu").setMessage("Partagez le lien direct HTTPS d’une seule annonce Ricardo. Les liens raccourcis non résolus ne sont pas acceptés.").setPositiveButton("Fermer",null).show();return;}
  try{org.json.JSONObject pending=MarketWorkflow.draft(this);String id=MarketWorkflow.idFromUrl(url),old=pending.optString("id"),title=pending.optString("pdp_title_raw");
   boolean canAssociate=!title.isEmpty()&&(old.isEmpty()||old.equals(id));
   AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle("Annonce Ricardo reçue").setMessage("ID "+id+(canAssociate?"\n\nScan en attente : "+title+"\nAssociez uniquement si le lien concerne cette même annonce.":"\n\nVous pouvez enregistrer le lien pour l’analyser. Les données non relevées restent inconnues."));
   if(canAssociate){d.setPositiveButton("Associer au scan",(dialog,k)->{try{pending.put("id",id);pending.put("source_url",url);pending.put("identity_method","shared_ricardo_link_user_confirmed");MarketWorkflow.draft(this,pending);scanPreview();}catch(Exception e){Toast.makeText(this,"Association impossible",Toast.LENGTH_LONG).show();}});d.setNeutralButton("Lien seul",(dialog,k)->saveSharedLink(url));}
   else d.setPositiveButton("Enregistrer le lien",(dialog,k)->saveSharedLink(url));
   d.setNegativeButton("Annuler",null).show();
  }catch(Exception e){Toast.makeText(this,"Lien non enregistré : "+e.getMessage(),Toast.LENGTH_LONG).show();}
 }
 void saveSharedLink(String url){if(!readyMarket())return;try{String id=MarketWorkflow.idFromUrl(url);if(MarketWorkflow.detail(this,id)==null)MarketWorkflow.saveDetail(this,MarketWorkflow.linkDraft(this,url));org.json.JSONObject a=MarketWorkflow.known(this,id);if(a!=null){if(a.optString("title").isEmpty())a.put("title","Annonce Ricardo "+id);Toast.makeText(this,"Lien enregistré · données de fiche à compléter",Toast.LENGTH_LONG).show();marketDetail("scanned",0,a);}else Toast.makeText(this,"Lien enregistré",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Enregistrement impossible : "+e.getMessage(),Toast.LENGTH_LONG).show();}}
 void scanPreview(){
  tab=3;render();root.removeAllViews();detailPage=true;
  try{org.json.JSONObject row=MarketWorkflow.draft(this);if(!row.has("pdp_title_raw")){root.addView(label("Aucun scan en attente",16,fg));secondary("Retour au marché",()->render());return;}
   heading("Scanner annonce");fact("Titre détecté",row.optString("pdp_title_raw"));org.json.JSONObject f=row.optJSONObject("fields");if(f==null)f=new org.json.JSONObject();
   fact("Enchère",f.optString("auction_label_raw"));fact("Achat immédiat",f.optString("buy_now_label_raw"));fact("Nombre d’enchères",f.optString("bid_count_raw"));fact("Fin de vente",f.optString("end_status"));fact("Description",f.optString("description_raw"));fact("État",f.optString("condition_raw"));fact("Photos","Non collectées");
   section("Confirmer l’identité");root.addView(label("Vérifiez que l’ID correspond à cette annonce. S’il manque, retournez sur la même fiche Ricardo, appuyez sur Partager et choisissez Ricardo AutoScroll. Le scan reste en attente. Vous pouvez aussi coller le lien ici.",14,muted));
   EditText id=new EditText(this);id.setHint("ID Ricardo ou lien de la fiche");id.setText(row.optString("id"));root.addView(id);
   secondary("Coller le lien Ricardo",()->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData clip=cm.getPrimaryClip();if(clip!=null&&clip.getItemCount()>0)id.setText(clip.getItemAt(0).coerceToText(this));});
   action("Confirmer et enregistrer le scan",blue,()->{String raw=id.getText().toString().trim(),value=MarketWorkflow.resolveInput(raw);if(value.isEmpty()){Toast.makeText(this,"ID ou lien Ricardo invalide",Toast.LENGTH_LONG).show();return;}try{String old=row.optString("id");if(!old.isEmpty()&&!old.equals(value)){Toast.makeText(this,"ID différent du scan initial : rescanner la bonne annonce",Toast.LENGTH_LONG).show();return;}row.put("id",value);String source=MarketWorkflow.sharedUrl(raw);if(!source.isEmpty())row.put("source_url",source);if(!value.equals(old)||old.isEmpty())row.put("identity_method","user_confirmed_id_or_link");else row.put("identity_method",row.optString("identity_method")+"_user_confirmed");MarketWorkflow.saveDetail(this,row);MarketWorkflow.draft(this,new org.json.JSONObject());Toast.makeText(this,"Scan enregistré",Toast.LENGTH_SHORT).show();org.json.JSONObject a=MarketWorkflow.known(this,value);if(a!=null)marketDetail("scanned",0,a);else render();}catch(Exception e){Toast.makeText(this,"Enregistrement impossible : "+e.getMessage(),Toast.LENGTH_LONG).show();}});
   secondary("Retour à Ricardo pour partager le lien (scan conservé)",()->openRicardo());secondary("Retour au marché",()->render());
  }catch(Exception e){root.addView(label("Scan illisible : "+e.getMessage(),14,fg));secondary("Retour au marché",()->render());}
 }
 void openForDetail(org.json.JSONObject a){
  if(!readyMarket())return;String id=a.optString("id"),url=MarketReview.link(id);org.json.JSONObject rec=a.optJSONObject("recommendation");if(rec!=null){org.json.JSONObject ev=rec.optJSONObject("analysis_evidence");if(ev!=null&&id.equals(MarketWorkflow.idFromUrl(ev.optString("listing_url"))))url=ev.optString("listing_url");}if(url.isEmpty())return;
  MarketWorkflow.arm(this,id,a.optString("title"));
  try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(ActivityNotFoundException e){Toast.makeText(this,"Aucun navigateur disponible",Toast.LENGTH_SHORT).show();}
 }
 void editDetail(org.json.JSONObject a){
  if(!readyMarket())return;String id=a.optString("id");LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(8),dp(16),dp(8));EditText condition=new EditText(this),desc=new EditText(this);condition.setHint("État déclaré par le vendeur");desc.setHint("Description copiée / notes personnelles");desc.setMinLines(3);box.addView(condition);box.addView(desc);
  try{org.json.JSONObject prev=MarketWorkflow.detail(this,id);if(prev!=null){condition.setText(prev.optString("manual_condition"));desc.setText(prev.optString("manual_description"));}}catch(Exception ignored){}
  new AlertDialog.Builder(this).setTitle("Informations saisies manuellement").setView(box).setMessage("Ne saisissez aucune donnée personnelle du vendeur.").setNegativeButton("Annuler",null).setPositiveButton("Enregistrer",(d,k)->{try{
    org.json.JSONObject row=MarketWorkflow.detail(this,id);if(row==null)row=new org.json.JSONObject().put("id",id);
    row.put("manual_condition",condition.getText().toString());row.put("manual_description",desc.getText().toString());row.put("manual_input_at_ms",System.currentTimeMillis());MarketWorkflow.saveDetail(this,row);Toast.makeText(this,"Notes enregistrées",Toast.LENGTH_SHORT).show();
  }catch(Exception e){Toast.makeText(this,"Enregistrement impossible",Toast.LENGTH_LONG).show();}}).show();
 }
 void detailHistory(String id){new Thread(()->{try{org.json.JSONArray rows=MarketWorkflow.detailHistory(this,id);StringBuilder b=new StringBuilder();for(int i=0;i<Math.min(50,rows.length());i++){org.json.JSONObject a=rows.getJSONObject(i);b.append(new java.util.Date(a.optLong("observed_at_ms"))).append("\n").append(a.optString("pdp_title_raw")).append("\n").append(a.optString("fields")).append("\n\n");}
  h.post(()->new AlertDialog.Builder(this).setTitle("Historique fiche · "+rows.length()).setMessage(b.length()==0?"Aucun relevé":b.toString()).setPositiveButton("Fermer",null).show());}catch(Exception e){h.post(()->Toast.makeText(this,"Historique indisponible",Toast.LENGTH_SHORT).show());}},"detail-history").start();}
 void importRecommendations(){if(!readyMarket())return;
  new AlertDialog.Builder(this).setTitle("Importer depuis ChatGPT").setItems(new String[]{"Depuis un fichier de recommandations téléchargé","Depuis le presse-papiers (résultats copiés dans ChatGPT)"},(d,k)->{
    if(k==0){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");try{startActivityForResult(i,68);}catch(ActivityNotFoundException e){Toast.makeText(this,"Sélecteur indisponible",Toast.LENGTH_SHORT).show();}}
    else{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData clip=cm.getPrimaryClip();if(clip==null||clip.getItemCount()==0){Toast.makeText(this,"Presse-papiers vide",Toast.LENGTH_SHORT).show();return;}CharSequence raw=clip.getItemAt(0).getText();if(raw!=null)previewImport(raw.toString());else Toast.makeText(this,"Copiez le JSON texte",Toast.LENGTH_SHORT).show();}
  }).show();
 }
 View importReport(MarketEngine.Stats s,String extra){
  ScrollView scroll=new ScrollView(this);LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(20),dp(8),dp(20),dp(12));scroll.addView(box);
  box.addView(label(s.batch.isEmpty()?"Lot ancien ou non associé":"Lot "+s.batch,14,muted));
  if(s.taskCount>=0)box.addView(label(s.taskCount+" annonces proposées à l’analyse",14,muted));
  TextView big=label(s.opportunities+" opportunités enregistrées ou actualisées",21,fg);big.setTypeface(null,Typeface.BOLD);box.addView(big);
  if(s.opportunities>0)box.addView(label(String.format(java.util.Locale.FRANCE,"Meilleure marge importée : +%.2f CHF",s.bestOpportunity),17,0xff15803d));
  reportSection(box,"Cet import",s.received+" résultats reçus",s.saved+" modifications utiles",s.newDeep+" nouvelles conclusions étayées · "+s.updatedDeep+" actualisées");
  reportSection(box,"Lignes ignorées",s.unchanged+" identiques · "+s.reused+" reconduites",s.untreated+" lignes AUCUNE · "+s.protectedCount+" protégées",s.noEvidence+" sans information exploitable");
  if(!extra.isEmpty()){TextView note=label(extra,12,muted);note.setPadding(0,dp(12),0,0);box.addView(note);}
  return scroll;
 }
 void reportSection(LinearLayout box,String title,String... lines){
  TextView h=label(title,16,fg);h.setTypeface(null,Typeface.BOLD);h.setPadding(0,dp(14),0,dp(4));box.addView(h);for(String line:lines){TextView t=label(line,14,fg);t.setPadding(0,dp(2),0,dp(2));box.addView(t);}
 }
 void analysisResults(){if(!readyMarket())return;new Thread(()->{try{String message="Dernier bilan\n"+MarketEngine.lastImport(this)+"\n\nBibliothèque locale : "+MarketEngine.libraryCount(this)+" références historiques distinctes (sources importées, non vérifiées par AutoScroll).";h.post(()->{if(!isFinishing()&&!isDestroyed())new AlertDialog.Builder(this).setTitle("Rendement des analyses").setMessage(message).setPositiveButton("Fermer",null).show();});}catch(Exception e){h.post(()->Toast.makeText(this,"Bilan indisponible",Toast.LENGTH_SHORT).show());}},"analysis-results").start();}
 void marginSettings(){EditText value=new EditText(this);value.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);value.setText(String.valueOf(MarketEngine.target(this)));AlertDialog d=new AlertDialog.Builder(this).setTitle("Objectif de marge CHF").setMessage("Objectif net après frais chiffrés, avant rémunération du temps. S’applique aux nouveaux lots uniquement. Les anciens résultats ne sont pas recalculés.").setView(value).setNegativeButton("Annuler",null).setPositiveButton("Enregistrer",null).create();d.show();d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{double n=Double.parseDouble(value.getText().toString().trim().replace(',','.'));if(!Double.isFinite(n)||n<0||n>10000000)throw new IllegalArgumentException();p.edit().putFloat("targetMarginV76",(float)n).apply();d.dismiss();render();}catch(Exception ex){value.setError("Montant CHF positif ou nul");}});}
 void previewImport(String raw){if(!readyMarket())return;new Thread(()->{try{MarketWorkflow.ValidatedBatch input=MarketWorkflow.validate(this,raw);MarketEngine.Stats preview=MarketWorkflow.importRows(this,input,false);
  String note="Les résultats identiques ou moins complets ne remplacent pas les données locales. Sources importées, non vérifiées par AutoScroll. Les marges sont calculées si les coûts sont complets.";
  h.post(()->{if(isFinishing()||isDestroyed())return;new AlertDialog.Builder(this).setTitle("Confirmer l’import différentiel").setView(importReport(preview,note)).setNegativeButton("Annuler",null).setPositiveButton("Importer",(d,k)->{if(!readyMarket())return;new Thread(()->{try{MarketEngine.Stats stats=MarketWorkflow.importRows(this,input,true);MarketTimeline.record(this,"import",stats.summary(),stats.changedIds);h.post(()->{if(isFinishing()||isDestroyed())return;tab=0;render();new AlertDialog.Builder(this).setTitle("Bilan de l’import").setView(importReport(stats,"")).setPositiveButton("Fermer",null).show();});}catch(Exception e){h.post(()->Toast.makeText(this,"Import impossible : "+e.getMessage(),Toast.LENGTH_LONG).show());}},"recommendation-save").start();}).show();});
 }catch(Exception e){h.post(()->new AlertDialog.Builder(this).setTitle("Import refusé").setMessage(e.getMessage()).setPositiveButton("OK",null).show());}}, "recommendation-validation").start();}
 void filterMarket(){if(!readyMarket())return;
  LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(8),dp(16),dp(8));EditText query=new EditText(this),max=new EditText(this);query.setHint("Titre ou ID");max.setHint("Prix max CHF (facultatif)");max.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);box.addView(query);box.addView(max);
  Spinner mode=new Spinner(this),sort=new Spinner(this),fav=new Spinner(this);mode.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Tous modes","Enchère","Achat immédiat"}));sort.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Prix croissant","Prix décroissant","Nouveaux en premier"}));fav.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Tous favoris","Lawnmowers","Bikes","Lego","Skis","Barbecues"}));box.addView(fav);box.addView(mode);box.addView(sort);
  new AlertDialog.Builder(this).setTitle("Rechercher et filtrer").setView(box).setNegativeButton("Annuler",null).setPositiveButton("Afficher",(d,k)->{
   String q=query.getText().toString().trim().toLowerCase(java.util.Locale.ROOT),limit=max.getText().toString().trim(),f=fav.getSelectedItemPosition()==0?"":fav.getSelectedItem().toString().toLowerCase(java.util.Locale.ROOT);int m=mode.getSelectedItemPosition(),s=sort.getSelectedItemPosition();double cap=Double.POSITIVE_INFINITY;try{if(!limit.isEmpty())cap=Double.parseDouble(limit.replace(',','.'));}catch(Exception e){Toast.makeText(this,"Prix invalide",Toast.LENGTH_SHORT).show();return;}final double ceiling=cap;
   new Thread(()->{try{org.json.JSONArray source=MarketReview.read(this).all;java.util.ArrayList<org.json.JSONObject> rows=new java.util.ArrayList<>();
    for(int i=0;i<source.length();i++){org.json.JSONObject a=source.getJSONObject(i);if(!q.isEmpty()&&!a.optString("title").toLowerCase(java.util.Locale.ROOT).contains(q)&&!a.optString("id").contains(q))continue;if(!f.isEmpty()&&!a.optString("favorites").toLowerCase(java.util.Locale.ROOT).contains(f))continue;double value=filterPrice(a,m);if((m!=0||Double.isFinite(ceiling))&&!Double.isFinite(value)||value>ceiling)continue;rows.add(a);}
    rows.sort((a,b)->{if(s==2){int t=Boolean.compare(b.optBoolean("new_to_local_history"),a.optBoolean("new_to_local_history"));if(t!=0)return t;}double av=filterPrice(a,m),bv=filterPrice(b,m);if(!Double.isFinite(av))return Double.isFinite(bv)?1:0;if(!Double.isFinite(bv))return -1;return s==1?Double.compare(bv,av):Double.compare(av,bv);});org.json.JSONArray result=new org.json.JSONArray();for(org.json.JSONObject a:rows)result.put(a);
    h.post(()->renderCards(result,0));
   }catch(Exception e){h.post(()->Toast.makeText(this,"Recherche impossible",Toast.LENGTH_SHORT).show());}},"market-filter").start();
  }).show();
 }
 double filterPrice(org.json.JSONObject a,int mode){double x=rawPrice(a.optString("auction_price_raw")),y=rawPrice(a.optString("buy_now_price_raw"));return mode==1?x:mode==2?y:Math.min(x,y);}
 double rawPrice(String raw){try{return Double.parseDouble(raw.replace("CHF","").replace("'","").replace("’","").replace(" ","").replace(',','.'));}catch(Exception e){return Double.POSITIVE_INFINITY;}}
 void renderCards(org.json.JSONArray rows,int page){renderCards(rows,page,0);}
 void renderCards(org.json.JSONArray rows,int page,int scrollY){
  if(isFinishing()||isDestroyed())return;ScrollView sc=new ScrollView(this);LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);list.setPadding(dp(12),dp(8),dp(12),dp(8));sc.addView(list);int start=page*20,end=Math.min(start+20,rows.length());
  AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle("Résultats · "+rows.length()).setView(sc).setNeutralButton("Fermer",null);
  if(page>0)builder.setNegativeButton("Précédent",(d,k)->renderCards(rows,page-1));if(end<rows.length())builder.setPositiveButton("Suivant",(d,k)->renderCards(rows,page+1));AlertDialog dialog=builder.create();
  for(int i=start;i<end;i++){org.json.JSONObject a=rows.optJSONObject(i);LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);item.setPadding(dp(12),dp(12),dp(12),dp(12));item.setBackground(shape(card,14));TextView t=label(a.optString("title","ID "+a.optString("id")),16,fg);t.setTypeface(null,Typeface.BOLD);item.addView(t);item.addView(label(marketPrices(a),14,fg));item.addView(label(a.optString("delivery")+"\n"+a.optString("end_status")+" · "+a.optString("bid_count_raw"),12,muted));LinearLayout bar=new LinearLayout(this);Button open=new Button(this),watch=new Button(this);open.setText("Ricardo");watch.setText(MarketReview.watched(this).contains(a.optString("id"))?"★":"☆");open.setOnClickListener(v->openForDetail(a));watch.setOnClickListener(v->watch.setText(MarketReview.toggleWatch(this,a.optString("id"))?"★":"☆"));bar.addView(open,new LinearLayout.LayoutParams(0,-2,1));bar.addView(watch,new LinearLayout.LayoutParams(0,-2,1));item.addView(bar);t.setOnClickListener(v->{if(!readyMarket())return;int savedScroll=sc.getScrollY();dialog.dismiss();marketDetail("all",page,a,()->renderCards(rows,page,savedScroll),"‹ Retour aux résultats");});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);list.addView(item,lp);}
  if(rows.length()==0)list.addView(label("Aucun résultat",15,fg));dialog.show();if(scrollY>0)sc.post(()->sc.scrollTo(0,scrollY));
 }
 void shareMarket(String scope){if(!readyMarket())return;
  Toast.makeText(this,"Préparation du JSON…",Toast.LENGTH_SHORT).show();
  new Thread(()->{try{final MarketShareProvider.Prepared prepared=MarketShareProvider.prepare(this,scope);final Uri uri=prepared.uri;
   h.post(()->{if(isFinishing()||isDestroyed())return;String prompt="MISSION RICARDO AUTOSCROLL — FLIPPING SUISSE\n"+
       "\n"+
       "1. OBJECTIF UNIQUE\n"+
       "\n"+
       "Identifier les meilleures affaires de flipping en Suisse, maximiser le bénéfice net potentiel et la facilité de revente.\n"+
       "\n"+
       "Traite le fichier JSON joint comme une mission complète à exécuter dans cette réponse, et non comme une première passe exploratoire.\n"+
       "\n"+
       "Ne demande pas de validation intermédiaire. Ne propose pas de poursuivre dans une prochaine réponse. Ne limite pas les catégories à mes goûts, à une saison, à un nombre prédéfini de recommandations ou à un budget global.\n"+
       "\n"+
       "Respecte target_margin_chf.\n"+
       "\n"+
       "2. PROTOCOLE D'EXÉCUTION OBLIGATOIRE\n"+
       "\n"+
       "Phase A — Inventaire et présélection exhaustive\n"+
       "\n"+
       "Avant toute recherche Internet approfondie :\n"+
       "\n"+
       "- Charge intégralement le JSON avec les outils appropriés, sans te limiter à son aperçu textuel éventuellement tronqué.\n"+
       "- Contrôle batch_id, task_ids, articles, category_groups, analyses existantes et reference_library.\n"+
       "- Examine individuellement chaque ID unique de task_ids.\n"+
       "- Évalue tous les titres bruts, prix, modes de vente, marques, modèles, observations, frais de livraison et analyses existantes.\n"+
       "- Distingue les annonces vues dans la dernière collecte des annonces anciennes dont la disponibilité est inconnue.\n"+
       "- Si les catégories sont absentes ou inutilisables, établis une classification provisoire à partir des titres et des favoris.\n"+
       "- Attribue une priorité de recherche à chaque ID selon son potentiel économique, sa facilité de revente, son niveau d'identification, ses risques et la disponibilité probable de preuves.\n"+
       "\n"+
       "Maintiens un registre interne par ID indiquant sa priorité, son état de traitement, les recherches effectuées et leur résultat.\n"+
       "\n"+
       "La bibliothèque de comparables n'est pas une liste de tâches.\n"+
       "\n"+
       "CONTRÔLE OBLIGATOIRE : la présélection doit couvrir 100 % des ID de task_ids avant de commencer la phase B. Un simple comptage des ID ne constitue pas une présélection.\n"+
       "\n"+
       "Phase B — Organisation des recherches\n"+
       "\n"+
       "Regroupe les pistes prioritaires par marque, modèle, type de produit et marché de revente.\n"+
       "\n"+
       "Organise les recherches par lots afin de mutualiser les requêtes et les comparables.\n"+
       "\n"+
       "Exploite les analyses et preuves existantes encore pertinentes. Ne recommence pas l'identification d'un produit déjà correctement documenté.\n"+
       "\n"+
       "Ne confonds pas des variantes différentes d'un même modèle.\n"+
       "\n"+
       "Utilise category_groups comme inventaire, jamais comme quota.\n"+
       "\n"+
       "Assure une première exploration des pistes prometteuses de toutes les familles avant de concentrer davantage d'effort sur les plus rentables.\n"+
       "\n"+
       "Une famille facile à documenter, par exemple LEGO, ne doit pas monopoliser les recherches au détriment de l'outillage, de l'électronique, des montres, des métaux, des pièces détachées ou d'autres catégories prometteuses.\n"+
       "\n"+
       "Phase C — Vérifications approfondies\n"+
       "\n"+
       "Vérifie systématiquement les pistes prioritaires.\n"+
       "\n"+
       "Pour chaque piste :\n"+
       "\n"+
       "1. Recherche la fiche Ricardo originale.\n"+
       "2. Vérifie le prix, le mode de vente, la disponibilité, la fin d'enchère, l'état, les accessoires et les frais.\n"+
       "3. Identifie précisément le produit.\n"+
       "4. Recherche les comparables suisses pertinents.\n"+
       "5. Évalue la rentabilité nette, les risques, la facilité de revente et le travail nécessaire.\n"+
       "6. Enregistre immédiatement les preuves et le résultat.\n"+
       "\n"+
       "Si le lien direct échoue, utilise successivement les méthodes alternatives pertinentes :\n"+
       "\n"+
       "- preferred_listing_url ;\n"+
       "- ricardo_url_candidate ;\n"+
       "- recherche de l'ID exact ;\n"+
       "- recherche du titre exact ;\n"+
       "- recherche du titre avec l'ID ;\n"+
       "- variantes linguistiques et URL Ricardo complètes retrouvées.\n"+
       "\n"+
       "Si une recherche ne produit plus d'information utile, passe à la piste suivante. Ne consacre pas une part disproportionnée de l'effort à une annonce difficilement accessible.\n"+
       "\n"+
       "Une ou deux preuves comparables solides suffisent lorsque la conclusion économique est robuste. Ne multiplie pas inutilement les recherches pour une piste déjà suffisamment documentée.\n"+
       "\n"+
       "Phase D — Gestion dynamique de l'effort\n"+
       "\n"+
       "Optimise le nombre d'opportunités rentables vérifiées par rapport à l'effort de recherche.\n"+
       "\n"+
       "Priorise :\n"+
       "\n"+
       "- bénéfice net potentiel élevé ;\n"+
       "- écart important entre prix d'achat et valeur de revente ;\n"+
       "- marque et modèle identifiables ;\n"+
       "- demande et facilité de revente ;\n"+
       "- remise en état simple ;\n"+
       "- annonces récentes ;\n"+
       "- achats immédiats attractifs ;\n"+
       "- enchères proches de leur échéance ;\n"+
       "- lots pouvant être revendus séparément ;\n"+
       "- matériel sous-évalué ou mal catégorisé ;\n"+
       "- annonces dont les comparables peuvent être réutilisés.\n"+
       "\n"+
       "Après chaque groupe de recherches, réévalue les pistes restantes et adapte les priorités.\n"+
       "\n"+
       "Évite les recherches redondantes, les longues descriptions intermédiaires, les analyses économiques prématurées et les comparables excessivement nombreux.\n"+
       "\n"+
       "Utilise l'essentiel de l'effort disponible pour rechercher et vérifier les affaires, plutôt que pour rédiger la présentation.\n"+
       "\n"+
       "Ne considère jamais un nombre arbitraire d'opportunités trouvées comme une condition suffisante de clôture.\n"+
       "\n"+
       "3. VÉRIFICATION DES DONNÉES\n"+
       "\n"+
       "Distingue strictement :\n"+
       "\n"+
       "- prix capturé par AutoScroll ;\n"+
       "- prix indexé ancien ;\n"+
       "- prix actuel confirmé ;\n"+
       "- prochaine enchère ;\n"+
       "- prix d'achat immédiat ;\n"+
       "- prix demandé pour un comparable ;\n"+
       "- prix réellement vendu.\n"+
       "\n"+
       "Ne présente pas une annonce ancienne comme active ni un prix demandé comme une vente réalisée.\n"+
       "\n"+
       "Recherche des comparables suisses sourcés, de préférence des ventes réalisées.\n"+
       "\n"+
       "Estime prudemment la valeur de revente. Explicite les différences de modèle, d'état, d'accessoires et de composition.\n"+
       "\n"+
       "Pour les lots, évalue la revente globale et la revente fractionnée lorsque cela améliore réellement le bénéfice. Intègre le temps de tri, de préparation et le risque d'invendus.\n"+
       "\n"+
       "N'invente aucun prix, état, accessoire, frais, disponibilité, comparable ou résultat de vente.\n"+
       "\n"+
       "Si les preuves sont insuffisantes, conserve la piste en À ANALYSER uniquement si son potentiel et les nouvelles informations obtenues justifient sa présence dans les résultats.\n"+
       "\n"+
       "Aucune enchère et aucun contact vendeur.\n"+
       "\n"+
       "4. ÉCONOMIE\n"+
       "\n"+
       "AutoScroll recalcule la marge nette et le plafond d'achat.\n"+
       "\n"+
       "Renseigne :\n"+
       "\n"+
       "- resale_chf\n"+
       "- commission_chf\n"+
       "- transport_chf\n"+
       "- repair_chf\n"+
       "- repair_minutes\n"+
       "- other_cost_chf\n"+
       "- reference_price_chf\n"+
       "- reference_price_mode\n"+
       "- reference_price_source_url\n"+
       "- reference_price_checked_date\n"+
       "\n"+
       "Explique le taux de commission utilisé. Vérifie le barème applicable lorsque possible.\n"+
       "\n"+
       "Évalue la remise en état cosmétique, les consommables, l'emballage, les tests et les autres frais pertinents.\n"+
       "\n"+
       "Distingue les coûts confirmés des estimations.\n"+
       "\n"+
       "Pour les articles nécessitant une réparation mécanique ou électronique incertaine, ne suppose pas que cette réparation réussira.\n"+
       "\n"+
       "Transport\n"+
       "\n"+
       "Renseigne transport.shipping_chf d'après le tarif affiché sur la fiche Ricardo de cet ID, avec shipping_source_url et shipping_checked_date.\n"+
       "\n"+
       "Quand le retrait est possible et chiffrable, renseigne pickup_estimate_chf et pickup_basis, avec trajet aller-retour, distance et hypothèse de coût.\n"+
       "\n"+
       "N'invente pas de point de départ.\n"+
       "\n"+
       "Indique shipping_available, pickup_available et distant uniquement lorsqu'ils sont connus ou justifiés.\n"+
       "\n"+
       "Compare les options disponibles. Privilégie l'envoi affiché si le retrait est lointain ou plus coûteux.\n"+
       "\n"+
       "Ne renseigne jamais un port à zéro sans gratuité explicite, ni un retrait à zéro par défaut.\n"+
       "\n"+
       "Pour un trajet inconnu, utilise null et ne présente pas de marge définitive.\n"+
       "\n"+
       "Le champ transport_chf est recalculé à l'import lorsque transport est fourni.\n"+
       "\n"+
       "5. DÉCISIONS\n"+
       "\n"+
       "ACHETER : achat immédiat suffisamment confirmé, comparables pertinents, coûts chiffrés et marge nette conforme à target_margin_chf.\n"+
       "\n"+
       "SURVEILLER : enchère suffisamment documentée et rentable au prix actuel, avec plafond d'achat économique.\n"+
       "\n"+
       "À ANALYSER : candidat prometteur ayant apporté des faits nouveaux, mais dont les preuves restent insuffisantes pour confirmer la rentabilité.\n"+
       "\n"+
       "PASSER : rejet factuel démontré, sourcé et utile. Ne jamais attribuer PASSER après une simple présélection ou un échec d'accès à la fiche.\n"+
       "\n"+
       "Une annonce non approfondie conserve son analyse existante.\n"+
       "\n"+
       "Ne rétrograde pas une ancienne analyse valide.\n"+
       "\n"+
       "6. CONTRÔLE DE CLÔTURE OBLIGATOIRE\n"+
       "\n"+
       "Avant de produire les résultats définitifs, contrôle le registre interne.\n"+
       "\n"+
       "Vérifie que :\n"+
       "\n"+
       "- 100 % des ID de task_ids ont été réellement présélectionnés ;\n"+
       "- toutes les familles prometteuses ont été explorées ;\n"+
       "- chaque piste prioritaire a fait l'objet d'une tentative de vérification ;\n"+
       "- les méthodes alternatives pertinentes ont été utilisées en cas de blocage ;\n"+
       "- les pistes les plus rentables ont reçu suffisamment d'effort ;\n"+
       "- aucune recherche inutilement répétitive n'a écarté des pistes plus prometteuses ;\n"+
       "- aucune opportunité étayée et rentable n'a été oubliée dans l'export ;\n"+
       "- les analyses existantes n'ont pas été dégradées.\n"+
       "\n"+
       "Distingue impérativement :\n"+
       "\n"+
       "A. Vérification concluante.\n"+
       "\n"+
       "B. Vérification tentée mais bloquée, avec cause précise.\n"+
       "\n"+
       "C. Vérification non tentée.\n"+
       "\n"+
       "Une piste non tentée ne peut jamais être présentée comme inaccessible ou impossible à vérifier.\n"+
       "\n"+
       "Tant qu'il reste des pistes prioritaires non tentées, poursuis les recherches dans la mesure des capacités disponibles avant de rédiger la réponse finale.\n"+
       "\n"+
       "En cas de limite technique ou de capacité réelle, livre les résultats obtenus, quantifie précisément le travail non effectué et ne prétends pas avoir terminé la mission.\n"+
       "\n"+
       "7. RÉSULTATS UTILISATEUR\n"+
       "\n"+
       "Présente directement les meilleures affaires, classées principalement par bénéfice net estimé, puis par facilité de revente, risque et effort nécessaire.\n"+
       "\n"+
       "Pour chaque opportunité retenue :\n"+
       "\n"+
       "- titre original exact et indication si tronqué ;\n"+
       "- ID exact ;\n"+
       "- lien Ricardo ;\n"+
       "- prix et mode de vente ;\n"+
       "- valeur de revente prudente ;\n"+
       "- frais détaillés ;\n"+
       "- bénéfice net estimé ;\n"+
       "- plafond d'achat estimé ;\n"+
       "- état et accessoires ;\n"+
       "- facilité de revente ;\n"+
       "- risques ;\n"+
       "- travaux et temps nécessaires ;\n"+
       "- sources ;\n"+
       "- décision.\n"+
       "\n"+
       "Ne présente pas de marge définitive lorsque les données indispensables sont inconnues.\n"+
       "\n"+
       "Présente ensuite un bilan par catégorie :\n"+
       "\n"+
       "- nombre d'ID ;\n"+
       "- nombre réellement présélectionné ;\n"+
       "- nombre de pistes prioritaires ;\n"+
       "- nombre de vérifications tentées ;\n"+
       "- nombre de vérifications concluantes ;\n"+
       "- nombre de vérifications bloquées ;\n"+
       "- nombre de pistes prioritaires non tentées ;\n"+
       "- nombre d'opportunités retenues.\n"+
       "\n"+
       "Indique les causes des blocages et les limites réelles.\n"+
       "\n"+
       "Ne produis pas des dizaines de lignes préliminaires sans intérêt pour atteindre un quota.\n"+
       "\n"+
       "Si aucune affaire rentable n'est suffisamment étayée, dis-le clairement.\n"+
       "\n"+
       "8. EXPORT JSON DIFFÉRENTIEL UNIQUE\n"+
       "\n"+
       "Produis un seul fichier JSON final valide et téléchargeable pour AutoScroll.\n"+
       "\n"+
       "Inclure uniquement les nouvelles opportunités ou les analyses réellement améliorées et utiles.\n"+
       "\n"+
       "Recopie exactement batch_id.\n"+
       "\n"+
       "Utilise uniquement les ID appartenant à task_ids.\n"+
       "\n"+
       "Aucun doublon, aucun ID provenant uniquement de reference_library, aucune ancienne analyse inchangée, aucune ligne AUCUNE.\n"+
       "\n"+
       "APPROFONDIE économique exige :\n"+
       "\n"+
       "- analysis_evidence avec listing_url correspondant à cet ID ;\n"+
       "- checked_date au format AAAA-MM-JJ ;\n"+
       "- findings concrets ;\n"+
       "- reference_price_chf ;\n"+
       "- reference_price_mode auction ou buy_now ;\n"+
       "- reference_price_source_url correspondant à cet ID ;\n"+
       "- reference_price_checked_date ;\n"+
       "- tous les coûts chiffrés ;\n"+
       "- au moins un comparable exact ou proche, distinct, avec modèle, prix, statut et URL HTTPS.\n"+
       "\n"+
       "Pour une exclusion factuelle décisive, renseigne disqualifying_fact et sa source dans reason.\n"+
       "\n"+
       "Conserve les preuves antérieures encore valables et leurs dates.\n"+
       "\n"+
       "Si les données restent insuffisantes, utilise PRELIMINAIRE et À ANALYSER, uniquement pour un candidat prometteur avec des faits nouveaux.\n"+
       "\n"+
       "Format :\n"+
       "\n"+
       "{\n"+
       "  \"batch_id\": \"UUID exact\",\n"+
       "  \"recommendations\": [\n"+
       "    {\n"+
       "      \"id\": \"ID exact\",\n"+
       "      \"decision\": \"SURVEILLER\",\n"+
       "      \"analysis_level\": \"APPROFONDIE\",\n"+
       "      \"analysis_origin\": \"NEW\",\n"+
       "      \"analysis_evidence\": {\n"+
       "        \"listing_url\": null,\n"+
       "        \"checked_date\": null,\n"+
       "        \"findings\": null\n"+
       "      },\n"+
       "      \"reference_price_chf\": null,\n"+
       "      \"reference_price_mode\": null,\n"+
       "      \"reference_price_source_url\": null,\n"+
       "      \"reference_price_checked_date\": null,\n"+
       "      \"resale_chf\": null,\n"+
       "      \"commission_chf\": null,\n"+
       "      \"transport_chf\": null,\n"+
       "      \"transport\": {\n"+
       "        \"shipping_chf\": null,\n"+
       "        \"shipping_source_url\": null,\n"+
       "        \"shipping_checked_date\": null,\n"+
       "        \"pickup_estimate_chf\": null,\n"+
       "        \"pickup_basis\": null,\n"+
       "        \"shipping_available\": null,\n"+
       "        \"pickup_available\": null,\n"+
       "        \"distant\": null\n"+
       "      },\n"+
       "      \"repair_chf\": null,\n"+
       "      \"repair_minutes\": null,\n"+
       "      \"other_cost_chf\": null,\n"+
       "      \"brand\": null,\n"+
       "      \"model\": null,\n"+
       "      \"condition_report\": null,\n"+
       "      \"confidence\": null,\n"+
       "      \"reason\": \"Justification concise, revente, risques et sources\",\n"+
       "      \"checks\": [],\n"+
       "      \"comparables\": []\n"+
       "    }\n"+
       "  ]\n"+
       "}\n"+
       "\n"+
       "Champs des comparables : brand, model, price_chf, status, comparability, differences, url, published_date, closed_date.\n"+
       "\n"+
       "Maximum 5000 lignes et 10 Mio.\n"+
       "\n"+
       "Si aucune amélioration utile, recommendations vide.\n"+
       "\n"+
       "Aucun champ max_buy_chf ou net_margin_chf nécessaire dans le JSON.\n"+
       "\n"+
       "Avant livraison, valide automatiquement la syntaxe JSON, le batch_id, l'appartenance des ID à task_ids, l'absence de doublons et la cohérence des décisions avec les preuves.\n"+
       "\n"+
       "9. RÈGLE FINALE\n"+
       "\n"+
       "La priorité absolue est de trouver le maximum de bénéfices exploitables, pas de produire un rapport volumineux.\n"+
       "\n"+
       "Ne confonds jamais inventaire, présélection, tentative de vérification et analyse approfondie.\n"+
       "\n"+
       "Ne clôture pas prématurément la mission parce que quelques bonnes affaires ont été trouvées.\n"+
       "\n"+
       "Ne demande pas à l'utilisateur de relancer l'analyse pour effectuer un travail qui pouvait être réalisé dans la réponse actuelle.";
    ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Prompt Ricardo",prompt));
    Intent i=new Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM,uri).putExtra(Intent.EXTRA_SUBJECT,prepared.title).putExtra(Intent.EXTRA_TEXT,prompt).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK);i.setClipData(ClipData.newRawUri("Ricardo JSON",uri));
    i.setPackage("com.openai.chatgpt");try{startActivity(i);MarketTimeline.exported(this,"chatgpt",scope,prepared.ids,prepared.title);p.edit().putString("lastChatTitleV74",prepared.title).apply();}catch(ActivityNotFoundException e){i.setPackage(null);try{startActivity(Intent.createChooser(i,"Partager JSON (prompt copié)"));MarketTimeline.exported(this,"chooser",scope,prepared.ids,prepared.title);p.edit().putString("lastChatTitleV74",prepared.title).apply();}catch(ActivityNotFoundException ex){Toast.makeText(this,"Partage indisponible, utilisez Export JSON",Toast.LENGTH_LONG).show();}}
   });
  }catch(Exception e){h.post(()->Toast.makeText(this,"Partage impossible : "+e.getClass().getSimpleName(),Toast.LENGTH_LONG).show());}},"market-share").start();
 }
 void showCollected(){new AlertDialog.Builder(this).setTitle("Données collectées · V8.10").setMessage(MarketCollector.summary(this)+"\n\nCollecte automatique des recherches favorites. Les champs absents ne sont pas inventés.").setNeutralButton("Fermer",null).setNegativeButton("CSV",(d,k)->exportCollected(true)).setPositiveButton("JSON",(d,k)->exportCollected(false)).show();}
 void exportCollected(boolean csv){if(!readyMarket())return;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(csv?"text/csv":"application/json").putExtra(Intent.EXTRA_TITLE,csv?"Ricardo_Annonces_V8.10.csv":"Ricardo_Annonces_V8.10.json");try{startActivityForResult(i,csv?62:63);}catch(ActivityNotFoundException e){Toast.makeText(this,"Export indisponible",Toast.LENGTH_SHORT).show();}}
 void exportHistory(){if(!readyMarket())return;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"Ricardo_Historique_V8.10.jsonl");try{startActivityForResult(i,64);}catch(ActivityNotFoundException e){Toast.makeText(this,"Export indisponible",Toast.LENGTH_SHORT).show();}}
 void showMarketDiagnostic(){String info=MarketDiagnostic.summary(this);new AlertDialog.Builder(this).setTitle("Diagnostic marché · V8.10\n"+info).setItems(new String[]{"Copier le dernier relevé","Exporter tous les relevés JSONL",p.getInt("marketDiag",0)==1?"Désactiver relevés automatiques":"Activer relevés automatiques","Effacer les relevés","Mode d’emploi"},(d,i)->{if(i==0){String latest=MarketDiagnostic.latest(this);if(latest.isEmpty()){Toast.makeText(this,"Aucun relevé",Toast.LENGTH_SHORT).show();return;}((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Diagnostic marché",latest));Toast.makeText(this,"Dernier relevé copié",Toast.LENGTH_SHORT).show();}else if(i==1){Intent export=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"Ricardo_Diagnostic_V8.10.jsonl");try{startActivityForResult(export,61);}catch(ActivityNotFoundException e){Toast.makeText(this,"Export indisponible",Toast.LENGTH_SHORT).show();}}else if(i==2){p.edit().putInt("marketDiag",p.getInt("marketDiag",0)==1?0:1).apply();showMarketDiagnostic();}else if(i==4){new AlertDialog.Builder(this).setTitle("Mode d’emploi").setMessage("Dans Ricardo, ouvrez une liste de résultats ou une fiche produit publique, puis touchez Diag écran dans la languette orange. Ne capturez pas de messages, profil ou données privées. Les relevés automatiques optionnels se limitent au début et à la fin de chaque favori.").setPositiveButton("OK",null).show();}else new AlertDialog.Builder(this).setMessage("Effacer uniquement les relevés marché ? Les vidéos et le journal de session seront conservés.").setNegativeButton("Annuler",null).setPositiveButton("Effacer",(x,k)->{MarketDiagnostic.clear(this);showMarketDiagnostic();}).show();}).setPositiveButton("Fermer",null).show();}
 void showDiagnostic(){String v="?";try{v=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){}String report="Version installée : V"+v+"\n\n"+SessionReport.summary(this)+"\n\n"+p.getString("lastBatchError","Aucune erreur enregistrée")+"\n\nCollecteur :\n"+MarketCollector.diagnostic(this)+"\n\nHistorique local :\n"+MarketCollector.historyStats(this)+"\n\nJournal chronologique :\n"+RunJournal.read(this)+"\n\nÉléments Ricardo exposés :\n"+p.getString("navReport","Aucun relevé supplémentaire");ScrollView sc=new ScrollView(this);TextView content=label(report,13,fg);content.setTextIsSelectable(true);content.setPadding(dp(18),dp(12),dp(18),dp(12));sc.addView(content);new AlertDialog.Builder(this).setTitle("Diagnostic · V"+v).setView(sc).setNeutralButton("Copier",(d,k)->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Diagnostic AutoScroll",report));}).setPositiveButton("Fermer",null).show();} void choice(String title,String key,String[] values,int def){root.addView(label(title,16,fg));Spinner s=new Spinner(this);s.setBackground(shape(card,10));s.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,values));s.setSelection(p.getInt(key,def));root.addView(s,new LinearLayout.LayoutParams(-1,dp(48)));s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> a){}public void onItemSelected(AdapterView<?> a,View v,int i,long id){if(v instanceof TextView)((TextView)v).setTextColor(fg);p.edit().putInt(key,i).apply();}});}
 void settings(){new AlertDialog.Builder(this).setTitle("Paramètres").setItems(new String[]{"Thème système","Thème sombre","Thème clair","Accessibilité","Mode continu","Mode par étapes"},(d,i)->{if(i<3){p.edit().putInt("theme",i).apply();render();}else if(i==3)startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));else p.edit().putInt("mode",i==4?1:0).apply();}).show();}
 void updateStatus(){if(status!=null)status.setText(ScrollService.connected?"● Service actif":"○ Activer le service d’accessibilité");}
 protected void onResume(){super.onResume();updateStatus();if(p!=null&&!detailPage&&(tab==0||tab==3))render();else refreshReport();}
}