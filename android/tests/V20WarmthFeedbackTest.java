package app.lanpocket.remote;
import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import com.sun.net.httpserver.*;import org.json.*;
public class V20WarmthFeedbackTest {
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 static Warmth.Profile profile(){return new Warmth.Profile(true,"schedule",30,0,70,"06:30","18:30",40);}
 static JSONObject status(boolean support,boolean remote,Integer effective)throws Exception{return new JSONObject().put("warmth",profile().json().put("supported",support).put("remoteEnabled",remote).put("effective",effective==null?JSONObject.NULL:effective));}
 public static void main(String[] args)throws Exception{
  ok(FeedbackLevel.sound(0)==0,"sound 0 silent");ok(Math.abs(FeedbackLevel.sound(100)-.92f)<.00001,"default audible gain");ok(Math.abs(FeedbackLevel.sound(50)-.46f)<.00001,"half strength gain");ok(FeedbackLevel.sound(-5)==0&&FeedbackLevel.sound(200)==FeedbackLevel.sound(100),"gain bounded");
  ok(FeedbackLevel.amplitude(0)==0&&FeedbackLevel.amplitude(100)==255,"vibration amplitude endpoints");ok(FeedbackLevel.amplitude(50)==180,"vibration midpoint");ok(FeedbackLevel.milliseconds(0)==0&&FeedbackLevel.milliseconds(1)>=8&&FeedbackLevel.milliseconds(100)==40,"fallback short bounded duration");
  ok(FeedbackLevel.haptic(true,50,true,false,true,false),"permitted explicit touch");
  ok(!FeedbackLevel.haptic(false,50,true,false,true,false),"disable prevents vibration");ok(!FeedbackLevel.haptic(true,0,true,false,true,false),"zero prevents vibration");ok(!FeedbackLevel.haptic(true,50,false,false,true,false),"background prevents vibration");ok(!FeedbackLevel.haptic(true,50,true,true,true,false),"recording prevents vibration");ok(!FeedbackLevel.haptic(true,50,true,false,false,false),"system disabled prevents vibration");ok(!FeedbackLevel.haptic(true,50,true,false,true,true),"silent prevents vibration");
  Warmth w=new Warmth(status(true,true,45));ok(w.available&&w.supported&&w.remote&&w.effective==45&&w.profile.mode.equals("schedule"),"valid actual PC warmth status");ok(w.allowed(true,false,false)&&!w.allowed(false,false,false)&&!w.allowed(true,true,false)&&!w.allowed(true,false,true),"online and calibration/inflight gates");
  ok(!new Warmth(new JSONObject()).available,"old PC gracefully absent");ok(!new Warmth(status(false,false,null)).allowed(true,false,false),"unsupported display");
  ok(!new Warmth(status(true,false,15)).allowed(true,false,false),"permission disabled");ok(new Warmth(status(true,true,null)).effective==null,"unknown actual not invented");
  JSONObject malformed=status(true,true,20);malformed.getJSONObject("warmth").put("enabled","true");ok(!new Warmth(malformed).available,"reject malformed status");
  ok(Warmth.time("00:00")&&Warmth.time("23:59")&&!Warmth.time("24:00")&&!Warmth.time("06:60")&&!Warmth.time("6:30"),"HH:mm strict");
  Warmth.Profile manual=w.profile.manual(100);ok(manual.mode.equals("manual")&&manual.enabled&&manual.strength==100&&manual.night==70&&manual.sunset.equals("18:30"),"manual slider preserves schedule settings");
  ok(manual.json().length()==8,"complete warmth profile required");
  for(int bad:new int[]{-1,101})try{new Warmth.Profile(true,"manual",bad,0,70,"06:30","18:30",40);throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"reject strength "+bad);}
  try{new Warmth.Profile(true,"schedule",30,0,70,"06:30","06:30",40);throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"reject identical sun times");}
  try{new Warmth.Profile(true,"schedule",30,0,70,"06:30","18:30",121);throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"reject transition >120");}
  List<JSONObject> bodies=new ArrayList<>();HttpServer srv=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  srv.createContext("/v7/warmth",e->{try{assert "Bearer test-pair-token-v20".equals(e.getRequestHeaders().getFirst("Authorization"));bodies.add(new JSONObject(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)));int code=bodies.size()==2?403:bodies.size()==3?409:200;byte[] r="{\"ok\":true}".getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(code,r.length);e.getResponseBody().write(r);}finally{e.close();}});srv.start();
  try{LanApi api=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-pair-token-v20"),u->(HttpURLConnection)new URL("http","127.0.0.1",srv.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));api.warmth(manual);ok(bodies.size()==1&&bodies.get(0).getInt("strength")==100&&bodies.get(0).getString("mode").equals("manual"),"explicit manual request exact fields");
   try{api.warmth(w.profile);throw new AssertionError();}catch(LanApi.Fault e){ok(e.code==403,"authorization rejection");}
   try{api.warmth(w.profile);throw new AssertionError();}catch(LanApi.Fault e){ok(e.code==409,"unsupported/calibration rejection");}
   ok(bodies.size()==3,"no hidden retries");}
  finally{srv.stop(0);}
  System.out.println("TOTAL "+n+" PASS");
 }
}
