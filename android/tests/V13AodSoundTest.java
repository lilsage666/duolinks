package app.lanpocket.remote;
import java.util.*;
public class V13AodSoundTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[] a)throws Exception{
  List<Workbench.Tile> tiles=Workbench.defaults();ok(tiles.size()==12,"all default workbench controls retained");
  Workbench.Catalogue c=new Workbench.Catalogue(new org.json.JSONObject("{\"ok\":true,\"launchEnabled\":true,\"actions\":[{\"id\":\"a\",\"label\":\"A\",\"kind\":\"launch\"},{\"id\":\"b\",\"label\":\"B\",\"kind\":\"launch\"}]}"));
  Workbench.Tile group=Workbench.combination("Group",Arrays.asList("a","b"),c);ok(Workbench.add(tiles,group),"add custom combination for AOD full list");
  for(int i=0;i<20;i++)Workbench.add(tiles,new Workbench.Tile("action","自定义"+i,Collections.singletonList("custom"+i)));
  ok(tiles.size()==33&&Workbench.load(Workbench.save(tiles)).get(12).ids.equals(group.ids),"all custom tiles and order retained");
  for(int w:new int[]{240,320,390,420}){int max=AodPolicy.boardWidth(w),cols=AodPolicy.boardCols(max),size=AodPolicy.tileSize(max-8,cols);ok(size>=48&&size*cols+(cols-1)*8<=max-8,"safe tile width "+w+"dp");int rows=AodPolicy.rows(tiles.size(),cols);ok(rows*cols>=tiles.size()&&(rows-1)*cols<tiles.size(),"grid rows include entire list "+w+"dp");}
  ok(AodPolicy.rows(0,3)==0,"empty user layout stays empty");ok(AodPolicy.groupHeight(390)<390,"compact black viewport scrolls not crops");
  ok(SoundProfile.index("thock")==0&&SoundProfile.index("clack")==1&&SoundProfile.index("tactile")==2&&SoundProfile.index("clicky")==3&&SoundProfile.index("off")==4,"five persisted sound choices");
  ok(SoundProfile.normalize("invalid").equals("tactile"),"old invalid sound preference sensible fallback");
  ok(!SoundProfile.allows("off",true,false,true),"off is always silent");
  ok(!SoundProfile.allows("thock",false,false,true),"background silent");
  ok(!SoundProfile.allows("clack",true,true,true),"microphone active suppresses sounds");
  ok(!SoundProfile.allows("clicky",true,false,false),"system mute honored");
  ok(SoundProfile.allows("tactile",true,false,true),"explicit sound profile allowed only when audible");
  SoundProfile.Dial d=new SoundProfile.Dial();ok(!d.update(55,true,0),"no dial sound outside gesture");d.begin(50,100);ok(!d.update(54,true,120),"within five point step no detent");
  ok(d.update(55,true,120),"first crossed five point detent");ok(!d.update(60,true,175),"90ms throttle suppress fast crossing");ok(d.update(65,true,220),"later crossed detent");
  ok(!d.update(70,false,330),"programmatic change silent");ok(d.update(70,true,330),"later genuine drag crossing");
  d.end();ok(!d.update(75,true,500),"release or auto update silent");
  System.out.println("TOTAL "+n+" PASS");
 }
}
