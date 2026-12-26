package app.lanpocket.remote;
import java.net.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.*;
import com.sun.net.httpserver.*;
import org.json.*;
public class V2ProtocolTest {
 static int n=0; static void ok(boolean p,String msg){if(!p)throw new AssertionError(msg);n++;System.out.println("PASS "+msg);}
 public static void main(String[] args)throws Exception{
  byte[] sample=new byte[3200];sample[0]=42;byte[] wav=Wav.wrap(sample,sample.length);
  ByteBuffer h=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
  ok(wav.length==3244&&h.getInt(4)==3236&&h.getInt(24)==16000&&h.getShort(22)==1&&h.getShort(34)==16&&h.getShort(20)==1&&h.getInt(40)==3200&&wav[44]==42,"RIFF PCM16 mono 16kHz length + byte layout");
  AtomicInteger mode=new AtomicInteger(0),voice=new AtomicInteger(0),actions=new AtomicInteger(0),bad=new AtomicInteger(0);
  HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/",x->{String path=x.getRequestURI().getPath();
   int code=200;String reply="{\"ok\":true}";
   try {
    if(!"Bearer test-credential-001".equals(x.getRequestHeaders().getFirst("Authorization")))code=401;
    else if(path.equals("/v2/voice")){
     if(!x.getRequestMethod().equals("POST")||!"audio/wav".equals(x.getRequestHeaders().getFirst("Content-Type"))||!Arrays.equals(wav,x.getRequestBody().readAllBytes()))bad.incrementAndGet();
     voice.incrementAndGet();
     if(mode.get()==1)reply="{\"ok\":true,\"text\":\"你好\",\"inserted\":false,\"reason\":\"窗口未绑定\"}";
     else if(mode.get()==2)code=503;
     else reply="{\"ok\":true,\"text\":\"测试\",\"inserted\":true}";
    }else if(path.equals("/v2/actions"))reply="{\"ok\":true,\"enabled\":true,\"actions\":[{\"id\":\"preset-01\",\"label\":\"应用\",\"kind\":\"launch\"}]}";
    else if(path.equals("/v2/action")){
     actions.incrementAndGet();
     JSONObject j=new JSONObject(new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
     if(!"preset-01".equals(j.optString("id")))code=404;
    }else if(path.equals("/v1/status"))reply="{\"ok\":true,\"remoteEnabled\":true,\"voiceReady\":true,\"version\":\"2.0.0\"}";
    byte[] b=reply.getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(code,b.length);x.getResponseBody().write(b);
   }finally{x.close();}
  });server.start();
  try{
   LanApi api=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-credential-001"),u->(HttpURLConnection)new URL("http","127.0.0.1",server.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));
   ok(api.status().optBoolean("voiceReady"),"GET v1/status voiceReady");
   JSONObject ins=api.voice(wav);ok(ins.getBoolean("inserted")&&ins.getString("text").equals("测试"),"V2 voice inserted Chinese result");
   mode.set(1);JSONObject retry=api.voice(wav);ok(!retry.getBoolean("inserted")&&retry.getString("reason").equals("窗口未绑定"),"V2 voice not inserted reason");
   mode.set(2);try{api.voice(wav);throw new AssertionError();}catch(LanApi.Fault e){ok(e.code==503,"V2 ASR unavailable handled");}
   ok(voice.get()==3&&bad.get()==0,"3 explicit requests, raw WAV exact, no retry");
   ok(api.actions().getJSONArray("actions").getJSONObject(0).getString("id").equals("preset-01"),"allowlisted action listing");
   api.action("preset-01");ok(actions.get()==1,"one named action request");
   try{api.action("unknown");throw new AssertionError();}catch(LanApi.Fault e){ok(e.code==404,"unknown preset server reject");}
   ok(actions.get()==2,"no action retry");
  }finally{server.stop(0);}System.out.println("TOTAL "+n+" PASS");
 }
}
