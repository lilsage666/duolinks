package app.lanpocket.remote;
import java.net.*;import java.util.*;
public class LinkV9{
 public static void main(String[] args)throws Exception{
  LanApi a=new LanApi(new LanApi.Config("192.168.1.5",8765,"TESTONLY-DUOLINKS-V9-2026"),u->(HttpURLConnection)new URL("http","127.0.0.1",18765,u.getFile()).openConnection(Proxy.NO_PROXY));
  LightProtocol.Status first=new LightProtocol.Status(a.status());if(!first.isAuto()||first.rangeMin!=20||first.rangeMax!=100)throw new AssertionError(a.status());System.out.println("PASS PC V9 explicit auto and 20–100 range");
  a.brightness(100);LightProtocol.Status full=new LightProtocol.Status(a.status());if(full.actual!=100||!full.manualOverride||full.autoEnabled)throw new AssertionError(a.status());System.out.println("PASS manual 100 writes simulated hardware and disables auto");
  Thread.sleep(350);a.brightness(20);LightProtocol.Status min=new LightProtocol.Status(a.status());if(min.actual!=20||!min.manualOverride||min.autoEnabled)throw new AssertionError(a.status());System.out.println("PASS 20 remains manual");
  LightProtocol.Sender sender=new LightProtocol.Sender(a);
  List<LightProtocol.Reading> light=Collections.singletonList(new LightProtocol.Reading("front","front",10,"front"));
  for(int i=0;i<29;i++){sender.send(light,"front");Thread.sleep(250);}
  LightProtocol.Status dark=new LightProtocol.Status(a.status());if(!dark.suggestLamp(true)||!dark.manualOverride||dark.autoEnabled)throw new AssertionError(a.status());System.out.println("PASS real PC low light hysteresis and rapid sample traffic; manual remains held");
  LightProtocol.Sender reconnect=new LightProtocol.Sender(a);List<LightProtocol.Reading> bright=Collections.singletonList(new LightProtocol.Reading("front","front",400,"front"));
  for(int i=0;i<17;i++){reconnect.send(bright,"front");Thread.sleep(250);}
  LightProtocol.Status high=new LightProtocol.Status(a.status());if(high.suggestLamp(true)||!high.manualOverride||high.autoEnabled)throw new AssertionError(a.status());System.out.println("PASS bright recovery clears hint; reconnect does not resume");
  a.resumeBrightness();if(!new LightProtocol.Status(a.status()).isAuto())throw new AssertionError(a.status());System.out.println("PASS explicit resume restores auto");
 }
}
