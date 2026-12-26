package app.lanpocket.remote;
import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import com.sun.net.httpserver.*;import org.json.*;
public class V33p2BrightnessTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[]args)throws Exception{
  LiveBrightness q=new LiveBrightness();long gen=q.start();q.offer(61);ok(q.take(0)==61,"first changed target immediate");q.offer(63);q.offer(74);ok(q.take(50)==null,"single request in flight");q.ack(gen,61);ok(q.take(124)==null,"125ms minimum");ok(q.take(125)==74,"coalesces intermediate target");q.offer(88);q.offer(100);q.offer(100);q.ack(gen,74);ok(q.take(250)==100,"latest final target");q.ack(gen,100);q.offer(100);ok(!q.busy(),"release duplicate eliminated");
  gen=q.start();q.offer(40);q.take(500);q.offer(55);q.offer(80);q.ack(gen,40);ok(q.take(900)==80,"slow network sends only latest after ack");q.reject(gen,80,false,950);ok(!q.busy()&&q.blocked(),"timeout/error stops; no hidden replay");
  gen=q.start();q.offer(60);q.take(1000);q.offer(65);q.offer(70);q.reject(gen,60,true,1010);ok(q.take(1334)==null&&q.take(1335)==70,"explicit rate-limit retries newest only with backoff");q.reject(gen,70,true,1350);ok(!q.busy()&&q.blocked(),"second rejection stops");
  gen=q.start();q.offer(55);q.take(1500);q.offer(99);q.cancel();q.reject(gen,55,false,1600);ok(!q.busy()&&q.take(2000)==null,"cancel discards old pending and no replay");long next=q.start();ok(!q.ack(gen,55)&&next!=gen,"old generation ack rejected");
  LightProtocol.Status orig=new LightProtocol.Status(new JSONObject().put("light",new JSONObject().put("actual",45).put("autoEnabled",true).put("manualOverride",false).put("recommended",55).put("calibrating",false)));
  LightProtocol.Status ack=orig.acknowledge(new JSONObject().put("target",100).put("actual",77).put("manualOverride",true));ok(ack.actual==77&&!ack.isAuto()&&ack.recommended==55,"use only actual readback, manual overrides explicit");ok(orig.acknowledge(new JSONObject().put("target",99)).actual==45,"legacy target never invented actual");ok(orig.acknowledge(new JSONObject().put("actual",JSONObject.NULL)).actual==null,"confirmed unavailable readback unknown");
  LightProtocol.Status recovering=new LightProtocol.Status(new JSONObject().put("light",new JSONObject().put("recovering",true)));ok(recovering.recovering&&!recovering.calibrating,"recovery is not calibration");
  final String[] reason={""};final int[] code={409};HttpServer srv=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);srv.createContext("/v4/brightness",e->{try{String s=code[0]==200?"{\"ok\":true,\"target\":100,\"actual\":93,\"manualOverride\":true}":"{\"errorCode\":\""+reason[0]+"\"}";byte[] b=s.getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(code[0],b.length);e.getResponseBody().write(b);}finally{e.close();}});srv.start();
  try{LanApi api=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-pair-token-332"),u->(HttpURLConnection)new URL("http","127.0.0.1",srv.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));
   for(String r:new String[]{"","hardware","recovering","unsupported","display_changed","persistence","calibrating"}){reason[0]=r;try{api.brightness(60);throw new AssertionError();}catch(LanApi.Fault f){ok(f.code==409&&f.getMessage().contains("校准")==r.equals("calibrating"),"precise 409 "+r);}}
   code[0]=503;try{api.brightness(60);throw new AssertionError();}catch(LanApi.Fault f){ok(!f.getMessage().contains("语音")&&!f.getMessage().contains("校准"),"503 brightness-specific");}
   code[0]=200;JSONObject result=api.brightness(100);ok(result.getInt("actual")==93&&result.getInt("target")==100,"actual != target returned separately");
  }finally{srv.stop(0);}
  System.out.println("TOTAL "+n+" PASS");
 }
}
