package app.lanpocket.remote;
import java.net.*;import java.util.*;
public class LinkV10{
 static void fail(LanApi a,List<String> ids,int code)throws Exception{try{a.workbenchRun(ids);throw new AssertionError("Expected "+code);}catch(LanApi.Fault e){if(e.code!=code)throw e;System.out.println("PASS server refused "+code+" "+ids);}}
 public static void main(String[] args)throws Exception{
  LanApi a=new LanApi(new LanApi.Config("192.168.1.5",8765,"TESTONLY-DUOLINKS-V10-2026"),u->(HttpURLConnection)new URL("http","127.0.0.1",18765,u.getFile()).openConnection(Proxy.NO_PROXY));
  Workbench.Catalogue c=new Workbench.Catalogue(a.workbench());if(c.actions.size()!=9||!c.editorEnabled||!c.sysEnabled||!c.launchEnabled)throw new AssertionError(a.workbench());System.out.println("PASS real PC catalogue and independent permission flags");
  Workbench.Tile group=Workbench.combination("Group",Arrays.asList("app1","app2"),c);a.workbenchRun(group.ids);System.out.println("PASS one authenticated launch request for two mock apps");
  fail(a,Arrays.asList("app1","app2"),429);Thread.sleep(1100);
  fail(a,Arrays.asList("app1","bad"),409);fail(a,Arrays.asList("app1","unknown"),404);
  a.workbenchRun(Collections.singletonList("sys.screenshot"));System.out.println("PASS fixed screenshot selection request; simulated Windows action only");Thread.sleep(350);
  a.workbenchRun(Collections.singletonList("sys.mute"));System.out.println("PASS fixed mute request; simulated only");Thread.sleep(350);
  a.workbenchRun(Collections.singletonList("editor"));System.out.println("PASS allowlisted editor action");
 }
}
