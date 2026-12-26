package app.lanpocket.remote;
import org.json.*;
public class V15ComfortTest{
 static int n;static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);n++;System.out.println("PASS "+msg);}
 static LightProtocol.Status old(double v){return new LightProtocol.Status(new JSONObject().put("light",new JSONObject().put("lux",v)));}
 public static void main(String[] args){
  double[] values={0,74.999,75,199.999,200,326,500,500.001,1000,1000.001,2000,999999};int[] expected={0,0,1,1,2,2,2,3,3,4,4,4};
  for(int i=0;i<values.length;i++)ok(Comfort.classify(values[i])==expected[i],"exact threshold "+values[i]);
  double[] pos={0,.2,.4,.6,.8,1};for(int i=0;i<pos.length;i++)ok(Math.abs(Comfort.map(Comfort.BREAKS[i])-pos[i])<1e-8,"pointer edge "+Comfort.BREAKS[i]);
  ok(Comfort.map(300)>.4&&Comfort.map(300)<.6,"within green segment");ok(Comfort.map(3000)==1,"clamp above 2000");
  ok(Comfort.classify(Double.NaN)==-1&&Comfort.classify(-1)==-1,"invalid unknown");
  LightProtocol.Status fallback=old(326);ok(fallback.comfort.known()&&fallback.comfort.fallback&&fallback.comfort.label().equals("舒适"),"legacy real fused lux fallback only");
  LightProtocol.Status current=new LightProtocol.Status(new JSONObject("{\"light\":{\"lux\":326,\"comfort\":{\"level\":\"comfortable\",\"position\":0.484,\"label\":\"舒适\",\"advice\":\"参考\"}}}"));ok(current.comfort.known()&&!current.comfort.fallback,"fresh PC authoritative comfort");
  ok(!new LightProtocol.Status(new JSONObject("{\"light\":{\"lux\":326,\"comfort\":{\"level\":\"unknown\",\"position\":null}}}")).comfort.known(),"explicit PC unknown no fabricated fallback");
  ok(!new LightProtocol.Status(new JSONObject("{\"light\":{\"comfort\":{\"level\":\"comfortable\",\"position\":0.5}}}")).comfort.known(),"no fused lux means unknown");
  ok(!new LightProtocol.Status(new JSONObject("{\"light\":{\"lux\":326,\"calibrating\":true}}")).comfort.known(),"calibration unknown");
  ok(!new LightProtocol.Status(new JSONObject("{\"light\":{\"lux\":326,\"comfort\":{\"level\":\"bright\",\"position\":0.75}}}")).comfort.known(),"contradictory server payload hidden");
  ok(!new LightProtocol.Status(new JSONObject("{\"light\":{\"lux\":326,\"comfort\":{\"level\":\"comfortable\",\"position\":1.3}}}")).comfort.known(),"out of range position rejected");
  ok(Comfort.unknown().position==null&&Comfort.unknown().label().equals("暂无数据"),"gray unknown gauge without marker");
  ok(Comfort.COLORS[0]==Comfort.COLORS[4]&&Comfort.COLORS[1]==Comfort.COLORS[3]&&Comfort.COLORS[2]==0xff6eaa7e,"symmetric red amber green palette");
  System.out.println("TOTAL "+n+" PASS");
 }
}
