package app.lanpocket.remote;
import org.json.*;
/** A visual representation of server-confirmed mode/values or a current explicit local preview. */
final class LampAppearance{
 final String mode;final Double lux,brightness,warmth;final boolean enhanced,continuous;
 private LampAppearance(String mode,Double lux,Double brightness,Double warmth,boolean enhanced,boolean continuous){this.enhanced=enhanced;this.continuous=continuous;this.mode=mode;this.lux=finite(lux,0,1e6);this.brightness=finite(brightness,20,100);this.warmth=finite(warmth,0,100);}
 static Double finite(Double n,double lo,double hi){return n!=null&&Double.isFinite(n)&&n>=lo&&n<=hi?n:null;}
 static LampAppearance of(boolean online,LightProtocol.Status l,Warmth w,Double freshOneSensor,Integer brightnessPreview,Integer warmthPreview){
  boolean preview=online&&!l.calibrating&&brightnessPreview!=null&&brightnessPreview>=20&&brightnessPreview<=100;
  boolean manual=online&&!l.calibrating&&(preview||Boolean.TRUE.equals(l.manualOverride)||Boolean.FALSE.equals(l.autoEnabled));
  boolean auto=online&&!l.calibrating&&!manual&&l.isAuto();
  Double lux=auto?(l.comfort.known()?l.lux:finite(freshOneSensor,0,1e6)):null;
  Double bright=manual?(preview?Double.valueOf(brightnessPreview):l.actual):null;
  Double warm=online&&!l.calibrating&&w.available&&w.supported?(warmthPreview!=null&&w.remote&&Warmth.valid(warmthPreview)?Double.valueOf(warmthPreview):w.effective==null?null:Double.valueOf(w.effective)):null;
  return new LampAppearance(manual?"manual":"auto",lux,bright,warm,warm!=null&&!w.continuous&&Boolean.TRUE.equals(w.enhanced)&&w.profile!=null&&w.profile.enabled,warm!=null&&w.continuous&&w.profile!=null&&w.profile.enabled);
 }
 static LampAppearance ofReference(boolean online,LightProtocol.Status l,Warmth w,Double reference,Integer brightnessPreview,Integer warmthPreview){
  LampAppearance old=of(online,l,w,reference,brightnessPreview,warmthPreview);if(!"auto".equals(old.mode)||!online||!l.isAuto()||l.calibrating)return old;
  return new LampAppearance(old.mode,reference,old.brightness,old.warmth,old.enhanced,old.continuous);
 }
 String json(){try{return new JSONObject().put("mode",mode).put("lux",lux==null?JSONObject.NULL:lux).put("brightness",brightness==null?JSONObject.NULL:brightness).put("warmth",warmth==null?JSONObject.NULL:warmth).put("enhanced",enhanced).put("continuous",continuous).toString();}catch(JSONException impossible){return "{\"mode\":\"auto\",\"lux\":null,\"brightness\":null,\"warmth\":null}";}}
}
