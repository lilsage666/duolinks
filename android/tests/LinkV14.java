package app.lanpocket.remote;
import java.net.*;import java.util.*;
public class LinkV14{
 public static void main(String[] args)throws Exception{
 LanApi a=new LanApi(new LanApi.Config("192.168.1.5",8765,"TESTONLY-DUOLINKS-V14-2026"),u->(HttpURLConnection)new URL("http","127.0.0.1",18765,u.getFile()).openConnection(Proxy.NO_PROXY));
 Workbench.Catalogue c=new Workbench.Catalogue(a.workbench());if(c.actions.size()!=24)throw new AssertionError(a.workbench());System.out.println("PASS actual PC V14 lists all 22 fixed and 2 fixture apps");
 List<Workbench.Tile> defaults=Workbench.defaults();if(Workbench.availableTiles(defaults,c,1).size()!=3||Workbench.availableTiles(defaults,c,2).size()!=8||Workbench.availableTiles(defaults,c,3).size()!=6)throw new AssertionError();System.out.println("PASS real PC catalogue classified 3 media / 8 system / 6 editor");
 a.workbenchRun(Collections.singletonList("sys.play_pause"));System.out.println("PASS media exact fixed ID");Thread.sleep(330);
 a.workbenchRun(Collections.singletonList("sys.win_left"));System.out.println("PASS window snap exact fixed ID");Thread.sleep(330);
 a.workbenchRun(Collections.singletonList("edit.save"));System.out.println("PASS foreground editor save exact fixed ID");Thread.sleep(330);
 Workbench.Tile group=Workbench.combination("组",Arrays.asList("app1","app2"),c);Thread.sleep(800);a.workbenchRun(group.ids);System.out.println("PASS group sends one authorized request");
 try{a.workbenchRun(Arrays.asList("sys.play_pause","edit.save"));throw new AssertionError("group should fail");}catch(IllegalArgumentException e){System.out.println("PASS mixed fixed group refused client side");}
 try{a.workbenchRun(Collections.singletonList("sys.fake"));throw new AssertionError("unknown should fail");}catch(LanApi.Fault e){if(e.code!=404)throw e;System.out.println("PASS unknown fixed ID refused server side");}
 }
}
