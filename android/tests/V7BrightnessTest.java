package app.lanpocket.remote;
import java.io.*;import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import com.sun.net.httpserver.*;import org.json.*;
public class V7BrightnessTest{
 static int n=0;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 interface Run{void run()throws Exception;}
 static void invalid(Run r,String m)throws Exception{try{r.run();throw new AssertionError(m);}catch(IllegalArgumentException e){ok(true,m);}}
 public static void main(String[] args)throws Exception{
  LightProtocol.Status old=new LightProtocol.Status(new JSONObject("{\"light\":{\"lux\":50,\"actual\":40}}"));
  ok(old.manualEnabled==null&&old.manualSupported==null&&old.manualOverride==null&&old.autoEnabled==null&&old.profile==null,"legacy V5 no manual capability, disabled gracefully");
  JSONObject data=new JSONObject("{\"light\":{\"lux\":40,\"recommended\":55,\"actual\":58,\"manualEnabled\":true,\"manualSupported\":true,\"manualOverride\":false,\"autoEnabled\":true,\"profile\":{\"trim\":2,\"minOffset\":-3,\"maxOffset\":5,\"baseMin\":20,\"baseMax\":80}}}");
  LightProtocol.Status good=new LightProtocol.Status(data);ok(good.manualEnabled&&good.manualSupported&& !good.manualOverride&&good.autoEnabled&&good.profile.trim==2&&good.profile.minOffset==-3&&good.profile.maxOffset==5&&good.profile.baseMin==20&&good.profile.baseMax==80,"V7 status parses explicit auth/override/auto/profile");
  ok(!LightProtocol.Profile.valid(0,30,-30,25,50),"reject crossed offsets");
  ok(!LightProtocol.Profile.valid(-30,-30,-30,10,20),"reject same effective clamped lower/upper");
  ok(!LightProtocol.Profile.valid(31,0,0,5,100),"reject trim beyond 30");
  ok(LightProtocol.Profile.valid(3,-5,10,20,70),"valid independently offset limits");
  LightProtocol.Profile edits=new LightProtocol.Profile(3,-5,10,20,70);
  ok(edits.edits().length()==3&&edits.edits().getInt("trim")==3&&!edits.edits().has("baseMin"),"only three user edits transmitted, never overwrite calibration anchors");
  List<String> paths=new ArrayList<>(),bodies=new ArrayList<>();int[] fail={200};
  HttpServer srv=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  srv.createContext("/",x->{try{
   int code=fail[0];if(!"Bearer test-credential-007".equals(x.getRequestHeaders().getFirst("Authorization")))code=401;
   paths.add(x.getRequestURI().getPath());bodies.add(new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
   byte[] b=(code==200?"{\"ok\":true}":"{\"ok\":false}").getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(code,b.length);x.getResponseBody().write(b);
  }finally{x.close();}});srv.start();
  try{
   LanApi api=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-credential-007"),u->(HttpURLConnection)new URL("http","127.0.0.1",srv.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));
   api.brightness(62);api.resumeBrightness();api.brightnessProfile(edits);
   ok(paths.equals(Arrays.asList("/v4/brightness","/v4/brightness/resume","/v4/brightness/profile")),"three explicit endpoint calls");
   ok(new JSONObject(bodies.get(0)).getInt("percent")==62&&new JSONObject(bodies.get(1)).length()==0&&new JSONObject(bodies.get(2)).getInt("maxOffset")==10,"typed payloads match protocol");
   invalid(()->api.brightness(101),"manual upper range rejected before network");
   for(int code:new int[]{403,409,400,404}){fail[0]=code;try{api.brightness(45);throw new AssertionError("expected "+code);}catch(LanApi.Fault e){ok(e.code==code,"server error surfaced "+code);}}
   ok(paths.size()==7,"one HTTP request per explicit action, no fallback/retry for brightness");
  }finally{srv.stop(0);}
  System.out.println("TOTAL "+n+" PASS");
 }
}
