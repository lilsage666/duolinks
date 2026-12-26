package app.lanpocket.remote;
import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import com.sun.net.httpserver.*;import org.json.*;
public class V10WorkbenchTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 static void reject(Runnable r,String m){try{r.run();throw new AssertionError(m);}catch(IllegalArgumentException e){ok(true,m);}}
 public static void main(String[] args)throws Exception{
  List<Workbench.Tile> t=Workbench.defaults();ok(t.size()==12,"default grid mic, six editor keys, five system operations");
  String json=Workbench.save(t);ok(Workbench.load(json).size()==12,"persist/restore complete default layout");
  ok(!Workbench.add(t,t.get(0)),"duplicate tile rejected");Workbench.Tile first=t.get(0);ok(Workbench.move(t,0,11)&&t.get(11)==first,"drag reorder moves and keeps identity");t.remove(0);ok(Workbench.load(Workbench.save(t)).size()==11,"deletion and order saved");
  ok(Workbench.load("[]").isEmpty(),"user can remove all tiles without resetting");ok(Workbench.load("not json").size()==12,"broken preferences recover defaults");
  reject(()->new Workbench.Tile("key","arbitrary",Collections.singletonList("shutdown")),"reject non editor key");
  reject(()->new Workbench.Tile("action","bad",Collections.singletonList("cmd /c dir")),"reject command string as ID");
  reject(()->Workbench.validateIds(Arrays.asList("a","a")),"reject duplicate group IDs");
  reject(()->Workbench.validateIds(Arrays.asList("a","sys.win")),"reject system in group");
  reject(()->Workbench.validateIds(Arrays.asList("1","2","3","4","5","6","7","8","9")),"reject more than eight actions");
  JSONObject wire=new JSONObject("{\"ok\":true,\"sysEnabled\":true,\"launchEnabled\":true,\"editorEnabled\":true,\"actions\":[{\"id\":\"app1\",\"label\":\"App 1\",\"kind\":\"launch\"},{\"id\":\"app2\",\"label\":\"App 2\",\"kind\":\"launch\"},{\"id\":\"editor\",\"label\":\"Enter\",\"kind\":\"key\"},{\"id\":\"sys.fake\",\"label\":\"Fake\",\"kind\":\"system\"}]}");
  Workbench.Catalogue c=new Workbench.Catalogue(wire);
  ok(c.actions.size()==3,"unknown system entry ignored");
  Workbench.Tile group=Workbench.combination("软件组",Arrays.asList("app1","app2"),c);
  ok(c.permitted(group,false),"allow PC authorized launch group without editor focus flag");
  ok(Workbench.add(t,group)&&Workbench.load(Workbench.save(t)).get(t.size()-1).ids.equals(group.ids),"group IDs persist exactly");
  reject(()->Workbench.combination("bad",Arrays.asList("app1","editor"),c),"non-launch preset cannot combine");
  reject(()->Workbench.combination("bad",Arrays.asList("app1","unknown"),c),"unknown preset cannot combine");
  Workbench.Tile system=new Workbench.Tile("action","Win",Collections.singletonList("sys.win"));
  Workbench.Tile editor=new Workbench.Tile("action","Enter",Collections.singletonList("editor"));
  ok(c.permitted(system,false)&&!c.permitted(editor,false)&&c.permitted(editor,true),"separate system and editor permissions");
  Workbench.Catalogue closed=new Workbench.Catalogue(new JSONObject("{\"ok\":true,\"sysEnabled\":false,\"launchEnabled\":false}"));
  ok(!closed.permitted(system,true)&&!closed.permitted(group,true),"disabled system and launch tiles blocked");
  ok(!new Workbench.Catalogue(null).permitted(system,true),"legacy server disables V5 actions");
  List<JSONObject> requests=new ArrayList<>();HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/v5/workbench",e->{try{byte[] r=wire.toString().getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,r.length);e.getResponseBody().write(r);}finally{e.close();}});
  server.createContext("/v5/workbench/run",e->{try{requests.add(new JSONObject(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)));int code=requests.size()==1?200:429;byte[] r="{\"ok\":true}".getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(code,r.length);e.getResponseBody().write(r);}finally{e.close();}});server.start();
  try{LanApi api=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-credential-010"),u->(HttpURLConnection)new URL("http","127.0.0.1",server.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));ok(api.workbench().optBoolean("sysEnabled"),"fetch V5 catalogue");api.workbenchRun(group.ids);ok(requests.get(0).getJSONArray("ids").length()==2,"single request for two launches");try{api.workbenchRun(system.ids);throw new AssertionError("expected 429");}catch(LanApi.Fault e){ok(e.code==429,"429 surfaced without retry");}ok(requests.size()==2,"no automatic execution retry");}finally{server.stop(0);}
  System.out.println("TOTAL "+n+" PASS");
 }
}
