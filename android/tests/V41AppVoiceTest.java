package app.lanpocket.remote;
import org.json.*;import java.util.*;import java.net.*;import java.io.*;import java.nio.charset.StandardCharsets;import com.sun.net.httpserver.*;
public class V41AppVoiceTest {
 static int n;static void ok(boolean yes,String m){if(!yes)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[] args)throws Exception{
  String id="edit.app_voice";Workbench.Tile v=new Workbench.Tile("action","应用语音",Collections.singletonList(id));ok(Workbench.fixedEditor(id)&&Workbench.appVoice(id)&&!Workbench.motionAllowed(v),"fixed separate direct-only voice tile");
  List<Workbench.Tile> tiles=Workbench.defaults();int before=tiles.size();Workbench.Catalogue c=new Workbench.Catalogue(new JSONObject().put("ok",true).put("editorEnabled",true).put("actions",new JSONArray().put(new JSONObject().put("id",id).put("label","应用语音").put("kind","key"))));
  ok(Workbench.addAppVoice(tiles,c)&&!Workbench.addAppVoice(tiles,c)&&tiles.size()==before+1&&tiles.get(before).identity().equals(v.identity()),"once append preserves layout");ok(!Workbench.addAppVoice(tiles,new Workbench.Catalogue(null)),"older PC no invented action");ok(c.permitted(v,true)&&!c.permitted(v,false),"PC remote authorizes, not mobile");
  List<JSONObject> seen=new ArrayList<>();HttpServer srv=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  srv.createContext("/v5/workbench/run",e->{try{seen.add(new JSONObject(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)));byte[] r="{\"ok\":true}".getBytes();e.sendResponseHeaders(200,r.length);e.getResponseBody().write(r);}finally{e.close();}});srv.start();
  try{LanApi api=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-only-app-voice"),u->(HttpURLConnection)new URL("http","127.0.0.1",srv.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));
   for(String trigger:new String[]{null,"gesture"})try{api.workbenchRun(v.ids,trigger);throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"reject implicit and gesture");}
   try{api.workbenchRun(Arrays.asList(id,"other"),"tap");throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"reject combination");}
   api.workbenchRun(v.ids,"tap");ok(seen.size()==1&&seen.get(0).length()==2&&seen.get(0).getString("trigger").equals("tap")&&seen.get(0).getJSONArray("ids").getString(0).equals(id),"explicit click only sends ID, no recording data or command");
  }finally{srv.stop(0);}
  System.out.println("TOTAL "+n+" PASS");
 }
}
