package app.lanpocket.remote;
import android.content.*;import android.hardware.*;import android.os.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V35OneShotTest {
 @Test public void explicitOneShotDoesNotStartServiceAndUsesRealZero()throws Exception{
  Context c=RuntimeEnvironment.getApplication();ShadowSensorManager sm=Shadows.shadowOf(c.getSystemService(SensorManager.class));Sensor front=ShadowSensor.newInstance(Sensor.TYPE_LIGHT);sm.addSensor(front);
  AtomicBoolean canceled=new AtomicBoolean(false);ExecutorService ex=Executors.newSingleThreadExecutor();try{Future<List<LightProtocol.Reading>> f=ex.submit(()->OneShotLight.capture(c,canceled::get));for(int i=0;i<100&&!f.isDone();i++){SensorEvent e=ShadowSensorManager.createSensorEvent(1);e.sensor=front;e.values[0]=0;sm.sendSensorEventToListeners(e,front);Thread.sleep(25);}List<LightProtocol.Reading> out=f.get(3,TimeUnit.SECONDS);Assert.assertEquals(1,out.size());Assert.assertEquals(0f,out.get(0).lux,0);Assert.assertFalse(LuxService.running);
   Future<List<LightProtocol.Reading>> stopped=ex.submit(()->OneShotLight.capture(c,()->true));try{stopped.get(3,TimeUnit.SECONDS);Assert.fail("cancelled measurement");}catch(ExecutionException e){Assert.assertTrue(e.getCause().getMessage().contains("取消"));}
  }finally{canceled.set(true);ex.shutdownNow();}
 }
}
