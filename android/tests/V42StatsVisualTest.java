package app.lanpocket.remote;
import org.json.*;
public class V42StatsVisualTest{
 static int n;static void check(boolean ok){n++;if(!ok)throw new AssertionError("case "+n);}
 public static void main(String[] x)throws Exception{
 JSONObject j=new JSONObject().put("ok",true).put("date","2026-12-25").put("computerSeconds",7200).put("phoneOverlapSeconds",1200).put("coverageSeconds",7200).put("phoneObservedSeconds",1200).put("light",new JSONArray().put(new JSONObject().put("minute",0).put("samples",1).put("lux",0)).put(new JSONObject().put("minute",5).put("samples",3).put("lux",400)).put(new JSONObject().put("minute",15).put("samples",1).put("lux",300))).put("hours",new JSONArray().put(new JSONObject().put("hour",8).put("computerSeconds",3600).put("phoneOverlapSeconds",1200)).put(new JSONObject().put("hour",9).put("computerSeconds",0).put("phoneOverlapSeconds",0)));
 DailyStats d=new DailyStats(j);check(StatsVisual.average(d)==300);check(StatsVisual.average(null)==null);check(StatsVisual.pointAt(d.light,0).lux==0);check(StatsVisual.pointAt(d.light,10)==null);check(DailyStats.consecutive(d.light.get(0),d.light.get(1)));check(!DailyStats.consecutive(d.light.get(1),d.light.get(2)));check(StatsVisual.ceiling(d.light)==500);check(StatsVisual.hourDetail(d,8).contains("0h 20m"));check(StatsVisual.hourDetail(d,9).contains("覆盖未知"));check(StatsVisual.hourDetail(d,10).contains("覆盖未知"));check(StatsVisual.maxHour(d)==3600);
 j.put("light",new JSONArray());check(StatsVisual.average(new DailyStats(j))==null);j.put("hours",new JSONArray().put(new JSONObject().put("hour",1).put("computerSeconds",7200).put("phoneOverlapSeconds",1200)));check(StatsVisual.maxHour(new DailyStats(j))==7200);
 System.out.println("TOTAL "+n);
 }
}
