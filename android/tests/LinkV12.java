package app.lanpocket.remote;
import java.net.*;
public class LinkV12{
 static void fixture(String path)throws Exception{try(java.io.InputStream in=new URL("http://127.0.0.1:18765/fixture/"+path).openStream()){in.readAllBytes();}}
 static PresenceProtocol.Status status(LanApi a)throws Exception{return new PresenceProtocol.Status(a.status());}
 static void eq(boolean expected,PresenceProtocol.Status s,String msg){if(s.overlayActive==null||s.overlayActive!=expected)throw new AssertionError(msg);System.out.println("PASS "+msg);}
 public static void main(String[] args)throws Exception{
  LanApi a=new LanApi(new LanApi.Config("192.168.1.5",8765,"TESTONLY-DUOLINKS-V12-2026"),u->(HttpURLConnection)new URL("http","127.0.0.1",18765,u.getFile()).openConnection(Proxy.NO_PROXY));
  PresenceProtocol.State held=new PresenceProtocol.State(true,false,true,"held"),home=new PresenceProtocol.State(true,true,true,"held"),placed=new PresenceProtocol.State(true,false,true,"placed"),off=new PresenceProtocol.State(false,false,true,"unknown");
  eq(false,status(a),"initial no background");
  for(int i=0;i<21;i++)a.presence(held);
  eq(false,status(a),"candidate 60 seconds alone cannot show while PC not idle");
  fixture("idle");eq(true,status(a),"both PC idle and fresh candidate met; overlay active");
  a.presence(home);eq(false,status(a),"app returns foreground immediate cancel");
  for(int i=0;i<21;i++)a.presence(held);eq(true,status(a),"new full candidate interval can reactivate");
  a.presence(placed);eq(false,status(a),"placed immediate cancel");
  for(int i=0;i<21;i++)a.presence(held);eq(true,status(a),"fresh candidate reactivation");
  fixture("timeout");eq(false,status(a),"11 second no heartbeat clears overlay");
  for(int i=0;i<21;i++)a.presence(held);eq(true,status(a),"new candidate after timeout full interval");
  a.presence(off);eq(false,status(a),"explicit disable cancels overlay");
 }
}
