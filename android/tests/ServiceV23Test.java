package app.lanpocket.remote;
import android.content.*;import android.hardware.*;import android.os.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ServiceController;import org.robolectric.shadows.*;import org.json.*;import java.io.*;import java.net.*;import java.nio.charset.StandardCharsets;import java.time.Duration;import java.util.concurrent.atomic.*;import java.util.function.BooleanSupplier;import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class ServiceV23Test{
 public static class FakeService extends LuxService{
  final AtomicInteger sends=new AtomicInteger();volatile float sent=Float.NaN;
  @Override LanApi.Config readConfiguration(){return new LanApi.Config("192.168.1.2",8765,"test-pair-v23-only");}
  @Override LanApi apiFor(LanApi.Config c){return new LanApi(c,u->new HttpURLConnection(u){
   final ByteArrayOutputStream body=new ByteArrayOutputStream();
   public void connect(){} public void disconnect(){} public boolean usingProxy(){return false;}
   public OutputStream getOutputStream(){return body;}
   public int getResponseCode()throws IOException{if(sends.incrementAndGet()==1)throw new IOException("simulated Wi-Fi down");try{sent=(float)new JSONObject(body.toString("UTF-8")).getJSONArray("readings").getJSONObject(0).getDouble("lux");}catch(Exception bad){throw new IOException(bad);}return 200;}
   public InputStream getInputStream(){return new ByteArrayInputStream("{\"ok\":true}".getBytes(StandardCharsets.UTF_8));}
  });}
 }
 void await(BooleanSupplier f)throws Exception{for(int i=0;i<100&&!f.getAsBoolean();i++)Thread.sleep(25);assertTrue("asynchronous callback",f.getAsBoolean());}
 SensorEvent event(Sensor sensor,float x){SensorEvent e=ShadowSensorManager.createSensorEvent(1);e.sensor=sensor;e.values[0]=x;return e;}
 @Test public void realServiceEntrySensorChangeBackoffRearmAndStop()throws Exception{
  ServiceController<FakeService> sc=Robolectric.buildService(FakeService.class).create();FakeService svc=sc.get();
  SensorManager manager=svc.getSystemService(SensorManager.class);ShadowSensorManager shadow=Shadows.shadowOf(manager);Sensor sensor=ShadowSensor.newInstance(Sensor.TYPE_LIGHT);shadow.addSensor(sensor);
  try{
   ShadowSystemClock.advanceBy(Duration.ofMillis(100));
   svc.onStartCommand(new Intent(svc,FakeService.class).setAction("start_lux"),0,1);assertTrue("foreground service running",LuxService.running);assertEquals(1,LuxService.activeChannels);assertFalse(shadow.getListeners().isEmpty());SensorEventListener old=shadow.getListeners().get(0);
   shadow.sendSensorEventToListeners(event(sensor,101f),sensor);await(()->LuxService.lastLux==101f);await(()->svc.sends.get()>=1);await(()->LuxService.note.contains("重连"));
   shadow.sendSensorEventToListeners(event(sensor,202f),sensor);await(()->LuxService.lastLux==202f);assertEquals("during backoff no ack",0,LuxService.lastAck);
   LuxService.retryNetwork();await(()->svc.sent==202f);await(()->LuxService.lastAck>0);
   ShadowSystemClock.advanceBy(Duration.ofMillis(3000));assertTrue(LuxService.recheckSensor());Shadows.shadowOf(Looper.getMainLooper()).idle();assertEquals(1,LuxService.rearmCount);assertTrue(Float.isNaN(LuxService.lastLux));
   old.onSensorChanged(event(sensor,999f));assertTrue("old callback rejected",Float.isNaN(LuxService.lastLux));
   shadow.sendSensorEventToListeners(event(sensor,303f),sensor);await(()->LuxService.lastLux==303f);
   shadow.sendSensorEventToListeners(event(sensor,Float.NaN),sensor);assertEquals(303f,LuxService.lastLux,0);
   svc.onStartCommand(new Intent(svc,FakeService.class).setAction("stop_lux"),0,2);assertFalse(LuxService.running);assertTrue(Float.isNaN(LuxService.lastLux));assertFalse(shadow.hasListener(old));
  }finally{sc.destroy();}
 }
}
