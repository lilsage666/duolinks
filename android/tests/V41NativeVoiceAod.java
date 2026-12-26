package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.os.*;import android.graphics.*;import android.view.*;import android.widget.*;import java.net.*;import java.io.*;import java.util.*;import java.util.concurrent.*;import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w390dp-h844dp-notnight-mdpi",application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V41NativeVoiceAod{
 public static class Fake extends MainActivity{
  final List<JSONObject> requests=Collections.synchronizedList(new ArrayList<>());
  @Override void poll(){} @Override void fetchActions(){} @Override void fetchWorkbench(boolean b){}
  @Override LanApi.Config stateConfig(){return new LanApi.Config("192.168.1.5",8765,"test-only-app-voice");}
  @Override LanApi stateApi(LanApi.Config cfg){return new LanApi(cfg,u->new HttpURLConnection(u){ByteArrayOutputStream b=new ByteArrayOutputStream();public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}public OutputStream getOutputStream(){return b;}public int getResponseCode()throws IOException{try{Assert.assertEquals("/v5/workbench/run",u.getPath());requests.add(new JSONObject(b.toString()));}catch(JSONException e){throw new IOException(e);}return 200;}public InputStream getInputStream(){return new ByteArrayInputStream("{\"ok\":true}".getBytes());}});}
 }
 ActivityController<Fake> c;Fake a;
 void create()throws Exception{c=Robolectric.buildActivity(Fake.class);a=c.get();Pair.prefs(a).edit().clear().apply();SyncIntent.stop(a);a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").putBoolean("always_on",true).apply();c.create().start().resume().visible().windowFocusChanged(true);idle();}
 @After public void finish(){if(c!=null)c.pause().stop().destroy();}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 void settle()throws Exception{a.net.submit(()->{}).get(5,TimeUnit.SECONDS);idle();}
 void size(){View decor=a.getWindow().getDecorView();decor.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(844,View.MeasureSpec.EXACTLY));decor.layout(0,0,390,844);}
 @Test public void appVoiceActualTileTapNoRecordAndGestureForbidden()throws Exception{
  create();a.online=a.remote=a.followForeground=true;a.catalogue=new Workbench.Catalogue(new JSONObject().put("ok",true).put("editorEnabled",true).put("actions",new JSONArray().put(new JSONObject().put("id","edit.app_voice").put("label","应用语音").put("kind","key"))));Assert.assertTrue(Workbench.addAppVoice(a.tiles,a.catalogue));a.switchPage(2);idle();Button voice=null,appVoice=null;for(Map.Entry<Button,Workbench.Tile> e:a.tileViews.entrySet()){if(e.getValue().type.equals("voice"))voice=e.getKey();if(e.getValue().ids.contains("edit.app_voice"))appVoice=e.getKey();}Assert.assertNotNull(voice);Assert.assertNotNull(appVoice);Assert.assertEquals("应用语音",appVoice.getText().toString());appVoice.performClick();settle();Assert.assertEquals(1,a.requests.size());Assert.assertEquals("tap",a.requests.get(0).getString("trigger"));Assert.assertEquals("edit.app_voice",a.requests.get(0).getJSONArray("ids").getString(0));Assert.assertFalse(a.voiceInProgress());Assert.assertNull(a.capture);a.remote=false;appVoice.performClick();settle();Assert.assertEquals(1,a.requests.size());
 }
 @Test public void oneWebViewReusedAndLampTouchDoesNotExitAod()throws Exception{
  create();size();LampViewer normal=a.lamp;Assert.assertNotNull(normal);a.showAmbient();idle();size();Assert.assertTrue(a.idle);Assert.assertSame(normal,a.ambientViewer);Assert.assertNotNull(a.ambientLampHost);Assert.assertEquals(92,a.ambientLampHost.getLayoutParams().width);FrameLayout oldHost=a.ambientLampHost;
  a.switchAmbient(0);idle();size();Assert.assertSame(normal,a.ambientViewer);Assert.assertNotSame(oldHost,a.ambientLampHost);a.switchAmbient(2);idle();size();Assert.assertSame(normal,a.ambientViewer);
  // Native touch dispatch on viewer resets prior empty-background tap, never invokes page switch or relay.
  Assert.assertFalse(a.blankTap.tap(1000,250,300,48));MotionEvent down=MotionEvent.obtain(1000,1050,MotionEvent.ACTION_DOWN,25,25,0),up=MotionEvent.obtain(1000,1100,MotionEvent.ACTION_UP,25,25,0);a.ambientViewer.dispatchTouchEvent(down);a.ambientViewer.dispatchTouchEvent(up);down.recycle();up.recycle();Assert.assertFalse(a.blankTap.tap(1200,250,300,48));Assert.assertTrue(a.idle);Assert.assertEquals(2,a.page);Assert.assertTrue(a.requests.isEmpty());
  a.positionAmbient(0);float x=a.ambientLampHost.getTranslationX();a.positionAmbient(8);Assert.assertNotEquals(x,a.ambientLampHost.getTranslationX(),0f);a.showPanel();idle();size();Assert.assertFalse(a.idle);Assert.assertSame(normal,a.lamp);
 }
}
