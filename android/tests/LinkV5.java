package app.lanpocket.remote;
import java.net.*;import java.util.*;
public class LinkV5 {
 public static void main(String[] x)throws Exception{
  LanApi a=new LanApi(new LanApi.Config("192.168.1.5",8765,"TESTONLY-DUOLINKS-V5-2026"),u->(HttpURLConnection)new URL("http","127.0.0.1",18765,u.getFile()).openConnection(Proxy.NO_PROXY));
  LightProtocol.Sender s=new LightProtocol.Sender(a);
  LightProtocol.Reading primary=new LightProtocol.Reading("primary","Room",200,"rear"),secondary=new LightProtocol.Reading("secondary","Screen side",120,"front");
  List<LightProtocol.Reading> dual=Arrays.asList(primary,secondary);
  if(x[0].equals("normal")){
   s.send(dual,"");LightProtocol.Status first=new LightProtocol.Status(a.status());
   if(first.sensorCount!=2||first.lux==null||first.lux!=120||first.recommended==null||first.actual!=47||first.calibrating)throw new AssertionError(a.status());
   System.out.println("PASS actual Go conservative unconfirmed mode: lux="+first.lux+", recommended="+first.recommended+", actual="+first.actual+", channels="+first.sensorCount);
   s.send(dual,"primary");LightProtocol.Status main=new LightProtocol.Status(a.status());
   double exp=Math.expm1(.8*Math.log1p(200)+.2*Math.log1p(120));if(Math.abs(main.lux-exp)>.1)throw new AssertionError(a.status());
   System.out.println("PASS selected roomId weighted dual fusion: lux="+main.lux);
   s.send(Collections.singletonList(primary),"primary");LightProtocol.Status one=new LightProtocol.Status(a.status());if(one.lux!=200||one.sensorCount!=1)throw new AssertionError(a.status());
   System.out.println("PASS single sensor mode, no invented extra reading");
  }else{
   s.send(dual,"primary");LightProtocol.Status cal=new LightProtocol.Status(a.status());if(!cal.calibrating)throw new AssertionError(a.status());
   System.out.println("PASS calibrating status true on actual Go endpoint while readings continue");
  }
 }
}
