package app.lanpocket.remote;
import org.json.*;
public class V21LampAppearanceTest{
 static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
 static LightProtocol.Status l(boolean auto,boolean manual,Double lux,Double actual,boolean cal)throws Exception{return new LightProtocol.Status(new JSONObject().put("light",new JSONObject().put("autoEnabled",auto).put("manualOverride",manual).put("actual",actual==null?JSONObject.NULL:actual).put("lux",lux==null?JSONObject.NULL:lux).put("calibrating",cal)));}
 static Warmth w(boolean supported,boolean allowed,Integer effective)throws Exception{return new Warmth(new JSONObject().put("warmth",new Warmth.Profile(true,"manual",20,0,70,"06:30","18:30",30).json().put("supported",supported).put("remoteEnabled",allowed).put("effective",effective==null?JSONObject.NULL:effective)));}
 public static void main(String[] args)throws Exception{
  Warmth warmth=w(true,true,35);LightProtocol.Status auto=l(true,false,217d,53d,false),manual=l(false,true,217d,53d,false);
  LampAppearance a=LampAppearance.of(true,auto,warmth,null,null,null);ok(a.mode.equals("auto")&&a.lux==217&&a.brightness==null&&a.warmth==35,"confirmed auto drives fused lux");
  a=LampAppearance.of(true,manual,warmth,400d,null,null);ok(a.mode.equals("manual")&&a.brightness==53&&a.lux==null,"confirmed manual drives actual brightness");
  a=LampAppearance.of(true,auto,warmth,null,90,null);ok(a.mode.equals("manual")&&a.brightness==90&&a.lux==null,"explicit brightness preview visually switches mode");
  a=LampAppearance.of(true,auto,warmth,null,null,null);ok(a.mode.equals("auto")&&a.lux==217,"rejection rollback returns actual auto mode");
  a=LampAppearance.of(true,manual,warmth,null,null,80);ok(a.warmth==80&&a.brightness==53,"warmth preview independent of actual brightness");
  a=LampAppearance.of(true,manual,warmth,null,null,null);ok(a.warmth==35,"rejection rollback to actual warmth");
  a=LampAppearance.of(true,l(true,false,null,50d,false),warmth,124d,null,null);ok(a.lux==124,"fresh one-sensor fallback confirmed auto only");
  a=LampAppearance.of(true,l(false,true,null,50d,false),warmth,124d,null,null);ok(a.lux==null&&a.brightness==50,"manual never uses local fallback");
  a=LampAppearance.of(false,auto,warmth,123d,88,90);ok(a.lux==null&&a.brightness==null&&a.warmth==null,"disconnect no fabricated values");
  a=LampAppearance.of(true,l(true,false,100d,50d,true),warmth,100d,88,90);ok(a.lux==null&&a.brightness==null&&a.warmth==null,"calibration suppresses previews and state");
  a=LampAppearance.of(true,l(false,true,null,null,false),w(true,true,null),null,null,null);ok(a.mode.equals("manual")&&a.brightness==null&&a.warmth==null,"confirmed manual with missing readback remains unknown");
  a=LampAppearance.of(true,auto,w(false,false,null),null,null,90);ok(a.warmth==null,"unsupported no fake warmth");
  a=LampAppearance.of(true,auto,w(true,false,22),null,null,90);ok(a.warmth==22,"unauthorized preview rejected but real confirmed warmth shown");
  a=LampAppearance.of(true,l(true,false,null,50d,false),warmth,Double.NaN,null,null);ok(a.lux==null,"invalid local reading not transmitted");
  a=LampAppearance.of(true,auto,warmth,null,999,999);JSONObject j=new JSONObject(a.json());ok(j.length()==6&&!j.getBoolean("continuous")&&!j.getBoolean("enhanced")&&j.getString("mode").equals("auto")&&j.getInt("warmth")==35&&j.isNull("brightness"),"fixed schema and bounded numeric values");
  System.out.println("TOTAL "+n+" PASS");
 }
}
