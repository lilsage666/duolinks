package app.lanpocket.remote;
import android.content.*;
import android.hardware.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Roles are user labels only. Sensor capability comes from Android, not model assumptions. */
final class LightSensors {
 static final ThreadLocal<Boolean> enumerationUnavailable=ThreadLocal.withInitial(()->false);
 static Sensor safeDefault(SensorManager sm,int type){try{return sm==null?null:sm.getDefaultSensor(type);}catch(RuntimeException e){DeviceCompatibility.event("MOTION_ENUM_FAILED");return null;}}
 static List<Sensor> safeList(SensorManager sm,int type){try{List<Sensor> result=sm.getSensorList(type);if(result==null){enumerationUnavailable.set(true);return Collections.emptyList();}return result;}catch(RuntimeException e){enumerationUnavailable.set(true);DeviceCompatibility.event("LIGHT_ENUM_FAILED");return Collections.emptyList();}}
 static final class Channel {
  final Sensor sensor;final String id,name;final boolean rear;final List<Sensor> alternatives;
  Channel(Sensor s,String id){this(s,id,false,Collections.singletonList(s));}
  Channel(Sensor s,String id,boolean rear,List<Sensor> alternatives){sensor=s;this.id=id;this.rear=rear;this.alternatives=alternatives;String n=s.getName()==null?UiLex.s("光照传感器"):s.getName().trim();n=n.replaceAll("[\\r\\n\\u0000]"," ").trim();if(n.isEmpty())n=UiLex.s("光照传感器");name=rear?UiLex.s("后置光感（估算照度）"):n.length()>64?n.substring(0,64):n;}
 }
 static List<Channel> list(Context c){enumerationUnavailable.set(false);try{return listInternal(c);}catch(RuntimeException e){enumerationUnavailable.set(true);DeviceCompatibility.event("LIGHT_ENUM_FAILED");return Collections.emptyList();}}
 static List<Channel> listInternal(Context c){
  SensorManager sm=(SensorManager)c.getSystemService(Context.SENSOR_SERVICE);List<Channel> out=new ArrayList<>();if(sm==null){enumerationUnavailable.set(true);return out;}
  List<Sensor> src=new ArrayList<>(safeList(sm,Sensor.TYPE_LIGHT));
  Sensor def=safeDefault(sm,Sensor.TYPE_LIGHT);if(def!=null&&src.remove(def))src.add(0,def);
  Map<String,Integer> counts=new HashMap<>();Map<String,Channel> physical=new LinkedHashMap<>();
  String previous=prefs(c).getString("primary","");
  for(Sensor s:src){String desc=s.getName()+"|"+s.getVendor()+"|"+s.getVersion()+"|"+s.getStringType();
   int ordinal=counts.getOrDefault(desc,0);counts.put(desc,ordinal+1);
   Channel ch=new Channel(s,stable(desc+"|"+ordinal));
   String family=(s.getName()+"").toLowerCase(Locale.ROOT).replaceAll("(?i)[\\s_-]*(non[\\s_-]*wake[\\s_-]*up|wake[\\s_-]*up|non[\\s_-]*wake|wake)([\\s_-]*sensor)?$","").trim()+"|"+s.getVendor()+"|"+s.getVersion();
   Channel old=physical.get(family);
   // Only deduplicate matching physical labels when wake flags differ.
   if(old!=null&&old.sensor.isWakeUpSensor()!=s.isWakeUpSensor()){
    Channel preferred=old.sensor.isWakeUpSensor()?ch:old;
    // Preserve an explicitly chosen legacy ID and role, not the duplicate's hardware instance.
    String keep=previous.equals(ch.id)?ch.id:previous.equals(old.id)?old.id:preferred.id;
    physical.put(family,new Channel(preferred.sensor,keep));
   }else if(old==null)physical.put(family,ch);else physical.put(family+"|"+ordinal+"|"+ch.id,ch);
  }
  List<Sensor> rear=new ArrayList<>();
  for(Sensor s:safeList(sm,Sensor.TYPE_ALL))if(rearRank(s)<100)rear.add(s);
  rear.sort(Comparator.comparingInt(LightSensors::rearRank));
  for(Channel x:physical.values())if(out.size()<(rear.isEmpty()?4:3))out.add(x);
  if(!rear.isEmpty())out.add(new Channel(rear.get(0),stable("xiaomi|rear|ambient"),true,Collections.unmodifiableList(rear)));
  return out;
 }
 static int rearRank(Sensor s){
  if(s==null||s.getType()<Sensor.TYPE_DEVICE_PRIVATE_BASE)return 100;
  String type=(s.getStringType()+"").trim().toLowerCase(Locale.ROOT);
  boolean direct=type.equals("xiaomi.sensor.back_lux")||type.equals("xiaomi.sensor.back lux");
  boolean stream=type.equals("xiaomi.sensor.back_lux_strm")||type.equals("xiaomi.sensor.back lux strm");
  if(!direct&&!stream)return 100;
  if(s.getReportingMode()!=Sensor.REPORTING_MODE_ON_CHANGE&&s.getReportingMode()!=Sensor.REPORTING_MODE_CONTINUOUS)return 100;
  return (direct?0:2)+(s.isWakeUpSensor()?10:0);
 }
 static boolean rearId(String id){return stable("xiaomi|rear|ambient").equals(id);}
 static boolean rearEnabled(Context c){return prefs(c).getBoolean("rear_estimate_enabled",false);}
 static boolean allowed(Context c,Channel ch){return !ch.rear||rearEnabled(c);}
 static void enableRear(Context c,boolean enabled){SharedPreferences p=prefs(c);SharedPreferences.Editor edit=p.edit().putBoolean("rear_estimate_enabled",enabled);if(!enabled&&rearId(p.getString("primary","")))edit.remove("primary");edit.apply();}
 static String readingRole(Context c,Channel ch){return ch.rear?"rear":role(c,ch.id);}
 static String fusionMode(Context c){return "primary".equals(prefs(c).getString("fusion_mode","max"))?"primary":"max";}
 static void setFusionMode(Context c,String mode){if(mode.equals("max")||mode.equals("primary"))prefs(c).edit().putString("fusion_mode",mode).apply();}
 /** max only from authorized actual independent exposed channels; calibration and explicit primary stay single. */
 static String reference(Context c,List<Channel> all,Map<String,Float> readings,boolean calibration){
  if(calibration||"primary".equals(fusionMode(c)))return availablePrimary(c,all,readings,calibration);
  String best="";float value=-1;
  for(Channel ch:all){Float v=readings.get(ch.id);if(!allowed(c,ch)||v==null||!LightRecovery.valid(v))continue;if(best.isEmpty()||v>value){best=ch.id;value=v;}}
  return best;
 }
 static String effectiveMode(Context c,List<Channel> all,Map<String,Float> readings,boolean calibration){
  return calibration||"primary".equals(fusionMode(c))?"primary":"max";
 }
 static String availablePrimary(Context c,List<Channel> all,Map<String,Float> readings,boolean strict){
  String preferred=primary(c,all);
  if(readings.containsKey(preferred)&&LightRecovery.valid(readings.get(preferred)))return preferred;
  if(strict&&!preferred.isEmpty())return "";
  for(Channel ch:all)if(!ch.rear&&readings.containsKey(ch.id)&&LightRecovery.valid(readings.get(ch.id)))return ch.id;
  for(Channel ch:all)if(allowed(c,ch)&&readings.containsKey(ch.id)&&LightRecovery.valid(readings.get(ch.id)))return ch.id;
  return "";
 }
 static String stable(String s){try{byte[] h=MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder("light-");for(int i=0;i<7;i++)b.append(String.format(Locale.US,"%02x",h[i]&255));return b.toString();}catch(Exception e){throw new IllegalStateException(e);}}
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("light_v5",Context.MODE_PRIVATE);}
 static String role(Context c,String id){String x=prefs(c).getString("role."+id,"unknown");return x.equals("front")||x.equals("rear")?x:"unknown";}
 static void role(Context c,String id,String role){if(role.equals("front")||role.equals("rear")||role.equals("unknown"))prefs(c).edit().putString("role."+id,role).apply();}
 static String roomId(Context c,List<Channel> all){String v=prefs(c).getString("primary","");for(Channel x:all)if(x.id.equals(v)&&allowed(c,x))return v;return "";}
 static String primary(Context c,List<Channel> all){String v=roomId(c,all);if(!v.isEmpty())return v;for(Channel x:all)if(!x.rear)return x.id;for(Channel x:all)if(allowed(c,x))return x.id;return "";}
}
