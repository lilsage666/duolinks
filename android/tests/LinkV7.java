package app.lanpocket.remote;
import java.net.*;
public class LinkV7{
 public static void main(String[] args)throws Exception{
  LanApi a=new LanApi(new LanApi.Config("192.168.1.5",8765,"TESTONLY-DUOLINKS-V7-2026"),u->(HttpURLConnection)new URL("http","127.0.0.1",18765,u.getFile()).openConnection(Proxy.NO_PROXY));
  LightProtocol.Status start=new LightProtocol.Status(a.status());
  if(args[0].equals("normal")){
   if(start.manualEnabled==null||!start.manualEnabled||!Boolean.TRUE.equals(start.manualSupported)||start.actual!=47||start.profile==null)throw new AssertionError(a.status());System.out.println("PASS actual Go status manual auth and real profile schema");
   a.brightness(64);LightProtocol.Status manual=new LightProtocol.Status(a.status());if(!manual.manualOverride||manual.actual!=64)throw new AssertionError(a.status());System.out.println("PASS slider POST 64 -> simulated hardware 64 and manualOverride");
   a.resumeBrightness();LightProtocol.Status resume=new LightProtocol.Status(a.status());if(resume.manualOverride)throw new AssertionError(a.status());System.out.println("PASS resume releases override");
   a.brightnessProfile(new LightProtocol.Profile(5,-5,3,start.profile.baseMin,start.profile.baseMax));LightProtocol.Status p=new LightProtocol.Status(a.status());if(p.profile.trim!=5||p.profile.minOffset!=-5||p.profile.maxOffset!=3)throw new AssertionError(a.status());System.out.println("PASS offsets updated via actual Go endpoint and reflected by status");
  }else{int code=Integer.parseInt(args[0]);try{a.brightness(40);throw new AssertionError();}catch(LanApi.Fault e){if(e.code!=code)throw e;System.out.println("PASS server rejects unauthorized/calibrating manual "+code);}}
 }
}
