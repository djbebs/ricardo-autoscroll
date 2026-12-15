package ch.local.autoscroll;
import java.util.*;
public final class SearchHeaderTest {
 static SearchHeader.Label l(String s,int y){return new SearchHeader.Label(s,y,y+12,true);}
 static void eq(String want,String got){if(!want.equals(got))throw new AssertionError("Expected "+want+" got "+got);}
 public static void main(String[] args){
  for(String name:new String[]{"Werkstattauflösung","Haushaltsauflösung","konvolut","nachlass","Category: Bikes","Brand:Makita, from CHF 10"}){
   List<SearchHeader.Label> labels=Arrays.asList(l("0 Filters",10),l(name,30),l("Email alerts",60),l("Vintage tools",100),l("CHF 25",120),l("Show 320 results",180));
   eq(name,SearchHeader.find(labels,180,192));
  }
  List<SearchHeader.Label> two=Arrays.asList(l("0 Filters",10),l("nachlass",30),l("Email alerts",60),l("Show 300 results",180),l("2 Filters",200),l("konvolut",230),l("Email alerts",260),l("Show 300 results",400));
  eq("nachlass",SearchHeader.find(two,180,192));
  eq("konvolut",SearchHeader.find(two,400,412));
  eq("",SearchHeader.find(Arrays.asList(l("Vintage tools",90),l("Show 300 results",180)),180,192));
  eq("",SearchHeader.find(Arrays.asList(l("0 Filters",10),l("Title A",30),l("Title B",44),l("Email alerts",60),l("Show 300 results",180)),180,192));
  eq("Category: Bikes",SearchHeader.find(Arrays.asList(l("Category: Bikes",30),l("Show 100 results",180)),180,192));
  System.out.println("PASS: arbitrary search titles, legacy categories, equal result counts, ambiguous and missing headers");
 }
}
