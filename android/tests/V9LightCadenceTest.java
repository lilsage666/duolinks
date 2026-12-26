package app.lanpocket.remote;
import java.util.*;
public class V9LightCadenceTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 static LightProtocol.Reading r(String id,float v,String role){return new LightProtocol.Reading(id,id,v,role);}
 static List<LightProtocol.Reading> s(float v){return Collections.singletonList(r("front",v,"front"));}
 static List<LightProtocol.Reading> both(float a,float b){return Arrays.asList(r("front",a,"front"),r("rear",b,"rear"));}
 public static void main(String[] args){
  LightCadence c=new LightCadence();
  ok(c.shouldSend(s(100),"",false,0),"first sample immediate");
  c.acknowledge(s(100),"",false,0);
  ok(!c.shouldSend(s(10),"",false,200),"coalesce rapid changes within 250ms");
  ok(c.shouldSend(s(10),"",false,250),"large dimming step sends at 250ms");
  ok(c.shouldSend(s(1000),"",false,250),"large brightening step sends at 250ms");
  ok(c.shouldSend(s(100),"",false,250),"fresh sample must get a second confirmation for PC");
  c.acknowledge(s(100),"",false,250);
  ok(!c.shouldSend(s(104),"",false,4000),"small jitter suppressed after confirmation");
  ok(c.shouldSend(s(105),"",false,500),"relative threshold sends accumulated changes");
  ok(c.shouldSend(s(104),"",false,5250),"stable heartbeat sends current raw sample");
  c.acknowledge(s(1),"",false,5250);
  ok(c.shouldSend(s(1),"",false,5500),"settled significant change still sends confirmation");
  c.acknowledge(s(1),"",false,5500);
  ok(!c.shouldSend(s(1.5f),"",false,5750),"absolute low-lux floor suppresses noise");
  ok(c.shouldSend(s(0),"",false,5750),"dark step sends");
  c.acknowledge(both(200,80),"front",false,5500);
  c.acknowledge(both(200,80),"front",false,5750);
  ok(c.shouldSend(both(201,100),"front",false,6000),"secondary sensor change sends latest group");
  ok(!c.shouldSend(both(204,81),"front",false,6000),"all channels stable");
  ok(c.shouldSend(both(200,80),"rear",false,6000),"primary identity changes send");
  ok(c.shouldSend(s(200),"",false,6000),"available channel count change sends");
  ok(c.shouldSend(Arrays.asList(r("front",200,"rear"),r("rear",80,"unknown")),"front",false,6000),"role edits send");
  ok(c.shouldSend(both(200,80),"front",true,6000),"entering calibration sends immediately");
  c.acknowledge(both(200,80),"front",true,6000);
  ok(!c.shouldSend(both(10000,0),"front",true,6249),"calibration avoids faster sampling");
  ok(c.shouldSend(both(201,80),"front",true,7000),"exact raw calibration sample each one second");
  ok(c.shouldSend(both(200,80),"front",false,6250),"leave calibration sends fresh state");
  c.reset();ok(c.shouldSend(both(200,80),"front",false,6250),"resume after cover sends fresh state");
  ok(!c.shouldSend(Collections.emptyList(),"",false,6100),"never fake missing data");
  System.out.println("TOTAL "+n+" PASS");
 }
}
