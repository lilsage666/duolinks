package app.lanpocket.remote;
import android.os.*;import android.view.*;import android.content.*;import java.time.Duration;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w390dp-h844dp-notnight-mdpi",application=android.app.Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V35p2TransitionTest{
 ActivityController<MainActivity> c;MainActivity a;
 @Before public void setup(){c=Robolectric.buildActivity(MainActivity.class);a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").apply();c.create().start().resume().visible().windowFocusChanged(true);}
 @After public void finish(){c.pause().stop().destroy();}
 void settle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(260));}
 void finalBody(){Assert.assertEquals(1f,a.body.getAlpha(),.001);Assert.assertEquals(0f,a.body.getTranslationY(),.001);Assert.assertTrue(a.fadingViews.isEmpty());}
 @Test public void naturalQuickSwitchPreservesSameLampAndNoAction()throws Exception{
  Assert.assertNotNull(a.lamp);LampViewer lamp=a.lamp;Assert.assertTrue(a.visualMotionAllowed());
  a.switchPage(2);Assert.assertSame(lamp,a.parkedLamp);Assert.assertNull(a.lamp);Assert.assertTrue(a.body.getAlpha()<1);Assert.assertEquals(6,a.body.getTranslationY(),.01);
  View previous=a.body;a.openSettings(MainActivity.DISPLAY);Assert.assertEquals(1f,previous.getAlpha(),0);Assert.assertEquals(0f,previous.getTranslationY(),0);
  a.switchPage(0);Assert.assertSame(lamp,a.lamp);Assert.assertNull(a.parkedLamp);settle();finalBody();
  a.switchPage(2);a.onBackPressed();settle();Assert.assertEquals(0,a.page);Assert.assertSame(lamp,a.lamp);finalBody();
  a.showAmbient();Assert.assertTrue(a.idle);Assert.assertSame(lamp,a.parkedLamp);Assert.assertNull(a.lamp);Assert.assertEquals(0xff000000,((android.graphics.drawable.ColorDrawable)a.ambient.getBackground()).getColor());Assert.assertTrue(a.ambientGroup.getAlpha()<1);settle();Assert.assertEquals(1f,a.ambientGroup.getAlpha(),0);Assert.assertEquals(1f,a.ambientNav.getAlpha(),0);
  int phase=a.shiftStep;float dim=a.getWindow().getAttributes().screenBrightness;a.switchAmbient(0);Assert.assertTrue(a.ambientGroup.getAlpha()<1);Assert.assertEquals(phase,a.shiftStep);Assert.assertEquals(dim,a.getWindow().getAttributes().screenBrightness,0f);Assert.assertNull(a.lamp);View oldAmbient=a.ambientGroup;a.switchAmbient(2);Assert.assertEquals(1f,oldAmbient.getAlpha(),0);Assert.assertTrue(a.ambientGroup.getAlpha()<1);settle();Assert.assertEquals(phase,a.shiftStep);Assert.assertEquals(1f,a.ambientGroup.getAlpha(),0f);Assert.assertTrue(a.idle);a.showPanel();settle();Assert.assertFalse(a.idle);Assert.assertSame(lamp,a.lamp);finalBody();Assert.assertEquals(a.originalBrightness,a.getWindow().getAttributes().screenBrightness,0);
 }
 @Test public void reducedMotionPowerSaveAndCalibrationImmediate()throws Exception{
  android.os.PowerManager p=a.getSystemService(android.os.PowerManager.class);org.robolectric.shadows.ShadowPowerManager pm=Shadows.shadowOf(p);pm.setIsPowerSaveMode(true);Assert.assertFalse(a.visualMotionAllowed());a.switchPage(2);finalBody();pm.setIsPowerSaveMode(false);
  java.lang.reflect.Method scale=android.animation.ValueAnimator.class.getDeclaredMethod("setDurationScale",float.class);scale.setAccessible(true);try{scale.invoke(null,0f);Assert.assertFalse(a.visualMotionAllowed());a.switchPage(0);finalBody();}finally{scale.invoke(null,1f);}
  a.update(new org.json.JSONObject().put("light",new org.json.JSONObject().put("calibrating",true)));Assert.assertFalse(a.visualMotionAllowed());a.switchPage(2);finalBody();
 }
}
