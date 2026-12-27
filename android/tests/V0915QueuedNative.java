package app.lanpocket.remote;
import android.os.*;import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicInteger;import java.net.*;import java.io.*;import java.util.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V0915QueuedNative {
 public static class Fake extends MainActivity {
  final AtomicInteger sends=new AtomicInteger();
  @Override void poll(){} @Override void fetchActions(){} @Override void fetchWorkbench(boolean b){} @Override void fetchStats(boolean b){}
  @Override LanApi.Config readKeyConfig(){return new LanApi.Config("192.168.1.50",8765,"test-auth-key-1234");}
  @Override LanApi.Config stateConfig(){return readKeyConfig();}
  @Override LanApi keyApi(LanApi.Config cfg){return stateApi(cfg);}
  @Override LanApi stateApi(LanApi.Config cfg){return new LanApi(cfg,u->new HttpURLConnection(u){public void connect(){} public void disconnect(){} public boolean usingProxy(){return false;} public OutputStream getOutputStream(){return new ByteArrayOutputStream();} public int getResponseCode(){sends.incrementAndGet();return 200;} public InputStream getInputStream(){return new ByteArrayInputStream("{\"ok\":true}".getBytes());}});}
 }
 ActivityController<Fake> c;Fake a;CountDownLatch release;
 @Before public void init(){c=Robolectric.buildActivity(Fake.class);a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();SyncIntent.stop(a);c.create().start().resume().visible().windowFocusChanged(true);a.page=2;a.online=a.remote=true;}
 @After public void close(){if(release!=null)release.countDown();c.stop().destroy();}
 void block()throws Exception{CountDownLatch entered=new CountDownLatch(1);release=new CountDownLatch(1);a.net.execute(()->{entered.countDown();try{release.await(5,TimeUnit.SECONDS);}catch(InterruptedException ignored){}});Assert.assertTrue(entered.await(2,TimeUnit.SECONDS));}
 void flush()throws Exception{release.countDown();a.net.submit(()->{}).get(5,TimeUnit.SECONDS);org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle();}
 @Test public void pausedActionDoesNotDispatch()throws Exception{block();a.sendKey("enter");Assert.assertTrue(a.keyBusy);c.pause();flush();Assert.assertEquals("queued key must not reach PC after pause",0,a.sends.get());}
 @Test public void queuedKeyDoesNotDispatchAfterReopen()throws Exception{block();a.sendKey("enter");c.pause().stop().start().resume().visible().windowFocusChanged(true);a.online=a.remote=true;flush();Assert.assertEquals("old foreground action must not execute after resume",0,a.sends.get());c.pause();}
 @Test public void queuedWorkbenchDeniedWhenRemoteRevoked()throws Exception{a.followForeground=true;a.catalogue=new Workbench.Catalogue(new JSONObject().put("ok",true).put("editorEnabled",true).put("actions",new JSONArray().put(new JSONObject().put("id","edit.app_voice").put("label","Voice").put("kind","key"))));block();a.runWorkbench(new Workbench.Tile("action","Voice",Collections.singletonList("edit.app_voice")));Assert.assertTrue(a.workbenchBusy);a.remote=false;flush();Assert.assertEquals("revoked workbench command must not reach PC",0,a.sends.get());c.pause();}
}
