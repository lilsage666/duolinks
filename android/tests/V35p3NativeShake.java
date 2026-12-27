package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.hardware.*;import android.os.*;import android.widget.*;import android.view.*;import java.net.*;import java.io.*;import java.util.*;import java.util.concurrent.*;import java.time.Duration;import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w390dp-h844dp-notnight-mdpi",application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V35p3NativeShake{
 public static class Fake extends MainActivity{
  final List<String> paths=Collections.synchronizedList(new ArrayList<>());final List<JSONObject> payloads=Collections.synchronizedList(new ArrayList<>());
  @Override LanApi.Config motionConfig(){return new LanApi.Config("192.168.1.2",8765,"test-only-shake-control");}
  @Override LanApi motionApi(LanApi.Config cfg){return new LanApi(cfg,u->new HttpURLConnection(u){ByteArrayOutputStream body=new ByteArrayOutputStream();public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}public OutputStream getOutputStream(){return body;}public int getResponseCode()throws IOException{paths.add(u.getPath());try{payloads.add(new JSONObject(body.toString()));}catch(Exception e){throw new IOException(e);}return 200;}public InputStream getInputStream(){return new ByteArrayInputStream("{\"ok\":true}".getBytes());}});}
 }
 ActivityController<Fake> c;Fake a;ShadowSensorManager sm;Sensor accel,gravity;
 void setup(boolean legacy)throws Exception{
  c=Robolectric.buildActivity(Fake.class);a=c.get();sm=Shadows.shadowOf(a.getSystemService(SensorManager.class));accel=ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER);gravity=ShadowSensor.newInstance(Sensor.TYPE_GRAVITY);sm.addSensor(accel);sm.addSensor(gravity);
  Workbench.Tile up=Workbench.defaults().get(1);JSONObject binds=new JSONObject().put("left",new JSONObject().put("tile",up.identity()).put("enabled",true)).put("face_down",new JSONObject().put("tile",up.identity()).put("enabled",true));
  if(!legacy)binds.put("shake",new JSONObject().put("tile",up.identity()).put("enabled",true));
  a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").putString("motion_bindings",binds.toString()).putString("motion_neutral","[0,0,1]").putBoolean("shake",legacy).putString("shake_id",legacy?"legacy_safe":"").apply();
  c.create().start().resume().visible().windowFocusChanged(true);a.online=a.remote=a.ready=true;if(legacy){a.actionsEnabled=true;a.actions=new JSONArray().put(new JSONObject().put("id","legacy_safe").put("label","旧版操作"));}a.watchShake();idle();
 }
 @After public void finish(){if(c!=null)c.pause().stop().destroy();}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 void advance(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
 void send(Sensor s,float x,float y,float z){SensorEvent e=ShadowSensorManager.createSensorEvent(3);e.sensor=s;e.values[0]=x;e.values[1]=y;e.values[2]=z;sm.sendSensorEventToListeners(e,s);idle();}
 void sequence(){send(accel,28,0,0);advance(60);send(accel,9,0,0);advance(80);send(accel,28,0,0);}
 void settle()throws Exception{a.net.submit(()->{}).get(4,TimeUnit.SECONDS);idle();}
 View find(View root,String text){if(root instanceof TextView&&text.contentEquals(((TextView)root).getText()))return root;if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View r=find(g.getChildAt(i),text);if(r!=null)return r;}}return null;}
 @Test public void migratedOnlyShakeVisibleAndActualGestureEndpoint()throws Exception{
  setup(false);Assert.assertEquals(Collections.singleton("shake"),a.motionEnabled);Assert.assertEquals(1,new JSONObject(a.getPreferences(0).getString("motion_bindings","{}")).length());Assert.assertFalse(a.getPreferences(0).contains("motion_neutral"));
  Assert.assertTrue(sm.hasListener(a,accel));Assert.assertFalse(sm.hasListener(a,gravity));
  a.motionEnabled.add("left");a.motionBindings.put("left",a.motionBindings.get("shake"));a.dispatchGesture("left");send(gravity,9,0,0);send(gravity,0,0,-9);settle();Assert.assertTrue(a.paths.isEmpty());
  a.motionEnabled.remove("left");a.motionBindings.remove("left");a.openSettings(MainActivity.GESTURES);idle();Assert.assertNotNull(find(a.body,"动作手势"));Switch shake=(Switch)find(a.body,"摇一摇");Assert.assertNotNull(shake);Assert.assertTrue(shake.isChecked());for(String label:new String[]{"向左倾斜","向右倾斜","向前倾斜","向后倾斜","翻转至屏幕朝下","翻转至屏幕朝上","设置手势基准姿态"})Assert.assertNull(find(a.body,label));Assert.assertFalse(sm.hasListener(a,accel));
  a.switchPage(2);a.online=a.remote=true;sequence();settle();Assert.assertEquals(Collections.singletonList("/v1/key"),a.paths);Assert.assertEquals("up",a.payloads.get(0).getString("key"));
  send(accel,9,0,0);advance(110);sequence();settle();Assert.assertEquals(1,a.paths.size());
  advance(3300);send(accel,9,0,0);a.showAmbient();idle();Assert.assertTrue(a.idle);sequence();settle();Assert.assertEquals(2,a.paths.size());Assert.assertEquals("up",a.payloads.get(1).getString("key"));
 }
 @Test public void lockedTouchedCalibrationAndQueuedActionBlocked()throws Exception{
  setup(false);ShadowKeyguardManager keyguard=Shadows.shadowOf(a.getSystemService(KeyguardManager.class));keyguard.setKeyguardLocked(true);sequence();settle();Assert.assertTrue(a.paths.isEmpty());keyguard.setKeyguardLocked(false);a.touchHeld=true;sequence();settle();Assert.assertTrue(a.paths.isEmpty());a.touchHeld=false;
  a.update(new JSONObject().put("light",new JSONObject().put("calibrating",true)).put("remoteEnabled",true).put("voiceReady",true));sequence();settle();Assert.assertTrue(a.paths.isEmpty());a.update(new JSONObject().put("light",new JSONObject().put("calibrating",false)).put("remoteEnabled",true).put("voiceReady",true));
  CountDownLatch enter=new CountDownLatch(1),release=new CountDownLatch(1);a.net.execute(()->{enter.countDown();try{release.await(4,TimeUnit.SECONDS);}catch(InterruptedException ignored){}});Assert.assertTrue(enter.await(2,TimeUnit.SECONDS));
  send(accel,9,0,0);sequence();Assert.assertTrue(a.keyBusy);keyguard.setKeyguardLocked(true);release.countDown();settle();Assert.assertTrue(a.paths.isEmpty());keyguard.setKeyguardLocked(false);
  c.pause();send(accel,9,0,0);sequence();settle();Assert.assertTrue(a.paths.isEmpty());c.resume().windowFocusChanged(true);
 }
 @Test public void legacyAuthorizedShakeStillWorksWithoutOtherGestures()throws Exception{
  setup(true);Assert.assertTrue(a.shake);Assert.assertEquals("legacy_safe",a.shakeId);Assert.assertTrue(a.motionEnabled.isEmpty());Assert.assertTrue(sm.hasListener(a,accel));Assert.assertFalse(sm.hasListener(a,gravity));
  sequence();settle();Assert.assertEquals(Collections.singletonList("/v2/action"),a.paths);Assert.assertEquals("legacy_safe",a.payloads.get(0).getString("id"));a.openSettings(MainActivity.GESTURES);idle();Switch sw=(Switch)find(a.body,"摇一摇");Assert.assertTrue(sw.isChecked());Assert.assertNotNull(find(a.body,"旧版操作"));sw.performClick();Assert.assertFalse(a.shake);a.switchPage(0);advance(4000);sequence();settle();Assert.assertEquals(1,a.paths.size());
 }
}
