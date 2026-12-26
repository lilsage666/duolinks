package app.lanpocket.remote;
import org.json.*;
public class V9LightStatusTest{
 static int n;static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);n++;System.out.println("PASS "+msg);}
 static LightProtocol.Status s(String v)throws Exception{return new LightProtocol.Status(new JSONObject("{\"light\":"+v+"}"));}
 public static void main(String[] args)throws Exception{
   LightProtocol.Status d=s("{\"lowLight\":true,\"manualOverride\":true,\"autoEnabled\":true}");
   ok(d.suggestLamp(true),"stable PC low light prompts lamp");
   ok(!d.suggestLamp(false),"offline hides stale low light prompt");
   ok(!s("{\"lowLight\":true,\"calibrating\":true}").suggestLamp(true),"calibration hides prompt");
   ok(!s("{\"lowLight\":false}").suggestLamp(true),"PC recovery hides prompt");
   ok(!s("{}").suggestLamp(true),"legacy no synthetic low light");
   ok(!s("{\"lowLight\":\"true\"}").suggestLamp(true),"strict boolean low light");
   ok(d.mode().equals("手动")&&!d.isAuto()&&d.canEnableAuto(),"manual mode overrides enabled auto flag until explicit resume");
   LightProtocol.Status a=s("{\"manualOverride\":false,\"autoEnabled\":true}");
   ok(a.mode().equals("自动")&&a.isAuto()&&!a.canEnableAuto(),"already auto not resubmitted");
   ok(!s("{}").isAuto()&&!s("{}").canEnableAuto(),"legacy no fake automatic mode");
   ok(s("{\"manualOverride\":false,\"autoEnabled\":false}").canEnableAuto(),"disabled auto may be explicitly enabled");
   System.out.println("TOTAL "+n+" PASS");
 }
}
