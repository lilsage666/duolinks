package app.lanpocket.remote;
import org.json.*;
/** PC owns solar schedule. Never retain location on the phone. */
final class Solar {
 final boolean available,enabled,configured,busy;
 final String location,timezone,date,sunrise,sunset,source,lastSuccess,reason;
 Solar(JSONObject status){
  JSONObject s=status==null?null:status.optJSONObject("solar");
  available=s!=null&&s.opt("enabled") instanceof Boolean&&s.opt("configured") instanceof Boolean;
  if(!available)s=new JSONObject();
  enabled=s.optBoolean("enabled");configured=s.optBoolean("configured");busy=s.optBoolean("busy");
  location=text(s,"location",120);timezone=text(s,"timezone",80);date=text(s,"date",24);
  String r=text(s,"sunrise",5),t=text(s,"sunset",5);sunrise=Warmth.time(r)?r:"—";sunset=Warmth.time(t)?t:"—";
  source=text(s,"source",20);lastSuccess=text(s,"lastSuccess",64);reason=text(s,"reason",160);
 }
 static String text(JSONObject j,String key,int n){String s=j.optString(key,"");return s.length()>n?s.substring(0,n):s;}
 String summary(){if(!available)return UiLex.s("电脑端需更新");if(!enabled)return UiLex.s("联网关闭 · 使用手动备用时间");String label=source.equals("online")?UiLex.s("联网同步"):source.equals("cache")?UiLex.s("当地今日缓存"):source.equals("fallback")?UiLex.s("手动备用"):UiLex.s("手动备用");return (location.isEmpty()?UiLex.s("尚未设置地区"):location)+(timezone.isEmpty()?"":" · "+timezone)+UiLex.s("\n日出 ")+sunrise+UiLex.s(" · 日落 ")+sunset+"\n"+(busy?UiLex.s("正在同步…"):label)+(date.isEmpty()?"":" · "+date)+(lastSuccess.isEmpty()?"":UiLex.s("\n上次同步 ")+lastSuccess)+(reason.isEmpty()?"":"\n"+reason);}
 static double quantize(double raw,double max){if(!Double.isFinite(raw)||raw < -max||raw > max)throw new IllegalArgumentException(UiLex.s("位置无效"));return Math.round(raw*10d)/10d;}
 static JSONObject configure(boolean enabled,Double latitude,Double longitude)throws JSONException{
  JSONObject j=new JSONObject().put("enabled",enabled);
  if(latitude==null&&longitude==null)return j;
  if(!enabled||latitude==null||longitude==null)throw new IllegalArgumentException(UiLex.s("位置参数无效"));
  return j.put("latitude",quantize(latitude,90)).put("longitude",quantize(longitude,180));
 }
}
