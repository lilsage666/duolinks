package app.lanpocket.remote;
import android.os.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import java.util.concurrent.*;import java.net.*;import java.io.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V0924StatusNative {
 public static class Fake extends MainActivity {
  final CountDownLatch requested=new CountDownLatch(1);@Override void fetchWorkbench(boolean b){}@Override void fetchActions(){}@Override void fetchStats(boolean b){}
  @Override LanApi.Config stateConfig(){return new LanApi.Config("192.168.1.50",8765,"test-auth-key-1234");}
  @Override LanApi stateApi(LanApi.Config cfg){return new LanApi(cfg,u->new HttpURLConnection(u){public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}public int getResponseCode(){requested.countDown();return 200;} public InputStream getInputStream(){return new ByteArrayInputStream("{\"ok\":true}".getBytes());}});}
 }
 @Test public void actualStatusNotQueuedBehindRemoteAction()throws Exception {
 ActivityController<Fake> c=Robolectric.buildActivity(Fake.class);Fake a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").commit();c.create().start().resume().visible();CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);try{
 a.net.execute(()->{entered.countDown();try{release.await(6,TimeUnit.SECONDS);}catch(InterruptedException ignored){}});Assert.assertTrue(entered.await(2,TimeUnit.SECONDS));a.paired=true;a.poll();Assert.assertTrue("Status must remain responsive while action executor is busy",a.requested.await(2,TimeUnit.SECONDS));release.countDown();
 }finally{release.countDown();c.pause().stop().destroy();}
 }
}
