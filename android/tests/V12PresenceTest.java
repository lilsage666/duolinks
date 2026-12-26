package app.lanpocket.remote;
import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import com.sun.net.httpserver.*;import org.json.*;
public class V12PresenceTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 public static void main(String[] args)throws Exception{
  PresenceClassifier c=new PresenceClassifier();float g=(float)PresenceClassifier.G;long now=0;
  ok(c.state(now).equals("unknown"),"no sensor data is unknown");
  for(int i=0;i<52;i++){c.sample(0,0,g,now);now+=100;}
  ok(c.state(now).equals("placed"),"horizontal, motionless placement confirmed after four seconds");
  for(int i=0;i<20;i++){double angle=i/19.0*Math.PI/2;c.sample((float)(.7*Math.sin(i)),(float)(g*Math.sin(angle)),(float)(g*Math.cos(angle)),now);now+=100;}
  ok(c.state(now).equals("held"),"recent movement and gravity angle change detects pickup");
  for(int i=0;i<700;i++){c.sample((float)(.42*Math.sin(i*.8)),g,0,now);now+=100;}
  ok(c.state(now).equals("held"),"continued small hand movement maintains held beyond one minute");
  for(int i=0;i<230;i++){c.sample(0,g,0,now);now+=100;}
  ok(c.state(now).equals("unknown"),"motionless upright stand ages to unknown conservatively");
  for(int i=0;i<65;i++){c.sample(0,0,g,now);now+=100;}
  ok(c.state(now).equals("placed"),"return to horizontal stillness classifies placed");
  ok(c.state(now+5000).equals("unknown"),"sensor stale becomes unknown");
  ok(!PresenceClassifier.candidate(true,true,true,"held"),"own app visible never away");
  ok(!PresenceClassifier.candidate(true,false,false,"held"),"screen off never away");
  ok(!PresenceClassifier.candidate(true,false,true,"placed"),"placed never away");
  ok(!PresenceClassifier.candidate(true,false,true,"unknown"),"uncertain never away");
  ok(!PresenceClassifier.candidate(false,false,true,"held"),"disabled never away");
  ok(PresenceClassifier.candidate(true,false,true,"held"),"held while app background and screen interactive immediate candidate");
  PresenceProtocol.State away=new PresenceProtocol.State(true,false,true,"held"),home=new PresenceProtocol.State(true,true,true,"held"),off=new PresenceProtocol.State(false,false,true,"unknown");
  ok(away.json().length()==5&&away.json().getBoolean("awayCandidate"),"only 5 typed fields, no app names or usage content");
  PresenceProtocol.Cadence timer=new PresenceProtocol.Cadence();ok(timer.send(away,0),"first candidate immediate, no additional 60s");
  timer.ack(away,0);ok(!timer.send(away,2999)&&timer.send(away,3000),"three-second heartbeat");
  ok(timer.send(home,100),"foreground returns immediate false");
  ok(timer.send(new PresenceProtocol.State(true,false,false,"unknown"),100),"screen off immediate false");
  ok(timer.send(new PresenceProtocol.State(true,false,true,"placed"),100),"placement immediate false");
  ok(timer.send(off,100),"explicit disable immediate false");
  PresenceProtocol.Status old=new PresenceProtocol.Status(new JSONObject());ok(old.enabled==null&&old.overlayActive==null,"old PC no synthetic overlay status");
  PresenceProtocol.Status pc=new PresenceProtocol.Status(new JSONObject("{\"presence\":{\"enabled\":true,\"overlayActive\":false,\"dimPercent\":8,\"pcIdleSeconds\":70}}"));ok(pc.enabled&&!pc.overlayActive&&pc.pcIdleSeconds==70&&pc.dimPercent==8,"actual PC state parsed");
  List<JSONObject> seen=new ArrayList<>();HttpServer srv=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  srv.createContext("/v6/presence",e->{try{seen.add(new JSONObject(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)));if(!e.getRequestHeaders().getFirst("Authorization").equals("Bearer test-presence-012"))throw new AssertionError();byte[] r="{\"ok\":true}".getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,r.length);e.getResponseBody().write(r);}finally{e.close();}});srv.start();
  try{LanApi api=new LanApi(new LanApi.Config("192.168.1.5",8765,"test-presence-012"),u->(HttpURLConnection)new URL("http","127.0.0.1",srv.getAddress().getPort(),u.getFile()).openConnection(Proxy.NO_PROXY));api.presence(away);api.presence(home);api.presence(off);ok(seen.size()==3&&seen.get(0).getBoolean("awayCandidate")&&!seen.get(1).getBoolean("awayCandidate")&&!seen.get(2).getBoolean("enabled"),"HTTP actual typed candidate/revoke/off in order");}finally{srv.stop(0);}
  System.out.println("TOTAL "+n+" PASS");
 }
}
