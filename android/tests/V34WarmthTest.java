package app.lanpocket.remote;
import org.json.*;
public class V34WarmthTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 static double extra(double x){double t=Math.max(0,Math.min(1,(x-.5)/.5));return t*t*(3-2*t)*x*x;}
 public static void main(String[]args)throws Exception{
  for(int i=0;i<=50;i++)if(extra(i/100d)!=0)throw new AssertionError();ok(true,"0–50 unchanged");
  double prev=-1;for(int i=0;i<=100;i++){double x=extra(i/100d);if(x<prev)throw new AssertionError();prev=x;}ok(true,"all integer percentages strictly nondecreasing");ok(extra(1)==1&&extra(.5)==0&&extra(.75)>.24&&extra(.75)<.3,"smoothstep endpoints and middle");ok(Math.abs((1-.12-.06*extra(1))-.82)<.00001&&Math.abs((1-.30-.12*extra(1))-.58)<.00001,"100 equals old enhanced hardware maximum");
  Warmth.Profile p=new Warmth.Profile(true,"schedule",70,20,90,"06:30","18:30",30);Warmth.Profile off=p.enabled(false);ok(!off.enabled&&off.mode.equals(p.mode)&&off.day==20&&off.night==90&&off.sunrise.equals(p.sunrise)&&off.transition==30,"master toggles preserve all schedule");
  JSONObject w=p.json().put("supported",true).put("remoteEnabled",true).put("effective",80).put("enhanced",true).put("continuous",true);
  LightProtocol.Status l=new LightProtocol.Status(new JSONObject());Warmth modern=new Warmth(new JSONObject().put("warmth",w));JSONObject j=new JSONObject(LampAppearance.of(true,l,modern,null,null,null).json());ok(j.getBoolean("continuous")&&!j.getBoolean("enhanced")&&j.getInt("warmth")==80,"new PC continuous takes precedence without switch");
  w.remove("continuous");Warmth legacy=new Warmth(new JSONObject().put("warmth",w));j=new JSONObject(LampAppearance.of(true,l,legacy,null,null,null).json());ok(!j.getBoolean("continuous")&&j.getBoolean("enhanced"),"old PC actual enhanced state remains compatible");
  modern=new Warmth(new JSONObject().put("warmth",w.put("continuous",true)));j=new JSONObject(LampAppearance.of(false,l,modern,null,null,null).json());ok(!j.getBoolean("continuous")&&j.isNull("warmth"),"offline no simulated warmth");
  System.out.println("TOTAL "+n+" PASS");
 }
}
