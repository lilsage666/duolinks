package app.lanpocket.remote;
import org.json.*;
/** PC is sole color-control and schedule authority. Optional, strict status and validated profiles. */
final class Warmth {
 static boolean time(String s){return s!=null&&s.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]");}
 static boolean valid(int n){return n>=0&&n<=100;}
 static int read(JSONObject j,String key,int lo,int hi){Object v=j.opt(key);if(!(v instanceof Number))throw new IllegalArgumentException(UiLex.s("暖光数据无效"));double d=((Number)v).doubleValue();if(!Double.isFinite(d)||d!=Math.rint(d)||d<lo||d>hi)throw new IllegalArgumentException(UiLex.s("暖光数据无效"));return (int)d;}
 static boolean flag(JSONObject j,String k){Object o=j.opt(k);if(!(o instanceof Boolean))throw new IllegalArgumentException(UiLex.s("暖光数据无效"));return (Boolean)o;}
 static final class Profile{
  final boolean enabled;final String mode,sunrise,sunset;final int strength,day,night,transition,ambientOffset,ambientMin,ambientMax;final boolean ambient;
  Profile(boolean enabled,String mode,int strength,int day,int night,String sunrise,String sunset,int transition){
   this(enabled,mode,strength,day,night,sunrise,sunset,transition,false,0,0,100);
  }
  Profile(boolean enabled,String mode,int strength,int day,int night,String sunrise,String sunset,int transition,boolean ambient,int offset,int min,int max){
   if(!("manual".equals(mode)||"schedule".equals(mode)||ambient&&"ambient".equals(mode))||!valid(strength)||!valid(day)||!valid(night)||!time(sunrise)||!time(sunset)||sunrise.equals(sunset)||transition<0||transition>120)throw new IllegalArgumentException(UiLex.s("检查暖光强度、时间与渐变分钟；日出日落不能相同"));
   this.enabled=enabled;this.mode=mode;this.strength=strength;this.day=day;this.night=night;this.sunrise=sunrise;this.sunset=sunset;this.transition=transition;if(offset< -20||offset>20||min<0||max>100||min>=max)throw new IllegalArgumentException(UiLex.s("检查自动暖光偏移和范围"));this.ambient=ambient;ambientOffset=offset;ambientMin=min;ambientMax=max;
  }
  Profile enabled(boolean on){return new Profile(on,mode,strength,day,night,sunrise,sunset,transition,ambient,ambientOffset,ambientMin,ambientMax);}
  Profile manual(int n){return new Profile(true,"manual",n,day,night,sunrise,sunset,transition,ambient,ambientOffset,ambientMin,ambientMax);}
  Profile mode(String selected,int n){return new Profile(enabled,selected,n,day,night,sunrise,sunset,transition,ambient,ambientOffset,ambientMin,ambientMax);}
  Profile automatic(int offset,int min,int max){return new Profile(enabled,mode,strength,day,night,sunrise,sunset,transition,ambient,offset,min,max);}
  Profile editSchedule(int day,int night,String rise,String set,int t){return new Profile(enabled,mode,strength,day,night,rise,set,t,ambient,ambientOffset,ambientMin,ambientMax);}
  JSONObject json()throws JSONException{JSONObject j=new JSONObject().put("enabled",enabled).put("mode",mode).put("strength",strength).put("dayStrength",day).put("nightStrength",night).put("sunrise",sunrise).put("sunset",sunset).put("transitionMinutes",transition);if(ambient)j.put("ambientOffset",ambientOffset).put("ambientMin",ambientMin).put("ambientMax",ambientMax);return j;}
 }
 final boolean available,supported,remote;final Boolean enhanced;final boolean continuous,ambientSupported,ambientFresh;final Profile profile;final Integer effective;final String reason;
 Warmth(JSONObject status){JSONObject w=status==null?null:status.optJSONObject("warmth");boolean av=false,sup=false,rem=false;Profile p=null;Integer e=null;String r="";
  if(w!=null)try{boolean s=flag(w,"supported"),m=flag(w,"remoteEnabled");boolean ambient=w.optInt("version",0)>=46;Profile pr=new Profile(flag(w,"enabled"),w.optString("mode"),read(w,"strength",0,100),read(w,"dayStrength",0,100),read(w,"nightStrength",0,100),w.optString("sunrise"),w.optString("sunset"),read(w,"transitionMinutes",0,120),ambient,ambient?read(w,"ambientOffset",-20,20):0,ambient?read(w,"ambientMin",0,100):0,ambient?read(w,"ambientMax",0,100):100);Integer val=w.isNull("effective")?null:read(w,"effective",0,100);av=true;sup=s;rem=m;p=pr;e=val;r=w.optString("reason","");if(r.length()>110)r=r.substring(0,110);}catch(Exception ignored){}
  ambientSupported=av&&p!=null&&p.ambient;ambientFresh=ambientSupported&&Boolean.TRUE.equals(w.opt("ambientFresh"));continuous=av&&Boolean.TRUE.equals(w.opt("continuous"));enhanced=av&&w.opt("enhanced") instanceof Boolean?(Boolean)w.opt("enhanced"):null;available=av;supported=sup;remote=rem;profile=p;effective=e;reason=r;
 }
 boolean allowed(boolean online,boolean calibrating,boolean busy){return online&&available&&supported&&remote&&profile!=null&&!calibrating&&!busy;}
 String unavailable(boolean online,boolean calibration){if(!online)return UiLex.s("电脑未连接");if(calibration)return UiLex.s("屏幕校准中");if(!available)return UiLex.s("电脑端需更新");if(!supported)return reason.isEmpty()?UiLex.s("屏幕不支持暖光控制，可使用系统夜间模式"):reason;if(!remote)return UiLex.s("请在电脑端授权暖光遥控");return "";}
}
