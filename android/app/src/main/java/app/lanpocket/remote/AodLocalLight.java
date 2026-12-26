package app.lanpocket.remote;
import android.content.Context;
import android.hardware.*;
import android.os.*;
import java.util.*;
/** A separate foreground-only listener. It does not modify settings or transmit readings. */
final class AodLocalLight implements SensorEventListener {
 final Context context;final SensorManager manager;final Runnable changed;final Handler ui=new Handler(Looper.getMainLooper());
 final Map<Sensor,LightSensors.Channel> registered=new HashMap<>();
 final Map<String,Float> values=new HashMap<>();final Map<String,Long> times=new HashMap<>();
 List<LightSensors.Channel> channels=Collections.emptyList();boolean active;long started;boolean retried;
 AodLocalLight(Context c,Runnable onChange){context=c;manager=c.getSystemService(SensorManager.class);changed=onChange;}
 void start(){if(active)return;active=true;started=SystemClock.elapsedRealtime();retried=false;channels=LightSensors.list(context);if(manager==null)return;for(LightSensors.Channel c:channels)if(LightSensors.allowed(context,c))register(c,false);}
 void register(LightSensors.Channel c,boolean stream){
  for(Sensor s:c.alternatives){if(stream&&s.getReportingMode()!=Sensor.REPORTING_MODE_CONTINUOUS)continue;
   try{if(manager.registerListener(this,s,SensorManager.SENSOR_DELAY_NORMAL,ui)){registered.put(s,c);return;}}catch(RuntimeException ignored){}
  }
 }
 void stop(){active=false;if(manager!=null)manager.unregisterListener(this);registered.clear();values.clear();times.clear();channels=Collections.emptyList();}
 @Override public void onAccuracyChanged(Sensor s,int accuracy){}
 @Override public void onSensorChanged(SensorEvent e){if(e==null||e.values==null||e.values.length==0)return;accept(e.sensor,e.values[0],SystemClock.elapsedRealtime());}
 void accept(Sensor s,float v,long now){LightSensors.Channel c=registered.get(s);if(!active||c==null||!LightSensors.allowed(context,c)||!LightRecovery.valid(v))return;values.put(c.id,v);times.put(c.id,now);changed.run();}
 float value(long now){if(!active)return Float.NaN;if(!retried&&now-started>=7000){retried=true;
   for(Map.Entry<Sensor,LightSensors.Channel> x:new ArrayList<>(registered.entrySet()))if(x.getValue().rear&&!values.containsKey(x.getValue().id)){
    manager.unregisterListener(this,x.getKey());registered.remove(x.getKey());register(x.getValue(),true);
   }}
  Map<String,Float> fresh=new HashMap<>(values);
  for(Map.Entry<Sensor,LightSensors.Channel> e:registered.entrySet()){Long at=times.get(e.getValue().id);if(e.getKey().getReportingMode()==Sensor.REPORTING_MODE_CONTINUOUS&&(at==null||now-at>15000))fresh.remove(e.getValue().id);}
  String id=LightSensors.reference(context,channels,fresh,false);Float v=fresh.get(id);return v==null?Float.NaN:v;
 }
}
