package app.lanpocket.remote;

import org.json.*;
import java.time.*;
import java.time.format.*;
import java.util.*;

final class BrightnessHold {
 static final String[] SOURCES={"measure","current"};
 static final String[] UNTIL={"duration","sunrise","sunset","forever"};
 static JSONObject request(String action,String source,String until,int minutes,boolean auto)throws JSONException{
  if("cancel".equals(action))return new JSONObject().put("action",action).put("returnAuto",auto);
  if(!"preview".equals(action)&&!"start".equals(action))throw new IllegalArgumentException(UiLex.s("未知锁定操作"));
  if(!Arrays.asList(SOURCES).contains(source)||!Arrays.asList(UNTIL).contains(until)||"duration".equals(until)&&(minutes<1||minutes>1440))throw new IllegalArgumentException(UiLex.s("选择1–1440分钟或日出/日落"));
  JSONObject j=new JSONObject().put("action",action).put("source",source).put("until",until).put("returnAuto",auto);if("duration".equals(until))j.put("minutes",minutes);return j;
 }
 final boolean supported,active,returnAuto,canMeasure,awaitingAuto;final HoldV45 modern;
 final Double target;final Long remainingSeconds;final Instant deadline;
 final String source,until,deadlineSource;
 BrightnessHold(JSONObject j){
  modern=new HoldV45(j);supported=j!=null&&j.opt("active") instanceof Boolean&&j.opt("canMeasure") instanceof Boolean;
  active=supported&&j.optBoolean("active");awaitingAuto=active&&j.optBoolean("awaitingAuto",false);returnAuto=supported&&j.optBoolean("returnAuto");canMeasure=supported&&j.optBoolean("canMeasure");
  source=supported?j.optString("source",""):"";until=supported?j.optString("until",""):"";deadlineSource=supported?j.optString("deadlineSource",""):"";
  Object t=supported?j.opt("target"):null;double n=t instanceof Number?((Number)t).doubleValue():Double.NaN;target=Double.isFinite(n)&&n>=("current".equals(source)?0:20)&&n<=100?n:null;
  Object r=supported?j.opt("remainingSeconds"):null;double rr=r instanceof Number?((Number)r).doubleValue():Double.NaN;remainingSeconds=Double.isFinite(rr)&&rr>=0&&rr<=172800?(long)rr:null;
  Instant d=null;if(supported)try{d=Instant.parse(j.optString("deadline",""));}catch(Exception ignored){}deadline=d;
 }
 boolean previewValid(){return supported&&target!=null&&Arrays.asList(SOURCES).contains(source)&&Arrays.asList(UNTIL).contains(until)&&("forever".equals(until)?deadline==null:deadline!=null);}
 String deadlineText(){if("forever".equals(until))return UiLex.s("持续锁定");if(deadline==null)return UiLex.s("截止时间待确认");return DateTimeFormatter.ofPattern(UiLex.s("M月d日 HH:mm"),UiLex.english?Locale.ENGLISH:Locale.CHINA).withZone(ZoneId.systemDefault()).format(deadline)+UiLex.s("（手机当地时间）")+("online".equals(deadlineSource)?UiLex.s(" · 联网日出日落"):"manual".equals(deadlineSource)?UiLex.s(" · 手动时间"):"");}
 String summary(){if(!active)return UiLex.s("亮度锁定");String value=target==null?"—":Math.round(target)+"%";return (awaitingAuto?UiLex.s("等待恢复自动 "):UiLex.s("已锁定 "))+value+" · "+("forever".equals(until)?UiLex.s("一直"):remainingSeconds==null?UiLex.s("时间待确认"):remainingSeconds<=0?UiLex.s("等待电脑到期处理"):remainingSeconds<60?UiLex.s("不足1分钟"):remainingSeconds>=3600?(remainingSeconds/3600)+UiLex.s("小时")+(remainingSeconds%3600/60)+UiLex.s("分"):UiLex.s("剩余")+((remainingSeconds+59)/60)+UiLex.s("分钟"));}
}
