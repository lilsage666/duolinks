package app.lanpocket.remote;
import java.util.*;
public class V13TileDragTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[] args){
  List<Workbench.Tile> list=Workbench.defaults();String original=Workbench.save(list);
  TileDragPlan drag=new TileDragPlan(list.size(),0);ok(drag.hover(7),"one held tile can hover across multiple rows");
  ok(drag.previewSlot(1)==0&&drag.previewSlot(7)==6&&drag.previewSlot(8)==8,"neighbour slots make room forward");
  ok(Workbench.save(list).equals(original),"hover never mutates persisted order");
  ok(drag.drop(list,7)&&list.get(7).type.equals("voice"),"drop commits one cross-row move");
  ok(!drag.drop(list,2)&&list.get(7).type.equals("voice"),"duplicate drop cannot move twice");
  TileDragPlan reverse=new TileDragPlan(list.size(),7);reverse.hover(1);ok(reverse.previewSlot(1)==2&&reverse.previewSlot(6)==7&&reverse.previewSlot(0)==0,"reverse reflow of neighbouring slots");
  String before=Workbench.save(list);reverse.cancel();ok(!reverse.drop(list,1)&&Workbench.save(list).equals(before),"cancel never reorders or persists");
  TileDragPlan invalid=new TileDragPlan(list.size(),0);ok(!invalid.hover(-1)&&!invalid.drop(list,999)&&Workbench.save(list).equals(before),"outside drop no change");
  Workbench.Tile group=new Workbench.Tile("action","软件组合",Arrays.asList("app1","app2"));Workbench.add(list,group);TileDragPlan custom=new TileDragPlan(list.size(),list.size()-1);custom.hover(0);ok(custom.drop(list,0)&&Workbench.load(Workbench.save(list)).get(0).ids.equals(group.ids),"custom group moves with IDs and persistence");
  ok(TileDragPlan.edgeDirection(10,400,58)==-1&&TileDragPlan.edgeDirection(390,400,58)==1&&TileDragPlan.edgeDirection(200,400,58)==0,"edge scrolling direction top/bottom/center");
  System.out.println("TOTAL "+n+" PASS");
 }
}
