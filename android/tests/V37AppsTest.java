package app.lanpocket.remote;
import org.json.*;import java.util.*;import java.net.*;import java.nio.charset.StandardCharsets;import com.sun.net.httpserver.*;
public class V37AppsTest{
 static int n;static void ok(boolean v,String m){if(!v)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[] args)throws Exception{
  JSONObject j=new JSONObject().put("appCatalogSupported",true).put("appCatalogEnabled",true);ok(InstalledApps.allowed(j),"explicit catalogue authorization");ok(!InstalledApps.allowed(new JSONObject()),"legacy no app catalogue");ok(!InstalledApps.allowed(j.put("appCatalogEnabled","true")),"strict boolean authorization");
  JSONObject item=new JSONObject().put("id","opaque123").put("label","应用").put("added",true).put("available",true).put("actionId","launch1").put("icon","https://bad");
  JSONObject page=new JSONObject().put("ok",true).put("enabled",true).put("revision","rev1").put("items",new JSONArray().put(item).put(item)).put("nextOffset",30).put("total",35).put("loading",false);
  InstalledApps.Page p=new InstalledApps.Page(page,0);ok(p.items.size()==1&&p.next==30&&p.items.get(0).icon.isEmpty()&&p.items.get(0).actionId.equals("launch1"),"deduplicated IDs and no external icons");
  try{InstalledApps.selection("C:/windows/app.exe","rev1");throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"reject executable path");}
  try{InstalledApps.selection("id","../rev");throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"reject invalid revision");}
  try{new InstalledApps.Page(new JSONObject(page.toString()).put("nextOffset",0),0);throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"reject repeating offset");}
  JSONObject reply=new JSONObject().put("ok",true).put("action",new JSONObject().put("id","launch1").put("label","应用").put("kind","launch"));Workbench.Tile t=InstalledApps.tile(InstalledApps.action(reply));ok(t.ids.equals(Collections.singletonList("launch1"))&&t.spanW==1&&t.spanH==1,"valid tile stable opaque action");
  List<Workbench.Tile> tiles=Workbench.defaults();int before=tiles.size();ok(Workbench.add(tiles,t)&&!Workbench.add(tiles,t)&&tiles.get(before).identity().equals(t.identity()),"append once without reorder");
  List<String> hits=new ArrayList<>();HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.createContext("/v10/apps/catalog",e->{try{hits.add(e.getRequestURI().getRawQuery());if(!"Bearer test-only-app-catalog".equals(e.getRequestHeaders().getFirst("Authorization")))throw new AssertionError("auth");byte[] r=page.toString().getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,r.length);e.getResponseBody().write(r);}finally{e.close();}});
  server.createContext("/v10/apps/add",e->{try{JSONObject body=new JSONObject(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));if(body.length()!=2||!body.getString("id").equals("opaque123")||!body.getString("revision").equals("rev1"))throw new AssertionError("non-opaque request");hits.add(e.getRequestURI().getPath());byte[] r=reply.toString().getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,r.length);e.getResponseBody().write(r);}finally{e.close();}});server.start();
  try{LanApi api=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-only-app-catalog"),u->(HttpURLConnection)new URL("http","127.0.0.1",server.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));api.installedApps("应用 & editor",0);ok(hits.get(0).contains("%26")&&hits.get(0).contains("offset=0")&&hits.get(0).contains("limit=30"),"encoded query and bounded page");ok(api.addInstalledApp("opaque123","rev1").id.equals("launch1"),"explicit authenticated registration");ok(hits.size()==2&&hits.get(1).equals("/v10/apps/add"),"never executes app");}finally{server.stop(0);}
  System.out.println("TOTAL "+n+" PASS");
 }
}
