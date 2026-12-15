package ch.local.autoscroll;

import java.util.*;
import java.text.Normalizer;

/** Resolve a saved search from the header above its Show results button.
 * Counts and product names are not stable search identifiers. */
final class SearchHeader {
 static final class Label {
  final String text; final int top,bottom; final boolean direct;
  Label(String text,int top,int bottom,boolean direct){this.text=text;this.top=top;this.bottom=bottom;this.direct=direct;}
  int y(){return top+(bottom-top)/2;}
 }
 static String norm(String text){
  return Normalizer.normalize(text,Normalizer.Form.NFKC).replaceAll("[\\p{Cf}\\p{Cc}]"," ").replaceAll("[\\p{Z}\\s]+"," ").trim();
 }
 static boolean result(String s){return norm(s).matches("(?iu)^Show (?:[\\p{Nd} .,’']+ )?results?(?:[ ,;]+(?:button|double tap to activate|enabled))*[.!]?$");}
 static boolean filter(String s){return norm(s).matches("(?iu)^\\d+\\s+filters?(?:\\s*[,;].*)?$");}
 static boolean email(String s){return norm(s).matches("(?iu)^e[- ]?mail alerts?(?:\\s*[,;].*|\\s+(?:on|off|switch|enabled|disabled|checked|not checked))*$");}
 static boolean oldTitle(String s){return norm(s).matches("(?iu)^(?:Category|Brand)\\s*:.*");}
 static boolean title(String s){
  String n=norm(s);
  return !n.isEmpty()&&n.length()<=250&&!result(n)&&!filter(n)&&!email(n)&&!n.matches("(?iu)^(?:Delete(?: search)?|Remove(?: search)?|Searches|Articles|Sellers|My favourites|Favorites|Search|Settings|More|Button|Switch|On|Off|Enabled|Disabled)$")&&!n.matches("^[\\d\\s.,'’]+$");
 }
 static String find(List<Label> labels,int top,int bottom){
  // Reject anything preceding a different results button. Never use result counts as identity.
  int floor=Integer.MIN_VALUE;
  for(Label l:labels)if(result(l.text)&&l.bottom<=top&&l.bottom>floor)floor=l.bottom;
  int emailTop=Integer.MIN_VALUE;
  for(Label l:labels)if(email(l.text)&&l.y()<top&&l.y()>=floor&&l.top>emailTop)emailTop=l.top;
  if(emailTop!=Integer.MIN_VALUE){
   int filterBottom=Integer.MIN_VALUE;
   for(Label l:labels)if(filter(l.text)&&l.y()<=emailTop&&l.y()>=floor&&l.bottom>filterBottom)filterBottom=l.bottom;
   if(filterBottom!=Integer.MIN_VALUE){
    // Prefer actual displayed text over accessibility descriptions of controls.
    LinkedHashSet<String> direct=new LinkedHashSet<>(), descriptions=new LinkedHashSet<>();
    for(Label l:labels)if(l.y()>=filterBottom&&l.y()<=emailTop&&title(l.text)){
     (l.direct?direct:descriptions).add(norm(l.text));
    }
    if(direct.size()==1)return direct.iterator().next();
    if(direct.isEmpty()&&descriptions.size()==1)return descriptions.iterator().next();
    if(direct.size()>1)return ""; // ambiguous rather than guessing
   }
  }
  // Compatibility with existing category/brand searches, even if markers are clipped.
  LinkedHashSet<String> legacy=new LinkedHashSet<>();
  for(Label l:labels)if(l.y()<top&&l.y()>=floor&&oldTitle(l.text))legacy.add(norm(l.text));
  return legacy.size()==1?legacy.iterator().next():"";
 }
}
