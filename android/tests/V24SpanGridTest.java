package app.lanpocket.remote;
import java.util.*;import org.json.*;
public class V24SpanGridTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 static List<Workbench.Tile> mixed(){List<Workbench.Tile> a=Workbench.defaults();a.set(0,a.get(0).withSpan(2,2));a.set(2,a.get(2).withSpan(1,2));a.set(4,a.get(4).withSpan(2,1));return a;}
 static String signature(TileGrid g){StringBuilder b=new StringBuilder();for(TileGrid.Slot s:g.slots)b.append(s.column+"/"+s.row+"/"+s.width+"/"+s.height+";");return b.toString();}
 static boolean fits(TileGrid g,List<Workbench.Tile> tiles){if(g.slots.size()!=tiles.size())return false;Set<String> used=new HashSet<>();int anchor=-1;for(int i=0;i<tiles.size();i++){TileGrid.Slot s=g.slots.get(i);Workbench.Tile t=tiles.get(i);int pos=s.row*g.cols+s.column;if(pos<=anchor||s.column+s.width>g.cols||s.row+s.height>g.rows||s.width!=t.spanW||s.height!=t.spanH)return false;anchor=pos;for(int x=s.column;x<s.column+s.width;x++)for(int y=s.row;y<s.row+s.height;y++)if(!used.add(x+":"+y))return false;}return true;}
 public static void main(String[] args)throws Exception{
  List<Workbench.Tile> original=Workbench.defaults(),mixed=mixed();ok(original.stream().allMatch(t->t.spanW==1&&t.spanH==1),"default 1x1 remains unchanged");
  ok(mixed.get(0).identity().equals(original.get(0).identity()),"resizing does not change action/gesture identity");
  List<Workbench.Tile> round=Workbench.load(Workbench.save(mixed));ok(round.get(0).spanLabel().equals("2×2")&&round.get(2).spanLabel().equals("1×2")&&round.get(4).spanLabel().equals("2×1"),"all four spans persist in local list");
  ok(round.stream().map(Workbench.Tile::identity).toList().equals(original.stream().map(Workbench.Tile::identity).toList()),"old action order preserved");
  JSONArray old=new JSONArray(Workbench.save(original));for(int i=0;i<old.length();i++){old.getJSONObject(i).remove("spanW");old.getJSONObject(i).remove("spanH");}
  ok(Workbench.load(old.toString()).stream().allMatch(t->t.spanLabel().equals("1×1")),"legacy V23 tile preferences migrate to 1x1");
  old.getJSONObject(0).put("spanW",99).put("spanH",-1);ok(Workbench.load(old.toString()).get(0).spanLabel().equals("1×1"),"invalid dimensions safely reset without dropping tile");
  for(int cols:new int[]{1,2,3,4,5,8}){TileGrid g=TileGrid.pack(mixed,cols);ok(g.cols>=2&&fits(g,mixed),"mixed stable packing "+cols+" requested columns");ok(signature(g).equals(signature(TileGrid.pack(mixed,cols))),"deterministic layout "+cols);}
  for(int cols=2;cols<=5;cols++){List<Workbench.Tile> sixty=new ArrayList<>();Random random=new Random(24);for(int i=0;i<60;i++)sixty.add(new Workbench.Tile("action","软件"+i,Collections.singletonList("app_"+i),1+random.nextInt(2),1+random.nextInt(2)));TileGrid g=TileGrid.pack(sixty,cols);ok(fits(g,sixty),"maximum 60 mixed tiles collision-free "+cols);for(int from:new int[]{0,13,59})for(int to:new int[]{0,17,59}){TileDragPlan d=new TileDragPlan(60,from);d.hover(to);String before=Workbench.save(sixty);TileGrid preview=TileGrid.preview(sixty,d,cols);ok(before.equals(Workbench.save(sixty)),"preview non-mutating "+cols+"/"+from+"/"+to);List<Workbench.Tile> moved=new ArrayList<>(sixty);d.drop(moved,to);ok(fits(TileGrid.pack(moved,cols),moved)&&signature(preview).equals(signature(TileGrid.pack(moved,cols))),"drop matches collision-free preview "+cols+"/"+from+"/"+to);}}
  TileGrid empty=TileGrid.pack(Collections.emptyList(),2);ok(empty.rows==0&&empty.slots.isEmpty()&&empty.nearest(0,0,80,80,8)==-1,"empty board and nearest safe");
  TileGrid g=TileGrid.pack(mixed,3);TileGrid.Slot b=g.slots.get(0);ok(b.pixelsW(80,8)==168&&b.pixelsH(62,8)==132,"span exact width×height includes internal gap");
  ok(g.nearest(b.left(80,8)+2,b.top(62,8)+2,80,62,8)==0,"nearest hit real 2x2 region");
  mixed.remove(3);ok(fits(TileGrid.pack(mixed,3),mixed),"deletion reflows without duplicate");
  TileDragPlan d=new TileDragPlan(mixed.size(),0);String before=Workbench.save(mixed);d.hover(4);TileGrid.preview(mixed,d,3);d.cancel();ok(!d.drop(mixed,4)&&before.equals(Workbench.save(mixed)),"canceled drag never mutates");
  System.out.println("TOTAL "+n+" PASS");
 }
}
