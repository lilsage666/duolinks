package app.lanpocket.remote;

import android.content.*;
import android.hardware.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import java.io.IOException;

/** Single explicit measurement. No background lifecycle or fabricated sample. */
final class OneShotLight {
 static List<LightProtocol.Reading> capture(Context c,BooleanSupplier canceled)throws Exception{
  SensorManager manager=c.getSystemService(SensorManager.class);List<LightSensors.Channel> channels=LightSensors.list(c);
  if(manager==null||channels.isEmpty())throw new IOException(UiLex.s("手机没有可读取的光感"));
  String desired=LightSensors.primary(c,channels);if(desired.isEmpty())throw new IOException(UiLex.s("请先选择有效光感"));
  HandlerThread thread=new HandlerThread("duolinks-one-shot");thread.start();Handler handler=new Handler(thread.getLooper());
  Map<Sensor,LightSensors.Channel> map=new ConcurrentHashMap<>();Map<String,Float> values=new ConcurrentHashMap<>();Set<String> registered=new HashSet<>();
  SensorEventListener listener=new SensorEventListener(){@Override public void onSensorChanged(SensorEvent e){LightSensors.Channel ch=map.get(e.sensor);if(ch!=null&&e.values.length>0&&LightRecovery.valid(e.values[0]))values.put(ch.id,e.values[0]);}@Override public void onAccuracyChanged(Sensor s,int a){}};
  try{
   for(LightSensors.Channel ch:channels){if(!LightSensors.allowed(c,ch))continue;for(Sensor sensor:ch.alternatives){map.put(sensor,ch);try{if(manager.registerListener(listener,sensor,SensorManager.SENSOR_DELAY_NORMAL,handler)){registered.add(ch.id);break;}}catch(RuntimeException ignored){}map.remove(sensor);}}
   boolean dual="max".equals(LightSensors.fusionMode(c));if(registered.isEmpty()||!dual&&!registered.contains(desired))throw new IOException(UiLex.s("主传感器无法读取，请选择其他传感器或锁定当前亮度"));
   long stop=SystemClock.elapsedRealtime()+2800;
   // Time is monotonic; sleeps are short so navigation cancellation takes effect promptly.
   while(SystemClock.elapsedRealtime()<stop){if(canceled.getAsBoolean())throw new IOException(UiLex.s("测光已取消"));if(values.keySet().containsAll(registered))break;Thread.sleep(50);}
   // A rear on-change source can fail while its same-chip stream is exposed.
   String rearId=LightSensors.stable("xiaomi|rear|ambient");if(!values.containsKey(rearId)&&(dual||LightSensors.rearId(desired))&&LightSensors.rearEnabled(c)){
    LightSensors.Channel rear=null;for(LightSensors.Channel ch:channels)if(ch.rear)rear=ch;
    if(rear!=null){for(Sensor sensor:new ArrayList<>(map.keySet()))if(map.get(sensor).rear){manager.unregisterListener(listener,sensor);map.remove(sensor);}
     for(Sensor sensor:rear.alternatives)if(LightSensors.rearRank(sensor)==2){map.put(sensor,rear);try{if(manager.registerListener(listener,sensor,SensorManager.SENSOR_DELAY_NORMAL,handler))break;}catch(RuntimeException ignored){}map.remove(sensor);}
     stop=SystemClock.elapsedRealtime()+1800;while(SystemClock.elapsedRealtime()<stop&&!values.containsKey(rearId)){if(canceled.getAsBoolean())throw new IOException(UiLex.s("测光已取消"));Thread.sleep(50);}
    }
   }
   if(canceled.getAsBoolean())throw new IOException(UiLex.s("测光已取消"));
   String reference=LightSensors.reference(c,channels,values,!dual);if(reference.isEmpty())throw new IOException(UiLex.s("没有可用参考照度，请锁定当前亮度或检查光感设置"));
   List<LightProtocol.Reading> result=new ArrayList<>();for(LightSensors.Channel ch:channels){Float v=values.get(ch.id);if(v==null||!LightSensors.allowed(c,ch))continue;LightProtocol.Reading r=new LightProtocol.Reading(ch.id,ch.name,v,LightSensors.readingRole(c,ch),ch.rear);if(ch.id.equals(reference))result.add(0,r);else result.add(r);}
   return result;
  }finally{manager.unregisterListener(listener);thread.quitSafely();}
 }
 static void submit(Context c,LanApi api,BooleanSupplier canceled)throws Exception{
  if(canceled.getAsBoolean()||LuxService.diagnosticPaused()||LuxService.covering()||LuxService.calibrating)throw new IOException(UiLex.s("当前测试中，请先完成校准或诊断"));
  if(LuxService.running){
   long before=LuxService.lastAck,stop=SystemClock.elapsedRealtime()+6000;LuxService.retryNetwork();
   while(SystemClock.elapsedRealtime()<stop){if(canceled.getAsBoolean()||!LuxService.running||LuxService.diagnosticPaused()||LuxService.covering()||LuxService.calibrating)throw new IOException(UiLex.s("测光已取消或同步已停止"));if(LuxService.lastAck>before&&LightRecovery.valid(LuxService.lastLux)&&!LuxService.rearFallback)return;Thread.sleep(50);}
   throw new IOException(UiLex.s("未收到有效主光感的新同步确认，请检查光感或锁定当前亮度"));
  }
  List<LightProtocol.Reading> values=capture(c,canceled);if(canceled.getAsBoolean()||LuxService.running||LuxService.diagnosticPaused()||LuxService.covering()||LuxService.calibrating)throw new IOException(UiLex.s("测光状态已经改变，请重试"));
  List<LightSensors.Channel> channels=LightSensors.list(c);String room=LightSensors.roomId(c,channels);String effective=LightSensors.fusionMode(c);if("primary".equals(effective))room=values.get(0).id;else{boolean exists=false;for(LightProtocol.Reading x:values)if(x.id.equals(room))exists=true;if(!exists)room="";}
  // V35 endpoints require the multi-sensor path; no legacy fallback or silent unpaired write.
  api.light(LightProtocol.body(values,room,LuxService.modernFusion?effective:null));
 }
}
