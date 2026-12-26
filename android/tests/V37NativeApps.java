package app.lanpocket.remote;
import android.app.*;import android.content.*;import android.os.*;import android.widget.*;import android.view.*;import java.net.*;import java.io.*;import java.util.*;import java.util.concurrent.*;import java.time.Duration;import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w390dp-h844dp-notnight-mdpi",application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V37NativeApps{
 public static class Fake extends MainActivity{
  final List<String> hits=Collections.synchronizedList(new ArrayList<>());final List<JSONObject> adds=Collections.synchronizedList(new ArrayList<>());volatile int code=200;volatile boolean busy=false;
  @Override LanApi.Config appConfig(){return new LanApi.Config("192.168.1.2",8765,"test-only-app-catalog");}
  @Override LanApi appApi(LanApi.Config cfg){return new LanApi(cfg,u->new HttpURLConnection(u){ByteArrayOutputStream body=new ByteArrayOutputStream();public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}public OutputStream getOutputStream(){return body;}public int getResponseCode()throws IOException{hits.add(u.getFile());if(u.getPath().endsWith("/add"))try{adds.add(new JSONObject(body.toString()));}catch(Exception e){throw new IOException(e);}return code;}public InputStream getInputStream(){try{JSONObject j;if(u.getPath().endsWith("/add"))j=new JSONObject().put("ok",true).put("action",new JSONObject().put("id","launchA").put("label","Editor").put("kind","launch"));else {boolean second=u.getQuery().contains("offset=30");JSONArray items=busy?new JSONArray():new JSONArray().put(new JSONObject().put("id",second?"candidateB":"candidateA").put("label",second?"Browser":"Editor").put("available",true).put("added",false));j=new JSONObject().put("ok",true).put("enabled",true).put("revision",busy?"":"rev1").put("items",items).put("nextOffset",second||busy?JSONObject.NULL:30).put("total",busy?0:31).put("loading",busy);}return new ByteArrayInputStream(j.toString().getBytes());}catch(Exception e){throw new RuntimeException(e);}}});}
  @Override void fetchWorkbench(boolean announce){} @Override void fetchActions(){} @Override void poll(){}
 }
 ActivityController<Fake> c;Fake a;
 void start(boolean enabled){c=Robolectric.buildActivity(Fake.class);a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible().windowFocusChanged(true);a.switchPage(2);a.paired=a.online=true;a.editing=true;a.setAppPermission(true,enabled);a.showPanel();idle();}
 @After public void finish(){if(c!=null)c.pause().stop().destroy();}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 void settle()throws Exception{a.appsNet.submit(()->{}).get(5,TimeUnit.SECONDS);idle();}
 AlertDialog latest(){return (AlertDialog)ShadowDialog.getLatestDialog();}
 void entry(){a.showAdd();latest().getListView().performItemClick(null,4,4);latest().getListView().performItemClick(null,0,0);idle();}
 @Test public void entrySearchPaginationRegisterAndNoLaunch()throws Exception{
  start(true);int before=a.tiles.size();entry();settle();Assert.assertNotNull(a.appPanel);Assert.assertEquals("Editor",a.appRows.get(0).label);a.appMore.performClick();settle();Assert.assertEquals(2,a.appRows.size());Assert.assertEquals("Browser",a.appRows.get(1).label);
  a.appSearch.setText("editor & apps");Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));settle();Assert.assertTrue(a.hits.get(a.hits.size()-1).contains("editor+%26+apps"));Assert.assertEquals(1,a.appRows.size());
  a.appList.performItemClick(null,0,0);settle();Assert.assertNull(a.appPanel);Assert.assertEquals(before+1,a.tiles.size());Assert.assertEquals("launchA",a.tiles.get(before).ids.get(0));Assert.assertEquals(2,a.adds.get(0).length());Assert.assertEquals("candidateA",a.adds.get(0).getString("id"));for(String hit:a.hits)Assert.assertFalse(hit.contains("/run"));
  entry();settle();a.appList.performItemClick(null,0,0);settle();Assert.assertEquals(before+1,a.tiles.size());
 }
 @Test public void deniedLegacyAndManualFallback()throws Exception{
  start(false);entry();Assert.assertNull(a.appPanel);Assert.assertTrue(a.hits.isEmpty());latest().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();idle();Assert.assertTrue(latest().isShowing());Assert.assertTrue(a.hits.isEmpty());
  latest().dismiss();a.setAppPermission(false,false);entry();Assert.assertNull(a.appPanel);Assert.assertTrue(a.hits.isEmpty());latest().dismiss();a.setAppPermission(true,true);a.code=403;entry();settle();Assert.assertNull(a.appPanel);Assert.assertFalse(a.installedEnabled);
 }
 @Test public void cancelAndEpochBeforeQueuedRequest()throws Exception{
  start(true);CountDownLatch started=new CountDownLatch(1),release=new CountDownLatch(1);a.appsNet.execute(()->{started.countDown();try{release.await(4,TimeUnit.SECONDS);}catch(Exception e){}});Assert.assertTrue(started.await(2,TimeUnit.SECONDS));entry();a.closeInstalledApps();a.epoch++;release.countDown();settle();Assert.assertTrue(a.hits.isEmpty());
  entry();settle();Assert.assertEquals(1,a.appRows.size());a.setAppPermission(true,false);Assert.assertNull(a.appPanel);Assert.assertTrue(a.appRows.isEmpty());Assert.assertTrue(a.adds.isEmpty());
 }
}
