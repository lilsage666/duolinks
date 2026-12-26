package app.lanpocket.remote;
import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import com.sun.net.httpserver.*;import org.json.*;
public class V16CaptureTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 static void reject(Runnable r,String m){try{r.run();throw new AssertionError(m);}catch(IllegalArgumentException e){ok(true,m);}}
 public static void main(String[] args)throws Exception{
  JSONObject dir=new JSONObject().put("ok",true).put("sysEnabled",true).put("actions",new JSONArray().put(new JSONObject().put("id","sys.screenshot_window").put("label","软件截图").put("kind","system")).put(new JSONObject().put("id","sys.screenshot_full").put("label","全屏截图").put("kind","system")));
  Workbench.Catalogue pc=new Workbench.Catalogue(dir),old=new Workbench.Catalogue(new JSONObject().put("ok",true).put("sysEnabled",true));
  List<Workbench.Tile> list=Workbench.defaults();int i=-1;for(int x=0;x<list.size();x++)if(list.get(x).ids.contains("sys.screenshot"))i=x;
  ok(!Workbench.migrateCapture(list,old)&&list.size()==12,"legacy PC layout not altered");
  ok(Workbench.migrateCapture(list,pc)&&list.size()==13&&list.get(i).ids.contains("sys.screenshot_window")&&list.get(i+1).ids.contains("sys.screenshot_full"),"existing selection slot replaced and next full added preserving relative order");
  ok(!Workbench.migrateCapture(list,pc),"migration not repeated");
  List<Workbench.Tile> removed=Workbench.defaults();removed.remove(i);ok(!Workbench.migrateCapture(removed,pc)&&removed.size()==11,"user deleted screenshot not force restored");
  Workbench.Tile win=list.get(i),full=list.get(i+1);ok(pc.permitted(win,false)&&pc.permitted(full,false)&&!old.permitted(win,true),"new screenshot requires live advertised directory and system permission");
  ok(!Workbench.motionAllowed(win)&&!Workbench.motionAllowed(full)&&!Workbench.motionAllowed(new Workbench.Tile("action","选区",Collections.singletonList("sys.screenshot"))),"all screenshots excluded from every gesture");
  reject(()->Workbench.validateIds(Arrays.asList("app1","sys.screenshot_full")),"capture cannot group");
  List<JSONObject> requests=new ArrayList<>();HttpServer srv=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  srv.createContext("/v5/workbench/run",e->{try{requests.add(new JSONObject(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)));byte[] r="{\"ok\":true,\"fileName\":\"test.png\"}".getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,r.length);e.getResponseBody().write(r);}finally{e.close();}});srv.start();
  try{LanApi api=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-capture-016"),u->(HttpURLConnection)new URL("http","127.0.0.1",srv.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));
   try{api.workbenchRun(win.ids,"gesture");throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"transport blocks gesture screenshot");}
   try{api.workbenchRun(full.ids);throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"transport requires explicit tap");}
   try{api.workbenchRun(Arrays.asList("app1","sys.screenshot_full"),"tap");throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"transport blocks grouped screenshot");}
   ok(requests.isEmpty(),"rejected capture attempts send no HTTP");
   JSONObject result=api.workbenchRun(win.ids,"tap");ok(result.optString("fileName").equals("test.png"),"success local file name, no image fetch");
   api.workbenchRun(full.ids,"tap");ok(requests.size()==2&&requests.get(0).getString("trigger").equals("tap")&&requests.get(1).getJSONArray("ids").length()==1,"each screenshot exactly one explicit tap request");
   api.workbenchRun(Collections.singletonList("sys.win"));ok(!requests.get(2).has("trigger"),"legacy non-screenshot compatibility kept");
  }finally{srv.stop(0);}
  System.out.println("TOTAL "+n+" PASS");
 }
}
