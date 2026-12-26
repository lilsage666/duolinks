package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.os.*;import android.hardware.*;import android.graphics.*;import android.graphics.drawable.*;import android.widget.*;import android.view.*;import java.io.*;import java.util.*;import java.time.Duration;import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w390dp-h844dp-notnight-mdpi",application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V38NativeRestoreIcons{
 public static class Fake extends MainActivity{
  final List<String> starts=new ArrayList<>();boolean notifications=true;
  @Override public ComponentName startForegroundService(Intent i){starts.add(i.getAction());return i.getComponent();}
  @Override public ComponentName startService(Intent i){starts.add(i.getAction());return i.getComponent();}
  @Override boolean syncPermission(){return notifications;}
  @Override void poll(){} @Override void fetchWorkbench(boolean a){} @Override void fetchActions(){}
 }
 ActivityController<Fake> c;Fake a;
 void launch(boolean clear)throws Exception{
  c=Robolectric.buildActivity(Fake.class);a=c.get();
  SensorManager sm=a.getSystemService(SensorManager.class);ShadowSensorManager ss=Shadows.shadowOf(sm);ss.addSensor(ShadowSensor.newInstance(Sensor.TYPE_LIGHT));ss.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER));
  if(clear){a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();Pair.prefs(a).edit().clear().putString("enc","fixture-no-real-credential").apply();SyncIntent.stop(a);}
  c.create().start().resume().visible().windowFocusChanged(true);idle();
 }
 void close(){if(c!=null){c.pause().stop().destroy();c=null;}}
 @After public void cleanup(){close();}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 JSONObject status()throws Exception{return new JSONObject().put("ok",true).put("remoteEnabled",true).put("voiceReady",true);}
 @Test public void restartRestoresExplicitServicesAndPageNoReplay()throws Exception{
  launch(true);a.startLux();a.startPresence();Assert.assertEquals(Arrays.asList("start_lux","start_presence"),a.starts);a.switchPage(2);a.tiles.get(0);a.tiles.set(0,a.tiles.get(0).withSpan(2,2));a.saveTiles();a.openSettings(MainActivity.SOUND);a.soundLevel=47;a.getPreferences(0).edit().putInt("sound_strength",47).apply();
  close();LuxService.running=false;PresenceLoop.running=false;launch(false);Assert.assertEquals(1,a.page);Assert.assertEquals(MainActivity.SOUND,a.settingsExpanded);Assert.assertEquals(47,a.soundLevel);Assert.assertEquals(2,a.tiles.get(0).spanH);Assert.assertTrue(a.starts.isEmpty());a.update(status());Assert.assertEquals(Arrays.asList("start_lux","start_presence"),a.starts);a.update(status());Assert.assertEquals(2,a.starts.size());
  a.stopLux();a.setPresence(false);Assert.assertFalse(SyncIntent.lux(a));Assert.assertFalse(SyncIntent.presence(a));close();launch(false);a.update(status());Assert.assertTrue(a.starts.isEmpty());
 }
 @Test public void permissionAndUnpairedNeverRestart()throws Exception{
  launch(true);SyncIntent.lux(a,true);SyncIntent.presence(a,true);a.notifications=false;a.update(status());Assert.assertTrue(a.starts.isEmpty());a.notifications=true;a.paired=false;a.update(status());Assert.assertTrue(a.starts.isEmpty());SyncIntent.stop(a);a.paired=true;a.update(status());Assert.assertTrue(a.starts.isEmpty());
 }
 @Test public void actualAppIconUniformAndNameCustom()throws Exception{
  launch(true);a.online=a.remote=true;Bitmap icon=Bitmap.createBitmap(24,16,Bitmap.Config.ARGB_8888);icon.eraseColor(Color.rgb(10,90,180));ByteArrayOutputStream f=new ByteArrayOutputStream();icon.compress(Bitmap.CompressFormat.PNG,100,f);String png=android.util.Base64.encodeToString(f.toByteArray(),android.util.Base64.NO_WRAP);
  JSONObject action=new JSONObject().put("id","app-1").put("label","打开 Editor").put("displayName","Editor").put("icon",png).put("kind","launch");
  a.catalogue=new Workbench.Catalogue(new JSONObject().put("ok",true).put("launchEnabled",true).put("actions",new JSONArray().put(action)));
  Workbench.Tile t=new Workbench.Tile("action","打开 Editor",Collections.singletonList("app-1")).withSpan(2,1);a.tiles.add(t);a.switchPage(2);idle();View root=a.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(844,View.MeasureSpec.EXACTLY));root.layout(0,0,390,844);
  Button b=null;for(Map.Entry<Button,Workbench.Tile> e:a.tileViews.entrySet())if(e.getValue()==t)b=e.getKey();Assert.assertNotNull("actual application tile must render, no safe fallback",b);Assert.assertEquals("Editor",b.getText().toString());Drawable d=b.getCompoundDrawables()[1];Assert.assertTrue(d instanceof MainActivity.SizedIcon);Assert.assertEquals(a.tileIconSize(t),d.getIntrinsicWidth());Bitmap real=a.appBitmap(Workbench.launch(t,a.catalogue),false);Assert.assertNotNull(real);Assert.assertEquals(Color.rgb(10,90,180),real.getPixel(32,32));Bitmap mono=a.appBitmap(Workbench.launch(t,a.catalogue),true);int px=mono.getPixel(32,32);Assert.assertEquals(Color.red(px),Color.green(px));Assert.assertTrue(Color.red(px)>=145);
  Assert.assertEquals("我的编辑器",Workbench.tileName(new Workbench.Tile("action","我的编辑器",Collections.singletonList("app-1")),a.catalogue));
  a.catalogue=new Workbench.Catalogue(null);Assert.assertNull(a.appBitmap(Workbench.launch(t,a.catalogue),false));
  a.switchPage(0);idle();Assert.assertEquals(262,a.lampSlot.getLayoutParams().height);
 }
}
