package app.lanpocket.remote;
import java.util.*;import org.json.*;
public class V14CatalogueTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 static void reject(Runnable r,String m){try{r.run();throw new AssertionError(m);}catch(IllegalArgumentException e){ok(true,m);}}
 public static void main(String[] args){
  List<Workbench.Tile> tiles=Workbench.defaults();ok(tiles.size()==12,"V13 default layout remains unchanged");
  Workbench.Catalogue legacy=new Workbench.Catalogue(new JSONObject().put("ok",true).put("sysEnabled",true).put("editorEnabled",true));
  ok(Workbench.availableTiles(tiles,legacy,3).isEmpty(),"legacy catalogue never invents editor extension");
  Workbench.Tile play=new Workbench.Tile("action","播放",Collections.singletonList("sys.play_pause"));
  ok(!legacy.permitted(play,true),"unlisted V14 system tile disabled on legacy PC even with sys authorization");
  JSONArray dir=new JSONArray();for(String id:Workbench.EXTRA_SYS)dir.put(new JSONObject().put("id",id).put("label",id).put("kind","system"));
  for(String id:Workbench.EXTRA_EDIT)if(!Workbench.appVoice(id))dir.put(new JSONObject().put("id",id).put("label",id).put("kind","key"));
  dir.put(new JSONObject().put("id","app1").put("label","App").put("kind","launch"));
  dir.put(new JSONObject().put("id","sys.fake").put("label","unknown").put("kind","system"));
  dir.put(new JSONObject().put("id","edit.save").put("label","invalid").put("kind","launch"));
  dir.put(new JSONObject().put("id","edit.arbitrary").put("label","invalid").put("kind","key"));
  JSONObject j=new JSONObject().put("ok",true).put("sysEnabled",true).put("launchEnabled",true).put("editorEnabled",true).put("actions",dir);
  Workbench.Catalogue v14=new Workbench.Catalogue(j);
  ok(v14.actions.size()==20,"strict ID bindings accept 19 fixed extensions plus one user app");
  ok(Workbench.availableTiles(tiles,v14,1).size()==3,"media grouping three new media controls");
  ok(Workbench.availableTiles(tiles,v14,2).size()==10,"10 new window and system controls");
  ok(Workbench.availableTiles(tiles,v14,3).size()==6,"6 editor tools");
  ok(Workbench.availableTiles(tiles,v14,4).size()==1,"user launch remains separate");
  ok(v14.permitted(play,false),"authorized media global action not tied to front editor");
  Workbench.Tile save=new Workbench.Tile("action","保存",Collections.singletonList("edit.save"));
  ok(v14.permitted(save,true)&&!v14.permitted(save,false),"editor fixed action requires live remote permission");
  Workbench.Catalogue denySys=new Workbench.Catalogue(new JSONObject(j.toString()).put("sysEnabled",false));ok(!denySys.permitted(play,true)&&denySys.permitted(save,true),"independent system vs editor permissions");
  Workbench.Catalogue denyEdit=new Workbench.Catalogue(new JSONObject(j.toString()).put("editorEnabled",false));ok(!denyEdit.permitted(save,true)&&denyEdit.permitted(play,true),"editor flag independent");
  reject(()->Workbench.validateIds(Arrays.asList("sys.play_pause","app1")),"cannot group fixed system controls");
  reject(()->Workbench.validateIds(Arrays.asList("edit.save","app1")),"cannot group fixed editor controls");
  reject(()->Workbench.combination("bad",Arrays.asList("app1","edit.save"),v14),"editor never grouped as launch");
  ok(Workbench.add(tiles,save)&&Workbench.add(tiles,play)&&Workbench.load(Workbench.save(tiles)).size()==14,"new tiles persist alongside original layout");
  TileDragPlan p=new TileDragPlan(tiles.size(),13);p.hover(0);ok(p.drop(tiles,0)&&tiles.get(0).ids.contains("sys.play_pause"),"new system tile supports exact drag/persistence model");
  ok(Workbench.availableTiles(tiles,v14,1).size()==2,"already added action absent from selection");
  System.out.println("TOTAL "+n+" PASS");
 }
}
