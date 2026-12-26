package app.lanpocket.remote;
import android.content.*;import android.hardware.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V35p1OneShotMaxTest{
 @Test public void actualOneShotUsesMaxAndDoesNotStartService()throws Exception{
 Context c=RuntimeEnvironment.getApplication();V35p1NativeFusion fixture=new V35p1NativeFusion();ShadowSensorManager sm=fixture.install(c);LightSensors.enableRear(c,true);List<LightSensors.Channel> channels=LightSensors.list(c);String rid=channels.get(1).id;
 LightSensors.prefs(c).edit().putString("primary",rid).apply();ExecutorService ex=Executors.newSingleThreadExecutor();AtomicBoolean cancel=new AtomicBoolean();
 try{for(int i=0;i<3;i++){final boolean reversed=i==1,disabled=i==2;if(disabled)LightSensors.enableRear(c,false);
  Future<List<LightProtocol.Reading>> fut=ex.submit(()->OneShotLight.capture(c,cancel::get));
  for(int j=0;j<100&&!fut.isDone();j++){fixture.send(sm,fixture.back,reversed?226.6f:0f,1);fixture.send(sm,fixture.front,reversed?0f:226.6f);Thread.sleep(25);}
  List<LightProtocol.Reading> readings=fut.get(3,TimeUnit.SECONDS);Assert.assertEquals(disabled?1:2,readings.size());Assert.assertEquals(226.6f,readings.get(0).lux,.0001f);Assert.assertEquals(reversed,readings.get(0).estimated);Assert.assertFalse(LuxService.running);
 }}finally{cancel.set(true);ex.shutdownNow();}
 }
}
