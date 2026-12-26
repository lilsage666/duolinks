package app.lanpocket.remote;
import android.app.*;import android.os.*;import android.view.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.util.ReflectionHelpers;import android.webkit.WebView;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w390dp-h844dp-notnight-mdpi",application=Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V43NativeLamp {
 public static class Fake extends MainActivity{
 boolean motions=true;
 @Override boolean motionAllowed(){return motions;}
 @Override void poll(){} @Override void fetchActions(){} @Override void fetchWorkbench(boolean a){}
 }
 ActivityController<Fake> c;Fake a;
 void start(){c=Robolectric.buildActivity(Fake.class);a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").putBoolean("always_on",true).apply();Pair.prefs(a).edit().clear().apply();SyncIntent.stop(a);c.create().start().resume().visible().windowFocusChanged(true);layout();}
 void layout(){Shadows.shadowOf(Looper.getMainLooper()).idle();View v=a.getWindow().getDecorView();v.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(844,View.MeasureSpec.EXACTLY));v.layout(0,0,390,844);}
 boolean flag(LampViewer v,String f){return ReflectionHelpers.getField(v,f);}
 @After public void done(){if(c!=null)c.pause().stop().destroy();}
 @Test public void actualLampNativeLifecycleAndMotionPolicy(){start();LampViewer original=a.lamp;Assert.assertNotNull(original);WebView web=ReflectionHelpers.getField(original,"web");Assert.assertNotNull(web);Assert.assertTrue(web.getSettings().getBlockNetworkLoads());Assert.assertFalse(web.getSettings().getAllowFileAccess());Assert.assertFalse(flag(original,"ambientMode"));
 a.showAmbient();layout();Assert.assertSame(original,a.ambientViewer);Assert.assertTrue(flag(original,"ambientMode"));a.refreshAmbient();Assert.assertFalse(flag(original,"paused"));a.motions=false;a.refreshAmbient();Assert.assertTrue(flag(original,"paused"));a.motions=true;a.refreshAmbient();Assert.assertFalse(flag(original,"paused"));
 a.switchAmbient(0);layout();Assert.assertSame(original,a.ambientViewer);a.switchAmbient(2);layout();Assert.assertSame(original,a.ambientViewer);
 Shadows.shadowOf(a.getSystemService(PowerManager.class)).setIsPowerSaveMode(true);a.refreshAmbient();Assert.assertTrue(flag(original,"paused"));Shadows.shadowOf(a.getSystemService(PowerManager.class)).setIsPowerSaveMode(false);a.refreshAmbient();Assert.assertFalse(flag(original,"paused"));a.onWindowFocusChanged(false);Assert.assertTrue(flag(original,"paused"));a.onWindowFocusChanged(true);a.showPanel();layout();Assert.assertSame(original,a.lamp);Assert.assertFalse(flag(original,"ambientMode"));a.lampEmotion=false;a.lampIdle=false;original.setInteraction(false,false);Assert.assertFalse(flag(original,"emotion"));Assert.assertFalse(flag(original,"idleMotion"));c.pause();Assert.assertTrue(flag(original,"paused"));Assert.assertNull(a.aodLocalLight);Assert.assertEquals(a.originalBrightness,a.getWindow().getAttributes().screenBrightness,.001);c.resume();}
}
