package app.lanpocket.remote;
import java.util.*;
/** Display-only summaries, leaving server statistics unchanged. */
final class StatsVisual {
 static Double average(DailyStats day){if(day==null||day.light.isEmpty())return null;double sum=0,weight=0;for(DailyStats.Point x:day.light){sum+=x.lux*x.samples;weight+=x.samples;}return weight>0?sum/weight:null;}
 static String lux(double v){return v<10&&v!=0?String.format(Locale.US,"%.1f",v):String.format(Locale.US,"%,.0f",v);}
 static double ceiling(List<DailyStats.Point> points){double max=10;for(DailyStats.Point x:points)max=Math.max(max,x.lux);double power=Math.pow(10,Math.floor(Math.log10(max)));for(double step:new double[]{1,2,5,10})if(max<=step*power)return step*power;return 10*power;}
 static DailyStats.Point pointAt(List<DailyStats.Point> points,int minute){for(DailyStats.Point p:points)if(p.minute==minute)return p;return null;}
 static DailyStats.Hour hourAt(DailyStats day,int h){if(day==null)return null;for(DailyStats.Hour row:day.hours)if(row.hour==h)return row;return null;}
 static String time(int minute){return String.format(Locale.US,"%02d:%02d",minute/60,minute%60);}
 static int maxHour(DailyStats day){if(day!=null)for(DailyStats.Hour h:day.hours)if(h.computer+(h.idle.available?h.idle.idle:0)>3600)return 7200;return 3600;}
 static String idleDuration(DailyStats day,boolean total){return day==null||!day.idle.available?UiLex.s("未统计"):DailyStats.duration(total?day.idle.total:day.idle.idle);}
 /** The aggregate API has no per-hour coverage. A zero cannot certify that an hour was observed. */
 static String hourDetail(DailyStats day,int h){DailyStats.Hour row=hourAt(day,h);if(row==null||row.computer==0&&!row.idle.available)return time(h*60)+UiLex.s(" · 无活动记录 / 覆盖未知");return time(h*60)+UiLex.s(" · 电脑 ")+DailyStats.duration(row.computer)+UiLex.s(" · 手机重叠 ")+(row.phone>0?DailyStats.duration(row.phone):UiLex.s("无记录"))+UiLex.s(" · 电脑空闲 ")+(row.idle.available?DailyStats.duration(row.idle.idle):UiLex.s("未统计"));}
}
