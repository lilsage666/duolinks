package app.lanpocket.remote;
import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import com.sun.net.httpserver.*;import org.json.*;
public class V8RangeGestureTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[] a)throws Exception{
  LightProtocol.Status old=new LightProtocol.Status(new JSONObject());
  ok(old.rangeMin==20&&old.rangeMax==100,"legacy range defaults 20–100");
  LightProtocol.Status wire=new LightProtocol.Status(new JSONObject("{\"light\":{\"rangeMin\":20,\"rangeMax\":100,\"actual\":100}}"));
  ok(wire.rangeMin==20&&wire.rangeMax==100&&wire.actual==100,"status 100 exact endpoint");
  LightProtocol.Status invalid=new LightProtocol.Status(new JSONObject("{\"light\":{\"rangeMin\":5,\"rangeMax\":100}}"));
  ok(invalid.rangeMin==20&&invalid.rangeMax==100,"legacy lower than user-requested 20 rejected as slider bound");
  LightProtocol.Status narrower=new LightProtocol.Status(new JSONObject("{\"light\":{\"rangeMin\":25,\"rangeMax\":90}}"));ok(narrower.rangeMin==25&&narrower.rangeMax==90,"honor valid dynamic PC limits");
  ok(LightProtocol.Profile.clamp(-30)==20&&LightProtocol.Profile.clamp(120)==100,"effective offsets clamp 20–100");
  ok(!LightProtocol.Profile.valid(-30,-30,-30,20,30),"collapsed effective range rejected");
  BrightnessGesture g=new BrightnessGesture();g.start(20);g.update(50);g.update(100);ok(g.finish(false)==100,"drag release sends exact 100 once");ok(g.finish(false)==null,"duplicate release ignored");
  g.start(100);g.update(20);ok(g.finish(false)==20,"drag minimum exact 20");
  g.start(60);g.update(80);ok(g.finish(true)==null,"parent scroll cancel does not send");
  g.start(60);g.update(90);g.update(60);ok(g.finish(false)==null,"unchanged final value no send");
  g.start(42);g.update(99);g.cancel();ok(g.finish(false)==null,"page cancellation does not send");
  List<Integer> values=new ArrayList<>();HttpServer srv=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  srv.createContext("/v4/brightness",x->{try{values.add(new JSONObject(new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)).getInt("percent"));byte[] r="{\"ok\":true}".getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(200,r.length);x.getResponseBody().write(r);}finally{x.close();}});srv.start();
  try{LanApi c=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-credential-008"),u->(HttpURLConnection)new URL("http","127.0.0.1",srv.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));c.brightness(20);c.brightness(100);try{c.brightness(19);throw new AssertionError();}catch(IllegalArgumentException e){ok(true,"manual 19 rejected client side");}ok(values.equals(Arrays.asList(20,100)),"network receives endpoints exactly, no invalid or duplicate request");}finally{srv.stop(0);}
  System.out.println("TOTAL "+n+" PASS");
 }
}
