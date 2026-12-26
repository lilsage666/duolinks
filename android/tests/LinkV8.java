package app.lanpocket.remote;
import java.net.*;
public class LinkV8{
 public static void main(String[] args)throws Exception{
  LanApi a=new LanApi(new LanApi.Config("192.168.1.5",8765,"TESTONLY-DUOLINKS-V8-2026"),u->(HttpURLConnection)new URL("http","127.0.0.1",18765,u.getFile()).openConnection(Proxy.NO_PROXY));
  LightProtocol.Status start=new LightProtocol.Status(a.status());
  if(!Boolean.TRUE.equals(start.manualEnabled)||!Boolean.TRUE.equals(start.manualSupported)||start.rangeMin!=20||start.rangeMax!=100||start.profile.baseMin!=20||start.profile.baseMax!=100)throw new AssertionError(a.status());
  System.out.println("PASS actual Windows V8 core publishes explicit 20–100 range and default base 20–100");
  a.brightness(100);LightProtocol.Status full=new LightProtocol.Status(a.status());if(full.actual!=100||!full.manualOverride)throw new AssertionError(a.status());System.out.println("PASS manual release 100 reaches simulated hardware 100");
  Thread.sleep(350);a.brightness(20);LightProtocol.Status min=new LightProtocol.Status(a.status());if(min.actual!=20)throw new AssertionError(a.status());System.out.println("PASS manual release 20 reaches simulated hardware 20");
  a.resumeBrightness();if(new LightProtocol.Status(a.status()).manualOverride)throw new AssertionError(a.status());System.out.println("PASS resume removes temporary override");
  a.brightnessProfile(new LightProtocol.Profile(0,-5,10,20,100));LightProtocol.Status p=new LightProtocol.Status(a.status());if(p.profile.minOffset!=-5||p.profile.maxOffset!=10)throw new AssertionError(a.status());System.out.println("PASS offsets persist with bounded 20–100 effective range");
 }
}
