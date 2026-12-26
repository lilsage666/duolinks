package app.lanpocket.remote;
import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import com.sun.net.httpserver.*;import org.json.*;
public class V17LayoutKeyTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[] args)throws Exception{
  for(int w:new int[]{240,300,339,340,390,420,600,840}){int cols=LayoutPolicy.columns(w,1),tile=LayoutPolicy.tile(w,cols);ok(tile>=48&&cols*(tile+LayoutPolicy.GAP)+2*LayoutPolicy.OUTER<=w,"square grid fits "+w+"dp");}
  ok(LayoutPolicy.columns(390,1.5f)==2,"large font uses two columns");ok(LayoutPolicy.columns(339,1)==2&&LayoutPolicy.columns(340,1)==3,"narrow breakpoint exactly 340dp");
  ok(LayoutPolicy.lampHeight(420)==168&&LayoutPolicy.lampHeight(650)==204&&LayoutPolicy.lampHeight(844)==232,"adaptive 3D hero height");
  ok(LayoutPolicy.availableKey(true,true,false)&&!LayoutPolicy.availableKey(true,false,false)&&!LayoutPolicy.availableKey(false,true,false)&&!LayoutPolicy.availableKey(true,true,true),"editor key requires online, authorization, no in-flight action");
  ok(LayoutPolicy.blackClickDelay("up")==200&&LayoutPolicy.blackClickDelay("down")==200&&LayoutPolicy.blackClickDelay("sys.win")==350,"arrow short press gate aligns PC rate");
  List<Workbench.Tile> t=Workbench.defaults();List<String> keys=new ArrayList<>();for(Workbench.Tile x:t)if(x.type.equals("key"))keys.add(x.ids.get(0));ok(keys.equals(Arrays.asList("up","down","tab","escape","enter","ctrl_c")),"visible defaults preserve exact key IDs");
  List<String> calls=new ArrayList<>();HttpServer srv=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  srv.createContext("/v1/key",e->{try{calls.add(new JSONObject(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)).getString("key"));int code=calls.size()==3?409:calls.size()==4?403:200;byte[] r="{\"ok\":true}".getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(code,r.length);e.getResponseBody().write(r);}finally{e.close();}});srv.start();
  try{LanApi api=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-key-repeat17"),u->(HttpURLConnection)new URL("http","127.0.0.1",srv.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));api.key("up");api.key("down");ok(calls.equals(Arrays.asList("up","down")),"one short arrow click yields one exact request each");
   try{api.key("up");throw new AssertionError();}catch(LanApi.Fault e){ok(e.code==409,"target focus refusal clear");}
   try{api.key("down");throw new AssertionError();}catch(LanApi.Fault e){ok(e.code==403,"authorization refusal clear");}
   ok(calls.size()==4,"refused keys no retry or duplicate");
  }finally{srv.stop(0);}
  System.out.println("TOTAL "+n+" PASS");
 }
}
