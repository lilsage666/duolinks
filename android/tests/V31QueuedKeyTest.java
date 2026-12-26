package app.lanpocket.remote;
import android.os.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicInteger;import java.io.*;import java.net.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V31QueuedKeyTest {
 public static class Fake extends MainActivity {
  AtomicInteger gets=new AtomicInteger(),sends=new AtomicInteger();
  String testHost="192.168.1.2";volatile String sentHost="";
  @Override LanApi.Config readKeyConfig(){gets.incrementAndGet();return new LanApi.Config(testHost,8765,"test-v31-queued-remote");}
  @Override LanApi keyApi(LanApi.Config c){return new LanApi(c,u->new HttpURLConnection(u){public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}public OutputStream getOutputStream(){return new ByteArrayOutputStream();}public int getResponseCode(){sentHost=c.host;sends.incrementAndGet();return 200;}public InputStream getInputStream(){return new ByteArrayInputStream("{\"ok\":true}".getBytes());}});}
 }
 @Test public void oldQueuedKeyCancelledNewDeviceGetsOnlyNewCommand()throws Exception{
  ActivityController<Fake> c=Robolectric.buildActivity(Fake.class);Fake a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible();
  CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
  try{a.online=a.remote=true;a.net.execute(()->{entered.countDown();try{release.await(5,TimeUnit.SECONDS);}catch(InterruptedException ignored){}});Assert.assertTrue(entered.await(2,TimeUnit.SECONDS));a.sendKey("enter");Assert.assertTrue(a.keyBusy);Assert.assertEquals(1,a.gets.get());a.epoch++;a.testHost="192.168.1.3";release.countDown();a.net.submit(()->{}).get(5,TimeUnit.SECONDS);org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle();Assert.assertEquals(0,a.sends.get());Assert.assertFalse(a.keyBusy);
  a.sendKey("down");a.net.submit(()->{}).get(5,TimeUnit.SECONDS);org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle();Assert.assertEquals(1,a.sends.get());Assert.assertEquals("192.168.1.3",a.sentHost);
  }finally{release.countDown();c.pause().stop().destroy();}
 }
}
