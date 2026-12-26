package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.os.*;import android.hardware.*;import android.widget.*;import java.net.*;import java.io.*;import java.util.*;import java.util.concurrent.*;import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w390dp-h844dp-notnight-mdpi",application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V40NativeRestoreAuth{
 public static class Fake extends MainActivity{
  static volatile boolean serverAllows=true;static volatile boolean serverStats=true;final List<String> requests=Collections.synchronizedList(new ArrayList<>()),starts=new ArrayList<>();
  @Override LanApi.Config stateConfig(){return new LanApi.Config("192.168.1.5",8765,"test-only-restart-token");}
  @Override LanApi.Config statsConfig(){return stateConfig();}
  @Override LanApi stateApi(LanApi.Config cfg){return new LanApi(cfg,u->new HttpURLConnection(u){public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}public int getResponseCode(){requests.add(u.getPath());return 200;}public InputStream getInputStream(){try{JSONObject j=new JSONObject().put("ok",true);switch(u.getPath()){
   case "/v1/status":j.put("remoteEnabled",serverAllows).put("voiceReady",serverAllows).put("followForeground",true).put("presenceBackgroundOnly",true).put("presence",new JSONObject().put("enabled",true));j.put("light",new JSONObject().put("manualEnabled",serverAllows).put("manualSupported",true).put("actual",61).put("calibrating",false).put("recovering",false));j.put("stats",new JSONObject().put("enabled",true).put("remoteEnabled",serverStats&&serverAllows));break;
   case "/v5/workbench":j.put("sysEnabled",serverAllows).put("launchEnabled",serverAllows).put("editorEnabled",serverAllows).put("actions",new JSONArray().put(new JSONObject().put("id","launchA").put("label","Editor").put("kind","launch")));break;
   case "/v2/actions":j.put("enabled",serverAllows).put("actions",new JSONArray());break;
   case "/v11/stats":j.put("date","2026-12-25").put("timeZone","CST").put("computerSeconds",600).put("phoneOverlapSeconds",0).put("coverageSeconds",900).put("phoneObservedSeconds",0).put("light",new JSONArray()).put("hours",new JSONArray());break;
  }return new ByteArrayInputStream(j.toString().getBytes());}catch(Exception e){throw new RuntimeException(e);}}});}
  @Override LanApi statsApi(LanApi.Config cfg){return stateApi(cfg);}
  @Override boolean syncPermission(){return true;}
  @Override public ComponentName startForegroundService(Intent i){starts.add(i.getAction());return i.getComponent();}
  @Override public ComponentName startService(Intent i){starts.add(i.getAction());return i.getComponent();}
 }
 ActivityController<Fake> c;Fake a;
 void launch(boolean clear){c=Robolectric.buildActivity(Fake.class);a=c.get();if(clear){Pair.prefs(a).edit().clear().putString("enc","fixture-opaque-pairing").apply();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").putInt("last_page",2).apply();SyncIntent.stop(a);SyncIntent.presence(a,true);}c.create().start().resume().visible().windowFocusChanged(true);}
 void close(){if(c!=null){c.pause().stop().destroy();c=null;}}
 @After public void finish(){close();}
 void drain()throws Exception{for(int n=0;n<4;n++){a.net.submit(()->{}).get(5,TimeUnit.SECONDS);Shadows.shadowOf(Looper.getMainLooper()).idle();a.statsNet.submit(()->{}).get(5,TimeUnit.SECONDS);Shadows.shadowOf(Looper.getMainLooper()).idle();}}
 @Test public void reopenedUsesLivePCGrantsAndExistingPresenceIntent()throws Exception{
  Fake.serverAllows=true;Fake.serverStats=true;launch(true);drain();Assert.assertEquals("/v1/status",a.requests.get(0));Assert.assertTrue(a.online&&a.remote);Assert.assertTrue(a.manualAllowed());Assert.assertTrue(a.statsCapability.remote);Assert.assertTrue(a.catalogue.launchEnabled);Assert.assertEquals(Collections.singletonList("start_presence"),a.starts);Assert.assertTrue(SyncIntent.presence(a));Assert.assertFalse(SyncIntent.stats(a));Assert.assertFalse(SyncIntent.lux(a));a.switchPage(3);drain();Assert.assertTrue(a.requests.contains("/v11/stats"));a.switchPage(2);close();
  launch(false);drain();Assert.assertEquals("/v1/status",a.requests.get(0));Assert.assertTrue(a.manualAllowed()&&a.remote&&a.statsCapability.remote&&a.catalogue.launchEnabled);Assert.assertEquals(Collections.singletonList("start_presence"),a.starts);
  for(String path:a.requests)Assert.assertTrue(path.equals("/v1/status")||path.equals("/v5/workbench")||path.equals("/v2/actions"));
  a.setPresence(false);Assert.assertFalse(SyncIntent.presence(a));close();launch(false);drain();Assert.assertTrue(a.starts.isEmpty());
 }
 @Test public void revokedServerGrantsCannotBeRestoredFromPhonePrefs()throws Exception{
  Fake.serverAllows=true;Fake.serverStats=true;launch(true);drain();Assert.assertTrue(a.manualAllowed());close();Fake.serverAllows=false;launch(false);drain();Assert.assertTrue(a.online);Assert.assertFalse(a.manualAllowed());Assert.assertFalse(a.remote);Assert.assertFalse(a.catalogue.launchEnabled);Assert.assertFalse(a.statsCapability.remote);a.switchPage(3);drain();Assert.assertFalse(a.requests.contains("/v11/stats"));Assert.assertFalse(SyncIntent.stats(a));for(String path:a.requests)Assert.assertFalse(path.contains("run")||path.contains("/brightness"));
 }
}
