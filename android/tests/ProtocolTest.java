package app.lanpocket.remote;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import com.sun.net.httpserver.*;
import org.json.JSONObject;

/** Executes the SAME LanApi shipped in the APK against a local typed mock receiver.
 * The private test-only Opener routes logical 192.168.1.5 to loopback. */
public final class ProtocolTest {
  static int n=0; static void ok(boolean p,String message){if(!p)throw new AssertionError(message);n++;System.out.println("PASS "+message);}
  interface Ops{void run()throws Exception;}
  static void rejects(Ops fn,String name){try{fn.run();throw new AssertionError(name);}catch(IllegalArgumentException expected){ok(true,name);}catch(Exception e){throw new AssertionError(e);}}
  static void fault(Ops op,int code,String message)throws Exception{try{op.run();throw new AssertionError(message);}catch(LanApi.Fault e){ok(e.code==code,message);}}
  public static void main(String[] args)throws Exception{
    String token="example-only-1234567890";String[] bad={"127.0.0.1","localhost","192.168.00.1","172.15.1.2","172.32.1.1","10.0.0.999","8.8.8.8","user@192.168.0.1","192.168.0.1/path","::1"};
    for(String h:bad)rejects(()->new LanApi.Config(h,8765,token),"reject "+h);
    for(String h:new String[]{"10.1.2.3","172.16.0.1","172.31.254.254","192.168.1.10"})ok(new LanApi.Config(h,8765,token).host.equals(h),"allow private "+h);
    rejects(()->new LanApi.Config("10.0.0.1",65536,token),"reject overflow port");
    rejects(()->new LanApi.Config("10.0.0.1",8765,"short"),"reject short token");
    rejects(()->new LanApi.Config("10.0.0.1",8765,token+"\na"),"reject newline credential");
    AtomicInteger mode=new AtomicInteger(200),hits=new AtomicInteger(0);List<String> received=new ArrayList<>();byte[] fixture={0,0,0,24,102,116,121,112,105,115,111,109,0,2,0,1};AtomicInteger raw=new AtomicInteger();
    HttpServer server=HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(),0),0);
    server.createContext("/",x->{try{
      hits.incrementAndGet();int code=mode.get();String path=x.getRequestURI().getPath(),method=x.getRequestMethod();byte[] data=x.getRequestBody().readAllBytes();
      if(!("Bearer "+token).equals(x.getRequestHeaders().getFirst("Authorization")))code=401;
      else if(code==200){
        switch(path){
          case "/v1/status": if(!method.equals("GET"))code=405;break;
          case "/v1/lux": if(!method.equals("POST")||!"application/json".equals(x.getRequestHeaders().getFirst("Content-Type"))||new JSONObject(new String(data,StandardCharsets.UTF_8)).getDouble("lux")!=321.5)code=400;break;
          case "/v1/key":if(!method.equals("POST"))code=405;else received.add(new JSONObject(new String(data,StandardCharsets.UTF_8)).getString("key"));break;
          case "/v1/audio":if(!method.equals("POST")||!"audio/mp4".equals(x.getRequestHeaders().getFirst("Content-Type"))||!x.getRequestHeaders().getFirst("X-Filename").matches("clip_[0-9]+\\.m4a")||!Arrays.equals(data,fixture))code=400;else raw.incrementAndGet();break;
          default:code=404;
        }
      }else if(code==302){x.getResponseHeaders().add("Location","/unexpected");}
      byte[] out=(code==200?"{\"ok\":true,\"remoteEnabled\":true}":"{\"ok\":false}").getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(code,out.length);x.getResponseBody().write(out);
    }catch(Exception e){throw new RuntimeException(e);}finally{x.close();}});
    server.start();int port=server.getAddress().getPort();
    LanApi.Opener map=u->(HttpURLConnection)new URL("http",InetAddress.getLoopbackAddress().getHostAddress(),port,u.getFile()).openConnection(Proxy.NO_PROXY);
    LanApi a=new LanApi(new LanApi.Config("192.168.1.5",8765,token),map);
    Path f=Files.createTempFile("desklink-fixture",".m4a");Files.write(f,fixture);
    try{
      ok(a.status().getBoolean("remoteEnabled"),"authenticated GET /v1/status");
      a.lux(321.5f);ok(true,"typed lux POST delivers 321.5 lx");
      rejects(()->a.lux(Float.NaN),"reject nan lux");rejects(()->a.lux(-1),"reject negative lux");
      List<String> want=Arrays.asList("up","down","tab","escape","enter","ctrl_c");for(String k:want)a.key(k);
      ok(received.equals(want),"six keys serialized exactly once");rejects(()->a.key("other"),"refuse arbitrary key name");
      a.audio(f.toFile());ok(raw.get()==1,"raw audio and content type match (synthetic bytes, not a mic test)");
      LanApi wrong=new LanApi(new LanApi.Config("192.168.1.5",8765,token+"x"),map);fault(()->wrong.status(),401,"wrong token");
      for(int rc:new int[]{403,409,429}){mode.set(rc);fault(()->a.key("enter"),rc,"explicit key refusal "+rc);}
      mode.set(302);int before=hits.get();fault(()->a.status(),302,"refuse redirect");ok(hits.get()==before+1,"no request to redirected path");
    }finally{server.stop(0);Files.deleteIfExists(f);}
    System.out.println("TOTAL "+n+" PASS");
  }
}
