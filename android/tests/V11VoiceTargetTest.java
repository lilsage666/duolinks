package app.lanpocket.remote;
import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import com.sun.net.httpserver.*;import org.json.*;
public class V11VoiceTargetTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 static void reject(Runnable r,String m){try{r.run();throw new AssertionError(m);}catch(IllegalArgumentException x){ok(true,m);}}
 public static void main(String[] args)throws Exception{
  ok(!VoiceTarget.follow(new JSONObject()),"legacy status has no follow mode");
  ok(VoiceTarget.follow(new JSONObject("{\"followForeground\":true}")),"V11 follow mode strict bool");
  reject(()->VoiceTarget.follow(new JSONObject().put("followForeground","true")),"malformed target mode cannot downgrade");
  ok(VoiceTarget.app(new JSONObject().put("foregroundApp","Editor\nname")).equals("Editor name"),"friendly foreground app strips control characters");
  String ticket="ABCDEFGHIJKLMNOPQRSTUVWX";
  VoiceTarget target=new VoiceTarget(new JSONObject().put("ticket",ticket).put("target","Editor"));
  ok(target.app.equals("Editor"),"valid opaque target ticket");
  reject(()->new VoiceTarget(new JSONObject().put("ticket","bad\nheader").put("target","Editor")),"reject malformed header ticket");
  reject(()->new VoiceTarget(new JSONObject().put("ticket",ticket).put("target","")),"reject unnamed target");
  List<String> paths=new ArrayList<>(),headers=new ArrayList<>();List<byte[]> bodies=new ArrayList<>();HttpServer s=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  s.createContext("/v1/status",e->{try{paths.add(e.getRequestURI().getPath());byte[] o="{\"ok\":true,\"remoteEnabled\":true,\"voiceReady\":true,\"followForeground\":true,\"foregroundApp\":\"Editor\"}".getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,o.length);e.getResponseBody().write(o);}finally{e.close();}});
  s.createContext("/v5/voice-target",e->{try{paths.add(e.getRequestURI().getPath());bodies.add(e.getRequestBody().readAllBytes());byte[] o=new JSONObject().put("ok",true).put("ticket",ticket).put("target","Editor").toString().getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,o.length);e.getResponseBody().write(o);}finally{e.close();}});
  s.createContext("/v2/voice",e->{try{paths.add(e.getRequestURI().getPath());headers.add(e.getRequestHeaders().getFirst("X-Voice-Target"));bodies.add(e.getRequestBody().readAllBytes());int code=headers.size()==2?409:200;byte[] o="{\"ok\":true,\"text\":\"草稿\",\"inserted\":false,\"reason\":\"目标已变化\"}".getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(code,o.length);e.getResponseBody().write(o);}finally{e.close();}});s.start();
  try{LanApi api=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-credential-011"),u->(HttpURLConnection)new URL("http","127.0.0.1",s.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));
   ok(VoiceTarget.follow(api.status()),"fresh V11 status fetched before recording");
   VoiceTarget lease=api.voiceTarget();ok(new String(bodies.get(0),StandardCharsets.UTF_8).equals("{}"),"target request contains no foreign path/window");
   byte[] wav=Wav.wrap(new byte[3200],3200);JSONObject reply=api.voice(wav,lease);
   ok(!reply.getBoolean("inserted")&&reply.getString("text").equals("草稿"),"focus change returns visible draft not inserted");
   ok(headers.size()==1&&ticket.equals(headers.get(0))&&Arrays.equals(wav,bodies.get(1)),"exact one opaque header and raw WAV");
   try{api.voice(wav,lease);throw new AssertionError();}catch(LanApi.Fault e){ok(e.code==409,"expired/reused ticket refusal surfaced");}
   ok(paths.equals(Arrays.asList("/v1/status","/v5/voice-target","/v2/voice","/v2/voice")),"no silent fallback or retry");
   api.voice(wav);ok(headers.size()==3&&headers.get(2)==null,"legacy voice explicitly no ticket");
  }finally{s.stop(0);}System.out.println("TOTAL "+n+" PASS");
 }
}
