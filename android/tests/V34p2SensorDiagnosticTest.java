package app.lanpocket.remote;
import java.util.*;
public class V34p2SensorDiagnosticTest{
 static int n;static void ok(boolean b,String s){if(!b)throw new AssertionError(s);n++;System.out.println("PASS "+s);}
 static SensorDiagnostic.Meta meta(String name,String type,int t,int id,boolean wake,int mode){return new SensorDiagnostic.Meta(name,"Xiaomi",type,t,id,1,mode,wake,false);}
 public static void main(String[]args){
  SensorDiagnostic.Meta std=meta("Light stk3bfx","android.sensor.light",5,1,false,1);ok(std.standard()&&std.optical(),"standard TYPE_LIGHT lx");
  for(String t:new String[]{"Xiaomi.sensor.back lux","Xiaomi.sensor.back lux strm","xiaomi.sensor.lux b","xiaomi.sensor.back_als_str","xiaomi.sensor.back_lux"}){SensorDiagnostic.Meta m=meta("sip1328 back ambient",t,33171001,2,false,1);ok(m.optical()&&m.xiaomiBack()&&!m.standard()&&m.candidate.contains("后置"),"exact Xiaomi back optical private "+t);}
  SensorDiagnostic.Meta strm=meta("sip1328 back ambient stream","Xiaomi.sensor.back lux strm",33171002,3,false,0);ok(strm.backStream()&&strm.priority()==2,"stream treated alternate candidate");
  SensorDiagnostic.Meta first=meta("sip1328 back ambient","Xiaomi.sensor.back lux",33171001,2,false,1),wake=meta("sip1328 back ambient","Xiaomi.sensor.back lux",33171001,4,true,1);ok(first.priority()<strm.priority()&&strm.priority()<wake.priority(),"nonwake normal first before stream and wake");
  List<SensorDiagnostic.Meta> all=Arrays.asList(first,wake,strm);ok(SensorDiagnostic.possibleDuplicate(first,all)&&SensorDiagnostic.possibleDuplicate(strm,all)&&SensorDiagnostic.preferNonWake(wake,all),"wakeup and stream same-family no claim physical");ok(!SensorDiagnostic.preferNonWake(first,all),"nonwake not skipped");
  SensorDiagnostic.Meta cct=meta("back color","Xiaomi.sensor.back cct",33171004,5,false,1);ok(cct.optical()&&!cct.xiaomiBack()&&cct.candidate.contains("不是lux"),"CCT not back lux");
  ok(meta("ALS","Xiaomi.sensor.ambientlight.raw",33171003,5,false,0).optical(),"private ambient raw discoverable");
  ok(meta("flicker","vendor.optical.flicker",33171005,6,false,0).optical(),"flicker candidate not standard");
  for(String t:new String[]{"vendor.optical.camera","vendor.light.gesture","vendor.mic.optical","vendor.proximity.light","vendor.heart.light"})ok(!meta("sensor",t,33001000,8,false,0).optical(),"exclude "+t);
  ok(!meta("Ambient temperature","android.sensor.ambient_temperature",13,5,false,1).optical(),"ambient temperature not optical");
  SensorDiagnostic.Probe p=new SensorDiagnostic.Probe(first);p.event(new float[]{123},100,1000,true);ok(p.count==0&&p.last==null,"not registered no event data");p.started(false,"系统权限拒绝");ok(!p.listening&&p.status(101).contains("权限"),"permission refusal represented, no fake");
  p.started(true,"");p.startWindow();p.event(new float[]{10,20,30},200,1000,true);p.event(new float[]{20,40,60},220,1200,true);p.event(new float[]{12,25,35},230,1250,true);p.finishWindow(0,100);ok(p.count==3&&p.last.dimension==3&&p.status(250).contains("单位未知"),"raw vector all dimensions and unknown units");
  ok(p.snapshots.get(0).value.values[0]==12&&p.snapshots.get(0).samples==3,"median real baseline window");p.startWindow();p.event(new float[]{2,3,4},500,2000,true);p.finishWindow(2,450);ok(p.comparisons().contains("背面遮挡 Δ")&&p.comparisons().contains("-10.000"),"rear cover compared to baseline without semantic inference");
  p.startWindow();p.finishWindow(1,800);ok(p.snapshots.get(1).samples==0&&p.comparisons().contains("不推断独立性"),"on-change stable reuses genuine read, no independence claim");
  SensorDiagnostic.Probe continuous=new SensorDiagnostic.Probe(strm);continuous.started(true,"");continuous.finishWindow(1,500);ok(continuous.snapshots.get(1).value==null,"continuous no events = missing");
  SensorDiagnostic.Probe raw=new SensorDiagnostic.Probe(strm);raw.started(true,"");raw.event(new float[24],100,3000,true);ok(raw.last.dimension==24&&raw.last.values.length==16&&raw.last.vector().contains("仅前16"),"raw dimension preserved and bounded display");
  raw.event(new float[]{Float.NaN},200,3001,true);ok(raw.status(201).contains("无效")&&!raw.last.valid(),"nonfinite marked not accepted as measurement");
  p.stopped();long count=p.count;p.event(new float[]{999},900,0,true);ok(p.count==count&&!p.listening,"stop ignores subsequent event");
  ok(!SensorDiagnostic.clean("name\nprivate\r").contains("\n"),"metadata single line sanitized");System.out.println("TOTAL "+n+" PASS");
 }
}
