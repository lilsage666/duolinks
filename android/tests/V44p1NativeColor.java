package app.lanpocket.remote;
import android.app.*;import android.os.*;import android.view.*;import android.webkit.WebView;import android.graphics.*;import android.graphics.drawable.Drawable;import java.io.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.util.ReflectionHelpers;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,qualifiers="w390dp-h844dp-notnight-mdpi",application=Application.class) @LooperMode(LooperMode.Mode.PAUSED)
public class V44p1NativeColor {
 public static class Fake extends MainActivity{
 @Override void poll(){} @Override void fetchActions(){} @Override void fetchWorkbench(boolean a){}
 }
 ActivityController<Fake> c;Fake a;
 void start(){c=Robolectric.buildActivity(Fake.class);a=c.get();a.getPreferences(0).edit().clear().putBoolean("launch_entrance",false).putString("sound_profile","off").putBoolean("always_on",true).putInt("aod_brightness",5).apply();Pair.prefs(a).edit().clear().apply();SyncIntent.stop(a);c.create().start().resume().visible().windowFocusChanged(true);layout();}
 void layout(){Shadows.shadowOf(Looper.getMainLooper()).idle();View v=a.getWindow().getDecorView();v.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(844,View.MeasureSpec.EXACTLY));v.layout(0,0,390,844);}
 @After public void close(){if(c!=null)c.pause().stop().destroy();}
 @Test public void aodNativeActualAlphaColorAndNormalRestoration(){start();LampViewer normal=a.lamp;Assert.assertNotNull(normal);Assert.assertEquals(1f,normal.getAlpha(),.001f);a.showAmbient();layout();Assert.assertSame(normal,a.ambientViewer);Assert.assertEquals(1f,a.ambientLamp.getAlpha(),.001f);Assert.assertNull(a.ambientLamp.getImageTintList());
 // Simulation: Android WebView renderer-ready flag is separate from actual GPU execution (tested in Chrome V43).
 WebView web=ReflectionHelpers.getField(normal,"web");Assert.assertNotNull(web);web.setVisibility(View.VISIBLE);ReflectionHelpers.setField(normal,"ready",true);a.refreshAmbient();Assert.assertEquals(1f,normal.getAlpha(),.001f);Assert.assertEquals(View.GONE,a.ambientLamp.getVisibility());Assert.assertEquals(.05f,a.getWindow().getAttributes().screenBrightness,.02f);
 a.switchAmbient(0);layout();ReflectionHelpers.setField(normal,"ready",true);a.refreshAmbient();Assert.assertSame(normal,a.ambientViewer);Assert.assertEquals(1f,normal.getAlpha(),.001f);a.switchAmbient(2);layout();Assert.assertSame(normal,a.ambientViewer);Assert.assertEquals(1f,normal.getAlpha(),.001f);
 ReflectionHelpers.setField(normal,"ready",false);a.refreshAmbient();Assert.assertEquals(View.VISIBLE,a.ambientLamp.getVisibility());Assert.assertEquals(1f,a.ambientLamp.getAlpha(),.001f);Assert.assertEquals(0f,normal.getAlpha(),.001f);a.showPanel();layout();Assert.assertSame(normal,a.lamp);Assert.assertEquals(1f,normal.getAlpha(),.001f);Assert.assertEquals(a.originalBrightness,a.getWindow().getAttributes().screenBrightness,.001f);
 }
}
