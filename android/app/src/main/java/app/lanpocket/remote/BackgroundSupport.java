package app.lanpocket.remote;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.Toast;
import android.os.Build;
import org.json.JSONObject;

/** Status and standard Android settings; never modifies system settings. */
final class BackgroundSupport {
 static String tr(String zh,String en){return UiLex.english?en:zh;}
 static boolean batteryUnrestricted(Context c){PowerManager pm=c.getSystemService(PowerManager.class);return pm!=null&&pm.isIgnoringBatteryOptimizations(c.getPackageName());}
 static boolean notificationsAllowed(Context c){
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  if(nm==null||!nm.areNotificationsEnabled())return false;
  if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return false;
  NotificationChannel channel=nm.getNotificationChannel("ambient_v1");return channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
 }
 static Intent details(Context c){return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+c.getPackageName()));}
 static Intent battery(){return new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);}
 static Intent notifications(Context c){return new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.getPackageName());}
 static boolean launch(Activity a,Intent intent){try{a.startActivity(intent);return true;}catch(ActivityNotFoundException|SecurityException ex){return false;}}
 static void open(Activity a,Intent target){if(!launch(a,target)&&!launch(a,details(a)))Toast.makeText(a,tr("请在系统设置中打开 duolinks 应用详情。","Open duolinks in Android Settings."),Toast.LENGTH_LONG).show();}
 static boolean desired(Context c){return SyncIntent.lux(c)||SyncIntent.presence(c)||SyncIntent.stats(c);}
 static boolean verified(LanApi.Config c,JSONObject j){JSONObject d=j==null?null:j.optJSONObject("deviceV91");return c!=null&&c.secure()&&j!=null&&j.optBoolean("ok")&&d!=null&&c.deviceId.equals(d.optString("id"));}
 static long retryMillis(int fails){return Math.min(30_000L,2000L<<Math.min(4,Math.max(0,fails)));}
 private BackgroundSupport(){}
}
