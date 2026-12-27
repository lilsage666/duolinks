package app.lanpocket.remote;
import java.util.*;
public final class V091Layout {
 static void check(boolean x){if(!x)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
 List<Workbench.Tile> ts=Workbench.savedOrTemplate(null);TileGrid g=TileGrid.pack(ts,3);check(ts.size()==16&&g.rows==6);
 String[] ids={"up","voice","tab","down","escape","ctrl_c","enter","edit.app_voice","sys.screenshot_full","sys.win","sys.prev_track","sys.play_pause","sys.next_track","sys.mute","sys.volume_down","sys.volume_up"};int[] starts={0,1,2,3,5,6,7,9,10,11,12,13,14,15,16,17};
 for(int i=0;i<ids.length;i++){Workbench.Tile t=ts.get(i);check(ids[i].equals(t.ids.isEmpty()?"voice":t.ids.get(0)));TileGrid.Slot slot=g.slots.get(i);check(slot.row*3+slot.column==starts[i]);check(t.spanW==(i==6?2:1)&&t.spanH==(i==1?2:1));}
 check(!new Workbench.Catalogue(null).permitted(ts.get(8),false));
 List<Workbench.Tile> custom=new ArrayList<>();custom.add(ts.get(13).withSpan(2,2));String json=Workbench.save(custom);check(json.equals(Workbench.save(Workbench.savedOrTemplate(json))));check(Workbench.savedOrTemplate("[]").isEmpty());
 System.out.println("PASS: 16 tiles / 6 rows / 3 columns, voice 1x2 and Enter 2x1, original stop action, no grant implied, existing custom and empty layout untouched");
 }
}
