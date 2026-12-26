package app.lanpocket.remote;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.*;
import com.sun.net.httpserver.*;
import org.json.*;
public class V5LightTest {
 static int tests=0;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);tests++;System.out.println("PASS "+m);}
 interface Run{void run()throws Exception;}
 static void invalid(Run r,String m)throws Exception{try{r.run();throw new AssertionError(m);}catch(IllegalArgumentException expected){ok(true,m);}}
 public static void main(String[] args)throws Exception{
  List<LightProtocol.Reading> sensors=Arrays.asList(new LightProtocol.Reading("light-a","A",200,"rear"),new LightProtocol.Reading("light-b","B",120,"front"));
  JSONObject body=LightProtocol.body(sensors,"");ok(body.getJSONArray("readings").length()==2,"dual real reading object");
  ok(body.getJSONArray("readings").getJSONObject(0).getString("id").equals("light-a")&&body.getJSONArray("readings").getJSONObject(0).getString("role").equals("rear"),"first entry is chosen primary, explicit role");
  invalid(()->LightProtocol.body(Arrays.asList(sensors.get(0),sensors.get(0)),""),"duplicate channel rejected");
  invalid(()->LightProtocol.body(Collections.emptyList(),""),"empty channels rejected");
  ok(LightProtocol.body(sensors,"light-a").getString("roomId").equals("light-a"),"explicit main/channel roomId serialized");
  invalid(()->LightProtocol.body(sensors,"unknown-room"),"roomId must refer to group");
  invalid(()->LightProtocol.body(Arrays.asList(sensors.get(0),sensors.get(1),new LightProtocol.Reading("c","C",0,"unknown"),new LightProtocol.Reading("d","D",0,"unknown"),new LightProtocol.Reading("e","E",0,"unknown")),""),"five channels rejected");
  invalid(()->new LightProtocol.Reading("a","A",Float.NaN,"unknown"),"nonfinite lux rejected");
  invalid(()->new LightProtocol.Reading("a","A",0,"guessed"),"unknown role string rejected");
  LightProtocol.Status no=new LightProtocol.Status(new JSONObject());ok(no.lux==null&&no.recommended==null&&no.actual==null&&!no.calibrating,"old status has no fabricated values");
  LightProtocol.Status st=new LightProtocol.Status(new JSONObject("{\"light\":{\"lux\":123.5,\"recommended\":52,\"actual\":48,\"sensorCount\":2,\"calibrating\":true}}"));
  ok(st.lux==123.5&&st.recommended==52&&st.actual==48&&st.sensorCount==2&&st.calibrating,"status parses PC calibration, actual and recommendation");
  LightProtocol.Status bad=new LightProtocol.Status(new JSONObject("{\"light\":{\"lux\":-1,\"recommended\":101,\"actual\":null,\"sensorCount\":9}}"));ok(bad.lux==null&&bad.recommended==null&&bad.actual==null&&bad.sensorCount==null,"invalid or null PC values omitted");
  AtomicInteger modern=new AtomicInteger(),legacy=new AtomicInteger(),mode=new AtomicInteger(200);AtomicReference<Float> lastLegacy=new AtomicReference<>();
  HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/",x->{try{String path=x.getRequestURI().getPath();int rc=200;
   JSONObject b=new JSONObject(new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
   if(!"Bearer test-token-123456".equals(x.getRequestHeaders().getFirst("Authorization")))rc=401;
   else if(path.equals("/v3/light")){modern.incrementAndGet();rc=mode.get();if(!b.toString().equals(body.toString()))rc=422;}
   else if(path.equals("/v1/lux")){legacy.incrementAndGet();lastLegacy.set((float)b.getDouble("lux"));}else rc=404;
   byte[] out=("{\"ok\":"+(rc==200)+"}").getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(rc,out.length);x.getResponseBody().write(out);
  }finally{x.close();}});server.start();
  try{LanApi api=new LanApi(new LanApi.Config("192.168.1.8",8765,"test-token-123456"),u->(HttpURLConnection)new URL("http","127.0.0.1",server.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));
    LightProtocol.Sender a=new LightProtocol.Sender(api);a.send(sensors,"");ok(modern.get()==1&&legacy.get()==0,"modern dual sync only, no double send");
    mode.set(403);try{a.send(sensors,"");throw new AssertionError();}catch(LanApi.Fault e){ok(e.code==403&&legacy.get()==0,"403 cannot fallback or bypass");}
    mode.set(404);a.send(sensors,"");ok(modern.get()==3&&legacy.get()==1&&lastLegacy.get()==200&&a.isLegacy(),"404 fallback only first chosen primary");
    a.send(sensors,"");ok(modern.get()==3&&legacy.get()==2,"cached legacy session avoids repeat probe");
  }finally{server.stop(0);}
  System.out.println("TOTAL "+tests+" PASS");
 }
}
