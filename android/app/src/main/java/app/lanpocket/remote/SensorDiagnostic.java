package app.lanpocket.remote;
import java.util.*;
/** Local diagnostic data only; never used as input to light-control protocol or privacy-sensitive sensors. */
final class SensorDiagnostic {
 static final int LIGHT=5,PRIVATE_BASE=65536,ON_CHANGE=1,CONTINUOUS=0,ONE_SHOT=2,SPECIAL=3;
 static final int MAX_COMPONENTS=16,MAX_EVENTS=64;
 static final String[] LABELS={"无遮挡","正面遮挡","背面遮挡"};
 static String clean(String s){if(s==null)return "—";s=s.replaceAll("[\\p{Cntrl}\\u2028\\u2029]"," ").trim();return s.isEmpty()?"—":s.length()>160?s.substring(0,160):s;}
 static final class Meta{
  final String name,vendor,stringType;final int type,id,version,mode;final boolean wake,dynamic;final String candidate;
  Meta(String name,String vendor,String stringType,int type,int id,int version,int mode,boolean wake,boolean dynamic){this.name=clean(name);this.vendor=clean(vendor);this.stringType=clean(stringType);this.type=type;this.id=id;this.version=version;this.mode=mode;this.wake=wake;this.dynamic=dynamic;this.candidate=classify(type,this.name,this.stringType);}
  String modeLabel(){switch(mode){case CONTINUOUS:return UiLex.s("连续");case ON_CHANGE:return UiLex.s("变化时");case ONE_SHOT:return UiLex.s("一次触发");case SPECIAL:return UiLex.s("特殊");default:return UiLex.s("未知(")+mode+")";}}
  boolean optical(){return !candidate.isEmpty();}boolean standard(){return type==LIGHT;}
  boolean xiaomiBack(){return knownBack(stringType);}
  boolean backStream(){String s=stringType.toLowerCase(Locale.ROOT);return xiaomiBack()&&(s.contains("strm")||s.contains("stream")||s.contains("als_str"));}
  int priority(){return standard()?0:xiaomiBack()&&!wake&&!backStream()?1:xiaomiBack()&&!wake?2:xiaomiBack()?3:wake?5:4;}
  String signature(){String normalized=name.toLowerCase(Locale.ROOT).replaceAll("(?i)(non[- ]?wake(?:up)?|wake[- ]?up|wakeup|wake)"," ").replaceAll("[-_ ]+$","").trim();return type+"|"+normalized+"|"+vendor+"|"+stringType+"|"+version;}
  String detail(){return UiLex.s("名称 ")+name+UiLex.s("\n厂商 ")+vendor+" · type "+type+" · ID "+id+" · v"+version+"\n"+stringType+"\n"+modeLabel()+" · "+(wake?UiLex.s("唤醒型"):UiLex.s("非唤醒型"))+(dynamic?UiLex.s(" · 动态"):"");}
 }
 static boolean knownBack(String identifier){String k=identifier==null?"":identifier.trim().toLowerCase(Locale.ROOT);return k.equals("xiaomi.sensor.back lux")||k.equals("xiaomi.sensor.back lux strm")||k.equals("xiaomi.sensor.back_lux")||k.equals("xiaomi.sensor.back_lux_strm")||k.equals("xiaomi.sensor.lux b")||k.equals("xiaomi.sensor.lux_b")||k.equals("xiaomi.sensor.back_als_str")||k.equals("back_als_str");}
 static String classify(int type,String name,String identifier){
  if(type==LIGHT)return UiLex.s("标准照度 TYPE_LIGHT");
  if(type<PRIVATE_BASE)return "";
  String key=identifier.trim().toLowerCase(Locale.ROOT);
  if(knownBack(key))return key.contains("strm")||key.contains("als_str")?UiLex.s("小米后置光感候选 · 流式替代（原始单位未知）"):UiLex.s("小米后置光感候选 · 原始单位待验证");
  if(key.equals("xiaomi.sensor.back cct")||key.equals("xiaomi.sensor.back_cct"))return UiLex.s("小米后置色温候选 · CCT不是lux");
  if(key.equals("xiaomi.sensor.ambientlight.raw")||key.equals("xiaomi.sensor.ambientlight.factory"))return UiLex.s("小米环境光原始/工厂通道 · 原始单位未知");
  String s=(name+" "+identifier).toLowerCase(Locale.ROOT).replace('_',' ').replace('.',' ').replace('-',' ');
  if(s.matches(".*(camera|microphone|\\bmic\\b|fingerprint|biometric|heart|body|gesture|proximity|accelerometer|gyroscope|magnet|motion|step counter|location|gps|audio|face|iris).*"))return "";
  if(s.matches(".*(flicker|cct|colou?r\\s*temp|colou?r\\s*sensor|optical|illuminance|\\blux\\b|\\bals\\b|ambient\\s*light|light\\s*sensor|rear\\s*light|back\\s*light|front\\s*light|backlight|light\\b).*"))return UiLex.s("厂商光学候选 · 原始值单位未知");
  return "";
 }
 static final class Sample{
  final float[] values;final int dimension;final long at,hardwareTime;
  Sample(float[] raw,long at,long timestamp){dimension=raw==null?0:raw.length;values=raw==null?new float[0]:Arrays.copyOf(raw,Math.min(MAX_COMPONENTS,raw.length));this.at=at;hardwareTime=timestamp;}
  boolean valid(){if(values.length==0)return false;for(float v:values)if(!Float.isFinite(v))return false;return true;}
  String vector(){StringBuilder b=new StringBuilder("[");for(int i=0;i<values.length;i++){if(i>0)b.append(", ");b.append(Float.isFinite(values[i])?String.format(Locale.US,"%.3f",values[i]):UiLex.s("非有限"));}b.append("]");if(dimension>MAX_COMPONENTS)b.append(UiLex.s("（仅前")).append(MAX_COMPONENTS).append(UiLex.s("项）"));return b.toString();}
 }
 static final class Snapshot{
  final Sample value;final int samples;final String note;
  Snapshot(Sample v,int n,String note){value=v;samples=n;this.note=note;}
  String summary(){return value==null?UiLex.s("暂无有效读数"):value.vector()+" · "+note+"（"+samples+UiLex.s("个窗口事件）");}
 }
 static final class Probe{
  final Meta meta; Sample last;long count;String state=UiLex.s("未监听");boolean listening;final Map<Integer,Snapshot> snapshots=new LinkedHashMap<>();final List<Sample> window=new ArrayList<>();
  Probe(Meta m){meta=m;}
  void started(boolean success,String detail){listening=success;state=success?UiLex.s("已注册 · 等待数据"):detail;}
  void stopped(){if(listening){state=last==null?UiLex.s("已停止 · 无数据"):UiLex.s("已停止");listening=false;}window.clear();}
  void event(float[] raw,long at,long ts,boolean capture){if(!listening)return;count++;last=new Sample(raw,at,ts);state=last.valid()?UiLex.s("已注册 · 收到事件"):UiLex.s("已注册 · 无效原始事件");if(capture&&last.valid()){if(window.size()>=MAX_EVENTS)window.remove(0);window.add(last);}}
  void startWindow(){window.clear();}
  void finishWindow(int label,long start){
   if(!listening){snapshots.put(label,new Snapshot(null,0,UiLex.s("未监听")));return;}
   if(!window.isEmpty()){Sample tail=window.get(window.size()-1);float[] median=new float[tail.values.length];boolean consistent=true;for(Sample s:window)if(s.dimension!=tail.dimension){consistent=false;break;}
    if(consistent){for(int i=0;i<median.length;i++){float[] x=new float[window.size()];for(int j=0;j<x.length;j++)x[j]=window.get(j).values[i];Arrays.sort(x);median[i]=x[x.length/2];}Sample m=new Sample(median,tail.at,tail.hardwareTime);if(tail.dimension>MAX_COMPONENTS)m=tail;snapshots.put(label,new Snapshot(m,window.size(),tail.dimension>MAX_COMPONENTS?UiLex.s("截断原始末值"):UiLex.s("稳定窗口逐分量中位数")));}
    else snapshots.put(label,new Snapshot(tail,window.size(),UiLex.s("维度变化，保留末次原始值")));
   }else if(last!=null&&last.valid()&&meta.mode==ON_CHANGE){snapshots.put(label,new Snapshot(last,0,last.at>=start?UiLex.s("仅稳定前事件，窗口无新读数"):UiLex.s("窗口无新事件；沿用最近真实变化值（变化时上报）")));}
   else snapshots.put(label,new Snapshot(null,0,UiLex.s("窗口无新真实数据")));
   window.clear();
  }
  String status(long now){String units=meta.standard()?UiLex.s(" · 首项标准 lx"):UiLex.s(" · 原始单位未知");String old=last==null?"":("\n"+last.vector()+UiLex.s(" · 维度 ")+last.dimension+UiLex.s("\n接收 ")+Math.max(0,now-last.at)+UiLex.s("ms前 · 事件时间戳 ")+last.hardwareTime+"ns");return state+units+UiLex.s(" · 事件 ")+count+old;}
  String comparisons(){StringBuilder out=new StringBuilder();for(int i=0;i<LABELS.length;i++){Snapshot snap=snapshots.get(i);if(snap!=null)out.append("\n").append(UiLex.s(LABELS[i])).append("：").append(snap.summary());}
   Snapshot base=snapshots.get(0);if(base!=null&&base.value!=null){for(int i=1;i<=2;i++){Snapshot s=snapshots.get(i);if(s==null||s.value==null||s.value.dimension!=base.value.dimension)continue;if(s.samples==0||base.samples==0){out.append("\n").append(UiLex.s(LABELS[i])).append(UiLex.s("：仅沿用读数，不推断独立性"));continue;}float[] diff=new float[s.value.values.length];for(int j=0;j<diff.length;j++)diff[j]=s.value.values[j]-base.value.values[j];out.append("\n").append(UiLex.s(LABELS[i])).append(" Δ ").append(new Sample(diff,0,0).vector()).append(meta.standard()?UiLex.s("（首项 lx）"):UiLex.s("（单位未知）"));}}return out.toString();}
 }
 static boolean possibleDuplicate(Meta x,Collection<Meta> all){for(Meta y:all)if(x!=y&&(x.signature().equals(y.signature())&&(x.wake!=y.wake||x.id==y.id)||x.xiaomiBack()&&y.xiaomiBack()))return true;return false;}
 static boolean preferNonWake(Meta x,Collection<Meta> all){if(!x.wake)return false;for(Meta y:all)if(!y.wake&&(x.signature().equals(y.signature())||x.xiaomiBack()&&y.xiaomiBack()&&!x.backStream()&&!y.backStream()))return true;return false;}
}
