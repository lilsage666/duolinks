package app.lanpocket.remote;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.Vibrator;
import android.app.Activity;
import java.util.*;

/** Capability-only local feedback. Never samples camera/microphone, sensors, usage history or network. */
final class DeviceCompatibility {
 static final int MAX_EVENTS=16;
 static final ArrayDeque<String> events=new ArrayDeque<>();
 static final Map<String,Integer> eventCounts=new HashMap<>();
 static final Map<String,Long> eventTimes=new HashMap<>();
 static final Set<String> CODES=new HashSet<>(Arrays.asList("LIGHT_ENUM_FAILED","MOTION_ENUM_FAILED","LAMP_UNAVAILABLE","BACKGROUND_INACTIVE","NOTIFICATION_BLOCKED","PAIR_REAUTH","LIGHT_NOT_OBSERVED","SAF_UNAVAILABLE","SAVE_FAILED","CAMERA_PERMISSION_DENIED","NO_CAMERA","MIC_PERMISSION_DENIED","SERVICE_STARTED","SERVICE_STOPPED","NETWORK_LOST","NETWORK_CHANGED","ROUTE_CHANGED","STATUS_RECOVERED","LIGHT_RECOVERED"));
 static {for(String channel:Arrays.asList("STATUS_","LIGHT_"))for(LinkHealth.Code code:LinkHealth.Code.values())CODES.add(channel+code.name());}
 static synchronized void event(String code){if(!CODES.contains(code))return;eventCounts.put(code,Math.min(9999,eventCounts.getOrDefault(code,0)+1));eventTimes.put(code,android.os.SystemClock.elapsedRealtime());if(code.equals(events.peekLast()))return;if(events.size()>=MAX_EVENTS)events.removeFirst();events.addLast(code);}
 static synchronized String recentEvents(){if(events.isEmpty())return "none";long now=android.os.SystemClock.elapsedRealtime();ArrayList<String> out=new ArrayList<>();for(String code:events)out.add(code+" ("+eventCounts.get(code)+", "+LinkHealth.age(eventTimes.get(code),now)+")");return String.join(", ",out);}
 static String tr(String zh,String en){return UiLex.english?en:zh;}
 /** Hardware manufacturer/model only; remove arbitrary punctuation, controls and likely address-like strings. */
 static String modelPart(String s){if(s==null)return "unknown";s=s.replaceAll("[^\\p{L}\\p{N} _+()-]"," ").trim().replaceAll(" +"," ");return s.isEmpty()?"unknown":s.substring(0,Math.min(48,s.length()));}
 static String yes(boolean value){return value?"yes":"no";}
 static String permission(Context c,String name){return c.checkSelfPermission(name)==PackageManager.PERMISSION_GRANTED?"granted":"denied";}
 static String feature(Context c,String name){try{return c.getPackageManager().hasSystemFeature(name)?"present":"absent";}catch(RuntimeException e){return "unknown";}}
 static String sensor(Context c,int type){try{SensorManager sm=c.getSystemService(SensorManager.class);return sm==null?"unknown":sm.getDefaultSensor(type)!=null?"present":"absent";}catch(RuntimeException e){event("MOTION_ENUM_FAILED");return "unavailable";}}
 static String reading(float v,boolean active){if(!active)return "inactive";return LightRecovery.valid(v)?v==0?"zero_observed":"positive_observed":"awaiting_sample";}
 static String connection(Context c){if(Pair.authRequired(c))return "reauth_required";try{return Pair.read(c).secure()?"pinned_tls":"legacy_http";}catch(Exception e){return Pair.prefs(c).contains("enc")?"unavailable":"unpaired";}}
 static String size(int dp){return dp<600?"compact":dp<840?"medium":"expanded";}
 static final class Snapshot {
  final LinkedHashMap<String,String> lines=new LinkedHashMap<>();
  void set(String key,String value){lines.put(key,value);}
  String report(){StringBuilder s=new StringBuilder("duolinks compatibility report / 0.91.0\n");s.append("generated_utc_hour: ").append(java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.HOURS)).append('\n');for(Map.Entry<String,String> e:lines.entrySet())s.append(e.getKey()).append(": ").append(e.getValue()).append('\n');return s.toString();}
 }
 static Snapshot snapshot(MainActivity a){
  Snapshot x=new Snapshot();Configuration config=a.getResources().getConfiguration();
  x.set("device",modelPart(Build.MANUFACTURER)+" "+modelPart(Build.MODEL));x.set("android",Integer.toString(Build.VERSION.SDK_INT));x.set("window",config.screenWidthDp+"x"+config.screenHeightDp+" dp / "+size(config.screenWidthDp));x.set("font_scale",String.format(Locale.US,"%.2f",config.fontScale));
  int standard=0;boolean rear=false;boolean enumOK=true;try{for(LightSensors.Channel ch:LightSensors.list(a)){if(ch.rear)rear=true;else standard++;}enumOK=!LightSensors.enumerationUnavailable.get();}catch(RuntimeException e){enumOK=false;event("LIGHT_ENUM_FAILED");}
  x.set("standard_light_channels",enumOK?Integer.toString(standard):"unavailable");x.set("rear_light_candidate",enumOK?(rear?"estimated_candidate":"not_exposed"):"unknown");x.set("rear_opt_in",yes(LightSensors.rearEnabled(a)));x.set("light_sample",reading(LuxService.lastLux,LuxService.running));
  x.set("accelerometer",sensor(a,Sensor.TYPE_ACCELEROMETER));x.set("nfc",feature(a,PackageManager.FEATURE_NFC));x.set("camera",feature(a,PackageManager.FEATURE_CAMERA_ANY));x.set("camera_permission",permission(a,Manifest.permission.CAMERA));x.set("microphone",feature(a,PackageManager.FEATURE_MICROPHONE));x.set("mic_permission",permission(a,Manifest.permission.RECORD_AUDIO));
  try{Vibrator v=a.getSystemService(Vibrator.class);x.set("vibration",v==null?"unknown":v.hasVibrator()?"present":"absent");x.set("amplitude_control",v==null?"unknown":yes(v.hasVibrator()&&v.hasAmplitudeControl()));}catch(RuntimeException e){x.set("vibration","unknown");x.set("amplitude_control","unknown");}
  LampViewer lamp=a.lamp!=null?a.lamp:a.ambientViewer!=null?a.ambientViewer:a.parkedLamp;x.set("lamp_renderer",lamp==null?"not_tested":lamp.renderReady()?"ready":"not_confirmed");
  PowerManager p=a.getSystemService(PowerManager.class);x.set("power_saver",p==null?"unknown":yes(p.isPowerSaveMode()));x.set("aod",yes(a.aod));x.set("battery_optimization_exempt",yes(BackgroundSupport.batteryUnrestricted(a)));x.set("notification_allowed",yes(BackgroundSupport.notificationsAllowed(a)));x.set("background_service",LuxService.current==null?"inactive":LuxService.restoring?"recovering":"running");
  x.set("connection",connection(a));x.set("pc_session",a.online&&a.lastStatusAck>0&&android.os.SystemClock.elapsedRealtime()-a.lastStatusAck<12000?"recently_confirmed":"unconfirmed");
  long now=android.os.SystemClock.elapsedRealtime();x.set("status_failure",a.statusHealth.reason());x.set("status_failures",Integer.toString(a.statusHealth.failures()));x.set("status_ack_age",LinkHealth.age(a.lastStatusAck,now));x.set("light_failure",LuxService.lightHealth.reason());x.set("light_failures",Integer.toString(LuxService.lightHealth.failures()));x.set("light_ack_age",LinkHealth.age(LuxService.lastAck,now));x.set("light_worker_age",LinkHealth.age(LuxService.lastWorker,now));
  x.set("pc_display_compatibility","check_on_pc");x.set("oem_autostart_and_task_lock","manual_check");
  x.set("events",recentEvents());return x;
 }
 static String human(Snapshot s){
  Map<String,String> a=s.lines;StringBuilder out=new StringBuilder();
  out.append(a.get("device")).append(" · Android API ").append(a.get("android")).append('\n').append(a.get("window")).append("\n\n");
  out.append(tr("光照","Light sensing")).append(" · ").append(a.get("standard_light_channels")).append(tr(" 路标准通道"," standard channels")).append('\n').append(tr("后置光感","Rear light")).append(" · ").append(label(a.get("rear_light_candidate"))).append('\n').append(tr("照度读取","Light reading")).append(" · ").append(label(a.get("light_sample"))).append("\n\n");
  out.append(tr("加速度传感器","Accelerometer")).append(" · ").append(label(a.get("accelerometer"))).append('\n').append("NFC · ").append(label(a.get("nfc"))).append('\n').append(tr("摄像头","Camera")).append(" · ").append(label(a.get("camera"))).append(" / ").append(label(a.get("camera_permission"))).append('\n').append(tr("麦克风","Microphone")).append(" · ").append(label(a.get("microphone"))).append(" / ").append(label(a.get("mic_permission"))).append('\n').append(tr("震动","Haptics")).append(" · ").append(label(a.get("vibration"))).append('\n').append(tr("震动强度控制","Amplitude control")).append(" · ").append(label(a.get("amplitude_control"))).append("\n\n");
  out.append(tr("三维台灯","3D lamp")).append(" · ").append(label(a.get("lamp_renderer"))).append('\n').append(tr("常亮","Always-on")).append(" · ").append(label(a.get("aod"))).append('\n').append(tr("省电模式","Battery saver")).append(" · ").append(label(a.get("power_saver"))).append('\n').append(tr("后台服务","Background service")).append(" · ").append(label(a.get("background_service"))).append('\n').append(tr("通知","Notifications")).append(" · ").append(label(a.get("notification_allowed"))).append('\n').append(tr("系统电池优化豁免","Battery optimization exemption")).append(" · ").append(label(a.get("battery_optimization_exempt"))).append('\n').append(tr("连接","Connection")).append(" · ").append(label(a.get("connection"))).append("\n\n");
  out.append(tr("显示器/HDR 状态在电脑端检查。厂商后台自启动、任务锁定需手动确认。","Check display/HDR on PC. OEM autostart and task locking require manual verification."));
  return out.toString();
 }
 static String label(String key){if(key==null)return tr("未知","Unknown");switch(key){case "yes":case "present":case "granted":case "ready":return tr("可用","Available");case "no":return tr("关闭或不支持","Off or unsupported");case "absent":return tr("未提供","Not exposed");case "denied":return tr("未授权","Not granted");case "estimated_candidate":return tr("估算通道，需确认","Estimated channel; verify");case "not_exposed":return tr("未公开","Not exposed");case "inactive":return tr("未运行","Inactive");case "running":return tr("运行中","Running");case "recovering":return tr("恢复中","Recovering");case "unpaired":return tr("未配对","Not paired");case "pinned_tls":return tr("固定证书 TLS","Pinned TLS");case "legacy_http":return tr("旧版 HTTP","Legacy HTTP");case "reauth_required":return tr("需重新授权","Reauthorization required");case "zero_observed":return tr("已收到零照度读数","Zero reading observed");case "positive_observed":return tr("已收到有效读数","Reading observed");case "awaiting_sample":return tr("等待有效读数","Awaiting valid reading");case "not_tested":case "not_confirmed":return tr("待确认","Not confirmed");default:return tr("未知或不可用","Unknown or unavailable");}}
 static Intent saveIntent(){return new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"duolinks-compatibility.txt");}
 static Intent shareIntent(String report){return Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report),tr("分享诊断报告","Share diagnostic report"));}
}
