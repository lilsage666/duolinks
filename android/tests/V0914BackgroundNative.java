package app.lanpocket.remote;

import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V0914BackgroundNative {
 static LanApi.Config secure(){return new LanApi.Config("192.168.1.50",8766,"test-auth-token-1234","AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=","pc01","phone01");}
 public static class Fake extends MainActivity {
  Intent last;boolean rejectBattery;
  @Override void poll(){} @Override void fetchWorkbench(boolean b){} @Override void fetchStats(boolean b){} @Override void fetchActions(){}
  @Override public void startActivity(Intent i){if(rejectBattery&&Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS.equals(i.getAction()))throw new ActivityNotFoundException();last=i;}
 }
 public static class FakeService extends LuxService {
  LanApi.Config cfg=secure();volatile boolean peer=true,wrong=false;CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
  @Override LanApi.Config readConfiguration(){return cfg;}
  @Override boolean peerStillCurrent(LanApi.Config c){return peer&&!Pair.authRequired(this);}
  @Override JSONObject verifyPeerStatus(LanApi.Config c)throws Exception{entered.countDown();release.await(2,TimeUnit.SECONDS);return new JSONObject().put("ok",true).put("deviceV91",new JSONObject().put("id",wrong?"imposter":"phone01")).put("stats",new JSONObject().put("enabled",false));}
  @Override LanApi apiFor(LanApi.Config c){return new LanApi(c,url->{throw new java.io.IOException("Test only, no network");});}
 }
 @Before public void init(){Context c=RuntimeEnvironment.getApplication();shadowOf((Application)c).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);shadowOf(c.getSystemService(NotificationManager.class)).setNotificationsEnabled(true);SyncIntent.stop(c);Pair.prefs(c).edit().clear().commit();}
 @After public void cleanup(){if(LuxService.current!=null)LuxService.current.onDestroy();SyncIntent.stop(RuntimeEnvironment.getApplication());}
 Button button(View v,String label){if(v instanceof Button&&label.contentEquals(((Button)v).getText()))return (Button)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){Button b=button(g.getChildAt(i),label);if(b!=null)return b;}}return null;}
 void waitMain(java.util.function.BooleanSupplier condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(4);while(!condition.getAsBoolean()&&System.nanoTime()<end){Thread.sleep(10);shadowOf(Looper.getMainLooper()).idle();}Assert.assertTrue(condition.getAsBoolean());}
 @Test public void settingsAndSafeFallback()throws Exception{
  ActivityController<Fake> ctrl=Robolectric.buildActivity(Fake.class);Fake a=ctrl.get();UiLanguage.set(a,"zh");ctrl.create().start().resume().visible();a.openSettings(MainActivity.BACKGROUND);a.page=1;a.showPanel();
  Assert.assertNotNull(a.backgroundStatus);Assert.assertTrue(a.backgroundStatus.getText().toString().contains("电脑连接"));Assert.assertTrue(a.backgroundStatus.getText().toString().contains("未运行"));
  Button battery=button(a.getWindow().getDecorView(),"电池优化设置");Assert.assertNotNull(battery);battery.performClick();Assert.assertEquals(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,a.last.getAction());
  a.rejectBattery=true;battery.performClick();Assert.assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,a.last.getAction());Assert.assertEquals("package:"+a.getPackageName(),a.last.getDataString());
  button(a.getWindow().getDecorView(),"通知设置").performClick();Assert.assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS,a.last.getAction());Assert.assertEquals(a.getPackageName(),a.last.getStringExtra(Settings.EXTRA_APP_PACKAGE));
  shadowOf(a.getSystemService(NotificationManager.class)).setNotificationsEnabled(false);a.refreshBackground();Assert.assertTrue(a.backgroundStatus.getText().toString().contains("未允许"));
  UiLanguage.set(a,"en");a.showPanel();Assert.assertNotNull(button(a.getWindow().getDecorView(),"Battery settings"));Assert.assertTrue(a.backgroundStatus.getText().toString().contains("Not allowed"));a.settingsBack();Assert.assertEquals("",a.settingsExpanded);ctrl.pause().stop().destroy();
 }
 @Test public void stopAndLegacyNeverSticky()throws Exception{
  FakeService s=Robolectric.buildService(FakeService.class).create().get();
  Assert.assertEquals(Service.START_NOT_STICKY,s.onStartCommand(null,0,1));
  SyncIntent.presence(s,true);s.cfg=new LanApi.Config("192.168.1.50",8765,"test-auth-token-1234");
  Assert.assertEquals(Service.START_NOT_STICKY,s.onStartCommand(null,0,2));Assert.assertFalse(PresenceLoop.running);s.onDestroy();
 }
 @Test public void stickyStopBeforeAsyncAck()throws Exception{
  FakeService s=Robolectric.buildService(FakeService.class).create().get();SyncIntent.presence(s,true);
  Assert.assertEquals(Service.START_STICKY,s.onStartCommand(null,0,1));Assert.assertTrue(s.entered.await(2,TimeUnit.SECONDS));Assert.assertTrue(LuxService.restoring);Assert.assertFalse(PresenceLoop.running);Assert.assertFalse(LuxService.running);
  Assert.assertEquals(Service.START_NOT_STICKY,s.onStartCommand(new Intent().setAction("stop"),0,2));s.release.countDown();Thread.sleep(50);shadowOf(Looper.getMainLooper()).idle();Assert.assertFalse(PresenceLoop.running);Assert.assertFalse(LuxService.restoring);Assert.assertFalse(BackgroundSupport.desired(s));s.onDestroy();
 }
 @Test public void correctIdentityThenNotificationRevoked()throws Exception{
  FakeService s=Robolectric.buildService(FakeService.class).create().get();SyncIntent.presence(s,true);
  Assert.assertEquals(Service.START_STICKY,s.onStartCommand(null,0,1));Assert.assertTrue(s.entered.await(2,TimeUnit.SECONDS));s.release.countDown();waitMain(()->PresenceLoop.running);Assert.assertFalse(LuxService.restoring);Assert.assertFalse(LuxService.running);Assert.assertFalse(UsageStatsLoop.running);
  shadowOf(s.getSystemService(NotificationManager.class)).setNotificationsEnabled(false);shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(6));Assert.assertFalse(PresenceLoop.running);Assert.assertFalse(BackgroundSupport.desired(s));s.onDestroy();
 }
 @Test public void wrongIdentityAndRevokedReject()throws Exception{
  FakeService s=Robolectric.buildService(FakeService.class).create().get();SyncIntent.presence(s,true);s.wrong=true;
  Assert.assertEquals(Service.START_STICKY,s.onStartCommand(null,0,1));Assert.assertTrue(s.entered.await(2,TimeUnit.SECONDS));s.release.countDown();waitMain(()->!LuxService.restoring);Assert.assertFalse(PresenceLoop.running);s.onDestroy();
  FakeService other=Robolectric.buildService(FakeService.class).create().get();Pair.prefs(other).edit().putBoolean("auth_invalid",true).commit();Assert.assertEquals(Service.START_NOT_STICKY,other.onStartCommand(null,0,1));Assert.assertFalse(PresenceLoop.running);other.onDestroy();
 }
 @Test public void migrationAndAtomicStop()throws Exception{
  Context c=RuntimeEnvironment.getApplication();SyncIntent.prefs(c).edit().clear().commit();c.getSharedPreferences("presence_v12",0).edit().putBoolean("requested",true).commit();Assert.assertTrue(SyncIntent.presence(c));
  SyncIntent.lux(c,true);SyncIntent.stats(c,true);SyncIntent.stop(c);Assert.assertFalse(BackgroundSupport.desired(c));SyncIntent.lux(c,true);Assert.assertTrue(SyncIntent.lux(c));Assert.assertFalse(SyncIntent.presence(c));Assert.assertFalse(SyncIntent.stats(c));
  Assert.assertEquals(30000L,BackgroundSupport.retryMillis(20));
 }
}
