package app.lanpocket.remote;
import java.time.LocalDate;
import java.util.*;
import org.json.*;
/** PC authoritative bounded daily summary, no private app identifiers. */
final class DailyStats {
 static final int MAX_SECONDS=26*3600;
 static boolean date(String s){try{return s!=null&&s.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")&&LocalDate.parse(s).toString().equals(s);}catch(Exception e){return false;}}
 static final class Capability {
  final boolean supported,enabled,remote;
  Capability(JSONObject root){JSONObject j=root==null?null:root.optJSONObject("stats");supported=j!=null;enabled=j!=null&&Boolean.TRUE.equals(j.opt("enabled"));remote=enabled&&Boolean.TRUE.equals(j.opt("remoteEnabled"));}
 }
 static final class Point {final int minute,samples;final double lux;Point(int minute,double lux,int samples){if(minute<0||minute>1435||minute%5!=0||!Double.isFinite(lux)||lux<0||lux>200000||samples<1||samples>100000)throw new IllegalArgumentException(UiLex.s("照度样本无效"));this.minute=minute;this.lux=lux;this.samples=samples;}}
 static final class Hour{final int hour,computer,phone;Hour(int h,int c,int p){if(h<0||h>23||c<0||c>7200||p<0||p>c)throw new IllegalArgumentException(UiLex.s("活动样本无效"));hour=h;computer=c;phone=p;}}
 final String date,zone;final int computer,phone,coverage,phoneCoverage;final List<Point> light;final List<Hour> hours;final boolean estimated,phoneObserved;
 DailyStats(JSONObject j)throws JSONException{if(j==null||!Boolean.TRUE.equals(j.opt("ok")))throw new IllegalArgumentException(UiLex.s("电脑未返回统计"));date=j.getString("date");zone=j.optString("timeZone","");if(!date(date)||zone.length()>80)throw new IllegalArgumentException(UiLex.s("日期无效"));computer=j.getInt("computerSeconds");phone=j.getInt("phoneOverlapSeconds");if(computer<0||computer>MAX_SECONDS||phone<0||phone>computer)throw new IllegalArgumentException(UiLex.s("统计时长无效"));estimated=Boolean.TRUE.equals(j.opt("estimated"));coverage=j.optInt("coverageSeconds",0);phoneCoverage=j.optInt("phoneObservedSeconds",0);if(coverage<0||coverage>MAX_SECONDS||phoneCoverage<0||phoneCoverage>MAX_SECONDS)throw new IllegalArgumentException(UiLex.s("统计覆盖无效"));phoneObserved=phoneCoverage>0||phone>0;TreeMap<Integer,Point> points=new TreeMap<>();JSONArray a=j.getJSONArray("light");if(a.length()>288)throw new IllegalArgumentException(UiLex.s("照度数据过大"));for(int i=0;i<a.length();i++){JSONObject p=a.getJSONObject(i);Point x=new Point(p.getInt("minute"),p.getDouble("lux"),p.getInt("samples"));if(points.put(x.minute,x)!=null)throw new IllegalArgumentException(UiLex.s("重复时段"));}light=Collections.unmodifiableList(new ArrayList<>(points.values()));TreeMap<Integer,Hour> rows=new TreeMap<>();JSONArray h=j.getJSONArray("hours");if(h.length()>24)throw new IllegalArgumentException(UiLex.s("活动数据过大"));for(int i=0;i<h.length();i++){JSONObject p=h.getJSONObject(i);Hour x=new Hour(p.getInt("hour"),p.getInt("computerSeconds"),p.getInt("phoneOverlapSeconds"));if(rows.put(x.hour,x)!=null)throw new IllegalArgumentException(UiLex.s("重复小时"));}hours=Collections.unmodifiableList(new ArrayList<>(rows.values()));}
 static boolean consecutive(Point a,Point b){return a!=null&&b!=null&&b.minute-a.minute==5;}
 static boolean candidate(boolean consent,boolean foreground,boolean interactive,boolean locked,boolean powerSave,String held){return consent&&!foreground&&interactive&&!locked&&!powerSave&&"held".equals(held);}
 static JSONObject heartbeat(boolean interactive,boolean other)throws JSONException{if(other&&!interactive)throw new IllegalArgumentException(UiLex.s("无效活动状态"));return new JSONObject().put("interactive",interactive).put("otherApp",other);}
 static String duration(int s){return (s/3600)+"h "+((s%3600)/60)+"m";}
}
