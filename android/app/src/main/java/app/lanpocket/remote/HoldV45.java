package app.lanpocket.remote;
import org.json.*;
import java.time.*;
import java.util.*;
/** Requests for a PC-owned timer. No local scheduled commands or duration-based replays. */
final class HoldV45 {
 final boolean supported,enabled;
 final Long revision;final Double target;
 final String mode,start,end,status;
 HoldV45(JSONObject hold){
  JSONObject n=hold==null?null:hold.optJSONObject("nightly");Object rev=hold==null?null:hold.opt("revision");
  double r=rev instanceof Number?((Number)rev).doubleValue():Double.NaN;
  revision=Double.isFinite(r)&&r>=0&&r<=9007199254740991d&&r==Math.rint(r)?(long)r:null;
  String m=n==null?"":n.optString("mode",""),s=n==null?"":n.optString("start",""),e=n==null?"":n.optString("end","");
  supported=hold!=null&&hold.optInt("version",0)>=45&&revision!=null&&n!=null&&n.opt("enabled") instanceof Boolean&&(m.equals("fixed")||m.equals("solar"))&&validTime(s)&&validTime(e);
  enabled=supported&&n.optBoolean("enabled");mode=supported?m:"solar";start=supported?s:"18:00";end=supported?e:"06:00";
  Object t=n==null?null:n.opt("target");double value=t instanceof Number?((Number)t).doubleValue():Double.NaN;
  target=Double.isFinite(value)&&value>=0&&value<=100?value:null;
  String raw=n==null?"":n.optString("status","");status=raw.length()>80?"":raw.replaceAll("[\\p{Cntrl}]"," ").trim();
 }
 static boolean validTime(String text){return text!=null&&text.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]");}
 static boolean fixedValid(String start,String end){return validTime(start)&&validTime(end)&&start.compareTo(end)>0;}
 static int customMinutes(int hour,int minute,LocalDateTime now){if(hour<0||hour>23||minute<0||minute>59)throw new IllegalArgumentException(UiLex.s("时间无效"));LocalDateTime target=now.toLocalDate().atTime(hour,minute);if(!target.isAfter(now))target=target.plusDays(1);return (int)Math.max(1,Math.min(1440, (Duration.between(now,target).getSeconds()+59)/60));}
 String label(){if(!supported)return "";return enabled?(target==null?"—":Math.round(target)+"%")+" · "+("solar".equals(mode)?UiLex.s("日落至日出"):start+"–"+end):UiLex.s("未启用");}
 JSONObject withRevision(JSONObject j)throws JSONException{if(!supported)throw new IllegalStateException(UiLex.s("电脑端需要更新"));return j.put("revision",revision);}
 JSONObject update(String until,int minutes)throws JSONException{if(!Arrays.asList(BrightnessHold.UNTIL).contains(until)||"duration".equals(until)&&(minutes<1||minutes>1440))throw new IllegalArgumentException(UiLex.s("时间无效"));JSONObject request=new JSONObject().put("action","update").put("until",until).put("returnAuto",true);if("duration".equals(until))request.put("minutes",minutes);return withRevision(request);}
 JSONObject nightly(String action,String mode,String start,String end)throws JSONException{
  if(!Arrays.asList("nightlyEnable","nightlyUpdate","nightlyCapture","nightlyDisable").contains(action))throw new IllegalArgumentException(UiLex.s("操作无效"));JSONObject j=new JSONObject().put("action",action).put("returnAuto",true);
  if(action.endsWith("Enable")||action.endsWith("Update")){if(!Arrays.asList("solar","fixed").contains(mode)||!validTime(start)||!validTime(end)||"fixed".equals(mode)&&!fixedValid(start,end))throw new IllegalArgumentException(UiLex.s("开始和结束需跨越午夜"));j.put("mode",mode).put("start",start).put("end",end);}
  return withRevision(j);
 }
}
