package app.lanpocket.remote;
import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import com.sun.net.httpserver.*;import org.json.*;
public class V33SolarProtocolTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[] args)throws Exception{
  ok(!new Solar(null).available&&!new Solar(new JSONObject()).enabled,"old PC defaults off");
  Solar s=new Solar(new JSONObject().put("solar",new JSONObject().put("enabled",true).put("configured",true).put("source","fallback").put("sunrise","07:00").put("sunset","18:30").put("lastSuccess","test-date")));
  ok(s.available&&s.enabled&&s.configured&&s.summary().contains("手动备用")&&s.summary().contains("07:00"),"fallback and actual source visible");
  JSONObject j=Solar.configure(true,-43.123,101.987);ok(j.length()==3&&j.getDouble("latitude")==-43.1&&j.getDouble("longitude")==102.0,"only quantized location goes to PC");ok(Solar.configure(false,null,null).length()==1,"disable no coordinates");
  for(double bad:new double[]{-91,91,Double.NaN,Double.POSITIVE_INFINITY})try{Solar.configure(true,bad,0d);throw new AssertionError();}catch(IllegalArgumentException ex){ok(true,"reject location outside valid range");}
  try{Solar.configure(false,0d,0d);throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"refuse location when disabled");}
  List<String> paths=new ArrayList<>();List<JSONObject>bodies=new ArrayList<>();List<String>auth=new ArrayList<>();HttpServer srv=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  srv.createContext("/v8/",e->{try{paths.add(e.getRequestURI().getPath());auth.add(e.getRequestHeaders().getFirst("Authorization"));bodies.add(new JSONObject(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)));int code=paths.size()==4?403:paths.size()==5?409:200;byte[]r="{\"ok\":true}".getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(code,r.length);e.getResponseBody().write(r);}finally{e.close();}});srv.start();
  try{LanApi api=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-pair-token-v33"),u->(HttpURLConnection)new URL("http","127.0.0.1",srv.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));api.solar(true,31.24,121.46);api.solarRefresh();api.warmthEnhanced(true);ok(paths.equals(Arrays.asList("/v8/solar","/v8/solar/refresh","/v8/warmth-enhanced")),"exact new endpoints");ok(bodies.get(0).getDouble("latitude")==31.2&&bodies.get(0).getDouble("longitude")==121.5&&bodies.get(1).length()==0&&bodies.get(2).getBoolean("enabled"),"exact authorized bodies");ok(auth.stream().allMatch("Bearer test-pair-token-v33"::equals),"all authenticated");
   try{api.solar(false,null,null);throw new AssertionError();}catch(LanApi.Fault e){ok(e.code==403,"remote authorization refusal");}
   try{api.warmthEnhanced(false);throw new AssertionError();}catch(LanApi.Fault e){ok(e.code==409,"unsupported/calibration refusal");}ok(paths.size()==5,"no implicit retry");
  }finally{srv.stop(0);}
  JSONObject wjson=new Warmth.Profile(true,"manual",80,20,90,"06:30","18:30",30).json().put("supported",true).put("remoteEnabled",true).put("effective",80).put("enhanced",true);
  Warmth w=new Warmth(new JSONObject().put("warmth",wjson));ok(Boolean.TRUE.equals(w.enhanced),"confirmed enhanced state");
  LightProtocol.Status l=new LightProtocol.Status(new JSONObject());
  ok(new JSONObject(LampAppearance.of(true,l,w,null,null,null).json()).getBoolean("enhanced"),"actual enhanced lamp state");ok(!new JSONObject(LampAppearance.of(false,l,w,null,null,null).json()).getBoolean("enhanced"),"disconnect no simulated enhanced status");
  System.out.println("TOTAL "+n+" PASS");
 }
}
