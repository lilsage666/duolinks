package app.lanpocket.remote;
import android.content.Context;import android.graphics.*;import android.view.*;import java.util.*;
final class DayUsageChart extends View {
 final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final int text,grid,blue,amber,purple;DailyStats day;int selected=-1;java.util.function.Consumer<String> selection;float left,right,top,bottom;
 DayUsageChart(Context c,boolean dark){super(c);SkinPalette s=SkinPalette.active(c);text=s!=null?s.muted:dark?0xffc5c7cc:0xff62656b;grid=s!=null?s.line:dark?0xff41444a:0xffe0e2e5;blue=s!=null?s.accent:dark?0xff8cafd3:0xff617b9d;amber=dark?0xffe9ab67:0xffd28c42;purple=dark?0xffc4b1e5:0xff8d79bc;}
 void onSelect(java.util.function.Consumer<String> fn){selection=fn;}
 void show(DailyStats next){if(day==next)return;if(day==null||next==null||!day.date.equals(next.date))selected=-1;day=next;detail();invalidate();}
 void detail(){String value=selected<0?(day==null||day.hours.isEmpty()?UiLex.s("暂无活动记录"):UiLex.s("按小时统计 · 手机重叠属于电脑使用时间")):StatsVisual.hourDetail(day,selected);setContentDescription(value+UiLex.s("；空心柱表示无活动记录、覆盖未知"));if(selection!=null)selection.accept(value);}
 @Override protected void onDraw(Canvas c){super.onDraw(c);float d=getResources().getDisplayMetrics().density;left=28*d;right=getWidth()-8*d;top=12*d;bottom=getHeight()-28*d;if(right<=left||bottom<=top)return;int max=StatsVisual.maxHour(day);
 p.setTypeface(Typeface.create("sans-serif-medium",0));p.setTextSize(11*d);p.setStrokeWidth(.65f*d);p.setStyle(Paint.Style.FILL);for(int i=0;i<=2;i++){float y=bottom-(bottom-top)*i/2f;p.setColor(grid);c.drawLine(left,y,right,y,p);p.setColor(text);p.setTextAlign(Paint.Align.RIGHT);c.drawText(String.valueOf(max*i/120),left-5*d,y+4*d,p);}
 int n=getWidth()/d<290?2:4;for(int i=0;i<=n;i++){float x=left+(right-left)*i/n;p.setColor(text);p.setTextAlign(i==0?Paint.Align.LEFT:i==n?Paint.Align.RIGHT:Paint.Align.CENTER);c.drawText(String.format(Locale.US,"%02d",i*24/n),x,bottom+18*d,p);}
 float slot=(right-left)/24f,bar=Math.max(2*d,slot*.65f),radius=Math.min(2.5f*d,bar*.5f);
 for(int i=0;i<24;i++){float x=left+(i+.5f)*slot;DailyStats.Hour h=StatsVisual.hourAt(day,i);if(h==null||h.computer==0&&!h.idle.available){p.setColor(grid);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.8f*d);c.drawRoundRect(x-bar/2,bottom-5*d,x+bar/2,bottom,radius,radius,p);p.setStyle(Paint.Style.FILL);continue;}float height=(bottom-top)*h.computer/max;if(h.computer>0){p.setColor(blue);c.drawRoundRect(x-bar/2,bottom-height,x+bar/2,bottom,radius,radius,p);}if(h.phone>0){float phone=(bottom-top)*h.phone/max;p.setColor(amber);c.drawRoundRect(x-bar/2,bottom-phone,x+bar/2,bottom,radius,radius,p);}if(h.idle.available&&h.idle.idle>0){float idle=(bottom-top)*h.idle.idle/max;p.setColor(purple);c.drawRoundRect(x-bar/2,bottom-height-idle,x+bar/2,bottom-height,radius,radius,p);}}
 if(selected>=0){float x=left+(selected+.5f)*slot;p.setColor(text);p.setStrokeWidth(d);p.setStyle(Paint.Style.STROKE);c.drawRoundRect(x-slot/2,top,x+slot/2,bottom+3*d,3*d,3*d,p);p.setStyle(Paint.Style.FILL);}
 }
 @Override public boolean onTouchEvent(MotionEvent e){if(day==null||right<=left)return false;if(e.getAction()==MotionEvent.ACTION_DOWN)return true;if(e.getAction()==MotionEvent.ACTION_UP){selected=Math.max(0,Math.min(23,(int)((e.getX()-left)/(right-left)*24)));detail();invalidate();performClick();return true;}return true;}
 @Override public boolean performClick(){super.performClick();return true;}
}
